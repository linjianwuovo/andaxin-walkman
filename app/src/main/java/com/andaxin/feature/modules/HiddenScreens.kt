package com.andaxin.feature.modules

import androidx.compose.foundation.layout.Row
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.andaxin.app.LocalAppGraph
import com.andaxin.core.design.Gap
import com.andaxin.core.design.LocalInk
import com.andaxin.core.design.SecondaryActionButton
import com.andaxin.core.design.SecondaryTextField
import com.andaxin.core.design.Type
import com.andaxin.core.design.appearanceError
import com.andaxin.data.capture.ExtraServices
import com.andaxin.feature.brief.ScaffoldPage
import com.andaxin.feature.web.encodeUrl
import com.andaxin.shell.Chip
import com.andaxin.shell.Labeled
import com.andaxin.shell.RowLine
import com.andaxin.shell.SectionTitle
import com.andaxin.shell.Sheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import org.json.JSONObject

private fun openWeb(open: (String) -> Unit, url: String) {
    if (url.isNotBlank()) open("web/" + encodeUrl(url))
}

@Composable
private fun Note(text: String?, bad: Boolean = false) {
    if (text.isNullOrBlank()) return
    val ink = LocalInk.current
    Text(
        text = text,
        fontSize = Type.meta,
        color = if (bad) appearanceError() else ink.muted,
        modifier = Modifier.fillMaxWidth().padding(vertical = Gap.xs),
    )
}

private fun field(o: JSONObject?, vararg keys: String): String {
    if (o == null) return ""
    for (key in keys) {
        val value = o.optString(key)
        if (value.isNotBlank() && value != "null") return value
    }
    return ""
}

private fun summary(o: JSONObject?): String {
    if (o == null) return ""
    val keys = o.keys().asSequence().take(10).toList()
    return keys.joinToString("  ·  ") { key ->
        val value = o.optString(key)
        if (value.length > 60) value.take(60) + "…" else key + "=" + value
    }
}

