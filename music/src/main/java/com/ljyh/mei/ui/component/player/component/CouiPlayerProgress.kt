/* SPDX-License-Identifier: GPL-3.0-only
 * Andaxin: official COUI slider; existing rail clock and quality/service owners retained.
 */
package com.ljyh.mei.ui.component.player.component

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ljyh.mei.source.api.TrackRefCodec
import com.ljyh.mei.ui.local.LocalPlayerConnection
import com.ljyh.mei.ui.coui.CouiSlider
import com.ljyh.mei.utils.TimeUtils.makeTimeString
import io.github.suqi8.coui.kmp.basic.Text
import kotlin.math.roundToLong

@Composable
internal fun CouiPlayerProgress(position: Long, duration: Long, onPositionChange: (Long) -> Unit,
    modifier: Modifier, onTrackTopChanged: ((Float) -> Unit)?,
    onQualityMenuVisibilityChanged: (Boolean) -> Unit, viewportBounds: Rect?) {
    val connection = LocalPlayerConnection.current
    val mediaId = connection?.mediaMetadata?.collectAsStateWithLifecycle()?.value?.trackRef?.let(TrackRefCodec::mediaId)
    val quality = connection?.currentMusicQuality?.collectAsStateWithLifecycle()?.value
    val available = connection?.availableMusicQualities?.collectAsStateWithLifecycle()?.value.orEmpty()
    val loading = connection?.isLoadingMusicQualities?.collectAsStateWithLifecycle()?.value ?: false
    val localInfo = connection?.localPlaybackInfo?.collectAsStateWithLifecycle()?.value
    val playingLocal = connection?.isPlayingLocalSource?.collectAsStateWithLifecycle()?.value ?: false
    val qualityStyle = MaterialTheme.typography.labelSmall
    val rail = playerRailClock(position, duration, mediaId)
    val range = 0f..rail.durationMs.coerceAtLeast(1).toFloat()
    var dragging by remember(rail.seekSession) { mutableStateOf(false) }
    var preview by remember(rail.seekSession) { mutableFloatStateOf(rail.positionMs.toFloat()) }
    val value = (if (dragging) preview else rail.positionMs.toFloat()).coerceIn(range)
    Column(modifier) {
        key(rail.seekSession) {
            CouiSlider(value, { preview = it; dragging = true },
                Modifier.fillMaxWidth().onGloballyPositioned { onTrackTopChanged?.invoke(it.boundsInRoot().top) },
                valueRange = range, enabled = rail.seekEnabled,
                onValueChangeFinished = {
                    if (rail.canCommitSeek()) onPositionChange(preview.roundToLong())
                    dragging = false
                })
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(makeTimeString(value.toLong()), Modifier.weight(1f))
            PlayerQualityDropdown(quality = quality, mediaId = mediaId, availableQualities = available,
                isLoading = loading, localPlaybackInfo = localInfo, isPlayingLocalSource = playingLocal,
                onMenuOpened = { connection?.refreshAvailableMusicQualities() },
                onQualitySelected = { connection?.changeQuality(it) },
                style = qualityStyle, color = Color.White.copy(alpha = 0.8f),
                onLocalSourceSelected = { connection?.useLocalSource() },
                onMenuVisibilityChanged = onQualityMenuVisibilityChanged, viewportBounds = viewportBounds)
            Text(if (rail.durationMs > 0) makeTimeString(rail.durationMs) else "-:--",
                Modifier.weight(1f), textAlign = TextAlign.End)
        }
    }
}
