package com.andaxin.feature.about

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.andaxin.core.design.AppearanceButton
import com.andaxin.core.design.SecondaryActionButton
import com.andaxin.core.design.AppearanceCircularProgressIndicator
import com.andaxin.core.design.LocalAppearanceStyle
import com.andaxin.core.settings.AppearanceStyle
import io.github.suqi8.coui.kmp.basic.Surface as CouiSurface
import io.github.suqi8.coui.kmp.theme.COUITheme
import top.yukonga.miuix.kmp.basic.Surface as MiuixSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import com.andaxin.BuildConfig
import com.andaxin.app.LocalAppGraph
import com.andaxin.core.design.AndaXinTheme
import com.andaxin.core.design.Gap
import com.andaxin.core.design.LocalInk
import com.andaxin.core.design.Radius
import com.andaxin.core.design.Type
import com.andaxin.core.settings.DayNight
import com.andaxin.data.capture.LastUpdate
import com.andaxin.data.capture.Release
import com.andaxin.data.capture.downloadCandidates
import com.andaxin.data.capture.pickDownloadUrl
import com.andaxin.feature.web.encodeUrl
import com.andaxin.shell.Chip
import com.andaxin.shell.Hairline
import com.andaxin.shell.Sheet
import io.github.neoruaa.glasmio.icons.GlasmioIcon
import kotlinx.coroutines.launch

