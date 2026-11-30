/* SPDX-License-Identifier: GPL-3.0-only
 * Andaxin modification: official COUI 2.1.0 controls over the existing music presentation.
 * Existing music state, actions, navigation and non-COUI branches remain their owners.
 */
@file:Suppress("UNUSED_PARAMETER")
package com.ljyh.mei.ui.coui

import com.ljyh.mei.ui.style.*
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlin.math.roundToInt


import io.github.neoruaa.glasmio.scaffold.glasmioAdaptiveContent
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.ljyh.mei.LocalMusicUiStyle
import com.ljyh.mei.MusicUiStyle
import io.github.neoruaa.glasmio.core.*
import io.github.neoruaa.glasmio.glass.*
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.ui.*
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.suqi8.coui.kmp.basic.BasicComponent
import io.github.suqi8.coui.kmp.theme.COUITheme

internal val isCoui: Boolean
    @Composable get() = LocalMusicUiStyle.current == MusicUiStyle.COUI

@Composable
internal fun CouiButton(onClick: () -> Unit, modifier: Modifier = Modifier,
    backdrop: Backdrop = LocalGlassBackdrop.current,
    style: GlassSurfaceStyle = LocalGlassSurfaceStyle.current,
    navigationSurfaceColor: Color? = null, enabled: Boolean = true,
    emphasis: GlassEmphasis = GlassEmphasis.Regular, navigationSurfaceAlphaMultiplier: Float = 1.25f,
    sampleBackdrop: Boolean = true, detailAction: Boolean = false,
    size: GlasmioButtonSize? = null, destructive: Boolean = false,
    content: @Composable RowScope.() -> Unit) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioButton(onClick, modifier, backdrop, style, navigationSurfaceColor, enabled, emphasis,
            navigationSurfaceAlphaMultiplier, sampleBackdrop, detailAction, size, destructive, content)
        return
    }
    val height = GlasmioButtonDefaults.height(size, LocalGlassDimensions.current)
    if (isCoui) {
        val colors = io.github.suqi8.coui.kmp.basic.ButtonDefaults.buttonColors()
        io.github.suqi8.coui.kmp.basic.Button(onClick, modifier, enabled = enabled, minHeight = height,
            colors = if (destructive) colors.copy(contentColor = musicErrorColor) else colors,
            materialBackdrop = false, content = { MusicNativeContentColor { content() } })
    } else {
        val colors = top.yukonga.miuix.kmp.basic.ButtonDefaults.buttonColors()
        top.yukonga.miuix.kmp.basic.Button(onClick, modifier, enabled = enabled, minHeight = height,
            colors = if (destructive) colors.copy(contentColor = musicErrorColor) else colors, content = { MusicNativeContentColor { content() } })
    }
}

@Composable
internal fun CouiIconButton(onClick: () -> Unit, modifier: Modifier = Modifier,
    backdrop: Backdrop = LocalGlassBackdrop.current,
    style: GlassSurfaceStyle = LocalGlassSurfaceStyle.current,
    navigationSurfaceColor: Color? = null, navigationSurfaceAlphaMultiplier: Float = 1.25f,
    enabled: Boolean = true, emphasis: GlassEmphasis = GlassEmphasis.Regular,
    sampleBackdrop: Boolean = true, morphProgress: State<Float>? = null,
    morphCaptureWidth: Dp? = null, nativeNavigationFlex: Boolean = false,
    groupSurfaceSeparation: (() -> Float)? = LocalToolbarActionSeparation.current,
    onLongClick: (() -> Unit)? = null, detailAction: Boolean = false, size: Dp? = null,
    content: @Composable BoxScope.() -> Unit) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioIconButton(onClick, modifier, backdrop, style, navigationSurfaceColor,
            navigationSurfaceAlphaMultiplier, enabled, emphasis, sampleBackdrop, morphProgress,
            morphCaptureWidth, nativeNavigationFlex, groupSurfaceSeparation, onLongClick, detailAction, size, content)
        return
    }
    if (onLongClick != null) {
        MusicNativeCard(modifier.size(size ?: 40.dp).alpha(if (enabled) 1f else .45f),
            onClick = onClick.takeIf { enabled }, onLongPress = onLongClick.takeIf { enabled }) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center, content = content)
        }
    } else if (isCoui) {
        io.github.suqi8.coui.kmp.basic.IconButton(onClick, modifier, enabled = enabled, material = false,
            minHeight = size ?: 40.dp, minWidth = size ?: 40.dp) {
            MusicNativeContentColor(musicContentColor.copy(alpha = if (enabled) 1f else .38f)) {
                Box(contentAlignment = Alignment.Center, content = content)
            }
        }
    } else top.yukonga.miuix.kmp.basic.IconButton(onClick, modifier, enabled = enabled,
        minHeight = size ?: 40.dp, minWidth = size ?: 40.dp) {
        MusicNativeContentColor(musicContentColor.copy(alpha = if (enabled) 1f else .38f)) {
                Box(contentAlignment = Alignment.Center, content = content)
            }
    }
}