/** 实践管理：原版 ims.aiit.edu.cn 的签到记录、签到地址、申诉详情。 */
@Composable
fun PracticeScreen(open: (String) -> Unit, onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val scope = rememberCoroutineScope()
    val ink = LocalInk.current
    var records by remember { mutableStateOf<List<ExtraServices.PracticeRecord>?>(null) }
    var address by remember { mutableStateOf<ExtraServices.PracticeAddress?>(null) }
    var detail by remember { mutableStateOf<ExtraServices.PracticeAttendance?>(null) }
    var why by remember { mutableStateOf("") }
    var version by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var appealId by remember { mutableStateOf("") }
    var appealWhy by remember { mutableStateOf("") }
    var appealAddress by remember { mutableStateOf("") }
    var appealNote by remember { mutableStateOf("") }
    var appealBusy by remember { mutableStateOf(false) }

    suspend fun load() {
        busy = true
        why = ""
        graph.extra.practiceRecords().onSuccess {
            records = it
        }.onFailure {
            records = emptyList()
            why = it.message ?: "签到记录没拉到"
        }
        address = graph.extra.practiceAddress().getOrNull()
        version = graph.extra.practiceVersion().getOrDefault("")
        busy = false
    }

    LaunchedEffect(Unit) { load() }

    ScaffoldPage("实践签到", onBack, onRefresh = { load() }) {
        Note(if (busy) "正在换实践平台 token…" else version.takeIf { it.isNotBlank() }?.let { "实践平台版本 " + it })
        Note(why, bad = true)

        val a = address
        if (a != null) {
            SectionTitle("签到概览")
            Sheet {
                Labeled("可签到", a.signNum.toString() + " / " + a.shouldNum)
                Labeled("平均签到", a.avgNum.toString())
                Labeled("签到范围", a.range.toString() + " 米")
                Labeled("服务器时间", a.currentTime)
                if (a.addresses.isNotEmpty()) Labeled("签到地址", a.addresses.joinToString("；"))
            }
        }

        SectionTitle("签到记录")
        val list = records
        if (list == null) {
            Note("正在加载…")
        } else if (list.isEmpty()) {
            Note("没有签到记录")
        } else {
            list.forEach { r ->
                RowLine(
                    title = r.date.ifBlank { "未知日期" },
                    sub = listOf(r.type, r.status).filter { it.isNotBlank() }.joinToString(" · "),
                    right = r.time,
                    onClick = {
                        scope.launch {
                            detail = graph.extra.practiceDetail(r.id).getOrNull()
                            appealId = r.id
                            if (detail == null) why = "签到详情没拉到"
                        }
                    },
                )
            }
        }

        detail?.let { d ->
            SectionTitle("记录详情")
            Sheet {
                Labeled("审核结果", d.auditResult)
                Labeled("审核意见", d.auditAdvice)
                Labeled("申诉说明", d.appealExplain)
                if (d.documents.isNotEmpty()) Labeled("附件", d.documents.joinToString("；"))
            }
        }

        SectionTitle("补签申诉")
        SecondaryTextField(value = appealId, onValueChange = { appealId = it }, placeholder = "签到记录 id（点上面记录自动带入）")
        SecondaryTextField(value = appealWhy, onValueChange = { appealWhy = it }, placeholder = "未打卡缘由")
        SecondaryTextField(value = appealAddress, onValueChange = { appealAddress = it }, placeholder = "签到地址名称（querySignAdress 返回）")
        SecondaryActionButton(
            onClick = {
                if (appealId.isBlank() || appealWhy.isBlank() || appealAddress.isBlank()) {
                    appealNote = "记录 id、缘由和签到地址都要填"; return@SecondaryActionButton
                }
                appealBusy = true
                scope.launch {
                    graph.extra.practiceSaveSign(appealId, appealWhy, appealAddress).onSuccess {
                        appealNote = "补签申请已提交"
                    }.onFailure { appealNote = it.message ?: "提交失败" }
                    appealBusy = false
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !appealBusy,
        ) { Text(if (appealBusy) "正在提交…" else "提交补签申诉") }
        Note(appealNote)

        SectionTitle("附件上传")
        val ctx = LocalContext.current
        var uploadNote by remember { mutableStateOf("") }
        var uploadWhy by remember { mutableStateOf("") }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                uploadWhy = ""
                val file = File(ctx.cacheDir, "practice-upload-" + System.currentTimeMillis())
                runCatching {
                    withContext(Dispatchers.IO) {
                        ctx.contentResolver.openInputStream(uri)?.use { input ->
                            file.outputStream().use { output -> input.copyTo(output) }
                        }
                    }
                }.onFailure { uploadWhy = it.message ?: "文件读不出来"; return@launch }
                graph.extra.practiceUpload(file).onSuccess { uploadNote = it.ifBlank { "上传成功，但服务器没给路径" } }
                    .onFailure { uploadWhy = it.message ?: "上传失败" }
            }
        }
        SecondaryActionButton(onClick = { picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
            Text("选择图片上传到实践平台")
        }
        Note(uploadNote)
        Note(uploadWhy, bad = true)

        SectionTitle("视频通话记录")
        var callTo by remember { mutableStateOf("") }
        var callConfr by remember { mutableStateOf("") }
        var callStart by remember { mutableStateOf("") }
        var callEnd by remember { mutableStateOf("") }
        var callNote by remember { mutableStateOf("") }
        SecondaryTextField(value = callTo, onValueChange = { callTo = it }, placeholder = "对方账号 to")
        SecondaryTextField(value = callConfr, onValueChange = { callConfr = it }, placeholder = "会议号 confrId")
        SecondaryTextField(value = callStart, onValueChange = { callStart = it }, placeholder = "开始时间 startTime")
        SecondaryTextField(value = callEnd, onValueChange = { callEnd = it }, placeholder = "结束时间 startEnd")
        SecondaryActionButton(
            onClick = {
                if (callTo.isBlank() || callConfr.isBlank()) { callNote = "对方账号和会议号都要填"; return@SecondaryActionButton }
                scope.launch {
                    graph.extra.practiceSaveCall(callTo, callConfr, callStart, callEnd)
                        .onSuccess { callNote = "通话记录已保存" }
                        .onFailure { callNote = it.message ?: "保存失败" }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("保存通话记录") }
        Note(callNote)

        SectionTitle("原版入口")
        RowLine("实践管理 H5", sub = "ims.aiit.edu.cn · 学生首页", onClick = { openWeb(open, "https://ims.aiit.edu.cn/dist/index.html#/student/index?isFirst=") })
    }
}

/** 课堂考勤：kq.aiit.edu.cn 的课程、待签到活动、考勤记录与扫码查询。 */
@Composable
fun ClassroomScreen(open: (String) -> Unit, onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val ink = LocalInk.current
    val scope = rememberCoroutineScope()
    var base by remember { mutableStateOf<JSONObject?>(null) }
    var schedule by remember { mutableStateOf<JSONObject?>(null) }
    var activities by remember { mutableStateOf<List<ExtraServices.AttendanceActivity>>(emptyList()) }
    var noSign by remember { mutableStateOf<List<ExtraServices.AttendanceActivity>>(emptyList()) }
    var records by remember { mutableStateOf<List<ExtraServices.AttendanceActivity>>(emptyList()) }
    var address by remember { mutableStateOf<JSONObject?>(null) }
    var qr by remember { mutableStateOf("") }
    var qrInfo by remember { mutableStateOf<JSONObject?>(null) }
    var qrSum by remember { mutableStateOf<JSONObject?>(null) }
    var why by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    suspend fun load() {
        busy = true
        why = ""
        base = graph.extra.classroomBaseInfo().getOrNull()
        schedule = graph.extra.classroomSchedule().getOrNull()
        activities = graph.extra.classroomActivities().getOrDefault(emptyList())
        noSign = graph.extra.classroomNoSign().getOrDefault(emptyList())
        records = graph.extra.classroomRecords().getOrDefault(emptyList())
        address = graph.extra.classroomAddress().getOrNull()
        busy = false
    }

    LaunchedEffect(Unit) { load() }

    ScaffoldPage("课堂考勤", onBack, onRefresh = { load() }) {
        Note(if (busy) "正在换课堂考勤 token…" else "")
        Note(why, bad = true)

        SectionTitle("学生信息")
        Sheet {
            Labeled("姓名", field(base, "xm", "name", "studentName"))
            Labeled("学号", field(base, "xh", "userCode", "studentCode"))
            Labeled("班级", field(base, "bjmc", "className", "class"))
            Labeled("学院", field(base, "yx", "college", "department"))
        }

        SectionTitle("我的活动")
        if (activities.isEmpty()) Note("暂无活动") else activities.take(12).forEach { a ->
            RowLine(a.name.ifBlank { "未命名活动" }, sub = listOf(a.date, a.extra).filter { it.isNotBlank() }.joinToString(" · "), right = a.status)
        }

        SectionTitle("待签到活动")
        if (noSign.isEmpty()) Note("暂无待签到活动") else noSign.take(12).forEach { a ->
            RowLine(a.name.ifBlank { "未命名活动" }, sub = a.date, right = a.status)
        }

        address?.let {
            SectionTitle("考勤地址")
            Sheet { Labeled("返回", summary(it)) }
        }

        SectionTitle("考勤记录")
        if (records.isEmpty()) Note("暂无考勤记录") else records.take(12).forEach { a ->
            RowLine(a.name.ifBlank { "未命名活动" }, sub = a.date, right = a.status)
        }

        SectionTitle("扫码查询")
        SecondaryTextField(value = qr, onValueChange = { qr = it }, placeholder = "输入或粘贴签到二维码内容")
        SecondaryActionButton(
            onClick = {
                if (qr.isBlank()) { why = "先填二维码内容"; return@SecondaryActionButton }
                scope.launch {
                    qrInfo = graph.extra.classroomAttendanceInfo(qr).getOrNull()
                    qrSum = graph.extra.classroomAttendanceSum(qr).getOrNull()
                    if (qrInfo == null && qrSum == null) why = "考勤信息没查到"
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("查询考勤信息") }
        qrInfo?.let { SectionTitle("签到明细"); Sheet { Labeled("返回", summary(it)) } }
        qrSum?.let { SectionTitle("签到汇总"); Sheet { Labeled("返回", summary(it)) } }

        SectionTitle("提交考勤")
        var saveId by remember { mutableStateOf("") }
        var saveType by remember { mutableStateOf("1") }
        var saveCode by remember { mutableStateOf("") }
        var saveNum by remember { mutableStateOf("") }
        var saveNote by remember { mutableStateOf("") }
        SecondaryTextField(value = saveId, onValueChange = { saveId = it }, placeholder = "签到记录 id")
        SecondaryTextField(value = saveType, onValueChange = { saveType = it }, placeholder = "类型 type（默认 1）")
        SecondaryTextField(value = saveCode, onValueChange = { saveCode = it }, placeholder = "验证码 verificationCode")
        SecondaryTextField(value = saveNum, onValueChange = { saveNum = it }, placeholder = "考勤编号 attendanceNum")
        SecondaryActionButton(
            onClick = {
                if (saveId.isBlank()) { saveNote = "先填签到记录 id"; return@SecondaryActionButton }
                scope.launch {
                    graph.extra.classroomSaveAttendance(saveId, saveType, saveCode, saveNum)
                        .onSuccess { saveNote = it }
                        .onFailure { saveNote = it.message ?: "提交失败" }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("提交考勤") }
        Note(saveNote)

        schedule?.let {
            SectionTitle("课表数据")
            Sheet { Labeled("返回", summary(it)) }
        }

        SectionTitle("原版入口")
        RowLine("考勤列表 H5", sub = "kq.aiit.edu.cn/app/list.do", onClick = { openWeb(open, "https://kq.aiit.edu.cn/app/list.do") })
    }
}

/** AI 助手：独立账号体系，登录后在端内展示首页内容并提交问题。 */
@Composable
fun AiAssistantScreen(onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val scope = rememberCoroutineScope()
    var home by remember { mutableStateOf<ExtraServices.AiHome?>(null) }
    var question by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var why by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var extraTitle by remember { mutableStateOf("") }
    var extraData by remember { mutableStateOf<JSONObject?>(null) }
    var extraWhy by remember { mutableStateOf("") }

    fun loadExtra(title: String, block: suspend () -> Result<JSONObject>) {
        extraTitle = title
        extraData = null
        extraWhy = ""
        scope.launch {
            block().onSuccess { extraData = it }.onFailure { extraWhy = it.message ?: "没拉到" }
        }
    }

    suspend fun load() {
        busy = true
        graph.extra.aiHome().onSuccess { home = it }.onFailure { why = it.message ?: "AI 助手没连上" }
        busy = false
    }

    LaunchedEffect(Unit) { load() }

    ScaffoldPage("AI 助手", onBack, onRefresh = { load() }) {
        Note(if (busy) "正在登录 AI 助手…" else "独立账号体系 · 只在本机换 token")
        Note(why, bad = true)
        val h = home
        if (h != null) {
            SectionTitle("校园信息")
            Sheet {
                Labeled("校历", h.schoolDate)
                Labeled("天气", h.weather)
                if (h.banners.isNotEmpty()) Labeled("轮播", h.banners.joinToString("；"))
                if (h.faqs.isNotEmpty()) Labeled("常见问题", h.faqs.joinToString("；"))
            }
        }
        SectionTitle("问 AI")
        SecondaryTextField(value = question, onValueChange = { question = it }, placeholder = "输入问题，例如：今天有什么课")
        SecondaryActionButton(
            onClick = {
                if (question.isBlank()) { why = "先写一个问题"; return@SecondaryActionButton }
                scope.launch {
                    answer = graph.extra.aiAsk(question.trim()).getOrDefault("")
                    if (answer.isBlank()) why = "AI 助手没有返回内容"
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("发送") }
        if (answer.isNotBlank()) {
            SectionTitle("回答")
            Sheet { Text(answer, fontSize = Type.body) }
        }

        SectionTitle("课表 / 成绩 / 校园卡")
        SecondaryActionButton(onClick = { loadExtra("AI 课表") { graph.extra.aiTimetable() } }, modifier = Modifier.fillMaxWidth()) {
            Text("拉取 AI 助手课表")
        }
        SecondaryActionButton(onClick = { loadExtra("AI 成绩") { graph.extra.aiExam() } }, modifier = Modifier.fillMaxWidth()) {
            Text("拉取 AI 助手成绩")
        }
        SecondaryActionButton(onClick = { loadExtra("AI 校园卡") { graph.extra.aiCard() } }, modifier = Modifier.fillMaxWidth()) {
            Text("拉取 AI 助手校园卡")
        }
        Note(extraWhy, bad = true)
        extraData?.let {
            SectionTitle(extraTitle)
            Sheet { Labeled("返回", summary(it)) }
        }

        SectionTitle("文件基地址")
        val fileId = question.trim().takeIf { it.startsWith("file:") }?.removePrefix("file:")?.trim()
        if (fileId.isNullOrBlank()) {
            Sheet {
                Labeled("用途", "AI 助手图片/文件访问基地址")
                Labeled("基地址", graph.extra.aiFileUrl(""))
                Labeled("使用", "在上面输入 file:<图片ID> 可查看具体文件 URL")
            }
        } else {
            Sheet {
                Labeled("文件 ID", fileId)
                Labeled("访问 URL", graph.extra.aiFileUrl(fileId))
            }
        }
    }
}

/** 体育扫码：exerciseId/memberId 由体育 H5 通过原版 android 桥传入，这里提供手动入口。 */
@Composable
fun SportsScanScreen(initialPayload: String = "", onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val scope = rememberCoroutineScope()
    var qr by remember { mutableStateOf("") }
    var exerciseId by remember { mutableStateOf("") }
    var memberId by remember { mutableStateOf("") }
    var qrTime by remember { mutableStateOf("") }
    var checkType by remember { mutableStateOf("") }
    var qrType by remember { mutableStateOf(1) }
    var note by remember { mutableStateOf("") }
    var why by remember { mutableStateOf("") }

    LaunchedEffect(initialPayload) {
        if (initialPayload.isBlank()) return@LaunchedEffect
        runCatching { JSONObject(initialPayload) }.onSuccess { o ->
            exerciseId = o.optString("exerciseId")
            memberId = o.optString("memberId")
            checkType = o.optString("checkType")
            qrTime = o.optString("qrCodeTime")
            note = "已从体育 H5 的 android.goAttendance 收到本场参数"
        }.onFailure {
            why = "体育 H5 传来的参数没解析出来：" + (it.message ?: "格式不对")
        }
    }

    ScaffoldPage("体育扫码", onBack) {
        Note("原版体育 H5 通过 android.goAttendance(json) 把 exerciseId、memberId、checkType 传进来；这两个值只能从当前体育课上下文拿，手填仅用于核对。")
        SectionTitle("扫码方式")
        Row {
            Chip("个人扫码", picked = qrType == 1, modifier = Modifier.padding(end = Gap.sm)) { qrType = 1 }
            Chip("团体扫码", picked = qrType == 2) { qrType = 2 }
        }
        SectionTitle("签到参数")
        SecondaryTextField(value = qr, onValueChange = { qr = it }, placeholder = "二维码内容 qrCode")
        SecondaryTextField(value = exerciseId, onValueChange = { exerciseId = it }, placeholder = "exerciseId")
        SecondaryTextField(value = memberId, onValueChange = { memberId = it }, placeholder = "memberId")
        if (qrType == 1) {
            SecondaryTextField(value = qrTime, onValueChange = { qrTime = it }, placeholder = "qrCodeTime（可选）")
            SecondaryTextField(value = checkType, onValueChange = { checkType = it }, placeholder = "checkType（可选）")
        }
        SecondaryActionButton(
            onClick = {
                why = ""
                if (qr.isBlank() || exerciseId.isBlank() || memberId.isBlank()) {
                    why = "二维码、exerciseId、memberId 三项都要有"
                    return@SecondaryActionButton
                }
                scope.launch {
                    note = graph.extra.sportsCheck(qr.trim(), qrType, exerciseId.trim(), memberId.trim(), qrTime.trim(), checkType.trim())
                        .getOrElse { why = it.message ?: "扫码没提交上"; "" }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("提交扫码签到") }
        Note(why, bad = true)
        Note(note.takeIf { it.isNotBlank() })

        SectionTitle("自动签到")
        SecondaryActionButton(
            onClick = {
                if (qr.isBlank() || exerciseId.isBlank() || memberId.isBlank()) {
                    why = "二维码、exerciseId、memberId 三项都要有"
                    return@SecondaryActionButton
                }
                scope.launch {
                    note = graph.extra.sportsAutoCheck(qr.trim(), exerciseId.trim(), memberId.trim(), qrTime.trim(), checkType.trim())
                        .getOrElse { why = it.message ?: "自动签到失败"; "" }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("个人自动签到 autoCheck") }
        SecondaryActionButton(
            onClick = {
                if (qr.isBlank() || exerciseId.isBlank() || memberId.isBlank()) {
                    why = "二维码、exerciseId、memberId 三项都要有"
                    return@SecondaryActionButton
                }
                scope.launch {
                    note = graph.extra.sportsGroupCheck(qr.trim(), exerciseId.trim(), memberId.trim())
                        .getOrElse { why = it.message ?: "团体签到失败"; "" }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("团体签到 groupCheck") }

        SectionTitle("扫码结果")
        var qrTimestamp by remember { mutableStateOf("") }
        var qrResultNote by remember { mutableStateOf("") }
        SecondaryTextField(value = qrTimestamp, onValueChange = { qrTimestamp = it }, placeholder = "timestamp（服务器时间）")
        SecondaryActionButton(
            onClick = {
                if (qrTimestamp.isBlank()) { qrResultNote = "先填 timestamp"; return@SecondaryActionButton }
                scope.launch {
                    qrResultNote = graph.extra.sportsQrResult(qrTimestamp.trim())
                        .getOrElse { qrResultNote = it.message ?: "查询失败"; "" }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("查询扫码结果 getQrcodeResult") }
        Note(qrResultNote)

        SectionTitle("服务器时间")
        var serverTimeNote by remember { mutableStateOf("") }
        SecondaryActionButton(
            onClick = {
                scope.launch {
                    serverTimeNote = graph.extra.sportsServerTime()
                        .getOrElse { serverTimeNote = it.message ?: "获取失败"; "" }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("获取服务器时间 getServerTime") }
        Note(serverTimeNote)
    }
}


/** 原版散落的 H5 页面与 scpsFile 上传入口。 */
@Composable
fun LegacyWebLinksScreen(open: (String) -> Unit, onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf("") }
    var why by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            why = ""
            val file = File(ctx.cacheDir, "scps-upload-" + System.currentTimeMillis())
            runCatching {
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.use { input ->
                        file.outputStream().use { output -> input.copyTo(output) }
                    }
                }
            }.onFailure { why = it.message ?: "文件读不出来"; return@launch }
            graph.extra.uploadScpsFile(file).onSuccess { note = it.ifBlank { "上传成功，但服务器没给地址" } }
                .onFailure { why = it.message ?: "上传失败" }
        }
    }

    ScaffoldPage("原版 H5 入口", onBack) {
        SectionTitle("账号与密码")
        RowLine("绑定手机", sub = "zhxy-information/mobile-client/bdPhone.do", onClick = { openWeb(open, "https://in.aiit.edu.cn/zhxy-information/mobile-client/bdPhone.do") })
        RowLine("找回密码", sub = "findPwd1.do", onClick = { openWeb(open, "https://in.aiit.edu.cn/zhxy-information/mobile-client/findPwd1.do") })
        RowLine("初始化密码", sub = "initPwd.do", onClick = { openWeb(open, "https://in.aiit.edu.cn/zhxy-information/mobile-client/initPwd.do") })

        SectionTitle("服务与内容")
        RowLine("服务门户", sub = "zhxy-new-scps/index.do#/service/main", onClick = { openWeb(open, "https://in.aiit.edu.cn/zhxy-new-scps/index.do#/service/main") })
        RowLine("头条列表", sub = "#/headline/list", onClick = { openWeb(open, "https://in.aiit.edu.cn/zhxy-new-scps/index.do#/headline/list") })
        RowLine("意见反馈", sub = "#/feedback/submit-new", onClick = { openWeb(open, "https://in.aiit.edu.cn/zhxy-new-scps/index.do#/feedback/submit-new") })
        RowLine("消息中心", sub = "dist-scps/#/message/index", onClick = { openWeb(open, "https://in.aiit.edu.cn/dist-scps/#/message/index") })
        RowLine("应用门户", sub = "app-portal/#/service", onClick = { openWeb(open, "https://in.aiit.edu.cn/app-portal/#/service") })

        SectionTitle("实践与考勤")
        RowLine("实践管理首页", sub = "ims.aiit.edu.cn/dist", onClick = { openWeb(open, "https://ims.aiit.edu.cn/dist/index.html#/student/index?isFirst=") })
        RowLine("实践签到引导", sub = "ims.aiit.edu.cn/#/guide-page", onClick = { openWeb(open, "https://ims.aiit.edu.cn/dist/index.html#/guide-page") })
        RowLine("考勤列表", sub = "kq.aiit.edu.cn/app/list.do", onClick = { openWeb(open, "https://kq.aiit.edu.cn/app/list.do") })
        RowLine("考勤详情", sub = "kq.aiit.edu.cn/app/detail.do", onClick = { openWeb(open, "https://kq.aiit.edu.cn/app/detail.do") })

        SectionTitle("体育")
        RowLine("体育 H5", sub = "sports.aiit.edu.cn:8082/dist/#/home", onClick = { openWeb(open, "http://sports.aiit.edu.cn:8082/dist/#/home") })

        SectionTitle("H5 文件上传")
        Note("scpsFile/upload.do 是原版 H5 录音桥 callAppRecord 的匿名上传口，字段名 uploadFile。")
        SecondaryActionButton(onClick = { picker.launch("*/*") }, modifier = Modifier.fillMaxWidth()) {
            Text("选择文件并上传")
        }
        Note(note)
        Note(why, bad = true)
    }
}
