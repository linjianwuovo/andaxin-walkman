package com.andaxin.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.andaxin.core.design.Gap
import com.andaxin.core.design.LocalInk
import com.andaxin.core.design.Type

/*
 * 「常用入口」「校园服务」那种卡片网格。平移自安卓 shell/Bits.kt 的 ServiceGrid/ServiceTile：
 * 列数自适应（1 或 2），窄屏横卡、宽屏竖卡的口径照旧。
 * 图标那一档**不搬**：安卓给的是 R.drawable 资源号，iOS 没有这套资源；
 * 共享层的行/卡一贯是字排版（见 MoreScreen 那张表），这里照那个口径来。
 */

@Composable
internal fun <T> ServiceGrid(
    entries: List<T>,
    columns: Int? = null,
    tile: @Composable (T, Modifier, Boolean) -> Unit,
) {
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val autoColumns = if (maxWidth < 360.dp) 1 else 2
        val resolvedColumns = columns?.coerceIn(1, 2) ?: autoColumns
        val gap = Gap.md
        val cellWidth = (maxWidth - gap * (resolvedColumns - 1)) / resolvedColumns
        val fontScale = density.fontScale
        // 横卡只在单列且单元格够宽、字号不大的时候摆 —— 口径照安卓那版
        val horizontal = resolvedColumns == 1 && cellWidth >= 224.dp && fontScale <= 1.3f
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            entries.chunked(resolvedColumns).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    rowItems.forEach { item ->
                        tile(item, Modifier.weight(1f), horizontal)
                    }
                    // 最后一行不满时补白，别让半行的卡被 weight 拉满
                    repeat(resolvedColumns - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
internal fun ServiceTile(
    title: String,
    subtitle: String = "",
    horizontal: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val ink = LocalInk.current
    // pressClick 是 @Composable 的 Modifier 扩展，得在组合里先织好再交给 Sheet
    val clickable = Modifier.pressClick(onClick = onClick, shrink = false)
    Sheet(modifier = modifier.then(clickable).heightIn(min = if (horizontal) 88.dp else 124.dp)) {
        if (horizontal) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ServiceTileText(title, subtitle, Modifier.weight(1f), ink.strong, ink.muted)
                Spacer(Modifier.width(Gap.xs))
                Text("›", fontSize = Type.title, color = ink.faint)
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                Text("›", fontSize = Type.title, color = ink.faint)
            }
            Spacer(Modifier.height(Gap.sm))
            ServiceTileText(title, subtitle, Modifier.fillMaxWidth(), ink.strong, ink.muted)
        }
    }
}

@Composable
private fun ServiceTileText(
    title: String,
    subtitle: String,
    modifier: Modifier,
    titleColor: androidx.compose.ui.graphics.Color,
    subColor: androidx.compose.ui.graphics.Color,
) {
    Column(modifier) {
        Text(
            title,
            fontSize = Type.title,
            fontWeight = FontWeight.Medium,
            color = titleColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle.isNotBlank()) {
            Spacer(Modifier.height(Gap.xxs))
            Text(
                subtitle,
                fontSize = Type.meta,
                lineHeight = Type.metaLine,
                color = subColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
