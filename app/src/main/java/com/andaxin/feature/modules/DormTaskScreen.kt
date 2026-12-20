package com.andaxin.feature.modules

import com.andaxin.core.design.AppearanceButton
import com.andaxin.core.design.SecondaryActionButton
import com.andaxin.core.design.SecondaryTextField
import android.Manifest
import android.content.Context
import android.location.Geocoder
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
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import com.andaxin.data.capture.DormSupplementInfo
import com.andaxin.feature.brief.ScaffoldPage
import com.andaxin.shell.Hairline
import com.andaxin.shell.RowLine
import com.andaxin.shell.Sheet
import com.andaxin.shell.adxViewModel
import com.andaxin.shell.enterFade
import java.io.File
import java.io.ByteArrayInputStream
import java.io.FileOutputStream
import java.io.IOException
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
private class DormTaskDraft {
    val pending = mutableStateOf<File?>(null)
    val photo = mutableStateOf<File?>(null)
    val supplementPhotos = mutableStateOf<List<Pair<Uri, File>>>(emptyList())
    val supplementDescription = mutableStateOf("")
    val supplementPlace = mutableStateOf("")
    val supplementSubmitted = mutableStateOf(false)
}

private class DormTaskDraftViewModel : ViewModel() {
    private val tasks = mutableStateMapOf<String, DormTaskDraft>()

    fun forTask(dateId: String): DormTaskDraft = tasks.getOrPut(dateId, ::DormTaskDraft)

    override fun onCleared() {
        tasks.values.forEach { draft ->
            draft.pending.value?.delete()
            draft.photo.value?.delete()
            draft.supplementPhotos.value.forEach { it.second.delete() }
        }
        super.onCleared()
    }
}

