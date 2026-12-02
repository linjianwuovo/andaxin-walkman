package com.qzxy.lite.data.network

import com.qzxy.lite.data.session.Session
import java.io.IOException
import java.lang.reflect.Proxy
import okhttp3.Cookie
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class QzxyNetworkSecurityTest {
    private val origin = "https://v3-api.china-qzxy.cn"
    private val session = Session("synthetic-token", "synthetic-user", "synthetic-account", "synthetic-project", "13800000000")

    private fun chain(request: Request, proceed: (Request) -> Unit): Interceptor.Chain =
        Proxy.newProxyInstance(Interceptor.Chain::class.java.classLoader, arrayOf(Interceptor.Chain::class.java)) { _, method, args ->
            when (method.name) {
                "request" -> request
                "proceed" -> {
                    val next = args!![0] as Request
                    proceed(next)
                    Response.Builder().request(next).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("{}".toResponseBody("application/json".toMediaType())).build()
                }
                else -> throw UnsupportedOperationException(method.name)
            }
        } as Interceptor.Chain

    @Test fun transportPolicyDisablesRedirectsAndUsesScopedCookieJar() {
        val client = QzxyRequestPolicy.newClientBuilder().build()
        assertFalse(client.followRedirects)
        assertFalse(client.followSslRedirects)
        assertTrue(client.cookieJar is QzxyCookieJar)
    }

    @Test fun permitsOnlyNamedTlsOrigins() {
        assertTrue(QzxyRequestPolicy.allows("$origin/api".toHttpUrl()))
        assertTrue(QzxyRequestPolicy.allows("https://wfwapi.china-qzxy.cn/api".toHttpUrl()))
        listOf("http://v3-api.china-qzxy.cn/api", "https://evilchina-qzxy.cn/api",
            "https://v3-api.china-qzxy.cn.evil.test/api", "https://sub.v3-api.china-qzxy.cn/api",
            "https://china-qzxy.cn/api", "$origin:444/api", "https://name:secret@v3-api.china-qzxy.cn/api")
            .forEach { assertFalse(it, QzxyRequestPolicy.allows(it.toHttpUrl())) }
    }

    @Test fun rejectsUntrustedOriginBeforeResolvingSessionOrProceeding() {
        var resolutions = 0
        var forwards = 0
        val interceptor = CommonParamsInterceptor({ resolutions++; session })
        val request = Request.Builder().url("https://evilchina-qzxy.cn/api").build()
        try { interceptor.intercept(chain(request) { forwards++ }); fail("origin accepted") }
        catch (expected: IOException) { assertEquals("Request origin is not allowed", expected.message) }
        assertEquals(0, resolutions)
        assertEquals(0, forwards)
    }

    @Test fun sessionLookupNeverFallsBackAcrossHosts() {
        assertSame(session, resolveQzxySession("v3-api.china-qzxy.cn", session, "wfw-only"))
        assertEquals("wfw-only", resolveQzxySession("wfwapi.china-qzxy.cn", session, "wfw-only")!!.loginCode)
        assertNull(resolveQzxySession("wfwapi.china-qzxy.cn", session, null))
        assertNull(resolveQzxySession("wfwapi.china-qzxy.cn", session, " "))
        assertNull(resolveQzxySession("evil.test", session, "wfw-only"))
        assertNull(resolveQzxySession("v3-api.china-qzxy.cn", null, "wfw-only"))
    }

    @Test fun allowedQueryKeepsBusinessParameterAndAddsOwnedSession() {
        var observed: Request? = null
        val request = Request.Builder().url("$origin/api?deviceId=synthetic-device").build()
        CommonParamsInterceptor({ session }).intercept(chain(request) { observed = it }).close()
        val result = observed!!
        assertEquals("synthetic-device", result.url.queryParameter("deviceId"))
        assertEquals(session.loginCode, result.url.queryParameter("loginCode"))
        assertEquals(session.projectId, result.header("Config-Project"))
    }

    @Test fun allowedFormAddsSessionWithoutDroppingBusinessField() {
        var observed: Request? = null
        val request = Request.Builder().url("$origin/api").post(FormBody.Builder().add("deviceId", "demo").build()).build()
        CommonParamsInterceptor({ session }).intercept(chain(request) { observed = it }).close()
        val form = observed!!.body as FormBody
        val values = (0 until form.size).associate { form.name(it) to form.value(it) }
        assertEquals("demo", values["deviceId"])
        assertEquals(session.loginCode, values["loginCode"])
    }

    @Test fun allowedJsonAddsSessionAndKeepsExistingFields() {
        var observed: Request? = null
        val request = Request.Builder().url("$origin/api")
            .post("{\"deviceId\":\"demo\"}".toRequestBody("application/json".toMediaType())).build()
        CommonParamsInterceptor({ session }).intercept(chain(request) { observed = it }).close()
        val buffer = okio.Buffer()
        observed!!.body!!.writeTo(buffer)
        val body = buffer.readUtf8()
        assertTrue(body.contains("\"deviceId\":\"demo\""))
        assertTrue(body.contains("synthetic-token"))
    }

    private fun cookie(name: String, value: String, path: String = "/", expiresAt: Long = Long.MAX_VALUE, domain: String = "v3-api.china-qzxy.cn") =
        Cookie.Builder().name(name).value(value).domain(domain).path(path).secure().expiresAt(expiresAt).build()

    @Test fun cookiePathIsAppliedAtLoadNotAtSave() {
        val jar = QzxyCookieJar()
        jar.saveFromResponse("$origin/login".toHttpUrl(), listOf(cookie("scope", "bath-only", "/bath")))
        assertEquals("bath-only", jar.loadForRequest("$origin/bath/start".toHttpUrl()).single().value)
        assertTrue(jar.loadForRequest("$origin/bills".toHttpUrl()).isEmpty())
    }

    @Test fun cookiesNeverLeaveExactOriginOrTls() {
        val jar = QzxyCookieJar()
        jar.saveFromResponse("$origin/".toHttpUrl(), listOf(cookie("waf", "demo", domain = "china-qzxy.cn")))
        assertEquals(1, jar.loadForRequest("$origin/".toHttpUrl()).size)
        assertTrue(jar.loadForRequest("https://wfwapi.china-qzxy.cn/".toHttpUrl()).isEmpty())
        assertTrue(jar.loadForRequest("http://v3-api.china-qzxy.cn/".toHttpUrl()).isEmpty())
        assertTrue(jar.loadForRequest("https://evil.test/".toHttpUrl()).isEmpty())
    }

    @Test fun expiredCookieRemovesMatchingStoredIdentity() {
        val jar = QzxyCookieJar()
        val url = "$origin/".toHttpUrl()
        jar.saveFromResponse(url, listOf(cookie("waf", "old")))
        jar.saveFromResponse(url, listOf(cookie("waf", "deleted", expiresAt = System.currentTimeMillis() - 10000)))
        assertTrue(jar.loadForRequest(url).isEmpty())
    }

    @Test fun cookieReplacementPreservesOtherNamesAndRejectsForeignDomain() {
        val jar = QzxyCookieJar()
        val url = "$origin/".toHttpUrl()
        jar.saveFromResponse(url, listOf(cookie("a", "1"), cookie("b", "2")))
        jar.saveFromResponse(url, listOf(cookie("a", "3"), cookie("foreign", "secret", domain = "evil.test")))
        assertEquals(mapOf("a" to "3", "b" to "2"), jar.loadForRequest(url).associate { it.name to it.value })
    }
}
