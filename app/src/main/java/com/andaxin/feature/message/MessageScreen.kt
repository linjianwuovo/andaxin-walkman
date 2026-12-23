package com.andaxin.feature.message

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import com.andaxin.core.design.AppearanceContentRow
import com.andaxin.core.design.LocalAppearanceStyle
import com.andaxin.core.design.appearancePageBackground
import com.andaxin.core.design.appearanceError
import com.andaxin.core.design.appearancePrimary
import com.andaxin.core.settings.AppearanceStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andaxin.shell.Refreshable
import com.andaxin.shell.pressClick
import com.andaxin.app.LocalAppGraph
import com.andaxin.core.design.Gap
import com.andaxin.core.design.LocalInk
import com.andaxin.core.design.Rhythm
import com.andaxin.core.design.Type
import com.andaxin.data.MessageItem
import com.andaxin.shell.Hairline
import com.andaxin.shell.Sheet
import com.andaxin.shell.adxViewModel
import com.andaxin.shell.ErrorLine
import com.andaxin.shell.ShelfTail
import com.andaxin.shell.registerShelfNavigationViewport
import com.andaxin.state.MessageModel
import kotlinx.coroutines.launch

@Composable
fun MessageScreen(modifier: Modifier = Modifier, open: (String) -> Unit = {}) {
    val graph = LocalAppGraph.current
    val model = adxViewModel { MessageModel(it.messages) }
    val state by model.state.collectAsStateWithLifecycle()
    var aiUnread by remember { mutableIntStateOf(-1) }
    var aiBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun refreshAiUnread() {
        aiBusy = true
        aiUnread = graph.fifApi.unread()
        aiBusy = false
    }

    LaunchedEffect(Unit) { refreshAiUnread() }

    // 下拉一次重拉这一屏：新消息不用杀进程重开才看得见
    Refreshable(
        {
            model.refresh()
            refreshAiUnread()
        },
        modifier.fillMaxSize().appearancePageBackground(),
    ) {
        val scroll = rememberScrollState()
        // 把这一屏的滚动范围报给底栏，收起/展开才有判据（见 ShelfPageViewport.kt）。
        registerShelfNavigationViewport(scroll)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(horizontal = Gap.screen),
        ) {
            Spacer(Modifier.height(Gap.md))
            val unreadCount = state.items.count { it.unread }
            val ink = LocalInk.current
            Column(verticalArrangement = Arrangement.spacedBy(Gap.xs)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "消息",
                        fontSize = Type.display,
                        fontWeight = FontWeight.SemiBold,
                        color = ink.strong,
                        modifier = Modifier.weight(1f),
                    )
                    if (unreadCount > 0) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .widthIn(min = 48.dp)
                                .pressClick(enabled = !state.readAllBusy) { model.markAllRead() }
                                .padding(horizontal = Gap.xs),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (state.readAllBusy) "正在标已读…" else "一键已读",
                                fontSize = Type.meta,
                                lineHeight = Type.metaLine,
                                color = if (state.readAllBusy) ink.muted else appearancePrimary(),
                            )
                        }
                    }
                }
                if (!state.firstLoad || state.items.isNotEmpty()) {
                    Text(
                        text = "${state.items.size} 条消息 · $unreadCount 条未读",
                        fontSize = Type.meta,
                        lineHeight = Type.metaLine,
                        color = if (unreadCount > 0) appearancePrimary() else ink.muted,
                    )
                }
            }
            state.readError?.let {
                Spacer(Modifier.height(Gap.md))
                Text(it, fontSize = Type.meta, lineHeight = Type.metaLine, color = appearanceError())
            }

            Spacer(Modifier.height(Gap.lg))

            // FIF exposes a verified unread-count endpoint, while its message
            // list/read endpoints are not part of the captured contract yet.
            // Showing the count here makes AI classroom notifications part of
            // the main message surface without inventing an unverified write API.
            Sheet(
                modifier = Modifier.pressClick { open("aiclass") },
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("AI课堂", fontSize = Type.title, fontWeight = FontWeight.Medium, color = ink.strong)
                        Text(
                            when {
                                aiBusy -> "正在检查课堂通知…"
                                aiUnread < 0 -> "点击检查课堂通知"
                                aiUnread > 0 -> "有 $aiUnread 条课堂通知未读"
                                else -> "暂无未读课堂通知"
                            },
                            fontSize = Type.meta,
                            lineHeight = Type.metaLine,
                            color = if (aiUnread > 0) appearancePrimary() else ink.muted,
                        )
                    }
                    Text(
                        if (aiBusy) "检查中…" else "刷新",
                        fontSize = Type.meta,
                        color = appearancePrimary(),
                        modifier = Modifier.pressClick(enabled = !aiBusy) {
                            scope.launch { refreshAiUnread() }
                        },
                    )
                }
            }

            if (state.items.isEmpty() && state.error == null) {
                Sheet {
                    com.andaxin.shell.EmptyState(if (state.firstLoad) "正在加载消息…" else "暂无消息")
                }
            } else if (state.items.isNotEmpty()) {
                Sheet {
                    state.items.forEachIndexed { i, item ->
                        // 点一行 = 打开这一条的全屏二级页（正文在详情页里）。
                        // 标已读不再在列表这一层做：详情页进去才标，顺序跟官方前端一致
                        // （见 CaptureMessages.markRead 上面的取证：弹正文 + 顺手标已读）。
                        // 列表这份整份进缓存 —— 详情页靠它按 id 捞正文（校方没有单条正文接口）。
                        MessageRow(item) {
                            MessageDetailCache.putAll(state.items)
                            open(MESSAGE_DETAIL_ROUTE + Uri.encode(item.id))
                        }
                        if (i != state.items.lastIndex) {
                            Spacer(Modifier.height(Gap.xs))
                            Hairline()
                            Spacer(Modifier.height(Gap.xs))
                        }
                    }
                }
            }

            Spacer(Modifier.height(Gap.lg))
            val lastRun by graph.poller.lastRunAt.collectAsStateWithLifecycle(0L)
            val busy by graph.poller.busy.collectAsStateWithLifecycle(false)
            Text(
                text = when {
                    busy -> "正在拉新消息…"
                    lastRun == 0L -> "还没轮询过"
                    else -> "上次刷新：" + java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
                        .format(java.util.Date(lastRun)) + "，每 5 分钟一次"
                },
                fontSize = Type.micro,
                color = LocalInk.current.faint,
            )
            Spacer(Modifier.height(Gap.sm))
            state.error?.let { ErrorLine(it) }
            ShelfTail()
        }
    }
}