@Composable
fun DormTaskScreen(dateId: String, onBack: () -> Unit, localDemo: Boolean = false) {
    if (localDemo) {
        LocalSweepDemoScreen(onBack)
        return
    }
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
    var supplementInfo by remember(dateId) { mutableStateOf<DormSupplementInfo?>(null) }
    var supplementWhy by remember(dateId) { mutableStateOf<String?>(null) }

    var fix by remember(dateId) { mutableStateOf<GpsFeed.Fix?>(null) }
    var locating by remember(dateId) { mutableStateOf(false) }
    var locWhy by remember(dateId) { mutableStateOf<String?>(null) }

    // 相机拍出来的原图；pending 是"已经建好文件、等相机写"，取消时删掉，别留一堆空文件
    var pending by draft.pending
    var photo by draft.photo
    var preview by remember(dateId) { mutableStateOf<ImageBitmap?>(null) }
    var supplementPhotoPreviews by remember(dateId) { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }

    var submitting by remember(dateId) { mutableStateOf(false) }
    var submitted by remember(dateId) { mutableStateOf(false) }
    val successSweep = remember(dateId) { Animatable(0f) }
    var note by remember(dateId) { mutableStateOf<String?>(null) }
    var noteBad by remember(dateId) { mutableStateOf(false) }
    var supplementDescription by draft.supplementDescription
    var supplementPlace by draft.supplementPlace
    var supplementPhotos by draft.supplementPhotos
    var preparingSupplementPhotos by remember(dateId) { mutableStateOf(false) }
    var supplementSubmitting by remember(dateId) { mutableStateOf(false) }
    var supplementSubmitted by draft.supplementSubmitted
    var now by remember(dateId) { mutableStateOf(LocalDateTime.now()) }

    suspend fun load() {
        loading = true
        why = null
        graph.dormBoard.taskInfo(dateId).fold(
            onSuccess = { info = it; loading = false },
            onFailure = { why = it.message ?: "签到详情没拉到"; loading = false },
        )
    }

    suspend fun loadSupplement() {
        supplementWhy = null
        graph.dormBoard.supplementInfo(dateId).fold(
            onSuccess = { supplementInfo = it },
            onFailure = { supplementWhy = it.message ?: "补签状态没拉到" },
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
            val resolvedFix = fresh ?: fix
            if (resolvedFix != null && supplementPlace.isBlank()) {
                val address = withContext(Dispatchers.IO) {
                    runCatching { reverseGeocode(context, resolvedFix.where.latitude, resolvedFix.where.longitude) }.getOrNull()
                }
                if (!address.isNullOrBlank() && supplementPlace.isBlank()) supplementPlace = address
            }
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

    val pickSupplementPhotos = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(10),
    ) { picked ->
        if (picked.isEmpty()) return@rememberLauncherForActivityResult
        if (supplementSubmitted) {
            note = "补签申请已提交，不能再次修改附件"
            noteBad = true
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            preparingSupplementPhotos = true
            note = null
            val existing = supplementPhotos.toMutableList()
            val seen = existing.map { it.first }.toMutableSet()
            for (uri in picked.distinct()) {
                if (!seen.add(uri)) continue
                if (existing.size >= 10) {
                    note = "补签附件最多 10 张，超出的没有添加"
                    noteBad = true
                    break
                }
                val file = withContext(Dispatchers.IO) { copySupplementPhoto(context, uri) }
                    file.fold(
                    onSuccess = { copied ->
                        if (supplementSubmitted) copied.delete() else existing += uri to copied
                    },
                    onFailure = {
                        note = it.message ?: "有图片无法读取"
                        noteBad = true
                    },
                )
            }
            supplementPhotos = existing
            preparingSupplementPhotos = false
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

    fun submit() {
        val d = info ?: return
        val f = fix ?: return
        if (d.needPhoto && photo == null) {
            note = "这一场要照片，先拍一张"
            noteBad = true
            return
        }
        if (submitting) return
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
                        submitted = true
                        scope.launch {
                            successSweep.snapTo(0f)
                            successSweep.animateTo(1f, animationSpec = tween(durationMillis = 900))
                        }
                        photo?.delete()
                        photo = null
                        preview = null
                        note = "签到成功"
                        noteBad = false
                        /*
                         * 不能只把本地那份 copy(signed = true)：签到时间是服务端这发提交之后才写上的，
                         * 不重拉详情就永远是 null（10-21 晚装机看到的那个"签到时间 null"就是这一步漏了）。
                         * load() 失败也不回退成功态 —— 签到本身已经过了。
                         */
                        load()
                        loadSupplement()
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
                submitting = false
            }
        }
    }

    LaunchedEffect(photo) {
        val file = photo
        preview = file?.let { withContext(Dispatchers.IO) { decodePreview(it) } }
        if (file != null && preview == null) {
            note = "照片读不出来，重拍一张"
            noteBad = true
        }
    }

    fun submitSupplement() {
        if (supplementSubmitting || supplementSubmitted) return
        val d = info ?: return
        val gate = supplementInfo ?: return
        val description = supplementDescription.trim()
        if (!gate.canApply) {
            note = "这条任务当前不允许申请补签"
            noteBad = true
            return
        }
        if (description.isBlank()) {
            note = "请填写补签原因"
            noteBad = true
            return
        }
        if (description.length > 500) {
            note = "补签原因最多 500 字"
            noteBad = true
            return
        }
        if (gate.obtainPersonLocation == "1" && (fix == null || supplementPlace.isBlank())) {
            note = if (fix == null) "这条补签要求定位，请先获取当前位置" else "请补充定位地点名称"
            noteBad = true
            return
        }
        supplementSubmitting = true
        scope.launch {
            note = null
            try {
                val uploaded = mutableListOf<String>()
                for ((_, file) in supplementPhotos) {
                    val result = graph.dormBoard.uploadSupplementPhoto(file)
                    val url = result.getOrElse {
                        note = it.message ?: "补签照片没传上去"
                        noteBad = true
                        return@launch
                    }
                    uploaded += url
                }
                val bd = fix?.let { Geo.wgsToBd(it.where.latitude, it.where.longitude) }
                val latLng = bd?.let { String.format(Locale.US, "%.6f,%.6f", it.longitude, it.latitude) }.orEmpty()
                graph.dormBoard.submitSupplement(
                    dateId = d.dateId,
                    description = description,
                    fileUrls = uploaded,
                    place = if (gate.obtainPersonLocation == "1") supplementPlace.trim() else "",
                    latLng = if (gate.obtainPersonLocation == "1") latLng else "",
                ).fold(
                    onSuccess = {
                        supplementSubmitted = true
                        supplementPhotos.forEach { it.second.delete() }
                        supplementPhotos = emptyList()
                        supplementPhotoPreviews = emptyMap()
                        note = "补签申请已提交"
                        noteBad = false
                        loadSupplement()
                    },
                    onFailure = {
                        note = it.message ?: "补签申请没通过"
                        noteBad = true
                    },
                )
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                note = error.message ?: "补签申请没通过"
                noteBad = true
            } finally {
                supplementSubmitting = false
            }
        }
    }

    LaunchedEffect(dateId, localDemo) { if (!localDemo) { load(); loadSupplement() } else loading = false }
    LaunchedEffect(dateId) {
        while (!localDemo) {
            delay(15_000)
            now = LocalDateTime.now()
        }
    }

    ScaffoldPage(title = "签到", onBack = onBack, onRefresh = { if (!localDemo) { load(); loadSupplement() } }) {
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
        val supplement = supplementInfo
        val canNormalSign = !d.signed && !submitted && d.signinMode == "1" && sameDay &&
            (if (start != null && end != null) !before && !after else d.status == "0")
        val open = canNormalSign
        val phase = when {
            d.signed || submitted -> "已签到"
            supplement?.replenish == "1" || supplementSubmitted -> "补签申请已提交"
            supplement?.canApply == true -> "可申请补签"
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
        if (successSweep.isRunning) {
            Canvas(Modifier.matchParentSize()) {
                val band = size.width * 0.22f
                val center = -band + (size.width + 2f * band) * successSweep.value
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xFF34C759).copy(alpha = 0.2f),
                            Color(0xFF8FFFA8).copy(alpha = 0.82f),
                            Color(0xFF34C759).copy(alpha = 0.2f),
                            Color.Transparent,
                        ),
                        start = Offset(center - band, 0f),
                        end = Offset(center + band, size.height),
                    ),
                    size = Size(size.width, size.height),
                )
            }
        }
        }

        if (d.signinMode == "1" || d.signinMode == "2" || supplement != null || supplementWhy != null) {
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

        when {
            supplement?.replenish == "1" -> {
                Spacer(Modifier.height(Gap.md))
                Sheet {
                    Text("补签申请已提交", fontSize = Type.title, fontWeight = FontWeight.Medium, color = ink.strong)
                    if (supplement.replenishDate.isNotBlank()) {
                        Spacer(Modifier.height(Gap.xs))
                        Text(supplement.replenishDate, fontSize = Type.meta, color = ink.muted)
                    }
                }
            }
            supplementSubmitted -> {
                Spacer(Modifier.height(Gap.md))
                Sheet {
                    Text("补签申请已提交", fontSize = Type.title, fontWeight = FontWeight.Medium, color = ink.strong)
                    Spacer(Modifier.height(Gap.xs))
                    Text("申请结果以学校系统记录为准。", fontSize = Type.meta, color = ink.muted)
                }
            }
            supplement?.canApply == true && !d.signed && !submitted -> {
                Spacer(Modifier.height(Gap.md))
                Sheet {
                    Text("申请补签", fontSize = Type.title, fontWeight = FontWeight.SemiBold, color = ink.strong)
                    Spacer(Modifier.height(Gap.xs))
                    Text("说明未签到原因。照片最多 10 张，单张不超过 10 MB；选图不会上传，只有按下提交后才会发送。", fontSize = Type.meta, color = ink.muted, lineHeight = Type.metaLine)
                    Spacer(Modifier.height(Gap.sm))
                    SecondaryTextField(
                        value = supplementDescription,
                        onValueChange = { supplementDescription = it.take(500); note = null },
                        placeholder = "补签原因（必填，最多 500 字）",
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = false,
                        enabled = !supplementSubmitting,
                    )
                    Spacer(Modifier.height(Gap.xs))
                    Text("${supplementDescription.length}/500", fontSize = Type.micro, color = ink.faint)
                    Spacer(Modifier.height(Gap.sm))
                    supplementPhotos.forEachIndexed { index, (uri, file) ->
                        LaunchedEffect(file) {
                            val image = withContext(Dispatchers.IO) { decodePreview(file) }
                            if (image != null) supplementPhotoPreviews = supplementPhotoPreviews + (file.absolutePath to image)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val image = supplementPhotoPreviews[file.absolutePath]
                            if (image != null) {
                                Image(
                                    bitmap = image,
                                    contentDescription = "补签附件 ${index + 1}",
                                    modifier = Modifier
                                        .height(56.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            Text("附件 ${index + 1}", fontSize = Type.meta, color = ink.body)
                            Spacer(Modifier.weight(1f))
                            AppearanceButton(
                                onClick = {
                                    supplementPhotos = supplementPhotos.filterNot { it.first == uri }
                                    supplementPhotoPreviews = supplementPhotoPreviews - file.absolutePath
                                    file.delete()
                                },
                            ) { Text("移除", fontSize = Type.micro, color = appearancePrimary()) }
                        }
                        Spacer(Modifier.height(Gap.xs))
                    }
                    if (supplementPhotos.size < 10) {
                        SecondaryActionButton(
                            onClick = {
                                pickSupplementPhotos.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            enabled = !preparingSupplementPhotos && !supplementSubmitting,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                if (preparingSupplementPhotos) "正在读取图片…" else "选择补签照片（${supplementPhotos.size}/10）",
                                fontSize = Type.body,
                                color = appearancePrimary(),
                            )
                        }
                    }
                    if (supplement.obtainPersonLocation == "1") {
                        Spacer(Modifier.height(Gap.md))
                        Hairline()
                        Spacer(Modifier.height(Gap.sm))
                        Text("补签位置", fontSize = Type.title, fontWeight = FontWeight.Medium, color = ink.strong)
                        Text("需要定位并填写地点名称；坐标按 BD-09 经度、纬度提交。", fontSize = Type.micro, color = ink.faint)
                        Spacer(Modifier.height(Gap.xs))
                        SecondaryTextField(
                            value = supplementPlace,
                            onValueChange = { supplementPlace = it },
                            placeholder = "地点名称（可修改自动识别结果）",
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !supplementSubmitting,
                        )
                        Text(
                            text = fix?.let { f ->
                                val bd = Geo.wgsToBd(f.where.latitude, f.where.longitude)
                                String.format(Locale.US, "坐标 %.6f,%.6f", bd.longitude, bd.latitude)
                            } ?: (locWhy ?: "尚未获取位置"),
                            fontSize = Type.micro,
                            color = if (fix == null) appearanceError() else ink.faint,
                        )
                        AppearanceButton(
                            onClick = {
                                if (graph.gps.available) locate() else askLocation.launch(
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                                )
                            },
                        ) { Text(if (fix == null) "获取补签位置" else "重新定位", fontSize = Type.body, color = appearancePrimary()) }
                    }
                    Spacer(Modifier.height(Gap.md))
                    val canSubmitSupplement = !supplementSubmitting && !supplementSubmitted && !preparingSupplementPhotos &&
                        supplementDescription.isNotBlank() &&
                        (supplement.obtainPersonLocation != "1" || (fix != null && supplementPlace.isNotBlank()))
                    SecondaryActionButton(
                        onClick = { submitSupplement() },
                        enabled = canSubmitSupplement,
                        modifier = Modifier.fillMaxWidth(),
                        navigationSurfaceColor = appearancePrimary(),
                    ) {
                        Text(
                            if (supplementSubmitting) "正在提交补签…" else "提交补签申请",
                            fontSize = Type.title,
                            fontWeight = FontWeight.Medium,
                            color = if (canSubmitSupplement) appearanceOnPrimary() else ink.faint,
                        )
                    }
                    note?.let {
                        Spacer(Modifier.height(Gap.sm))
                        Text(it, fontSize = Type.meta, color = if (noteBad) appearanceError() else good)
                    }
                }
            }
            supplement == null && supplementWhy != null -> {
                Spacer(Modifier.height(Gap.md))
                Sheet {
                    Text("补签状态暂时没拿到", fontSize = Type.title, color = ink.strong)
                    Spacer(Modifier.height(Gap.xs))
                    Text(supplementWhy.orEmpty(), fontSize = Type.meta, color = appearanceError())
                    AppearanceButton(onClick = { scope.launch { loadSupplement() } }) {
                        Text("重试读取补签状态", fontSize = Type.body, color = appearancePrimary())
                    }
                }
            }
        }

        if (d.signed || submitted) {
            Spacer(Modifier.height(Gap.lg))
            Spacer(Modifier.height(Gap.xxl))
            return@ScaffoldPage
        }

        if (!open && (supplement?.canApply != true || d.signed || submitted) && supplement?.replenish != "1" && !supplementSubmitted) {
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
        val canSubmit = !localDemo && !submitting && fix != null && (!d.needPhoto || photo != null)
        if (!localDemo) SecondaryActionButton(
            onClick = { submit() },
            enabled = canSubmit,
            modifier = Modifier.fillMaxWidth(),
            navigationSurfaceColor = appearancePrimary(),
        ) {
            Text(
                text = if (submitting) "正在提交…" else "提交签到",
                color = if (canSubmit) appearanceOnPrimary() else ink.faint,
                fontSize = Type.title,
                fontWeight = FontWeight.Medium,
            )
        }
        if (com.andaxin.BuildConfig.DEBUG) {
            Spacer(Modifier.height(Gap.sm))
            AppearanceButton(
                onClick = {
                    scope.launch {
                        successSweep.snapTo(0f)
                        successSweep.animateTo(1f, animationSpec = tween(durationMillis = 1_200))
                    }
                    note = "演示成功（本地模拟，未提交签到）"
                    noteBad = false
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                    Text(if (localDemo) "播放成功动画（本地演示，不提交）" else "演示：模拟签到成功（不提交）", fontSize = Type.meta, color = appearancePrimary())
            }
        }
        Spacer(Modifier.height(Gap.sm))
        Text(
            text = if (localDemo) "本地演示模式：不定位、不上传、不提交签到。" else "只在你按下这颗按钮时发送。照片会先传到学校文件服务，再提交这一场签到。",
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
}

@Composable
private fun LocalSweepDemoScreen(onBack: () -> Unit) {
    val ink = LocalInk.current
    var showingWebDemo by remember { mutableStateOf(false) }

    ScaffoldPage(title = "签到", onBack = onBack, onRefresh = {}) {
        Box(Modifier.fillMaxWidth()) {
            Sheet {
                Text("宿舍签到 · 本地动画预览", fontSize = Type.title, fontWeight = FontWeight.SemiBold, color = ink.strong)
                Spacer(Modifier.height(Gap.xs))
                Text("${LocalDate.now()}  00:00 ~ 23:59", fontSize = Type.meta, color = ink.faint)
                Spacer(Modifier.height(Gap.sm))
                Text("本地动画预览（未签到）", fontSize = Type.body, fontWeight = FontWeight.Medium, color = ink.muted)
            }
        }
        Spacer(Modifier.height(Gap.md))
        Sheet {
            Text("本地演示模式", fontSize = Type.title, fontWeight = FontWeight.Medium, color = ink.strong)
            Spacer(Modifier.height(Gap.xs))
            Text("只播放界面动画；不定位、不上传照片、不请求签到接口。", fontSize = Type.body, color = ink.muted)
        }
        Spacer(Modifier.height(Gap.lg))
        AppearanceButton(onClick = { showingWebDemo = true }, modifier = Modifier.fillMaxWidth()) {
            Text("播放成功动画（本地演示，不提交）", fontSize = Type.meta, color = appearancePrimary())
        }
        Spacer(Modifier.height(Gap.sm))
        Text("演示完成也不会写入签到记录。", fontSize = Type.micro, color = ink.faint)
        Spacer(Modifier.height(Gap.xxl))
    }
    if (showingWebDemo) {
        val context = LocalContext.current
        Dialog(
            onDismissRequest = { showingWebDemo = false },
            properties = DialogProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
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
                                if (uri.scheme == "andaxin-demo" && uri.host == "back") {
                                    showingWebDemo = false
                                }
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
    }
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

@Suppress("DEPRECATION")
private fun reverseGeocode(context: Context, latitude: Double, longitude: Double): String? =
    Geocoder(context, Locale.getDefault())
        .getFromLocation(latitude, longitude, 1)
        ?.firstOrNull()
        ?.featureName
        ?.takeIf(String::isNotBlank)
        ?: Geocoder(context, Locale.getDefault())
            .getFromLocation(latitude, longitude, 1)
            ?.firstOrNull()
            ?.getAddressLine(0)
            ?.takeIf(String::isNotBlank)

private fun copySupplementPhoto(context: Context, uri: Uri): Result<File> = runCatching {
    val mime = context.contentResolver.getType(uri).orEmpty().lowercase(Locale.ROOT)
    if (mime !in setOf("image/jpeg", "image/png", "image/webp")) {
        throw IOException("只支持 JPG、PNG 或 WebP 图片")
    }
    val extension = when (mime) {
        "image/png" -> "png"
        "image/webp" -> "webp"
        else -> "jpg"
    }
    val dir = File(context.cacheDir, "dorm-supplement").apply { mkdirs() }
    val file = File(dir, "supplement_${System.currentTimeMillis()}_${System.nanoTime()}.$extension")
    try {
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("图片无法读取")
        input.use { source ->
            FileOutputStream(file).use { target ->
                val buffer = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val count = source.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > 10_240_000L) throw IOException("单张补签照片不能超过 10 MB")
                    target.write(buffer, 0, count)
                }
            }
        }
        if (file.length() == 0L) throw IOException("图片为空")
        file
    } catch (error: Exception) {
        file.delete()
        throw error
    }
}.fold(
    onSuccess = { Result.success(it) },
    onFailure = { Result.failure(it) },
)

/** 只用来预览，真正上传的仍是相机写下的原图。 */
private fun decodePreview(file: File): ImageBitmap? = runCatching {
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
