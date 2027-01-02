package io.github.neoruaa.glasmio.scaffold

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FloatAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.graphics.TransformOrigin
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.LocalGlassAppearance
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop
import io.github.neoruaa.glasmio.glass.trackBackdropPosition
import io.github.neoruaa.glasmio.glass.rememberRasterizedBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberSidebarBackgroundExtensionBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioSidebar
import io.github.neoruaa.glasmio.ui.GlasmioSidebarMorphSurface
import io.github.neoruaa.glasmio.ui.GlasmioToolbarDefaults
import io.github.neoruaa.glasmio.ui.LocalGlasmioSidebarPressReset
import kotlin.math.roundToInt
import kotlin.math.exp
import kotlin.math.abs
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first

/** UIKit's 500 ms critical spring, including its velocity-dependent duration conversion. */
internal object IosSidebarSpring : FloatAnimationSpec {
    private const val Duration = .5
    private const val DurationNanos = 500_000_000L
    private const val RestingOmega = 18.46682744880656

    private fun omega(start: Float, end: Float, velocity: Float): Double {
        if (velocity == 0f || start == end) return RestingOmega
        val normalized = velocity.toDouble() / (end - start)
        // UIViewSpringAnimationState's two Newton attempts use expf and epsilon .001.
        for (attempt in 0..1) {
            val initial = if (attempt == 0) 5.0 else 1.0
            val count = if (attempt == 0) 12 else 20
            var w = initial / Duration
            repeat(count) { index ->
                val value = (1.0 + (w - normalized) * Duration) * exp((-w * Duration).toFloat()).toDouble() - .001
                val derivative = Duration * Duration * (normalized - w) / exp((w * Duration).toFloat()).toDouble()
                val updated = w - value / derivative
                if (!updated.isFinite() || updated <= 0.0) return@repeat
                if (index >= 2 && abs(updated - w) <= .001) return updated
                w = updated
            }
        }
        return RestingOmega
    }

    override fun getDurationNanos(initialValue: Float, targetValue: Float, initialVelocity: Float): Long =
        if (initialValue == targetValue && initialVelocity == 0f) 0L else DurationNanos

    override fun getValueFromNanos(playTimeNanos: Long, initialValue: Float, targetValue: Float, initialVelocity: Float): Float {
        if (playTimeNanos <= 0) return initialValue
        if (playTimeNanos >= DurationNanos) return targetValue
        val t = playTimeNanos / 1e9
        val w = omega(initialValue, targetValue, initialVelocity)
        val x = initialValue.toDouble() - targetValue
        return (targetValue + (x + (initialVelocity + w * x) * t) * exp(-w * t)).toFloat()
    }

    override fun getVelocityFromNanos(playTimeNanos: Long, initialValue: Float, targetValue: Float, initialVelocity: Float): Float {
        if (playTimeNanos <= 0) return initialVelocity
        if (playTimeNanos >= DurationNanos) return 0f
        val t = playTimeNanos / 1e9
        val w = omega(initialValue, targetValue, initialVelocity)
        val x = initialValue.toDouble() - targetValue
        return ((initialVelocity - w * (initialVelocity + w * x) * t) * exp(-w * t)).toFloat()
    }
}

// Animatable clears velocity on coroutine cancellation; keep the last rail frame for retargeting.
internal class SidebarAnimationVelocity { var value = 0f }

internal fun sidebarOccupiedWidth(expandedWidth: Int, compactWidth: Int = 0, progress: Float): Int {
    val expanded = expandedWidth.coerceAtLeast(0)
    val compact = compactWidth.coerceIn(0, expanded)
    return (compact + (expanded - compact) * progress.coerceIn(0f, 1f)).roundToInt()
}
internal fun splitContentScaleX(paneWidth: Int, viewportWidth: Int, progress: Float): Float {
    val fraction = if (viewportWidth <= 0) return 1f else (paneWidth.toFloat() / viewportWidth).coerceIn(0f, 1f)
    return 1f - progress.coerceIn(0f, 1f) * fraction
}

internal fun splitContentTranslationX(paneWidth: Int, progress: Float, directionSign: Float): Float =
    paneWidth.coerceAtLeast(0) * progress.coerceIn(0f, 1f) * directionSign

