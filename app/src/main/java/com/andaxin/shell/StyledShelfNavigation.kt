package com.andaxin.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import io.github.neoruaa.glasmio.core.IosTypography
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.andaxin.core.design.AppearanceButton
import com.andaxin.core.design.AppearanceIconButton
import com.andaxin.core.design.appearancePrimary
import io.github.neoruaa.glasmio.icons.SfIcon
import com.andaxin.core.design.LocalAppearanceStyle
import com.andaxin.core.design.LocalInk
import com.andaxin.core.settings.AppearanceStyle
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.ui.GlasmioSidebarRow
import io.github.neoruaa.glasmio.scaffold.LocalGlasmioSidebarExpanded
import io.github.neoruaa.glasmio.scaffold.LocalGlasmioSidebarProgress
import io.github.neoruaa.glasmio.scaffold.LocalGlasmioSidebarTransitioning
import io.github.neoruaa.glasmio.ui.GlasmioSidebarToggleIcon
import io.github.neoruaa.glasmio.ui.GlasmioTabBar
import io.github.neoruaa.glasmio.ui.GlasmioTabItem
import top.yukonga.miuix.kmp.basic.NavigationBar as MiuixNavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem as MiuixNavigationBarItem
import io.github.suqi8.coui.kmp.basic.NavigationBar as CouiNavigationBar
import io.github.suqi8.coui.kmp.basic.NavigationBarItem as CouiNavigationBarItem

@Composable
internal fun NativeShelfBottomBar(selected: Shelf, labels: List<String>, onSelected: (Shelf) -> Unit, modifier: Modifier = Modifier) {
    val icons = remember { shelfIcons() }
    when (LocalAppearanceStyle.current) {
        AppearanceStyle.Xiaomi -> MiuixNavigationBar(modifier = modifier, defaultWindowInsetsPadding = true) {
            Shelf.entries.forEach { shelf ->
                MiuixNavigationBarItem(selected = shelf == selected, onClick = { onSelected(shelf) }, icon = icons[shelf.ordinal], label = labels[shelf.ordinal])
            }
        }
        AppearanceStyle.COUI -> CouiNavigationBar(modifier = modifier, defaultWindowInsetsPadding = true) {
            Shelf.entries.forEach { shelf ->
                CouiNavigationBarItem(selected = shelf == selected, onClick = { onSelected(shelf) }, icon = icons[shelf.ordinal], label = labels[shelf.ordinal])
            }
        }
        else -> error("Native shelf requires a resolved native appearance")
    }
}

@Composable
internal fun <T> StyledShelfTabBar(
    items: List<GlasmioTabItem<T>>,
    selectedKey: T,
    onSelected: (T) -> Unit,
    onSidebarToggle: () -> Unit,
    sidebarToggleLabel: String,
    modifier: Modifier = Modifier,
) {
    val style = LocalAppearanceStyle.current
    if (style == AppearanceStyle.Glass) {
        GlasmioTabBar(items = items, selectedKey = selectedKey, onSelected = onSelected, onSearchClick = {},
            searchKey = selectedKey, onSidebarToggle = onSidebarToggle, showSearch = false,
            sidebarToggleLabel = sidebarToggleLabel, modifier = modifier)
        return
    }
    // Native tab rows retain their native controls while sharing the exclusive navigation mode.
    val sidebarExpanded = LocalGlasmioSidebarExpanded.current
    val sidebarTransitioning = LocalGlasmioSidebarTransitioning.current
    if (sidebarExpanded && !sidebarTransitioning) return
    val sidebarProgress = LocalGlasmioSidebarProgress.current
    Row(modifier.graphicsLayer { alpha = 1f - sidebarProgress().coerceIn(0f, 1f) },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        AppearanceIconButton(
            onClick = { if (!sidebarTransitioning && sidebarProgress() <= 0f) onSidebarToggle() },
            modifier = Modifier.semantics { contentDescription = sidebarToggleLabel },
        ) { GlasmioSidebarToggleIcon() }
        val labels = items.map { it.label }
        val index = items.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0)
        when (style) {
            AppearanceStyle.Xiaomi -> top.yukonga.miuix.kmp.basic.TabRow(
                tabs = labels, selectedTabIndex = index,
                onTabSelected = { if (!sidebarTransitioning && sidebarProgress() <= 0f) onSelected(items[it].key) },
                modifier = Modifier.weight(1f), minWidth = 48.dp, maxWidth = 100.dp,
            )
            AppearanceStyle.COUI -> io.github.suqi8.coui.kmp.basic.TabRow(
                tabs = labels, selectedTabIndex = index,
                onTabSelected = { if (!sidebarTransitioning && sidebarProgress() <= 0f) onSelected(items[it].key) },
                modifier = Modifier.weight(1f), minWidth = 48.dp, maxWidth = 100.dp,
            )
            else -> error("Appearance style must be resolved at the app boundary")
        }
    }
}

