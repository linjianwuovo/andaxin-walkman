package com.qzxy.lite.ui.style

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.scaffold.GlasmioScaffold
import io.github.neoruaa.glasmio.ui.GlasmioNavigationBar
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl
import io.github.neoruaa.glasmio.ui.GlasmioTabItem
import top.yukonga.miuix.kmp.basic.NavigationBarItem as MiuixNavigationBarItem
import io.github.suqi8.coui.kmp.basic.NavigationBarItem as CouiNavigationBarItem

@Composable
internal fun QzScaffold(modifier: Modifier = Modifier, topBar: @Composable () -> Unit,
    bottomBar: @Composable () -> Unit, content: @Composable (PaddingValues) -> Unit) {
    val currentContent by rememberUpdatedState(content)
    // Move the same NavHost composition between native layouts; never recreate screen effects.
    val body = remember { movableContentOf<PaddingValues> { padding -> currentContent(padding) } }
    val insets = WindowInsets(0, 0, 0, 0)
    when (LocalQzxyUiStyle.current) {
        QzxyUiStyle.Miuix -> top.yukonga.miuix.kmp.basic.Scaffold(
            modifier = modifier, topBar = topBar, bottomBar = bottomBar,
            contentWindowInsets = insets, containerColor = MaterialTheme.colorScheme.background,
            content = { body(it) })
        QzxyUiStyle.COUI -> io.github.suqi8.coui.kmp.basic.Scaffold(
            modifier = modifier, topBar = topBar, bottomBar = bottomBar,
            contentWindowInsets = insets, containerColor = MaterialTheme.colorScheme.background,
            content = { body(it) })
        QzxyUiStyle.Glass -> GlasmioScaffold(
            modifier = modifier, topBar = topBar, bottomBar = bottomBar,
            contentWindowInsets = insets, content = { body(it) })
    }
}

internal data class QzTab(val route: String, val icon: ImageVector, val label: String)

@Composable
internal fun QzBottomBar(tabs: List<QzTab>, selected: String, onSelected: (String) -> Unit) {
    when (LocalQzxyUiStyle.current) {
        QzxyUiStyle.Miuix -> top.yukonga.miuix.kmp.basic.NavigationBar(
            defaultWindowInsetsPadding = true) {
            tabs.forEach { tab -> MiuixNavigationBarItem(
                selected = tab.route == selected, onClick = { onSelected(tab.route) },
                icon = tab.icon, label = tab.label) }
        }
        QzxyUiStyle.COUI -> io.github.suqi8.coui.kmp.basic.NavigationBar(
            defaultWindowInsetsPadding = true) {
            tabs.forEach { tab -> CouiNavigationBarItem(
                selected = tab.route == selected, onClick = { onSelected(tab.route) },
                icon = tab.icon, label = tab.label) }
        }
        QzxyUiStyle.Glass -> {
            val expanded = remember { mutableFloatStateOf(0f) }
            // The native symbol enum has no wallet; Layers denotes the wallet's stacked cards.
            val symbols = listOf(SfSymbol.House, SfSymbol.Layers, SfSymbol.PersonFilled)
            Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                GlasmioNavigationBar(items = tabs.mapIndexed { i, tab ->
                    GlasmioTabItem(key = tab.route, label = tab.label, symbol = symbols[i])
                }, selectedKey = selected, onSelected = onSelected,
                    onExpand = {}, compactProgress = expanded, compactSize = 52.dp,
                    modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
internal fun QzTypeFilter(tabs: List<String>, selectedIndex: Int,
    onSelected: (Int) -> Unit, modifier: Modifier = Modifier) {
    when (LocalQzxyUiStyle.current) {
        QzxyUiStyle.Miuix -> top.yukonga.miuix.kmp.basic.TabRow(
            tabs = tabs, selectedTabIndex = selectedIndex, onTabSelected = onSelected,
            modifier = modifier, minWidth = 48.dp, maxWidth = 100.dp)
        QzxyUiStyle.COUI -> io.github.suqi8.coui.kmp.basic.TabRow(
            tabs = tabs, selectedTabIndex = selectedIndex, onTabSelected = onSelected,
            modifier = modifier, minWidth = 48.dp, maxWidth = 100.dp)
        QzxyUiStyle.Glass -> GlasmioSegmentedControl(
            items = tabs.mapIndexed { index, label -> index to label },
            selected = selectedIndex, onSelected = onSelected, modifier = modifier)
    }
}
