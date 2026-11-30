/*
 * SPDX-License-Identifier: GPL-3.0-only
 * Presentation adapted from Melox, commit ecd04c5e8d77993071263a38b4cee5b5ddcec8ba.
 * Modified for Andaxin: existing provider data, navigation, actions and playback owners;
 * official Miuix 0.9.5-beta04 APIs. No Melox backend or artwork is included.
 * Exact source paths and modification details: assets/licenses/melox-adaptations.txt.
 */
package com.ljyh.mei.ui.miuix

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.*
import androidx.media3.common.Player
import com.ljyh.mei.constants.MiniPlayerHeight
import com.ljyh.mei.extensions.togglePlayPause
import com.ljyh.mei.ui.component.player.*
import com.ljyh.mei.ui.component.player.component.LyricScreen
import com.ljyh.mei.ui.component.player.component.applemusic.PlayerQueuePage
import com.ljyh.mei.ui.component.player.overlay.PlayerOverlayHandler
import com.ljyh.mei.ui.component.player.state.PlayerStateContainer
import com.ljyh.mei.ui.component.sheet.BottomSheet
import com.ljyh.mei.ui.component.sheet.LocalPlayerSheet
import com.ljyh.mei.ui.component.sheet.playerArtwork
import io.github.neoruaa.glasmio.scaffold.GlasmioBottomSheetState
import io.github.neoruaa.glasmio.scaffold.HorizontalSwipeDirection
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@RequiresApi(Build.VERSION_CODES.S)
@Composable
internal fun MiuixPlayer(state: GlasmioBottomSheetState, modifier: Modifier,
    stateContainer: PlayerStateContainer, overlayHandler: PlayerOverlayHandler,
    collapsedBackdrop: Backdrop, miniPlayerVerticalOffset: () -> Dp) {
    val container = stateContainer
    val connection = container.playerConnection
    val onBackgroundReady by rememberUpdatedState(LocalPlayerBackgroundReadyChanged.current)
    DisposableEffect(Unit) {
        onBackgroundReady(true)
        onDispose { onBackgroundReady(false) }
    }
    val layers = LocalPlayerSheet.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    val sheetPresentation = rememberPlayerSheetPresentation(state)
    SideEffect { layers?.coverSwipeEnabled = page == 0 }
    DisposableEffect(layers) { onDispose { layers?.coverSwipeEnabled = false } }
    val lyricsRequest = LocalPlayerLyricsRequest.current
    LaunchedEffect(lyricsRequest?.value) {
        if (lyricsRequest?.value == true) { page = 1; layers?.expand(); lyricsRequest.value = false }
    }
    DisposableEffect(overlayHandler, layers) {
        overlayHandler.onShowPlaylist = { page = 2; layers?.expand() }
        onDispose { overlayHandler.onShowPlaylist = null }
    }
    BackHandler(state.isExpanded && page != 0) { page = 0 }
    BottomSheet(state = state, modifier = modifier, collapsedDragOffset = miniPlayerVerticalOffset,
        collapsedDragHeight = MiniPlayerHeight, transitionBackdrop = collapsedBackdrop,
        onDismiss = { connection.player.stop(); connection.player.clearMediaItems() },
        onHorizontalSwipe = if (sheetPresentation.isCollapsed) null else { direction ->
            when (direction) {
                HorizontalSwipeDirection.Left -> connection.seekToNext()
                HorizontalSwipeDirection.Right -> connection.seekToPrevious()
            }
        },
        backgroundContent = { Box(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.background)) },
        collapsedContent = { gestures ->
            MiuixMiniPlayer(container, gestures, { layers?.expand() },
                { page = 2; layers?.expand() }, overlayHandler::showMoreAction)
        }) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                IconButton({ layers?.collapse() }) { SfIcon("chevron.down", "收起播放器") }
                TextButton("正在播放", { page = 0 })
                IconButton(overlayHandler::showMoreAction) { SfIcon("ellipsis", "更多操作") }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                if (maxWidth > maxHeight && page == 0) Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    MiuixPlayerArtwork(Modifier.weight(1f).padding(20.dp))
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        MiuixPlayerMetadata(container, overlayHandler)
                    }
                } else when (page) {
                    1 -> MiuixLyrics(container, overlayHandler, Modifier.fillMaxSize())
                    2 -> MiuixQueue(connection, Modifier.fillMaxSize())
                    else -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center) {
                        MiuixPlayerArtwork(Modifier.weight(1f).padding(vertical = 24.dp).widthIn(max = 420.dp))
                        MiuixPlayerMetadata(container, overlayHandler)
                    }
                }
            }
            MiuixSeekBar(container)
            MiuixTransport(container)
            MiuixPlaybackModes(container)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton(if (page == 1) "封面" else "歌词", { page = if (page == 1) 0 else 1 })
                TextButton("播放队列", { page = 2 })
                TextButton("定时", overlayHandler::showSleepTimer)
                TextButton("设置", overlayHandler::showBottomAction)
            }
        }
    }
}