internal fun useNativeSplitLayerTransition(requested: Boolean, compactSidebarMode: Boolean): Boolean =
    requested && !compactSidebarMode

internal class CompactSidebarConsumedInsets(
    expandedWidth: Int,
    compactWidth: Int,
    enabled: Boolean,
    splitView: Boolean = false,
    private val progress: () -> Float,
) : WindowInsets {
    private var expandedWidth by mutableIntStateOf(expandedWidth)
    private var compactWidth by mutableIntStateOf(compactWidth)
    private var enabled by mutableStateOf(enabled)
    private var splitView by mutableStateOf(splitView)

    fun update(expandedWidth: Int, compactWidth: Int, enabled: Boolean, splitView: Boolean = this.splitView) {
        this.expandedWidth = expandedWidth
        this.compactWidth = compactWidth
        this.enabled = enabled
        this.splitView = splitView
    }

    private fun occupied() = when {
        !enabled -> 0
        splitView -> 0
        else -> sidebarOccupiedWidth(expandedWidth, compactWidth, progress())
    }

    override fun getLeft(density: Density, layoutDirection: LayoutDirection) = if (layoutDirection == LayoutDirection.Ltr) occupied() else 0
    override fun getRight(density: Density, layoutDirection: LayoutDirection) = if (layoutDirection == LayoutDirection.Rtl) occupied() else 0
    override fun getTop(density: Density) = 0
    override fun getBottom(density: Density) = 0
}

enum class GlasmioNavigationLayout { BottomBar, TopTabs }
enum class GlasmioSidebarTransition { Automatic, SplitView }

internal const val GlasmioRegularWidthBreakpointDp = 600

/** Regular-width policy using available window width, including portrait foldables and split windows. */
internal fun isGlasmioRegularWidth(widthDp: Int): Boolean = widthDp >= GlasmioRegularWidthBreakpointDp

internal fun glasmioNavigationLayout(widthDp: Int): GlasmioNavigationLayout =
    if (isGlasmioRegularWidth(widthDp)) GlasmioNavigationLayout.TopTabs
    else GlasmioNavigationLayout.BottomBar

internal fun adaptiveSidebarIsOpen(
    layout: GlasmioNavigationLayout,
    sidebarEnabled: Boolean,
    sidebarExpanded: Boolean,
    sidebarPinned: Boolean,
): Boolean = layout == GlasmioNavigationLayout.TopTabs && sidebarEnabled &&
    (sidebarPinned || sidebarExpanded)

/** Regular-width windows can use the side column in portrait or landscape. */
@Composable
fun glasmioNavigationLayout(): GlasmioNavigationLayout {
    val window = LocalConfiguration.current
    return glasmioNavigationLayout(window.screenWidthDp)
}

@Stable
class GlasmioAdaptiveNavigationState internal constructor(expanded: Boolean) {
    var sidebarExpanded by mutableStateOf(expanded)
    val tabBarBounds = mutableStateOf<Rect?>(null)
    fun toggleSidebar() { sidebarExpanded = !sidebarExpanded }
}

@Composable
fun rememberGlasmioAdaptiveNavigationState(initiallyExpanded: Boolean = false): GlasmioAdaptiveNavigationState =
    rememberSaveable(saver = Saver(
        save = { it.sidebarExpanded },
        restore = { GlasmioAdaptiveNavigationState(it) },
    )) { GlasmioAdaptiveNavigationState(initiallyExpanded) }

val LocalGlasmioNavigationLayout = staticCompositionLocalOf { GlasmioNavigationLayout.BottomBar }
val LocalGlasmioTabBarBounds = staticCompositionLocalOf<State<Rect?>> { mutableStateOf(null) }
val LocalGlasmioSidebarInsets = staticCompositionLocalOf<WindowInsets> { WindowInsets(0, 0, 0, 0) }
val LocalGlasmioSidebarExpanded = compositionLocalOf { false }
val LocalGlasmioSidebarTransitioning = compositionLocalOf { false }
val LocalGlasmioSidebarProgress = staticCompositionLocalOf<() -> Float> { { 0f } }

