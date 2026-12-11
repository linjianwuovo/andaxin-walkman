package com.andaxin.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andaxin.app.LocalAppGraph
import com.andaxin.core.design.Gap
import com.andaxin.core.design.LocalInk
import com.andaxin.core.design.SecondaryActionButton
import com.andaxin.core.design.SecondarySwitch
import com.andaxin.core.design.Type
import com.andaxin.core.design.appearancePrimary
import com.andaxin.core.settings.HomeSettings
import com.andaxin.feature.brief.ScaffoldPage
import com.andaxin.shell.Chip
import com.andaxin.shell.Hairline
import com.andaxin.shell.SectionTitle
import com.andaxin.shell.Sheet

/**
 * 首页设置：只调整「常用入口」这一组卡片，不动上面的数据卡和待办。
 *
 * 三项都即时保存：开关、单双列、顺序。用户从设置返回首页时不需要再点一次“保存”。
 */
@Composable
fun HomeSettingsScreen(onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val saved by graph.homeSettings.state.collectAsStateWithLifecycle(initialValue = HomeSettings())
    var draft by remember(saved) { mutableStateOf(saved) }
    val ink = LocalInk.current

    val commit: (HomeSettings) -> Unit = { next ->
        draft = next
        graph.homeSettings.saveInBackground(next)
    }

    ScaffoldPage(title = "首页设置", onBack = onBack) {
        Text(
            "选择首页「常用入口」显示哪些卡片，调整单列/双列，以及卡片先后顺序。",
            fontSize = Type.meta,
            lineHeight = Type.metaLine,
            color = ink.muted,
        )

        SectionTitle("排列方式")
        Sheet {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Gap.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("每行卡片", fontSize = Type.body, color = ink.strong, modifier = Modifier.weight(1f))
                Chip("单列", picked = draft.columns == 1) { commit(draft.copy(columns = 1)) }
                Chip("双列", picked = draft.columns == 2) { commit(draft.copy(columns = 2)) }
            }
            Spacer(Modifier.height(Gap.sm))
            Text(
                if (draft.columns == 1) "单列：每个入口占满一行，信息更好读。" else "双列：两个入口并排，一屏能看到更多。",
                fontSize = Type.meta,
                lineHeight = Type.metaLine,
                color = ink.muted,
            )
        }

        SectionTitle("卡片顺序与显示")
        Text(
            "开关只控制首页是否显示；顺序对隐藏的卡片同样保留。用「上移 / 下移」调整位置。",
            fontSize = Type.meta,
            lineHeight = Type.metaLine,
            color = ink.muted,
            modifier = Modifier.padding(bottom = Gap.xs),
        )
        Sheet {
            draft.order.forEachIndexed { index, id ->
                val item = HOME_SHORTCUTS.firstOrNull { it.id == id } ?: return@forEachIndexed
                val visible = id in draft.visible
                Row(
                    Modifier.fillMaxWidth().padding(vertical = Gap.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(30.dp)) {
                        Image(
                            painter = painterResource(item.icon),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(ink.strong),
                            modifier = Modifier.matchParentSize(),
                        )
                        Image(
                            painter = painterResource(item.accentIcon),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(appearancePrimary()),
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                    Spacer(Modifier.width(Gap.sm))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${index + 1}. ${item.title}",
                            fontSize = Type.body,
                            fontWeight = FontWeight.Medium,
                            color = if (visible) ink.strong else ink.faint,
                        )
                        Text(item.subtitle, fontSize = Type.meta, color = ink.faint)
                    }
                    SecondarySwitch(
                        checked = visible,
                        onCheckedChange = { on ->
                            val nextVisible = if (on) draft.visible + id else draft.visible - id
                            commit(draft.copy(visible = nextVisible))
                        },
                    )
                }
                Row(
                    Modifier.fillMaxWidth().padding(bottom = Gap.xs),
                    horizontalArrangement = Arrangement.spacedBy(Gap.sm),
                ) {
                    Chip(
                        "上移",
                        picked = false,
                        modifier = Modifier.semantics { contentDescription = "上移 ${item.title}" },
                    ) {
                        if (index > 0) commit(draft.copy(order = draft.order.swapped(index, index - 1)))
                    }
                    Chip(
                        "下移",
                        picked = false,
                        modifier = Modifier.semantics { contentDescription = "下移 ${item.title}" },
                    ) {
                        if (index < draft.order.lastIndex) commit(draft.copy(order = draft.order.swapped(index, index + 1)))
                    }
                }
                if (index != draft.order.lastIndex) Hairline()
            }
        }

        Spacer(Modifier.height(Gap.lg))
        SecondaryActionButton(
            onClick = { commit(HomeSettings()) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("恢复默认", fontSize = Type.body, color = ink.strong)
        }
        Spacer(Modifier.height(Gap.sm))
        Text(
            "恢复默认：全部显示，顺序按内置目录，排列回到单列。",
            fontSize = Type.micro,
            color = ink.faint,
        )
    }
}

private fun <T> List<T>.swapped(from: Int, to: Int): List<T> {
    if (from !in indices || to !in indices || from == to) return this
    return toMutableList().also {
        val value = it[from]
        it[from] = it[to]
        it[to] = value
    }
}