@Composable
internal fun CouiListRow(title: String, modifier: Modifier = Modifier,
    subtitle: String? = null, detail: String? = null, systemName: String? = null,
    leading: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null, showTopSeparator: Boolean = true,
    enabled: Boolean = true, showDisclosure: Boolean = onClick != null && trailing == null,
    titleColor: Color = Color.Unspecified, titleAlignment: TextAlign = TextAlign.Start) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioListRow(title, modifier, subtitle, detail, systemName, leading, onClick,
            trailing, showTopSeparator, enabled, showDisclosure, titleColor, titleAlignment)
        return
    }
    Column(modifier) {
        if (showTopSeparator) Box(Modifier.fillMaxWidth().height(.5.dp).background(musicSeparatorColor))
        val start: (@Composable () -> Unit)? = leading ?: systemName?.let { symbol ->
            { SfIcon(symbol, null, tint = musicAccentColor) }
        }
        val end: @Composable RowScope.() -> Unit = {
            detail?.let { MusicText(it, color = musicSecondaryColor) }
            trailing?.invoke()
            if (showDisclosure) SfIcon("chevron.right", null, size = 12.dp, tint = musicSecondaryColor)
        }
        val text: @Composable ColumnScope.() -> Unit = {
            MusicText(title, Modifier.fillMaxWidth(), color = titleColor, textAlign = titleAlignment)
            subtitle?.let { MusicText(it, color = musicSecondaryColor, style = MusicTypography.caption) }
        }
        if (isCoui) BasicComponent(startAction = start, endActions = end, onClick = onClick,
            enabled = enabled, content = text)
        else top.yukonga.miuix.kmp.basic.BasicComponent(startAction = start, endActions = end,
            onClick = onClick, enabled = enabled, content = text)
    }
}

@Composable
internal fun CouiGroupedList(modifier: Modifier = Modifier, framed: Boolean = true,
    content: @Composable ColumnScope.() -> Unit) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioGroupedList(modifier, framed, content)
        return
    }
    if (framed) {
        if (isCoui) io.github.suqi8.coui.kmp.basic.Card(modifier.fillMaxWidth()) {
            MusicNativeContentColor { content() }
        } else top.yukonga.miuix.kmp.basic.Card(modifier.fillMaxWidth()) {
            MusicNativeContentColor { content() }
        }
    } else MusicNativeContentColor(musicContentColor) { Column(modifier, content = content) }
}

@Composable
internal fun CouiSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true,
    backdrop: Backdrop = LocalGlassBackdrop.current, onTintColor: Color = Color.Unspecified) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioSwitch(checked, onCheckedChange, modifier, enabled, backdrop, onTintColor)
        return
    }
    if (isCoui) io.github.suqi8.coui.kmp.basic.Switch(checked, onCheckedChange, modifier, enabled = enabled,
        colors = if (onTintColor == Color.Unspecified) io.github.suqi8.coui.kmp.basic.SwitchDefaults.switchColors()
            else io.github.suqi8.coui.kmp.basic.SwitchDefaults.switchColors(checkedTrackColor = onTintColor))
    else top.yukonga.miuix.kmp.basic.Switch(checked, onCheckedChange, modifier, enabled = enabled,
        colors = if (onTintColor == Color.Unspecified) top.yukonga.miuix.kmp.basic.SwitchDefaults.switchColors()
            else top.yukonga.miuix.kmp.basic.SwitchDefaults.switchColors(checkedTrackColor = onTintColor))
}

