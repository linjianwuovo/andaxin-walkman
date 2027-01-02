package com.andaxin.feature.notice

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Text
import com.andaxin.core.design.appearancePageBackground
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andaxin.app.LocalAppGraph
import com.andaxin.core.design.Gap
import com.andaxin.core.design.LocalInk
import com.andaxin.core.design.Radius
import com.andaxin.core.design.Type
import com.andaxin.core.net.RemoteImage
import com.andaxin.data.NoticeBody
import com.andaxin.feature.brief.ScaffoldPage
import com.andaxin.shell.Chip
import com.andaxin.shell.ErrorLine
import com.andaxin.shell.Hairline
import com.andaxin.shell.RowLine
import com.andaxin.shell.ShelfTail
import com.andaxin.shell.registerShelfNavigationViewport
import com.andaxin.shell.Sheet
import com.andaxin.shell.adxViewModel
import com.andaxin.shell.pressClick
import com.andaxin.state.NoticeModel
import com.andaxin.shell.Refreshable

/*
 * 公告：列表是底栏的一格，详情是**真正的二级页**（走导航路由）。
 *
 * 10-22 深夜他报的那条：点进公告后系统返回手势直接把整个应用退掉。根因就在这儿 ——
 * 以前详情是列表页里 `state.open != null` 就地换内容，导航栈里始终只有底栏那一格，
 * 手势没有可弹的东西，于是弹的是 Activity。顺带那个"就地换"也没有二级页的推入转场，
 * 看着就不像进了另一屏。现在列表只负责列表，点一行 `open("notice/detail/<id>")` 推一页。
 */

/** 详情那一格的路由前缀，和 `Route.NOTICE_DETAIL` 对齐。id 里可能有斜杠，必须 encode。 */
const val NOTICE_ROUTE = "notice/detail/"

@Composable
fun NoticeScreen(
    open: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val model = adxViewModel { NoticeModel(it.notices) }
    val state by model.state.collectAsStateWithLifecycle()

    val scroll = rememberScrollState()
    // 离底 600px 内就续下一页；分类筛选和分页互不干扰，筛选状态存在 Model 里
    val nearEnd by remember(scroll) {
        derivedStateOf { scroll.maxValue > 0 && scroll.value >= scroll.maxValue - 600 }
    }
    // 只有列表这一支需要下拉刷新，详情那一屏没什么可刷的
    Refreshable({ model.refresh() }, modifier.fillMaxSize().appearancePageBackground()) {
        // 把这一屏的滚动范围报给底栏，收起/展开才有判据（见 ShelfPageViewport.kt）。
        registerShelfNavigationViewport(scroll)
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(horizontal = Gap.screen),
        ) {
            Spacer(Modifier.height(Gap.md))
            Text("公告", fontSize = Type.display, fontWeight = FontWeight.SemiBold, color = LocalInk.current.strong)
            Spacer(Modifier.height(Gap.md))

            /*
             * 校方这个列表本来就是分好类的（学校要闻 / 学院动态 / 通知公告 / 学术信息…），
             * 而我们是一发一类各拉十条拼成一屏 —— 以前不分类也别想看清是谁家的。
             * 丸子只摆"这一屏真拿到了的类别"，一条没有的类别不摆（摆一颗点出空列表的丸子是坑人）。
             */
            val cats = state.items.map { it.category }.filter { it.isNotBlank() }.distinct()
            val activeCategory = state.category?.takeIf { cats.size > 1 && it in cats }
            if (cats.size > 1) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(bottom = Gap.md),
                    horizontalArrangement = Arrangement.spacedBy(Gap.sm),
                ) {
                    Chip("全部", activeCategory == null) { model.selectCategory(null) }
                    cats.forEach { c -> Chip(c, activeCategory == c) { model.selectCategory(c) } }
                }
            }
            val shown = state.items.filter { activeCategory == null || it.category == activeCategory }
            LaunchedEffect(nearEnd, scroll.maxValue, shown.size, state.hasMore, state.loadingMore, activeCategory) {
                if (state.hasMore && !state.loadingMore && shown.isNotEmpty() && (nearEnd || scroll.maxValue == 0)) {
                    model.loadMore()
                }
            }

            if (state.firstLoad && state.items.isEmpty()) {
                Sheet { com.andaxin.shell.EmptyState("正在加载公告…") }
            } else if (shown.isNotEmpty()) {
                Text(
                    text = "${shown.size} 条公告",
                    fontSize = Type.meta,
                    lineHeight = Type.metaLine,
                    color = LocalInk.current.muted,
                    modifier = Modifier.padding(bottom = Gap.sm),
                )
                Sheet {
                    shown.forEachIndexed { i, item ->
                        RowLine(
                            title = item.title,
                            // 类别排在来源前面：分着看的时候"这是哪一类"比"谁发的"更有用
                            sub = listOf(item.category, item.source).filter { it.isNotBlank() }
                                .distinct().joinToString(" · "),
                            right = item.publishedAt.removePrefix("20").replace('-', '.'),
                            leading = item.coverUrl?.let { cover ->
                                {
                                    RemoteImage(
                                        url = cover,
                                        contentDescription = "公告封面",
                                        cacheDir = LocalAppGraph.current.context.cacheDir,
                                        modifier = Modifier.size(width = 64.dp, height = 56.dp).clip(Radius.field),
                                        targetSize = DpSize(64.dp, 56.dp),
                                    )
                                }
                            },
                            onClick = { open(NOTICE_ROUTE + Uri.encode(item.id)) },
                        )
                        if (i != shown.lastIndex) {
                            Spacer(Modifier.height(Gap.xs))
                            Hairline()
                            Spacer(Modifier.height(Gap.xs))
                        }
                    }
                }
            } else if (state.error == null) {
                Sheet {
                    com.andaxin.shell.EmptyState(
                        if (activeCategory == null) "暂无公告" else "这个分类暂无公告",
                    )
                }
            }

            Spacer(Modifier.height(Gap.md))
            when {
                state.loadingMore -> Text(
                    text = "正在加载更多公告…",
                    fontSize = Type.meta,
                    color = LocalInk.current.faint,
                )
                state.loadMoreError != null -> ErrorLine(
                    state.loadMoreError.orEmpty(),
                    retry = { model.loadMore() },
                )
                state.hasMore && shown.isNotEmpty() -> Text(
                    text = "继续往下滑，加载更多",
                    fontSize = Type.meta,
                    color = LocalInk.current.faint,
                )
                shown.isNotEmpty() -> Text(
                    text = "没有更多公告了",
                    fontSize = Type.meta,
                    color = LocalInk.current.faint,
                )
            }

            Spacer(Modifier.height(Gap.lg))
            state.error?.let { ErrorLine(it, retry = { model.reload() }) }
            ShelfTail()
        }
    }
}