internal const val NativeSplitSidebarDurationMillis = 180
private val NativeSplitSidebarAnimation: AnimationSpec<Float> = tween(
    durationMillis = NativeSplitSidebarDurationMillis,
    easing = FastOutSlowInEasing,
)

/** Foreground-only safe area. Page backgrounds deliberately remain outside this modifier. */
@Composable
fun Modifier.glasmioAdaptiveContent(): Modifier = windowInsetsPadding(LocalGlasmioSidebarInsets.current)

object GlasmioAdaptiveNavigationDefaults {
    /** UIKit's preferred wide-column width. The default scaffold resolves its actual width per window. */
    val SidebarWidth = 320.dp
    val SidebarMinWidth = 280.dp
    val SidebarMaxWidth = 400.dp
    val NarrowSidebarMaxWidth = 320.dp
    val SearchTopPadding = 65.dp
    val TopBarHeight = GlasmioToolbarDefaults.Height
}

internal fun adaptiveSidebarWidth(
    widthDp: Float,
    heightDp: Float,
): Dp {
    val isNarrowWindow = widthDp < heightDp
    val maximum = if (isNarrowWindow) {
        GlasmioAdaptiveNavigationDefaults.NarrowSidebarMaxWidth.value
    } else {
        GlasmioAdaptiveNavigationDefaults.SidebarMaxWidth.value
    }
    // UIKit keeps a 280 pt floor and grows the preferred 320 pt column toward
    // its 400 pt wide-window maximum as the available window grows.
    return (widthDp * .3125f).coerceIn(
        GlasmioAdaptiveNavigationDefaults.SidebarMinWidth.value,
        maximum,
    ).dp
}

/**
 * Owns only the regular-width split. Navigation entries remain mounted when its primary column
 * changes width, and the saved sidebar preference survives rotations without entering the back stack.
 * [content] contains the existing navigation scaffold, floating search and application overlays.
 * [overlay] covers both columns without changing their presentation or foreground insets.
 * A non-null [compactSidebar] keeps a start-aligned rail when a TopTabs sidebar is collapsed.
 * [continuousSidebar] keeps one content tree mounted throughout that transition; its progress
 * callback can be read during drawing without recomposing the menu on every animation frame.
 */
