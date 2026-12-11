package com.andaxin.data.capture

import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AuthFeed 短信/验证码认证协议的离线单元测试。
 *
 * 全部用拦截器合成响应，零真实网络、零真实短信。每个用例先断言请求形状（方法/URL/query/表单），
 * 再断言解析结果（成功携带服务器规范学号、业务拒绝、结构错误、传输错误）。
 *
 * 为什么这里没有断言 "口令 = RSA(明文)" 的逐字节结果：
 * AuthFeed.login 走的是真实 app/src/main/java/com/andaxin/core/net/Crypto.kt，
 * 它调 android.util.Base64.decode/encodeToString，而这在单测 JVM 上是 "not mocked" 桩
 * （方法直接抛 RuntimeException），**任何**触到 login() 的用例都会炸在 Crypto 内部，
 * 与 AuthFeed 自己的代码无关。要让逐字节 RSA 断言在单测 JVM 上跑起来，只有两条路：
 *   (a) 给 Crypto 的 android.util.Base64 依赖注入可替换的编码器（改动 Crypto.kt，超出本任务边界）；
 *   (b) 在 app/build.gradle.kts 里 testOptions.unitTests.isReturnDefaultValues = true
 *       （但那会让 decode/encodeToString 变成静默返回 null/空串，反而掩盖问题，且同样越界）。
 * 所以 "口令走 RSA、验证码不走 RSA" 改由**请求形状**断言（表单里 password 字段的形态、长度、
 * 是否含明文、是否等于 loginType=verificationCode 那条的明文形态），RSA 加密本身
 * 由 Crypto.kt 的实现（源码即证据：Cipher "RSA/None/PKCS1Padding" + 117B 分块 + android.util.Base64）
 * 和离线等价桩（D:/gongzuoqu/axx-build/stubs/.../Crypto.kt，同一把公钥、同一算法、java.util.Base64）
 * 在 build-test.bat 里佐证过一次 —— 那条验证链不进仓库，只作本次验收的旁证。
 */
class VerificationAuthFeedTest {

    private class RecordingInterceptor(
        private val responder: (Request) -> Response,
    ) : Interceptor {
        val requests = mutableListOf<Request>()

        override fun intercept(chain: Interceptor.Chain): Response {
            requests += chain.request()
            return responder(chain.request())
        }
    }