@Composable
internal fun CouiSlider(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f, enabled: Boolean = true,
    backdrop: Backdrop = LocalGlassBackdrop.current, onValueChangeFinished: (() -> Unit)? = null) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioSlider(value, onValueChange, modifier, valueRange, enabled, backdrop, onValueChangeFinished)
        return
    }
    if (isCoui) io.github.suqi8.coui.kmp.basic.Slider(value, onValueChange, modifier, enabled = enabled,
        valueRange = valueRange, onValueChangeFinished = onValueChangeFinished, showKeyPoints = false, material = false)
    else top.yukonga.miuix.kmp.basic.Slider(value, onValueChange, modifier, enabled = enabled,
        valueRange = valueRange, onValueChangeFinished = onValueChangeFinished, showKeyPoints = false)
}

@Composable
internal fun <T> CouiSegmentedControl(items: List<Pair<T, String>>, selected: T?, onSelected: (T) -> Unit,
    modifier: Modifier = Modifier, backdrop: Backdrop = LocalGlassBackdrop.current,
    positionAnimation: Animatable<Float, AnimationVector1D>? = null, height: Dp = 32.dp,
    enabled: Boolean = true, deferSelection: Boolean = false,
    itemContent: (@Composable BoxScope.(value: T, selected: Boolean) -> Unit)? = null) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioSegmentedControl(items, selected, onSelected, modifier, backdrop,
            positionAnimation, height, enabled, deferSelection, itemContent)
        return
    }
    require(items.isNotEmpty())
    require(height.value.isFinite() && height > 4.dp) { "Segment height must be finite and greater than 4 dp." }
    val selectedIndex = if (selected == null) -1 else items.indexOfFirst { it.first == selected }
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentDeferSelection by rememberUpdatedState(deferSelection)
    val currentItems by rememberUpdatedState(items)
    val currentOnSelected by rememberUpdatedState(onSelected)
    val scope = rememberCoroutineScope()
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val coordinateSpace = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val couiColors = if (isCoui) io.github.suqi8.coui.kmp.basic.SegmentButtonDefaults.segmentButtonColors() else null
    val trackColor = couiColors?.backgroundColor ?: MiuixTheme.colorScheme.surface
    val indicatorColor = couiColors?.indicatorColor ?: MiuixTheme.colorScheme.surfaceContainer
    val corner = if (isCoui) height / 2 else top.yukonga.miuix.kmp.basic.TabRowDefaults.TabRowCornerRadius
    val selectedText = couiColors?.selectedTextColor ?: MiuixTheme.colorScheme.onBackground
    val unselectedText = couiColors?.unselectedTextColor ?: MiuixTheme.colorScheme.onSurfaceVariantSummary
    BoxWithConstraints(modifier.swipeBackExcluded(enabled).height(height).selectableGroup()
        .alpha(if (enabled) 1f else .45f).onGloballyPositioned { coordinateSpace.value = it }) {
        val density = LocalDensity.current
        val tabWidthPx = constraints.maxWidth.coerceAtLeast(items.size).toFloat() / items.size
        val indicatorWidthPx = (tabWidthPx - with(density) { 4.dp.toPx() }).coerceAtLeast(1f)
        val currentTabWidthPx by rememberUpdatedState(tabWidthPx)
        val animation = remember(scope, items.size, isLtr, positionAnimation) {
            DampedDragAnimation(animationScope = scope,
                initialValue = selectedIndex.coerceAtLeast(0).toFloat(),
                valueRange = 0f..items.lastIndex.coerceAtLeast(1).toFloat(), visibilityThreshold = .001f,
                initialScale = 1f, pressedScale = 1f, dragCoordinateSpace = { coordinateSpace.value },
                sharedValueAnimation = positionAnimation, horizontalDragOnly = true, onDragStarted = {},
                onDragStopped = {
                    val target = targetValue.roundToInt().coerceIn(0, currentItems.lastIndex)
                    if (currentEnabled) currentOnSelected(currentItems[target].first)
                    val restingIndex = if (currentEnabled && !currentDeferSelection) target else currentSelectedIndex
                    if (restingIndex >= 0) animateToValue(restingIndex.toFloat())
                }, onDragCancelled = {
                    if (currentSelectedIndex >= 0) animateToValue(currentSelectedIndex.toFloat(), animatePress = false)
                }, onDrag = { _, amount ->
                    if (!currentEnabled) return@DampedDragAnimation
                    updateValue((targetValue + amount.x / currentTabWidthPx * if (isLtr) 1f else -1f)
                        .coerceIn(0f, currentItems.lastIndex.toFloat()))
                })
        }
        LaunchedEffect(selectedIndex, enabled, animation) {
            if (selectedIndex >= 0) animation.animateToValue(selectedIndex.toFloat(), animatePress = false)
        }
        val onUserSelected: (T) -> Unit = remember(animation) {
            { value -> if (currentEnabled) { animation.press(); currentOnSelected(value); animation.release() } }
        }
        MusicNativeCard(Modifier.fillMaxSize(), color = trackColor, cornerRadius = corner) { }
        if (selectedIndex >= 0) MusicNativeCard(Modifier.align(AbsoluteAlignment.TopLeft)
            .graphicsLayer {
                val index = if (isLtr) animation.value else items.lastIndex - animation.value
                translationX = 2.dp.toPx() + index * tabWidthPx
                translationY = 2.dp.toPx()
            }.height(height - 4.dp).layout { measurable, constraints ->
                val width = indicatorWidthPx.roundToInt()
                val child = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                layout(child.width, child.height) { child.place(0, 0) }
            }, color = indicatorColor, cornerRadius = corner) { }
        Row(Modifier.fillMaxSize().padding(vertical = 2.dp)) {
            items.forEachIndexed { index, (value, label) ->
                val chosen = index == selectedIndex
                Box(Modifier.weight(1f).fillMaxHeight().selectable(chosen, enabled = enabled,
                    interactionSource = null, indication = null, role = Role.Tab,
                    onClick = { onUserSelected(value) })
                    .then(if (itemContent != null) Modifier.semantics { contentDescription = label } else Modifier),
                    contentAlignment = Alignment.Center) {
                    val tint = if (chosen) selectedText else unselectedText
                    MusicNativeContentColor(tint) {
                        if (itemContent == null) MusicText(label, color = tint, maxLines = 1,
                            style = if (isCoui) COUITheme.textStyles.buttonM else MiuixTheme.textStyles.button)
                        else Box(Modifier.clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
                            itemContent(value, chosen)
                        }
                    }
                }
            }
        }
        if (selectedIndex >= 0) Box(Modifier.align(AbsoluteAlignment.TopLeft).graphicsLayer {
            val index = if (isLtr) animation.value else items.lastIndex - animation.value
            translationX = 2.dp.toPx() + index * tabWidthPx; translationY = 2.dp.toPx()
        }.then(if (enabled) animation.modifier else Modifier).height(height - 4.dp)
            .clearAndSetSemantics { }.layout { measurable, constraints ->
                val width = indicatorWidthPx.roundToInt()
                val child = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                layout(child.width, child.height) { child.place(0, 0) }
            })
    }
}

