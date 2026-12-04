package com.qzxy.lite.ui.style

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.scaffold.GlasmioPullToRefreshBox
import io.github.neoruaa.glasmio.scaffold.LocalGlasmioRefreshIndicator
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonLayout
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem

/** Dialog action handed to component libraries that own the button row. */
internal data class QzDialogAction(
    val label: String,
    val onClick: () -> Unit,
    val dismissive: Boolean = false,
    val enabled: Boolean = true,
)

/**
 * [actions] feeds the native action slot; [confirmButton]/[dismissButton] stay the fallback for
 * libraries whose dialog has no button slot. The dialog closes only through the owner's callback.
 */
@Composable
internal fun QzAlertDialog(
    visible: Boolean = true,
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    actions: List<QzDialogAction>,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    val body: @Composable () -> Unit = {
        QzContentColor {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                title()
                Box(Modifier.weight(1f, fill = false)) { text() }
                confirmButton()
                dismissButton?.invoke()
            }
        }
    }
    when (LocalQzxyUiStyle.current) {
        QzxyUiStyle.Miuix -> top.yukonga.miuix.kmp.window.WindowDialog(
            show = visible, onDismissRequest = onDismissRequest, content = body)
        QzxyUiStyle.COUI -> io.github.suqi8.coui.kmp.window.WindowDialog(
            show = visible, onDismissRequest = onDismissRequest, materialStroke = false, content = body)
        QzxyUiStyle.Glass -> GlasmioAlertDialog(
            onDismissRequest = onDismissRequest, title = "", titleContent = title, visible = visible,
            buttonLayout = GlasmioAlertButtonLayout.Stacked,
            buttons = actions.map { action ->
                GlasmioAlertButtonSpec(
                    label = action.label, onClick = action.onClick, enabled = action.enabled,
                    role = if (action.dismissive) GlasmioAlertButtonRole.Cancel
                    else GlasmioAlertButtonRole.Default)
            },
        ) {
            QzContentColor { Box(Modifier.weight(1f, fill = false)) { text() } }
        }
    }
}

/** Native anchored month menu, retaining the screen-owned expanded and selected states. */
@Composable
internal fun QzMonthMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    months: List<String>,
    selected: String,
    onSelected: (String) -> Unit,
    anchor: @Composable (onClick: () -> Unit) -> Unit,
) {
    val choose: (String) -> Unit = { month ->
        onExpandedChange(false)
        onSelected(month)
    }
    when (LocalQzxyUiStyle.current) {
        QzxyUiStyle.Miuix -> Box {
            anchor { onExpandedChange(true) }
            top.yukonga.miuix.kmp.window.WindowCascadingListPopup(
                show = expanded,
                entries = listOf(top.yukonga.miuix.kmp.basic.DropdownEntry(
                    items = months.map { month -> top.yukonga.miuix.kmp.basic.DropdownItem(
                        text = month, selected = month == selected, onClick = { choose(month) }) },
                    enabled = true,
                )),
                onDismissRequest = { onExpandedChange(false) },
            )
        }
        QzxyUiStyle.COUI -> Box {
            anchor { onExpandedChange(true) }
            io.github.suqi8.coui.kmp.window.WindowCascadingListPopup(
                show = expanded,
                entries = listOf(io.github.suqi8.coui.kmp.basic.DropdownEntry(
                    items = months.map { month -> io.github.suqi8.coui.kmp.basic.DropdownItem(
                        text = month, selected = month == selected, onClick = { choose(month) }) },
                    enabled = true,
                )),
                onDismissRequest = { onExpandedChange(false) },
                materialBlur = false, materialEffect = false,
            )
        }
        QzxyUiStyle.Glass -> GlasmioMenu(
            expanded = expanded, onExpandedChange = onExpandedChange,
            itemCount = months.size, anchor = anchor, keepAnchorVisible = true,
        ) { backdrop, close ->
            val scroll = rememberScrollState()
            Column(Modifier.verticalScroll(scroll, enabled = scroll.maxValue > 0)) {
                months.forEach { month ->
                    GlasmioMenuItem(title = month, backdrop = backdrop,
                        onClick = { close(); choose(month) }, trailing = {
                            if (month == selected) Icon(Icons.Rounded.Check, contentDescription = "已选择")
                        })
                }
            }
        }
    }
}

/** The host/music convention shares Glasmio pull behavior with native style indicators. */
@Composable
internal fun QzPullToRefreshBox(isRefreshing: Boolean, onRefresh: () -> Unit,
    modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val indicator: (@Composable (Boolean, () -> Float, Modifier) -> Unit)? =
        if (LocalQzxyUiStyle.current == QzxyUiStyle.Glass) null else { refreshing, progress, target ->
            if (refreshing) QzProgress(modifier = target)
            else QzProgress(modifier = target, progress = progress, couiNativeSize = 26.dp)
        }
    CompositionLocalProvider(LocalGlasmioRefreshIndicator provides indicator) {
        GlasmioPullToRefreshBox(isRefreshing = isRefreshing, onRefresh = onRefresh,
            modifier = modifier, content = content)
    }
}
