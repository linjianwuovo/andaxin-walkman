/*
 * SPDX-License-Identifier: GPL-3.0-only
 * Presentation adapted from Melox, commit ecd04c5e8d77993071263a38b4cee5b5ddcec8ba.
 * Modified for Andaxin: existing provider data, navigation, actions and playback owners;
 * official Miuix 0.9.5-beta04 APIs. No Melox backend or artwork is included.
 * Exact source paths and modification details: assets/licenses/melox-adaptations.txt.
 */
package com.ljyh.mei.ui.miuix

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ljyh.mei.ui.component.player.component.LyricScreen
import com.ljyh.mei.ui.component.player.overlay.PlayerOverlayHandler
import com.ljyh.mei.ui.component.player.state.PlayerStateContainer

@Composable
internal fun MiuixLyrics(container: PlayerStateContainer, overlay: PlayerOverlayHandler, modifier: Modifier) {
    LyricScreen(lyricData = container.lyricLine, playerConnection = container.playerConnection,
        modifier = modifier, controlsVisible = container.controlsVisible,
        onToggleControls = { container.controlsVisible = it },
        onClick = { container.mediaMetadata.value?.let(overlay::showQQMusicSelection) },
        onLongClick = { container.mediaMetadata.value?.let(overlay::showQQMusicSelection) },
        contentPadding = PaddingValues(horizontal = 8.dp), centerMainLyric = true)
}
