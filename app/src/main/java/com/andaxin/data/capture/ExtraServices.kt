package com.andaxin.data.capture

import android.util.Base64
import com.andaxin.core.net.Http
import com.andaxin.core.store.KeystoreVault
import com.andaxin.core.store.SessionStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLEncoder
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray
import org.json.JSONObject

/**
 * 原版里没有走统一 59 接口的那几套服务：实践管理、课堂考勤、AI 助手和体育扫码。
 *
 * 这几套都有各自的登录/token，不能直接拿主站 access_token 混用：
 * - 实践管理、课堂考勤：先用学号 + RSA 后的密码换 token；
 * - AI 助手：独立账号体系，登录拿 access_token；
 * - 体育扫码：靠体育 H5 传下来的 exerciseId/memberId 上下文，身份仍走现有 H5 身份字段。
 */
class ExtraServices(
    private val school: School,
    private val session: SessionStore,
    private val vault: KeystoreVault,
) {
    private val client = Http.client.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private var practiceToken: String? = null
    private var classroomToken: String? = null
    private var aiToken: String? = null
    private var aiRefreshToken: String? = null

    /** AI 助手图片/文件基地址：api/file/{id}。 */
    fun aiFileUrl(id: String): String =
        "https://in.aiit.edu.cn/intell-service/api/file/" + id

    // ---------------------------------------------------------------- 实践管理

    data class PracticeRecord(
        val id: String,
        val date: String,
        val type: String,
        val status: String,
        val time: String,
    )

    data class PracticeAddress(
        val currentTime: String,
        val signNum: Int,
        val shouldNum: Int,
        val avgNum: Double,
        val range: Int,
        val type: Int,
        val addresses: List<String>,
    )

    data class PracticeAttendance(
        val id: String,
        val auditResult: String,
        val auditAdvice: String,
        val appealExplain: String,
        val documents: List<String>,
    )

    suspend fun practiceLogin(): Result<String> = runCatching { practiceSession() }

    suspend fun practiceRecords(xh: String = ""): Result<List<PracticeRecord>> = runCatching {
        val fields = if (xh.isBlank()) emptyList() else listOf("xh" to xh)
        val root = school.post("http://ims.aiit.edu.cn/signMobile/getSignStuReport.do", *fields.toTypedArray()).getOrThrow()
        val rows = root.optJSONArray("rows") ?: runCatching { JSONArray(root.optString("rows")) }.getOrElse { JSONArray() }
        (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }.map { o ->
            PracticeRecord(
                id = o.optString("id"),
                date = o.optString("attendanceDate"),
                type = o.optString("attendanceType"),
                status = o.optString("firstAttendanceStatus"),
                time = o.optString("firstAttendanceTime"),
            )
        }
    }

    suspend fun practiceAddress(): Result<PracticeAddress> = runCatching {
        val root = school.post("http://ims.aiit.edu.cn/signMobile/querySignAdress.do").getOrThrow()
        val data = root.optJSONObject("data") ?: JSONObject()
        val array = data.optJSONArray("address") ?: data.optJSONArray("addressList") ?: JSONArray()
        val addresses = (0 until array.length()).mapNotNull { i ->
            when (val item = array.opt(i)) {
                is String -> item
                is JSONObject -> item.optString("address").ifBlank { item.toString() }
                else -> null
            }
        }
        PracticeAddress(
            currentTime = data.optString("currentTime"),
            signNum = data.optInt("signNum"),
            shouldNum = data.optInt("shouldNum"),
            avgNum = data.optDouble("avgNum", 0.0),
            range = data.optInt("range"),
            type = data.optInt("type"),
            addresses = addresses,
        )
    }

    suspend fun practiceDetail(id: String, appealState: String = ""): Result<PracticeAttendance> = runCatching {
        val fields = if (appealState.isBlank()) listOf("id" to id) else listOf("id" to id, "state" to appealState)
        val root = school.post("http://ims.aiit.edu.cn/signMobile/getSignAttendance.do", *fields.toTypedArray()).getOrThrow()
        val sign = root.optJSONObject("data")?.optJSONObject("sign") ?: JSONObject()
        val docs = sign.optJSONArray("docList") ?: JSONArray()
        PracticeAttendance(
            id = id,
            auditResult = sign.optString("auditResult"),
            auditAdvice = sign.optString("auditAdvice"),
            appealExplain = sign.optString("appealExplain"),
            documents = (0 until docs.length()).mapNotNull { i ->
                val d = docs.optJSONObject(i) ?: return@mapNotNull null
                d.optString("path").ifBlank { d.optString("fileUrl").ifBlank { d.optString("url") } }
            },
        )
    }

    /** 补签申诉：原版 KaoqinResonActivity 的 saveSign.do，signDate 是记录 id。 */
    suspend fun practiceSaveSign(
        signDate: String,
        explain: String,
        signAddressName: String,
        doc: String = "",
    ): Result<Unit> = runCatching {
        if (signDate.isBlank() || explain.isBlank() || signAddressName.isBlank()) {
            error("补签日期、缘由和签到地址都要填")
        }
        school.post(
            "http://ims.aiit.edu.cn/signMobile/saveSign.do",
            "signDate" to signDate,
            "explain" to explain,
            "signAddressName" to signAddressName,
            "doc" to doc.ifBlank { " " },
        ).getOrThrow()
        Unit
    }

    /** 实践平台版本查询；同时验证 tokensMobile/login.do 换到的 token 还能用。 */
    suspend fun practiceVersion(): Result<String> = runCatching {
        val root = call(
            "http://ims.aiit.edu.cn/xsxxMobile/getVersion.do",
            listOf("token" to practiceSession(), "type" to "1"),
        ).getOrThrow()
        val data = root.optJSONObject("data") ?: root
        data.optString("versionNo").ifBlank { data.optString("version") }
    }

    /** 实践管理附件上传：token 走表单字段，file 是文件字段。 */
    suspend fun practiceUpload(file: File): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val token = practiceSession()
            val media = when (file.extension.lowercase()) {
                "png" -> "image/png".toMediaType()
                "webp" -> "image/webp".toMediaType()
                else -> "image/jpeg".toMediaType()
            }
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("token", token)
                .addFormDataPart("file", file.name, file.asRequestBody(media))
                .build()
            val request = Request.Builder()
                .url("http://ims.aiit.edu.cn/fileMobile/upload.do")
                .post(body)
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("服务器回了 " + resp.code)
                val root = JSONObject(text)
                if (!root.optBoolean("flag", false)) error(root.optString("msg").ifBlank { "附件上传失败" })
                val rows = root.optJSONArray("rows") ?: JSONArray()
                val first = rows.optJSONObject(0)
                first?.optString("path").orEmpty().ifBlank { first?.optString("fileUrl").orEmpty() }
            }
        }
    }

    /** 实践管理视频通话记录：callMobile/save.do。 */
    suspend fun practiceSaveCall(
        to: String,
        confrId: String,
        startTime: String,
        endTime: String,
        userType: String = "1",
    ): Result<Unit> = runCatching {
        if (to.isBlank() || confrId.isBlank()) error("对方账号和会议号都要填")
        val me = school.userCode()
        if (me.isBlank()) error("还没登录")
        val token = practiceSession()
        call(
            "http://ims.aiit.edu.cn/callMobile/save.do",
            listOf("to" to to, "me" to me, "confrId" to confrId, "startTime" to startTime,
                "startEnd" to endTime, "userType" to userType, "token" to token),
        ).getOrThrow()
        Unit
    }

    private suspend fun practiceSession(): String {
        practiceToken?.takeIf { it.isNotBlank() }?.let { return it }
        val code = school.userCode()
        if (code.isBlank()) error("还没登录，这一屏要校方数据")
        val password = passwordPlain() ?: error("本机没有保存的登录口令")
        val root = call(
            "http://ims.aiit.edu.cn/tokensMobile/login.do",
            listOf("userCode" to code, "password" to rsa(password)),
        ).getOrThrow()
        val data = root.optJSONObject("data") ?: root
        val raw = data.optString("token").ifBlank { data.optString("accessToken") }
        if (raw.isBlank()) error(root.optString("msg").ifBlank { "实践平台没给 token" })
        val token = if (raw.contains("_")) raw else code + "_" + raw
        practiceToken = token
        return token
    }

    // ---------------------------------------------------------------- 课堂考勤

    data class AttendanceActivity(
        val id: String,
        val name: String,
        val date: String,
        val status: String,
        val extra: String,
    )

    suspend fun classroomLogin(): Result<String> = runCatching { classroomSession() }

    suspend fun classroomBaseInfo(): Result<JSONObject> = runCatching {
        val root = classroomCall("getStudentBaseInfo.do").getOrThrow()
        root.optJSONObject("data") ?: root
    }

    suspend fun classroomSchedule(): Result<JSONObject> = runCatching {
        val root = classroomCall("getScheduleDetailInfo.do").getOrThrow()
        root.optJSONObject("data") ?: root
    }

    suspend fun classroomActivities(state: String = "", date: String = ""): Result<List<AttendanceActivity>> =
        runCatching { parseActivities(classroomCall("queryActivityByStudent.do", stateToField(state), "date" to date).getOrThrow()) }

    suspend fun classroomRecords(state: String = "", date: String = ""): Result<List<AttendanceActivity>> =
        runCatching { parseActivities(classroomCall("getAttendanceRecord.do", stateToField(state), "date" to date).getOrThrow()) }

    suspend fun classroomNoSign(): Result<List<AttendanceActivity>> =
        runCatching { parseActivities(classroomCall("queryActivityNoSign.do").getOrThrow()) }

    suspend fun classroomAttendanceInfo(qrCode: String): Result<JSONObject> = runCatching {
        val root = classroomCall("getAttendanceInfo.do", "qrCode" to qrCode).getOrThrow()
        root.optJSONObject("data") ?: root
    }

    suspend fun classroomAttendanceSum(qrCode: String): Result<JSONObject> = runCatching {
        val root = classroomCall("getAttendanceSum.do", "qrCode" to qrCode).getOrThrow()
        root.optJSONObject("data") ?: root
    }

    suspend fun classroomAddress(): Result<JSONObject> = runCatching {
        val token = classroomSession()
        call(
            "https://kq.aiit.edu.cn/signMobile/querySignAdress.do",
            listOf("token" to token),
            get = true,
        ).getOrThrow().optJSONObject("data") ?: JSONObject()
    }

    /** 课堂考勤提交：saveAttendanceDetail.do。 */
    suspend fun classroomSaveAttendance(
        id: String,
        type: String = "1",
        verificationCode: String = "",
        attendanceNum: String = "",
    ): Result<String> = runCatching {
        val token = classroomSession()
        val root = call(
            "https://kq.aiit.edu.cn/studentMobile/saveAttendanceDetail.do",
            listOf("token" to token, "id" to id, "type" to type,
                "verificationCode" to verificationCode, "attendanceNum" to attendanceNum),
            get = true,
        ).getOrThrow()
        val data = root.optJSONObject("data") ?: root
        val typeVal = data.optString("type")
        if (typeVal == "1") "签到成功" else root.optString("msg").ifBlank { "签到结果：" + typeVal }
    }

    private suspend fun classroomSession(): String {
        classroomToken?.takeIf { it.isNotBlank() }?.let { return it }
        val code = school.userCode()
        if (code.isBlank()) error("还没登录，这一屏要校方数据")
        val password = passwordPlain() ?: error("本机没有保存的登录口令")
        val root = call(
            "https://in.aiit.edu.cn/zhxy-information/mobile/getToken.do",
            listOf("userCode" to code, "password" to rsa(password)),
        ).getOrThrow()
        val data = root.optJSONObject("data") ?: root
        val raw = data.optString("token").ifBlank { data.optString("access_token") }
        if (raw.isBlank()) error(root.optString("msg").ifBlank { "课堂考勤没给 token" })
        val token = if (raw.contains("_")) raw else code + "_" + raw
        classroomToken = token
        return token
    }

    private suspend fun classroomCall(path: String, vararg fields: Pair<String, String>): Result<JSONObject> =
        runCatching {
            val token = classroomSession()
            call(
                "https://kq.aiit.edu.cn/studentMobile/" + path,
                listOf("token" to token) + fields.filter { it.second.isNotBlank() },
                get = true,
            ).getOrThrow()
        }

    private fun stateToField(state: String): Pair<String, String> =
        if (state.isBlank()) "" to "" else "zt" to state

    private fun parseActivities(root: JSONObject): List<AttendanceActivity> {
        val array = extractArray(root)
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            AttendanceActivity(
                id = o.optString("id").ifBlank { o.optString("activityId") },
                name = o.optString("activityName").ifBlank {
                    o.optString("name").ifBlank { o.optString("courseName").ifBlank { o.optString("title") } }
                },
                date = o.optString("date").ifBlank {
                    o.optString("signDate").ifBlank { o.optString("attendanceDate").ifBlank { o.optString("startTime") } }
                },
                status = o.optString("state").ifBlank {
                    o.optString("status").ifBlank { o.optString("zt").ifBlank { o.optString("attendanceStatus") } }
                },
                extra = o.optString("teacher").ifBlank {
                    o.optString("teacherName").ifBlank { o.optString("address").ifBlank { o.optString("className") } }
                },
            )
        }
    }

    // ---------------------------------------------------------------- AI 助手

    data class AiHome(
        val banners: List<String>,
        val faqs: List<String>,
        val schoolDate: String,
        val weather: String,
    )

    suspend fun aiLogin(): Result<String> = runCatching {
        aiToken?.takeIf { it.isNotBlank() }?.let { return@runCatching it }
        val code = school.userCode()
        if (code.isBlank()) error("还没登录，这一屏要校方数据")
        val password = passwordPlain() ?: error("本机没有保存的登录口令")
        val root = call(
            "https://in.aiit.edu.cn/intell-service/sys/login",
            listOf("userName" to code, "password" to password),
        ).getOrThrow()
        val data = root.optJSONObject("data") ?: root
        val token = data.optString("access_token").ifBlank { data.optString("token") }
        if (token.isBlank()) error(root.optString("message").ifBlank { root.optString("msg").ifBlank { "AI 助手没给 token" } })
        aiToken = token
        aiRefreshToken = data.optString("refresh_token")
        token
    }

    suspend fun aiHome(): Result<AiHome> = runCatching {
        aiLogin().getOrThrow()
        coroutineScope {
            val banners = async { runCatching { aiGet("homePage/banner.do") }.getOrNull() }
            val faqs = async { runCatching { aiGet("homePage/defaultFaq.do") }.getOrNull() }
            val date = async { runCatching { aiGet("homePage/schoolDate.do") }.getOrNull() }
            val weather = async { runCatching { aiGet("homePage/weather.do") }.getOrNull() }
            AiHome(
                banners = textList(banners.await(), "title", "name", "bt"),
                faqs = textList(faqs.await(), "question", "title", "name"),
                schoolDate = scalarText(date.await()),
                weather = scalarText(weather.await()),
            )
        }
    }

    suspend fun aiAsk(question: String): Result<String> = runCatching {
        val token = aiLogin().getOrThrow()
        val root = call(
            "https://in.aiit.edu.cn/intell-service/api/unknown/add.do",
            listOf("token" to token, "question" to question),
        ).getOrThrow()
        scalarText(root.opt("data")) .ifBlank { root.optString("message").ifBlank { "问题已提交" } }
    }

    suspend fun aiIntent(text: String): Result<String> = runCatching {
        val code = school.userCode()
        val root = call(
            "https://in.aiit.edu.cn/intell-service/tfidf/getIntentionResult",
            listOf("_userCode" to code, "content" to text),
        ).getOrThrow()
        scalarText(root.opt("data")).ifBlank { root.toString() }
    }

    suspend fun aiRefresh(): Result<String> = runCatching {
        val refresh = aiRefreshToken.orEmpty()
        if (refresh.isBlank()) return@runCatching aiLogin().getOrThrow()
        val root = call(
            "https://in.aiit.edu.cn/intell-service/sys/refresh",
            listOf("refreshToken" to refresh),
            get = true,
        ).getOrThrow()
        val data = root.optJSONObject("data") ?: root
        val token = data.optString("access_token").ifBlank { data.optString("token") }
        if (token.isBlank()) error("AI 助手没刷新出 token")
        aiToken = token
        data.optString("refresh_token").takeIf { it.isNotBlank() }?.let { aiRefreshToken = it }
        token
    }

    suspend fun aiTimetable(date: String = ""): Result<JSONObject> = runCatching {
        val token = aiLogin().getOrThrow()
        call(
            "https://in.aiit.edu.cn/intell-service/timetable/week.do",
            listOf("userCode" to school.userCode(), "date" to date, "token" to token),
            get = true,
        ).getOrThrow().optJSONObject("data") ?: JSONObject()
    }

    suspend fun aiExam(xn: String = "", xq: String = "", kcxz: String = ""): Result<JSONObject> = runCatching {
        val token = aiLogin().getOrThrow()
        call(
            "https://in.aiit.edu.cn/intell-service/exam/exam.do",
            listOf(
                "userCode" to school.userCode(),
                "xn" to xn,
                "xq" to xq,
                "kcxz" to kcxz,
                "token" to token,
            ),
            get = true,
        ).getOrThrow().optJSONObject("data") ?: JSONObject()
    }

    suspend fun aiCard(pageIndex: Int = 1, pageSize: Int = 10, date: String = ""): Result<JSONObject> = runCatching {
        val token = aiLogin().getOrThrow()
        call(
            "https://in.aiit.edu.cn/intell-service/campusCard/info.do",
            listOf(
                "userCode" to school.userCode(),
                "date" to date,
                "pageIndex" to pageIndex.toString(),
                "pageSize" to pageSize.toString(),
                "token" to token,
            ),
            get = true,
        ).getOrThrow().optJSONObject("data") ?: JSONObject()
    }

    suspend fun aiLogout(): Result<Unit> = runCatching {
        aiToken?.takeIf { it.isNotBlank() }?.let { token ->
            call("https://in.aiit.edu.cn/intell-service/sys/logout", listOf("token" to token))
        }
        aiToken = null
        aiRefreshToken = null
        Unit
    }

    private suspend fun aiGet(path: String): JSONObject {
        val token = aiToken.orEmpty()
        return call("https://in.aiit.edu.cn/intell-service/" + path, listOf("token" to token), get = true).getOrThrow()
    }

    /** 匿名文件上传（scpsFile/upload.do）的结果：H5 语音/附件桥要把 id 和两个地址一起回传给页面。 */
    data class ScpsUpload(val id: String, val imgUrl: String, val fileUrl: String)

    /** H5 录音桥 callAppRecord 用的匿名文件上传，字段名 uploadFile。 */
    suspend fun uploadScpsFile(file: File): Result<String> =
        uploadScpsFileResult(file).map { it.fileUrl.ifBlank { it.imgUrl.ifBlank { it.id } } }

    /** 同 [uploadScpsFile]，但保留 id/imgUrl/fileUrl 三个字段给 H5 回调。 */
    suspend fun uploadScpsFileResult(file: File): Result<ScpsUpload> = withContext(Dispatchers.IO) {
        runCatching {
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("uploadFile", file.name, file.asRequestBody("application/octet-stream".toMediaType()))
                .build()
            val request = Request.Builder()
                .url("https://in.aiit.edu.cn/zhxy-new-scps/scpsFile/upload.do")
                .post(body)
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("服务器回了 " + resp.code)
                val root = JSONObject(text)
                if (!root.optBoolean("flag", false)) error(root.optString("msg").ifBlank { "文件上传失败" })
                val data = root.optJSONObject("data") ?: JSONObject()
                ScpsUpload(
                    id = data.optString("id"),
                    imgUrl = data.optString("imgUrl"),
                    fileUrl = data.optString("fileUrl"),
                )
            }
        }
    }

    // ---------------------------------------------------------------- 体育扫码

    /** 体育个人自动签到：autoCheck.do。 */
    suspend fun sportsAutoCheck(
        qrCode: String, exerciseId: String, memberId: String,
        qrCodeTime: String = "", checkType: String = "",
    ): Result<String> = runCatching {
        val fields = mutableListOf(
            "qrCode" to qrCode, "qrCodeType" to "1",
            "exerciseId" to exerciseId, "memberId" to memberId,
        )
        if (qrCodeTime.isNotBlank()) fields += "qrCodeTime" to qrCodeTime
        if (checkType.isNotBlank()) fields += "checkType" to checkType
        val root = school.postH5("http://sports.aiit.edu.cn:8082/mobile/auto/autoCheck.do", *fields.toTypedArray()).getOrThrow()
        root.optString("result").ifBlank { root.optString("msg").ifBlank { "自动签到已提交" } }
    }

    /** 体育团体签到：groupCheck.do。 */
    suspend fun sportsGroupCheck(
        qrCode: String, exerciseId: String, memberId: String,
    ): Result<String> = runCatching {
        val root = school.postH5(
            "http://sports.aiit.edu.cn:8082/mobile/group/groupCheck.do",
            "qrCode" to qrCode, "qrCodeType" to "2",
            "exerciseId" to exerciseId, "memberId" to memberId,
        ).getOrThrow()
        root.optString("result").ifBlank { root.optString("msg").ifBlank { "团体签到已提交" } }
    }

    /** 体育扫码结果轮询：getQrcodeResult.do，data.hasResult==YES 表示成功。 */
    suspend fun sportsQrResult(timestamp: String): Result<String> = runCatching {
        val code = school.userCode()
        if (code.isBlank()) error("还没登录")
        val root = school.postH5(
            "http://sports.aiit.edu.cn:8082/mobile/qrcode/getQrcodeResult.do",
            "studentCode" to code, "timestamp" to timestamp,
        ).getOrThrow()
        val data = root.optJSONObject("data") ?: JSONObject()
        if (data.optString("hasResult", "") == "YES") "扫描结果已到" else root.optString("result").ifBlank { "等待扫码结果…（" + data.optString("hasResult") + "）" }
    }

    /** 体育服务器时间：getServerTime.do。 */
    suspend fun sportsServerTime(): Result<String> = runCatching {
        val root = school.postH5("http://sports.aiit.edu.cn:8082/mobile/time/getServerTime.do").getOrThrow()
        root.optString("data").ifBlank { root.optString("result").ifBlank { root.toString().take(200) } }
    }

    suspend fun sportsCheck(
        qrCode: String,
        qrCodeType: Int,
        exerciseId: String,
        memberId: String,
        qrCodeTime: String = "",
        checkType: String = "",
    ): Result<String> = runCatching {
        val path = if (qrCodeType == 2) "/mobile/group/checkQRCode.do" else "/mobile/auto/checkQRCode.do"
        val fields = mutableListOf(
            "qrCode" to qrCode,
            "qrCodeType" to qrCodeType.toString(),
            "exerciseId" to exerciseId,
            "memberId" to memberId,
        )
        if (qrCodeType == 1) {
            fields += "qrCodeTime" to qrCodeTime
            fields += "checkType" to checkType
        }
        val root = school.postH5("http://sports.aiit.edu.cn:8082" + path, *fields.toTypedArray()).getOrThrow()
        root.optString("result").ifBlank { root.optString("msg").ifBlank { "签到请求已提交" } }
    }

    // ---------------------------------------------------------------- 公共请求

    private suspend fun call(
        url: String,
        fields: List<Pair<String, String>>,
        get: Boolean = false,
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val builder = Request.Builder()
                .header("Accept", "application/json")
                .header("User-Agent", "okhttp/4.9.3")
            val request = if (get) {
                val httpUrl = url.toHttpUrl().newBuilder().apply {
                    fields.forEach { (key, value) -> addQueryParameter(key, value) }
                }.build()
                builder.url(httpUrl).get().build()
            } else {
                val form = FormBody.Builder().apply {
                    fields.forEach { (key, value) -> add(key, value) }
                }.build()
                builder.url(url).post(form).build()
            }
            client.newCall(request).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) return@use Result.failure(Exception("服务器回了 " + resp.code))
                val root = runCatching { JSONObject(text) }.getOrNull()
                    ?: return@use Result.failure(Exception("回来的不是 JSON，可能被网关拦了"))
                val flagOk = !root.has("flag") || root.optBoolean("flag", false)
                val code = root.optInt("code", 0)
                val codeOk = !root.has("code") || code == 0 || code == 1 || code in 200..299
                if (!flagOk || !codeOk) {
                    val msg = root.optString("msg").ifBlank {
                        root.optString("message").ifBlank { root.optString("result").ifBlank { "校方没有通过这次请求" } }
                    }
                    Result.failure(Exception(msg))
                } else {
                    Result.success(root)
                }
            }
        } catch (e: Exception) {
            Result.failure(Exception("连不上学校：" + (e.message ?: e.javaClass.simpleName)))
        }
    }

    private suspend fun passwordPlain(): String? {
        val blob = session.passwordBlob() ?: return null
        return vault.open(blob)
    }

    /** 原版 RSAUtils 用的同一把 1024 位公钥与 PKCS1 填充。 */
    private fun rsa(raw: String): String {
        val key = KeyFactory.getInstance("RSA").generatePublic(
            X509EncodedKeySpec(Base64.decode(RSA_PUBLIC_KEY, Base64.DEFAULT)),
        )
        val cipher = Cipher.getInstance("RSA/None/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val input = raw.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream()
        var offset = 0
        while (offset < input.size) {
            val size = minOf(117, input.size - offset)
            out.write(cipher.doFinal(input, offset, size))
            offset += size
        }
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun extractArray(root: JSONObject): JSONArray {
        return when (val data = root.opt("data")) {
            is JSONArray -> data
            is JSONObject -> data.optJSONArray("data") ?: data.optJSONArray("rows") ?: JSONArray()
            else -> root.optJSONArray("rows") ?: JSONArray()
        }
    }

    private fun textList(root: JSONObject?, vararg keys: String): List<String> {
        if (root == null) return emptyList()
        val array = extractArray(root)
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            keys.firstNotNullOfOrNull { key -> o.optString(key).takeIf { it.isNotBlank() } }
        }
    }

    private fun scalarText(value: Any?): String {
        return when (value) {
            null -> ""
            is JSONObject -> value.optString("content").ifBlank {
                value.optString("text").ifBlank { value.optString("weather").ifBlank { value.toString() } }
            }
            is JSONArray -> value.toString()
            else -> value.toString()
        }
    }

    companion object {
        private const val RSA_PUBLIC_KEY =
            "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQC8Zt/Ngbil9NG1Y0/8uZDIL5eRWWn3O9zlPBsVwDcgS2lQXNnZ5hl2CryGe9SbG4gUb1EO7cgizzQl8N1yYmVzwO4kcyOEtA1HHdBLjC8xvTOGL1G62j6nyOjJE3CMNyCDxEPHSYwuQVMzNko/kg5KyTrNSQt62hwRYbIK+BRwEQIDAQAB"
    }
}
