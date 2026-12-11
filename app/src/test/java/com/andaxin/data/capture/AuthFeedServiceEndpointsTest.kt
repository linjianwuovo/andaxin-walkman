package com.andaxin.data.capture

import com.andaxin.core.store.SchoolIdentity
import kotlinx.coroutines.runBlocking
import okhttp3.FormBody
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

/**
 * validToken / logout / getLoginStatus / getWelcomeUaacTicket 四条登录域接口的离线形状测试。
 * 全部由拦截器合成响应，零真实网络。
 */
class AuthFeedServiceEndpointsTest {

    private class Recorder(private val reply: (Request) -> Response) : Interceptor {
        val requests = mutableListOf<Request>()
        override fun intercept(chain: Interceptor.Chain): Response {
            requests += chain.request()
            return reply(chain.request())
        }
    }

    private fun feed(recorder: Recorder) = AuthFeed(OkHttpClient.Builder().addInterceptor(recorder).build())

    private fun response(body: String): Response = Response.Builder()
        .request(Request.Builder().url("https://in.aiit.edu.cn/").build())
        .protocol(Protocol.HTTP_1_1)
        .code(200)
        .message("synthetic")
        .body(body.toResponseBody(null))
        .build()

    private fun form(body: RequestBody?): Map<String, String> {
        val buffer = Buffer()
        body!!.writeTo(buffer)
        return buffer.readUtf8().split("&").filter { it.isNotEmpty() }.associate { pair ->
            val i = pair.indexOf('=')
            URLDecoder.decode(pair.take(i), "UTF-8") to URLDecoder.decode(pair.substring(i + 1), "UTF-8")
        }
    }

    private val identity = SchoolIdentity(
        accessToken = "ACCESS-TOKEN",
        userCode = "20230001",
        userName = "张三",
        userType = "1",
    )

    @Test
    fun validTokenUsesGetAndTreatsStringTrueAsValid() {
        val recorder = Recorder { response("""{"flag":true,"data":{"valid":"true"}}""") }
        val result = runBlocking { feed(recorder).validToken(identity) }

        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow())
        val req = recorder.requests.single()
        assertEquals("GET", req.method)
        assertEquals("in.aiit.edu.cn", req.url.host)
        assertEquals("/zhxy-information/mobile/valid.do", req.url.encodedPath)
        assertEquals("ACCESS-TOKEN", req.url.queryParameter("access_token"))
        assertEquals("20230001", req.url.queryParameter("_userCode"))
        assertEquals("20230001", req.url.queryParameter("userId"))
        assertEquals("20230001", req.url.queryParameter("userCode"))
        assertEquals("%E5%BC%A0%E4%B8%89", req.url.queryParameter("_userName"))
        assertEquals("1", req.url.queryParameter("_userType"))
        assertEquals(School.APP_ID, req.url.queryParameter("appId"))
    }

    @Test
    fun validTokenStringFalseMeansInvalid() {
        val recorder = Recorder { response("""{"flag":true,"data":{"valid":"false"}}""") }
        val result = runBlocking { feed(recorder).validToken(identity) }
        assertTrue(result.isSuccess)
        assertFalse(result.getOrThrow())
    }

    @Test
    fun logoutUsesGetAndRejectedFlagIsFailure() {
        val recorder = Recorder { response("""{"flag":false,"msg":"token 不存在"}""") }
        val result = runBlocking { feed(recorder).logout(identity) }
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is AuthRejected)
        val req = recorder.requests.single()
        assertEquals("GET", req.method)
        assertEquals("/zhxy-information/mobile/logout.do", req.url.encodedPath)
        assertEquals("ACCESS-TOKEN", req.url.queryParameter("access_token"))
    }

    @Test
    fun loginStatusUsesImsPostWithTrailingSpaceUserCodeAndNoAppId() {
        val recorder = Recorder { response("""{"flag":true,"data":{"sxxx":"1"}}""") }
        val result = runBlocking { feed(recorder).getLoginStatus(identity) }

        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().active)
        val req = recorder.requests.single()
        assertEquals("POST", req.method)
        assertEquals("ims.aiit.edu.cn", req.url.host)
        assertEquals("/sxxxMobile/find.do", req.url.encodedPath)
        val fields = form(req.body)
        assertEquals(setOf("userCode ", "_userCode", "_userName", "_userType", "access_token"), fields.keys)
        assertEquals("20230001", fields["userCode "])
        assertEquals("%E5%BC%A0%E4%B8%89", fields["_userName"])
        assertEquals("ACCESS-TOKEN", fields["access_token"])
        assertFalse(fields.containsKey("appId"))
        assertFalse(fields.containsKey("userId"))
    }

    @Test
    fun loginStatusZeroIsInactiveWithServerMessage() {
        val recorder = Recorder { response("""{"flag":true,"msg":"请先登录","data":{"sxxx":"0"}}""") }
        val status = runBlocking { feed(recorder).getLoginStatus(identity) }.getOrThrow()
        assertFalse(status.active)
        assertEquals("请先登录", status.message)
    }

    @Test
    fun uaacTicketPostsPasswordWithIdentityAndParsesStringData() {
        val recorder = Recorder { response("""{"flag":true,"data":"TICKET-123"}""") }
        val result = runBlocking { feed(recorder).getWelcomeUaacTicket(identity, "plain-password") }

        assertTrue(result.isSuccess)
        assertEquals("TICKET-123", result.getOrThrow())
        val req = recorder.requests.single()
        assertEquals("POST", req.method)
        assertEquals("in.aiit.edu.cn", req.url.host)
        assertEquals("/zhxy-new-scps/appService/getWelcomeUaacTicket.do", req.url.encodedPath)
        val fields = form(req.body)
        assertEquals("plain-password", fields["password"])
        assertEquals("20230001", fields["userCode"])
        assertEquals("ACCESS-TOKEN", fields["access_token"])
    }

    @Test
    fun uaacTicketEmptyDataIsUnreachableNotSuccess() {
        val recorder = Recorder { response("""{"flag":true,"data":{}}""") }
        val result = runBlocking { feed(recorder).getWelcomeUaacTicket(identity, "plain-password") }
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is AuthUnreachable)
    }
}
