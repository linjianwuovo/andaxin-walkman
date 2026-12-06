package io.github.neoruaa.glasmio.glass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class NativeTabGaussianCacheTest {
    private val key = NativeTabGaussianKey(400, 200, 100, 50, 1.5f, .25f,
        managed = false, planeOnly = true, fusedExtract = true, program = "gaussian")
    private class PairSnapshot(val horizontal: Any = Any(), val vertical: Any = Any())

    @Test
    fun fixedGaussianKeyKeepsBothSnapshotsThroughLiftChanges() {
        val cache = NativeTabGaussianCache<PairSnapshot>()
        var builds = 0
        val create = { builds++; PairSnapshot() }
        val first = cache.obtain(key, create)
        for (lift in listOf(0f, .1f, .4f, .9f, .3f, 0f)) {
            // Tab sigma is independent of lift; scene/consumer are intentionally not cached.
            val current = cache.obtain(key.copy(sigma = 2f * 3f * .25f), create)
            assertSame("H at lift=$lift", first.horizontal, current.horizontal)
            assertSame("V at lift=$lift", first.vertical, current.vertical)
        }
        assertEquals(1, builds)
    }

    @Test
    fun everyGaussianInputInvalidatesThePair() {
        val changed = listOf(
            key.copy(baseWidth = 401), key.copy(baseHeight = 201),
            key.copy(blurredWidth = 101), key.copy(blurredHeight = 51),
            key.copy(sigma = 1.6f), key.copy(blurScale = .5f),
            key.copy(managed = true), key.copy(planeOnly = false),
            key.copy(fusedExtract = false), key.copy(program = "different gaussian"),
        )
        changed.forEach { next ->
            val cache = NativeTabGaussianCache<PairSnapshot>()
            var builds = 0
            val create = { builds++; PairSnapshot() }
            val first = cache.obtain(key, create)
            val second = cache.obtain(next, create)
            assertNotSame(first.horizontal, second.horizontal)
            assertNotSame(first.vertical, second.vertical)
            assertSame(second, cache.obtain(next, create))
            assertEquals(2, builds)
        }
    }

    @Test
    fun singleEntryEvictsPreviousKeyAndScopesNeverShareSnapshots() {
        val cache = NativeTabGaussianCache<PairSnapshot>()
        var builds = 0
        val create = { builds++; PairSnapshot() }
        val first = cache.obtain(key, create)
        cache.obtain(key.copy(baseWidth = 401), create)
        val returned = cache.obtain(key, create)
        assertNotSame(first, returned)
        assertEquals(3, builds)
        assertNotSame(returned, NativeTabGaussianCache<PairSnapshot>().obtain(key, create))
        assertEquals(4, builds)
    }

    @Test
    fun failedFactoryDoesNotReplaceThePreviousSnapshot() {
        val cache = NativeTabGaussianCache<PairSnapshot>()
        val first = cache.obtain(key) { PairSnapshot() }
        try {
            cache.obtain(key.copy(baseWidth = 401)) { error("factory failed") }
            throw AssertionError("Expected factory failure")
        } catch (expected: IllegalStateException) {
            assertEquals("factory failed", expected.message)
        }
        assertSame(first, cache.obtain(key) { throw AssertionError("Unexpected rebuild") })
    }
}
