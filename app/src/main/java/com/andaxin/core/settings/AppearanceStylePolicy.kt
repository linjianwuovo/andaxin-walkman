package com.andaxin.core.settings

import java.util.Locale

/** Persisted user preference; Auto delegates to [detectAppearanceStyle]. */
enum class AppearanceStyle {
    Auto,
    Xiaomi,
    COUI,
    Glass;

    companion object {
        fun parse(value: String?): AppearanceStyle =
            values().firstOrNull { it.name == value && it != Auto } ?: Glass
    }
}

/** ROM identifiers supplied by the platform adapter, kept injectable for deterministic policy tests. */
data class RomSnapshot(
    val display: String? = null,
    val fingerprint: String? = null,
    val incremental: String? = null,
    val buildId: String? = null,
    val properties: Map<String, String> = emptyMap(),
)

/** Explicit user choice wins; Auto always re-evaluates the current ROM snapshot. */
fun resolveAppearanceStyle(preference: AppearanceStyle, rom: RomSnapshot?): AppearanceStyle =
    if (preference == AppearanceStyle.Auto) detectAppearanceStyle(rom) else preference

/** Resolve only from ROM/build identifiers, never from device manufacturer or brand. */
fun detectAppearanceStyle(rom: RomSnapshot?): AppearanceStyle {
    if (rom == null) return AppearanceStyle.Glass

    val identifiers = buildList {
        rom.display?.let(::add)
        rom.fingerprint?.let(::add)
        rom.incremental?.let(::add)
        rom.buildId?.let(::add)
        rom.properties.forEach { (key, value) ->
            if (key.isNotBlank() && value.isNotBlank()) {
                add(key)
                add(value)
            }
        }
    }.joinToString(" ").normalizedRomText()

    val xiaomiFingerprint = rom.fingerprint
        ?.substringBefore('/')
        ?.equals("xiaomi", ignoreCase = true) == true

    return when {
        xiaomiFingerprint ||
            identifiers.contains("hyperos") ||
            identifiers.contains("miui") ||
            identifiers.contains("romiuiuiversionname") -> AppearanceStyle.Xiaomi
        identifiers.contains("coloros") ||
            identifiers.contains("realmeui") ||
            identifiers.contains("oplusrom") -> AppearanceStyle.COUI
        else -> AppearanceStyle.Glass
    }
}

private fun String.normalizedRomText(): String =
    lowercase(Locale.ROOT).filter(Char::isLetterOrDigit)
