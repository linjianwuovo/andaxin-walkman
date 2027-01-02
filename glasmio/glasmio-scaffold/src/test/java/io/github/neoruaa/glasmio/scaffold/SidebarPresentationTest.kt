package io.github.neoruaa.glasmio.scaffold

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class SidebarPresentationTest {
    private class ImmediateClock : MonotonicFrameClock {
        private var nanos = 0L
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            yield()
            nanos += 16_666_667L
            return onFrame(nanos)
        }
    }

    private fun coordinator(open: Boolean, morph: Boolean) = AdaptiveSidebarCoordinator(open).also {
        it.motion.updateGeometry(Rect(400f, 40f, 900f, 84f), Rect(0f, 0f, 320f, 834f), 1f)
        it.usesTabMorph = morph
    }

    @Test(timeout = 5_000) fun losingTheOpenTabHostKeepsTheExistingSafeArea() = runBlocking {
        val owner = coordinator(open = true, morph = true)
        val progress = Animatable(0f)
        withContext(ImmediateClock()) {
            synchronizeSidebarPresentation(owner, progress, morphAvailable = false, open = true, enabled = true)
        }
        assertFalse(owner.usesTabMorph)
        assertEquals(1f, progress.value, 0f)
        assertEquals(1f, owner.motion.contentInsetProgress, 0f)
    }

    @Test(timeout = 5_000) fun returningToAnOpenTabHostDoesNotRestartFromCollapsed() = runBlocking {
        val owner = coordinator(open = false, morph = false)
        val progress = Animatable(1f)
        withContext(ImmediateClock()) {
            synchronizeSidebarPresentation(owner, progress, morphAvailable = true, open = true, enabled = true)
        }
        assertTrue(owner.usesTabMorph)
        assertEquals(1f, owner.motion.contentInsetProgress, 0f)
        assertFalse(owner.motion.running)
    }

    @Test(timeout = 5_000) fun losingAHostDuringItsMorphWaitsForThePresentedEndpoint() = runBlocking {
        val owner = coordinator(open = false, morph = true)
        val progress = Animatable(0f)
        owner.motion.retarget(true)
        repeat(8) { owner.motion.advance(1f / 60f) }
        val before = owner.motion.contentInsetProgress
        val handoff = launch(ImmediateClock(), start = CoroutineStart.UNDISPATCHED) {
            synchronizeSidebarPresentation(owner, progress, morphAvailable = false, open = true, enabled = true)
        }
        assertTrue(owner.usesTabMorph)
        assertEquals(before, owner.motion.contentInsetProgress, 0f)
        repeat(240) { owner.motion.advance(1f / 120f) }
        Snapshot.sendApplyNotifications()
        withTimeout(2_000) { handoff.join() }
        assertFalse(owner.usesTabMorph)
        assertEquals(1f, progress.value, 0f)
    }

    @Test(timeout = 5_000) fun interruptedAcquisitionRetainsTheSplitOwnerAndItsProgress() = runBlocking {
        val owner = coordinator(open = false, morph = false)
        val progress = Animatable(.2f)
        val clock = BroadcastFrameClock()
        val handoff = launch(clock, start = CoroutineStart.UNDISPATCHED) {
            synchronizeSidebarPresentation(owner, progress, morphAvailable = true, open = true, enabled = true)
        }
        clock.sendFrame(0L)
        yield()
        clock.sendFrame(100_000_000L)
        yield()
        val beforeCancellation = progress.value
        assertTrue(beforeCancellation > .2f && beforeCancellation < 1f)
        assertFalse(owner.usesTabMorph)
        handoff.cancelAndJoin()
        assertEquals(beforeCancellation, progress.value, 0f)
        assertFalse(owner.usesTabMorph)
        withContext(ImmediateClock()) {
            synchronizeSidebarPresentation(owner, progress, morphAvailable = false, open = false, enabled = true)
        }
        assertEquals(0f, progress.value, 0f)
    }

    @Test(timeout = 5_000) fun incomingOpenTabsStayHiddenBeforeAndAfterOwnerAcquisition() = runBlocking {
        val owner = coordinator(open = false, morph = false)
        val progress = Animatable(1f)
        owner.requestedExpandedMorph = true
        assertTrue(owner.tabsExpanded)
        assertFalse(owner.tabPresentation.backgroundVisible())
        assertEquals(0f, owner.tabPresentation.contentAlpha(), 0f)
        assertFalse(owner.tabPresentation.interactive)
        assertFalse(owner.tabPresentation.capturesPreview)
        assertFalse(owner.usesTabMorph)
        assertEquals(1f, progress.value, 0f)
        withContext(ImmediateClock()) {
            synchronizeSidebarPresentation(owner, progress, morphAvailable = true, open = true, enabled = true)
        }
        assertTrue(owner.usesTabMorph)
        assertTrue(owner.tabsExpanded)
        assertEquals(0f, owner.tabPresentation.contentAlpha(), 0f)
        assertFalse(owner.tabPresentation.interactive)
    }

    @Test fun splitViewWithoutMorphRetainsItsNormalTabPresentation() {
        val owner = coordinator(open = false, morph = false)
        assertFalse(owner.tabsExpanded)
        assertTrue(owner.tabPresentation.backgroundVisible())
        assertEquals(1f, owner.tabPresentation.contentAlpha(), 0f)
        assertTrue(owner.tabPresentation.interactive)
    }

    @Test fun splitViewFadesTabsWithPaneProgressAndRestoresThemAfterDismissal() {
        var progress = 0f
        val owner = AdaptiveSidebarCoordinator(false) { progress }
        assertTrue(owner.tabPresentation.backgroundVisible())
        assertTrue(owner.tabPresentation.interactive)
        assertEquals(1f, owner.tabPresentation.contentAlpha(), 0f)

        owner.beginSplitSidebarTransition()
        progress = .5f
        assertEquals(.5f, owner.tabPresentation.contentAlpha(), 0f)
        assertTrue(owner.tabPresentation.backgroundVisible())
        assertFalse(owner.tabPresentation.interactive)

        progress = 1f
        assertEquals(0f, owner.tabPresentation.contentAlpha(), 0f)
        assertFalse(owner.tabPresentation.backgroundVisible())
        assertFalse(owner.tabPresentation.interactive)
        owner.settleSplitSidebarTransition()

        owner.beginSplitSidebarTransition()
        progress = .5f
        assertEquals(.5f, owner.tabPresentation.contentAlpha(), 0f)
        assertFalse(owner.tabPresentation.interactive)
        progress = 0f
        owner.settleSplitSidebarTransition()
        assertEquals(1f, owner.tabPresentation.contentAlpha(), 0f)
        assertTrue(owner.tabPresentation.backgroundVisible())
        assertTrue(owner.tabPresentation.interactive)
    }

    @Test fun disposingTheFinalHostDropsItsPreviewWithoutDiscardingGeometry() {
        val owner = coordinator(open = true, morph = true)
        owner.tabHosts = 2
        owner.tabsLayerSize = androidx.compose.ui.unit.IntSize(500, 44)
        val endpoint = Rect(400f, 40f, 900f, 84f)
        owner.measuredTabsBounds = endpoint
        owner.detachTabHost()
        assertEquals(1, owner.tabHosts)
        assertEquals(androidx.compose.ui.unit.IntSize(500, 44), owner.tabsLayerSize)
        owner.detachTabHost()
        assertEquals(0, owner.tabHosts)
        assertNull(owner.tabsLayer)
        assertEquals(androidx.compose.ui.unit.IntSize.Zero, owner.tabsLayerSize)
        assertEquals(endpoint, owner.measuredTabsBounds)
    }

    @Test(timeout = 5_000) fun disabledSidebarClearsBothOwners() = runBlocking {
        val owner = coordinator(open = true, morph = true)
        val progress = Animatable(1f)
        synchronizeSidebarPresentation(owner, progress, morphAvailable = false, open = false, enabled = false)
        assertFalse(owner.usesTabMorph)
        assertEquals(0f, owner.motion.contentInsetProgress, 0f)
        assertEquals(0f, progress.value, 0f)
    }

    @Test(timeout = 5_000) fun aClosedSidebarStaysClosedAcrossBothHandoffs() = runBlocking {
        val owner = coordinator(open = false, morph = false)
        val progress = Animatable(0f)
        withContext(ImmediateClock()) {
            synchronizeSidebarPresentation(owner, progress, morphAvailable = true, open = false, enabled = true)
            assertEquals(0f, owner.motion.contentInsetProgress, 0f)
            synchronizeSidebarPresentation(owner, progress, morphAvailable = false, open = false, enabled = true)
        }
        assertFalse(owner.usesTabMorph)
        assertEquals(0f, progress.value, 0f)
    }
}
