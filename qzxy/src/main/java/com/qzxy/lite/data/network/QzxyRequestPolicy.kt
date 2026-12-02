package com.qzxy.lite.data.network

import com.qzxy.lite.core.ApiConstants
import com.qzxy.lite.data.session.Session
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient

internal object QzxyRequestPolicy {
    private val hosts = setOf(ApiConstants.WFWAPI_HOST, "v3-api.china-qzxy.cn")

    fun newClientBuilder(): OkHttpClient.Builder = OkHttpClient.Builder()
        .cookieJar(QzxyCookieJar())
        .followRedirects(false)
        .followSslRedirects(false)

    fun allows(url: HttpUrl): Boolean =
        url.scheme == "https" && url.port == 443 && url.host in hosts &&
            url.username.isEmpty() && url.password.isEmpty()

    fun requireAllowed(url: HttpUrl) {
        if (!allows(url)) throw IOException("Request origin is not allowed")
    }
}

internal fun resolveQzxySession(host: String, base: Session?, wfwLoginCode: String?): Session? =
    when {
        base == null -> null
        host == "v3-api.china-qzxy.cn" -> base
        host == ApiConstants.WFWAPI_HOST && !wfwLoginCode.isNullOrBlank() ->
            base.copy(loginCode = wfwLoginCode)
        else -> null
    }

internal class QzxyCookieJar : CookieJar {
    private val store = ConcurrentHashMap<String, List<Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (!QzxyRequestPolicy.allows(url)) return
        val now = System.currentTimeMillis()
        store.compute(url.host) { _, previous ->
            val retained = previous.orEmpty().filter { old ->
                old.expiresAt > now && cookies.none { incoming ->
                    incoming.name == old.name && incoming.domain == old.domain && incoming.path == old.path
                }
            }
            retained + cookies.filter {
                it.expiresAt > now && it.matches(url.newBuilder().encodedPath(it.path).build())
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (!QzxyRequestPolicy.allows(url)) return emptyList()
        val now = System.currentTimeMillis()
        return store[url.host].orEmpty().filter { it.expiresAt > now && it.matches(url) }
    }
}
