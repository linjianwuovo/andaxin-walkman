/* SPDX-License-Identifier: GPL-3.0-only */
package com.ljyh.mei.ui.style

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ljyh.mei.LocalMusicUiStyle
import com.ljyh.mei.MusicUiStyle
import io.github.suqi8.coui.kmp.theme.COUITheme
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MusicCircularProgressIndicator(modifier: Modifier = Modifier,
    color: Color = Color.Unspecified, strokeWidth: Dp = 4.dp) {
    when (LocalMusicUiStyle.current) {
        MusicUiStyle.Glass -> androidx.compose.material3.CircularProgressIndicator(modifier,
            color = if (color == Color.Unspecified) androidx.compose.material3.ProgressIndicatorDefaults.circularColor else color,
            strokeWidth = strokeWidth)
        MusicUiStyle.Miuix -> top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator(
            modifier.semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate },
            color = if (color == Color.Unspecified) MiuixTheme.colorScheme.primary else color, strokeWidth = strokeWidth)
        MusicUiStyle.COUI -> io.github.suqi8.coui.kmp.basic.InfiniteProgressIndicator(modifier,
            color = if (color == Color.Unspecified) COUITheme.colorScheme.primary else color, strokeWidth = strokeWidth)
    }
}

@Composable
internal fun MusicCircularProgressIndicator(progress: () -> Float, modifier: Modifier = Modifier,
    color: Color = Color.Unspecified, strokeWidth: Dp = 4.dp) {
    when (LocalMusicUiStyle.current) {
        MusicUiStyle.Glass -> androidx.compose.material3.CircularProgressIndicator(progress, modifier,
            color = if (color == Color.Unspecified) androidx.compose.material3.ProgressIndicatorDefaults.circularColor else color,
            strokeWidth = strokeWidth)
        MusicUiStyle.Miuix -> top.yukonga.miuix.kmp.basic.CircularProgressIndicator(progress, modifier,
            colors = top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults.progressIndicatorColors(
                foregroundColor = if (color == Color.Unspecified) MiuixTheme.colorScheme.primary else color),
            strokeWidth = strokeWidth)
        MusicUiStyle.COUI -> io.github.suqi8.coui.kmp.basic.CircularProgressIndicator(modifier,
            progress = progress(), colors = io.github.suqi8.coui.kmp.basic.ProgressIndicatorDefaults.circularProgressIndicatorColors(
                foregroundColor = if (color == Color.Unspecified) COUITheme.colorScheme.primary else color),
            strokeWidth = strokeWidth)
    }
}

@Composable
internal fun MusicLinearProgressIndicator(modifier: Modifier = Modifier,
    color: Color = Color.Unspecified, trackColor: Color = Color.Unspecified) {
    when (LocalMusicUiStyle.current) {
        MusicUiStyle.Glass -> androidx.compose.material3.LinearProgressIndicator(modifier,
            color = if (color == Color.Unspecified) androidx.compose.material3.ProgressIndicatorDefaults.linearColor else color,
            trackColor = if (trackColor == Color.Unspecified) androidx.compose.material3.ProgressIndicatorDefaults.linearTrackColor else trackColor)
        MusicUiStyle.Miuix -> top.yukonga.miuix.kmp.basic.LinearProgressIndicator(modifier,
            colors = top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults.progressIndicatorColors(
                foregroundColor = if (color == Color.Unspecified) MiuixTheme.colorScheme.primary else color,
                backgroundColor = if (trackColor == Color.Unspecified) MiuixTheme.colorScheme.secondaryContainer else trackColor))
        MusicUiStyle.COUI -> io.github.suqi8.coui.kmp.basic.LinearProgressIndicator(modifier,
            colors = io.github.suqi8.coui.kmp.basic.ProgressIndicatorDefaults.progressIndicatorColors(
                foregroundColor = if (color == Color.Unspecified) COUITheme.colorScheme.primary else color,
                backgroundColor = if (trackColor == Color.Unspecified) COUITheme.colorScheme.divider else trackColor))
    }
}

@Composable
internal fun MusicLinearProgressIndicator(progress: () -> Float, modifier: Modifier = Modifier,
    color: Color = Color.Unspecified, trackColor: Color = Color.Unspecified,
    drawStopIndicator: (DrawScope.() -> Unit)? = null) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        val foreground = if (color == Color.Unspecified) androidx.compose.material3.ProgressIndicatorDefaults.linearColor else color
        val track = if (trackColor == Color.Unspecified) androidx.compose.material3.ProgressIndicatorDefaults.linearTrackColor else trackColor
        if (drawStopIndicator == null) androidx.compose.material3.LinearProgressIndicator(progress, modifier, color = foreground, trackColor = track)
        else androidx.compose.material3.LinearProgressIndicator(progress, modifier, color = foreground, trackColor = track,
            drawStopIndicator = drawStopIndicator)
        return
    }
    val drawing = if (drawStopIndicator == null) modifier else modifier.drawWithContent {
        drawContent()
        drawStopIndicator()
    }
    if (LocalMusicUiStyle.current == MusicUiStyle.Miuix) top.yukonga.miuix.kmp.basic.LinearProgressIndicator(progress, drawing,
        colors = top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults.progressIndicatorColors(
            foregroundColor = if (color == Color.Unspecified) MiuixTheme.colorScheme.primary else color,
            backgroundColor = if (trackColor == Color.Unspecified) MiuixTheme.colorScheme.secondaryContainer else trackColor))
    else io.github.suqi8.coui.kmp.basic.LinearProgressIndicator(drawing, progress = progress(),
        colors = io.github.suqi8.coui.kmp.basic.ProgressIndicatorDefaults.progressIndicatorColors(
            foregroundColor = if (color == Color.Unspecified) COUITheme.colorScheme.primary else color,
            backgroundColor = if (trackColor == Color.Unspecified) COUITheme.colorScheme.divider else trackColor))
}
