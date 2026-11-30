/* SPDX-License-Identifier: GPL-3.0-only */
package com.ljyh.mei.ui.style

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalTextStyle
import com.ljyh.mei.LocalMusicUiStyle
import com.ljyh.mei.MusicUiStyle
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlasmioMenuPresentation
import io.github.neoruaa.glasmio.glass.LocalGlasmioMenuPresentation

@Composable
internal fun MusicMenuStyle(content: @Composable () -> Unit) {
    val style = LocalMusicUiStyle.current
    val background = musicSurfaceColor
    val foreground = musicContentColor
    val secondary = musicSecondaryColor
    val destructive = musicErrorColor
    val separator = musicSeparatorColor
    val body = MusicTypography.body
    val caption = MusicTypography.caption
    val palette = LocalGlassColors.current.copy(elevatedBackground = background, content = foreground,
        secondaryContent = secondary, destructive = destructive, separator = separator)
    val presentation = if (style == MusicUiStyle.Glass) null else GlasmioMenuPresentation(
        cornerRadius = if (style == MusicUiStyle.Miuix) top.yukonga.miuix.kmp.basic.CardDefaults.CornerRadius
            else io.github.suqi8.coui.kmp.basic.CardDefaults.CornerRadius,
        containerColor = background, contentColor = foreground, secondaryContentColor = secondary,
        destructiveColor = destructive, separatorColor = separator, bodyStyle = body, subtitleStyle = caption,
        surface = { modifier, shape ->
            when (style) {
                MusicUiStyle.Miuix -> top.yukonga.miuix.kmp.basic.Surface(modifier = modifier, shape = shape,
                    color = background, contentColor = foreground) {}
                MusicUiStyle.COUI -> io.github.suqi8.coui.kmp.basic.Surface(modifier = modifier, shape = shape,
                    color = background, contentColor = foreground) {}
                MusicUiStyle.Glass -> error("Glass uses the original menu surface")
            }
        },
        provideContent = { color, bodyContent ->
            CompositionLocalProvider(LocalGlassColors provides palette, LocalTextStyle provides body) {
                MusicNativeContentColor(color, bodyContent)
            }
        },
        text = { text, color, textStyle, weight, lines, overflow ->
            when (style) {
                MusicUiStyle.Miuix -> top.yukonga.miuix.kmp.basic.Text(text, color = color, style = textStyle,
                    fontWeight = weight, maxLines = lines, overflow = overflow)
                MusicUiStyle.COUI -> io.github.suqi8.coui.kmp.basic.Text(text, color = color, style = textStyle,
                    fontWeight = weight, maxLines = lines, overflow = overflow)
                MusicUiStyle.Glass -> error("Glass uses the original menu text")
            }
        },
    )
    CompositionLocalProvider(LocalGlasmioMenuPresentation provides presentation, content = content)
}
