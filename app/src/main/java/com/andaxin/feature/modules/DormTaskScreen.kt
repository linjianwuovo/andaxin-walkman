package com.andaxin.feature.modules

import com.andaxin.core.design.AppearanceButton
import com.andaxin.core.design.LiquidSweepOverlay
import com.andaxin.core.design.LiquidSweepPill
import com.andaxin.core.design.areSweepAnimationsEnabled
import com.andaxin.core.design.captureWindowSnapshot
import com.andaxin.core.design.SecondaryActionButton
import android.Manifest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.view.View
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebSettings
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import androidx.lifecycle.ViewModel
import com.andaxin.app.LocalAppGraph
import com.andaxin.core.design.Gap
import com.andaxin.core.design.Palette
import com.andaxin.core.design.appearanceError
import com.andaxin.core.design.appearanceOnPrimary
import com.andaxin.core.design.appearancePrimary
import com.andaxin.core.design.LocalInk
import com.andaxin.core.design.Type
import com.andaxin.core.location.GpsFeed
import com.andaxin.core.map.Geo
import com.andaxin.data.capture.DormTaskInfo
import com.andaxin.feature.brief.ScaffoldPage
import com.andaxin.shell.Hairline
import com.andaxin.shell.RowLine
import com.andaxin.shell.Sheet
import com.andaxin.shell.adxViewModel
import com.andaxin.shell.enterFade
import java.io.File
import java.io.ByteArrayInputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 一场查寝/晚点名的详情与签到。
 *
 * 这一屏的写操作只有一处：用户自己按「提交签到」。照片先走
 * `app/file/uploadFileToFastdfs`（multipart 的 `file`），再把 `data.path` 填进
 * `app/dorm/signIn` 的 `signinPhoto`；定位一律 BD-09，`latLng` 是「经度,纬度」。
 * 这套字段是他旧项目里已经跑通的那一套（`CheckinRepository.submitSignIn`），
 * 这里只换成新仓的网络壳和排版，别另发明一套键名。
 *
 * 不自动签、不代点：进屏只读到详情和当前位置，最后那一下留给人。
 */
private const val SWEEP_BEFORE_HOLD_MS = 620L

private class DormTaskDraft {
    val pending = mutableStateOf<File?>(null)
    val photo = mutableStateOf<File?>(null)
}

private class DormTaskDraftViewModel : ViewModel() {
    private val tasks = mutableStateMapOf<String, DormTaskDraft>()

    fun forTask(dateId: String): DormTaskDraft = tasks.getOrPut(dateId, ::DormTaskDraft)

    override fun onCleared() {
        tasks.values.forEach { draft ->
            draft.pending.value?.delete()
            draft.photo.value?.delete()
        }
        super.onCleared()
    }
}

