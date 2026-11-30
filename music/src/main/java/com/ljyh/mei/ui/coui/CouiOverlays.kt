/* SPDX-License-Identifier: GPL-3.0-only
 * Andaxin: COUI 2.1.0 dialogs and cascading menus using existing music action models.
 */
package com.ljyh.mei.ui.coui

import com.ljyh.mei.LocalMusicUiStyle
import com.ljyh.mei.MusicUiStyle
import com.ljyh.mei.ui.style.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.paneTitle
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isFinite
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.glass.GlasmioMenuDragSelection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.PI


import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.DialogProperties
import io.github.suqi8.coui.kmp.basic.PopupPositionProvider
import io.github.neoruaa.glasmio.glass.*
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.ui.*
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.suqi8.coui.kmp.basic.*
import io.github.suqi8.coui.kmp.window.WindowDialog
import io.github.suqi8.coui.kmp.window.WindowCascadingListPopup

@Composable
internal fun CouiAlertDialog(
    onDismissRequest: () -> Unit, title: String, message: String? = null,
    modifier: Modifier = Modifier, backdrop: Backdrop = LocalBlurBackdrop.current,
    buttonLayout: GlasmioAlertButtonLayout = GlasmioAlertButtonLayout.SideBySide,
    buttons: List<GlasmioAlertButtonSpec> = emptyList(),
    properties: DialogProperties = DialogProperties(true, true, false),
    titleContent: (@Composable () -> Unit)? = null, visible: Boolean = true,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioAlertDialog(onDismissRequest, title, message, modifier, backdrop, buttonLayout,
            buttons, properties, titleContent, visible, content)
        return
    }
    if (!visible) return
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().then(if (properties.dismissOnClickOutside) {
                Modifier.clickable(interactionSource = null, indication = null, onClick = onDismissRequest)
            } else Modifier))
            MusicNativeCard(Modifier.padding(16.dp).widthIn(max = 560.dp)
                .heightIn(max = maxHeight * .9f).then(modifier)
                .pointerInput(Unit) { detectTapGestures(onTap = {}) }) {
                Column(Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (titleContent != null) titleContent() else MusicText(title, style = MusicTypography.headline)
                    message?.let { MusicText(it, color = musicSecondaryColor) }
                    content()
                    if (buttonLayout == GlasmioAlertButtonLayout.SideBySide && buttons.size == 2) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            buttons.forEach { action ->
                                CouiButton(action.onClick, Modifier.weight(1f), enabled = action.enabled,
                                    destructive = action.role == GlasmioAlertButtonRole.Destructive) { MusicText(action.label) }
                            }
                        }
                    } else buttons.forEach { action ->
                        CouiButton(action.onClick, Modifier.fillMaxWidth(), enabled = action.enabled,
                            destructive = action.role == GlasmioAlertButtonRole.Destructive) { MusicText(action.label) }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberCouiDropdownItem(
    item: GlasmioCascadingMenuItem, execute: (() -> Unit) -> Unit,
): DropdownItem {
    val currentItem by rememberUpdatedState(item)
    val currentExecute by rememberUpdatedState(execute)
    val children = remember { mutableStateListOf<DropdownItem>() }
    val nextChildren = item.children.mapIndexed { index, child ->
        key(index) { rememberCouiDropdownItem(child, execute) }
    }
    SideEffect {
        if (children != nextChildren) {
            children.clear()
            children.addAll(nextChildren)
        }
    }
    // The native popup retains this parent object; its public child list stays live.
    return remember(item.title, item.enabled, item.destructive, item.subtitle,
        item.systemName, item.icon != null, item.children.isNotEmpty()) {
        DropdownItem(text = item.title, enabled = item.enabled, alert = item.destructive,
            summary = item.subtitle,
            icon = if (item.icon != null || item.systemName != null) ({ modifier ->
                val draw = currentItem.icon
                if (draw != null) draw() else currentItem.systemName?.let { SfIcon(it, null, modifier = modifier) }
            }) else null,
            children = children.takeIf { item.children.isNotEmpty() },
            onClick = if (item.children.isNotEmpty()) null else ({
                if (currentItem.enabled) currentExecute(currentItem.onClick)
            }))
    }
}

@Composable
internal fun CouiCascadingMenu(
    anchorBounds: Rect?, items: List<GlasmioCascadingMenuItem>, title: String,
    expandedDescription: String, collapsedDescription: String, onDismiss: () -> Unit,
    backdrop: Backdrop = LocalBlurBackdrop.current,
    headerActions: List<GlasmioCascadingMenuItem> = emptyList(),
    onTriggerAlphaChanged: ((Float) -> Unit)? = null, menuAnchorState: GlasmioMenuAnchorState? = null,
    useAccentIcons: Boolean = true, centerHorizontally: Boolean = false,
    expandFromAnchor: Alignment.Horizontal? = null, forceBelowAnchor: Boolean = false,
    morphFromAnchor: Boolean = true, headerContentHeight: Dp = 0.dp,
    headerContent: (@Composable (execute: (() -> Unit) -> Unit) -> Unit)? = null,
    viewportBounds: Rect? = null, itemHeight: Dp = 44.dp, separatorHeight: Dp = 12.dp,
) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioCascadingMenu(anchorBounds, items, title, expandedDescription, collapsedDescription,
            onDismiss, backdrop, headerActions, onTriggerAlphaChanged, menuAnchorState, useAccentIcons,
            centerHorizontally, expandFromAnchor, forceBelowAnchor, morphFromAnchor, headerContentHeight,
            headerContent, viewportBounds, itemHeight, separatorHeight)
        return
    }
    var open by remember { mutableStateOf(true) }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    var selectedItem by remember { mutableStateOf<GlasmioCascadingMenuItem?>(null) }
    var selectedBounds by remember { mutableStateOf<Rect?>(null) }
    var childExpanded by remember { mutableStateOf(false) }
    val path = remember { mutableStateListOf<Pair<GlasmioCascadingMenuItem, Rect?>>() }
    val geometry = remember { Animatable(0f) }
    val appearance = remember { Animatable(0f) }
    val scroll = rememberScrollState()
    val close: ((() -> Unit)?) -> Unit = { action ->
        if (open) { pending = action; childExpanded = false; open = false }
    }
    val collapse = {
        if (path.isNotEmpty()) {
            val previous = path.removeAt(path.lastIndex)
            selectedItem = previous.first; selectedBounds = previous.second
        } else childExpanded = false
    }
    val dismiss = { if (childExpanded) collapse() else close(null) }
    LaunchedEffect(childExpanded) {
        coroutineScope {
            launch { geometry.animateTo(if (childExpanded) 1f else 0f,
                if (childExpanded) nativeSubmenuSpring(.85f, .40f) else nativeSubmenuSpring(1f, .40f)) }
            launch { appearance.animateTo(if (childExpanded) 1f else 0f,
                if (childExpanded) nativeSubmenuSpring(1f, .20f) else nativeSubmenuSpring(1f, .50f)) }
        }
        if (!childExpanded) { selectedItem = null; selectedBounds = null; path.clear() }
    }
    val headerHeight = if (headerContent != null) headerContentHeight else if (headerActions.isNotEmpty()) 76.dp + separatorHeight else 0.dp
    val height = 20.dp + headerHeight + items.fold(0.dp) { sum, item ->
        sum + nativeMenuItemHeight(itemHeight, item) + if (item.separatorBefore) separatorHeight else 0.dp
    }
    NativeMusicMenuWindow(open, { if (!it) dismiss() }, anchorBounds, menuAnchorState,
        Modifier, true, true, true, false, centerHorizontally, expandFromAnchor,
        forceBelowAnchor, morphFromAnchor, viewportBounds, height, title,
        onAlphaChanged = onTriggerAlphaChanged, parentProgress = { geometry.value }, onClosed = {
            val action = pending; pending = null
            onDismiss(); action?.invoke()
        }, anchor = { Spacer(Modifier.size(1.dp)) },
        overlay = { parent, safe, popupOrigin, menuAlpha ->
            val selected = selectedItem
            val density = LocalDensity.current
            val row = selectedBounds?.intersect(if (path.isEmpty()) parent.deflate(with(density) { 10.dp.toPx() }) else safe)
            if (selected != null && row != null && geometry.value > 0f) {
                if (row.isEmpty) {
                    LaunchedEffect(Unit) { childExpanded = false }
                } else {
                    val p = geometry.value
                    val reveal = appearance.value.coerceIn(0f, 1f)
                    val margin = with(density) { 12.dp.toPx() }
                    val inset = with(density) { 10.dp.toPx() }
                    val width = (parent.width + 2 * inset).coerceAtMost(safe.width.coerceAtLeast(1f))
                    val desired = with(density) { (20.dp + nativeMenuItemHeight(itemHeight, selected) + separatorHeight +
                        selected.children.fold(0.dp) { sum, item -> sum + nativeMenuItemHeight(itemHeight, item) +
                            if (item.separatorBefore) separatorHeight else 0.dp }).toPx() }
                    val targetHeight = desired.coerceAtMost((safe.height - 2 * margin).coerceAtLeast(1f))
                    val leftLimit = safe.left + minOf(margin, (safe.width - width).coerceAtLeast(0f) / 2)
                    val targetLeft = (row.left - inset).coerceIn(leftLimit, (safe.right - width - margin).coerceAtLeast(leftLimit))
                    val targetTop = (row.top - inset).coerceIn(safe.top + margin,
                        (safe.bottom - targetHeight - margin).coerceAtLeast(safe.top + margin))
                    val left = row.left + (targetLeft - row.left) * p
                    val top = row.top + (targetTop - row.top) * p
                    val animatedWidth = (row.width + (width - row.width) * p).coerceAtLeast(1f)
                    val animatedHeight = (row.height + (targetHeight - row.height) * p).coerceAtLeast(1f)
                    val layer = rememberNativeMenuDragSelectionLayer { null }
                    MusicNativeCard(Modifier.absoluteOffset { IntOffset((left - popupOrigin.x).roundToInt(), (top - popupOrigin.y).roundToInt()) }
                        .size(with(density) { animatedWidth.toDp() }, with(density) { animatedHeight.toDp() })
                        .graphicsLayer { alpha = menuAlpha() }) {
                        NativeMenuDragSelectionContent(layer) {
                            Column(Modifier.requiredSize(with(density) { width.toDp() }, with(density) { targetHeight.toDp() })
                                .then(layer?.modifier ?: Modifier).padding(10.dp).graphicsLayer { alpha = reveal }) {
                                NativeMusicMenuRow(selected, nativeMenuItemHeight(itemHeight, selected),
                                    enabled = childExpanded, onClick = collapse, useAccentIcons = useAccentIcons,
                                    trailingDescription = if (childExpanded) expandedDescription else collapsedDescription,
                                    expanded = true)
                                NativeMusicMenuSeparator(separatorHeight)
                                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                                    selected.children.forEach { item ->
                                        if (item.separatorBefore) NativeMusicMenuSeparator(separatorHeight)
                                        var bounds by remember(item) { mutableStateOf<Rect?>(null) }
                                        CompositionLocalProvider(LocalNativeMenuItemAutoNavigationDelayMillis provides
                                            if (item.children.isEmpty()) null else 500L) {
                                            NativeMusicMenuRow(item, nativeMenuItemHeight(itemHeight, item),
                                                modifier = Modifier.onGloballyPositioned { bounds = it.boundsInWindow().translate(popupOrigin) },
                                                enabled = childExpanded && p > .95f,
                                                useAccentIcons = useAccentIcons,
                                                trailingDescription = collapsedDescription,
                                                onClick = {
                                                    if (item.children.isEmpty()) close(item.onClick)
                                                    else { path.add(selected to selectedBounds); selectedItem = item; selectedBounds = bounds }
                                                })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }) { _ ->
        val interactive = selectedItem == null
        val layer = rememberNativeMenuDragSelectionLayer { null }
        NativeMenuDragSelectionContent(layer) {
            Column(Modifier.fillMaxSize().then(layer?.modifier ?: Modifier)
                .graphicsLayer { alpha = 1f - .5f * geometry.value.coerceIn(0f, 1f) }
                .then(if (!interactive) Modifier.semantics { hideFromAccessibility() } else Modifier)
                .verticalScroll(scroll, enabled = interactive && scroll.maxValue > 0)) {
                if (headerContent != null) {
                    Column(Modifier.heightIn(min = headerContentHeight)) {
                        headerContent { action -> if (interactive) close(action) }
                    }
                } else if (headerActions.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().height(76.dp)) {
                        headerActions.forEach { action ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                CouiIconButton({ close(action.onClick) }, enabled = action.enabled && interactive) {
                                    MusicNativeContentColor(if (action.destructive) musicErrorColor
                                        else if (useAccentIcons) musicAccentColor else musicContentColor) {
                                        if (action.icon != null) action.icon!!.invoke()
                                        else action.systemName?.let { SfIcon(it, null,
                                            tint = if (action.destructive) musicErrorColor else if (useAccentIcons) musicAccentColor else musicContentColor) }
                                    }
                                }
                                MusicText(action.title, style = MusicTypography.caption)
                            }
                        }
                    }
                    NativeMusicMenuSeparator(separatorHeight)
                }
                items.forEach { item ->
                    if (item.separatorBefore) NativeMusicMenuSeparator(separatorHeight)
                    var bounds by remember(item) { mutableStateOf<Rect?>(null) }
                    val origin = LocalNativeMenuPopupOrigin.current
                    CompositionLocalProvider(LocalNativeMenuItemAutoNavigationDelayMillis provides
                        if (item.children.isEmpty()) null else 500L) {
                        NativeMusicMenuRow(item, nativeMenuItemHeight(itemHeight, item),
                            Modifier.onGloballyPositioned { bounds = it.boundsInWindow().translate(origin) },
                            enabled = interactive, useAccentIcons = useAccentIcons,
                            trailingDescription = collapsedDescription, onClick = {
                                if (item.children.isEmpty()) close(item.onClick)
                                else { selectedItem = item; selectedBounds = bounds; childExpanded = true }
                            })
                    }
                }
            }
        }
    }
}


private val LocalCouiQueueAction = compositionLocalOf<((() -> Unit) -> Unit)?> { null }

@Composable
internal fun CouiQueueMenu(expanded: Boolean, onExpandedChange: (Boolean) -> Unit,
    itemCount: Int, modifier: Modifier = Modifier, keepAnchorVisible: Boolean = false,
    forceBelowAnchor: Boolean = false, fullScreen: Boolean = false,
    alignToAnchorStart: Boolean = false, expandFromAnchor: androidx.compose.ui.Alignment.Horizontal? = null,
    externalAnchorBounds: Rect? = null, menuAnchorState: GlasmioMenuAnchorState? = null,
    onClosed: (() -> Unit)? = null, anchorEnabled: Boolean = true,
    anchor: @Composable (() -> Unit) -> Unit,
    content: @Composable ColumnScope.(io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop, () -> Unit) -> Unit) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioMenu(expanded = expanded, onExpandedChange = onExpandedChange, itemCount = itemCount,
            modifier = modifier, keepAnchorVisible = keepAnchorVisible, forceBelowAnchor = forceBelowAnchor,
            fullScreen = fullScreen, alignToAnchorStart = alignToAnchorStart, expandFromAnchor = expandFromAnchor,
            externalAnchorBounds = externalAnchorBounds, menuAnchorState = menuAnchorState,
            onClosed = onClosed, anchorEnabled = anchorEnabled, anchor = anchor, content = content)
        return
    }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val childBackdrop = io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop()
    NativeMusicMenuWindow(expanded, onExpandedChange, externalAnchorBounds, menuAnchorState,
        modifier, keepAnchorVisible, anchorEnabled, fullScreen, alignToAnchorStart, false,
        expandFromAnchor, forceBelowAnchor, true, null, 20.dp + 44.dp * itemCount, "",
        onClosed = { val action = pending; pending = null; action?.invoke(); onClosed?.invoke() },
        anchor = anchor) { close ->
        val layer = rememberNativeMenuDragSelectionLayer { null }
        NativeMenuDragSelectionContent(layer) {
            CompositionLocalProvider(LocalCouiQueueAction provides { action -> if (pending == null) { pending = action; close() } }) {
                Column(Modifier.fillMaxWidth().then(layer?.modifier ?: Modifier).verticalScroll(rememberScrollState())) {
                    content(childBackdrop, close)
                }
            }
        }
    }
}

@Composable
internal fun CouiQueueMenuItem(title: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    systemName: String? = null, destructive: Boolean = false,
    backdrop: io.github.neoruaa.glasmio.glass.render.Backdrop = LocalGlassBackdrop.current,
    enabled: Boolean = true) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioMenuItem(title, onClick, modifier, systemName, destructive, backdrop, enabled)
        return
    }
    val defer = LocalCouiQueueAction.current
    NativeMusicMenuRow(GlasmioCascadingMenuItem(title, systemName, destructive, enabled = enabled),
        44.dp, modifier, onClick = { if (defer != null) defer(onClick) else onClick() })
}

