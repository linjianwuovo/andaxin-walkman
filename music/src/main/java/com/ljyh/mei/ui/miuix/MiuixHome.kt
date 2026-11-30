/*
 * SPDX-License-Identifier: GPL-3.0-only
 * Presentation adapted from Melox, commit ecd04c5e8d77993071263a38b4cee5b5ddcec8ba.
 * Modified for Andaxin: existing provider data, navigation, actions and playback owners;
 * official Miuix 0.9.5-beta04 APIs. No Melox backend or artwork is included.
 * Exact source paths and modification details: assets/licenses/melox-adaptations.txt.
 */
package com.ljyh.mei.ui.miuix

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import coil3.compose.AsyncImage
import com.ljyh.mei.source.api.*
import com.ljyh.mei.ui.component.item.TrackMenuTrigger
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.icons.SfIcon
import top.yukonga.miuix.kmp.basic.*

@Composable
internal fun MiuixHomeSection(section: SourceFeedSection, onOpen: (ContentRef) -> Unit,
    onPlay: (List<Track>, Int) -> Unit, onMore: (Track, Rect) -> Unit,
    onAction: (SourceFeedCard) -> Unit, loadingCard: String?, menuAnchorState: GlasmioMenuAnchorState?) {
    val tracks = remember(section.items) { section.items.filterIsInstance<SourceItem.TrackItem>().map { it.track } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(section.title, Modifier.padding(horizontal = 16.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (section.layout == SourceFeedLayout.TRACKS) {
            Card(Modifier.padding(horizontal = 16.dp), insideMargin = PaddingValues(0.dp)) {
                tracks.forEachIndexed { index, track ->
                    MiuixListRow(track.title, subtitle = track.artists.joinToString(" / ") { it.name },
                        leading = { AsyncImage(track.artworkUrl, null, Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop) },
                        onClick = { onPlay(tracks, index) }, trailing = {
                            TrackMenuTrigger(menuAnchorState, { onMore(track, it) }) { modifier, open ->
                                IconButton(onClick = open, modifier = modifier) { SfIcon("ellipsis", "更多") }
                            }
                        })
                }
            }
        } else LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (section.cards.isNotEmpty()) itemsIndexed(section.cards, key = { index, card -> "${card.id}:$index" }) { _, card ->
                MiuixArtworkTile(card.title, card.subtitle, card.artworkUrl, section.layout == SourceFeedLayout.HERO,
                    enabled = loadingCard != card.id, onClick = { onAction(card) })
            } else itemsIndexed(section.items, key = { index, value -> "${value.ref}:$index" }) { index, value ->
                MiuixArtworkTile(value.title, "", value.artworkUrl, section.layout == SourceFeedLayout.HERO) {
                    if (value is SourceItem.TrackItem) {
                        val rawIndex = section.items.take(index).count { it is SourceItem.TrackItem }
                        onPlay(tracks, rawIndex)
                    } else onOpen(value.ref)
                }
            }
        }
    }
}

@Composable
internal fun MiuixArtworkTile(title: String, subtitle: String, artwork: String?, hero: Boolean = false,
    enabled: Boolean = true, onClick: () -> Unit) {
    Card(onClick = { if (enabled) onClick() }, modifier = Modifier.width(if (hero) 260.dp else 156.dp),
        insideMargin = PaddingValues(10.dp)) {
        AsyncImage(artwork, null, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
        Text(title, Modifier.padding(top = 10.dp), fontWeight = FontWeight.SemiBold, maxLines = 2)
        if (subtitle.isNotBlank()) Text(subtitle, fontSize = 12.sp, maxLines = 2)
        if (!enabled) com.ljyh.mei.ui.style.MusicLinearProgressIndicator(Modifier.fillMaxWidth())
    }
}
