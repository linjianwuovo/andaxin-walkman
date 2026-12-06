package com.andaxin.core.design

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MascotRingGeometryTest {
    private val a = FloatArray(96) { 37.08f + it * 0.713f }
    private val b = FloatArray(96) { 174.45f - it * 0.231f }

    @Test fun matchesOriginalInterpolationAndCentroidIncludingEndpoints() {
        val geometry = MascotRingGeometry(a.size)
        for (t in listOf(-0.1f, 0f, 0.0001f, 0.125f, 0.5f, 0.9999f, 1f, 1.1f, 0.5f, 0f)) {
            geometry.update(a, b, t)
            val expected = when {
                t <= 0f -> a
                t >= 1f -> b
                else -> FloatArray(a.size) { a[it] + (b[it] - a[it]) * t }
            }
            assertArrayEquals(expected, geometry.ring, 0f)
            var x = 0f
            var y = 0f
            val n = expected.size / 2
            for (i in 0 until n) { x += expected[i * 2]; y += expected[i * 2 + 1] }
            assertArrayEquals(floatArrayOf(x / n, y / n), geometry.centroid, 0f)
        }
    }

    @Test fun invalidatesForEitherEndpointAndFractionButSkipsUnchangedFrames() {
        val geometry = MascotRingGeometry(a.size)
        assertTrue(geometry.update(a, b, 0.25f))
        assertFalse(geometry.update(a, b, 0.25f))
        assertTrue(geometry.update(a, b, 0.5f))
        val nextA = a.copyOf().also { it[0] += 1f }
        assertTrue(geometry.update(nextA, b, 0.5f))
        val nextB = b.copyOf().also { it[1] += 1f }
        assertTrue(geometry.update(nextA, nextB, 0.5f))
        assertFalse(geometry.update(nextA, nextB, 0.5f))
    }

    @Test fun endpointCacheSurvivesSegmentChangesThatKeepTheSameRing() {
        val geometry = MascotRingGeometry(a.size)
        val next = a.copyOf()
        assertTrue(geometry.update(a, b, 1f))
        assertFalse(geometry.update(b, next, 0f))
        assertFalse(geometry.update(b, b, 0.75f))
        assertTrue(geometry.update(b, next, 0.5f))
        assertTrue(geometry.update(b, next, 0f))
        assertArrayEquals(b, geometry.ring, 0f)
    }

    @Test fun ownsAndReusesBuffersWithoutMutatingSourceRings() {
        val geometry = MascotRingGeometry(a.size)
        val other = MascotRingGeometry(a.size)
        val ringBuffer = geometry.ring
        val centroidBuffer = geometry.centroid
        val originalA = a.copyOf()
        val originalB = b.copyOf()
        for (step in 0..100) geometry.update(a, b, step / 100f)
        assertSame(ringBuffer, geometry.ring)
        assertSame(centroidBuffer, geometry.centroid)
        assertNotSame(other.ring, geometry.ring)
        assertNotSame(other.centroid, geometry.centroid)
        assertArrayEquals(originalA, a, 0f)
        assertArrayEquals(originalB, b, 0f)
    }
}