@Composable
internal fun CouiTextField(value: String, onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier, placeholder: String = "", enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioTextField(value, onValueChange, modifier, placeholder, enabled, trailing,
            visualTransformation, keyboardOptions, keyboardActions)
        return
    }
    if (isCoui) io.github.suqi8.coui.kmp.basic.TextField(value, onValueChange, modifier,
        label = placeholder, enabled = enabled, trailingIcon = trailing,
        visualTransformation = visualTransformation, keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions, singleLine = true)
    else top.yukonga.miuix.kmp.basic.TextField(value, onValueChange, modifier,
        label = placeholder, useLabelAsPlaceholder = true, enabled = enabled, trailingIcon = trailing,
        visualTransformation = visualTransformation, keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions, singleLine = true)
}

@Composable
internal fun CouiTextField(value: TextFieldValue, onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier, placeholder: String = "", enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioTextField(value, onValueChange, modifier, placeholder, enabled, trailing,
            visualTransformation, keyboardOptions, keyboardActions)
        return
    }
    if (isCoui) io.github.suqi8.coui.kmp.basic.TextField(value, onValueChange, modifier,
        label = placeholder, enabled = enabled, trailingIcon = trailing,
        visualTransformation = visualTransformation, keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions, singleLine = true)
    else top.yukonga.miuix.kmp.basic.TextField(value, onValueChange, modifier,
        label = placeholder, useLabelAsPlaceholder = true, enabled = enabled, trailingIcon = trailing,
        visualTransformation = visualTransformation, keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions, singleLine = true)
}