/**
 * 公告详情。自己按 id 取那一发正文（不借列表页那份 ViewModel 的 `open` 状态 ——
 * 那样等于把两屏的命脉拴在一起，退回列表时还得手动清）。
 *
 * 正文里可能嵌安大、九安办那种附图，所以这几张必须画出来：走的是我们自己的
 * OkHttp + 解码（`core/net/Images.kt`），不是 Coil —— Coil 那层没接网络引擎，
 * 远程图一直静默不显示（见 [[remote-image-loading-gap]]）。
 */
@Composable
fun NoticeDetailScreen(id: String, onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val ink = LocalInk.current
    var body by remember(id) { mutableStateOf<NoticeBody?>(null) }
    var error by remember(id) { mutableStateOf<String?>(null) }

    suspend fun load() {
        error = null
        val r = try { graph.notices.detail(id) } catch (e: Exception) { Result.failure(e) }
        body = r.getOrNull()
        error = r.exceptionOrNull()?.message
    }

    LaunchedEffect(id) { load() }

    ScaffoldPage(
        title = body?.title ?: "公告",
        onBack = onBack,
        // 详情页也给下拉刷新：进来时没网，退出去再进来才算数
        onRefresh = { load() },
    ) {
        Spacer(Modifier.height(Gap.md))
        val b = body
        when {
            b != null -> {
                Text(b.publishedAt, fontSize = Type.meta, color = ink.faint)
                Spacer(Modifier.height(Gap.lg))
                b.paragraphs.forEach {
                    Text(
                        it,
                        fontSize = Type.body,
                        lineHeight = Type.bodyLine,
                        color = ink.body,
                        modifier = Modifier.padding(bottom = Gap.md),
                    )
                }
                b.attachments.forEach { url ->
                    RemoteImage(
                        url = url,
                        contentDescription = "正文配图",
                        cacheDir = graph.context.cacheDir,
                        adaptAspect = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = Gap.md),
                    )
                }
            }
            error != null -> ErrorLine(error.orEmpty())
            else -> Text("正在拉这一条…", fontSize = Type.body, color = ink.faint)
        }
    }
}
