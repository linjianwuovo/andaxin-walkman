package com.qzxy.lite.ui.style

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.LocalGlassContentColor
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioCard
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioTextField
import io.github.suqi8.coui.kmp.theme.COUITheme
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Bridge compatibility Text/Icon slots to the native component's current foreground. */
@Composable
internal fun QzContentColor(content: @Composable () -> Unit) {
    val foreground = when (LocalQzxyUiStyle.current) {
        QzxyUiStyle.Miuix -> top.yukonga.miuix.kmp.theme.LocalContentColor.current
        QzxyUiStyle.COUI -> io.github.suqi8.coui.kmp.theme.LocalContentColor.current
        QzxyUiStyle.Glass -> LocalGlassContentColor.current ?: LocalGlassColors.current.content
    }
    CompositionLocalProvider(LocalContentColor provides foreground, content = content)
}

@Composable
internal fun QzButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean? = null,
    containerColor: Color = Color.Unspecified,
    content: @Composable RowScope.() -> Unit,
) {
    val target = modifier.heightIn(min = 48.dp).then(
        if (selected == null) Modifier else Modifier.semantics { this.selected = selected })
    when (LocalQzxyUiStyle.current) {
        QzxyUiStyle.Miuix -> {
            val color = when {
                containerColor != Color.Unspecified -> containerColor
                selected == true -> MiuixTheme.colorScheme.primary.copy(alpha = .18f)
                else -> Color.Unspecified
            }
            val defaults = top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColors()
            top.yukonga.miuix.kmp.basic.Button(onClick = onClick, modifier = target,
                enabled = enabled, minWidth = 0.dp, minHeight = 48.dp,
                colors = if (color == Color.Unspecified) defaults else defaults.copy(color = color)) {
                QzContentColor { content() }
            }
        }
        QzxyUiStyle.COUI -> {
            val color = when {
                containerColor != Color.Unspecified -> containerColor
                selected == true -> COUITheme.colorScheme.primary.copy(alpha = .18f)
                else -> Color.Unspecified
            }
            val defaults = io.github.suqi8.coui.kmp.basic.ButtonDefaults.buttonColors()
            io.github.suqi8.coui.kmp.basic.Button(onClick = onClick, modifier = target,
                enabled = enabled, minWidth = 0.dp, minHeight = 48.dp, materialBackdrop = false,
                colors = if (color == Color.Unspecified) defaults else defaults.copy(color = color)) {
                QzContentColor { content() }
            }
        }
        QzxyUiStyle.Glass -> GlasmioButton(onClick = onClick, modifier = target,
            enabled = enabled,
            // The library has no selected state: emphasis is its native prominent channel, the
            // surface color carries an explicit caller tint.
            emphasis = if (selected == true) GlassEmphasis.Prominent else GlassEmphasis.Regular,
            navigationSurfaceColor = when {
                containerColor != Color.Unspecified -> containerColor
                selected == true -> MaterialTheme.colorScheme.primary
                else -> null
            }) { QzContentColor { content() } }
    }
}

@Composable
internal fun QzIconButton(onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, content: @Composable () -> Unit) {
    val target = modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
    when (LocalQzxyUiStyle.current) {
        QzxyUiStyle.Miuix -> top.yukonga.miuix.kmp.basic.IconButton(onClick,
            modifier = target, enabled = enabled, minWidth = 48.dp, minHeight = 48.dp) {
            QzContentColor(content)
        }
        QzxyUiStyle.COUI -> io.github.suqi8.coui.kmp.basic.IconButton(onClick,
            modifier = target, enabled = enabled, minWidth = 48.dp, minHeight = 48.dp, material = false) {
            QzContentColor(content)
        }
        QzxyUiStyle.Glass -> GlasmioIconButton(onClick, modifier = target,
            enabled = enabled, size = 48.dp) { QzContentColor(content) }
    }
}

@Composable
internal fun QzCard(modifier: Modifier = Modifier, containerColor: Color = Color.Unspecified,
    onClick: (() -> Unit)? = null, enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit) {
    val target = if (enabled) modifier else modifier.semantics { disabled() }
    val action = onClick?.takeIf { enabled }
    when (LocalQzxyUiStyle.current) {
        QzxyUiStyle.Miuix -> {
            val defaults = top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors()
            top.yukonga.miuix.kmp.basic.Card(modifier = target, insideMargin = PaddingValues(0.dp),
                colors = if (containerColor == Color.Unspecified) defaults else defaults.copy(color = containerColor),
                onClick = action, onLongPress = null) { QzContentColor { content() } }
        }
        QzxyUiStyle.COUI -> {
            val defaults = io.github.suqi8.coui.kmp.basic.CardDefaults.defaultColors()
            io.github.suqi8.coui.kmp.basic.Card(modifier = target, insideMargin = PaddingValues(0.dp),
                colors = if (containerColor == Color.Unspecified) defaults else defaults.copy(color = containerColor),
                onClick = action, onLongPress = null) { QzContentColor { content() } }
        }
        QzxyUiStyle.Glass -> {
            val colors = LocalGlassColors.current
            CompositionLocalProvider(LocalGlassColors provides if (containerColor == Color.Unspecified)
                colors else colors.copy(elevatedBackground = containerColor)) {
                GlasmioCard(modifier = target, onClick = action) {
                    QzContentColor { Column(content = content) }
                }
            }
        }
    }
}