@Composable
fun GlasmioAdaptiveNavigationScaffold(
    state: GlasmioAdaptiveNavigationState,
    sidebar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    layout: GlasmioNavigationLayout = glasmioNavigationLayout(),
    sidebarEnabled: Boolean = true,
    /** Keeps the regular-width navigation column visible without an expansion animation. */
    sidebarPinned: Boolean = false,
    sidebarWidth: Dp = Dp.Unspecified,
    sidebarTransition: GlasmioSidebarTransition = GlasmioSidebarTransition.Automatic,
    extendContentUnderSidebar: Boolean = false,
    contentBackdrop: LayerBackdrop? = null,
    sidebarSurfaceColor: Color? = null,
    compactSidebarWidth: Dp = 72.dp,
    compactSidebar: (@Composable () -> Unit)? = null,
    continuousSidebar: (@Composable (progress: () -> Float) -> Unit)? = null,
    dismissSidebarOnBack: Boolean = true,
    overlay: @Composable BoxScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val hasCompactSidebar = compactSidebar != null || continuousSidebar != null
    val compactSidebarMode = layout == GlasmioNavigationLayout.TopTabs && sidebarEnabled && hasCompactSidebar
    val pinned = layout == GlasmioNavigationLayout.TopTabs && sidebarEnabled && sidebarPinned
    val open = adaptiveSidebarIsOpen(layout, sidebarEnabled, state.sidebarExpanded, pinned)
    val progress = remember { Animatable(if (open) 1f else 0f) }
    val coordinator = remember(state) { AdaptiveSidebarCoordinator(open) { progress.value.coerceIn(0f, 1f) } }
    val native = coordinator.motion
    coordinator.requestedExpandedMorph = !compactSidebarMode && open &&
        (sidebarTransition == GlasmioSidebarTransition.Automatic || pinned)
    val morphAvailable = !compactSidebarMode && layout == GlasmioNavigationLayout.TopTabs &&
        !pinned && sidebarTransition == GlasmioSidebarTransition.Automatic && coordinator.tabHosts > 0
    val usesTabMorph = coordinator.usesTabMorph
    val compactVelocity = remember(hasCompactSidebar) { SidebarAnimationVelocity() }
    var splitSidebarPresented by remember { mutableStateOf(open) }
    val sidebarProgress = remember(progress, pinned) {
        { if (pinned) 1f else progress.value.coerceIn(0f, 1f) }
    }
    val usesNativeSplitTransition = useNativeSplitLayerTransition(
        requested = sidebarTransition == GlasmioSidebarTransition.SplitView,
        compactSidebarMode = compactSidebarMode,
    )
    LaunchedEffect(open, layout, sidebarEnabled, morphAvailable, compactSidebarMode, usesNativeSplitTransition, pinned) {
        if (usesNativeSplitTransition) {
            coordinator.beginSplitSidebarTransition()
        } else coordinator.settleSplitSidebarTransition()
        synchronizeSidebarPresentation(
            coordinator, progress, morphAvailable, open,
            layout == GlasmioNavigationLayout.TopTabs && sidebarEnabled,
            velocity = if (hasCompactSidebar) compactVelocity else null,
            pinned = pinned,
            splitView = usesNativeSplitTransition,
            onSplitViewSettled = {
                coordinator.settleSplitSidebarTransition()
                splitSidebarPresented = it
            },
        )
    }
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val direction = LocalLayoutDirection.current
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val availableWidthDp = if (viewport.width > 0) {
        with(density) { viewport.width.toDp().value }
    } else {
        configuration.screenWidthDp.toFloat()
    }
    val availableHeightDp = if (viewport.height > 0) {
        with(density) { viewport.height.toDp().value }
    } else {
        configuration.screenHeightDp.toFloat()
    }
    val resolvedSidebarWidth = if (sidebarWidth.isSpecified) sidebarWidth
    else adaptiveSidebarWidth(availableWidthDp, availableHeightDp)
    val panePixels = with(density) { resolvedSidebarWidth.roundToPx() }.coerceIn(0, viewport.width)
    val sideFrame = if (direction == LayoutDirection.Ltr) Rect(0f, 0f, panePixels.toFloat(), viewport.height.toFloat())
        else Rect((viewport.width - panePixels).toFloat(), 0f, viewport.width.toFloat(), viewport.height.toFloat())
    // The tab surface publishes its own 44-point capsule, not the taller toolbar
    // slot. Geometry updates preserve an active spring, so a late action layout
    // can correct the endpoint without restarting or completing the morph.
    val tabsFrame = coordinator.measuredTabsBounds
    LaunchedEffect(open, usesTabMorph, tabsFrame, sideFrame, layout, sidebarEnabled, density.density) {
        if (usesTabMorph && layout == GlasmioNavigationLayout.TopTabs && sidebarEnabled &&
            tabsFrame != null && sideFrame.width > 0f && sideFrame.height > 0f) {
            native.updateGeometry(tabsFrame, sideFrame, density.density)
            native.retarget(open)
        }
    }
    // Endpoint publication can occur on every layout pass. Keep clock ownership
    // separate so changing a target cannot cancel/restart its frame integration.
    LaunchedEffect(native.running) {
        if (!native.running) return@LaunchedEffect
        val scale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
        var previous = 0L
        while (native.running) withFrameNanos { now ->
            val dt = if (previous == 0L) 0f else (now - previous) / 1e9f / scale.coerceAtLeast(.01f)
            previous = now
            native.advance(dt, scale == 0f)
        }
    }
    val backdrop = contentBackdrop ?: rememberLayerBackdrop()
    val initialViewportWidth = with(density) { availableWidthDp.dp.roundToPx() }.coerceAtLeast(0)
    val initialPaneWidth = with(density) { resolvedSidebarWidth.roundToPx() }.coerceIn(0, initialViewportWidth)
    val initialCompactWidth = if (compactSidebarMode) with(density) {
        compactSidebarWidth.roundToPx().coerceIn(0, initialPaneWidth)
    } else 0
    val initialOverlay = !compactSidebarMode && initialViewportWidth - initialPaneWidth < with(density) { 320.dp.roundToPx() }
    val insetsEnabled = layout == GlasmioNavigationLayout.TopTabs && sidebarEnabled && !initialOverlay
    // Zero compact width restores top-tabs/sidebar switching with a valid first-frame safe area.
    val consumed = remember(progress, coordinator) {
        CompactSidebarConsumedInsets(
            initialPaneWidth,
            initialCompactWidth,
            insetsEnabled,
            splitView = usesNativeSplitTransition,
        ) {
            if (coordinator.usesTabMorph) native.contentInsetProgress
            else progress.value
        }
    }.also {
        it.update(initialPaneWidth, initialCompactWidth, insetsEnabled, usesNativeSplitTransition)
    }
    val contentBoundsInWindow = {
        val origin = coordinator.hostOrigin
        Rect(origin.x + consumed.getLeft(density, direction), origin.y,
            origin.x + viewport.width - consumed.getRight(density, direction), origin.y + viewport.height)
    }
    // Flatten only the sampling source; visible text and controls retain native resolution.
    // Both endpoints share this live plane instead of replaying nested glass filter trees.
    val extensionSource = if (extendContentUnderSidebar) rememberRasterizedBackdrop(backdrop) else backdrop
    val sidebarBackdrop = if (extendContentUnderSidebar) rememberSidebarBackgroundExtensionBackdrop(
        source = extensionSource,
        contentBoundsInWindow = contentBoundsInWindow,
        consumerBoundsInWindow = { sideFrame.translate(coordinator.hostOrigin) },
        isLeftEdge = direction == LayoutDirection.Ltr,
    ) else backdrop
    val morphSidebarBackdrop = if (extendContentUnderSidebar) rememberSidebarBackgroundExtensionBackdrop(
        source = extensionSource,
        contentBoundsInWindow = contentBoundsInWindow,
        consumerBoundsInWindow = { native.bounds.translate(coordinator.hostOrigin) },
        isLeftEdge = direction == LayoutDirection.Ltr,
    ) else backdrop
    val visibleTabBounds = remember(state, coordinator) { derivedStateOf {
        if (coordinator.usesTabMorph && (native.expanded || native.running)) null else state.tabBarBounds.value
    } }
    val previewOutlineCache = remember { TabSidebarPreviewOutlineCache<Outline>() }
    var sidebarLayer by remember { mutableStateOf<GraphicsLayer?>(null) }
    var sidebarLayerSize by remember { mutableStateOf(IntSize.Zero) }
    val colors = LocalGlassColors.current
    val focusManager = LocalFocusManager.current
    var sidebarHasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(open) { if (!open && sidebarHasFocus) focusManager.clearFocus() }
    DisposableEffect(state, layout) {
        onDispose { state.tabBarBounds.value = null }
    }
    CompositionLocalProvider(
        LocalGlasmioNavigationLayout provides layout,
        LocalGlasmioTabBarBounds provides visibleTabBounds,
        LocalGlasmioSidebarInsets provides consumed,
        LocalGlasmioSidebarExpanded provides (if (usesTabMorph) native.expanded
            else if (usesNativeSplitTransition) splitSidebarPresented else open),
        LocalGlasmioSidebarTransitioning provides (coordinator.splitSidebarTransitioning || usesTabMorph && native.running),
        LocalGlasmioSidebarProgress provides sidebarProgress,
        LocalAdaptiveSidebarCoordinator provides coordinator,
    ) {
        Layout(modifier = modifier.clipToBounds().testTag("GlasmioAdaptiveNavigation")
            .onSizeChanged { viewport = it }
            .onGloballyPositioned { coordinator.hostOrigin = it.positionInWindow() }, content = {
            Box(Modifier.fillMaxSize()
                .graphicsLayer {
                    if (usesNativeSplitTransition && !initialOverlay) {
                        val p = sidebarProgress()
                        scaleX = splitContentScaleX(panePixels, viewport.width, p)
                        translationX = splitContentTranslationX(panePixels, p, if (direction == LayoutDirection.Ltr) 1f else -1f)
                        transformOrigin = if (direction == LayoutDirection.Ltr) TransformOrigin(0f, .5f) else TransformOrigin(1f, .5f)
                    }
                }
                .then(if (contentBackdrop == null) Modifier.layerBackdrop(backdrop, reuseContent = true)
                    .trackBackdropPosition(backdrop) else Modifier)
                .background(colors.groupedBackground)) {
                content()
            }
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .2f))
                .graphicsLayer { alpha = if (usesTabMorph) native.contentInsetProgress else progress.value.coerceIn(0f, 1f) }
                .then(if (open) Modifier.clickable(interactionSource = null, indication = null) {
                    state.sidebarExpanded = false
                } else Modifier.clearAndSetSemantics {}))
            val blocked = coordinator.splitSidebarTransitioning || usesTabMorph && (native.running || native.expanded != open)
            Box(Modifier.fillMaxSize().testTag("GlasmioSidebar")
                .graphicsLayer {
                    if (usesNativeSplitTransition) {
                        val distance = (1f - sidebarProgress()).coerceIn(0f, 1f) * panePixels
                        translationX = if (direction == LayoutDirection.Ltr) -distance else distance
                    }
                }
                .then(if (compactSidebarMode) Modifier.clipToBounds() else Modifier)
                .pointerInput(blocked) {
                    if (blocked) awaitPointerEventScope {
                        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                }
                .focusProperties { onEnter = { if (blocked) cancelFocusChange() } }
                .onFocusChanged { sidebarHasFocus = it.hasFocus }.focusGroup()
                .then(if ((compactSidebarMode || (if (usesTabMorph) native.expanded else open)) && !blocked) Modifier else Modifier.clearAndSetSemantics {})) {
                GlasmioSidebar(
                    surfaceColor = sidebarSurfaceColor,
                    backdrop = sidebarBackdrop,
                    backgroundAlpha = { if (usesTabMorph && native.running) 0f else 1f },
                    pressResetKey = if (usesTabMorph) native.running to native.expanded else open,
                    onContentPreview = if (usesTabMorph && native.running) ({ layer, size ->
                        sidebarLayer = layer
                        sidebarLayerSize = size
                    }) else null,
                    drawContentInPlace = !usesTabMorph || !native.running,
                ) {
                    if (compactSidebarMode && continuousSidebar != null) {
                        continuousSidebar(sidebarProgress)
                    } else if (compactSidebarMode && !open) {
                        Box(Modifier.fillMaxSize()) {
                            Box(Modifier.width(compactSidebarWidth.coerceIn(0.dp, resolvedSidebarWidth.coerceAtLeast(0.dp)))
                                .fillMaxSize()) { compactSidebar?.invoke() }
                        }
                    } else sidebar()
                }
            }
            Box(Modifier.fillMaxSize().clearAndSetSemantics {}) {
                if (usesTabMorph && native.running) {
                    GlasmioSidebarMorphSurface(backdrop, { native.bounds }, { native.cornerRadius }, { native.materialProgress },
                        sidebarBackdrop = morphSidebarBackdrop,
                        tabsColors = coordinator.tabsColors ?: LocalGlassColors.current,
                        tabsAppearance = coordinator.tabsAppearance ?: LocalGlassAppearance.current)
                    TabSidebarContentPreview({ coordinator.tabsLayer }, { coordinator.tabsLayerSize },
                        { native.bounds }, { native.cornerRadius }, { native.tabsPreviewProgress }, previewOutlineCache)
                    TabSidebarContentPreview({ sidebarLayer }, { sidebarLayerSize },
                        { native.bounds }, { native.cornerRadius }, { native.sidebarPreviewProgress }, previewOutlineCache)
                }
            }
            // Keep page < sidebar < overlay priority without dismissing the pane beneath a player.
            BackHandler(dismissSidebarOnBack && open && !compactSidebarMode) { state.sidebarExpanded = false }
            Box(Modifier.fillMaxSize(), content = overlay)
        }) { measurables, constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val windowWidthDp = with(density) { width.toDp().value }
            val windowHeightDp = with(density) { height.toDp().value }
            val paneWidth = with(density) {
                (if (sidebarWidth.isSpecified) sidebarWidth
                else adaptiveSidebarWidth(windowWidthDp, windowHeightDp)).roundToPx()
            }.coerceIn(0, width)
            val compactWidth = if (compactSidebarMode) compactSidebarWidth.roundToPx().coerceIn(0, paneWidth) else 0
            val overlay = !compactSidebarMode && width - paneWidth < 320.dp.roundToPx()
            consumed.update(paneWidth, compactWidth,
                layout == GlasmioNavigationLayout.TopTabs && sidebarEnabled && !overlay)
            // The regular-width morph uses fixed slots here; its body observes real insets itself.
            // Avoid subscribing this parent measurement to an otherwise unused spring track.
            val p = if (pinned) 1f else if (overlay || compactSidebarMode || !usesTabMorph) {
                when {
                    usesTabMorph -> native.contentInsetProgress
                    usesNativeSplitTransition -> if (splitSidebarPresented) 1f else 0f
                    else -> progress.value.coerceIn(0f, 1f)
                }
            } else 0f
            val body = measurables[0].measure(Constraints.fixed(width, height))
            val scrim = measurables[1].measure(Constraints.fixed(if (overlay) width else 0, height))
            val primaryWidth = if (compactSidebarMode) sidebarOccupiedWidth(paneWidth, compactWidth, p) else paneWidth
            val primary = measurables[2].measure(Constraints.fixed(primaryWidth, height))
            val morph = measurables[3].measure(Constraints.fixed(width, height))
            val foreground = measurables[4].measure(Constraints.fixed(width, height))
            layout(width, height) {
                body.placeRelative(0, 0)
                if (overlay) scrim.placeRelative(0, 0)
                if (compactSidebarMode) {
                    primary.placeRelative(0, 0)
                } else if (usesTabMorph) {
                    if (native.expanded || native.running) primary.placeRelative(0, 0)
                } else if (usesNativeSplitTransition) {
                    if (splitSidebarPresented || coordinator.splitSidebarTransitioning) primary.placeRelative(0, 0)
                } else if (p > 0f) primary.placeRelative(((p - 1f) * paneWidth).roundToInt(), 0)
                morph.place(0, 0)
                foreground.place(0, 0)
            }
        }
    }
}

