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

    @Test
    fun releaseTagsWithDateSuffixKeepNumericVersion() {
        assertEquals("0.9.79", versionFromTag("v0.9.79-20261224-stable"))
        assertEquals("0.9.78", versionFromTag("v0.9.78-beta-chat-20261224-r1"))
        assertEquals("0.9.80", versionFromTag("v0.9.80"))
        assertEquals("", versionFromTag("not-a-version"))
        assertTrue(versionNewer(versionFromTag("v0.9.79-20261224-stable"), "0.9.52"))
        assertFalse(versionNewer(versionFromTag("v0.9.79-20261224-stable"), "0.9.79"))
    }

    @Test
    fun apkUrlComesFromReleaseAssetsInsteadOfLegacyName() {
        val html = "<a href=\"/linjianwuovo/andaxin-walkman/releases/download/v0.9.79-20261224-stable/AndaXin-0.9.79.apk\">"
        assertEquals(
            "https://github.com/linjianwuovo/andaxin-walkman/releases/download/v0.9.79-20261224-stable/AndaXin-0.9.79.apk",
            apkUrlFromExpandedAssets(html),
        )
        assertNull(apkUrlFromExpandedAssets("<a href=\"/x/README.md\">"))
    }

    @Test
    fun probeSuffixDoesNotBreakVersionComparison() {
        assertEquals("0.9.79", plainOf("0.9.79-t1-ui-probe"))
        assertFalse(versionNewer("0.9.79", "0.9.79-t1-ui-probe"))
    }

    @Test
    fun updateMetadataFallsBackToMirrors() {
        val atom = updateAtomUrls()
        assertEquals(UpdateFeed.ATOM, atom.first())
        assertTrue(atom.any { it == MIRROR_GH_PROXY + UpdateFeed.ATOM })
        val assets = releaseAssetUrls("v0.9.80-20261224-stable")
        assertEquals("${UpdateFeed.BASE}/releases/expanded_assets/v0.9.80-20261224-stable", assets.first())
        assertTrue(assets.any { it.startsWith(MIRROR_GHPROXY_NET) })
    }

    @Test
    fun downloadCandidatesPreferMirrorsThenDirect() {
        val apk = "${UpdateFeed.BASE}/releases/download/v0.9.80-20261224-stable/AndaXin-0.9.80.apk"
        assertEquals(
            listOf(MIRROR_GHPROXY_NET + apk, MIRROR_GH_PROXY + apk, apk),
            downloadCandidates(apk),
        )
        // 第三方链接不能被拼到本项目的加速镜像上
        val other = "https://example.com/some.apk"
        assertEquals(listOf(other), downloadCandidates(other))
    }

    @Test
    fun apkHeadMustBeZipMagic() {
        assertTrue(looksLikeApkHead(byteArrayOf(0x50, 0x4B, 0x03, 0x04)))
        assertFalse(looksLikeApkHead(byteArrayOf(0x3C, 0x21, 0x44, 0x4F)))
        assertFalse(looksLikeApkHead(byteArrayOf(0x50, 0x4B)))
    }
}
