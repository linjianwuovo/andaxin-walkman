package io.github.neoruaa.glasmio.scaffold

import org.junit.Assert.*
import org.junit.Test

class AdaptiveNavigationPolicyTest {
    @Test fun foldableRegularWidthUsesTheWideNavigationLayoutInPortrait() {
        assertFalse(isGlasmioRegularWidth(599))
        assertTrue(isGlasmioRegularWidth(600))
        assertEquals(GlasmioNavigationLayout.BottomBar, glasmioNavigationLayout(599))
        assertEquals(GlasmioNavigationLayout.TopTabs, glasmioNavigationLayout(600))
        assertEquals(GlasmioNavigationLayout.TopTabs, glasmioNavigationLayout(1024))
    }

    @Test fun pinnedSidebarIsAlwaysOpenInAnEnabledWideLayout() {
        assertTrue(adaptiveSidebarIsOpen(
            layout = GlasmioNavigationLayout.TopTabs,
            sidebarEnabled = true,
            sidebarExpanded = false,
            sidebarPinned = true,
        ))
    }

    @Test fun narrowOrDisabledSidebarCannotBePinnedOpen() {
        assertFalse(adaptiveSidebarIsOpen(
            layout = GlasmioNavigationLayout.BottomBar,
            sidebarEnabled = true,
            sidebarExpanded = false,
            sidebarPinned = true,
        ))
        assertFalse(adaptiveSidebarIsOpen(
            layout = GlasmioNavigationLayout.TopTabs,
            sidebarEnabled = false,
            sidebarExpanded = false,
            sidebarPinned = true,
        ))
    }

    @Test fun unpinnedSidebarRetainsItsUserControlledState() {
        assertFalse(adaptiveSidebarIsOpen(
            GlasmioNavigationLayout.TopTabs, sidebarEnabled = true,
            sidebarExpanded = false, sidebarPinned = false,
        ))
        assertTrue(adaptiveSidebarIsOpen(
            GlasmioNavigationLayout.TopTabs, sidebarEnabled = true,
            sidebarExpanded = true, sidebarPinned = false,
        ))
    }
}
