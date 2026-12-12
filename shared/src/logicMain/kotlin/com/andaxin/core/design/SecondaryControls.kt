package com.andaxin.core.design

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.Switch as MiuixSwitch
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField

/*
 * 安卓那侧这三个开关/输入/按钮按「小米/COUI/玻璃」三套外观换实现（app 的
 * SecondaryAppearanceControls.kt）。共享层只有一套 Miuix 外观，所以这里只留 Miuix 分支，
 * 签名与安卓那三个**逐字一致** —— 平移过来的屏一行都不用改就能换到这套控件上。
 * 错误色不再走 app 的 appearanceErrorContainer()：那也是三套外观的事，这里就用 Material 的。
 */

/** 错误前景色。平移注：app 同名件按外观档返回不同红，共享层只用 Material 的 error。 */
@Composable
fun appearanceError(): Color = MaterialTheme.colorScheme.error

@Composable
fun appearanceErrorContainer(): Color = MaterialTheme.colorScheme.errorContainer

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
    MiuixTextField(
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
}

@Composable
internal fun SecondarySwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    MiuixSwitch(checked, onCheckedChange, modifier, enabled = enabled)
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
    MiuixButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        colors = when {
            destructive -> MiuixButtonDefaults.buttonColors(color = appearanceErrorContainer())
            navigationSurfaceColor != null -> MiuixButtonDefaults.buttonColors(color = navigationSurfaceColor)
            else -> MiuixButtonDefaults.buttonColors()
        },
        content = content,
    )
}