@Composable
internal fun CouiSearchBar(query: TextFieldValue, onQueryChange: (TextFieldValue) -> Unit,
    active: Boolean, onActiveChange: (Boolean) -> Unit, onClose: () -> Unit, placeholder: String,
    closeContentDescription: String, modifier: Modifier = Modifier, onSearch: (String) -> Unit = {},
    backdrop: Backdrop = LocalGlassBackdrop.current, style: GlassSurfaceStyle = GlassSurfaceStyle.Navigation,
    controlHeight: Dp = LocalGlassDimensions.current.controlHeight, searchIconSize: Dp = 22.dp,
    focusRequester: FocusRequester = remember { FocusRequester() }, enabled: Boolean = true) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioSearchBar(query, onQueryChange, active, onActiveChange, onClose, placeholder,
            closeContentDescription, modifier, onSearch, backdrop, style, controlHeight,
            searchIconSize, focusRequester, enabled)
        return
    }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    var hasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(active, enabled) {
        if (active && enabled) focusRequester.requestFocus()
        else if (hasFocus) focusManager.clearFocus()
    }
    androidx.activity.compose.BackHandler(enabled = active && enabled, onBack = onClose)
    // Use the official TextField overload to preserve TextFieldValue selection and IME composition.
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        CouiTextField(query, onQueryChange,
            Modifier.weight(1f).heightIn(min = controlHeight).focusRequester(focusRequester).onFocusChanged { state ->
                hasFocus = state.isFocused
                if (enabled && state.isFocused && !active) onActiveChange(true)
            },
            placeholder = placeholder, enabled = enabled,
            
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { if (enabled) onSearch(query.text) }))
        if (active && enabled) CouiIconButton(onClose, enabled = enabled) { SfIcon("xmark", closeContentDescription) }
    }
}

@Composable
internal fun CouiSearchToolbar(query: TextFieldValue, onQueryChange: (TextFieldValue) -> Unit,
    onSearch: (String) -> Unit, onCancel: () -> Unit, cancelLabel: String, placeholder: String,
    modifier: Modifier = Modifier, style: GlassSurfaceStyle = GlassSurfaceStyle.Navigation,
    focusRequester: FocusRequester = remember { FocusRequester() }, autoFocus: Boolean = true,
    morphProgress: Float = 1f, collapsedContent: (@Composable BoxScope.() -> Unit)? = null,
    enabled: Boolean = true) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioSearchToolbar(query, onQueryChange, onSearch, onCancel, cancelLabel, placeholder,
            modifier, style, focusRequester, autoFocus, morphProgress, collapsedContent, enabled)
        return
    }
    val progress = morphProgress.coerceIn(0f, 1f)
    val reveal = ((progress - .25f) / .45f).coerceIn(0f, 1f)
    val cancelReveal = ((progress - .35f) / .45f).coerceIn(0f, 1f)
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(autoFocus, enabled) { if (autoFocus && enabled) { focusRequester.requestFocus(); keyboard?.show() } }
    Box(modifier.height(48.dp)) {
        if (progress < .3f && collapsedContent != null) Box(Modifier.fillMaxSize()
            .alpha(1f - progress / .3f).clearAndSetSemantics { }, content = collapsedContent)
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            CouiTextField(query, onQueryChange, Modifier.weight(1f).alpha(reveal)
                .focusRequester(focusRequester), placeholder = placeholder, enabled = enabled,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); keyboard?.hide(); onSearch(query.text) }))
            Box(Modifier.width(48.dp * cancelReveal).alpha(cancelReveal).graphicsLayer {
                scaleX = .85f + .15f * cancelReveal; scaleY = scaleX
            }) {
                CouiButton(onCancel, enabled = enabled && cancelReveal > .5f) { MusicText(cancelLabel) }
            }
        }
    }
}

