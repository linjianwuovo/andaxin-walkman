package com.andaxin.core.schedule

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LiveStopPolicy] 竞态语义单测：只有"排自停时的那次启动仍是最新一次"才放行自停。
 *
 * 对齐 Android：`stopSelf(startId)` 仅在 startId 为最新一次启动时停服务；旧的到点自停协程
 * 不能收掉更新启动的前台服务（那会让倒计时停在一分钟不翻）。
 */
class LiveStopPolicyTest {

    @Test
    fun `latest start may stop itself`() {
        assertTrue(LiveStopPolicy.shouldStop(mineStartId = 7, latestStartId = 7))
    }

    @Test
    fun `stale delayed stop cannot stop a later start`() {
        // 旧协程排在 startId=7，后来又来了一次 startId=8（tick 每分钟递一发）——旧协程必须被挡下。
        assertFalse(LiveStopPolicy.shouldStop(mineStartId = 7, latestStartId = 8))
    }

    @Test
    fun `a stop never acts on a not-yet-seen newer id`() {
        // 防御：mine 早于 latest（latest 只会单调递增），任何 mine<latest 都不该停。
        assertFalse(LiveStopPolicy.shouldStop(mineStartId = 3, latestStartId = 5))
    }

    @Test
    fun `first start is allowed to stop itself`() {
        assertTrue(LiveStopPolicy.shouldStop(mineStartId = 1, latestStartId = 1))
    }
}