package com.andaxin.data.capture

import androidx.compose.runtime.Immutable
import com.andaxin.core.net.Crypto
import com.andaxin.core.store.SchoolIdentity
import com.andaxin.data.local.AccountPolicy
import com.andaxin.core.net.Http
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONObject

/**
 * 登录与刷新 token。
 *
 * 形状来自两处独立取证，都不经过任何人的源码（详见 `core/net/Crypto.kt` 顶上那段）：
 * 17:12 抓到安小信自己发的 `POST mobile/getToken.do`，以及 16:47 本机按同一形状直发拿到的响应。
 *
 * 请求  POST https://in.aiit.edu.cn/zhxy-information/mobile/getToken.do
 *       form: userCode、password=RSA(公钥见 Crypto)/Base64(口令)
 * 响应  { "flag": true, "rows": [], "data": { "token": {
 *           access_token(36) / refresh_token(36) / expires_in=28800 /
 *           refresh_token_timeout=2592000 / userCode / userName / userType /
 *           fileAddress / access_pass_time / refresh_pass_time /
 *           passwordUpdated / phoneStatus } } }
 *
 * 两个坑：① token 藏在 `data.token` 二层，只钻根节点会静默拿到空；
 * ② 字段是 snake_case，别按驼峰找 `accessToken`，找不到就当登录失败。
 */

const val AUTH_BASE = "https://in.aiit.edu.cn/zhxy-information"

@Immutable
data class TokenBundle(
    val accessToken: String,
    val refreshToken: String,
    val userCode: String,
    val userName: String,
    val userType: String,
    val expiresInSeconds: Long,
)

/**
 * 登录这一类失败的两种结局，必须分开 —— 因为它决定「记住的那份口令还要不要留」。
 *
 * [AuthRejected] 是学校**答了、并且说不行**（口令错了、要先改口令、账号被锁）。这时候本机那份
 * 密文已经没有价值，留着它每次过闸门都去撞一遍服务器，该忘掉。
 *
 * [AuthUnreachable] 是根本没问成（连不上、网关给了一坨 HTML、结构不对）。这种失败**不能**把口令擦掉：
 * 一次网络抖动并不说明口令错了，而擦掉它等于永久废掉自动重登 —— 登录页上那颗一键重登的键会消失，
 * 屏幕上只留一句"登不进去"，可坏的根本不是口令。
 */
data class ServiceLoginStatus(val active: Boolean, val message: String = "")

class AuthRejected(override val message: String) : Exception(message)

class AuthUnreachable(override val message: String) : Exception(message)

/**
 * 本机自己的拒绝：名单里的学号不发请求，直接回一句事实文案。
 *
 * 必须与 [AuthRejected] 分开 —— 后者是"学校答了、说不行"，[TokenKeepAlive] 见到它会
 * 连着把记住的口令忘掉；这一条只是本机不放行，原因不在口令，屏幕上的话也不必提学校。
 */
class LocalBlocked(override val message: String) : Exception(message)

