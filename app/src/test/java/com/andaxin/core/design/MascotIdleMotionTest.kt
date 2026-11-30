package com.andaxin.core.design

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MascotIdleMotionTest {
    @Test fun disabledAndInvalidTimesStayStill() {
        for (seconds in listOf(-1f, 0f, 0.6f, 1.14f, 20f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertEquals(MascotIdlePose(), mascotIdlePose(seconds, enabled = false))
        }
        for (seconds in listOf(-1f, 0f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertEquals(MascotIdlePose(), mascotIdlePose(seconds, enabled = true))
        }
    }

    @Test fun quietWindowAndCycleBoundariesStayNeutral() {
        for (seconds in listOf(2.4f, 3f, 4.5f, 6.39f, 6.4f)) {
            val pose = mascotIdlePose(seconds, enabled = true)
            assertEquals(1f, pose.scaleX, 0.0001f)
            assertEquals(1f, pose.scaleY, 0.0001f)
            assertEquals(0f, pose.lift, 0.0001f)
            assertEquals(0f, pose.tilt, 0.0001f)
            assertEquals(1f, pose.blink, 0.0001f)
        }
        assertEquals(4f, MascotIdleCycleSeconds - MascotIdleMotionSeconds, 0.0001f)
    }

    @Test fun motionIsBoundedAndNeverOverclosesEyes() {
        for (tick in 0..1280) {
            val pose = mascotIdlePose(tick / 100f, enabled = true)
            assertTrue(abs(pose.scaleX - 1f) <= 0.0121f)
            assertTrue(abs(pose.scaleY - 1f) <= 0.0141f)
            assertTrue(pose.lift in -3.201f..0.0001f)
            assertTrue(abs(pose.tilt) <= 1.801f)
            assertTrue(abs(pose.gazeX) <= 4.801f)
            assertTrue(pose.gazeY in -2.001f..0.0001f)
            assertTrue(pose.blink in 0.079f..1.001f)
        }
        assertTrue(mascotIdlePose(1.14f, enabled = true).blink < 0.09f)
    }

    @Test fun glanceAlternatesWithoutChangingBreathing() {
        val first = mascotIdlePose(0.6f, enabled = true)
        val second = mascotIdlePose(7f, enabled = true)
        assertTrue(abs(first.gazeX) > 1f)
        assertEquals(first.gazeX, -second.gazeX, 0.0001f)
        assertEquals(first.tilt, -second.tilt, 0.0001f)
        assertEquals(first.lift, second.lift, 0.0001f)
        assertEquals(first.scaleX, second.scaleX, 0.0001f)
    }
}