private fun couiQueuePosition(bounds: Rect?, forceBelow: Boolean): PopupPositionProvider =
    object : PopupPositionProvider {
        private val delegate = ListPopupDefaults.DropdownPositionProvider
        override fun getMargins(): PaddingValues = delegate.getMargins()
        override fun calculatePosition(anchorBounds: IntRect, windowBounds: IntRect,
            layoutDirection: LayoutDirection, popupContentSize: IntSize, popupMargin: IntRect,
            alignment: PopupPositionProvider.Align): IntOffset {
            val anchor = bounds?.let { IntRect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt()) }
                ?: anchorBounds
            val result = delegate.calculatePosition(anchor, windowBounds, layoutDirection,
                popupContentSize, popupMargin, alignment)
            return if (forceBelow) result.copy(y = anchor.bottom.coerceAtMost(
                (windowBounds.bottom - popupContentSize.height - popupMargin.bottom).coerceAtLeast(windowBounds.top)))
                else result
        }
    }

@Composable
internal fun CouiQueuePopover(visible: Boolean, onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier, adaptToSheet: Boolean = false, title: String,
    anchor: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioPopover(visible = visible, onDismissRequest = onDismissRequest, modifier = modifier,
            adaptToSheet = adaptToSheet, title = title, anchor = anchor, content = content)
        return
    }
    val window = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val compact = with(density) { window.width.toDp() < 600.dp || window.height.toDp() < 480.dp }
    if (adaptToSheet && compact) {
        Box(modifier) { anchor() }
        MusicNativeSheet(visible, onDismissRequest, title) {
            Column(Modifier.fillMaxWidth().padding(16.dp).verticalScroll(rememberScrollState()), content = content)
        }
    } else {
        NativeMusicMenuWindow(visible, { if (!it) onDismissRequest() }, null, null, modifier,
            true, true, false, false, false, null, false, false, null, null, title,
            anchor = { anchor() }) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MusicText(title, style = MusicTypography.headline)
                content()
            }
        }
    }
}

