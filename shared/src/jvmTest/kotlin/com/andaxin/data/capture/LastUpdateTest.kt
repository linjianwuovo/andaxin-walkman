package com.andaxin.data.capture

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 检测缓存带渠道后的读写口径。 */
class LastUpdateTest {
    private val r = Release("0.9.74", "v0.9.74", "12-12", "https://a/apk", "https://a/page")

    @Test
    fun roundTripCarriesChannel() {
        val c = checkNotNull(LastUpdate.fromJson(LastUpdate.toJson(r, newer = true, at = "12-12 18:00", channel = "beta")))
        assertEquals("0.9.74", c.release.version)
        assertEquals("v0.9.74", c.release.tag)
        assertEquals("https://a/apk", c.release.apkUrl)
        assertTrue(c.newer)
        assertEquals("12-12 18:00", c.at)
        assertEquals("beta", c.channel)
    }

    @Test
    fun legacyJsonWithoutChannelReadsBlank() {
        val raw = """{"version":"0.9.73","tag":"v0.9.73","date":"12-11","apkUrl":"https://a/a","pageUrl":"https://a/p","newer":false,"at":"12-11 09:00"}"""
        val c = checkNotNull(LastUpdate.fromJson(raw))
        assertEquals("0.9.73", c.release.version)
        assertEquals("", c.channel)
    }

    @Test
    fun blankJsonIsNull() {
        assertNull(LastUpdate.fromJson(""))
    }

    /** `-beta` 带渠道后缀的 tag 也得算 beta 线，且比版本时剥回主版本号。 */
    @Test
    fun betaChatTagIsBetaAndStripsToBaseVersion() {
        assertTrue(UpdateFeed.isBetaTag("v0.9.73-beta-chat"))
        assertTrue(UpdateFeed.isBetaTag("v0.9.73-beta"))
        assertFalse(UpdateFeed.isBetaTag("v0.9.73"))
        assertEquals("0.9.73", plainOf("0.9.73-beta-chat"))
        assertEquals("0.9.73", plainOf("0.9.73-beta"))
        assertEquals("0.9.74", plainOf("0.9.74"))
        assertTrue(versionNewer("0.9.74", "0.9.73-beta-chat"))
        assertFalse(versionNewer("0.9.73", "0.9.73-beta-chat"))
    }
}
