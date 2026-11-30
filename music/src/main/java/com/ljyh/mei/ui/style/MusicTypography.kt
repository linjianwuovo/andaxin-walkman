/* SPDX-License-Identifier: GPL-3.0-only */
package com.ljyh.mei.ui.style

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ljyh.mei.LocalMusicUiStyle
import com.ljyh.mei.MusicUiStyle
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.suqi8.coui.kmp.theme.COUITheme
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val musicContentColor: Color
    @Composable get() = when (LocalMusicUiStyle.current) {
        MusicUiStyle.Miuix -> MiuixTheme.colorScheme.onSurface
        MusicUiStyle.COUI -> COUITheme.colorScheme.labelPrimary
        MusicUiStyle.Glass -> LocalGlassColors.current.content
    }
internal val musicSecondaryColor: Color
    @Composable get() = when (LocalMusicUiStyle.current) {
        MusicUiStyle.Miuix -> MiuixTheme.colorScheme.onSurfaceVariantSummary
        MusicUiStyle.COUI -> COUITheme.colorScheme.labelSecondary
        MusicUiStyle.Glass -> LocalGlassColors.current.secondaryContent
    }
internal val musicAccentColor: Color
    @Composable get() = when (LocalMusicUiStyle.current) {
        MusicUiStyle.Miuix -> MiuixTheme.colorScheme.primary
        MusicUiStyle.COUI -> COUITheme.colorScheme.primary
        MusicUiStyle.Glass -> LocalGlassColors.current.accent
    }
internal val musicSurfaceColor: Color
    @Composable get() = when (LocalMusicUiStyle.current) {
        MusicUiStyle.Miuix -> MiuixTheme.colorScheme.surfaceContainer
        MusicUiStyle.COUI -> COUITheme.colorScheme.cardBackground
        MusicUiStyle.Glass -> LocalGlassColors.current.elevatedBackground
    }
internal val musicSeparatorColor: Color
    @Composable get() = when (LocalMusicUiStyle.current) {
        MusicUiStyle.Miuix -> MiuixTheme.colorScheme.dividerLine
        MusicUiStyle.COUI -> COUITheme.colorScheme.divider
        MusicUiStyle.Glass -> LocalGlassColors.current.separator
    }
internal val musicErrorColor: Color
    @Composable get() = when (LocalMusicUiStyle.current) {
        MusicUiStyle.Miuix -> MiuixTheme.colorScheme.error
        MusicUiStyle.COUI -> COUITheme.colorScheme.error
        MusicUiStyle.Glass -> Color.Red
    }

internal object MusicTypography {
    val body: TextStyle @Composable get() = when (LocalMusicUiStyle.current) {
        MusicUiStyle.Miuix -> MiuixTheme.textStyles.main
        MusicUiStyle.COUI -> COUITheme.textStyles.bodyXL
        MusicUiStyle.Glass -> IosTypography.body
    }
    val headline: TextStyle @Composable get() = when (LocalMusicUiStyle.current) {
        MusicUiStyle.Miuix -> MiuixTheme.textStyles.title4
        MusicUiStyle.COUI -> COUITheme.textStyles.headlineXS
        MusicUiStyle.Glass -> IosTypography.headline
    }
    val caption: TextStyle @Composable get() = when (LocalMusicUiStyle.current) {
        MusicUiStyle.Miuix -> MiuixTheme.textStyles.footnote1
        MusicUiStyle.COUI -> COUITheme.textStyles.bodyS
        MusicUiStyle.Glass -> IosTypography.caption
    }
}