private fun nativeSubmenuSpring(damping: Float, response: Float) = spring<Float>(
    dampingRatio = damping, stiffness = (2f * kotlin.math.PI.toFloat() / response).let { it * it },
    visibilityThreshold = .001f)
private fun nativeMenuItemHeight(base: Dp, item: GlasmioCascadingMenuItem) =
    base + if (item.subtitle != null || item.title.contains('\n')) 12.dp else 0.dp

@Composable
private fun NativeMusicMenuSeparator(height: Dp) {
    Box(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(.5.dp).background(musicSeparatorColor))
    }
}

@Composable
private fun NativeMusicMenuRow(item: GlasmioCascadingMenuItem, height: Dp, modifier: Modifier = Modifier,
    enabled: Boolean = true, useAccentIcons: Boolean = true, trailingDescription: String = "",
    expanded: Boolean = false, onClick: () -> Unit) {
    val active = enabled && item.enabled
    val shape = RoundedCornerShape(8.dp)
    val row = modifier.heightIn(min = height).fillMaxWidth()
        .nativeMenuDragTarget(active, onClick, shape) { 0f }
        .then(if (item.children.isNotEmpty()) Modifier.semantics {
            stateDescription = trailingDescription
        } else Modifier)
    val leading: (@Composable () -> Unit)? = if (item.icon != null || item.systemName != null) ({
        MusicNativeContentColor(
            if (item.destructive) musicErrorColor else if (useAccentIcons) musicAccentColor else musicContentColor) {
            if (item.icon != null) item.icon!!.invoke() else item.systemName?.let { SfIcon(it, null,
                tint = if (item.destructive) musicErrorColor else if (useAccentIcons) musicAccentColor else musicContentColor) }
        }
    }) else null
    val end: @Composable RowScope.() -> Unit = {
        if (item.children.isNotEmpty() || expanded) SfIcon(if (expanded) "chevron.down" else "chevron.right",
            trailingDescription.takeIf { it.isNotEmpty() }, size = 12.dp, tint = musicSecondaryColor)
    }
    val text: @Composable ColumnScope.() -> Unit = {
        MusicText(item.title, color = if (item.destructive) musicErrorColor else musicContentColor)
        item.subtitle?.let { MusicText(it, color = musicSecondaryColor, style = MusicTypography.caption) }
    }
    if (isCoui) io.github.suqi8.coui.kmp.basic.BasicComponent(modifier = row, startAction = leading,
        endActions = end, insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        onClick = onClick, enabled = active, content = text)
    else top.yukonga.miuix.kmp.basic.BasicComponent(modifier = row, startAction = leading,
        endActions = end, insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        onClick = onClick, enabled = active, content = text)
}