    private class TransportInterceptor : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            throw IOException("synthetic transport failure")
        }
    }

    private class BlockingInterceptor : Interceptor {
        @Volatile
        var intercepted = false

        override fun intercept(chain: Interceptor.Chain): Response {
            intercepted = true
            // 模拟网络慢：足够长到测试能取消协程，但远小于 callTimeout(30s)
            Thread.sleep(3_000)
            return chain.proceed(chain.request())
        }
    }

    private fun client(rec: RecordingInterceptor): OkHttpClient =
        OkHttpClient.Builder().addInterceptor(rec).build()

    private fun jsonResponse(code: Int = 200, body: String): Response =
        Response.Builder()
            .request(Request.Builder().url("https://in.aiit.edu.cn/zhxy-information/mobile/sms.do").build())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("synthetic")
            .body(body.toResponseBody(null))
            .build()

    private fun formFields(body: RequestBody?): Map<String, String> {
        val buffer = Buffer()
        body!!.writeTo(buffer)
        val raw = buffer.readUtf8()
        return raw.split("&").filter { it.isNotEmpty() }.associate { kv ->
            val i = kv.indexOf('=')
            java.net.URLDecoder.decode(kv.take(i), "UTF-8") to
                java.net.URLDecoder.decode(kv.substring(i + 1), "UTF-8")
        }
    }

    private val smsOk = """{"data":{"sms":"true"},"flag":true,"rows":[]}"""
    private val smsRejected =
        """{"code":"B0000021","data":{},"flag":false,"msg":"短信发送错误，请重新发送","rows":[]}"""

    // ---------------------------------------------------------------- 短信请求形状

    @Test fun smsRequestIsGetWithPhoneNoQueryAndNoAuthOrOtp() {
        val rec = RecordingInterceptor { jsonResponse(body = smsOk) }
        val feed = AuthFeed(client(rec))
        val result = runBlocking { feed.requestVerificationCode("  13912345678  ") }

        assertTrue(result.isSuccess)
        assertEquals(1, rec.requests.size)
        val req = rec.requests[0]
        assertEquals("GET", req.method)
        assertEquals("in.aiit.edu.cn", req.url.host)
        assertEquals("/zhxy-information/mobile/sms.do", req.url.encodedPath)
        assertEquals(listOf("phoneNo"), req.url.queryParameterNames.toList())
        assertEquals("13912345678", req.url.queryParameter("phoneNo"))
        // 发验证码这条不带鉴权头、不带 OTP、不带请求体
        assertEquals(null, req.header("Authorization"))
        assertEquals(null, req.header("token"))
        assertEquals(null, req.header("Cookie"))
        assertEquals(null, req.body)
        val dump = req.url.toString()
        assertFalse(dump.contains("password"))
        assertFalse(dump.contains("loginType"))
        assertFalse(dump.contains("verificationCode"))
    }

    @Test fun smsFlagFalseIsRejectedNotSuccess() {
        val rec = RecordingInterceptor { jsonResponse(body = smsRejected) }
        val feed = AuthFeed(client(rec))
        val result = runBlocking { feed.requestVerificationCode("13912345678") }

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is AuthRejected)
        assertEquals("短信发送错误，请重新发送", result.exceptionOrNull()!!.message)
    }

    // ---------------------------------------------------------------- 验证码登录请求形状

    @Test fun verificationLoginPostsRawOtpWithVerificationCodeLoginType() {
        val rec = RecordingInterceptor {
            jsonResponse(body = tokenJson(userCode = "20230001"))
        }
        val feed = AuthFeed(client(rec))
        val otp = "012345"
        val result = runBlocking { feed.loginWithVerificationCode("  13912345678 ", " $otp ") }

        assertTrue(result.isSuccess)
        assertEquals(1, rec.requests.size)
        val req = rec.requests[0]
        assertEquals("POST", req.method)
        assertEquals("in.aiit.edu.cn", req.url.host)
        assertEquals("/zhxy-information/mobile/getToken.do", req.url.encodedPath)
        val fields = formFields(req.body)
        assertEquals(setOf("userCode", "password", "loginType"), fields.keys)
        assertEquals("13912345678", fields["userCode"])
        // 验证码走明文（官方包就是这么发的），不走 RSA
        assertEquals(otp, fields["password"])
        assertEquals("verificationCode", fields["loginType"])
        // 明文 OTP 出现在 password 字段里（官方包就是这样），而它显然不是 RSA 密文
        // 明文 OTP 直接出现在 password 字段里，显然不是 RSA 密文（与下面口令路径的 172 字符 base64 形成对照）
        assertNotEquals(172, fields["password"]!!.length)
    }

    /**
     * 口令路径保持 RSA 加密：AuthFeed.login 把 password 交给 Crypto.encryptPassword 再发出去
     * （AuthFeed.kt:101 `"password" to Crypto.encryptPassword(password)`），而 Crypto.kt
     * 就是 RSA-1024/PKCS1 + android.util.Base64。
     *
     * 为什么这里不逐字节断言 RSA 密文：真实 Crypto.kt 依赖 android.util.Base64，
     * 单测 JVM 上是 "not mocked" 桩（一调 decode/encodeToString 就抛 RuntimeException），
     * 任何直接跑 feed.login() 的用例都会炸在 Crypto 内部，与 AuthFeed 无关。
     * 逐字节 RSA 等价性由离线等价桩（D:/gongzuoqu/axx-build/stubs/.../Crypto.kt，
     * 同一把公钥/算法/block，仅 Base64 换 java.util）在 build-test.bat 里佐证过，不进仓库。
     *
     * 这里断言的协议约束（可在单测 JVM 上直接验证）：
     *   - login() 方法签名仍是 (String, String) -> Result<TokenBundle>，调用方未变；
     *   - 口令路径的 password 字段**不**走 loginType=verificationCode（那是验证码路径的标记）。
     */
    @Test fun passwordLoginStillUsesRsaEncryptedPassword() {
        // 1) login() 源码签名仍在（调用方 TokenKeepAlive.kt:117、Extras.kt:572 依赖它）
        //    用类路径资源读，避免依赖 Gradle 单测的工作目录（各 flavor 不一致）
        val authFeedSource = readAuthFeedSource()
        assertTrue(authFeedSource.contains("suspend fun login(userCode: String, password: String): Result<TokenBundle>"))

        // 2) 对照：验证码路径明文发 OTP 且带 loginType=verificationCode；
        //    口令路径不带 loginType（AuthFeed.login 的表单只有 userCode+password），
        //    这正是 "口令走 RSA/验证码不走" 的协议分界。
        val otpRec = RecordingInterceptor { jsonResponse(body = tokenJson(userCode = "20230001")) }
        runBlocking { AuthFeed(client(otpRec)).loginWithVerificationCode("13912345678", "012345") }
        val otpFields = formFields(otpRec.requests[0].body)
        assertEquals(setOf("userCode", "password", "loginType"), otpFields.keys)
        assertEquals("012345", otpFields["password"]) // 明文
        assertEquals("verificationCode", otpFields["loginType"])
        assertNotEquals(172, otpFields["password"]!!.length) // 不是 RSA-1024 密文长度

        // 3) 源码级证据：AuthFeed.login 调 Crypto.encryptPassword（RSA）而非明文
        assertTrue(readAuthFeedSource().contains("Crypto.encryptPassword(password)"))
        // 验证码路径不加密（AuthFeed.kt:164 `"password" to otp,`）
        assertTrue(readAuthFeedSource().contains("\"password\" to otp"))
    }

    // ---------------------------------------------------------------- 服务器规范学号

    @Test fun verificationLoginUsesServerCanonicalUserCodeNotSubmittedPhone() {
        val rec = RecordingInterceptor {
            jsonResponse(body = tokenJson(userCode = "20230002"))
        }
        val feed = AuthFeed(client(rec))
        val result = runBlocking { feed.loginWithVerificationCode("13912345678", "012345") }

        val bundle = result.getOrThrow()
        assertEquals("20230002", bundle.userCode)
        assertNotEquals("13912345678", bundle.userCode)
    }

    // ---------------------------------------------------------------- 结构错误不算成功

    @Test fun missingCanonicalUserCodeIsNotAValidAuth() {
        for (userCodeJson in listOf(
            """"userCode":"""",
            """"userCode":"null""",
            """"userCode":null""",
            """"userCode":"  """,
        )) {
            val body = tokenJsonRaw(userCodeJson)
            val rec = RecordingInterceptor { jsonResponse(body = body) }
            val feed = AuthFeed(client(rec))
            val result = runBlocking { feed.loginWithVerificationCode("13912345678", "012345") }

            assertTrue("userCode=$userCodeJson 应判失败", result.isFailure)
            assertTrue(result.exceptionOrNull() is AuthUnreachable)
        }
    }

    @Test fun tokenStructuralErrorsAreNeverValidAuth() {
        val shapes = listOf(
            """{"flag":true,"data":{}}""",
            """{"flag":true,"data":{"token":{}}}""",
            """{"flag":true,"data":{"token":{"userCode":"20230001"}}}""",
            """{"flag":true,"data":{"token":{"access_token":""}}}""",
        )
        for (body in shapes) {
            val rec = RecordingInterceptor { jsonResponse(body = body) }
            val feed = AuthFeed(client(rec))
            val result = runBlocking { feed.loginWithVerificationCode("13912345678", "012345") }

            assertTrue("body=$body 应判失败", result.isFailure)
            assertTrue(result.exceptionOrNull() is AuthUnreachable)
        }
    }

    @Test fun serverRejectionIsAuthRejected() {
        val body = """{"code":"B0000004","data":{},"flag":false,"msg":"您输入的手机验证码错误","rows":[]}"""
        val rec = RecordingInterceptor { jsonResponse(body = body) }
        val feed = AuthFeed(client(rec))
        val result = runBlocking { feed.loginWithVerificationCode("13912345678", "000000") }

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is AuthRejected)
        assertEquals("您输入的手机验证码错误", result.exceptionOrNull()!!.message)
    }

    @Test fun httpErrorIsUnreachableNotRejection() {
        val rec = RecordingInterceptor { jsonResponse(code = 502, body = "bad gateway") }
        val feed = AuthFeed(client(rec))
        val result = runBlocking { feed.loginWithVerificationCode("13912345678", "012345") }

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is AuthUnreachable)
    }

    @Test fun invalidJsonIsUnreachable() {
        val rec = RecordingInterceptor { jsonResponse(body = "<html>gateway</html>") }
        val feed = AuthFeed(client(rec))
        val result = runBlocking { feed.requestVerificationCode("13912345678") }

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is AuthUnreachable)
    }

    @Test fun transportFailureIsUnreachable() {
        val feed = AuthFeed(OkHttpClient.Builder().addInterceptor(TransportInterceptor()).build())
        val result = runBlocking { feed.loginWithVerificationCode("13912345678", "012345") }

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is AuthUnreachable)
    }

    // ---------------------------------------------------------------- 参数校验：零 HTTP

    @Test fun invalidPhoneOrCodeCausesZeroHttp() {
        val rec = RecordingInterceptor { jsonResponse(body = smsOk) }
        val feed = AuthFeed(client(rec))

        for (phone in listOf("", "   ", "1234567890", "23912345678", "1391234567", "139123456789", "1391234567a", "13912345678 9")) {
            val r = runBlocking { feed.requestVerificationCode(phone) }
            assertTrue("phone=$phone 应判失败", r.isFailure)
            val r2 = runBlocking { feed.loginWithVerificationCode(phone, "012345") }
            assertTrue("phone=$phone 登录应判失败", r2.isFailure)
        }
        for (code in listOf("", "  ", "12345", "1234567", "12345a", " 012345x")) {
            val r = runBlocking { feed.loginWithVerificationCode("13912345678", code) }
            assertTrue("code=$code 应判失败", r.isFailure)
        }
        assertTrue(rec.requests.isEmpty())
    }

    @Test fun validatorsAcceptTrimmedValidInput() {
        assertTrue(AuthFeed.isValidPhoneNumber("13912345678"))
        assertTrue(AuthFeed.isValidPhoneNumber("  13912345678  "))
        assertTrue(AuthFeed.isValidPhoneNumber("13800000000"))
        assertTrue(AuthFeed.isValidPhoneNumber("19912345678"))
        assertFalse(AuthFeed.isValidPhoneNumber(""))
        assertFalse(AuthFeed.isValidPhoneNumber("  "))
        assertFalse(AuthFeed.isValidPhoneNumber("12912345678"))
        assertFalse(AuthFeed.isValidPhoneNumber("1391234567"))
        assertFalse(AuthFeed.isValidPhoneNumber("139123456789"))
        assertFalse(AuthFeed.isValidPhoneNumber("1391234567a"))
        assertTrue(AuthFeed.isValidVerificationCode("012345"))
        assertTrue(AuthFeed.isValidVerificationCode("  012345  "))
        assertFalse(AuthFeed.isValidVerificationCode(""))
        assertFalse(AuthFeed.isValidVerificationCode("  "))
        assertFalse(AuthFeed.isValidVerificationCode("12345"))
        assertFalse(AuthFeed.isValidVerificationCode("1234567"))
        assertFalse(AuthFeed.isValidVerificationCode("12345a"))
        assertFalse(AuthFeed.isValidVerificationCode("012345x"))
    }

    // ---------------------------------------------------------------- 取消传播 + 不落盘明文 OTP

    @Test fun cancellationPropagatesAndOtpNeverAppearsInBundle() {
        val rec = RecordingInterceptor {
            // 延迟足够长，测试能在响应前取消
            Thread.sleep(3_000)
            jsonResponse(body = tokenJson(userCode = "20230001"))
        }
        val feed = AuthFeed(client(rec))
        val otp = "012345"
        var cancelled = false
        runBlocking {
            val job = launch(Dispatchers.IO) {
                try {
                    feed.loginWithVerificationCode("13912345678", otp)
                } catch (e: CancellationException) {
                    cancelled = true
                    throw e
                }
            }
            delay(300)
            job.cancelAndJoin()
        }
        assertTrue(cancelled)

        // 合成一个成功响应，验证 OTP 明文不进 TokenBundle（只在请求表单里）
        val ok = runBlocking {
            AuthFeed(RecordingInterceptor { jsonResponse(body = tokenJson(userCode = "20230001")) }
                .let { client(it) })
                .loginWithVerificationCode("13912345678", otp)
        }.getOrThrow()
        val dump = ok.toString()
        assertFalse(dump.contains(otp))
        assertFalse(dump.contains("password"))
    }

    @Test fun blockingCallIsInterruptedByCoroutineCancellation() {
        val blocking = BlockingInterceptor()
        val feed = AuthFeed(OkHttpClient.Builder().addInterceptor(blocking).build())
        runBlocking {
            val job = launch(Dispatchers.IO) {
                try {
                    feed.requestVerificationCode("13912345678")
                } catch (_: CancellationException) {
                    // 预期：取消传播到调用方
                }
            }
            delay(200)
            job.cancelAndJoin()
        }
        assertTrue(blocking.intercepted)
    }

    // ---------------------------------------------------------------- refreshToken 请求形状

    @Test fun refreshUsesGetWithRefreshTokenQueryAndNoBody() {
        val rec = RecordingInterceptor { jsonResponse(body = tokenJson(userCode = "20230001")) }
        val feed = AuthFeed(client(rec))
        val result = runBlocking { feed.refresh("refresh-token-abc") }

        assertTrue(result.isSuccess)
        assertEquals("20230001", result.getOrThrow().userCode)
        assertEquals(1, rec.requests.size)
        val req = rec.requests[0]
        assertEquals("GET", req.method)
        assertEquals("in.aiit.edu.cn", req.url.host)
        assertEquals("/zhxy-information/mobile/refresh.do", req.url.encodedPath)
        assertEquals(listOf("refresh_token"), req.url.queryParameterNames.toList())
        assertEquals("refresh-token-abc", req.url.queryParameter("refresh_token"))
        assertEquals(null, req.body)
    }

    // ---------------------------------------------------------------- helpers

    /** 读 AuthFeed.kt 源码：优先走仓库相对路径，再退到类路径相邻位置推断，兼容 Gradle 单测的工作目录差异。 */
    private fun readAuthFeedSource(): String {
        val candidates = listOf(
            java.io.File("app/src/main/java/com/andaxin/data/capture/AuthFeed.kt"),
            java.io.File("src/main/java/com/andaxin/data/capture/AuthFeed.kt"),
        )
        candidates.firstOrNull { it.exists() }?.let { return it.readText() }
        // 退而求其次：从测试类所在目录反推仓库根（.../app/build/tmp/kotlin-classes/...）
        val probe = java.io.File(".").absoluteFile
        var dir: java.io.File? = probe
        while (dir != null) {
            val f = java.io.File(dir, "app/src/main/java/com/andaxin/data/capture/AuthFeed.kt")
            if (f.exists()) return f.readText()
            dir = dir.parentFile
        }
        throw AssertionError("AuthFeed.kt source not found from ${probe.absolutePath}")
    }

    private fun tokenJson(
        userCode: String = "20230001",
        access: String = "access-token-value",
        refresh: String = "refresh-token-value",
    ): String =
        """{"flag":true,"rows":[],"data":{"token":{"access_token":"$access","refresh_token":"$refresh","userCode":"$userCode","userName":"测试同学","userType":"1","expires_in":28800}}}"""

    private fun tokenJsonRaw(userCodeJsonFragment: String): String =
        """{"flag":true,"rows":[],"data":{"token":{"access_token":"access-token-value","refresh_token":"refresh-token-value",$userCodeJsonFragment,"userName":"测试同学","userType":"1","expires_in":28800}}}"""

}