class AuthFeed @JvmOverloads constructor(
    /** 测试可注入的 OkHttpClient；生产用 Http.client 派生的默认实例。 */
    private val baseClient: OkHttpClient = Http.client,
) {

    /**
     * 登录/验证码这一类请求的专用 client。
     *
     * 三条硬约束，都是为了"短信/凭据不会被意外重发、不会被跨站带走"：
     * ① `retryOnConnectionFailure(false)` —— OkHttp 默认 true，连接层抖一下就重放整个请求；
     *    短信接口是"副作用请求"，重放等于多发一条短信，必须关掉。
     * ② `followRedirects(false)` / `followSslRedirects(false)` —— 30x 会把 POST 表单（含验证码/
     *    密文）改写成 GET 发到 Location 指向的另一台主机，凭据跨站外泄。
     * ③ `callTimeout` 总上限 30s —— 连接 15s + 读 20s 只约束单阶段，DNS/写阶段卡住会无限挂；
     *    总超时封顶，保证协程可取消、界面不会永久转圈。
     */
    private val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    suspend fun login(userCode: String, password: String): Result<TokenBundle> {
        if (AccountPolicy.isBlocked(userCode)) {
            return Result.failure(LocalBlocked(AccountPolicy.NOTICE))
        }
        return post(
            "$AUTH_BASE/mobile/getToken.do",
            "userCode" to userCode,
            "password" to Crypto.encryptPassword(password),
        )
    }

    /**
     * 发短信验证码。官方包这一条是 GET（VolleyHelper.requetGet，`RemoteDataSource.sms`），
     * query 只带 `phoneNo`，**不带任何鉴权头、不带 OTP**。
     *
     * 成功判据是响应体 `flag == true`（实打验过：`{"data":{"sms":"true"},"flag":true,"rows":[]}`），
     * 不能只看 HTTP 200 —— 校方那边 "没发出去" 也回 200 + `flag:false`。
     */
    suspend fun requestVerificationCode(phoneNo: String): Result<Unit> {
        val phone = phoneNo.trim()
        if (!isValidPhoneNumber(phone)) {
            return Result.failure(AuthRejected("请输入 11 位有效手机号"))
        }
        return withContext(Dispatchers.IO) {
            val url = "$AUTH_BASE/mobile/sms.do".toHttpUrlBuilder()
                .addQueryParameter("phoneNo", phone)
                .build()
            val request = Request.Builder().url(url).get()
                .header("Accept", "application/json")
                .build()
            try {
                client.newCall(request).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@use Result.failure(AuthUnreachable("学校那边回了 ${resp.code}"))
                    }
                    val root = runCatching { JSONObject(body) }.getOrNull()
                        ?: return@use Result.failure(AuthUnreachable("回来的不是 JSON，可能被网关拦了"))
                    if (!root.optBoolean("flag", false)) {
                        return@use Result.failure(
                            AuthRejected(root.optString("msg").ifBlank { "短信发送失败，请稍后重试" })
                        )
                    }
                    Result.success(Unit)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(AuthUnreachable("连不上学校：${e.message ?: e.javaClass.simpleName}"))
            }
        }
    }

    /**
     * 短信验证码登录。官方包 `LoginPresenter.validLogin`：POST `getToken.do`，
     * `userCode`=手机号、`password`=**明文验证码**（不走 RSA）、`loginType=verificationCode`。
     * 解析与 [login] 完全共用 [parseToken]，差异只在表单形状。
     */
    suspend fun loginWithVerificationCode(phoneNo: String, code: String): Result<TokenBundle> {
        val phone = phoneNo.trim()
        val otp = code.trim()
        if (!isValidPhoneNumber(phone)) {
            return Result.failure(AuthRejected("请输入 11 位有效手机号"))
        }
        if (!isValidVerificationCode(otp)) {
            return Result.failure(AuthRejected("请输入 6 位短信验证码"))
        }
        return post(
            "$AUTH_BASE/mobile/getToken.do",
            "userCode" to phone,
            "password" to otp,
            "loginType" to "verificationCode",
        )
    }

    /**
     * 过期前拿 refresh_token 换新的；换不动就退回登录页，别静默续。
     *
     * 官方包 `RemoteDataSource.refreshToken` 是 **GET + query `refresh_token`**
     * （`VolleyHelper.requetGet`，见反编译 `RemoteDataSource.java:191-237`）。
     * 之前这里用 POST 表单，网关只接 GET，所以看到的是 404 HTML —— 不是接口死了，是方法用错了。
     * 现网空参 GET 回 `{"code":"B0000049","msg":"refreshToken:null不存在"}`，
     * 带 `refresh_token=...` 会回 `refreshToken:<值>不存在`，说明路由和字段名都对。
     *
     * 失败路径照旧：换不动就退回登录页并写明原因，不静默续。
     */
    suspend fun refresh(refreshToken: String): Result<TokenBundle> = withContext(Dispatchers.IO) {
        val url = "$AUTH_BASE/mobile/refresh.do".toHttpUrlBuilder()
            .addQueryParameter("refresh_token", refreshToken)
            .build()
        val request = Request.Builder().url(url).get()
            .header("Accept", "application/json")
            .build()
        try {
            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@use Result.failure(AuthUnreachable("学校那边回了 ${resp.code}"))
                }
                parseToken(body)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(AuthUnreachable("连不上学校：${e.message ?: e.javaClass.simpleName}"))
        }
    }

    /**
     * 校方会话是否仍有效。GET mobile/valid.do，身份字段与登录后业务接口一致。
     *
     * 官方把 `flag:false` 当未登录处理；`data.valid` 是字符串 `"true"` 才算有效。
     * 网络失败返回 [AuthUnreachable]，调用方不能据此清会话——一次断网不代表 token 失效。
     */
    suspend fun validToken(identity: SchoolIdentity): Result<Boolean> {
        if (identity.accessToken.isBlank() || identity.userCode.isBlank()) {
            return Result.success(false)
        }
        val root = getRoot(
            "$AUTH_BASE/mobile/valid.do",
            School.identityFields(identity),
        ).getOrElse { return Result.failure(it) }
        if (!root.optBoolean("flag", false)) return Result.success(false)
        val valid = root.optJSONObject("data")?.optString("valid").orEmpty()
        return Result.success(valid.trim() == "true")
    }

    /**
     * 通知校方注销当前 token。GET mobile/logout.do。
     *
     * 官方在响应后清本地 token；本地退出不能等这一发——调用方应限时并忽略失败。
     */
    suspend fun logout(identity: SchoolIdentity): Result<Unit> {
        val root = getRoot(
            "$AUTH_BASE/mobile/logout.do",
            School.identityFields(identity),
        ).getOrElse { return Result.failure(it) }
        if (!root.optBoolean("flag", false)) {
            return Result.failure(AuthRejected(root.optString("msg").ifBlank { "退出登录失败" }))
        }
        return Result.success(Unit)
    }

    /**
     * 实践平台登录状态。POST http://ims.aiit.edu.cn/sxxxMobile/find.do。
     *
     * 官方这一条专用 addCommonParamsNew：字段名是 `"userCode "`（末尾有空格），
     * 且不带 userId/appId。响应 `data.sxxx == "1"` 才算已登录。
     */
    suspend fun getLoginStatus(identity: SchoolIdentity): Result<ServiceLoginStatus> {
        val fields = listOf(
            "userCode " to identity.userCode,
            "_userCode" to identity.userCode,
            "_userName" to School.enc(identity.userName),
            "_userType" to identity.userType,
            "access_token" to identity.accessToken,
        )
        val root = postRoot("http://ims.aiit.edu.cn/sxxxMobile/find.do", fields)
            .getOrElse { return Result.failure(it) }
        if (!root.optBoolean("flag", false)) {
            return Result.failure(AuthRejected(root.optString("msg").ifBlank { "查询登录状态失败" }))
        }
        val data = root.opt("data")
        val raw = when (data) {
            is JSONObject -> data.optString("sxxx")
            is String -> data
            else -> ""
        }
        val message = root.optString("msg").ifBlank {
            (data as? JSONObject)?.optString("msg").orEmpty()
        }
        return Result.success(ServiceLoginStatus(active = raw.trim() == "1", message = message))
    }

    /**
     * 用本机记住的明文口令换 UAA C ticket。POST zhxy-new-scps/appService/getWelcomeUaacTicket.do。
     *
     * 官方存的就是登录口令明文，换票时原样发；这里同样不加密、不落盘。
     * 响应 `data` 直接是 ticket 字符串。调用方拼到服务 URL 的 `?ticket=` 后再打开 H5。
     */
    suspend fun getWelcomeUaacTicket(identity: SchoolIdentity, password: String): Result<String> {
        if (password.isBlank()) return Result.failure(AuthRejected("本机没有可用的登录口令"))
        val fields = School.identityFields(identity) + ("password" to password)
        val root = postRoot(
            "https://in.aiit.edu.cn/zhxy-new-scps/appService/getWelcomeUaacTicket.do",
            fields,
        ).getOrElse { return Result.failure(it) }
        if (!root.optBoolean("flag", false)) {
            return Result.failure(AuthRejected(root.optString("msg").ifBlank { "换票失败" }))
        }
        val ticket = when (val data = root.opt("data")) {
            is String -> data
            is JSONObject -> data.optString("ticket")
            else -> ""
        }
        if (ticket.isBlank()) return Result.failure(AuthUnreachable("没拿到 ticket：回来的结构不对"))
        return Result.success(ticket)
    }

    private suspend fun getRoot(url: String, fields: List<Pair<String, String>>): Result<JSONObject> =
        withContext(Dispatchers.IO) {
            val target = url.toHttpUrlBuilder().apply {
                fields.forEach { (k, v) -> addQueryParameter(k, v) }
            }.build()
            executeRoot(
                Request.Builder().url(target).get()
                    .header("Accept", "application/json")
                    .build()
            )
        }

    private suspend fun postRoot(url: String, fields: List<Pair<String, String>>): Result<JSONObject> =
        withContext(Dispatchers.IO) {
            val form = FormBody.Builder().apply {
                fields.forEach { (k, v) -> add(k, v) }
            }.build()
            executeRoot(
                Request.Builder().url(url).post(form)
                    .header("Accept", "application/json")
                    .build()
            )
        }

    private fun executeRoot(request: Request): Result<JSONObject> = try {
        client.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return Result.failure(AuthUnreachable("学校那边回了 ${resp.code}"))
            }
            val root = runCatching { JSONObject(body) }.getOrNull()
                ?: return Result.failure(AuthUnreachable("回来的不是 JSON，可能被网关拦了"))
            Result.success(root)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(AuthUnreachable("连不上学校：${e.message ?: e.javaClass.simpleName}"))
    }

    private suspend fun post(url: String, vararg fields: Pair<String, String>) = withContext(Dispatchers.IO) {
        val form = FormBody.Builder().apply { fields.forEach { (k, v) -> add(k, v) } }.build()
        val request = Request.Builder().url(url).post(form)
            .header("Accept", "application/json")
            .build()
        try {
            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    // 非 2xx 不算"学校否掉了口令"：网关/服务器的问题不该把记的口令擦掉
                    return@use Result.failure(AuthUnreachable("学校那边回了 ${resp.code}"))
                }
                parseToken(body)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(AuthUnreachable("连不上学校：${e.message ?: e.javaClass.simpleName}"))
        }
    }

    /**
     * 共享 token 解析：登录与短信验证码登录都走这一条。
     *
     * 三条铁律：
     * ① flag:false = 学校答了、说不行 → [AuthRejected]；
     * ② token 藏在 `data.token` 二层，结构不对或缺 access_token 一律 [AuthUnreachable]，
     *    **不算登录成功**；
     * ③ `userCode` 是服务器回的**规范学号**（不是提交的手机号）——
     *    缺失或字面量 "null" 不得当成功，且必须过 [AccountPolicy] 本机名单。
     */
    private fun parseToken(body: String): Result<TokenBundle> {
        val root = runCatching { JSONObject(body) }.getOrNull()
            ?: return Result.failure(AuthUnreachable("回来的不是 JSON，可能被网关拦了"))
        if (!root.optBoolean("flag", false)) {
            return Result.failure(AuthRejected(
                root.optString("msg").ifBlank { "账号或口令不对，或者要先改口令" }
            ))
        }
        val token = root.optJSONObject("data")?.optJSONObject("token")
            ?: return Result.failure(AuthUnreachable("没拿到 token：回来的结构不对"))
        val access = token.optString("access_token")
        if (access.isBlank()) {
            return Result.failure(AuthUnreachable("没拿到 token：回来的结构不对"))
        }
        val userCode = token.optString("userCode").trim()
        // 缺失或字面量 "null" 都不是合法学号，不能当成功落盘
        if (userCode.isBlank() || userCode == "null") {
            return Result.failure(AuthUnreachable("没拿到学号：回来的结构不对"))
        }
        if (AccountPolicy.isBlocked(userCode)) {
            return Result.failure(LocalBlocked(AccountPolicy.NOTICE))
        }
        return Result.success(
            TokenBundle(
                accessToken = access,
                refreshToken = token.optString("refresh_token"),
                userCode = userCode,
                userName = token.optString("userName"),
                userType = token.optString("userType", "1"),
                expiresInSeconds = token.optLong("expires_in", 28800L),
            )
        )
    }

    companion object {
        /** 大陆手机号：11 位、1[3-9] 开头、纯 ASCII 数字。前后空白先去掉再判。 */
        @JvmStatic
        fun isValidPhoneNumber(phoneNo: String): Boolean {
            val p = phoneNo.trim()
            return p.length == 11 && p[0] == '1' && p[1] in '3'..'9' && p.all { it in '0'..'9' }
        }

        /** 短信验证码：6 位纯 ASCII 数字。前后空白先去掉再判。 */
        @JvmStatic
        fun isValidVerificationCode(code: String): Boolean {
            val c = code.trim()
            return c.length == 6 && c.all { it in '0'..'9' }
        }
    }
}

private fun String.toHttpUrlBuilder() = okhttp3.HttpUrl.Builder().also {
    val u = this.toHttpUrl()
    it.scheme(u.scheme).host(u.host).port(u.port)
    u.pathSegments.filter { s -> s.isNotEmpty() }.forEach { s -> it.addPathSegment(s) }
}
