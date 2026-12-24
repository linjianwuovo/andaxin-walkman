package com.andaxin.feature.about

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andaxin.core.design.Gap
import com.andaxin.core.design.LocalInk
import com.andaxin.core.design.Radius
import com.andaxin.core.design.SecondaryActionButton
import com.andaxin.core.design.Type
import com.andaxin.core.design.appearanceError
import com.andaxin.core.design.appearanceErrorContainer
import com.andaxin.core.net.HttpEngineConfig
import com.andaxin.core.net.createHttpEngine
import com.andaxin.data.capture.LastUpdate
import com.andaxin.data.capture.Release
import com.andaxin.data.capture.UpdateFeed
import com.andaxin.data.capture.pickDownloadUrl
import com.andaxin.feature.brief.BriefEnv
import com.andaxin.feature.web.encodeUrl
import com.andaxin.shell.Chip
import com.andaxin.shell.Hairline
import com.andaxin.shell.Sheet
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults

/**
 * 「检测更新」卡：查 GitHub Release、比版本、把安装包交给系统下载。
 *
 * 平移说明（iOS 对齐）：
 * - 下载走 BriefEnv.saveUrl（安卓=DownloadManager，iOS=NSURLSession 拉字节+分享面板），
 *   没接住就打开发布页兜底——App 自己不带下载器，也不在后台下载；
 * - 图标字形用 Text「↻」（shared 无 glasmio 依赖），主题走 MaterialTheme 单实现；
 * - 结果缓存在 Store（LastUpdate），重开 App 就能看到上次查到的版本。
 */
@Composable
internal fun UpdateCard(open: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val engine = remember { createHttpEngine(HttpEngineConfig()) }
    val cur = BriefEnv.versionName
    val feed = remember { UpdateFeed() }
    var channel by remember { mutableStateOf(if (cur.contains("-beta")) "beta" else "stable") }
    var latest by remember { mutableStateOf<Release?>(null) }
    var at by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var why by remember { mutableStateOf<String?>(null) }
    var cached by remember { mutableStateOf(false) }
    var queued by remember { mutableStateOf<String?>(null) }
    var queueFailed by remember { mutableStateOf(false) }
    var resolving by remember { mutableStateOf(false) }

    // 重开 App 就能看到上次查到的版本；不会自动重新检查
    LaunchedEffect(Unit) {
        val store = BriefEnv.graph.store
        val prefs = store.snapshot()
        store.peekString(prefs, LastUpdate.KEY_CHANNEL)?.takeIf { it == "beta" || it == "stable" }?.let { channel = it }
        LastUpdate.fromJson(store.peekString(prefs, LastUpdate.KEY).orEmpty())?.let { c ->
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
            scope.launch { BriefEnv.graph.store.setText(LastUpdate.KEY_CHANNEL, c) }
            latest = null
            at = ""
            cached = false
            why = null
            queued = null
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
            val chosen = runCatching { pickDownloadUrl(engine, r.apkUrl) }.getOrNull()
            val url = chosen ?: r.apkUrl
            val mirror = chosen != null && chosen != r.apkUrl
            val version = r.version.take(48).replace(Regex("[^A-Za-z0-9._-]+"), "-").trim('.', '_', '-').ifEmpty { "unknown" }
            val file = "app-$channel-$version.apk"
            if (BriefEnv.saveUrl?.invoke(file, url) == true) {
                queued = if (mirror) "已交给系统下载：$file（国内镜像线路）。下载完成后按系统提示处理。"
                    else "已交给系统下载：$file。下载完成后按系统提示处理。"
            } else {
                queueFailed = true
                queued = "系统下载没接住这一单，已打开发布页，可在页面里下载安装包。"
                open("web/" + encodeUrl(r.pageUrl))
            }
            resolving = false
        }
    }

    val check: () -> Unit = {
        if (!busy) {
            scope.launch {
                busy = true
                why = null
                val res = feed.check(cur, channel == "beta")
                busy = false
                res.fold(
                    onSuccess = { c ->
                        latest = c.latest
                        at = c.checkedAt
                        cached = false
                        BriefEnv.graph.store.setText(LastUpdate.KEY, LastUpdate.toJson(c.latest, c.newer, c.checkedAt, channel))
                    },
                    onFailure = { e ->
                        why = (e.message ?: "暂时无法确认最新版本，请重新检测。").take(120)
                    },
                )
            }
        }
    }

    val state = updateCardState(cur, latest?.version, busy, why, cached)
    UpdateCardContent(
        state = state,
        currentVersion = cur,
        latest = latest,
        checkedAt = at,
        why = why,
        queued = queued,
        queueFailed = queueFailed,
        onCheck = check,
        onDownload = download,
        channel = channel,
        onChannel = pickChannel,
    )
}

