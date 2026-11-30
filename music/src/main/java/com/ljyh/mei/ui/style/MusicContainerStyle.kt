/* SPDX-License-Identifier: GPL-3.0-only */
package com.ljyh.mei.ui.style

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import com.ljyh.mei.LocalMusicUiStyle
import com.ljyh.mei.MusicUiStyle
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.LocalGlassContentColor
import io.github.neoruaa.glasmio.core.LocalGroupedListIconColor
import io.github.neoruaa.glasmio.icons.LocalGlasmioIconTint
import io.github.neoruaa.glasmio.ui.GlasmioContainerPresentation
import io.github.neoruaa.glasmio.ui.LocalGlasmioContainerPresentation

@Composable
internal fun MusicContainerStyle(content: @Composable () -> Unit) {
    val style = LocalMusicUiStyle.current
    val native = style != MusicUiStyle.Glass
    val inherited = LocalGlassColors.current
    val foreground = musicContentColor
    val secondary = musicSecondaryColor
    val surface = musicSurfaceColor
    val accent = musicAccentColor
    val separator = musicSeparatorColor
    val error = musicErrorColor
    val background = when (style) {
        MusicUiStyle.Miuix -> top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.background
        MusicUiStyle.COUI -> io.github.suqi8.coui.kmp.theme.COUITheme.colorScheme.background
        MusicUiStyle.Glass -> inherited.groupedBackground
    }
    val palette = if (!native) inherited else inherited.copy(
        accent = accent, content = foreground, secondaryContent = secondary,
        container = surface, prominentContainer = surface, subtleStroke = separator,
        groupedBackground = background, elevatedBackground = surface, separator = separator,
        tertiaryContent = secondary.copy(alpha = secondary.alpha * 0.6f), destructive = error,
    )
    val presentation = if (!native) null else GlasmioContainerPresentation(
        card = { modifier, body ->
            MusicNativeCard(modifier = modifier, color = surface) { Box(content = body) }
        },
        group = { modifier, body ->
            MusicNativeCard(modifier = modifier, color = surface, content = body)
        },
    )
    val materialForeground = if (native) foreground else LocalContentColor.current
    val glassForeground = if (native) foreground else LocalGlassContentColor.current
    val groupIcon = if (native) accent else LocalGroupedListIconColor.current
    val typography = if (native) MusicTypography.body else LocalTextStyle.current
    val miuixForeground = if (native) foreground else top.yukonga.miuix.kmp.theme.LocalContentColor.current
    val couiForeground = if (native) foreground else io.github.suqi8.coui.kmp.theme.LocalContentColor.current
    val iconTint: @Composable () -> Color = if (native) ({ LocalContentColor.current }) else LocalGlasmioIconTint.current
    CompositionLocalProvider(
        LocalGlasmioContainerPresentation provides presentation,
        LocalGlassColors provides palette,
        LocalContentColor provides materialForeground,
        LocalGlassContentColor provides glassForeground,
        LocalGroupedListIconColor provides groupIcon,
        LocalTextStyle provides typography,
        top.yukonga.miuix.kmp.theme.LocalContentColor provides miuixForeground,
        io.github.suqi8.coui.kmp.theme.LocalContentColor provides couiForeground,
        LocalGlasmioIconTint provides iconTint,
        content = content,
    )
}
