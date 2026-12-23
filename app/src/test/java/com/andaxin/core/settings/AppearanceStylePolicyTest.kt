package com.andaxin.core.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class AppearanceStylePolicyTest {
    @Test
    fun detectsXiaomiRomNamesFromBuildIdentifiers() {
        assertEquals(AppearanceStyle.Xiaomi, detectAppearanceStyle(RomSnapshot(display = "HyperOS 2.0")))
        assertEquals(AppearanceStyle.Xiaomi, detectAppearanceStyle(RomSnapshot(fingerprint = "xiaomi/miui/venus")))
        assertEquals(
            AppearanceStyle.Xiaomi,
            detectAppearanceStyle(RomSnapshot(fingerprint = "Xiaomi/venus/venus:17/CP2A.260605.016/OS4.0.4.0.XPBCNXM:user/release-keys")),
        )
        assertEquals(
            AppearanceStyle.Xiaomi,
            detectAppearanceStyle(RomSnapshot(properties = mapOf("ro.miui.ui.version.name" to "V816"))),
        )
    }

    @Test
    fun detectsCouiFromColorOsAndRealmeUiIdentifiers() {
        assertEquals(AppearanceStyle.COUI, detectAppearanceStyle(RomSnapshot(display = "ColorOS 15.0")))
        assertEquals(
            AppearanceStyle.COUI,
            detectAppearanceStyle(RomSnapshot(incremental = "realme UI 6.0.0")),
        )
        assertEquals(
            AppearanceStyle.COUI,
            detectAppearanceStyle(RomSnapshot(properties = mapOf("ro.build.version.realmeui" to "6.0"))),
        )
    }

    @Test
    fun unknownAndEmptySnapshotsFallBackToGlass() {
        assertEquals(AppearanceStyle.Glass, detectAppearanceStyle(null))
        assertEquals(AppearanceStyle.Glass, detectAppearanceStyle(RomSnapshot()))
        assertEquals(
            AppearanceStyle.Glass,
            detectAppearanceStyle(RomSnapshot(display = "AOSP", fingerprint = "google/akita")),
        )
    }

    @Test
    fun blankPropertiesAreNotRomEvidence() {
        assertEquals(
            AppearanceStyle.Glass,
            detectAppearanceStyle(RomSnapshot(properties = mapOf("ro.miui.ui.version.name" to ""))),
        )
        assertEquals(
            AppearanceStyle.COUI,
            detectAppearanceStyle(
                RomSnapshot(
                    display = "ColorOS 15",
                    properties = mapOf("ro.miui.ui.version.name" to " "),
                ),
            ),
        )
        assertEquals(
            AppearanceStyle.Glass,
            detectAppearanceStyle(RomSnapshot(properties = mapOf("" to "MIUI"))),
        )
        assertEquals(
            AppearanceStyle.Glass,
            detectAppearanceStyle(RomSnapshot(properties = mapOf("" to "\t"))),
        )
    }

    @Test
    fun manualChoiceWinsAndRomDetectionCanBeResolvedOnce() {
        val colorOs = RomSnapshot(display = "ColorOS 15")
        assertEquals(AppearanceStyle.Xiaomi, resolveAppearanceStyle(AppearanceStyle.Xiaomi, colorOs))
        assertEquals(AppearanceStyle.Glass, resolveAppearanceStyle(AppearanceStyle.Glass, colorOs))
        assertEquals(AppearanceStyle.COUI, resolveAppearanceStyle(AppearanceStyle.Auto, colorOs))
        assertEquals(AppearanceStyle.Xiaomi, resolveAppearanceStyle(AppearanceStyle.Auto, RomSnapshot(display = "MIUI 14")))
    }

    @Test
    fun missingInvalidOrLegacyAutomaticPreferenceFallsBackToLiquidGlass() {
        assertEquals(AppearanceStyle.Glass, AppearanceStyle.parse(null))
        assertEquals(AppearanceStyle.Glass, AppearanceStyle.parse("not-a-style"))
        assertEquals(AppearanceStyle.Glass, AppearanceStyle.parse("Auto"))
        assertEquals(AppearanceStyle.COUI, AppearanceStyle.parse("COUI"))
    }
}
