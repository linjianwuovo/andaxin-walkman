package com.ljyh.mei

import androidx.compose.runtime.staticCompositionLocalOf
import com.ljyh.mei.constants.AppAppearance

/** Presentation family supplied by the hosting app; playback and navigation remain owned by this module. */
enum class MusicUiStyle { Miuix, COUI, Glass }

val LocalMusicUiStyle = staticCompositionLocalOf { MusicUiStyle.Glass }

val LocalMusicHostDark = staticCompositionLocalOf<Boolean?> { null }

class MusicHostAppearance(
    val preference: AppAppearance,
    val onPreferenceChange: (AppAppearance) -> Unit,
)

val LocalMusicHostAppearance = staticCompositionLocalOf<MusicHostAppearance?> { null }

fun resolveMusicDark(
    preference: AppAppearance,
    systemDark: Boolean,
    hostDark: Boolean?,
): Boolean = hostDark ?: when (preference) {
    AppAppearance.System -> systemDark
    AppAppearance.Light -> false
    AppAppearance.Dark -> true
}