@Composable
private fun NativeMusicMenuWindow(expanded: Boolean, onExpandedChange: (Boolean) -> Unit,
    externalAnchor: Rect?, menuAnchorState: GlasmioMenuAnchorState?, modifier: Modifier,
    keepAnchorVisible: Boolean, anchorEnabled: Boolean, fullScreen: Boolean, alignStart: Boolean,
    centerHorizontally: Boolean, expandFromAnchor: Alignment.Horizontal?, forceBelow: Boolean,
    morphFromAnchor: Boolean, viewport: Rect?, preferredHeight: Dp?, title: String,
    onAlphaChanged: ((Float) -> Unit)? = null, onClosed: (() -> Unit)? = null,
    parentProgress: () -> Float = { 0f },
    anchor: @Composable (() -> Unit) -> Unit,
    overlay: @Composable BoxScope.(Rect, Rect, Offset, () -> Float) -> Unit = { _, _, _, _ -> },
    content: @Composable ColumnScope.(() -> Unit) -> Unit) {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val window = LocalWindowInfo.current.containerSize
    val view = LocalView.current
    val safeInsets = WindowInsets.safeDrawing
    val safe = with(density) {
        val screen = Rect(safeInsets.getLeft(this, direction).toFloat(), safeInsets.getTop(this).toFloat(),
            (window.width - safeInsets.getRight(this, direction)).coerceAtLeast(1).toFloat(),
            (window.height - safeInsets.getBottom(this)).coerceAtLeast(1).toFloat())
        viewport?.intersect(screen)?.takeUnless { it.isEmpty } ?: screen
    }
    val margin = with(density) { 12.dp.toPx() }
    val width = with(density) { 296.dp.toPx() }.coerceAtMost((safe.width - margin * 2).coerceAtLeast(1f))
    val localAnchor = remember { GlasmioMenuAnchorState() }
    val sourceAnchor = menuAnchorState ?: localAnchor
    val ownsLocalAnchor = menuAnchorState == null && externalAnchor == null
    var measured by remember { mutableStateOf<Rect?>(null) }
    var contentHeight by remember { mutableIntStateOf(0) }
    var popupOrigin by remember { mutableStateOf(Offset.Zero) }
    var popupAlive by remember { mutableStateOf(false) }
    var transitionStarted by remember { mutableStateOf(false) }
    var initialized by remember { mutableStateOf(false) }
    val alpha = remember { Animatable(0f) }
    val motion = remember { LiquidMenuMorphMotion() }
    val latestClosed by rememberUpdatedState(onClosed)
    val latestAlpha by rememberUpdatedState(onAlphaChanged)
    val latestChange by rememberUpdatedState(onExpandedChange)
    val source = externalAnchor ?: sourceAnchor.liveBounds ?: measured
    val height = (preferredHeight?.let { with(density) { it.toPx() } } ?: contentHeight.toFloat().coerceAtLeast(1f))
        .coerceIn(1f, (safe.height - 2 * margin).coerceAtLeast(1f))
    val minimumX = safe.left + minOf(margin, (safe.width - width).coerceAtLeast(0f) / 2)
    val maximumX = (safe.right - width - margin).coerceAtLeast(minimumX)
    val minimumY = safe.top + minOf(margin, (safe.height - height).coerceAtLeast(0f) / 2)
    val maximumY = (safe.bottom - height - margin).coerceAtLeast(minimumY)
    var opensAbove by remember(expanded) { mutableStateOf<Boolean?>(null) }
    val sourceRect = source ?: Rect(safe.center, androidx.compose.ui.geometry.Size(1f, 1f))
    val above = !forceBelow && (opensAbove ?: (safe.bottom - sourceRect.bottom < height &&
        sourceRect.top - safe.top > safe.bottom - sourceRect.bottom))
    SideEffect { if (expanded && opensAbove == null) opensAbove = above }
    val x = when {
        centerHorizontally -> safe.center.x - width / 2
        alignStart -> if (direction == LayoutDirection.Ltr) sourceRect.left else sourceRect.right - width
        else -> sourceRect.right - width
    }.coerceIn(minimumX, maximumX)
    val y = (if (forceBelow) sourceRect.bottom else if (above) sourceRect.bottom - height else sourceRect.top)
        .coerceIn(minimumY, maximumY)
    val target = Rect(x, y, x + width, y + height)
    val latestTarget by rememberUpdatedState(target)
    val latestSource by rememberUpdatedState(sourceRect)
    val corner = if (isCoui) io.github.suqi8.coui.kmp.basic.CardDefaults.CornerRadius
        else top.yukonga.miuix.kmp.basic.CardDefaults.CornerRadius
    val cornerPx = with(density) { corner.toPx() }
    val close = { latestChange(false) }
    val open = { if (anchorEnabled && !expanded) latestChange(true) }
    Box(modifier.onGloballyPositioned {
        measured = it.boundsInWindow()
        localAnchor.bind(null, it.boundsInWindow())
    }.then(if (ownsLocalAnchor && anchorEnabled) {
        Modifier.glasmioMenuGesture(sourceAnchor, onOpenMenu = open)
    } else Modifier).alpha(if (keepAnchorVisible || !popupAlive) 1f else 1f - alpha.value)) {
        anchor { if (anchorEnabled) latestChange(true) }
    }
    LaunchedEffect(expanded) {
        if (expanded) {
            popupAlive = true; transitionStarted = true
            snapshotFlow { preferredHeight != null || contentHeight > 0 }.first { it }
            if (!initialized) {
                if (!keepAnchorVisible) sourceAnchor.acquire()
                val from = if (morphFromAnchor) latestSource else latestTarget
                motion.initialize(from, latestTarget, cornerPx, density.density, latestSource)
                initialized = true
            }
            motion.updateTarget(latestTarget, cornerPx)
            coroutineScope {
                launch { motion.animateTo(true) }
                launch { alpha.animateTo(1f) }
            }
        } else if (popupAlive) {
            if (initialized) {
                motion.updateSource(if (morphFromAnchor) latestSource else latestTarget)
                coroutineScope {
                    launch { motion.animateTo(false) }
                    launch { alpha.animateTo(0f) }
                }
            }
            sourceAnchor.release(); initialized = false; popupAlive = false
            if (transitionStarted) { transitionStarted = false; latestClosed?.invoke() }
        }
    }
    LaunchedEffect(target) {
        if (expanded && initialized) { motion.animateToTarget(target, cornerPx) }
    }
    LaunchedEffect(source) { if (initialized && morphFromAnchor) motion.updateSource(latestSource) }
    LaunchedEffect(alpha) { snapshotFlow { alpha.value }.collect { latestAlpha?.invoke(it) } }
    DisposableEffect(sourceAnchor) { onDispose { sourceAnchor.release() } }
    if (!popupAlive) return
    val provider = remember { object : androidx.compose.ui.window.PopupPositionProvider {
        override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize,
            layoutDirection: LayoutDirection, popupContentSize: IntSize) = IntOffset.Zero
    } }
    androidx.compose.ui.window.Popup(popupPositionProvider = provider,
        onDismissRequest = close, properties = androidx.compose.ui.window.PopupProperties(
            focusable = expanded, clippingEnabled = !fullScreen, dismissOnBackPress = true,
            dismissOnClickOutside = true)) {
        ProvideNativeMenuDragTargets(sourceAnchor.dragSelection, isReady = { expanded && alpha.value > .95f }) {
            val panelMotion = LocalNativeMenuPanelMotion.current
            CompositionLocalProvider(LocalNativeMenuPopupOrigin provides popupOrigin) {
            Box(Modifier.fillMaxSize().onGloballyPositioned { coordinates ->
                val location = IntArray(2); view.getLocationOnScreen(location)
                popupOrigin = coordinates.localToScreen(Offset.Zero) - Offset(location[0].toFloat(), location[1].toFloat())
            }) {
                Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = close))
                val frame = motion.frame
                val bounds = if (initialized) frame.bounds else target
                val nativeBounds = bounds.translate(-popupOrigin)
                val pivot = when (expandFromAnchor) { Alignment.Start -> if (direction == LayoutDirection.Ltr) 0f else 1f
                    Alignment.End -> if (direction == LayoutDirection.Ltr) 1f else 0f
                    else -> .5f }
                MusicNativeCard(Modifier.absoluteOffset { IntOffset(nativeBounds.left.roundToInt(), nativeBounds.top.roundToInt()) }
                    .size(with(density) { nativeBounds.width.coerceAtLeast(1f).toDp() },
                        with(density) { nativeBounds.height.coerceAtLeast(1f).toDp() })
                    .graphicsLayer { this.alpha = alpha.value; scaleX = 1f - .03f * parentProgress(); scaleY = scaleX; transformOrigin = TransformOrigin(pivot, if (above) 1f else 0f) }
                    .clipToBounds().then(if (panelMotion != null) Modifier.nativeMenuPanelDrag(panelMotion) else Modifier)
                    .clickable(interactionSource = null, indication = null) { }, cornerRadius = corner) {
                    Column(Modifier.requiredWidth(with(density) { width.toDp() })
                        .then(if (preferredHeight != null) Modifier.requiredHeight(with(density) { height.toDp() }) else Modifier.wrapContentHeight(unbounded = true).heightIn(max = with(density) { (safe.height - 2 * margin).coerceAtLeast(1f).toDp() }))
                        .onSizeChanged { contentHeight = it.height }
                        .graphicsLayer { this.alpha = if (initialized) frame.contentProgress else 0f }
                        .padding(10.dp).semantics { if (title.isNotEmpty()) paneTitle = title }) {
                        content(close)
                    }
                }
                overlay(target, safe, popupOrigin) { alpha.value }
            }
            }
        }
    }
}

