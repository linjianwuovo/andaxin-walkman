package com.andaxin.feature.modules

import android.Manifest
import android.content.Context
import android.location.Geocoder
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import com.andaxin.app.LocalAppGraph
import com.andaxin.core.design.AppearanceButton
import com.andaxin.core.design.Gap
import com.andaxin.core.design.LocalInk
import com.andaxin.core.design.Palette
import com.andaxin.core.design.SecondaryActionButton
import com.andaxin.core.design.SecondaryTextField
import com.andaxin.core.design.Type
import com.andaxin.core.design.appearanceError
import com.andaxin.core.design.appearanceOnPrimary
import com.andaxin.core.design.appearancePrimary
import com.andaxin.core.location.GpsFeed
import com.andaxin.core.map.Geo
import com.andaxin.data.capture.DormSupplementInfo
import com.andaxin.data.capture.DormTaskInfo
import com.andaxin.feature.brief.ScaffoldPage
import com.andaxin.shell.Hairline
import com.andaxin.shell.Sheet
import com.andaxin.shell.adxViewModel
import com.andaxin.shell.enterFade
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 补签申请单独成页，入口只放在查寝签到概览的任务行上。
 *
 * 接口契约沿用 [com.andaxin.data.capture.CaptureDormBoard]：
 * - 先读 app/dorm/getSupplementInfo，只有 canApply 为 true 才能申请；
 * - 选图阶段只落本地缓存，点提交后才逐张上传 app/file/uploadFileToFastdfs，
 *   再把返回的 URL 用逗号拼进 replenishFile；
 * - 需要定位时坐标按 BD-09 经度、纬度提交。
 */
private class SupplementDraft {
    val photos = mutableStateOf<List<Pair<Uri, File>>>(emptyList())
    val description = mutableStateOf("")
    val place = mutableStateOf("")
    val submitted = mutableStateOf(false)
}

private class SupplementDraftViewModel : ViewModel() {
    private val drafts = mutableStateMapOf<String, SupplementDraft>()

    fun forTask(dateId: String): SupplementDraft = drafts.getOrPut(dateId, ::SupplementDraft)

    override fun onCleared() {
        drafts.values.forEach { draft ->
            draft.photos.value.forEach { it.second.delete() }
        }
        super.onCleared()
    }
}

private fun supplementBlockedReason(gate: DormSupplementInfo): String = when {
    gate.signStatus == "1" -> "这条任务已经签到，不需要补签。"
    gate.replenish == "1" -> "补签申请已提交，结果以学校系统记录为准。"
    gate.status != "0" -> "任务结束后才能申请补签。"
    gate.isEndTimeUpdated != "1" -> "学校尚未更新任务结束时间，暂时不能申请补签。"
    gate.supplementStatus != "1" -> "学校当前没有开放这条任务的补签。"
    else -> "当前不能申请补签。"
}