@Composable
fun DormTaskScreen(dateId: String, onBack: () -> Unit, localDemo: Boolean = false) {
    // 本地预览直接走这套原生签到界面，保证验收看到的就是实机使用的那颗按钮。
    val graph = LocalAppGraph.current
    val ink = LocalInk.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val base = remember(dateId) { graph.dormBoard.lastTasks[dateId] }
    val draft = adxViewModel { DormTaskDraftViewModel() }.forTask(dateId)

    var info by remember(dateId, localDemo) { mutableStateOf(if (localDemo) DormTaskInfo(
        dateId = dateId, title = "宿舍签到 · 本地动画预览", date = LocalDate.now().toString(),
        startAt = "00:00", endAt = "23:59", signed = false, signinAt = "",
        signinMode = "1", needPhoto = false, placeName = "本地演示", locationRange = "",
        requirement = "仅用于本地动画验收，不会提交签到", creator = "", unit = "",
        photoName = "", status = "0", lateReturn = "", replenish = "",
    ) else null) }
    var loading by remember(dateId) { mutableStateOf(true) }
    var why by remember(dateId) { mutableStateOf<String?>(null) }

    var fix by remember(dateId) { mutableStateOf<GpsFeed.Fix?>(null) }
    var locating by remember(dateId) { mutableStateOf(false) }
    var locWhy by remember(dateId) { mutableStateOf<String?>(null) }
    var autoLocateTried by remember(dateId, localDemo) { mutableStateOf(false) }

    // 相机拍出来的原图；pending 是"已经建好文件、等相机写"，取消时删掉，别留一堆空文件
    var pending by draft.pending
    var photo by draft.photo
    var preview by remember(dateId) { mutableStateOf<ImageBitmap?>(null) }

    var submitting by remember(dateId) { mutableStateOf(false) }
    var submitted by remember(dateId) { mutableStateOf(false) }
    var successMorph by remember(dateId) { mutableStateOf(false) }
    // 成功只更新当前表单；全屏波纹独立于表单分支，不能被已签到态提前 return 掉。
    var sweepBefore by remember(dateId) { mutableStateOf<Bitmap?>(null) }
    var sweepAfter by remember(dateId) { mutableStateOf<Bitmap?>(null) }
    var sweepSettled by remember(dateId) { mutableStateOf(false) }
    var pillCenter by remember(dateId) { mutableStateOf<Offset?>(null) }
    var note by remember(dateId) { mutableStateOf<String?>(null) }
    var noteBad by remember(dateId) { mutableStateOf(false) }
    var now by remember(dateId) { mutableStateOf(LocalDateTime.now()) }

    suspend fun load() {
        loading = true
        why = null
        graph.dormBoard.taskInfo(dateId).fold(
            onSuccess = { info = it; loading = false },
            onFailure = { why = it.message ?: "签到详情没拉到"; loading = false },
        )
    }

    fun locate() {
        if (!graph.gps.available && fix == null) {
            locWhy = "没给定位权限"
            return
        }
        scope.launch {
            locating = true
            locWhy = null
            // 先给上次已知点垫着（旧项目也是先取 lastKnown），再等 8 秒换更准的一点
            graph.gps.lastKnown()?.let { known ->
                if (fix == null) fix = GpsFeed.Fix(known, 0.0, 0f, true)
            }
            val fresh = withTimeoutOrNull(8_000) {
                runCatching { graph.gps.fixes().first() }.getOrNull()
            }
            if (fresh != null) fix = fresh
            if (fix == null) locWhy = "没拿到定位。到窗边或楼下再试一次。"
            locating = false
        }
    }

    val askLocation = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted ->
        if (granted[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            granted[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            locate()
        } else {
            locWhy = "没给定位权限，签到这一步需要它"
        }
    }

    val takePicture = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture(),
    ) { ok ->
        if (ok) {
            val f = pending
            val previous = photo
            photo = f
            previous?.takeIf { it != f }?.delete()
            preview = null
        } else {
            pending?.delete()
        }
        pending = null
    }

    // 打开签到界面即读取位置：已授权直接取点，未授权先向系统申请一次定位权限。
    LaunchedEffect(dateId, localDemo, loading, info?.signinMode, info?.signed) {
        val d = info ?: return@LaunchedEffect
        if (loading || autoLocateTried || d.signed || d.signinMode != "1") return@LaunchedEffect
        autoLocateTried = true
        if (graph.gps.available) {
            locate()
        } else {
            askLocation.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    fun snap() {
        runCatching {
            val dir = File(context.cacheDir, "checkin").apply { mkdirs() }
            val f = File(dir, "signin_${System.currentTimeMillis()}.jpg")
            pending = f
            takePicture.launch(
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f),
            )
        }.onFailure {
            pending?.delete()
            pending = null
            note = "打不开相机：${it.message ?: it.javaClass.simpleName}"
            noteBad = true
        }
    }

    fun runLocalDemo() {
        if (submitting || submitted) return
        scope.launch {
            submitting = true
            note = null
            noteBad = false
            try {
                delay(900)
                submitting = false
                successMorph = true
                delay(SWEEP_BEFORE_HOLD_MS)
                val before = if (areSweepAnimationsEnabled()) captureWindowSnapshot(context) else null
                if (before != null) {
                    sweepBefore = before
                    sweepAfter = null
                    withFrameNanos { }
                    withFrameNanos { }
                }
                submitted = true
                sweepSettled = true
                note = "本地演示完成，未写入签到记录。"
                noteBad = false
                if (before != null) {
                    withFrameNanos { }
                    withFrameNanos { }
                    val after = captureWindowSnapshot(context)
                    sweepAfter = after
                    if (after != null) {
                        withTimeoutOrNull(8_000) { snapshotFlow { sweepBefore == null }.first { it } }
                    }
                    sweepBefore = null
                    sweepAfter = null
                }
            } finally {
                submitting = false
                successMorph = false
                sweepSettled = false
                sweepBefore = null
                sweepAfter = null
            }
        }
    }

    fun submit() {
        val d = info ?: return
        val f = fix ?: return
        if (d.needPhoto && photo == null) {
            note = "这一场要照片，先拍一张"
            noteBad = true
            return
        }
        if (submitting || submitted || d.signed) return
        val bd = Geo.wgsToBd(f.where.latitude, f.where.longitude)
        submitting = true
        scope.launch {
            note = null
            try {
                var photoUrl = ""
                if (d.needPhoto) {
                    val file = photo ?: run {
                        note = "这一场要照片，先拍一张"
                        noteBad = true
                        return@launch
                    }
                    photoUrl = graph.dormBoard.uploadPhoto(file).getOrElse {
                        note = it.message ?: "照片没传上去"
                        noteBad = true
                        return@launch
                    }
                }
                graph.dormBoard.submitSignIn(
                    dateId = d.dateId,
                    photoUrl = photoUrl,
                    place = d.placeName,
                    bdLng = bd.longitude,
                    bdLat = bd.latitude,
                ).fold(
                    onSuccess = {
                        // 1) 胶囊先停在成功勾上，让用户看清提交已受理。
                        successMorph = true
                        delay(SWEEP_BEFORE_HOLD_MS)
                        // 2) 抓当前页；无动画或截图失败也保留明确的成功反馈。
                        val before = if (areSweepAnimationsEnabled()) captureWindowSnapshot(context) else null
                        if (before != null) {
                            sweepBefore = before
                            sweepAfter = null
                            withFrameNanos { }
                            withFrameNanos { }
                        }
                        // 3) 原页原位完成，不再替换成二级结果详情，也不清掉照片预览。
                        submitted = true
                        sweepSettled = true
                        photo?.delete()
                        photo = null
                        note = "签到成功"
                        noteBad = false
                        if (before != null) {
                            // 等结果页真正落一帧后再抓 after，波浪里揭示的才是完整结果态。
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
                    onFailure = {
                        note = it.message ?: "签到没通过"
                        noteBad = true
                    },
                )
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                note = error.message ?: "签到没通过"
                noteBad = true
            } finally {
                sweepBefore = null
                sweepAfter = null
                sweepSettled = false
                successMorph = false
                submitting = false
            }
        }
    }

    LaunchedEffect(photo) {
        val file = photo
        if (submitted) return@LaunchedEffect
        preview = file?.let { withContext(Dispatchers.IO) { decodePreview(it) } }
        if (file != null && preview == null) {
            note = "照片读不出来，重拍一张"
            noteBad = true
        }
    }

    LaunchedEffect(dateId, localDemo) { if (!localDemo) load() else loading = false }
    LaunchedEffect(dateId) {
        while (!localDemo) {
            delay(15_000)
            now = LocalDateTime.now()
        }
    }

    ScaffoldPage(title = "签到", onBack = onBack, onRefresh = { if (!localDemo) load() }) {
        val d = info
        Box(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
        if (d == null) {
            if (base != null) {
                Sheet(modifier = Modifier.enterFade()) {
                    Text(base.title.ifBlank { "签到任务" }, fontSize = Type.title, fontWeight = FontWeight.SemiBold, color = ink.strong)
                    Spacer(Modifier.height(Gap.xs))
                    Text("${base.date}  ${base.startAt} ~ ${base.endAt}", fontSize = Type.meta, color = ink.faint)
                }
                Spacer(Modifier.height(Gap.md))
            }
            if (loading) {
                Text("正在拉签到详情…", fontSize = Type.body, color = ink.faint)
            } else {
                Text(why ?: "签到详情没拉到", fontSize = Type.body, color = appearanceError())
                Spacer(Modifier.height(Gap.md))
                SecondaryActionButton(
                    onClick = { scope.launch { load() } },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "重试",
                        fontSize = Type.title,
                        fontWeight = FontWeight.Medium,
                        // 次要动作照 iOS 那档：玻璃胶囊 + 系统蓝字（tinted glass）
                        color = appearancePrimary(),
                    )
                }
            }
            Spacer(Modifier.height(Gap.xxl))
            return@ScaffoldPage
        }

        val start = parseAt(d.date, d.startAt)
        val end = parseAt(d.date, d.endAt)
        val sameDay = d.date == now.toLocalDate().toString()
        val before = start != null && now.isBefore(start)
        val after = end != null && now.isAfter(end)

        val canNormalSign = !d.signed && !submitted && d.signinMode == "1" && sameDay &&
            (if (start != null && end != null) !before && !after else d.status == "0")
        val open = canNormalSign || submitted
        val phase = when {
            d.signed || submitted -> "已签到"

            d.signinMode == "2" -> "扫码签到"
            !sameDay -> "这不是今天的签到任务"
            before -> "还没到签到时间"
            after -> "签到已结束"
            localDemo -> "本地动画预览（未签到）"
            else -> "签到进行中"
        }
        val good = if (ink.dark) Palette.NightTeal else Palette.TealInk

        Box(Modifier.fillMaxWidth()) {
        Sheet(modifier = Modifier.enterFade()) {
            Text(
                text = if (localDemo) "宿舍签到 · 本地动画预览" else d.title.ifBlank { "签到任务" },
                fontSize = Type.title,
                fontWeight = FontWeight.SemiBold,
                color = ink.strong,
            )
            Spacer(Modifier.height(Gap.xs))
            Text(
                text = listOf(d.date, "${d.startAt} ~ ${d.endAt}").filter { it.isNotBlank() }.joinToString("  "),
                fontSize = Type.meta,
                color = ink.faint,
            )
            Spacer(Modifier.height(Gap.sm))
            Text(
                text = if (localDemo && note != null) "演示完成 · 未签到" else phase,
                fontSize = Type.body,
                fontWeight = FontWeight.Medium,
                color = if (d.signed || submitted || (localDemo && note != null)) good else ink.muted,
            )
                if (d.signed || submitted) {
                if (d.signinAt.isNotBlank()) {
                    Text("签到时间 ${d.signinAt}", fontSize = Type.micro, color = ink.faint)
                }
                if (d.photoName.isNotBlank()) {
                    Text("签到照片已存档", fontSize = Type.micro, color = ink.faint)
                }
            }
        }
        }

        if (d.signinMode == "1" || d.signinMode == "2") {
        Spacer(Modifier.height(Gap.md))
        Sheet {
            RowLine("签到方式", sub = if (d.signinMode == "2") "扫码签到" else "定位签到")
            Hairline()
            if (d.placeName.isNotBlank()) {
                RowLine("签到地点", sub = d.placeName)
                Hairline()
            }
            if (d.locationRange.isNotBlank()) {
                RowLine("签到范围", sub = withMeter(d.locationRange))
                Hairline()
            }
            if (d.lateReturn.isNotBlank()) {
                RowLine("晚归阈值", sub = "${d.lateReturn} 分钟")
                Hairline()
            }
            RowLine(
                "签到照片",
                sub = if (d.needPhoto) "要" else "不要",
                right = if (d.signed) "已存档" else "",
            )
            if (d.requirement.isNotBlank()) {
                Hairline()
                RowLine("签到要求", sub = d.requirement)
            }
            if (d.creator.isNotBlank() || d.unit.isNotBlank()) {
                Hairline()
                RowLine(
                    "发起",
                    sub = listOf(d.creator, d.unit).filter { it.isNotBlank() }.joinToString(" · "),
                )
            }
        }



        if (d.signed && !submitted) {
            Spacer(Modifier.height(Gap.lg))
            LiquidSweepPill(label = "签到完成", pending = false, success = true, enabled = false, modifier = Modifier.fillMaxWidth(), onClick = {})
            Spacer(Modifier.height(Gap.xxl))
            return@ScaffoldPage
        }

        if (!open) {
            Spacer(Modifier.height(Gap.md))
            Sheet {
                Text(
                    text = when {
                        d.signinMode == "2" -> "这一场是扫码签到，目前只能在学校 App 里扫。"
                        before -> "签到还没开始，到 ${d.startAt} 再来。"
                        after -> "这一场已经结束。"
                        else -> "这一场现在不能签到。"
                    },
                    fontSize = Type.body,
                    color = ink.muted,
                )
            }
            Spacer(Modifier.height(Gap.xxl))
        }

        if (open) {
        if (d.needPhoto) {
            Spacer(Modifier.height(Gap.md))
            Sheet {
                Text("签到照片", fontSize = Type.title, fontWeight = FontWeight.Medium, color = ink.strong)
                Spacer(Modifier.height(Gap.sm))
                val bmp = preview
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = "签到照片",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(14.dp)),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ink.offFill),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("还没有照片", fontSize = Type.meta, color = ink.faint)
                    }
                }
                Spacer(Modifier.height(Gap.md))
                SecondaryActionButton(
                    onClick = { snap() },
                    enabled = !submitting && !submitted,
                    modifier = Modifier.fillMaxWidth(),
                    navigationSurfaceColor = appearancePrimary(),
                ) {
                    Text(
                        if (bmp == null) "拍一张" else "重拍一张",
                        fontSize = Type.title,
                        fontWeight = FontWeight.Medium,
                        color = appearanceOnPrimary(),
                    )
                }
                Spacer(Modifier.height(Gap.xs))
                Text(
                    "按学校的签到要求拍：以宿舍为背景，至少和一名室友合拍。",
                    fontSize = Type.micro,
                    color = ink.faint,
                    lineHeight = Type.microLine,
                )
            }
        }

        Spacer(Modifier.height(Gap.md))
        Sheet {
            Text("当前位置", fontSize = Type.title, fontWeight = FontWeight.Medium, color = ink.strong)
            Spacer(Modifier.height(Gap.sm))
            val f = fix
            val bd = f?.let { Geo.wgsToBd(it.where.latitude, it.where.longitude) }
            if (f != null && bd != null) {
                Text(
                    text = "已取到位置" + if (locating) " · 正在等更准的一点…" else "",
                    fontSize = Type.body,
                    color = ink.body,
                )
                if (f.accuracyMeters > 0f) {
                    Text("精度 ±${f.accuracyMeters.roundToInt()} 米", fontSize = Type.micro, color = ink.faint)
                }
                Text(
                    text = String.format(Locale.US, "%.5f, %.5f", bd.longitude, bd.latitude),
                    fontSize = Type.micro,
                    color = ink.faint,
                )
            } else {
                Text(
                    text = if (locating) "正在定位…" else (locWhy ?: "还没取位置"),
                    fontSize = Type.body,
                    color = if (locReasonBad(locWhy, locating)) appearanceError() else ink.muted,
                )
            }
            Spacer(Modifier.height(Gap.sm))
            AppearanceButton(
                onClick = {
                    if (graph.gps.available) locate() else askLocation.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        ),
                    )
                },
            ) {
                Text(
                    text = if (f == null) "取当前位置" else "重新定位",
                    fontSize = Type.body,
                    fontWeight = FontWeight.Medium,
                    color = appearancePrimary(),
                )
            }
        }

        }
        Spacer(Modifier.height(Gap.lg))
        val canSubmit = !submitting && !submitted && !d.signed &&
            (localDemo || (fix != null && (!d.needPhoto || photo != null)))
        LiquidSweepPill(
            label = if (localDemo) "开始本地演示" else "确认签到",
            pendingLabel = if (localDemo) "签到中" else "正在提交",
            successLabel = if (localDemo) "签到成功" else "已签到",
            pending = submitting, success = submitted || successMorph, enabled = canSubmit,
            settled = sweepSettled,
            expanded = true,
            modifier = Modifier.fillMaxWidth().onGloballyPositioned { coords ->
                val pos = coords.positionInWindow()
                pillCenter = Offset(pos.x + coords.size.width / 2f, pos.y + coords.size.height / 2f)
            },
            onClick = { if (localDemo) runLocalDemo() else submit() },
        )
        if (com.andaxin.BuildConfig.DEBUG) {
            Spacer(Modifier.height(Gap.sm))
            AppearanceButton(
                onClick = {
                    scope.launch {
                        successMorph = true
                        try {
                            delay(SWEEP_BEFORE_HOLD_MS)
                            val before = if (areSweepAnimationsEnabled()) captureWindowSnapshot(context) else null
                            if (before == null) {
                                note = "演示成功（本地模拟，未提交签到；当前无法播放全屏动画）"
                                noteBad = false
                                return@launch
                            }
                            note = "演示成功（本地模拟，未提交签到）"
                            noteBad = false
                            sweepBefore = before
                            sweepAfter = null
                            withFrameNanos { }
                            withFrameNanos { }
                            submitted = true
                            sweepSettled = true
                            withFrameNanos { }
                            withFrameNanos { }
                            val after = captureWindowSnapshot(context)
                            sweepAfter = after
                            if (after != null) {
                                withTimeoutOrNull(8_000) { snapshotFlow { sweepBefore == null }.first { it } }
                            }
                        } finally {
                            sweepBefore = null
                            sweepAfter = null
                            sweepSettled = false
                            submitted = false
                            successMorph = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                    Text(if (localDemo) "播放成功动画（本地演示，不提交）" else "演示：模拟签到成功（不提交）", fontSize = Type.meta, color = appearancePrimary())
            }
        }
        Spacer(Modifier.height(Gap.sm))
        Text(
            text = if (localDemo) "本地演示模式：不上传、不提交签到。" else "只在你按下这颗按钮时发送。照片会先传到学校文件服务，再提交这一场签到。",
            fontSize = Type.micro,
            color = ink.faint,
            lineHeight = Type.microLine,
        )
        note?.let {
            Spacer(Modifier.height(Gap.sm))
            Text(
                text = it,
                fontSize = Type.meta,
                color = if (noteBad) appearanceError() else good,
            )
        }
        Spacer(Modifier.height(Gap.xxl))
        }
        }
        }
    }
    // 不放在 ScaffoldPage 的内容里：加载/已签到分支的 return 不应移除正在播放的波纹。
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

