package com.andaxin.core.settings

import android.os.Build
import java.util.concurrent.TimeUnit

/** Reads only ROM identifiers needed by the appearance policy. */
class AndroidRomDetector(
    private val buildSnapshot: () -> RomSnapshot = {
        RomSnapshot(
            display = Build.DISPLAY,
            fingerprint = Build.FINGERPRINT,
            incremental = Build.VERSION.INCREMENTAL,
            buildId = Build.ID,
        )
    },
    private val readProperty: (String) -> String? = ::readRomProperty,
) {
    fun snapshot(): RomSnapshot {
        val properties = PropertyKeys.mapNotNull { key ->
            runCatching { readProperty(key)?.trim() }.getOrNull()
                ?.takeIf(String::isNotBlank)?.let { key to it }
        }.toMap()
        return buildSnapshot().copy(properties = properties)
    }

    companion object {
        internal val PropertyKeys = listOf(
            "ro.miui.ui.version.name",
            "ro.mi.os.version.name",
            "ro.mi.os.version.code",
            "ro.build.version.oplusrom",
            "ro.build.version.opporom",
            "ro.build.version.realmeui",
        )
    }
}

private fun readRomProperty(key: String): String? {
    val process = ProcessBuilder("/system/bin/getprop", key).redirectErrorStream(true).start()
    return try {
        if (process.waitFor(500, TimeUnit.MILLISECONDS) && process.exitValue() == 0) {
            process.inputStream.bufferedReader().use { it.readText().trim() }
        } else null
    } finally {
        process.destroy()
    }
}
