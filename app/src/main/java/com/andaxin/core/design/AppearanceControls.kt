package com.andaxin.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.andaxin.core.settings.AppearanceStyle
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl
import io.github.suqi8.coui.kmp.basic.Button as CouiButton
import io.github.suqi8.coui.kmp.basic.ButtonDefaults as CouiButtonDefaults
import io.github.suqi8.coui.kmp.basic.IconButton as CouiIconButton
import io.github.suqi8.coui.kmp.theme.COUITheme
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun Modifier.appearancePageBackground(): Modifier = background(
    when (LocalAppearanceStyle.current) {
        AppearanceStyle.Xiaomi -> MiuixTheme.colorScheme.background
        AppearanceStyle.COUI -> COUITheme.colorScheme.background
        AppearanceStyle.Glass -> MaterialTheme.colorScheme.background
        AppearanceStyle.Auto -> error("Appearance style must be resolved at the app boundary")
    },
)

@Composable
internal fun AppearanceButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    compact: Boolean = false,
    sampleBackdrop: Boolean = true,
    navigationSurfaceColor: androidx.compose.ui.graphics.Color? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val target = modifier.heightIn(min = 48.dp)
    val margin = if (compact) PaddingValues(horizontal = 4.dp, vertical = 4.dp) else PaddingValues(horizontal = 16.dp, vertical = 10.dp)
    when (LocalAppearanceStyle.current) {
        AppearanceStyle.Xiaomi -> MiuixButton(
            onClick = onClick, modifier = target, enabled = enabled,
            minWidth = 0.dp, minHeight = 48.dp, insideMargin = margin,
            colors = if (selected) MiuixButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.primary.copy(alpha = 0.18f)) else MiuixButtonDefaults.buttonColors(),
            content = content,
        )
        AppearanceStyle.COUI -> CouiButton(
            onClick = onClick, modifier = target, enabled = enabled,
            minWidth = 0.dp, minHeight = 48.dp, insideMargin = margin,
            materialBackdrop = false,
            colors = if (selected) CouiButtonDefaults.buttonColors(color = COUITheme.colorScheme.primary.copy(alpha = 0.18f)) else CouiButtonDefaults.buttonColors(),
            content = content,
        )
        AppearanceStyle.Glass -> GlasmioButton(onClick = onClick, modifier = target, enabled = enabled, sampleBackdrop = sampleBackdrop, navigationSurfaceColor = navigationSurfaceColor, content = content)
        AppearanceStyle.Auto -> error("Appearance style must be resolved at the app boundary")
    }
}

@Composable
internal fun AppearanceIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    content: @Composable () -> Unit,
) {
    val target = modifier.sizeIn(minWidth = size, minHeight = size)
    when (LocalAppearanceStyle.current) {
        AppearanceStyle.Xiaomi -> MiuixIconButton(onClick = onClick, modifier = target, minWidth = size, minHeight = size, content = content)
        AppearanceStyle.COUI -> CouiIconButton(onClick = onClick, modifier = target, minWidth = size, minHeight = size, material = false, content = content)
        AppearanceStyle.Glass -> GlasmioIconButton(onClick = onClick, modifier = target, size = size) { content() }
        AppearanceStyle.Auto -> error("Appearance style must be resolved at the app boundary")
    }
}

@Composable
internal fun <T> AppearanceSegmentedControl(
    items: List<Pair<T, String>>,
    selected: T,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    content: @Composable (T, Boolean) -> Unit,
) {
    if (LocalAppearanceStyle.current == AppearanceStyle.Glass) {
        GlasmioSegmentedControl(items = items, selected = selected, onSelected = onSelected, modifier = modifier, height = height, itemContent = { value, picked -> content(value, picked) })
    } else {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            items.forEach { (value, _) ->
                AppearanceButton(
                    onClick = { onSelected(value) }, selected = value == selected, compact = true,
                    modifier = Modifier.weight(1f).heightIn(min = height).semantics { this.selected = value == selected },
                ) { content(value, value == selected) }
            }
        }
    }
}

@Composable
internal fun AppearanceContentRow(
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    when (LocalAppearanceStyle.current) {
        AppearanceStyle.Xiaomi -> top.yukonga.miuix.kmp.basic.BasicComponent(
            modifier = modifier, insideMargin = PaddingValues(0.dp), onClick = onClick, content = content,
        )
        AppearanceStyle.COUI -> io.github.suqi8.coui.kmp.basic.BasicComponent(
            modifier = modifier, insideMargin = PaddingValues(0.dp), onClick = onClick, content = content,
        )
        AppearanceStyle.Glass -> androidx.compose.foundation.layout.Column(modifier = modifier, content = content)
        AppearanceStyle.Auto -> error("Appearance style must be resolved at the app boundary")
    }
}
