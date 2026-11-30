/*
 * SPDX-License-Identifier: GPL-3.0-only
 * Presentation adapted from Melox, commit ecd04c5e8d77993071263a38b4cee5b5ddcec8ba.
 * Modified for Andaxin: existing provider data, navigation, actions and playback owners;
 * official Miuix 0.9.5-beta04 APIs. No Melox backend or artwork is included.
 * Exact source paths and modification details: assets/licenses/melox-adaptations.txt.
 */
package com.ljyh.mei.ui.miuix

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.*
import androidx.media3.common.Player
import androidx.media3.common.MediaItem
import androidx.media3.common.Timeline
import com.ljyh.mei.playback.PlayerConnection
import com.ljyh.mei.playback.playbackOrderIndices
import com.ljyh.mei.playback.queueEntryId
import com.ljyh.mei.data.model.metadata
import com.ljyh.mei.ui.component.player.component.applemusic.PlayerQueuePage
import io.github.neoruaa.glasmio.icons.SfIcon
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.TextButton
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

internal data class MiuixQueueEntry(val key: String, val mediaItem: MediaItem, val rawIndex: Int)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun Player.miuixQueueEntries(): List<MiuixQueueEntry> = playbackOrderIndices().map { rawIndex ->
    val mediaItem = getMediaItemAt(rawIndex)
    val key = mediaItem.queueEntryId ?: currentTimeline.getWindow(rawIndex, Timeline.Window()).uid
        .let { "window:$it" }
    MiuixQueueEntry(key, mediaItem, rawIndex)
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun MiuixQueue(connection: PlayerConnection, modifier: Modifier = Modifier) {
    val player = connection.player
    val title by connection.queueTitle.collectAsState()
    val currentIndex by connection.currentMediaItemIndex.collectAsState()
    var entries by remember(player) { mutableStateOf(player.miuixQueueEntries()) }
    var advanced by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                    Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_MEDIA_METADATA_CHANGED)) entries = player.miuixQueueEntries()
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        val latest = player.miuixQueueEntries().toMutableList()
        val fromIndex = latest.indexOfFirst { it.key == from.key }
        val toIndex = latest.indexOfFirst { it.key == to.key }
        if (fromIndex >= 0 && toIndex >= 0 && fromIndex != toIndex) {
            val rawFrom = latest[fromIndex].rawIndex
            val rawTo = latest[toIndex].rawIndex
            latest.add(toIndex, latest.removeAt(fromIndex))
            if (player.shuffleModeEnabled) player.setPlaybackOrder(latest.map { it.rawIndex }, userEdit = true)
            else player.moveMediaItem(rawFrom, rawTo)
            entries = player.miuixQueueEntries()
        }
    }
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title ?: "播放队列", fontSize = 22.sp, modifier = Modifier.padding(12.dp).weight(1f))
            TextButton(if (advanced) "歌曲列表" else "队列管理", { advanced = !advanced })
        }
        if (advanced) PlayerQueuePage(playerConnection = connection, modifier = Modifier.weight(1f), horizontalPadding = 8.dp)
        else LazyColumn(state = listState, modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(entries, key = { it.key }) { entry ->
                ReorderableItem(reorder, key = entry.key) {
                    val metadata = entry.mediaItem.metadata
                    Card(insideMargin = PaddingValues(0.dp)) {
                        MiuixListRow(metadata?.title ?: entry.mediaItem.mediaMetadata.title?.toString().orEmpty(),
                            subtitle = metadata?.artists?.joinToString(" / ") { it.name },
                            detail = if (entry.rawIndex == currentIndex) "正在播放" else null,
                            onClick = {
                                player.miuixQueueEntries().firstOrNull { it.key == entry.key }?.let {
                                    connection.service.queueManager.seekToQueueEntry(it.key)
                                }
                            }, trailing = {
                                Row {
                                    IconButton({
                                        val latest = player.miuixQueueEntries()
                                        latest.firstOrNull { it.key == entry.key }?.let {
                                            if (latest.size > 1) player.removeMediaItem(it.rawIndex)
                                        }
                                    }, enabled = entries.size > 1) { SfIcon("minus.circle", "从队列移除") }
                                    Box(Modifier.longPressDraggableHandle().padding(12.dp)) { SfIcon("line.3.horizontal", "拖动排序") }
                                }
                            })
                    }
                }
            }
        }
    }
}
