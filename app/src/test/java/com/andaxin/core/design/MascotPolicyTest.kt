package com.andaxin.core.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MascotPolicyTest {
    private val ready = HomeMascotFacts(hasData = true, timetableKnown = true)

    @Test fun loadingAndRetryHavePriorityOverStaleFacts() {
        assertEquals(MascotMood.Searching, homeMascotMood(ready.copy(loading = true, failed = true, ongoingCourse = true)))
        assertEquals(MascotMood.Loading, homeMascotMood(HomeMascotFacts(loading = true)))
        assertEquals(MascotMood.Error, homeMascotMood(ready.copy(failed = true, pending = 3)))
    }

    @Test fun courseAndActionStatesUseKnownFacts() {
        assertEquals(MascotMood.Focus, homeMascotMood(ready.copy(ongoingCourse = true, pending = 3)))
        assertEquals(MascotMood.Curious, homeMascotMood(ready.copy(minutesUntilCourse = 59)))
        assertEquals(MascotMood.Idle, homeMascotMood(ready.copy(minutesUntilCourse = 60)))
        assertEquals(MascotMood.Waiting, homeMascotMood(ready.copy(pending = 1, unread = 4)))
        assertEquals(MascotMood.Busy, homeMascotMood(ready.copy(unread = 4)))
        assertEquals(MascotMood.Thinking, homeMascotMood(ready.copy(timetableKnown = false, coursesFinished = true)))
    }

    @Test fun timeAndCompletionAreDistinctFromUnknownOrEmptyTimetable() {
        assertEquals(MascotMood.Sleep, homeMascotMood(ready.copy(minuteOfDay = 23 * 60)))
        assertEquals(MascotMood.Sleep, homeMascotMood(ready.copy(minuteOfDay = 5 * 60 + 59)))
        assertEquals(MascotMood.WakeUp, homeMascotMood(ready.copy(minuteOfDay = 6 * 60)))
        assertEquals(MascotMood.Idle, homeMascotMood(ready.copy(minuteOfDay = 8 * 60)))
        assertEquals(MascotMood.Done, homeMascotMood(ready.copy(coursesFinished = true)))
        assertEquals(MascotMood.Idle, homeMascotMood(ready))
    }

    @Test fun initialReadAndUnchangedRefreshDoNotCelebrate() {
        val feedback = MascotReadFeedback()
        assertNull(feedback.observe(true, null, false, true))
        assertNull(feedback.observe(false, "first result", false, true))
        assertNull(feedback.observe(true, "first result", false, true))
        assertNull(feedback.observe(false, "first result", false, true))
    }

    @Test fun changedCompletedResultAndFailureAreReportedOnce() {
        val feedback = MascotReadFeedback()
        feedback.observe(false, listOf(1), false, true)
        feedback.observe(true, listOf(1), false, true)
        assertEquals(MascotMood.Done, feedback.observe(false, listOf(2), false, true))
        assertNull(feedback.observe(false, listOf(2), false, true))
        feedback.observe(true, listOf(2), false, true)
        assertEquals(MascotMood.Error, feedback.observe(false, listOf(2), true, true))
        assertNull(feedback.observe(false, listOf(2), true, true))
    }

    @Test fun inactiveReadDoesNotReplayWhenReturningToHome() {
        val feedback = MascotReadFeedback()
        feedback.observe(false, 1, false, true)
        feedback.observe(true, 1, false, true)
        assertNull(feedback.observe(false, 2, false, false))
        assertNull(feedback.observe(false, 2, false, true))
        feedback.observe(true, 2, false, false)
        assertNull(feedback.observe(false, 3, false, true))
    }
}