private class NativeMenuPanelMotion(val drag: GlasmioMenuDragSelection)
private val LocalNativeMenuPopupOrigin = staticCompositionLocalOf { Offset.Zero }
private val LocalNativeMenuDragTargets = staticCompositionLocalOf<NativeMenuDragTargets?> { null }
private val LocalNativeMenuDragSurface = staticCompositionLocalOf<NativeMenuDragSelectionLayer?> { null }
private val LocalNativeMenuPanelMotion = staticCompositionLocalOf<NativeMenuPanelMotion?> { null }
private val LocalNativeMenuItemAutoNavigationDelayMillis = compositionLocalOf<Long?> { null }
private val LocalNativeMenuItemDragSelectionEnabled = compositionLocalOf { true }

@Composable
private fun menuSelectionColor(): Color =
    musicAccentColor.copy(alpha = .12f)

private val MenuSelectionGeometryStiffness = (2f * PI.toFloat() / 0.12f).let { it * it }
private val MenuSelectionFadeStiffness = (2f * PI.toFloat() / 0.30f).let { it * it }

private val SelectionBoundsSpring = spring<Rect>(
    dampingRatio = 1f,
    stiffness = MenuSelectionGeometryStiffness,
    visibilityThreshold = Rect(0.25f, 0.25f, 0.25f, 0.25f),
)
private val SelectionRadiusSpring = spring<Float>(
    dampingRatio = 1f,
    stiffness = MenuSelectionGeometryStiffness,
    visibilityThreshold = 0.25f,
)
private val SelectionFadeSpring = spring<Float>(
    dampingRatio = 1f,
    stiffness = MenuSelectionFadeStiffness,
    visibilityThreshold = 0.001f,
)

