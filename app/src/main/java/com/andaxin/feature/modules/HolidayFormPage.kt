package com.andaxin.feature.modules

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.andaxin.app.LocalAppGraph
import com.andaxin.core.design.LiquidSweepOverlay
import com.andaxin.core.design.LiquidSweepPill
import com.andaxin.core.design.areSweepAnimationsEnabled
import com.andaxin.core.design.captureWindowSnapshot
import com.andaxin.data.capture.HolidayConfig
import com.andaxin.data.capture.HolidayJourney
import com.andaxin.feature.brief.DateTimeWheelDialog
import com.andaxin.feature.brief.ScaffoldPage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 离返校登记与列表共用的数据版本号；提交成功后会变化，让返回的列表重新拉取。 */
internal val holidayDataRevision = mutableStateOf(0)

private val holidayFormatters = listOf(
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"),
    DateTimeFormatter.ISO_LOCAL_DATE_TIME,
)

private const val SWEEP_BEFORE_HOLD_MS = 620L

private fun holidayDate(value:String):LocalDateTime? {
    val text = value.trim()
    if (text.isBlank() || text == "null") return null
    holidayFormatters.firstNotNullOfOrNull { formatter ->
        runCatching { LocalDateTime.parse(text, formatter) }.getOrNull()
    }?.let { return it }
    return runCatching { OffsetDateTime.parse(text).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime() }.getOrNull()
        ?: runCatching { java.time.Instant.parse(text).atZone(ZoneId.systemDefault()).toLocalDateTime() }.getOrNull()
        ?: runCatching { LocalDate.parse(text).atStartOfDay() }.getOrNull()
}

private fun holidayField(o:JSONObject,key:String):String =
    o.optString(key).trim().takeUnless { it.isBlank() || it == "null" }.orEmpty()