@Composable
private fun MessageRow(item: MessageItem, onClick: () -> Unit) {
    val ink = LocalInk.current
    val fontScale = LocalDensity.current.fontScale
    val glass = LocalAppearanceStyle.current == AppearanceStyle.Glass
    AppearanceContentRow(onClick = onClick) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = fontScale > 1.3f || maxWidth < 280.dp
        Row(
            Modifier.fillMaxWidth().then(if (glass) Modifier.pressClick(shrink = false, onClick = onClick) else Modifier)
                .heightIn(min = 48.dp).padding(vertical = Rhythm.rowV),
        ) {
            if (item.unread) {
                Box(Modifier.padding(top = 7.dp).size(6.dp).background(appearancePrimary(), CircleShape))
                Spacer(Modifier.width(Gap.sm))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    fontSize = Type.title,
                    lineHeight = Type.bodyLine,
                    fontWeight = if (item.unread) FontWeight.Medium else FontWeight.Normal,
                    color = ink.strong,
                    maxLines = if (stacked) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.brief.isNotBlank()) {
                    Spacer(Modifier.height(Gap.xxs))
                    Text(item.brief, fontSize = Type.meta, lineHeight = Type.metaLine, color = ink.muted,
                        maxLines = if (stacked) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                }
                if (stacked) {
                    Spacer(Modifier.height(Gap.sm))
                    MessageTime(item)
                }
            }
            if (!stacked) {
                Spacer(Modifier.width(Gap.md))
                Column(Modifier.widthIn(max = 96.dp), horizontalAlignment = Alignment.End) {
                    MessageTime(item)
                }
            }
        }
    }
    }
}

@Composable
private fun MessageTime(item: MessageItem) {
    val ink = LocalInk.current
    Text(item.sentAt.substringAfter(' ').ifBlank { item.sentAt },
        fontSize = Type.micro, lineHeight = Type.microLine, color = ink.muted)
}