@Composable
internal fun <T> CouiTabBar(items: List<GlasmioTabItem<T>>, selectedKey: T,
    onSelected: (T) -> Unit, onSearchClick: () -> Unit, searchKey: T,
    modifier: Modifier = Modifier, searchLabel: String = "Search",
    onSidebarToggle: (() -> Unit)? = null, sidebarToggleLabel: String = "Show Sidebar",
    backdrop: Backdrop = LocalGlassBackdrop.current,
    onSearchBoundsChanged: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioTabBar(items, selectedKey, onSelected, onSearchClick, searchKey, modifier,
            searchLabel, onSidebarToggle, sidebarToggleLabel, backdrop, onSearchBoundsChanged)
        return
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        onSidebarToggle?.let { toggle -> CouiIconButton(toggle) { SfIcon("sidebar.left", sidebarToggleLabel) } }
        if (items.isNotEmpty()) {
            val select: (Int) -> Unit = { index -> items.getOrNull(index)?.let {
                if (it.key == searchKey) onSearchClick() else onSelected(it.key)
            } }
            val labels = items.map { it.label }
            val selected = items.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0)
            if (isCoui) io.github.suqi8.coui.kmp.basic.TabRow(tabs = labels, selectedTabIndex = selected,
                onTabSelected = select, modifier = Modifier.weight(1f))
            else top.yukonga.miuix.kmp.basic.TabRow(tabs = labels, selectedTabIndex = selected,
                onTabSelected = select, modifier = Modifier.weight(1f))
        }
        CouiIconButton(onSearchClick, Modifier.onGloballyPositioned {
            onSearchBoundsChanged?.invoke(it.boundsInWindow())
        }) { SfIcon("magnifyingglass", searchLabel) }
    }
}

@Composable
internal fun CouiMaterialIconButton(onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, content: @Composable () -> Unit) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        androidx.compose.material3.IconButton(onClick, modifier, enabled = enabled, content = content)
        return
    }
    val nativeContent: @Composable () -> Unit = {
        MusicNativeContentColor(musicContentColor.copy(alpha = if (enabled) 1f else .38f), content)
    }
    if (isCoui) io.github.suqi8.coui.kmp.basic.IconButton(onClick, modifier, enabled = enabled,
        material = false, minHeight = 40.dp, minWidth = 40.dp, content = nativeContent)
    else top.yukonga.miuix.kmp.basic.IconButton(onClick, modifier, enabled = enabled,
        minHeight = 40.dp, minWidth = 40.dp, content = nativeContent)
}


@Composable
internal fun CouiSheetTopToolbar(title: String, modifier: Modifier = Modifier,
    navigation: (@Composable () -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioSheetTopToolbar(title, modifier, navigation, actions)
        return
    }
    MusicSmallTopAppBar(title, "", modifier, navigation = { navigation?.invoke() }, actions = actions)
}

@Composable
internal fun CouiSheetToolbarButton(onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioSheetToolbarButton(onClick, modifier, enabled, onLongClick, content)
        return
    }
    CouiIconButton(onClick, modifier, enabled = enabled, onLongClick = onLongClick, content = content)
}