/** Publish a new owner only after its inset matches the presentation already on screen. */
internal suspend fun synchronizeSidebarPresentation(
    coordinator: AdaptiveSidebarCoordinator,
    progress: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    morphAvailable: Boolean,
    open: Boolean,
    enabled: Boolean,
    velocity: SidebarAnimationVelocity? = null,
    pinned: Boolean = false,
    splitView: Boolean = false,
    onSplitViewSettled: (Boolean) -> Unit = {},
) {
    val native = coordinator.motion
    if (!enabled) {
        velocity?.value = 0f
        progress.snapTo(0f)
        native.snapTo(false)
        coordinator.usesTabMorph = false
        if (splitView) onSplitViewSettled(false)
    } else if (pinned) {
        velocity?.value = 0f
        progress.snapTo(if (open) 1f else 0f)
        native.snapTo(open)
        coordinator.usesTabMorph = false
    } else if (morphAvailable) {
        if (!coordinator.usesTabMorph) {
            progress.animateTo(if (open) 1f else 0f, IosSidebarSpring)
            native.snapTo(open)
            coordinator.usesTabMorph = true
        }
    } else {
        if (coordinator.usesTabMorph) {
            snapshotFlow { native.running }.first { !it }
            progress.snapTo(native.contentInsetProgress)
            velocity?.value = 0f
            coordinator.usesTabMorph = false
        }
        if (velocity == null) {
            progress.animateTo(if (open) 1f else 0f, if (splitView) NativeSplitSidebarAnimation else IosSidebarSpring)
            if (splitView) onSplitViewSettled(open)
        } else {
            progress.animateTo(if (open) 1f else 0f, IosSidebarSpring, initialVelocity = velocity.value) {
                velocity.value = this.velocity
            }
            velocity.value = 0f
            if (splitView) onSplitViewSettled(open)
        }
    }
}
