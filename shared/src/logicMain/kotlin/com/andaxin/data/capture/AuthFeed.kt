package com.andaxin.data.capture

import com.andaxin.core.net.Crypto
import com.andaxin.core.net.HttpBody
import com.andaxin.core.net.HttpCall
import com.andaxin.core.net.HttpEngine
import com.andaxin.core.net.HttpEngineConfig
import com.andaxin.core.net.appendQueryParams
import com.andaxin.core.net.createHttpEngine
import com.andaxin.core.json.JSONObject
import com.andaxin.core.store.SchoolIdentity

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

private const val SCPS_TICKET_URL = "https://in.aiit.edu.cn/zhxy-new-scps/appService/getWelcomeUaacTicket.do"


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
class AuthRejected(override val message: String) : Exception(message)

class AuthUnreachable(override val message: String) : Exception(message)

/** 本机策略不放行（shared 平移自 app AuthFeed 的同名异常；触发点后续接 AccountPolicy 时落）。 */
class LocalBlocked(override val message: String) : Exception(message)

/** getLoginStatus（sxxxMobile/find.do）的结果：`sxxx=="1"` 才算在册。 */
data class ServiceLoginStatus(val active: Boolean, val message: String = "")

class AuthFeed {

    private val engine: HttpEngine = createHttpEngine(
        HttpEngineConfig(connectTimeoutMs = 15_000, readTimeoutMs = 20_000),
    )

    suspend fun login(userCode: String, password: String): Result<TokenBundle> {
        // 加密这一步必须在 post 之前自己落进 Result 里。post 的 runCatching 只包得住 engine.execute，
        // 而参数是进函数之前就求值完的 —— iOS 那把公钥解析一抛，异常直接穿过 login 逃进
        // rememberCoroutineScope 起的协程，那层没人接，K/N 的默认处理器就 abort() 掉整个进程
        // （真机 AndaXin-2026-10-26-020009.ips 栈顶是 rsaEncryptPkcs1Base64，就是这么死的）。
        // 现在它变成一次 Result.failure，界面上走的是"学校那边不行"那条已有的提示分支。
        val sealed = runCatching { Crypto.encryptPassword(password) }.getOrElse { return Result.failure(it) }
        return post("$AUTH_BASE/mobile/getToken.do", "userCode" to userCode, "password" to sealed)
    }

    /**
     * 短信验证码登录：同一个 `getToken.do`，但 password 这一格是**明文验证码**（不走 RSA），
     * 另带 `loginType=verificationCode` 告诉学校这格是码不是口令（官方 RemoteDataSource.smsLogin 同形）。
     * 响应解析与 [login] 共用 [post]，TokenBundle 形状一样。
     */
    suspend fun loginWithVerificationCode(phoneNo: String, code: String): Result<TokenBundle> =
        post(
            "$AUTH_BASE/mobile/getToken.do",
            "userCode" to phoneNo,
            "password" to code,
            "loginType" to "verificationCode",
        )