@Composable
private fun MiuixPlayerArtwork(modifier: Modifier) {
    val artwork = LocalPlayerArtwork.current
    Box(modifier, contentAlignment = Alignment.Center) {
        if (artwork != null) Image(artwork.second, null,
            Modifier.fillMaxWidth().aspectRatio(1f).playerArtwork(cornerRadius = { 24.dp })
                .clip(RoundedCornerShape(24.dp)), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun MiuixPlayerMetadata(container: PlayerStateContainer, overlay: PlayerOverlayHandler) {
    container.mediaMetadata.value?.let { metadata ->
        TextButton(metadata.title, { overlay.showSongInfo(metadata) })
        TextButton(metadata.artists.joinToString(" / ") { it.name },
            { overlay.showAlbumArtist(metadata.album, metadata.artists, metadata.coverUrl) })
        IconButton({ container.playerViewModel.like(metadata) }, enabled = container.canLike.value) {
            SfIcon(if (container.isLiked.value) "heart.fill" else "heart", "喜欢")
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun MiuixTransport(container: PlayerStateContainer) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly) {
        IconButton({ container.playerConnection.seekToPrevious() }, enabled = container.canSkipPrevious.value) { SfIcon("backward.end.fill", "上一首") }
        IconButton({ miuixTogglePlayback(container) }, minWidth = 72.dp, minHeight = 72.dp) {
            SfIcon(if (container.isPlaying.value) "pause.fill" else "play.fill", "播放或暂停", size = 36.dp)
        }
        IconButton({ container.playerConnection.seekToNext() }, enabled = container.canSkipNext.value) { SfIcon("forward.end.fill", "下一首") }
    }
}

@Composable
internal fun MiuixSeekBar(container: PlayerStateContainer) {
    val duration = container.duration.coerceAtLeast(0L)
    Column {
        Slider(value = container.sliderPosition.coerceIn(0f, duration.toFloat().coerceAtLeast(1f)),
            onValueChange = { container.isDragging = true; container.sliderPosition = it },
            enabled = duration > 0, valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
            onValueChangeFinished = {
                container.playerConnection.player.seekTo(container.sliderPosition.toLong().coerceIn(0L, duration))
                container.isDragging = false
            })
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(miuixTime(container.sliderPosition.toLong())); Text(miuixTime(duration))
        }
    }
}

internal fun miuixTime(milliseconds: Long): String {
    val seconds = milliseconds.coerceAtLeast(0) / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun MiuixPlaybackModes(container: PlayerStateContainer) {
    val connection = container.playerConnection
    val shuffle by connection.shuffleModeEnabled.collectAsState()
    val fm by connection.isFMMode.collectAsState()
    var repeat by remember(connection.player) { mutableIntStateOf(connection.player.repeatMode) }
    DisposableEffect(connection.player) {
        val listener = object : Player.Listener {
            override fun onRepeatModeChanged(repeatMode: Int) { repeat = repeatMode }
        }
        connection.player.addListener(listener)
        onDispose { connection.player.removeListener(listener) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        TextButton(if (shuffle) "随机播放 · 开" else "随机播放", {
            connection.service.setShuffleModeEnabled(!shuffle)
        }, enabled = !fm)
        TextButton(when (repeat) {
            Player.REPEAT_MODE_ONE -> "单曲循环"
            Player.REPEAT_MODE_ALL -> "列表循环"
            else -> "顺序播放"
        }, { connection.player.repeatMode = when (repeat) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        } }, enabled = !fm)
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal fun miuixTogglePlayback(container: PlayerStateContainer) {
    if (container.playbackState.value == Player.STATE_ENDED) {
        container.playerConnection.player.seekTo(0, 0)
        container.playerConnection.player.playWhenReady = true
    } else container.playerConnection.player.togglePlayPause()
}