@Composable
fun HolidayFormPage(onBack:()->Unit,holidayId:String="",localDemo:Boolean=false) {
    val graph = LocalAppGraph.current
    val api = graph.holidayApi
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf<HolidayConfig?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var uploadingIndex by remember { mutableStateOf<Int?>(null) }
    var successMorph by remember { mutableStateOf(false) }
    var sweepBefore by remember { mutableStateOf<Bitmap?>(null) }
    var sweepAfter by remember { mutableStateOf<Bitmap?>(null) }
    var sweepSettled by remember { mutableStateOf(false) }
    var pillCenter by remember { mutableStateOf<Offset?>(null) }
    val context = LocalContext.current
    val rows = remember { mutableStateListOf<HolidayJourney>() }

    suspend fun performLoad() {
        try {
            api.load(holidayId)
                .onSuccess { config = it; rows.clear(); rows.addAll(it.journeys) }
                .onFailure { loadError = it.message ?: "读取假期登记失败" }
        } finally {
            busy = false
        }
    }

    LaunchedEffect(holidayId, localDemo) {
        if (localDemo) {
            // 本地演示直接走同一张表单和同一颗提交按钮，不访问学校接口。
            val record = JSONObject()
                .put("disclaimer", "本地动画预览：仅用于演示，不会提交到学校。")
                .put("registerStartDate", "2026-01-01 00:00")
                .put("registerEndDate", "2026-12-31 23:59")
                .put("leaveDestinationEnable", "1")
                .put("leaveDestinationRequire", "0")
            val demo = HolidayConfig(
                holidayId = "local-holiday-demo",
                registerId = "",
                record = record,
                options = listOf("0" to "离校", "1" to "留校"),
                journeys = listOf(
                    HolidayJourney(
                        startDate = "2026-10-01 08:00",
                        endDate = "2026-10-07 20:00",
                        stroke = "0",
                        reason = "国庆回家（本地演示）",
                        destination = "家（本地演示）",
                    ),
                ),
            )
            config = demo
            rows.clear()
            rows.addAll(demo.journeys)
            busy = false
            return@LaunchedEffect
        }
        if (!busy) {
            busy = true
            loadError = null
            formError = null
            performLoad()
        }
    }

    BackHandler(enabled = submitting) { }
    ScaffoldPage(
        title = if (localDemo) "离返校登记 · 本地预览" else "离返校登记",
        onBack = { if (!submitting) onBack() },
    ) {
        if (busy && config == null) CircularProgressIndicator()
        loadError?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
            TextButton(enabled = !busy, onClick = {
                if (!busy) {
                    busy = true
                    loadError = null
                    formError = null
                    scope.launch { performLoad() }
                }
            }) { Text("重试") }
        }
        formError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        val c = config
        if (c != null) {
            val editing = !busy && !submitting && uploadingIndex == null && !done
            holidayField(c.record, "disclaimer").takeIf { it.isNotBlank() }?.let { Text(it) }
            val regStart = holidayField(c.record, "registerStartDate")
            val regEnd = holidayField(c.record, "registerEndDate")
            if (regStart.isNotBlank() || regEnd.isNotBlank()) {
                Text("日期范围：${regStart.ifBlank{"--"}} 至 ${regEnd.ifBlank{"--"}}")
            }
            rows.forEachIndexed { index, row ->
                val leave = row.stroke == "0"
                val stay = row.stroke == "1"
                val uploading = uploadingIndex == index
                Card(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("行程 ${index + 1}")
                            if (rows.size > 1) {
                                TextButton(
                                    enabled = uploadingIndex == null && !submitting && !done,
                                    onClick = { rows.removeAt(index); formError = null },
                                ) { Text("删除") }
                            }
                        }
                        HolidayDateButton("开始时间", row.startDate, enabled = editing) {
                            rows[index] = row.copy(startDate = it); formError = null
                        }
                        HolidayDateButton("结束时间", row.endDate, enabled = editing) {
                            rows[index] = row.copy(endDate = it); formError = null
                        }
                        Text("行程安排（必选）")
                        c.options.forEach { (value, label) ->
                            Row {
                                RadioButton(
                                    selected = row.stroke == value,
                                    enabled = editing,
                                    onClick = { rows[index] = row.copy(stroke = value); formError = null },
                                )
                                Text(label, Modifier.padding(top = 12.dp))
                            }
                        }
                        OutlinedTextField(
                            value = row.reason,
                            onValueChange = { rows[index] = row.copy(reason = it.take(300)); formError = null },
                            label = { Text("事由（必填，最多300字）") },
                            enabled = editing,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (leave && holidayField(c.record, "leaveDestinationEnable") == "1") {
                            OutlinedTextField(
                                value = row.destination,
                                onValueChange = { rows[index] = row.copy(destination = it.take(500)); formError = null },
                                label = { Text("离校目的地${if (holidayField(c.record, "leaveDestinationRequire") == "1") "（必填）" else ""}") },
                                enabled = editing,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (leave && holidayField(c.record, "leaveEmergencyPhoneEnable") == "1") {
                            OutlinedTextField(
                                value = row.urgentPhone,
                                onValueChange = { rows[index] = row.copy(urgentPhone = it.take(11)); formError = null },
                                label = { Text("离校紧急联系电话${if (holidayField(c.record, "leaveEmergencyPhoneRequire") == "1") "（必填）" else ""}") },
                                enabled = editing,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        val leaveEnabled = leave && holidayField(c.record, "leaveProofMaterialsEnable") == "1"
                        val stayEnabled = stay && holidayField(c.record, "stayProofMaterialsEnable") == "1"
                        val enabled = leaveEnabled || stayEnabled
                        val required = if (leave) {
                            leaveEnabled && holidayField(c.record, "leaveProofMaterialsRequire") == "1"
                        } else {
                            stayEnabled && holidayField(c.record, "stayProofMaterialsEnable") == "1"
                        }
                        if (enabled) {
                            val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
                                if (uploadingIndex == null && !submitting && !busy && !done && uris.isNotEmpty()) {
                                    uploadingIndex = index
                                    scope.launch {
                                        try {
                                            for (uri in uris) {
                                                val current = rows.getOrNull(index) ?: break
                                                val files = if (leave) current.leaveFiles else current.stayFiles
                                                if (files.size >= 10) {
                                                    formError = "最多上传10张照片"
                                                    break
                                                }
                                                api.upload(uri).onSuccess { meta ->
                                                    val old = rows.getOrNull(index) ?: return@onSuccess
                                                    rows[index] = if (leave) {
                                                        old.copy(leaveFiles = old.leaveFiles + meta)
                                                    } else {
                                                        old.copy(stayFiles = old.stayFiles + meta)
                                                    }
                                                }.onFailure { formError = it.message ?: "附件上传失败" }
                                            }
                                        } finally {
                                            if (uploadingIndex == index) uploadingIndex = null
                                        }
                                    }
                                }
                            }
                            Text("${if (leave) "离校" else "留校"}证明材料${if (required) "（必填）" else ""}")
                            TextButton(
                                enabled = uploadingIndex == null && editing,
                                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            ) { Text(if (uploading) "正在上传…" else "选择照片（最多10张）") }
                            val files = if (leave) row.leaveFiles else row.stayFiles
                            files.forEachIndexed { fileIndex, item ->
                                val path = item.optString("path").ifBlank { item.optString("url") }
                                Row {
                                    Text(path, Modifier.weight(1f))
                                    TextButton(
                                        enabled = uploadingIndex == null && editing,
                                        onClick = {
                                            rows[index] = if (leave) {
                                                row.copy(leaveFiles = row.leaveFiles.filterIndexed { j, _ -> j != fileIndex })
                                            } else {
                                                row.copy(stayFiles = row.stayFiles.filterIndexed { j, _ -> j != fileIndex })
                                            }
                                        },
                                    ) { Text("移除") }
                                }
                            }
                        }
                    }
                }
            }
            if (rows.size < 10) {
                TextButton(
                    enabled = editing,
                    onClick = { rows.add(HolidayJourney()); formError = null },
                ) { Text("添加行程（${rows.size}/10）") }
            }
            LiquidSweepPill(
                label = "提交登记",
                pendingLabel = if (uploadingIndex != null) "附件上传中" else "提交中",
                successLabel = "提交成功",
                pending = submitting || uploadingIndex != null,
                success = done || successMorph,
                enabled = !busy && !submitting && uploadingIndex == null && !done,
                settled = sweepSettled,
                expanded = true,
                modifier = Modifier.fillMaxWidth().onGloballyPositioned { coords ->
                    val pos = coords.positionInWindow()
                    pillCenter = Offset(pos.x + coords.size.width / 2f, pos.y + coords.size.height / 2f)
                },
                onClick = {
                    val snapshot = rows.toList()
                    val validation = validateHoliday(c, snapshot)
                    formError = validation
                    if (validation == null && !submitting && uploadingIndex == null) {
                        submitting = true
                        busy = true
                        formError = null
                        scope.launch {
                            try {
                                val result = if (localDemo) {
                                    delay(900)
                                    Result.success("已提交")
                                } else {
                                    api.submit(c, snapshot)
                                }
                                result.fold(
                                    onSuccess = {
                                        // 按钮先停在成功勾上，再抓提交前画面；波内折射揭示提交后的终态。
                                        successMorph = true
                                        delay(SWEEP_BEFORE_HOLD_MS)
                                        val before = if (areSweepAnimationsEnabled()) captureWindowSnapshot(context) else null
                                        if (before != null) {
                                            sweepBefore = before
                                            sweepAfter = null
                                            withFrameNanos { }
                                            withFrameNanos { }
                                        }
                                        done = true
                                        sweepSettled = true
                                        if (!localDemo) holidayDataRevision.value = holidayDataRevision.value + 1
                                        if (before != null) {
                                            withFrameNanos { }
                                            withFrameNanos { }
                                            val after = captureWindowSnapshot(context)
                                            sweepAfter = after
                                            if (after != null) {
                                                // onFinished 会清空 sweepBefore；超时兜底，避免异常情况下 Dialog 常驻。
                                                withTimeoutOrNull(8_000) { snapshotFlow { sweepBefore == null }.first { it } }
                                            }
                                            sweepBefore = null
                                            sweepAfter = null
                                        }
                                        successMorph = false
                                    },
                                    onFailure = { formError = it.message ?: "提交失败" },
                                )
                            } catch (error: kotlinx.coroutines.CancellationException) {
                                throw error
                            } catch (error: Exception) {
                                formError = error.message ?: "提交失败"
                            } finally {
                                busy = false
                                submitting = false
                                successMorph = false
                                sweepSettled = false
                                sweepBefore = null
                                sweepAfter = null
                            }
                        }
                    }
                },
            )
        }
        // 液蓝玻璃波覆盖全页：波外保留提交前画面，波内折射揭示提交结果。
        sweepBefore?.let { before ->
            LiquidSweepOverlay(
                before = before,
                after = sweepAfter,
                origin = pillCenter,
                onFinished = {
                    sweepBefore = null
                    sweepAfter = null
                },
            )
        }
    }
}

private fun validateHoliday(c:HolidayConfig,rows:List<HolidayJourney>):String? {
    if (rows.isEmpty() || rows.size > 10) return "请填写1至10段行程"
    val allowedStrokes = c.options.map { it.first }.toSet()
    rows.forEachIndexed { index, j ->
        val prefix = "第${index + 1}段行程"
        if (j.startDate.isBlank() || j.endDate.isBlank()) return "${prefix}请选择开始和结束时间"
        val start = holidayDate(j.startDate) ?: return "${prefix}开始时间格式无效"
        val end = holidayDate(j.endDate) ?: return "${prefix}结束时间格式无效"
        if (!end.isAfter(start)) return "${prefix}结束时间必须晚于开始时间"
        holidayDate(holidayField(c.record, "registerStartDate"))?.let {
            if (start.isBefore(it)) return "行程时间不能早于登记开始时间"
        }
        holidayDate(holidayField(c.record, "registerEndDate"))?.let {
            if (end.isAfter(it)) return "行程时间不能晚于登记截止时间"
        }
        if (j.stroke.isBlank()) return "${prefix}请选择行程安排"
        if (j.stroke !in allowedStrokes) return "${prefix}所选行程安排当前不可用，请重新选择"
        if (j.reason.isBlank() || j.reason.length > 300) return "${prefix}事由必填，最多300字"
        val leave = j.stroke == "0"
        val stay = j.stroke == "1"
        val destinationEnabled = leave && holidayField(c.record, "leaveDestinationEnable") == "1"
        if (destinationEnabled) {
            if (holidayField(c.record, "leaveDestinationRequire") == "1" && j.destination.isBlank()) {
                return "${prefix}请填写离校目的地"
            }
            if (j.destination.length > 500) return "${prefix}离校目的地最多500字"
        }
        val phoneEnabled = leave && holidayField(c.record, "leaveEmergencyPhoneEnable") == "1"
        if (phoneEnabled && holidayField(c.record, "leaveEmergencyPhoneRequire") == "1" &&
            !Regex("^[0-9]{7,11}$").matches(j.urgentPhone)) {
            return "${prefix}联系电话格式应为7至11位数字"
        }
        val leaveFilesEnabled = leave && holidayField(c.record, "leaveProofMaterialsEnable") == "1"
        if (leaveFilesEnabled && holidayField(c.record, "leaveProofMaterialsRequire") == "1" && j.leaveFiles.isEmpty()) {
            return "${prefix}请上传离校证明材料"
        }
        val stayFilesEnabled = stay && holidayField(c.record, "stayProofMaterialsEnable") == "1"
        if (stayFilesEnabled && j.stayFiles.isEmpty()) {
            return "${prefix}请上传留校证明材料"
        }
        if (j.leaveFiles.size > 10) return "${prefix}离校证明材料最多10张"
        if (j.stayFiles.size > 10) return "${prefix}留校证明材料最多10张"
    }
    val ordered = rows.map { holidayDate(it.startDate)!! to holidayDate(it.endDate)!! }.sortedBy { it.first }
    if (ordered.zipWithNext().any { (a, b) -> b.first <= a.second }) return "行程时间不能重叠（相接也视为重叠）"
    return null
}

@Composable
private fun HolidayDateButton(label:String,value:String,enabled:Boolean=true,onValue:(String)->Unit) {
    var picking by remember { mutableStateOf(false) }
    TextButton(enabled = enabled, onClick = { picking = true }) {
        Text("$label：${value.ifBlank{"请选择"}}")
    }
    if (picking) {
        DateTimeWheelDialog(
            title = label,
            initial = value,
            onPick = {
                picking = false
                onValue(it)
            },
            onDismiss = { picking = false },
        )
    }
}