@Composable
internal fun QzListRow(title: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null, trailing: (@Composable () -> Unit)? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface) {
    val body: @Composable ColumnScope.() -> Unit = {
        QzContentColor { Text(title, color = titleColor) }
    }
    when (LocalQzxyUiStyle.current) {
        QzxyUiStyle.Miuix -> top.yukonga.miuix.kmp.basic.BasicComponent(
            modifier = modifier, startAction = leading, onClick = onClick,
            endActions = { trailing?.invoke() }, content = body)
        QzxyUiStyle.COUI -> io.github.suqi8.coui.kmp.basic.BasicComponent(
            modifier = modifier, startAction = leading, onClick = onClick,
            endActions = { trailing?.invoke() }, content = body)
        QzxyUiStyle.Glass -> GlasmioListRow(title = title, modifier = modifier,
            leading = leading, onClick = onClick, trailing = trailing,
            showTopSeparator = false, titleColor = titleColor)
    }
}

@Composable
internal fun QzTextField(value: String, onValueChange: (String) -> Unit, label: String,
    modifier: Modifier = Modifier, enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null, trailingIcon: (@Composable () -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default) {
    val leading: (@Composable () -> Unit)? = leadingIcon?.let { icon -> { QzContentColor(icon) } }
    val trailing: (@Composable () -> Unit)? = trailingIcon?.let { icon -> { QzContentColor(icon) } }
    when (LocalQzxyUiStyle.current) {
        QzxyUiStyle.Miuix -> top.yukonga.miuix.kmp.basic.TextField(value, onValueChange,
            modifier = modifier, label = label, useLabelAsPlaceholder = true,
            enabled = enabled, leadingIcon = leading, trailingIcon = trailing,
            visualTransformation = visualTransformation, keyboardOptions = keyboardOptions, singleLine = true)
        QzxyUiStyle.COUI -> io.github.suqi8.coui.kmp.basic.TextField(value, onValueChange,
            modifier = modifier, label = label, useLabelAsPlaceholder = true,
            enabled = enabled, leadingIcon = leading, trailingIcon = trailing,
            showClearButton = false, showPasswordToggle = false,
            visualTransformation = visualTransformation, keyboardOptions = keyboardOptions, singleLine = true)
        QzxyUiStyle.Glass -> Row(modifier, verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            leading?.invoke()
            GlasmioTextField(value, onValueChange,
                modifier = Modifier.weight(1f), placeholder = label, enabled = enabled,
                trailing = trailing, visualTransformation = visualTransformation, keyboardOptions = keyboardOptions)
        }
    }
}

/** Glass has no progress component; mirror host AppearanceProgress's explicit M3 convention. */
@Composable
internal fun QzProgress(modifier: Modifier = Modifier, strokeWidth: Dp = 4.dp,
    color: Color = MaterialTheme.colorScheme.primary, progress: (() -> Float)? = null,
    couiNativeSize: Dp = 40.dp) {
    when (LocalQzxyUiStyle.current) {
        QzxyUiStyle.Miuix -> if (progress == null) {
            top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator(
                modifier = modifier.semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate },
                color = color, strokeWidth = strokeWidth)
        } else top.yukonga.miuix.kmp.basic.CircularProgressIndicator(modifier = modifier, progress = progress,
            colors = top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults.progressIndicatorColors(
                foregroundColor = color), strokeWidth = strokeWidth)
        QzxyUiStyle.COUI -> if (progress == null) {
            io.github.suqi8.coui.kmp.basic.InfiniteProgressIndicator(modifier = modifier,
                color = color, strokeWidth = strokeWidth)
        } else io.github.suqi8.coui.kmp.basic.CircularProgressIndicator(modifier = modifier, progress = progress(),
            colors = io.github.suqi8.coui.kmp.basic.ProgressIndicatorDefaults.circularProgressIndicatorColors(
                foregroundColor = color), strokeWidth = strokeWidth, size = couiNativeSize)
        QzxyUiStyle.Glass -> if (progress == null) {
            androidx.compose.material3.CircularProgressIndicator(modifier = modifier, strokeWidth = strokeWidth, color = color)
        } else androidx.compose.material3.CircularProgressIndicator(progress = progress,
            modifier = modifier, strokeWidth = strokeWidth, color = color)
    }
}
