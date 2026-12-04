package com.andaxin.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.cancellation.CancellationException

class AndroidRomDetectorTest {
    @Test fun nonblankPropertySelectsXiaomiOnUnbrandedBuild() {
        var propertyReads = 0
        val snapshot = AndroidRomDetector(
            buildSnapshot = { RomSnapshot(display = "release") },
            readProperty = {
                propertyReads++
                if (it == "ro.miui.ui.version.name") " V816 " else error("Xiaomi detection should stop property reads")
            },
        ).snapshot()

        assertEquals(1, propertyReads)
        assertEquals("V816", snapshot.properties["ro.miui.ui.version.name"])
        assertEquals(AppearanceStyle.Xiaomi, resolveAppearanceStyle(AppearanceStyle.Auto, snapshot))
    }

    @Test fun blankMiuiAndFailedReadsDoNotOverrideColorOs() {
        val snapshot = AndroidRomDetector(
            buildSnapshot = { RomSnapshot(display = "ColorOS 15") },
            readProperty = {
                if (it == "ro.miui.ui.version.name") "  " else error("property unavailable")
            },
        ).snapshot()

        assertFalse(snapshot.properties.containsKey("ro.miui.ui.version.name"))
        assertEquals(AppearanceStyle.COUI, resolveAppearanceStyle(AppearanceStyle.Auto, snapshot))
        assertEquals(AppearanceStyle.Glass, resolveAppearanceStyle(AppearanceStyle.Glass, snapshot))
    }

    @Test fun unavailablePropertiesKeepUnknownRomFallback() {
        val snapshot = AndroidRomDetector(
            buildSnapshot = { RomSnapshot(fingerprint = "vendor/device/release-keys") },
            readProperty = { null },
        ).snapshot()

        assertEquals(AppearanceStyle.Glass, resolveAppearanceStyle(AppearanceStyle.Auto, snapshot))
    }

    @Test fun manualStyleSkipsRomPropertyReads() {
        var propertyReads = 0
        val snapshot = AndroidRomDetector(
            buildSnapshot = { RomSnapshot(display = "release") },
            readProperty = { propertyReads++; error("manual style must not inspect ROM properties") },
        ).snapshot(AppearanceStyle.COUI)

        assertEquals(0, propertyReads)
        assertEquals(AppearanceStyle.COUI, resolveAppearanceStyle(AppearanceStyle.COUI, snapshot))
    }

    @Test fun manualSnapshotCanLaterResolveAutoStyle() {
        var propertyReads = 0
        val detector = AndroidRomDetector(
            buildSnapshot = { RomSnapshot(display = "release") },
            readProperty = {
                propertyReads++
                if (it == "ro.miui.ui.version.name") " V816 " else error("Xiaomi detection should stop property reads")
            },
        )

        val manual = detector.snapshot(AppearanceStyle.COUI)
        assertEquals(AppearanceStyle.COUI, resolveAppearanceStyle(AppearanceStyle.COUI, manual))
        assertEquals(0, propertyReads)

        val automatic = detector.snapshot()
        assertEquals(1, propertyReads)
        assertEquals(AppearanceStyle.Xiaomi, resolveAppearanceStyle(AppearanceStyle.Auto, automatic))
    }

    @Test fun XiaomiFingerprintSkipsRomPropertyReads() {
        var propertyReads = 0
        val detector = AndroidRomDetector(
            buildSnapshot = {
                RomSnapshot(
                    fingerprint = "Xiaomi/venus/venus:17/CP2A.260605.016/OS4.0.4.0.XPBCNXM:user/release-keys",
                )
            },
            readProperty = { propertyReads++; error("Xiaomi fingerprint already identifies the ROM") },
        )

        val build = detector.buildIdentifiers()
        assertEquals(AppearanceStyle.Xiaomi, resolveAppearanceStyle(AppearanceStyle.Auto, build))
        assertEquals(build, detector.snapshot(build))
        assertEquals(0, propertyReads)
    }

    @Test fun XiaomiBuildIdentifierSkipsLowerPrecedencePropertyReads() {
        var propertyReads = 0
        val snapshot = AndroidRomDetector(
            buildSnapshot = { RomSnapshot(display = "HyperOS release") },
            readProperty = { propertyReads++; error("Xiaomi build id already wins policy precedence") },
        ).snapshot()

        assertEquals(0, propertyReads)
        assertEquals(AppearanceStyle.Xiaomi, resolveAppearanceStyle(AppearanceStyle.Auto, snapshot))
    }

    @Test fun propertyCancellationIsPropagated() {
        val cancellation = CancellationException("property read cancelled")
        var propagated: CancellationException? = null
        try {
            AndroidRomDetector(
                buildSnapshot = { RomSnapshot(display = "release") },
                readProperty = { throw cancellation },
            ).snapshot()
        } catch (error: CancellationException) {
            propagated = error
        }

        assertTrue(propagated === cancellation)
    }
}
