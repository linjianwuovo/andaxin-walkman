package io.github.neoruaa.glasmio.scaffold

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.derivedStateOf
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
