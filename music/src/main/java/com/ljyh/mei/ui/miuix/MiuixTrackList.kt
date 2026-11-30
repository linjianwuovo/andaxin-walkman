/*
 * SPDX-License-Identifier: GPL-3.0-only
 * Presentation adapted from Melox, commit ecd04c5e8d77993071263a38b4cee5b5ddcec8ba.
 * Modified for Andaxin: existing provider data, navigation, actions and playback owners;
 * official Miuix 0.9.5-beta04 APIs. No Melox backend or artwork is included.
 * Exact source paths and modification details: assets/licenses/melox-adaptations.txt.
 */
package com.ljyh.mei.ui.miuix

import com.ljyh.mei.data.model.mediaId

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import com.ljyh.mei.data.model.MediaMetadata
import com.ljyh.mei.ui.component.item.TrackMenuTrigger
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.icons.SfIcon
import top.yukonga.miuix.kmp.basic.*

@Composable
internal fun MiuixTrackList(tracks: List<MediaMetadata>, listState: LazyListState,
    padding: PaddingValues, onPlayAll: () -> Unit, onTrack: (MediaMetadata, Int) -> Unit,
    onMore: (MediaMetadata, Rect) -> Unit, anchor: GlasmioMenuAnchorState) {
    LazyColumn(state = listState, contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
        item("play-all") { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${tracks.size} 首歌曲", Modifier.padding(16.dp))
            TextButton("播放全部", onPlayAll, enabled = tracks.isNotEmpty())
        } }
        items(tracks.size, key = { "${tracks[it].mediaId}:$it" }) { rawIndex ->
            val track = tracks[rawIndex]
            Card(insideMargin = PaddingValues(0.dp)) {
                MiuixListRow(track.title, subtitle = track.artists.joinToString(" / ") { it.name },
                    leading = { AsyncImage(track.coverUrl, null, Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop) },
                    onClick = { onTrack(track, rawIndex) }, trailing = {
                        TrackMenuTrigger(anchor, { onMore(track, it) }) { modifier, open ->
                            IconButton(open, modifier = modifier) { SfIcon("ellipsis", "更多") }
                        }
                    })
            }
        }
    }
}
