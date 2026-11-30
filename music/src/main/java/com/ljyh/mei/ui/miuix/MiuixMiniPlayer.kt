/*
 * SPDX-License-Identifier: GPL-3.0-only
 * Presentation adapted from Melox, commit ecd04c5e8d77993071263a38b4cee5b5ddcec8ba.
 * Modified for Andaxin: existing provider data, navigation, actions and playback owners;
 * official Miuix 0.9.5-beta04 APIs. No Melox backend or artwork is included.
 * Exact source paths and modification details: assets/licenses/melox-adaptations.txt.
 */
package com.ljyh.mei.ui.miuix

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.ljyh.mei.extensions.togglePlayPause
import com.ljyh.mei.ui.component.player.LocalPlayerArtwork
import com.ljyh.mei.ui.component.player.state.PlayerStateContainer
import com.ljyh.mei.ui.component.sheet.LocalPlayerSheet
import io.github.neoruaa.glasmio.icons.SfIcon
import top.yukonga.miuix.kmp.basic.*

@Composable
internal fun MiuixMiniPlayer(container: PlayerStateContainer, gestures: Modifier,
    onExpand: () -> Unit, onQueue: () -> Unit, onMore: () -> Unit) {
    val metadata = container.mediaMetadata.value
    val artwork = LocalPlayerArtwork.current
    val sheet = LocalPlayerSheet.current
    SideEffect { sheet?.miniArtworkCornerRadius = 10.dp }
    Card(Modifier.fillMaxWidth().then(gestures).clickable(onClick = onExpand), insideMargin = PaddingValues(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (artwork != null) Image(artwork.second, null, Modifier.size(44.dp)
                .onGloballyPositioned { coordinates ->
                    sheet?.miniArtworkCoordinates = coordinates
                    sheet?.miniLayoutBounds(coordinates)?.let { sheet.miniArtworkBounds = it }
                }.drawWithContent { if (sheet?.sharesArtwork != true) drawContent() }
                .clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f)) {
                Text(metadata?.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(metadata?.artists?.joinToString(" / ") { it.name }.orEmpty(), fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton({ miuixTogglePlayback(container) }) {
                SfIcon(if (container.isPlaying.value) "pause.fill" else "play.fill", "播放或暂停")
            }
            IconButton(onQueue) { SfIcon("list.bullet", "播放队列") }
            IconButton(onMore) { SfIcon("ellipsis", "更多") }
        }
    }
}
