package io.github.neoruaa.glasmio.scaffold

import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.*
import org.junit.Test

class TabSidebarPreviewOutlineCacheTest {
    private val base = TabSidebarPreviewOutlineKey(480f, 1440f, 24f, 2f, 1f, LayoutDirection.Ltr)

    @Test fun matchingPreviewGeometryBuildsOnlyOnce() {
        val cache = TabSidebarPreviewOutlineCache<Any>()
        var calls = 0
        val first = cache.getOrCreate(base) { calls++; Any() }
        assertSame(first, cache.getOrCreate(base.copy()) { calls++; Any() })
        assertEquals(1, calls)
    }

    @Test fun everyOutlineInputInvalidatesTheEntry() {
        val variants = listOf(base.copy(width = 481f), base.copy(height = 1441f),
            base.copy(cornerRadius = 25f), base.copy(density = 3f),
            base.copy(fontScale = 1.2f), base.copy(direction = LayoutDirection.Rtl))
        for (key in variants) {
            val cache = TabSidebarPreviewOutlineCache<Any>()
            val first = cache.getOrCreate(base) { Any() }
            val second = cache.getOrCreate(key) { Any() }
            assertNotSame(first, second)
            assertSame(second, cache.getOrCreate(key) { error("Unexpected rebuild") })
        }
    }

    @Test fun fractionalGeometryIsNeverQuantized() {
        val variants = listOf(base.copy(width = Float.fromBits(base.width.toBits() + 1)),
            base.copy(height = Float.fromBits(base.height.toBits() + 1)),
            base.copy(cornerRadius = Float.fromBits(base.cornerRadius.toBits() + 1)),
            base.copy(density = Float.fromBits(base.density.toBits() + 1)),
            base.copy(fontScale = Float.fromBits(base.fontScale.toBits() + 1)))
        for (key in variants) {
            val cache = TabSidebarPreviewOutlineCache<Any>()
            assertNotSame(cache.getOrCreate(base) { Any() }, cache.getOrCreate(key) { Any() })
        }
    }

    @Test fun returningToAnOldFrameRebuildsTheSingleEntry() {
        val cache = TabSidebarPreviewOutlineCache<Any>()
        var calls = 0
        val first = cache.getOrCreate(base) { calls++; Any() }
        cache.getOrCreate(base.copy(width = 200f)) { calls++; Any() }
        assertNotSame(first, cache.getOrCreate(base) { calls++; Any() })
        assertEquals(3, calls)
    }

    @Test fun failedCreationKeepsThePreviousValidEntry() {
        val cache = TabSidebarPreviewOutlineCache<Any>()
        val first = cache.getOrCreate(base) { Any() }
        try {
            cache.getOrCreate(base.copy(width = 1f)) { throw IllegalStateException("fixture") }
            fail("Expected fixture exception")
        } catch (expected: IllegalStateException) {
            assertEquals("fixture", expected.message)
        }
        assertSame(first, cache.getOrCreate(base) { error("Old entry was discarded") })
    }

    @Test fun hostsNeverShareCachedOwnership() {
        val first = TabSidebarPreviewOutlineCache<Any>()
        val second = TabSidebarPreviewOutlineCache<Any>()
        assertNotSame(first.getOrCreate(base) { Any() }, second.getOrCreate(base) { Any() })
    }
}