private class NativeMenuDragTargets(
    private val drag: GlasmioMenuDragSelection,
    private val dwellMovementThreshold: Float,
    private val isReady: () -> Boolean,
) {
    private data class Dwell(val row: NativeMenuDragRow, val position: Offset)

    val rows = mutableStateListOf<NativeMenuDragRow>()
    var layoutRevision by mutableIntStateOf(0)
        private set
    val hovered = derivedStateOf {
        drag.position?.let { position ->
            // Coordinates remain live. Observe layout changes only during an active drag.
            layoutRevision
            hitTest(position)
        }
    }
    val highlight = NativeMenuDragHighlight()
    private var dwell by mutableStateOf<Dwell?>(null)

    fun onLayoutChanged() {
        if (Snapshot.withoutReadObservation { drag.position != null }) layoutRevision++
    }

    fun releaseAt(position: Offset) {
        val row = hitTest(position)
        clearDwell()
        row?.select?.invoke()
    }

    fun navigate(row: NativeMenuDragRow) {
        val point = drag.position ?: return
        if (hitTest(point) !== row) return
        // The next list can appear under a stationary finger. Require fresh movement
        // before allowing its rows to replace or commit the action just opened.
        dwell = Dwell(row, point)
        row.select()
    }

    fun clearDwell() {
        dwell = null
    }

    private fun hitTest(position: Offset): NativeMenuDragRow? {
        if (!isReady() || !position.isFinite) return null
        val completed = dwell
        if (completed != null && (position - completed.position).getDistance() <= dwellMovementThreshold) return null
        // Register only enabled actions. The topmost submenu is composed above the parent.
        return rows.asReversed().firstOrNull { it.contains(position) }?.takeUnless { it === completed?.row }
    }
}