@Composable
internal fun StyledShelfSidebarRow(title: String, symbol: SfSymbol, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val target = modifier.fillMaxWidth().semantics { this.selected = selected }
    when (LocalAppearanceStyle.current) {
        AppearanceStyle.Xiaomi -> top.yukonga.miuix.kmp.basic.BasicComponent(
            title = title, modifier = target, onClick = onClick, holdDownState = selected,
            startAction = { SfIcon(symbol, null, size = 20.dp, tint = LocalInk.current.strong) },
            insideMargin = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        )
        AppearanceStyle.COUI -> io.github.suqi8.coui.kmp.basic.BasicComponent(
            title = title, modifier = target, onClick = onClick, selected = selected,
            startAction = { SfIcon(symbol, null, size = 20.dp, tint = LocalInk.current.strong) },
            insideMargin = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        )
        AppearanceStyle.Glass -> GlasmioSidebarRow(title = title, symbol = symbol, selected = selected, onClick = onClick, modifier = modifier)
        AppearanceStyle.Auto -> error("Appearance style must be resolved at the app boundary")
    }
}

@Composable
internal fun StyledShelfRailItem(
    title: String, symbol: SfSymbol, selected: Boolean, onClick: () -> Unit, labelProgress: () -> Float,
) {
    val accent = appearancePrimary()
    val iconLane = if (LocalAppearanceStyle.current == AppearanceStyle.Glass) 24.dp else 48.dp
    AppearanceButton(
        onClick = onClick, selected = selected, compact = true, sampleBackdrop = false,
        navigationSurfaceColor = if (selected) accent.copy(alpha = .16f) else Color.Transparent,
        modifier = Modifier.fillMaxWidth().height(48.dp).semantics {
            contentDescription = title
            this.selected = selected
        },
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(iconLane), contentAlignment = Alignment.Center) {
                SfIcon(symbol, null, size = 20.dp, tint = if (selected) accent else LocalInk.current.strong)
            }
            Box(Modifier.weight(1f).clipToBounds()) {
                Text(title, color = LocalInk.current.strong, style = IosTypography.body,
                    maxLines = 1, softWrap = false,
                    modifier = Modifier.padding(start = if (LocalAppearanceStyle.current == AppearanceStyle.Glass) 8.dp else 0.dp)
                        .wrapContentWidth(Alignment.Start, unbounded = true)
                        .graphicsLayer { alpha = labelProgress() }.clearAndSetSemantics {})
            }
        }
    }
}

private fun shelfIcons(): List<ImageVector> = listOf(
    "M3,10 L12,2 L21,10 L19,10 L19,22 L14,22 L14,14 L10,14 L10,22 L5,22 L5,10 Z",
    "M4,3 L6,3 L6,1 L8,1 L8,3 L16,3 L16,1 L18,1 L18,3 L20,3 L20,23 L4,23 Z M6,8 L6,21 L18,21 L18,8 Z M8,11 L11,11 L11,14 L8,14 Z M13,11 L16,11 L16,14 L13,14 Z M8,16 L11,16 L11,19 L8,19 Z",
    "M2,3 L22,3 L22,18 L9,18 L3,23 L3,18 L2,18 Z M5,7 L5,9 L19,9 L19,7 Z M5,12 L5,14 L16,14 L16,12 Z",
    "M3,4 L21,4 L21,22 L3,22 Z M6,7 L6,10 L18,10 L18,7 Z M6,13 L6,15 L18,15 L18,13 Z M6,18 L6,20 L14,20 L14,18 Z",
    "M8,2 L16,2 L18,5 L18,10 L15,13 L9,13 L6,10 L6,5 Z M6,15 L18,15 L22,20 L22,23 L2,23 L2,20 Z",
).mapIndexed { index, data ->
    ImageVector.Builder("Shelf$index", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(pathData = PathParser().parsePathString(data).toNodes(), fill = SolidColor(Color.Black))
    }.build()
}
