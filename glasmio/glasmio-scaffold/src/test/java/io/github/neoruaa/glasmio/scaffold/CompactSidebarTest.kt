package io.github.neoruaa.glasmio.scaffold

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateObserver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class CompactSidebarTest {
    @Test fun railAndPaneShareTheirEndpointsAndMidpoint() {
        assertEquals(72, sidebarOccupiedWidth(240, 72, 0f))
        assertEquals(156, sidebarOccupiedWidth(240, 72, .5f))
        assertEquals(240, sidebarOccupiedWidth(240, 72, 1f))
    }

    @Test fun occupiedWidthClampsSpringOvershootAndInvalidWidths() {
        assertEquals(72, sidebarOccupiedWidth(240, 72, -1f))
        assertEquals(240, sidebarOccupiedWidth(240, 72, 2f))
        assertEquals(48, sidebarOccupiedWidth(48, 72, 0f))
        assertEquals(120, sidebarOccupiedWidth(240, -72, .5f))
        assertEquals(0, sidebarOccupiedWidth(-240, 72, 1f))
        for (frame in -20..120) {
            assertTrue(sidebarOccupiedWidth(240, 72, frame / 100f) in 72..240)
        }
    }

    @Test fun defaultSidebarRetainsItsZeroWidthCollapsedEndpoint() {
        assertEquals(0, sidebarOccupiedWidth(240, progress = 0f))
        assertEquals(120, sidebarOccupiedWidth(240, progress = .5f))
        assertEquals(240, sidebarOccupiedWidth(240, progress = 1f))
    }

    @Test fun splitContentLayerFollowsPaneGeometryOnBothEdges() {
        assertEquals(1f, splitContentScaleX(320, 1280, 0f), 0f)
        assertEquals(.875f, splitContentScaleX(320, 1280, .5f), 0f)
        assertEquals(.75f, splitContentScaleX(320, 1280, 1f), 0f)
        assertEquals(0f, splitContentScaleX(800, 400, 1f), 0f)
        assertEquals(1f, splitContentScaleX(800, 0, 1f), 0f)
        assertEquals(.75f, splitContentScaleX(320, 640, .5f), 0f)
        assertEquals(160f, splitContentTranslationX(320, .5f, 1f), 0f)
        assertEquals(-320f, splitContentTranslationX(320, 1f, -1f), 0f)
        assertTrue(useNativeSplitLayerTransition(requested = true, compactSidebarMode = false))
        assertFalse(useNativeSplitLayerTransition(requested = true, compactSidebarMode = true))
        assertFalse(useNativeSplitLayerTransition(requested = false, compactSidebarMode = false))
    }

    @Test fun splitViewInsetsStayAtTheirEndpointWhileTheSidebarSlides() {
        val progress = mutableFloatStateOf(0f)
        val insets = CompactSidebarConsumedInsets(480, 0, true, splitView = true) { progress.floatValue }
        val cachedInset = derivedStateOf { insets.getLeft(Density(1f), LayoutDirection.Ltr) }
        val observer = SnapshotStateObserver { it() }
        val scope = Any()
        var invalidations = 0
        val onChanged: (Any) -> Unit = { invalidations++ }
        observer.start()
        try {
            observer.observeReads(scope, onChanged) { assertEquals(0, cachedInset.value) }
            for (frame in 1..8) {
                progress.floatValue = frame / 8f
                Snapshot.sendApplyNotifications()
                assertEquals("Insets remain unchanged on frame $frame", 0, invalidations)
                assertEquals(0, cachedInset.value)
            }
        } finally {
            observer.stop()
        }
    }

    @Test fun collapsedCompactInsetsExistBeforeMeasurementOrAnimation() {
        val progress = Animatable(0f)
        val insets = CompactSidebarConsumedInsets(480, 281, true) { progress.value }
        val density = Density(2f)
        assertEquals(281, insets.getLeft(density, LayoutDirection.Ltr))
        assertEquals(0, insets.getRight(density, LayoutDirection.Ltr))
        assertEquals(0, insets.getLeft(density, LayoutDirection.Rtl))
        assertEquals(281, insets.getRight(density, LayoutDirection.Rtl))
        assertEquals(0, insets.getTop(density))
        assertEquals(0, insets.getBottom(density))
        assertEquals(0f, progress.value, 0f)
    }

    @Test fun expandedCompactInsetsExistBeforeMeasurementOrAnimation() {
        val progress = Animatable(1f)
        val insets = CompactSidebarConsumedInsets(480, 281, true) { progress.value }
        assertEquals(480, insets.getLeft(Density(2f), LayoutDirection.Ltr))
        assertEquals(1f, progress.value, 0f)
    }

    @Test fun widthAndVisibilityChangesInvalidateCachedCompactInsetsWithoutAnimation() {
        val progress = Animatable(0f)
        val insets = CompactSidebarConsumedInsets(480, 281, true) { progress.value }
        val cachedInset = derivedStateOf { insets.getLeft(Density(2f), LayoutDirection.Ltr) }
        val observer = SnapshotStateObserver { it() }
        val scope = Any()
        var invalidations = 0
        var previousWidth = 281
        val onChanged: (Any) -> Unit = { invalidations++ }
        val changes = listOf(
            Triple(480, 144, true) to 144,
            Triple(200, 200, true) to 200,
            Triple(200, 200, false) to 0,
            Triple(480, 281, true) to 281,
        )
        observer.start()
        try {
            changes.forEachIndexed { index, (geometry, expectedWidth) ->
                observer.observeReads(scope, onChanged) { assertEquals(previousWidth, cachedInset.value) }
                insets.update(geometry.first, geometry.second, geometry.third)
                Snapshot.sendApplyNotifications()
                assertEquals(index + 1, invalidations)
                assertEquals(expectedWidth, cachedInset.value)
                assertEquals(0f, progress.value, 0f)
                previousWidth = expectedWidth
            }
        } finally {
            observer.stop()
        }
    }

    @Test fun topTabsModeHasNoCollapsedRailAndRestoredSidebarInsetsExistImmediately() {
        var progress = 0f
        val insets = CompactSidebarConsumedInsets(480, 0, true) { progress }
        val density = Density(2f)
        assertEquals(0, insets.getLeft(density, LayoutDirection.Ltr))
        progress = .5f
        assertEquals(240, insets.getLeft(density, LayoutDirection.Ltr))
        progress = 1f
        assertEquals(480, insets.getLeft(density, LayoutDirection.Ltr))
        assertEquals(480, insets.getRight(density, LayoutDirection.Rtl))
    }

    @Test fun restoredTopTabsInsetsInvalidateOnResizeWithoutAnAnimationFrame() {
        val insets = CompactSidebarConsumedInsets(480, 0, true) { 1f }
        val cached = derivedStateOf { insets.getLeft(Density(2f), LayoutDirection.Ltr) }
        assertEquals(480, cached.value)
        insets.update(360, 0, true)
        Snapshot.sendApplyNotifications()
        assertEquals(360, cached.value)
        insets.update(360, 0, false)
        Snapshot.sendApplyNotifications()
        assertEquals(0, cached.value)
        insets.update(480, 0, true)
        Snapshot.sendApplyNotifications()
        assertEquals(480, cached.value)
    }

    @Test(timeout = 5_000) fun compactReversalKeepsItsOwnerAndCurrentWidth() = runBlocking {
        val owner = AdaptiveSidebarCoordinator(false)
        val progress = Animatable(0f)
        val clock = BroadcastFrameClock()
        val velocity = SidebarAnimationVelocity()
        val opening = launch(clock, start = CoroutineStart.UNDISPATCHED) {
            synchronizeSidebarPresentation(owner, progress, morphAvailable = false, open = true, enabled = true, velocity = velocity)
        }
        clock.sendFrame(0L)
        yield()
        clock.sendFrame(100_000_000L)
        yield()
        val before = progress.value
        val beforeVelocity = progress.velocity
        assertTrue(before > 0f && before < 1f)
        assertTrue(beforeVelocity > 0f)
        opening.cancelAndJoin()
        assertEquals(before, progress.value, 0f)
        val closing = launch(clock, start = CoroutineStart.UNDISPATCHED) {
            synchronizeSidebarPresentation(owner, progress, morphAvailable = false, open = false, enabled = true, velocity = velocity)
        }
        clock.sendFrame(100_000_000L)
        yield()
        assertFalse(owner.usesTabMorph)
        assertEquals("Reversal retains the opening velocity on its first frame", beforeVelocity, progress.velocity, 0f)
        assertEquals(before, progress.value, 0f)
        assertEquals(sidebarOccupiedWidth(240, 72, before), sidebarOccupiedWidth(240, 72, progress.value))
        clock.sendFrame(600_000_000L)
        yield()
        closing.join()
        assertEquals(0f, progress.value, 0f)
        assertEquals(0f, velocity.value, 0f)
        assertFalse(owner.usesTabMorph)
    }

    @Test(timeout = 5_000) fun splitViewPublishesItsVisibleTabEndpointAfterTheShortTransition() = runBlocking {
        val owner = AdaptiveSidebarCoordinator(false)
        val progress = Animatable(0f)
        val clock = BroadcastFrameClock()
        var presented = false
        val opening = launch(clock, start = CoroutineStart.UNDISPATCHED) {
            synchronizeSidebarPresentation(
                owner, progress, morphAvailable = false, open = true, enabled = true,
                splitView = true, onSplitViewSettled = { presented = it },
            )
        }
        clock.sendFrame(0L)
        yield()
        clock.sendFrame(90_000_000L)
        yield()
        assertTrue(progress.value > 0f && progress.value < 1f)
        assertFalse("Top tabs remain presented during the split transition", presented)
        clock.sendFrame(179_000_000L)
        yield()
        assertFalse(presented)
        clock.sendFrame(180_000_000L)
        yield()
        opening.join()
        assertEquals(1f, progress.value, 0f)
        assertTrue(presented)

        val closing = launch(clock, start = CoroutineStart.UNDISPATCHED) {
            synchronizeSidebarPresentation(
                owner, progress, morphAvailable = false, open = false, enabled = true,
                splitView = true, onSplitViewSettled = { presented = it },
            )
        }
        clock.sendFrame(180_000_000L)
        yield()
        clock.sendFrame(270_000_000L)
        yield()
        assertTrue(progress.value in 0f..1f)
        assertTrue("Top tabs remain hidden while the rail leaves", presented)
        clock.sendFrame(360_000_000L)
        yield()
        closing.join()
        assertEquals(0f, progress.value, 0f)
        assertFalse(presented)
    }

    @Test(timeout = 5_000) fun splitViewReversalRetargetsFromTheCurrentLayerPosition() = runBlocking {
        val owner = AdaptiveSidebarCoordinator(false)
        val progress = Animatable(0f)
        val clock = BroadcastFrameClock()
        var presented = false
        owner.beginSplitSidebarTransition()
        val opening = launch(clock, start = CoroutineStart.UNDISPATCHED) {
            synchronizeSidebarPresentation(
                owner, progress, morphAvailable = false, open = true, enabled = true,
                splitView = true, onSplitViewSettled = { owner.settleSplitSidebarTransition(); presented = it },
            )
        }
        clock.sendFrame(0L)
        yield()
        clock.sendFrame(80_000_000L)
        yield()
        val interrupted = progress.value
        assertTrue(interrupted > 0f && interrupted < 1f)
        assertFalse(presented)
        opening.cancelAndJoin()
        assertEquals(interrupted, progress.value, 0f)
        assertTrue(owner.splitSidebarTransitioning)

        owner.beginSplitSidebarTransition()
        val closing = launch(clock, start = CoroutineStart.UNDISPATCHED) {
            synchronizeSidebarPresentation(
                owner, progress, morphAvailable = false, open = false, enabled = true,
                splitView = true, onSplitViewSettled = { owner.settleSplitSidebarTransition(); presented = it },
            )
        }
        clock.sendFrame(80_000_000L)
        yield()
        assertEquals(interrupted, progress.value, 0f)
        clock.sendFrame(170_000_000L)
        yield()
        assertTrue(progress.value < interrupted && progress.value > 0f)
        assertFalse("The tabs stay hidden while the reversed rail leaves", presented)
        clock.sendFrame(260_000_000L)
        yield()
        closing.join()
        assertEquals(0f, progress.value, 0f)
        assertFalse(presented)
        assertFalse(owner.splitSidebarTransitioning)
    }

    @Test(timeout = 5_000) fun disabledOrBottomBarPresentationClearsBothOwners() = runBlocking {
        val owner = AdaptiveSidebarCoordinator(true).also { it.usesTabMorph = true }
        val progress = Animatable(1f)
        val velocity = SidebarAnimationVelocity().also { it.value = 2f }
        synchronizeSidebarPresentation(owner, progress, morphAvailable = false, open = false, enabled = false, velocity = velocity)
        assertEquals(0f, velocity.value, 0f)
        assertFalse(owner.usesTabMorph)
        assertEquals(0f, progress.value, 0f)
        assertEquals(0f, owner.motion.contentInsetProgress, 0f)
        assertEquals(0, sidebarOccupiedWidth(240, progress = progress.value))
    }
}