private class NativeMenuDragSelectionLayer(
    onLayoutChanged: () -> Unit,
    val logicalOrigin: () -> Offset?,
    drawModifier: (NativeMenuDragSelectionLayer) -> Modifier,
) {
    var coordinates: LayoutCoordinates? = null
        private set

    val modifier = Modifier.onGloballyPositioned {
        coordinates = it
        onLayoutChanged()
    }.then(drawModifier(this))
}

private data class NativeMenuDragGeometry(
    val owner: NativeMenuDragSelectionLayer,
    val bounds: Rect,
    val clipping: Rect?,
    val radius: Float,
)

private class NativeMenuDragRow(
    val owner: NativeMenuDragSelectionLayer,
    val select: () -> Unit,
    val navigationDelayMillis: () -> Long?,
    val cornerRadius: (Size) -> Float,
) {
    var coordinates: LayoutCoordinates? = null

    fun contains(position: Offset): Boolean {
        val layout = coordinates?.takeIf { it.isAttached } ?: return false
        val origin = owner.logicalOrigin()
        val container = owner.coordinates?.takeIf { it.isAttached }
        if (origin != null && container != null) {
            // The list's model geometry drives scrubbing even while its surface flexes.
            return container.localBoundingBoxOf(layout, clipBounds = true).contains(position - origin)
        }
        val local = layout.screenToLocal(position)
        if (local.x < 0f || local.y < 0f ||
            local.x >= layout.size.width || local.y >= layout.size.height
        ) return false
        // The row can remain measured outside a menu's scroll viewport.
        return local.isFinite && layout.boundsInWindow().contains(layout.localToWindow(local))
    }

    fun geometry(): NativeMenuDragGeometry? {
        val container = owner.coordinates?.takeIf { it.isAttached } ?: return null
        val row = coordinates?.takeIf { it.isAttached } ?: return null
        val bounds = container.localBoundingBoxOf(row, clipBounds = false)
        val visible = container.localBoundingBoxOf(row, clipBounds = true)
        if (bounds.isEmpty || visible.isEmpty || !bounds.topLeft.isFinite || !bounds.bottomRight.isFinite) return null
        val clip = if (visible != bounds) {
            // Clip at the list viewport's edge, not to the current row on all four sides.
            Rect(
                if (visible.left > bounds.left) visible.left else 0f,
                if (visible.top > bounds.top) visible.top else 0f,
                if (visible.right < bounds.right) visible.right else container.size.width.toFloat(),
                if (visible.bottom < bounds.bottom) visible.bottom else container.size.height.toFloat(),
            )
        } else null
        return NativeMenuDragGeometry(owner, bounds, clip, cornerRadius(bounds.size))
    }
}

private class NativeMenuDragHighlight {
    var owner: NativeMenuDragSelectionLayer? by mutableStateOf(null)
        private set
    var clipping: Rect? by mutableStateOf(null)
        private set
    val bounds = Animatable(Rect.Zero, Rect.VectorConverter)
    val radius = Animatable(0f)
    val alpha = Animatable(0f)

    suspend fun retarget(geometry: NativeMenuDragGeometry?, scope: CoroutineScope) {
        if (geometry == null) {
            if (alpha.targetValue != 0f) scope.launch(start = CoroutineStart.UNDISPATCHED) {
                alpha.animateTo(0f, SelectionFadeSpring)
                owner = null
            }
            return
        }
        // A menu has one selection view. Reposition it immediately when the owning
        // list changes, then animate its next move within that list.
        if (owner !== geometry.owner || (alpha.value < 0.05f && alpha.targetValue == 0f)) {
            alpha.snapTo(0f)
            bounds.snapTo(geometry.bounds)
            radius.snapTo(geometry.radius)
            owner = geometry.owner
        }
        clipping = geometry.clipping
        // Animatable takes the running velocity before it cancels the previous target.
        if (bounds.targetValue != geometry.bounds) scope.launch(start = CoroutineStart.UNDISPATCHED) {
            bounds.animateTo(geometry.bounds, SelectionBoundsSpring)
        }
        if (radius.targetValue != geometry.radius) scope.launch(start = CoroutineStart.UNDISPATCHED) {
            radius.animateTo(geometry.radius, SelectionRadiusSpring)
        }
        scope.updateAlpha(1f)
    }

    private fun CoroutineScope.updateAlpha(target: Float) {
        if (alpha.targetValue != target) launch(start = CoroutineStart.UNDISPATCHED) {
            alpha.animateTo(target, SelectionFadeSpring)
        }
    }
}

@Composable
private fun ProvideNativeMenuDragTargets(
    drag: GlasmioMenuDragSelection,
    isReady: () -> Boolean,
    content: @Composable () -> Unit,
) {
    val latestReady = rememberUpdatedState(isReady)
    val dwellMovementThreshold = with(LocalDensity.current) { 4.dp.toPx() }
    val panelMotion = remember(drag) { NativeMenuPanelMotion(drag) }
    val targets = remember(drag, dwellMovementThreshold) {
        NativeMenuDragTargets(drag, dwellMovementThreshold) { latestReady.value() }
    }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(targets, haptics) {
        snapshotFlow { (drag.position != null) to targets.hovered.value }.collectLatest { (dragging, row) ->
            if (!dragging) targets.clearDwell()
            if (row != null) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                snapshotFlow(row.navigationDelayMillis).collectLatest { timeout ->
                    if (timeout != null) {
                        delay(timeout)
                        targets.navigate(row)
                    }
                }
            }
        }
    }
    LaunchedEffect(targets) {
        snapshotFlow {
            targets.hovered.value?.let { row ->
                targets.layoutRevision
                row.geometry()
            }
        }.collect { geometry ->
            targets.highlight.retarget(geometry, this)
        }
    }
    DisposableEffect(drag, targets) {
        val release = targets::releaseAt
        drag.onRelease = release
        onDispose {
            if (drag.onRelease === release) drag.onRelease = null
        }
    }
    CompositionLocalProvider(
        LocalNativeMenuDragTargets provides targets,
        LocalNativeMenuPanelMotion provides panelMotion,
        content = content,
    )
}