@Composable
private fun UpdateCardContent(
    state: UpdateCardState,
    currentVersion: String,
    latest: Release?,
    checkedAt: String,
    why: String?,
    queued: String?,
    queueFailed: Boolean,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    channel: String,
    onChannel: (String) -> Unit,
) {
    val ink = LocalInk.current
    val primary = updatePrimaryColor()
    val phaseColors = updateStateColors(
        available = state.phase == UpdatePhase.Available,
        failed = state.phase == UpdatePhase.Error,
    )
    Sheet(Modifier.padding(top = Gap.xl)) {
        Column(Modifier.padding(Gap.lg)) {
            UpdateCardHeader(state = state, colors = phaseColors)
            Spacer(Modifier.height(Gap.md))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("检测渠道", fontSize = Type.meta, color = ink.muted)
                Spacer(Modifier.width(Gap.sm))
                Chip("稳定版", picked = channel == "stable", onClick = { onChannel("stable") })
                Spacer(Modifier.width(Gap.xs))
                Chip("Beta 版", picked = channel == "beta", onClick = { onChannel("beta") })
            }
            Spacer(Modifier.height(Gap.xs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("当前版本", fontSize = Type.meta, color = ink.muted)
                Spacer(Modifier.width(Gap.sm))
                Text(currentVersion, fontSize = Type.body, fontWeight = FontWeight.SemiBold, color = ink.strong)
            }
            Spacer(Modifier.height(Gap.xs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(state.latestLabel, fontSize = Type.meta, color = ink.muted)
                Spacer(Modifier.width(Gap.sm))
                Text(latest?.version ?: "检测后显示", fontSize = Type.body, color = ink.body)
            }
            if (checkedAt.isNotBlank()) {
                Spacer(Modifier.height(Gap.xs))
                Text("上次检测：$checkedAt", fontSize = Type.micro, color = ink.faint)
            }
            Spacer(Modifier.height(Gap.md))
            Text(
                state.description,
                fontSize = Type.meta,
                lineHeight = Type.metaLine,
                color = ink.body,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (why != null) {
                Spacer(Modifier.height(Gap.sm))
                Text(
                    "这次没查到：$why",
                    fontSize = Type.meta,
                    lineHeight = Type.metaLine,
                    color = appearanceError(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (queued != null) {
                Spacer(Modifier.height(Gap.sm))
                UpdateFeedback(queued, queueFailed)
            }
            Spacer(Modifier.height(Gap.md))
            SecondaryActionButton(
                onClick = {
                    when (state.primaryAction) {
                        UpdateAction.Check -> onCheck()
                        UpdateAction.Download -> onDownload()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = state.actionsEnabled,
                navigationSurfaceColor = primary,
            ) {
                Text(
                    state.primaryLabel,
                    fontSize = Type.body,
                    lineHeight = Type.bodyLine,
                    textAlign = TextAlign.Center,
                    color = if (primary.luminance() > 0.179f) Color.Black else Color.White,
                )
            }
            Spacer(Modifier.height(Gap.sm))
            UpdateSecondaryRow(state, onCheck = onCheck, onOpenPage = onDownload)
            Spacer(Modifier.height(Gap.sm))
            Hairline()
            Spacer(Modifier.height(Gap.sm))
            Text(
                "下载交给系统管理，App 不在后台下载。安装包只认 https://github.com/linjianwuovo/andaxin-walkman 这一条下载地址。",
                fontSize = Type.micro,
                lineHeight = Type.metaLine,
                color = ink.faint,
            )
        }
    }
}

/** 头卡：40dp 图标盒 + 状态字。窄屏把状态折到第二行，别挤。 */
@Composable
private fun UpdateCardHeader(state: UpdateCardState, colors: Pair<Color, Color>) {
    val ink = LocalInk.current
    val primary = updatePrimaryColor()
    BoxWithConstraints {
        val density = LocalDensity.current
        val maxWidthDp = with(density) { constraints.maxWidth.toDp() }
        val inlineStatus = maxWidthDp >= 300.dp
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(Radius.field)
                    .background(primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                if (state.phase == UpdatePhase.Checking) {
                    CircularProgressIndicator(Modifier.size(22.dp))
                } else {
                    Text("↻", fontSize = 20.sp, color = primary)
                }
            }
            Spacer(Modifier.width(Gap.md))
            Column(Modifier.weight(1f)) {
                Text("检测更新", fontSize = Type.title, fontWeight = FontWeight.SemiBold, color = ink.strong)
                Text(
                    "查 GitHub Release，按版本号比对。",
                    fontSize = Type.micro,
                    lineHeight = Type.metaLine,
                    color = ink.muted,
                )
            }
            if (inlineStatus) {
                Spacer(Modifier.width(Gap.sm))
                UpdateStatusPill(state.status, colors)
            }
        }
        if (!inlineStatus) {
            Spacer(Modifier.height(Gap.xs))
            UpdateStatusPill(state.status, colors)
        }
    }
}

@Composable
private fun UpdateStatusPill(status: String, colors: Pair<Color, Color>) {
    Surface(
        shape = Radius.pill,
        color = colors.first,
        contentColor = colors.second,
    ) {
        Text(
            status,
            fontSize = Type.micro,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = Gap.sm, vertical = Gap.xxs),
        )
    }
}

@Composable
private fun UpdateFeedback(text: String, failed: Boolean) {
    val colors = updateStateColors(available = false, failed = failed)
    Surface(
        shape = Radius.field,
        color = colors.first,
        contentColor = colors.second,
    ) {
        Text(
            text,
            fontSize = Type.micro,
            lineHeight = Type.metaLine,
            modifier = Modifier
                .fillMaxWidth()
                .padding(Gap.sm)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/** 次级动作行：重新检测 / 下载新版（有新版时）。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpdateSecondaryRow(state: UpdateCardState, onCheck: () -> Unit, onOpenPage: () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Gap.sm, Alignment.End),
        modifier = Modifier.fillMaxWidth(),
    ) {
        val colors = secondaryButtonColors()
        MiuixButton(
            onClick = onCheck,
            modifier = Modifier.heightIn(min = 48.dp),
            enabled = state.actionsEnabled,
            colors = colors,
        ) {
            Text("重新检测", fontSize = Type.meta, lineHeight = Type.metaLine, textAlign = TextAlign.Center)
        }
        if (state.newer) {
            MiuixButton(
                onClick = onOpenPage,
                modifier = Modifier.heightIn(min = 48.dp),
                enabled = state.actionsEnabled,
                colors = colors,
            ) {
                Text("下载新版", fontSize = Type.meta, lineHeight = Type.metaLine, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun secondaryButtonColors() = ButtonDefaults.buttonColors(
    color = MaterialTheme.colorScheme.surfaceVariant,
    disabledColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
)

@Composable
private fun updatePrimaryColor(): Color = MaterialTheme.colorScheme.primary

/** 走线的字与底：失败=错误色系，有新版=主色系，其余=中性。 */
@Composable
private fun updateStateColors(available: Boolean, failed: Boolean): Pair<Color, Color> {
    val colors = MaterialTheme.colorScheme
    return when {
        failed -> appearanceErrorContainer() to appearanceError()
        available -> colors.primary.copy(alpha = 0.14f) to colors.primary
        else -> colors.surfaceVariant to colors.onSurfaceVariant
    }
}
