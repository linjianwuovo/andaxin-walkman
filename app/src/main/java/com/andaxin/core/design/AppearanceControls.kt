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
import androidx.compose.ui.graphics.Color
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
internal fun Modifier.appearancePageBackground(): Modifier = background(appearancePageColor())

/** 页面底色。非 Glass 走各自的色板，别让二级屏透出 Material3 的白/黑。 */
@Composable
internal fun appearancePageColor(): Color = when (LocalAppearanceStyle.current) {
    AppearanceStyle.Xiaomi -> MiuixTheme.colorScheme.background
    AppearanceStyle.COUI -> COUITheme.colorScheme.background
    AppearanceStyle.Glass -> MaterialTheme.colorScheme.background
    AppearanceStyle.Auto -> error("Appearance style must be resolved at the app boundary")
}

/**
 * 主行动色（按钮底、选中态、强调文字）。强调色 accent 只改了 Material3 的 primary，
 * 所以 Xiaomi/COUI 必须取各自色板的 primary，否则同一个按钮在原生皮肤下仍是 iOS 的系统蓝。
 */
@Composable
internal fun appearancePrimary(): Color = when (LocalAppearanceStyle.current) {
    AppearanceStyle.Xiaomi -> MiuixTheme.colorScheme.primary
    AppearanceStyle.COUI -> COUITheme.colorScheme.primary
    AppearanceStyle.Glass -> MaterialTheme.colorScheme.primary
    AppearanceStyle.Auto -> error("Appearance style must be resolved at the app boundary")
}

/** 次级容器色（进度槽、标签底）。 */
@Composable
internal fun appearanceSurfaceVariant(): Color = when (LocalAppearanceStyle.current) {
    AppearanceStyle.Xiaomi -> MiuixTheme.colorScheme.surfaceVariant
    AppearanceStyle.COUI -> COUITheme.colorScheme.surfaceContainerHighest
    AppearanceStyle.Glass -> MaterialTheme.colorScheme.surfaceVariant
    AppearanceStyle.Auto -> error("Appearance style must be resolved at the app boundary")
}

/** 主行动色上的前景（按钮文字/图标）。 */
@Composable
internal fun appearanceOnPrimary(): Color = when (LocalAppearanceStyle.current) {
    AppearanceStyle.Xiaomi -> MiuixTheme.colorScheme.onPrimary
    AppearanceStyle.COUI -> COUITheme.colorScheme.onPrimary
    AppearanceStyle.Glass -> MaterialTheme.colorScheme.onPrimary
    AppearanceStyle.Auto -> error("Appearance style must be resolved at the app boundary")
}

/** 错误/危险文字色。 */
@Composable
internal fun appearanceError(): Color = when (LocalAppearanceStyle.current) {
    AppearanceStyle.Xiaomi -> MiuixTheme.colorScheme.error
    AppearanceStyle.COUI -> COUITheme.colorScheme.error
    AppearanceStyle.Glass -> MaterialTheme.colorScheme.error
    AppearanceStyle.Auto -> error("Appearance style must be resolved at the app boundary")
}

/** 危险按钮的底色。COUI 的色板没有 errorContainer，用它的红色容器。 */
@Composable
internal fun appearanceErrorContainer(): Color = when (LocalAppearanceStyle.current) {
    AppearanceStyle.Xiaomi -> MiuixTheme.colorScheme.errorContainer
    AppearanceStyle.COUI -> COUITheme.colorScheme.containerRed
    AppearanceStyle.Glass -> MaterialTheme.colorScheme.errorContainer
    AppearanceStyle.Auto -> error("Appearance style must be resolved at the app boundary")
}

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
            colors = when {
                selected -> MiuixButtonDefaults.buttonColors(color = MiuixTheme.colorScheme.primary.copy(alpha = 0.18f))
                navigationSurfaceColor != null -> MiuixButtonDefaults.buttonColors(color = navigationSurfaceColor)
                else -> MiuixButtonDefaults.buttonColors()
            },
            content = content,
        )
        AppearanceStyle.COUI -> CouiButton(
            onClick = onClick, modifier = target, enabled = enabled,
            minWidth = 0.dp, minHeight = 48.dp, insideMargin = margin,
            materialBackdrop = false,
            colors = when {
                selected -> CouiButtonDefaults.buttonColors(color = COUITheme.colorScheme.primary.copy(alpha = 0.18f))
                navigationSurfaceColor != null -> CouiButtonDefaults.buttonColors(color = navigationSurfaceColor)
                else -> CouiButtonDefaults.buttonColors()
            },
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