private data class CouiHeaderSearchConfiguration(val active: Boolean, val onSearch: (String) -> Unit,
    val onDismiss: () -> Unit, val placeholder: String, val cancelLabel: String, val autoFocus: Boolean)
private val couiHeaderSearchConfigurations = mutableStateMapOf<
    io.github.neoruaa.glasmio.scaffold.GlasmioHeaderSearchState, State<CouiHeaderSearchConfiguration>>()

@Composable
internal fun rememberCouiHeaderSearch(active: Boolean, initialQuery: TextFieldValue,
    onQueryChange: (TextFieldValue) -> Unit, onSearch: (String) -> Unit, onDismiss: () -> Unit,
    placeholder: String, cancelLabel: String, autoFocus: Boolean = true
): io.github.neoruaa.glasmio.scaffold.GlasmioHeaderSearchState {
    val state = io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderSearch(active, initialQuery,
        onQueryChange, onSearch, onDismiss, placeholder, cancelLabel, autoFocus)
    val configuration = rememberUpdatedState(CouiHeaderSearchConfiguration(active, onSearch,
        onDismiss, placeholder, cancelLabel, autoFocus))
    DisposableEffect(state) {
        couiHeaderSearchConfigurations[state] = configuration
        onDispose { couiHeaderSearchConfigurations.remove(state) }
    }
    return state
}

@Composable
internal fun CouiNavigationScaffold(motion: io.github.neoruaa.glasmio.scaffold.GlasmioHeaderMotion,
    header: @Composable (Any) -> io.github.neoruaa.glasmio.scaffold.GlasmioHeaderSpec,
    modifier: Modifier = Modifier, bottomBar: @Composable BoxScope.() -> Unit = {},
    topBar: (@Composable (Dp) -> Unit)? = null, topBarPreferredWidth: Dp? = null,
    contentBackdrop: io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop =
        io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop(),
    content: @Composable (PaddingValues) -> Unit) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        io.github.neoruaa.glasmio.scaffold.GlasmioNavigationScaffold(motion, header, modifier,
            bottomBar, topBar, topBarPreferredWidth, contentBackdrop, content)
        return
    }
    val frame = motion.frame.value
    val ownerKey = if (frame.phase == io.github.neoruaa.glasmio.scaffold.GlasmioNavigationPhase.Tracking ||
        frame.phase == io.github.neoruaa.glasmio.scaffold.GlasmioNavigationPhase.Canceling)
        frame.fromEntryKey else frame.toEntryKey
    val spec = header(ownerKey)
    val search = (spec.leading + spec.trailing).firstNotNullOfOrNull { it.search }
    val configuration = search?.let { couiHeaderSearchConfigurations[it]?.value }
    val searchVisible = configuration?.active == true || (search?.progress?.value ?: 0f) > 0f
    val extraPadding = if (searchVisible) 56.dp else 0.dp
    Box(modifier) {
        CompositionLocalProvider(LocalGlassColors provides LocalGlassColors.current.copy(groupedBackground = musicSurfaceColor)) {
        io.github.neoruaa.glasmio.scaffold.GlasmioNavigationScaffold(motion = motion,
            header = { key -> header(key).copy(title = "", subtitle = null,
                leading = emptyList(), trailing = emptyList()) },
            bottomBar = bottomBar, topBar = if (topBar != null) ({ _ -> }) else null,
            topBarPreferredWidth = topBarPreferredWidth, contentBackdrop = contentBackdrop) { padding ->
            CompositionLocalProvider(com.ljyh.mei.ui.navigation.LocalMeiloXSearchTopPadding provides
                (com.ljyh.mei.ui.navigation.LocalMeiloXSearchTopPadding.current + extraPadding)) {
                content(padding)
            }
        }
        }
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars)
            .then(Modifier.glasmioAdaptiveContent())) {
            var leadingWidth by remember { mutableIntStateOf(0) }
            var trailingWidth by remember { mutableIntStateOf(0) }
            val density = androidx.compose.ui.platform.LocalDensity.current
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                MusicSmallTopAppBar(
                    title = if (topBar == null) spec.title else "",
                    subtitle = if (topBar == null) spec.subtitle.orEmpty() else "",
                    
                    navigation = { Box(Modifier.onGloballyPositioned { leadingWidth = it.size.width }) {
                        CouiHeaderActions(spec.leading)
                    } },
                    actions = { Box(Modifier.onGloballyPositioned { trailingWidth = it.size.width }) {
                        CouiHeaderActions(spec.trailing)
                    } })
                if (topBar != null) {
                    val side = with(density) { maxOf(leadingWidth, trailingWidth).toDp() } + 16.dp
                    val available = (maxWidth - side * 2).coerceAtLeast(0.dp)
                    Box(Modifier.widthIn(max = available), contentAlignment = Alignment.Center) {
                        topBar(available)
                    }
                }
            }
            if (search != null && configuration != null && searchVisible) {
                val focus = androidx.compose.ui.platform.LocalFocusManager.current
                val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                val density = androidx.compose.ui.platform.LocalDensity.current
                val ime = WindowInsets.ime
                val dismiss = {
                    focus.clearFocus(); keyboard?.hide(); search.updateQuery(TextFieldValue())
                    configuration.onDismiss()
                }
                androidx.activity.compose.BackHandler(configuration.active && ime.getBottom(density) == 0, dismiss)
                CouiSearchToolbar(search.query, search::updateQuery, { value ->
                    focus.clearFocus(); keyboard?.hide(); configuration.onSearch(value)
                }, dismiss, configuration.cancelLabel, configuration.placeholder,
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    autoFocus = configuration.active && configuration.autoFocus && search.progress.value >= .85f,
                    enabled = configuration.active)
            }
        }
    }
}