@Composable
private fun rememberNativeMenuDragSelectionLayer(logicalOrigin: () -> Offset?): NativeMenuDragSelectionLayer? {
    val targets = LocalNativeMenuDragTargets.current ?: return null
    val color = rememberUpdatedState(menuSelectionColor())
    val latestOrigin = rememberUpdatedState(logicalOrigin)
    return remember(targets) {
        val highlight = targets.highlight
        NativeMenuDragSelectionLayer(targets::onLayoutChanged, { latestOrigin.value() }) { layer ->
            val outlineGeometry = derivedStateOf {
                if (highlight.owner === layer) highlight.bounds.value.size to highlight.radius.value else null
            }
            Modifier.drawWithCache {
                val outline = outlineGeometry.value?.let { (size, radius) ->
                    if (size.isEmpty()) null
                    else RoundedCornerShape(CornerSize(radius.coerceIn(0f, size.minDimension / 2f)))
                        .createOutline(size, layoutDirection, this)
                }
                onDrawBehind {
                    if (outline == null || highlight.owner !== layer) return@onDrawBehind
                    val tint = color.value
                    val alpha = highlight.alpha.value * tint.alpha
                    if (alpha <= 0f) return@onDrawBehind
                    val offset = highlight.bounds.value.topLeft
                    val clip = highlight.clipping ?: Rect(Offset.Zero, size)
                    clipRect(clip.left, clip.top, clip.right, clip.bottom) {
                        translate(offset.x, offset.y) { drawOutline(outline, tint.copy(alpha = alpha)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun NativeMenuDragSelectionContent(layer: NativeMenuDragSelectionLayer?, content: @Composable () -> Unit) {
    if (layer == null) content()
    else CompositionLocalProvider(LocalNativeMenuDragSurface provides layer, content = content)
}

@Composable
private fun Modifier.nativeMenuPanelDrag(motion: NativeMenuPanelMotion): Modifier {
    val drag = motion.drag
    val coordinates = remember { NativeMenuPanelDragCoordinates() }
    return onGloballyPositioned { coordinates.layout = it }.pointerInput(drag) {
        val hysteresis = 10.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.type != PointerType.Touch && down.type != PointerType.Stylus) return@awaitEachGesture
            val origin = coordinates.screenPosition(down.position) ?: return@awaitEachGesture
            val token = Any()
            if (!drag.acquire(token, origin)) return@awaitEachGesture
            var tracking = false
            try {
                while (true) {
                    // Let an overflowing list win before starting action scrubbing.
                    val changes = awaitPointerEvent(
                        if (tracking) PointerEventPass.Initial else PointerEventPass.Final,
                    ).changes
                    val pointer = changes.firstOrNull { it.id == down.id } ?: break
                    if (changes.any { it.id != down.id && it.pressed }) break
                    val point = coordinates.screenPosition(pointer.position) ?: break
                    if (!pointer.pressed) {
                        if (tracking && !pointer.isConsumed) {
                            pointer.consume()
                            drag.finish(token, point)
                        }
                        break
                    }
                    if (pointer.previousPressed && pointer.isConsumed) break
                    if (tracking || (point - origin).getDistance() > hysteresis) {
                        pointer.consume()
                        tracking = true
                        drag.move(token, point)
                    }
                }
            } finally {
                drag.finish(token)
            }
        }
    }
}

private class NativeMenuPanelDragCoordinates {
    var layout: LayoutCoordinates? = null

    fun screenPosition(offset: Offset): Offset? =
        layout?.takeIf { it.isAttached }?.localToScreen(offset)?.takeIf { it.isFinite }
}

@Composable
private fun Modifier.nativeMenuDragTarget(
    enabled: Boolean,
    onClick: () -> Unit,
    shape: Shape,
    pressProgress: () -> Float,
): Modifier {
    val targets = LocalNativeMenuDragTargets.current
    val surface = LocalNativeMenuDragSurface.current
    val positioned = if (targets != null && surface != null && enabled && LocalNativeMenuItemDragSelectionEnabled.current) {
        val latestClick = rememberUpdatedState(onClick)
        val latestDelay = rememberUpdatedState(LocalNativeMenuItemAutoNavigationDelayMillis.current)
        val density = LocalDensity.current
        val target = remember(targets, surface, shape, density) {
            NativeMenuDragRow(surface, { latestClick.value() }, { latestDelay.value }) { size ->
                shape.selectionRadius(size, density)
            }
        }
        DisposableEffect(targets, target) {
            targets.rows.add(target)
            onDispose { targets.rows.remove(target) }
        }
        onGloballyPositioned {
            target.coordinates = it
            targets.onLayoutChanged()
        }
    } else this
    val color = menuSelectionColor()
    return positioned.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        onDrawBehind {
            val progress = pressProgress()
            if (progress > 0f) drawOutline(outline, color.copy(alpha = color.alpha * progress))
        }
    }
}

private fun Shape.selectionRadius(size: Size, density: Density): Float = when (this) {
    is CornerBasedShape -> topStart.toPx(size, density).coerceIn(0f, size.minDimension / 2f)
    else -> 0f
}