@Composable
private fun LocalSweepDemoScreen(onBack: () -> Unit) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            webView?.let {
                it.stopLoading()
                it.webViewClient = WebViewClientCompat()
                it.destroy()
            }
            webView = null
        }
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { viewContext ->
            val assetLoader = WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(viewContext))
                .build()
            WebView(viewContext).apply {
                webView = this
                setBackgroundColor(android.graphics.Color.rgb(244, 245, 247))
                overScrollMode = View.OVER_SCROLL_NEVER
                settings.apply {
                    javaScriptEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    domStorageEnabled = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(false)
                }
                webViewClient = object : WebViewClientCompat() {
                    override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                        Log.i("LocalSweepWebView", "pageStarted=$url")
                    }

                    override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                        Log.e("LocalSweepWebView", "rendererGone crashed=${detail.didCrash()} priority=${detail.rendererPriorityAtExit()}")
                        return true
                    }

                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                        val uri = request.url
                        if (uri.scheme == "https" && uri.host == WebViewAssetLoader.DEFAULT_DOMAIN) {
                            Log.d("LocalSweepWebView", "asset=${uri.path}")
                            return assetLoader.shouldInterceptRequest(uri)
                                ?: WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                        }
                        Log.w("LocalSweepWebView", "blocked=${uri.scheme}://${uri.host}${uri.path}")
                        return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                    }

                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val uri = request.url
                        Log.i("LocalSweepWebView", "navigation=${uri.scheme}://${uri.host}${uri.path}")
                        if (uri.scheme == "andaxin-demo" && uri.host == "back") onBack()
                        return true
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                        Log.i("LocalSweepWebView", "console ${message.messageLevel()}: ${message.message()} @ ${message.sourceId()}:${message.lineNumber()}")
                        return true
                    }
                }
                loadUrl("https://${WebViewAssetLoader.DEFAULT_DOMAIN}/assets/sweep-demo/index.html")
            }
        },
    )
}

private fun parseAt(date: String, time: String): LocalDateTime? {
    if (date.isBlank() || time.isBlank()) return null
    return runCatching {
        LocalDateTime.of(LocalDate.parse(date), LocalTime.parse(time))
    }.getOrNull()
}

private fun withMeter(raw: String): String {
    val t = raw.trim()
    return if (t.isNotEmpty() && t.all { it.isDigit() || it == '.' }) "$t 米" else t
}

private fun locReasonBad(reason: String?, locating: Boolean): Boolean =
    !locating && !reason.isNullOrBlank() && (reason.contains("没给") || reason.contains("没拿到"))

internal fun decodePreview(file: File): ImageBitmap? = runCatching {
    if (Build.VERSION.SDK_INT >= 28) {
        val source = ImageDecoder.createSource(file)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val w = info.size.width.coerceAtLeast(1)
            val h = info.size.height.coerceAtLeast(1)
            decoder.setTargetSampleSize((minOf(w, h) / 900).coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = false
        }.asImageBitmap()
    } else {
        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
        BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
    }
}.getOrNull()