@Composable
internal fun MusicText(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified,
    style: TextStyle = MusicTypography.body, textAlign: TextAlign = TextAlign.Start,
    maxLines: Int = Int.MAX_VALUE, fontWeight: FontWeight? = null) {
    when (LocalMusicUiStyle.current) {
        MusicUiStyle.Miuix -> top.yukonga.miuix.kmp.basic.Text(text, modifier, color = color,
            style = style, textAlign = textAlign, maxLines = maxLines, fontWeight = fontWeight)
        MusicUiStyle.COUI -> io.github.suqi8.coui.kmp.basic.Text(text, modifier, color = color,
            style = style, textAlign = textAlign, maxLines = maxLines, fontWeight = fontWeight)
        MusicUiStyle.Glass -> androidx.compose.material3.Text(text, modifier, color = color,
            style = style, textAlign = textAlign, maxLines = maxLines, fontWeight = fontWeight)
    }
}

@Composable
internal fun MusicNativeContentColor(color: Color = Color.Unspecified, content: @Composable () -> Unit) {
    val foreground = if (color != Color.Unspecified) color else when (LocalMusicUiStyle.current) {
        MusicUiStyle.COUI -> io.github.suqi8.coui.kmp.theme.LocalContentColor.current
        MusicUiStyle.Miuix -> top.yukonga.miuix.kmp.theme.LocalContentColor.current
        MusicUiStyle.Glass -> androidx.compose.material3.LocalContentColor.current
    }
    CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides foreground,
        io.github.neoruaa.glasmio.core.LocalGlassContentColor provides foreground,
        io.github.neoruaa.glasmio.icons.LocalGlasmioIconTint provides { androidx.compose.material3.LocalContentColor.current }) {
        when (LocalMusicUiStyle.current) {
            MusicUiStyle.COUI -> CompositionLocalProvider(
                io.github.suqi8.coui.kmp.theme.LocalContentColor provides foreground, content = content)
            MusicUiStyle.Miuix -> CompositionLocalProvider(
                top.yukonga.miuix.kmp.theme.LocalContentColor provides foreground, content = content)
            MusicUiStyle.Glass -> content()
        }
    }
}

@Composable
internal fun MusicNativeCard(modifier: Modifier = Modifier, color: Color = Color.Unspecified,
    cornerRadius: Dp = Dp.Unspecified, onClick: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    if (LocalMusicUiStyle.current == MusicUiStyle.COUI) {
        val defaults = io.github.suqi8.coui.kmp.basic.CardDefaults.defaultColors()
        io.github.suqi8.coui.kmp.basic.Card(modifier = modifier, insideMargin = PaddingValues(0.dp),
            cornerRadius = if (cornerRadius == Dp.Unspecified) io.github.suqi8.coui.kmp.basic.CardDefaults.CornerRadius else cornerRadius,
            colors = if (color == Color.Unspecified) defaults else defaults.copy(color = color),
            onClick = onClick, onLongPress = onLongPress, content = { MusicNativeContentColor { content() } })
    } else {
        val defaults = top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors()
        top.yukonga.miuix.kmp.basic.Card(modifier = modifier, insideMargin = PaddingValues(0.dp),
            cornerRadius = if (cornerRadius == Dp.Unspecified) top.yukonga.miuix.kmp.basic.CardDefaults.CornerRadius else cornerRadius,
            colors = if (color == Color.Unspecified) defaults else defaults.copy(color = color),
            onClick = onClick, onLongPress = onLongPress, content = { MusicNativeContentColor { content() } })
    }
}

@Composable
internal fun MusicNativeSheet(visible: Boolean, onDismiss: () -> Unit, title: String? = null,
    content: @Composable () -> Unit) {
    if (LocalMusicUiStyle.current == MusicUiStyle.COUI) {
        io.github.suqi8.coui.kmp.window.WindowBottomSheet(show = visible, title = title,
            onDismissRequest = onDismiss, materialStroke = false, content = { MusicNativeContentColor(musicContentColor, content) })
    } else {
        top.yukonga.miuix.kmp.window.WindowBottomSheet(show = visible, title = title,
            onDismissRequest = onDismiss, content = { MusicNativeContentColor(musicContentColor, content) })
    }
}
