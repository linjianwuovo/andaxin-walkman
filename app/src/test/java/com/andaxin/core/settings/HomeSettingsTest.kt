package com.andaxin.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSettingsTest {

    @Test
    fun defaultsShowEverythingInCatalogOrder() {
        val settings = parseHomeSettings(null, null, null)
        assertEquals(1, settings.columns)
        assertEquals(HomeShortcutId.values().toSet(), settings.visible)
        assertEquals(HomeShortcutId.values().toList(), settings.order)
    }

    @Test
    fun orderKeepsKnownValuesAndAppendsNewCatalogEntries() {
        val settings = parseHomeSettings("CampusSearch,Unknown,Sport", null, null)
        assertEquals(listOf(HomeShortcutId.CampusSearch, HomeShortcutId.Sport), settings.order.take(2))
        assertEquals(HomeShortcutId.values().size, settings.order.size)
        assertTrue(settings.order.containsAll(HomeShortcutId.values().toList()))
    }

    @Test
    fun emptyVisibleValueMeansAllCardsHidden() {
        assertEquals(emptySet<HomeShortcutId>(), parseHomeSettings(null, "", null).visible)
    }

    @Test
    fun visibleValuesIgnoreUnknownAndDuplicates() {
        val visible = parseHomeSettings(null, "Sport,Bogus,Sport,Dorm", null).visible
        assertEquals(setOf(HomeShortcutId.Sport, HomeShortcutId.Dorm), visible)
    }

    @Test
    fun columnsClampToSingleOrDouble() {
        assertEquals(2, parseHomeSettings(null, null, "2").columns)
        assertEquals(2, parseHomeSettings(null, null, "9").columns)
        assertEquals(1, parseHomeSettings(null, null, "0").columns)
        assertEquals(1, parseHomeSettings(null, null, "not-a-number").columns)
    }
}
