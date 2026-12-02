package com.qzxy.lite.ui.style

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.suqi8.coui.kmp.theme.COUITheme
import io.github.suqi8.coui.kmp.theme.darkColorScheme as couiDark
import io.github.suqi8.coui.kmp.theme.lightColorScheme as couiLight
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme as miuixDark
import top.yukonga.miuix.kmp.theme.lightColorScheme as miuixLight

/** Resolved host appearance; darkness is a separate input. */
enum class QzxyUiStyle { Miuix, COUI, Glass }

internal val LocalQzxyUiStyle = staticCompositionLocalOf { QzxyUiStyle.Glass }

@Composable
internal fun QzxyStyleTheme(style: QzxyUiStyle, dark: Boolean, content: @Composable () -> Unit) {
    // Provider positions stay stable across style changes, preserving the feature back stack.
    CompositionLocalProvider(LocalQzxyUiStyle provides style) {
        MiuixTheme(colors = if (dark) miuixDark() else miuixLight()) {
            COUITheme(colors = if (dark) couiDark() else couiLight()) {
                val base = MaterialTheme.colorScheme
                val colors = when (style) {
                    QzxyUiStyle.Miuix -> MiuixTheme.colorScheme.let { native -> base.copy(
                        primary = native.primary, surface = native.surfaceContainer,
                        background = native.surfaceContainer, onSurface = native.onSurface,
                        onBackground = native.onSurface, onSurfaceVariant = native.onSurfaceVariantSummary,
                        surfaceVariant = native.surfaceContainer, outlineVariant = native.dividerLine,
                        error = native.error,
                    ) }
                    QzxyUiStyle.COUI -> COUITheme.colorScheme.let { native -> base.copy(
                        primary = native.primary, surface = native.cardBackground,
                        background = native.cardBackground, onSurface = native.labelPrimary,
                        onBackground = native.labelPrimary, onSurfaceVariant = native.labelSecondary,
                        surfaceVariant = native.cardBackground, outlineVariant = native.divider,
                        error = native.error,
                    ) }
                    QzxyUiStyle.Glass -> LocalGlassColors.current.let { native -> base.copy(
                        primary = native.accent, surface = native.groupedBackground,
                        background = native.groupedBackground, onSurface = native.content,
                        onBackground = native.content, onSurfaceVariant = native.secondaryContent,
                        surfaceVariant = native.elevatedBackground, outlineVariant = native.separator,
                        error = native.destructive,
                    ) }
                }
                MaterialTheme(colorScheme = colors, content = content)
            }
        }
    }
}