@Composable
internal fun UpdateCard(open: (String) -> Unit) {
    val graph = LocalAppGraph.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cur = BuildConfig.VERSION_NAME
    var channel by remember { mutableStateOf(if (cur.contains("-beta")) "beta" else "stable") }
    var latest by remember { mutableStateOf<Release?>(null) }
    var at by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var why by remember { mutableStateOf<String?>(null) }
    var cached by remember { mutableStateOf(false) }
    var queued by remember { mutableStateOf<String?>(null) }
    var queueFailed by remember { mutableStateOf(false) }
    var resolving by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val prefs = graph.store.snapshot()
        graph.store.peekString(prefs, LastUpdate.KEY_CHANNEL)?.takeIf { it == "beta" || it == "stable" }?.let { channel = it }
        LastUpdate.fromJson(graph.store.peekString(prefs, LastUpdate.KEY).orEmpty())?.let { c ->
            if (c.channel.isBlank() || c.channel == channel) {
                latest = c.release
                at = c.at
                cached = true
            }
        }
    }

    // 切渠道就是换了一条线：缓存结果不再作数，引导重新检测
    val pickChannel: (String) -> Unit = { c ->
        if (c != channel && !busy) {
            channel = c
            scope.launch { graph.store.setText(LastUpdate.KEY_CHANNEL, c) }
            latest = null
            at = ""
            cached = false
            why = null
            queued = null
        }
    }

    val state = updateCardState(cur, latest?.version, busy, why, cached)
    val check: () -> Unit = {
        if (!busy) {
            busy = true
            why = null
            queued = null
            queueFailed = false
            scope.launch {
                val result = graph.updates.check(cur, channel == "beta")
                busy = false
                val ok = result.getOrNull()
                if (ok == null) {
                    why = result.exceptionOrNull()?.message ?: "未能获取更新信息"
                } else {
                    latest = ok.latest
                    at = ok.checkedAt
                    cached = false
                    graph.store.setText(LastUpdate.KEY, LastUpdate.toJson(ok.latest, ok.newer, ok.checkedAt, channel))
                }
            }
        }
    }
    val download: () -> Unit = download@{
        val r = latest ?: return@download
        if (busy || resolving) return@download
        resolving = true
        queued = null
        queueFailed = false
        scope.launch {
            queued = "正在选择可用下载线路…"
            // 国内直连 GitHub 常断：先并发探测镜像与直连，校验响应头和 APK 文件头，再交给系统下载器。
            val chosen = runCatching { pickDownloadUrl(r.apkUrl) }.getOrNull()
            val url = chosen ?: r.apkUrl
            val viaMirror = chosen != null && chosen != r.apkUrl
            val result = runCatching {
                val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                val version = r.version.take(48)
                    .replace(Regex("[^A-Za-z0-9._-]+"), "-")
                    .trim('.', '_', '-')
                    .ifEmpty { "unknown" }
                val file = "app-$channel-$version-${java.util.UUID.randomUUID()}.apk"
                dm.enqueue(
                    DownloadManager.Request(Uri.parse(url))
                        .setTitle(file)
                        .setDescription("安大信 ${r.version}")
                        .setNotificationVisibility(
                            DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                        )
                        .setDestinationInExternalPublicDir(
                            android.os.Environment.DIRECTORY_DOWNLOADS, file
                        ),
                )
                file to viaMirror
            }
            result.onSuccess { (file, mirror) ->
                queued = if (mirror) {
                    "已交给系统下载：$file（国内镜像线路）。请在通知栏打开并确认安装。"
                } else {
                    "已交给系统下载：$file。请在通知栏打开并确认安装。"
                }
            }.onFailure {
                queueFailed = true
                queued = "系统下载器未能接收：${it.message ?: it.javaClass.simpleName}"
            }
            resolving = false
        }
    }

    UpdateCardContent(
        currentVersion = cur,
        latest = latest,
        checkedAt = at,
        state = state,
        error = why,
        queued = queued,
        queueFailed = queueFailed,
        onPrimary = if (state.primaryAction == UpdateAction.Download) download else check,
        onCheck = check,
        onRelease = { latest?.let { open("web/" + encodeUrl(it.pageUrl)) } },
        channel = channel,
        onChannel = pickChannel,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpdateCardContent(
    currentVersion: String,
    latest: Release?,
    checkedAt: String,
    state: UpdateCardState,
    error: String?,
    queued: String?,
    queueFailed: Boolean,
    onPrimary: () -> Unit,
    onCheck: () -> Unit,
    onRelease: () -> Unit,
    channel: String,
    onChannel: (String) -> Unit,
) {
    val ink = LocalInk.current
    val primary = updatePrimaryColor()
    Sheet(Modifier.padding(top = Gap.xl)) {
        UpdateCardHeader(channel == "beta", state)
        Spacer(Modifier.height(Gap.lg))
        Text("检测渠道", fontSize = Type.meta, color = ink.muted)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Chip("稳定版", picked = channel == "stable", onClick = { onChannel("stable") })
            Spacer(Modifier.width(Gap.xs))
            Chip("Beta 版", picked = channel == "beta", onClick = { onChannel("beta") })
        }
        Spacer(Modifier.height(Gap.md))
        Text("当前版本", fontSize = Type.meta, color = ink.muted)
        Text(
            currentVersion,
            fontSize = Type.body,
            lineHeight = Type.bodyLine,
            fontWeight = FontWeight.Medium,
            color = ink.strong,
        )
        Spacer(Modifier.height(Gap.md))
        Hairline()
        Spacer(Modifier.height(Gap.md))
        Text(state.latestLabel, fontSize = Type.meta, color = ink.muted)
        Text(
            latest?.version ?: when (state.phase) {
                UpdatePhase.Checking -> "等待检测结果"
                UpdatePhase.Error -> "暂未获取"
                else -> "尚未检测"
            },
            fontSize = if (latest == null) Type.body else Type.display,
            fontWeight = FontWeight.SemiBold,
            color = if (state.phase == UpdatePhase.Available) primary else ink.strong,
            modifier = Modifier.fillMaxWidth(),
        )
        latest?.date?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(Gap.xs))
            Text("发布于 $it", fontSize = Type.meta, lineHeight = Type.metaLine, color = ink.muted)
        }
        Spacer(Modifier.height(Gap.md))
        Text(
            state.description,
            fontSize = Type.meta,
            lineHeight = Type.metaLine,
            color = ink.body,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (checkedAt.isNotBlank()) {
            Spacer(Modifier.height(Gap.xs))
            Text("上次检测 $checkedAt", fontSize = Type.meta, lineHeight = Type.metaLine, color = ink.muted)
        }
        error?.let {
            Spacer(Modifier.height(Gap.sm))
            UpdateFeedback(it, failed = true)
        }
        queued?.let {
            Spacer(Modifier.height(Gap.sm))
            UpdateFeedback(it, failed = queueFailed)
        }
        Spacer(Modifier.height(Gap.lg))
        SecondaryActionButton(
            onClick = onPrimary,
            enabled = state.actionsEnabled,
            navigationSurfaceColor = primary,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text(
                state.primaryLabel,
                color = if (state.actionsEnabled) {
                    if (primary.luminance() > 0.179f) Color.Black else Color.White
                } else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                fontSize = Type.body,
                lineHeight = Type.bodyLine,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }
        if (state.primaryAction == UpdateAction.Download || latest?.pageUrl?.isNotBlank() == true) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalArrangement = Arrangement.spacedBy(Gap.xs),
            ) {
                if (state.primaryAction == UpdateAction.Download) {
                    AppearanceButton(onClick = onCheck, enabled = state.actionsEnabled, compact = true, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("重新检测", fontSize = Type.meta, lineHeight = Type.metaLine, textAlign = TextAlign.Center)
                    }
                }
                if (latest?.pageUrl?.isNotBlank() == true) {
                    AppearanceButton(onClick = onRelease, compact = true, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("查看发布页", fontSize = Type.meta, lineHeight = Type.metaLine, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        if (state.primaryAction == UpdateAction.Download || queued != null) {
            Spacer(Modifier.height(Gap.xs))
            Text("下载由系统管理，安装需要你确认。", fontSize = Type.meta, lineHeight = Type.metaLine, color = ink.muted)
        }
    }
}

@Composable
private fun UpdateCardHeader(beta: Boolean, state: UpdateCardState) {
    val ink = LocalInk.current
    val primary = updatePrimaryColor()
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val inlineStatus = maxWidth >= 300.dp && fontScale <= 1.3f
        Column {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Gap.sm)) {
                Box(
                    modifier = Modifier.size(40.dp).clip(Radius.field).background(primary.copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.phase == UpdatePhase.Checking) {
                        AppearanceCircularProgressIndicator(Modifier.size(22.dp))
                    } else {
                        GlasmioIcon("arrow.clockwise", contentDescription = null, tint = primary, size = 22.dp)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text("检测更新", fontSize = Type.title, fontWeight = FontWeight.SemiBold, color = ink.strong)
                    Text(if (beta) "Beta 更新通道" else "正式版更新通道", fontSize = Type.meta, lineHeight = Type.metaLine, color = ink.muted)
                }
                if (inlineStatus) UpdateStatusPill(state)
            }
            if (!inlineStatus) {
                Spacer(Modifier.height(Gap.sm))
                UpdateStatusPill(state, Modifier.padding(start = 48.dp))
            }
        }
    }
}

@Composable
private fun UpdateStatusPill(state: UpdateCardState, modifier: Modifier = Modifier) {
    val available = state.phase == UpdatePhase.Available
    val failed = state.phase == UpdatePhase.Error
    val (background, foreground) = updateStateColors(available, failed)
    UpdateFamilySurface(modifier, Radius.pill, background, foreground) {
        Text(
            state.status,
            fontSize = Type.meta,
            fontWeight = FontWeight.Medium,
            color = foreground,
            modifier = Modifier.padding(horizontal = Gap.md, vertical = Gap.xs),
        )
    }
}

@Composable
private fun UpdateFeedback(text: String, failed: Boolean) {
    val (background, foreground) = updateStateColors(available = false, failed = failed)
    UpdateFamilySurface(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = Radius.field,
        background = background,
        contentColor = foreground,
    ) {
        Text(
            text,
            fontSize = Type.meta,
            lineHeight = Type.metaLine,
            color = foreground,
            modifier = Modifier.padding(Gap.md),
        )
    }
}

@Composable
private fun UpdateFamilySurface(
    modifier: Modifier,
    shape: androidx.compose.ui.graphics.Shape,
    background: Color,
    contentColor: Color,
    content: @Composable () -> Unit,
) {
    when (LocalAppearanceStyle.current) {
        AppearanceStyle.Xiaomi -> MiuixSurface(
            modifier = modifier, shape = shape, color = background, contentColor = contentColor, content = content,
        )
        AppearanceStyle.COUI -> CouiSurface(
            modifier = modifier, shape = shape, color = background, contentColor = contentColor, content = content,
        )
        AppearanceStyle.Glass -> Surface(
            modifier = modifier, shape = shape, color = background, contentColor = contentColor, content = content,
        )
        AppearanceStyle.Auto -> error("Appearance style must be resolved at the app boundary")
    }
}

@Composable
private fun updatePrimaryColor(): Color = when (LocalAppearanceStyle.current) {
    AppearanceStyle.Xiaomi -> MiuixTheme.colorScheme.primary
    AppearanceStyle.COUI -> COUITheme.colorScheme.primary
    AppearanceStyle.Glass -> MaterialTheme.colorScheme.primary
    AppearanceStyle.Auto -> error("Appearance style must be resolved at the app boundary")
}

@Composable
private fun updateStateColors(available: Boolean, failed: Boolean): Pair<Color, Color> =
    when (LocalAppearanceStyle.current) {
        AppearanceStyle.Xiaomi -> when {
            failed -> MiuixTheme.colorScheme.error.copy(alpha = 0.14f) to MiuixTheme.colorScheme.error
            available -> MiuixTheme.colorScheme.primary.copy(alpha = 0.14f) to MiuixTheme.colorScheme.primary
            else -> MiuixTheme.colorScheme.surfaceContainer to MiuixTheme.colorScheme.onSurface
        }
        AppearanceStyle.COUI -> when {
            failed -> COUITheme.colorScheme.error.copy(alpha = 0.14f) to COUITheme.colorScheme.error
            available -> COUITheme.colorScheme.primary.copy(alpha = 0.14f) to COUITheme.colorScheme.primary
            else -> COUITheme.colorScheme.backgroundWithCard to COUITheme.colorScheme.labelPrimary
        }
        AppearanceStyle.Glass -> {
            val colors = MaterialTheme.colorScheme
            when {
                failed -> colors.errorContainer to colors.onErrorContainer
                available -> colors.primary to if (colors.primary.luminance() > 0.179f) Color.Black else Color.White
                else -> colors.surfaceVariant to colors.onSurfaceVariant
            }
        }
        AppearanceStyle.Auto -> error("Appearance style must be resolved at the app boundary")
    }

internal data class UpdateCardPreviewCase(val version: String?, val busy: Boolean = false, val error: String? = null, val cached: Boolean = false)

internal class UpdateCardPreviewCases : PreviewParameterProvider<UpdateCardPreviewCase> {
    override val values = sequenceOf(
        UpdateCardPreviewCase(null),
        UpdateCardPreviewCase(null, busy = true),
        UpdateCardPreviewCase("0.9.34"),
        UpdateCardPreviewCase("0.9.35"),
        UpdateCardPreviewCase("0.9.33"),
        UpdateCardPreviewCase("0.9.35", cached = true),
        UpdateCardPreviewCase("2026.11.21-preview-with-a-long-version-name-beta", error = "连接超时：暂时无法访问更新源。这里保留上次结果，请稍后重新检测。", cached = true),
    )
}

@Preview(name = "Light states", widthDp = 360, locale = "zh", showBackground = true)
@Preview(name = "Dark states", widthDp = 360, locale = "zh", showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large font narrow", widthDp = 320, locale = "zh", showBackground = true, fontScale = 1.8f)
@Composable
private fun UpdateCardPreview(@PreviewParameter(UpdateCardPreviewCases::class) case: UpdateCardPreviewCase) {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    AndaXinTheme(dayNight = if (dark) DayNight.Dark else DayNight.Light) {
        val release = case.version?.let {
            Release(it, "v$it", "2026-11-21 17:00（本地时间，完整发布日期）", "", "https://github.com/neoruaa/andaxin/releases/tag/v$it")
        }
        UpdateCardContent(
            currentVersion = "0.9.34",
            latest = release,
            checkedAt = if (release == null) "" else "2026-11-21 16:30",
            state = updateCardState("0.9.34", case.version, case.busy, case.error, case.cached),
            error = case.error,
            queued = null,
            queueFailed = false,
            onPrimary = {},
            onCheck = {},
            onRelease = {},
            channel = if (case.version?.contains("-beta") == true) "beta" else "stable",
            onChannel = {},
        )
    }
}
