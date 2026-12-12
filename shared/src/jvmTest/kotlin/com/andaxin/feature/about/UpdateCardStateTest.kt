package com.andaxin.feature.about

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UpdateCardStateTest {

    @Test
    fun notCheckedBeforeAnyLookup() {
        val s = updateCardState("0.9.73", null, busy = false, error = null, cached = false)
        assertEquals(UpdatePhase.NotChecked, s.phase)
        assertEquals("检测更新", s.primaryLabel)
        assertEquals(UpdateAction.Check, s.primaryAction)
        assertTrue(s.actionsEnabled)
    }

    @Test
    fun checkingDisablesActions() {
        val s = updateCardState("0.9.73", null, busy = true, error = null, cached = false)
        assertEquals(UpdatePhase.Checking, s.phase)
        assertEquals("正在检测…", s.primaryLabel)
        assertFalse(s.actionsEnabled)
    }

    @Test
    fun availableOffersDownload() {
        val s = updateCardState("0.9.73", "0.9.74", busy = false, error = null, cached = false)
        assertEquals(UpdatePhase.Available, s.phase)
        assertEquals("下载新版", s.primaryLabel)
        assertEquals(UpdateAction.Download, s.primaryAction)
        assertTrue(s.newer)
    }

    @Test
    fun equalVersionIsCurrent() {
        val s = updateCardState("0.9.73", "0.9.73", busy = false, error = null, cached = false)
        assertEquals(UpdatePhase.Current, s.phase)
        assertEquals(UpdateAction.Check, s.primaryAction)
    }

    @Test
    fun betaSuffixIsIgnoredWhenComparing() {
        val s = updateCardState("0.9.73-beta", "0.9.73", busy = false, error = null, cached = false)
        assertEquals(UpdatePhase.Current, s.phase)
    }

    @Test
    fun localAheadOfSource() {
        val s = updateCardState("0.9.74", "0.9.73", busy = false, error = null, cached = false)
        assertEquals(UpdatePhase.Ahead, s.phase)
        assertFalse(s.newer)
    }

    @Test
    fun cachedNewerAsksToRecheck() {
        val s = updateCardState("0.9.73", "0.9.74", busy = false, error = null, cached = true)
        assertEquals(UpdatePhase.Cached, s.phase)
        assertEquals("上次查到的版本", s.latestLabel)
        assertEquals("上次查到有新版，建议重新检测确认。", s.description)
    }

    @Test
    fun cachedEqualSaysNotRecheckedYet() {
        val s = updateCardState("0.9.73", "0.9.73", busy = false, error = null, cached = true)
        assertEquals(UpdatePhase.Cached, s.phase)
        assertEquals("这里保留上次结果，尚未重新检测。", s.description)
    }

    @Test
    fun errorOffersRecheck() {
        val s = updateCardState("0.9.73", null, busy = false, error = "HTTP 404", cached = false)
        assertEquals(UpdatePhase.Error, s.phase)
        assertEquals("重新检测", s.primaryLabel)
        assertEquals(UpdateAction.Check, s.primaryAction)
        assertTrue(s.actionsEnabled)
    }

    @Test
    fun busyWinsOverEverything() {
        val s = updateCardState("0.9.73", "0.9.74", busy = true, error = "x", cached = true)
        assertEquals(UpdatePhase.Checking, s.phase)
    }
}
