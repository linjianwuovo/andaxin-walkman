package com.andaxin.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AndroidRomDetectorTest {
    @Test fun nonblankPropertySelectsXiaomiOnUnbrandedBuild() {
        val snapshot = AndroidRomDetector(
            buildSnapshot = { RomSnapshot(display = "release") },
            readProperty = { if (it == "ro.miui.ui.version.name") " V816 " else "" },
        ).snapshot()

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
}