@Composable
private fun CouiHeaderActions(groups: List<io.github.neoruaa.glasmio.scaffold.GlasmioHeaderGroup>) {
    Row {
        groups.forEach { group -> group.actions.forEach { action ->
            key(action.key, action.visualKey) {
                CouiIconButton(action.onClick,
                    modifier = (action.menuAnchor?.let {
                        Modifier.glasmioMenuAnchor(it, action.onClick.takeIf { action.enabled })
                    } ?: Modifier).semantics { contentDescription = action.contentDescription },
                    enabled = action.enabled) { action.content() }
            }
        } }
    }
}

@Composable
internal fun CouiAppNavigationScaffold(motion: io.github.neoruaa.glasmio.scaffold.GlasmioHeaderMotion,
    nativePage: Boolean = true,
    header: @Composable (Any) -> io.github.neoruaa.glasmio.scaffold.GlasmioHeaderSpec,
    modifier: Modifier = Modifier, bottomBar: @Composable BoxScope.() -> Unit = {},
    topBar: (@Composable (Dp) -> Unit)? = null, topBarPreferredWidth: Dp? = null,
    contentBackdrop: io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop,
    content: @Composable (PaddingValues) -> Unit) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        com.ljyh.mei.ui.miuix.MiuixNavigationScaffold(motion, nativePage, header,
            modifier, bottomBar, topBar, topBarPreferredWidth, contentBackdrop, content)
    } else CouiNavigationScaffold(motion, header, modifier, bottomBar, topBar,
        topBarPreferredWidth, contentBackdrop, content)
}

@Composable
private fun MusicSmallTopAppBar(title: String, subtitle: String, modifier: Modifier = Modifier,
    navigation: @Composable () -> Unit = {}, actions: @Composable RowScope.() -> Unit = {}) {
    MusicNativeCard(modifier.fillMaxWidth(), color = musicSurfaceColor, cornerRadius = 0.dp) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            navigation()
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                MusicText(title, style = MusicTypography.headline, maxLines = 1)
                if (subtitle.isNotEmpty()) MusicText(subtitle, style = MusicTypography.caption,
                    color = musicSecondaryColor, maxLines = 1)
            }
            actions()
        }
    }
}