@Composable
fun DormSupplementScreen(dateId: String, onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val ink = LocalInk.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val base = remember(dateId) { graph.dormBoard.lastTasks[dateId] }
    val draft = adxViewModel { SupplementDraftViewModel() }.forTask(dateId)

    var info by remember(dateId) { mutableStateOf<DormTaskInfo?>(null) }
    var gate by remember(dateId) { mutableStateOf<DormSupplementInfo?>(null) }
    var loading by remember(dateId) { mutableStateOf(true) }
    var why by remember(dateId) { mutableStateOf<String?>(null) }

    var description by draft.description
    var place by draft.place
    var photos by draft.photos
    var submitted by draft.submitted
    var photoPreviews by remember(dateId) { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    var preparingPhotos by remember(dateId) { mutableStateOf(false) }
    var submitting by remember(dateId) { mutableStateOf(false) }
    var note by remember(dateId) { mutableStateOf<String?>(null) }
    var noteBad by remember(dateId) { mutableStateOf(false) }

    var fix by remember(dateId) { mutableStateOf<GpsFeed.Fix?>(null) }
    var locating by remember(dateId) { mutableStateOf(false) }
    var locWhy by remember(dateId) { mutableStateOf<String?>(null) }

    val good = if (ink.dark) Palette.NightTeal else Palette.TealInk

    suspend fun loadGate() {
        loading = true
        why = null
        graph.dormBoard.taskInfo(dateId).onSuccess { info = it }
        graph.dormBoard.supplementInfo(dateId).fold(
            onSuccess = { gate = it },
            onFailure = { why = it.message ?: "补签状态没拉到" },
        )
        loading = false
    }

    LaunchedEffect(dateId) { loadGate() }

    // 提交请求在途时吞掉系统返回，避免页面退出后结果无处落地；其他时候交还 NavHost。
    BackHandler(enabled = submitting) { }

    fun locate() {
        if (!graph.gps.available && fix == null) {
            locWhy = "没给定位权限"
            return
        }
        scope.launch {
            locating = true
            locWhy = null
            graph.gps.lastKnown()?.let { known ->
                if (fix == null) fix = GpsFeed.Fix(known, 0.0, 0f, true)
            }
            val fresh = withTimeoutOrNull(8_000) {
                runCatching { graph.gps.fixes().first() }.getOrNull()
            }
            if (fresh != null) fix = fresh
            val resolvedFix = fresh ?: fix
            if (resolvedFix != null && place.isBlank()) {
                val address = withContext(Dispatchers.IO) {
                    runCatching { reverseGeocode(context, resolvedFix.where.latitude, resolvedFix.where.longitude) }.getOrNull()
                }
                if (!address.isNullOrBlank() && place.isBlank()) place = address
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
            locWhy = "没给定位权限，补签这一步需要它"
        }
    }

    val pickSupplementPhotos = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(10),
    ) { picked ->
        if (picked.isEmpty()) return@rememberLauncherForActivityResult
        if (submitted) {
            note = "补签申请已提交，不能再次修改附件"
            noteBad = true
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            preparingPhotos = true
            note = null
            val existing = photos.toMutableList()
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
                        if (submitted) copied.delete() else existing += uri to copied
                    },
                    onFailure = {
                        note = it.message ?: "有图片无法读取"
                        noteBad = true
                    },
                )
            }
            photos = existing
            preparingPhotos = false
        }
    }

    fun submitSupplement() {
        if (submitting || submitted) return
        val currentGate = gate ?: return
        val currentInfo = info
        val text = description.trim()
        if (!currentGate.canApply || currentInfo?.signed == true) {
            note = "这条任务当前不允许申请补签"
            noteBad = true
            return
        }
        if (text.isBlank()) {
            note = "请填写补签原因"
            noteBad = true
            return
        }
        if (text.length > 500) {
            note = "补签原因最多 500 字"
            noteBad = true
            return
        }
        if (currentGate.obtainPersonLocation == "1" && (fix == null || place.isBlank())) {
            note = if (fix == null) "这条补签要求定位，请先获取当前位置" else "请补充定位地点名称"
            noteBad = true
            return
        }
        submitting = true
        scope.launch {
            note = null
            try {
                val uploaded = mutableListOf<String>()
                for ((_, file) in photos) {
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
                    dateId = dateId,
                    description = text,
                    fileUrls = uploaded,
                    place = if (currentGate.obtainPersonLocation == "1") place.trim() else "",
                    latLng = if (currentGate.obtainPersonLocation == "1") latLng else "",
                ).fold(
                    onSuccess = {
                        submitted = true
                        photos.forEach { it.second.delete() }
                        photos = emptyList()
                        photoPreviews = emptyMap()
                        note = null
                        loadGate()
                    },
                    onFailure = {
                        note = it.message ?: "补签没交上去"
                        noteBad = true
                    },
                )
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                note = error.message ?: "补签没交上去"
                noteBad = true
            } finally {
                submitting = false
            }
        }
    }

    val taskTitle = info?.title?.takeIf { it.isNotBlank() }
        ?: base?.title?.takeIf { it.isNotBlank() }
        ?: "签到任务"
    val meta = listOfNotNull(
        info?.date ?: base?.date,
        (info?.startAt ?: base?.startAt)?.let { startAt ->
            val endAt = info?.endAt ?: base?.endAt
            if (endAt.isNullOrBlank()) startAt else "$startAt ~ $endAt"
        },
    ).filter { it.isNotBlank() }.joinToString("  ")
    val statusLine = when {
        submitted || gate?.replenish == "1" -> "补签申请已提交"
        info?.signed == true || gate?.signStatus == "1" -> "已签到"
        gate?.canApply == true -> "可申请补签"
        gate != null -> "当前不能补签"
        else -> "正在读取补签状态"
    }

    ScaffoldPage(title = "申请补签", onBack = { if (!submitting) onBack() }, onRefresh = { loadGate() }) {
        Sheet(modifier = Modifier.enterFade()) {
            Text(taskTitle, fontSize = Type.title, fontWeight = FontWeight.SemiBold, color = ink.strong)
            if (meta.isNotBlank()) {
                Spacer(Modifier.height(Gap.xs))
                Text(meta, fontSize = Type.meta, color = ink.faint)
            }
            Spacer(Modifier.height(Gap.xs))
            Text(statusLine, fontSize = Type.body, fontWeight = FontWeight.Medium, color = ink.body)
        }

        if (submitted || gate?.replenish == "1") {
            Spacer(Modifier.height(Gap.md))
            Sheet {
                Text("补签申请已提交", fontSize = Type.title, fontWeight = FontWeight.Medium, color = ink.strong)
                Spacer(Modifier.height(Gap.xs))
                Text("申请结果以学校系统记录为准。", fontSize = Type.meta, color = ink.muted)
                Spacer(Modifier.height(Gap.md))
                SecondaryActionButton(
                    onClick = onBack,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("返回查寝签到", fontSize = Type.body, color = appearancePrimary())
                }
            }
            Spacer(Modifier.height(Gap.xxl))
            return@ScaffoldPage
        }

        val currentGate = gate
        if (currentGate == null) {
            Spacer(Modifier.height(Gap.md))
            if (why != null) {
                Sheet {
                    Text("补签状态暂时没拿到", fontSize = Type.title, color = ink.strong)
                    Spacer(Modifier.height(Gap.xs))
                    Text(why.orEmpty(), fontSize = Type.meta, color = appearanceError())
                    Spacer(Modifier.height(Gap.xs))
                    AppearanceButton(onClick = { scope.launch { loadGate() } }) {
                        Text("重试读取补签状态", fontSize = Type.body, color = appearancePrimary())
                    }
                }
            } else {
                Text("正在读取补签状态…", fontSize = Type.meta, color = ink.faint)
            }
            Spacer(Modifier.height(Gap.xxl))
            return@ScaffoldPage
        }

        if (!currentGate.canApply || info?.signed == true) {
            Spacer(Modifier.height(Gap.md))
            Sheet {
                Text("当前不能申请补签", fontSize = Type.title, fontWeight = FontWeight.Medium, color = ink.strong)
                Spacer(Modifier.height(Gap.xs))
                Text(
                    if (info?.signed == true) "这条任务已经签到，不需要补签。" else supplementBlockedReason(currentGate),
                    fontSize = Type.body,
                    color = ink.muted,
                )
                Spacer(Modifier.height(Gap.xs))
                AppearanceButton(onClick = { scope.launch { loadGate() } }, enabled = !loading) {
                    Text(if (loading) "正在刷新…" else "刷新补签状态", fontSize = Type.body, color = appearancePrimary())
                }
            }
            Spacer(Modifier.height(Gap.xxl))
            return@ScaffoldPage
        }

        Spacer(Modifier.height(Gap.md))
        Sheet {
            Text("申请补签", fontSize = Type.title, fontWeight = FontWeight.SemiBold, color = ink.strong)
            Spacer(Modifier.height(Gap.xs))
            Text(
                "说明未签到原因。照片最多 10 张，单张不超过 10 MB；选图不会上传，只有按下提交后才会发送。",
                fontSize = Type.meta,
                color = ink.muted,
                lineHeight = Type.metaLine,
            )
            Spacer(Modifier.height(Gap.sm))
            SecondaryTextField(
                value = description,
                onValueChange = { description = it.take(500); note = null },
                placeholder = "补签原因（必填，最多 500 字）",
                modifier = Modifier.fillMaxWidth(),
                singleLine = false,
                enabled = !submitting,
            )
            Spacer(Modifier.height(Gap.xs))
            Text("${description.length}/500", fontSize = Type.micro, color = ink.faint)
            Spacer(Modifier.height(Gap.sm))
            photos.forEachIndexed { index, (uri, file) ->
                LaunchedEffect(file) {
                    val image = withContext(Dispatchers.IO) { decodePreview(file) }
                    if (image != null) photoPreviews = photoPreviews + (file.absolutePath to image)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val image = photoPreviews[file.absolutePath]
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
                            photos = photos.filterNot { it.first == uri }
                            photoPreviews = photoPreviews - file.absolutePath
                            file.delete()
                        },
                        enabled = !submitting,
                    ) { Text("移除", fontSize = Type.micro, color = appearancePrimary()) }
                }
                Spacer(Modifier.height(Gap.xs))
            }
            if (photos.size < 10) {
                SecondaryActionButton(
                    onClick = {
                        pickSupplementPhotos.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    enabled = !preparingPhotos && !submitting,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (preparingPhotos) "正在读取图片…" else "选择补签照片（${photos.size}/10）",
                        fontSize = Type.body,
                        color = appearancePrimary(),
                    )
                }
            }
            if (currentGate.obtainPersonLocation == "1") {
                Spacer(Modifier.height(Gap.md))
                Hairline()
                Spacer(Modifier.height(Gap.sm))
                Text("补签位置", fontSize = Type.title, fontWeight = FontWeight.Medium, color = ink.strong)
                Text(
                    "需要定位并填写地点名称；坐标按 BD-09 经度、纬度提交。",
                    fontSize = Type.micro,
                    color = ink.faint,
                )
                Spacer(Modifier.height(Gap.xs))
                SecondaryTextField(
                    value = place,
                    onValueChange = { place = it },
                    placeholder = "地点名称（可修改自动识别结果）",
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !submitting,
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
                    enabled = !submitting && !locating,
                ) {
                    Text(
                        if (locating) "正在定位…" else if (fix == null) "获取补签位置" else "重新定位",
                        fontSize = Type.body,
                        color = appearancePrimary(),
                    )
                }
            }
            Spacer(Modifier.height(Gap.md))
            val canSubmit = !submitting && !submitted && !preparingPhotos &&
                description.isNotBlank() &&
                (currentGate.obtainPersonLocation != "1" || (fix != null && place.isNotBlank()))
            SecondaryActionButton(
                onClick = { submitSupplement() },
                enabled = canSubmit,
                modifier = Modifier.fillMaxWidth(),
                navigationSurfaceColor = appearancePrimary(),
            ) {
                Text(
                    if (submitting) "正在提交补签…" else "提交补签申请",
                    fontSize = Type.title,
                    fontWeight = FontWeight.Medium,
                    color = if (canSubmit) appearanceOnPrimary() else ink.faint,
                )
            }
            note?.let {
                Spacer(Modifier.height(Gap.sm))
                Text(it, fontSize = Type.meta, color = if (noteBad) appearanceError() else good)
            }
        }
        Spacer(Modifier.height(Gap.xxl))
    }
}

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
