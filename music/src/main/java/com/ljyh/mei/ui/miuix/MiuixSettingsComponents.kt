/*
 * SPDX-License-Identifier: GPL-3.0-only
 * Presentation adapted from Melox, commit ecd04c5e8d77993071263a38b4cee5b5ddcec8ba.
 * Modified for Andaxin: existing provider data, navigation, actions and playback owners;
 * official Miuix 0.9.5-beta04 APIs. No Melox backend or artwork is included.
 * Exact source paths and modification details: assets/licenses/melox-adaptations.txt.
 */
package com.ljyh.mei.ui.miuix

import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import io.github.neoruaa.glasmio.core.*
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.ui.*
import io.github.neoruaa.glasmio.icons.SfIcon
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MiuixListRow(title: String, modifier: Modifier = Modifier,
    subtitle: String? = null, detail: String? = null, systemName: String? = null,
    leading: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null, showTopSeparator: Boolean = true,
    enabled: Boolean = true, showDisclosure: Boolean = onClick != null && trailing == null,
    titleColor: Color = Color.Unspecified, titleAlignment: TextAlign = TextAlign.Start) {
    if (!isMiuix) {
        com.ljyh.mei.ui.coui.CouiListRow(title, modifier, subtitle, detail, systemName, leading, onClick,
            trailing, showTopSeparator, enabled, showDisclosure, titleColor, titleAlignment)
        return
    }
    Row(modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(enabled = enabled,
        onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (leading != null) leading() else systemName?.let { SfIcon(it, null, tint = MiuixTheme.colorScheme.primary) }
        Column(Modifier.weight(1f)) {
            Text(title, color = if (titleColor == Color.Unspecified) MiuixTheme.colorScheme.onSurface else titleColor,
                fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = titleAlignment)
            subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 13.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        detail?.let { Text(it, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 13.sp) }
        trailing?.invoke()
        if (showDisclosure) SfIcon("chevron.right", null, tint = MiuixTheme.colorScheme.onSurfaceVariantSummary, size = 16.dp)
    }
}

@Composable
internal fun MiuixGroupedList(modifier: Modifier = Modifier, framed: Boolean = true,
    content: @Composable ColumnScope.() -> Unit) {
    if (!isMiuix) com.ljyh.mei.ui.coui.CouiGroupedList(modifier, framed, content)
    else if (framed) Card(modifier = modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp), content = content)
    else Column(modifier, content = content)
}

@Composable
internal fun <T> MiuixSegmentedControl(items: List<Pair<T, String>>, selected: T?, onSelected: (T) -> Unit,
    modifier: Modifier = Modifier, backdrop: Backdrop = LocalGlassBackdrop.current,
    positionAnimation: Animatable<Float, AnimationVector1D>? = null, height: Dp = 32.dp,
    enabled: Boolean = true, deferSelection: Boolean = false,
    itemContent: (@Composable BoxScope.(value: T, selected: Boolean) -> Unit)? = null) {
    if (!isMiuix) com.ljyh.mei.ui.coui.CouiSegmentedControl(items, selected, onSelected, modifier, backdrop,
        positionAnimation, height, enabled, deferSelection, itemContent)
    else Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (value, label) ->
            TextButton(text = if (value == selected) "• $label" else label,
                onClick = { onSelected(value) }, enabled = enabled)
        }
    }
}

@Composable
internal fun MiuixSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true,
    backdrop: Backdrop = LocalGlassBackdrop.current, onTintColor: Color = LocalGlassColors.current.accent) {
    if (!isMiuix) com.ljyh.mei.ui.component.MeiloXSwitch(checked, onCheckedChange, modifier, enabled, backdrop, onTintColor)
    else top.yukonga.miuix.kmp.basic.Switch(checked, onCheckedChange, modifier, enabled = enabled)
}

@Composable
internal fun MiuixSlider(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f, enabled: Boolean = true,
    backdrop: Backdrop = LocalGlassBackdrop.current, onValueChangeFinished: (() -> Unit)? = null) {
    if (!isMiuix) com.ljyh.mei.ui.coui.CouiSlider(value, onValueChange, modifier, valueRange, enabled, backdrop, onValueChangeFinished)
    else top.yukonga.miuix.kmp.basic.Slider(value, onValueChange, modifier, enabled = enabled,
        valueRange = valueRange, onValueChangeFinished = onValueChangeFinished)
}