    /**
     * 发短信验证码（`mobile/sms.do`，GET + query `phoneNo`，无鉴权头）。
     * 实样 `{"data":{"sms":"true"},"flag":true,"rows":[]}`：flag:true 就是发了；
     * flag:false 是学校明说没发出去（号没绑过之类），转 AuthRejected 让界面说人话。
     */
    suspend fun requestVerificationCode(phoneNo: String): Result<Unit> {
        val root = rawGet("$AUTH_BASE/mobile/sms.do", listOf("phoneNo" to phoneNo))
            .getOrElse { return Result.failure(it) }
        if (!root.optBoolean("flag", false)) {
            return Result.failure(
                AuthRejected(root.optString("msg").ifBlank { "短信发送失败，请稍后重试" }),
            )
        }
        return Result.success(Unit)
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
    suspend fun refresh(refreshToken: String): Result<TokenBundle> = request(
        HttpCall(
            method = "GET",
            url = appendQueryParams(
                "$AUTH_BASE/mobile/refresh.do",
                listOf("refresh_token" to refreshToken),
            ),
            headers = listOf("Accept" to "application/json"),
        ),
    )

    /**
     * 服务端校验这把 access_token 还算不算活的（mobile/valid.do，GET + 身份 query）。
     * 响应 `{"flag":true,"data":{"valid":"true"}}` —— `data.valid` 是**字符串** "true" 才算有效；
     * `flag:false` 官方按未登录处理，这里回 false。网络失败回 failure，**不**当失效
     * （失效要靠服务端明说，别拿一次抖动把人登出）。
     */
    suspend fun validToken(identity: SchoolIdentity): Result<Boolean> {
        if (identity.accessToken.isBlank() || identity.userCode.isBlank()) return Result.success(false)
        val root = rawGet("$AUTH_BASE/mobile/valid.do", School.identityFields(identity))
            .getOrElse { return Result.failure(it) }
        if (!root.optBoolean("flag", false)) return Result.success(false)
        return Result.success(root.optJSONObject("data")?.optString("valid").orEmpty().trim() == "true")
    }

    /** 登出（mobile/logout.do，GET + 身份 query）。flag:false 是学校明说没过，转 AuthRejected。 */
    suspend fun logout(identity: SchoolIdentity): Result<Unit> {
        val root = rawGet("$AUTH_BASE/mobile/logout.do", School.identityFields(identity))
            .getOrElse { return Result.failure(it) }
        if (!root.optBoolean("flag", false)) {
            return Result.failure(AuthRejected(root.optString("msg").ifBlank { "登出没被学校接受" }))
        }
        return Result.success(Unit)
    }

    /**
     * 实践平台在册状态（POST http://ims.aiit.edu.cn/sxxxMobile/find.do）。
     * 官方 addCommonParamsNew：`"userCode "`（**末尾带空格**）、`_userCode`、`_userName`(enc)、
     * `_userType`、`access_token` —— 不带 userId/appId。响应 `data.sxxx=="1"` 打开实践平台，
     * 否则显示 msg。
     */
    suspend fun getLoginStatus(identity: SchoolIdentity): Result<ServiceLoginStatus> {
        val root = rawExecute(
            HttpCall(
                url = "http://ims.aiit.edu.cn/sxxxMobile/find.do",
                headers = listOf("Accept" to "application/json"),
                body = HttpBody.Form(
                    listOf(
                        "userCode " to identity.userCode,
                        "_userCode" to identity.userCode,
                        "_userName" to School.enc(identity.userName),
                        "_userType" to identity.userType,
                        "access_token" to identity.accessToken,
                    ),
                ),
            ),
        ).getOrElse { return Result.failure(it) }
        val data = root.optJSONObject("data")
        val active = data?.optString("sxxx") == "1"
        val message = root.optString("msg").ifBlank { data?.optString("msg").orEmpty() }
        return Result.success(ServiceLoginStatus(active, message))
    }

    /**
     * UAAC 换票（zhxy-new-scps/appService/getWelcomeUaacTicket.do）。
     * 表单是身份字段 + **明文口令**（官方就这么发的，本机密码保险柜里那份解开用）。
     * `data` 直接是 ticket 字符串，或 `data.ticket`；拿不到就是结构不对，别拼个空票进 URL。
     */
    suspend fun getWelcomeUaacTicket(identity: SchoolIdentity, password: String): Result<String> {
        if (password.isBlank()) return Result.failure(AuthRejected("本机没有可用的登录口令"))
        val root = rawExecute(
            HttpCall(
                url = SCPS_TICKET_URL,
                headers = listOf("Accept" to "application/json"),
                body = HttpBody.Form(School.identityFields(identity) + ("password" to password)),
            ),
        ).getOrElse { return Result.failure(it) }
        val data = root.opt("data")
        val ticket = when (data) {
            is String -> data
            is JSONObject -> data.optString("ticket")
            else -> ""
        }
        return if (ticket.isBlank()) {
            Result.failure(AuthUnreachable("没拿到 ticket：回来的结构不对"))
        } else {
            Result.success(ticket)
        }
    }

    private suspend fun rawGet(url: String, fields: List<Pair<String, String>>): Result<JSONObject> =
        rawExecute(
            HttpCall(
                method = "GET",
                url = appendQueryParams(url, fields),
                headers = listOf("Accept" to "application/json"),
            ),
        )

    /** 只看 HTTP 与 JSON 两层，信封（flag/msg）留给各方法按自己那套接口的语义判。 */
    private suspend fun rawExecute(call: HttpCall): Result<JSONObject> {
        val resp = try {
            engine.execute(call)
        } catch (e: Exception) {
            return Result.failure(AuthUnreachable("连不上学校：" + (e.message ?: e::class.simpleName)))
        }
        if (!resp.isSuccessful) return Result.failure(AuthUnreachable("学校那边回了 " + resp.status))
        return runCatching { JSONObject(resp.bodyText) }.fold(
            onSuccess = { Result.success(it) },
            onFailure = { Result.failure(AuthUnreachable("回来的不是 JSON，可能被网关拦了")) },
        )
    }
    private suspend fun post(url: String, vararg fields: Pair<String, String>): Result<TokenBundle> =
        request(
            HttpCall(
                url = url,
                headers = listOf("Accept" to "application/json"),
                body = HttpBody.Form(fields.toList()),
            ),
        )

    private suspend fun request(call: HttpCall): Result<TokenBundle> {
        val reply = runCatching { engine.execute(call) }
        return try {
            val resp = reply.getOrThrow()
            val body = resp.bodyText
            if (!resp.isSuccessful) {
                // 非 2xx 不算"学校否掉了口令"：网关/服务器的问题不该把记住的口令擦掉
                return Result.failure(AuthUnreachable("学校那边回了 ${resp.status}"))
            }
            val root = runCatching { JSONObject(body) }.getOrNull()
                ?: return Result.failure(AuthUnreachable("回来的不是 JSON，可能被网关拦了"))
            // flag:false 就是学校自己的"不行"。空 POST 也回这个形状（`{"flag":false,"code":"S9999999"}`，
            // 10-19 现打），但它不带 msg —— 没 msg 不等于没答，照样按否掉处理。
            if (!root.optBoolean("flag", false)) {
                return Result.failure(
                    AuthRejected(
                        root.optString("msg").ifBlank { "账号或口令不对，或者要先改口令" }
                    )
                )
            }
            // token 在 data.token 这一层，只钻根节点会静默拿到空
            val token = root.optJSONObject("data")?.optJSONObject("token")
                ?: return Result.failure(AuthUnreachable("没拿到 token：回来的结构不对"))
            val access = token.optString("access_token")
            if (access.isBlank()) {
                return Result.failure(AuthRejected("账号或口令不对，或者要先改口令"))
            }
            Result.success(
                TokenBundle(
                    accessToken = access,
                    refreshToken = token.optString("refresh_token"),
                    userCode = token.optString("userCode"),
                    userName = token.optString("userName"),
                    userType = token.optString("userType", "1"),
                    expiresInSeconds = token.optLong("expires_in", 28800L),
                )
            )
        } catch (e: Exception) {
            Result.failure(AuthUnreachable("连不上学校：" + (e.message ?: e::class.simpleName)))
        }
    }

    companion object {
        /** 官方版绑定的手机号：11 位、1 开头、第二位 3-9、其余全数字。 */
        fun isValidPhoneNumber(phone: String): Boolean {
            if (phone.length != 11) return false
            if (phone[0] != '1' || phone[1] !in '3'..'9') return false
            return phone.all { it in '0'..'9' }
        }

        /** 短信码：6 位数字。 */
        fun isValidVerificationCode(code: String): Boolean =
            code.length == 6 && code.all { it in '0'..'9' }
    }
}