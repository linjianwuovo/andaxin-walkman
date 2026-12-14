package com.andaxin.feature.message

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andaxin.app.LocalAppGraph
import com.andaxin.core.design.Gap
import com.andaxin.core.design.LocalInk
import com.andaxin.core.design.Type
import com.andaxin.core.design.appearancePrimary
import com.andaxin.data.MessageCategory
import com.andaxin.data.MessageItem
import com.andaxin.feature.brief.ScaffoldPage
import com.andaxin.shell.ErrorLine
import com.andaxin.shell.Hairline
import com.andaxin.shell.Sheet
import com.andaxin.shell.adxViewModel
import com.andaxin.state.MessageModel
import java.util.concurrent.ConcurrentHashMap

/*
 * 消息详情：**真正的二级页**（走导航路由），不再是列表页里就地展开。
 *
 * 12-14 他报的那条：点消息要按两下才标已读，而且按下去没有正文、没有第二屏。
 * 根因在 MessageScreen 那一行：第一次点击只把这一行 arm 起来（armedRead），
 * 第二次才发 `readPushMessage.do`，而整屏从来没调过 open(...) —— 所以永远没有详情页。
 *
 * 现在的顺序跟官方前端一致（见 CaptureMessages.markRead 上面的取证）：
 * 点开一条 = 弹正文 + 顺手标已读，**服务端回成功后前端才把红点去掉**。
 */

/** 详情那一格的路由前缀，和 `Route.MESSAGE_DETAIL` 对齐。id 里可能有斜杠，必须 encode。 */
const val MESSAGE_DETAIL_ROUTE = "message/detail/"

/**
 * 列表页和详情页共用的那份进程内缓存。
 *
 * 为什么要它：校方**没有单条消息的正文接口** —— 正文就在列表那一发里
 * （`mesDetailListNew.do` 回来的 `content`，已经被 CaptureMessages 存进 [MessageItem.brief]）。
 * 所以详情页按 id 找不到任何接口可发，只能先从列表那份里捞。
 *
 * 列表每拉一次就把整份 putAll 进来（最新的那份覆盖旧的）；
 * 详情进来先按 id 取，取不到再回退 `graph.messages.page(0)` 过滤一次
 * （进程刚起、缓存空着的情况），仍无就提示"消息不存在或已过期"，不崩。
 */
object MessageDetailCache {
    private val items = ConcurrentHashMap<String, MessageItem>()

    /** 列表每次刷新后整份塞进来（最新的那份覆盖旧的）。 */
    fun putAll(list: List<MessageItem>) {
        list.forEach { if (it.id.isNotBlank()) items[it.id] = it }
    }

    /** 按 id 取一条；取不到返回 null。 */
    fun get(id: String): MessageItem? = if (id.isBlank()) null else items[id]

    /** 只留最新这一份，别让旧 id 一直占着内存。 */
    fun replaceAll(list: List<MessageItem>) {
        items.clear()
        putAll(list)
    }
}

/** 分类的中文名。服务端没给分类字典（`contentTypeName` 恒空串），这几档是我们自己认的。 */
private fun MessageCategory.label(): String = when (this) {
    MessageCategory.Academic -> "学业"
    MessageCategory.Dorm -> "宿舍"
    MessageCategory.Sports -> "体育"
    MessageCategory.System -> "系统"
}

@Composable
fun MessageDetailScreen(id: String, onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val ink = LocalInk.current
    // 标已读要过 MessageModel（它按服务端成功与否才去红点），所以这一屏也拿一个。
    val model = adxViewModel { MessageModel(it.messages) }
    val state by model.state.collectAsStateWithLifecycle()

    var item by remember(id) { mutableStateOf<MessageItem?>(null) }
    var notFound by remember(id) { mutableStateOf(false) }
    var loadError by remember(id) { mutableStateOf<String?>(null) }

    suspend fun resolve() {
        loadError = null
        // ① 先看进程内那份（列表刚 putAll 过的）
        MessageDetailCache.get(id)?.let {
            item = it
            notFound = false
            return
        }
        // ② 取不到就回退列表那一发，过滤一次 —— 只过滤这一页，不翻页
        val r = try { graph.messages.page(0) } catch (e: Exception) { Result.failure(e) }
        val failure = r.exceptionOrNull()
        if (failure != null) {
            loadError = failure.message
            notFound = false
            return
        }
        val list = r.getOrDefault(emptyList())
        MessageDetailCache.replaceAll(list)
        val found = list.firstOrNull { it.id == id }
        item = found
        notFound = found == null
    }

    LaunchedEffect(id) { resolve() }

    // 未读的进详情顺手标已读：跟官方前端一个顺序（服务端说成了才去红点）。
    // 已读的不重复写 —— 判据就是这一条自己的 unread 标记。
    LaunchedEffect(item?.id, item?.unread) {
        val target = item ?: return@LaunchedEffect
        if (!target.unread) return@LaunchedEffect
        model.markRead(target.id)
    }

    ScaffoldPage(
        title = item?.title?.takeIf { it.isNotBlank() } ?: "消息",
        onBack = onBack,
        onRefresh = { resolve() },
    ) {
        Spacer(Modifier.height(Gap.md))
        val current = item
        when {
            current != null -> {
                Sheet {
                    // 头部要显示**实时**的已读状态：markRead 成功只更新 MessageModel.state.items，
                    // 而 current 是缓存/回退拿到的不可变副本，自己不会变 —— 不读实时值会一直停在「未读」。
                    val live = state.items.firstOrNull { it.id == current.id }
                    MessageMetaRow(current.copy(unread = live?.unread ?: current.unread))
                    Spacer(Modifier.height(Gap.sm))
                    Hairline()
                    Spacer(Modifier.height(Gap.md))
                    // 正文就是列表那一发里的 content（CaptureMessages 已经存进 brief），
                    // 这里只是把它整段摆出来 —— 不新增任何网络接口。
                    Text(
                        current.brief.ifBlank { "（这条消息没有正文）" },
                        fontSize = Type.body,
                        lineHeight = Type.bodyLine,
                        color = ink.body,
                    )
                    Spacer(Modifier.height(Gap.sm))
                }
                // 标已读失败要说清楚为什么，但正文照看 —— 服务端没认下红点，不等于这条消息看不见。
                state.readError?.let {
                    Spacer(Modifier.height(Gap.md))
                    ErrorLine(it)
                }
            }

            notFound -> {
                Sheet {
                    com.andaxin.shell.EmptyState("消息不存在或已过期")
                }
            }

            loadError != null -> ErrorLine(loadError.orEmpty())

            else -> Text("正在拉这一条…", fontSize = Type.body, color = ink.faint)
        }
    }
}

/** 详情头部那一行：发送时间 / 分类 / 未读状态。 */
@Composable
private fun MessageMetaRow(item: MessageItem) {
    val ink = LocalInk.current
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            item.sentAt.ifBlank { "时间未知" },
            fontSize = Type.meta,
            lineHeight = Type.metaLine,
            color = ink.muted,
        )
        Spacer(Modifier.width(Gap.md))
        Text(
            item.category.label(),
            fontSize = Type.meta,
            lineHeight = Type.metaLine,
            color = ink.muted,
        )
        Spacer(Modifier.weight(1f))
        if (item.unread) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(appearancePrimary(), CircleShape),
            )
            Spacer(Modifier.width(Gap.xs))
            Text("未读", fontSize = Type.meta, lineHeight = Type.metaLine, color = appearancePrimary())
        } else {
            Text("已读", fontSize = Type.meta, lineHeight = Type.metaLine, color = ink.faint)
        }
    }
}
