package com.andaxin.core.settings

import android.os.Build
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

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
    fun snapshot(): RomSnapshot = snapshot(AppearanceStyle.Auto)

    fun buildIdentifiers(): RomSnapshot = buildSnapshot.invoke()

    fun snapshot(preference: AppearanceStyle): RomSnapshot = snapshot(buildIdentifiers(), preference)

    fun snapshot(build: RomSnapshot, preference: AppearanceStyle = AppearanceStyle.Auto): RomSnapshot {
        val buildStyle = detectAppearanceStyle(build)
        // Manual styles never use ROM policy; a Xiaomi build identifier also wins policy precedence.
        if (preference != AppearanceStyle.Auto || buildStyle == AppearanceStyle.Xiaomi) return build

        val properties = linkedMapOf<String, String>()
        val keysToRead = if (buildStyle == AppearanceStyle.COUI) XiaomiPropertyKeys else PropertyKeys
        for (key in keysToRead) {
            if (Thread.currentThread().isInterrupted) break
            val value = try {
                readProperty(key)?.trim()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (interrupted: InterruptedException) {
                Thread.currentThread().interrupt()
                break
            } catch (_: Exception) {
                null
            }
            if (!value.isNullOrBlank()) {
                properties[key] = value
                if (detectAppearanceStyle(build.copy(properties = properties)) == AppearanceStyle.Xiaomi) {
                    return build.copy(properties = properties)
                }
            }
        }
        return build.copy(properties = properties)
    }

    companion object {
        internal val XiaomiPropertyKeys = listOf(
            "ro.miui.ui.version.name",
            "ro.mi.os.version.name",
            "ro.mi.os.version.code",
        )
        internal val PropertyKeys = XiaomiPropertyKeys + listOf(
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
        if (process.isAlive) process.destroyForcibly() else process.destroy()
    }
}
