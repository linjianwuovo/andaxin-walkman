package com.andaxin.core.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.andaxin.core.settings.AppearanceStyle
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import io.github.neoruaa.glasmio.ui.GlasmioTextField
import io.github.suqi8.coui.kmp.basic.ButtonDefaults as CouiButtonDefaults
import io.github.suqi8.coui.kmp.basic.Button as CouiButton
import io.github.suqi8.coui.kmp.basic.Switch as CouiSwitch
import io.github.suqi8.coui.kmp.basic.TextField as CouiTextField
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.Switch as MiuixSwitch
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField

@Composable
internal fun SecondaryTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    singleLine: Boolean = true,
    enabled: Boolean = true,
) {
    when (LocalAppearanceStyle.current) {
        AppearanceStyle.Xiaomi -> MiuixTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            label = placeholder,
            useLabelAsPlaceholder = true,
            keyboardOptions = keyboardOptions,
            visualTransformation = visualTransformation,
            singleLine = singleLine,
            enabled = enabled,
        )
        AppearanceStyle.COUI -> CouiTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            label = placeholder,
            useLabelAsPlaceholder = true,
            keyboardOptions = keyboardOptions,
            visualTransformation = visualTransformation,
            singleLine = singleLine,
            enabled = enabled,
        )
        AppearanceStyle.Glass -> GlasmioTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = placeholder,
            modifier = modifier,
            keyboardOptions = keyboardOptions,
            visualTransformation = visualTransformation,
            enabled = enabled,
        )
        AppearanceStyle.Auto -> error("Appearance style must be resolved at the app boundary")
    }
}

@Composable
internal fun SecondarySwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    when (LocalAppearanceStyle.current) {
        AppearanceStyle.Xiaomi -> MiuixSwitch(checked, onCheckedChange, modifier, enabled = enabled)
        AppearanceStyle.COUI -> CouiSwitch(checked, onCheckedChange, modifier, enabled = enabled)
        AppearanceStyle.Glass -> GlasmioSwitch(checked, onCheckedChange, modifier, enabled = enabled)
        AppearanceStyle.Auto -> error("Appearance style must be resolved at the app boundary")
    }
}

@Composable
internal fun SecondaryActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    navigationSurfaceColor: Color? = null,
    sampleBackdrop: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    when (LocalAppearanceStyle.current) {
        AppearanceStyle.Xiaomi -> MiuixButton(
            onClick = onClick,
            modifier = modifier.heightIn(min = 48.dp),
            enabled = enabled,
            colors = when {
                destructive -> MiuixButtonDefaults.buttonColors(color = MaterialTheme.colorScheme.errorContainer)
                navigationSurfaceColor != null -> MiuixButtonDefaults.buttonColors(color = navigationSurfaceColor)
                else -> MiuixButtonDefaults.buttonColors()
            },
            content = content,
        )
        AppearanceStyle.COUI -> CouiButton(
            onClick = onClick,
            modifier = modifier.heightIn(min = 48.dp),
            enabled = enabled,
            materialBackdrop = false,
            colors = when {
                destructive -> CouiButtonDefaults.buttonColors(color = MaterialTheme.colorScheme.errorContainer)
                navigationSurfaceColor != null -> CouiButtonDefaults.buttonColors(color = navigationSurfaceColor)
                else -> CouiButtonDefaults.buttonColors()
            },
            content = content,
        )
        AppearanceStyle.Glass -> GlasmioButton(
            onClick = onClick,
            modifier = modifier.heightIn(min = 48.dp),
            enabled = enabled,
            destructive = destructive,
            sampleBackdrop = sampleBackdrop,
            navigationSurfaceColor = navigationSurfaceColor,
            content = content,
        )
        AppearanceStyle.Auto -> error("Appearance style must be resolved at the app boundary")
    }
}

@Composable
internal fun SecondarySelectionSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    glassModifier: Modifier = modifier,
    selected: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalAppearanceStyle.current == AppearanceStyle.Glass) {
        Column(modifier = glassModifier, horizontalAlignment = Alignment.CenterHorizontally, content = content)
    } else {
        AppearanceButton(onClick = onClick, modifier = modifier, selected = selected, compact = true) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, content = content)
        }
    }
}

@Composable
internal fun SecondaryProfileAction(
    onClick: () -> Unit,
    modifier: Modifier,
    glassModifier: Modifier,
    destructive: Boolean = false,
    content: @Composable () -> Unit,
) {
    if (LocalAppearanceStyle.current == AppearanceStyle.Glass) {
        Box(modifier = glassModifier, contentAlignment = Alignment.Center) { content() }
    } else {
        SecondaryActionButton(onClick = onClick, modifier = modifier, destructive = destructive) { content() }
    }
}
