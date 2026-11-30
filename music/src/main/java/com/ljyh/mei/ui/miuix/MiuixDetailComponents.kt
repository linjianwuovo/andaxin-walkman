/*
 * SPDX-License-Identifier: GPL-3.0-only
 * Presentation adapted from Melox, commit ecd04c5e8d77993071263a38b4cee5b5ddcec8ba.
 * Modified for Andaxin: existing provider data, navigation, actions and playback owners;
 * official Miuix 0.9.5-beta04 APIs. No Melox backend or artwork is included.
 * Exact source paths and modification details: assets/licenses/melox-adaptations.txt.
 */
package com.ljyh.mei.ui.miuix

import com.ljyh.mei.ui.component.item.trackPressViewport
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import io.github.neoruaa.glasmio.glass.glasmioMenuAnchor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.paging.compose.LazyPagingItems
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import com.ljyh.mei.constants.DetailPageHorizontalPadding
import com.ljyh.mei.constants.PlaylistCoverStyle
import com.ljyh.mei.constants.PlaylistCoverStyleKey
import com.ljyh.mei.constants.PlaylistTrackTableHeaderKey
import com.ljyh.mei.data.model.mediaId
import com.ljyh.mei.data.model.MediaMetadata
import com.ljyh.mei.ui.component.playlist.rememberCoverBackground
import com.ljyh.mei.ui.component.shimmer.ShimmerHost
import com.ljyh.mei.ui.component.utils.rememberDeviceInfo
import com.ljyh.mei.ui.local.LocalPlayerAwareWindowInsets
import com.ljyh.mei.ui.local.LocalPlayerConnection
import com.ljyh.mei.ui.navigation.MeiloXPinnedListPage
import com.ljyh.mei.ui.navigation.MeiloXPinnedPage
import com.ljyh.mei.ui.navigation.meiloxHeaderAction
import com.ljyh.mei.ui.screen.playlist.component.PlaylistHeader
import com.ljyh.mei.ui.screen.playlist.component.TrackItemShimmer
import com.ljyh.mei.ui.screen.playlist.component.playlistTrackItems
import com.ljyh.mei.utils.rememberEnumPreference
import com.ljyh.mei.utils.rememberPreference
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.core.LocalGroupedListBackgroundAlpha
import io.github.neoruaa.glasmio.core.SheetGroupedListBackgroundAlpha
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.GlasmioMenuAnchorState
import io.github.neoruaa.glasmio.glass.rememberGlasmioMenuAnchorState
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.icons.SfSymbol
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderAction
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderCollapseDefaults
import io.github.neoruaa.glasmio.scaffold.GlasmioHeaderSearchState
import io.github.neoruaa.glasmio.scaffold.rememberGlasmioHeaderSearch
import com.ljyh.mei.ui.coui.CouiButton as GlasmioButton
import com.ljyh.mei.ui.coui.CouiCascadingMenu as GlasmioCascadingMenu
import io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem
import com.ljyh.mei.ui.screen.playlist.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.IconButton

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun MiuixSongListDetailScreen(
    uiData: SongListDetailData,
    pagingItems: LazyPagingItems<MediaMetadata>? = null,
    isLoading: Boolean,
    onPlayAll: () -> Unit,
    onHeaderAction: () -> Unit,
    onDownload: (() -> Unit)? = null,
    headerActionIcon: ImageVector,
    headerActionLabel: String,
    isSubscribed: Boolean = uiData.isSubscribed,
    headerActionPending: Boolean = false,
    showHeaderAction: Boolean = true,
    onTrackClick: (MediaMetadata, Int) -> Unit,
    onBack: () -> Unit,
    playlistSearchQuery: String = "",
    isPlaylistSearchActive: Boolean = false,
    onPlaylistSearchQueryChange: ((String) -> Unit)? = null,
    onPlaylistSearchActiveChange: (Boolean) -> Unit = {},
    onShufflePlay: () -> Unit = onPlayAll,
    detailMenu: List<io.github.neoruaa.glasmio.ui.GlasmioCascadingMenuItem>? = null,
    selectionMode: Boolean = false,
    selectedTrackIds: Set<String> = emptySet(),
    onSelectionDone: () -> Unit = {},
    detailMenuTitle: String =
        androidx.compose.ui.res.stringResource(com.ljyh.mei.R.string.album_menu_title),
    listState: androidx.compose.foundation.lazy.LazyListState =
        androidx.compose.foundation.lazy.rememberLazyListState(),
    headerMetadata: String? = null,
    footer: (androidx.compose.foundation.lazy.LazyListScope.() -> Unit)? = null,
    loadingTrackCount: Int = 0,
    searchResultsLoading: Boolean = false,
    useCoverBackground: Boolean = false,
    usePlaylistTrackStyle: Boolean = useCoverBackground,
    showTrackArtwork: Boolean = true,
    hasLoadedContent: Boolean = true,
    trackNumber: (MediaMetadata, Int) -> Int = { _, index -> index + 1 },
    landscapeLayout: SongListLandscapeLayout = SongListLandscapeLayout.Stacked,
    usePlaylistPortraitHeader: Boolean = false,
    favoriteTrackIds: Set<String> = emptySet(),
    onTrackMore: (MediaMetadata, Rect) -> Unit,
    overlayContent: @Composable BoxScope.() -> Unit = {},
    artwork: DetailArtworkViewModel = hiltViewModel(),
    trackMenuAnchorState: GlasmioMenuAnchorState? = null,
) {
    if (!isMiuix) {
        SongListDetailScreen(uiData = uiData,
            pagingItems = pagingItems,
            isLoading = isLoading,
            onPlayAll = onPlayAll,
            onHeaderAction = onHeaderAction,
            onDownload = onDownload,
            headerActionIcon = headerActionIcon,
            headerActionLabel = headerActionLabel,
            isSubscribed = isSubscribed,
            headerActionPending = headerActionPending,
            showHeaderAction = showHeaderAction,
            onTrackClick = onTrackClick,
            onBack = onBack,
            playlistSearchQuery = playlistSearchQuery,
            isPlaylistSearchActive = isPlaylistSearchActive,
            onPlaylistSearchQueryChange = onPlaylistSearchQueryChange,
            onPlaylistSearchActiveChange = onPlaylistSearchActiveChange,
            onShufflePlay = onShufflePlay,
            detailMenu = detailMenu,
            selectionMode = selectionMode,
            selectedTrackIds = selectedTrackIds,
            onSelectionDone = onSelectionDone,
            detailMenuTitle = detailMenuTitle,
            listState = listState,
            headerMetadata = headerMetadata,
            footer = footer,
            loadingTrackCount = loadingTrackCount,
            searchResultsLoading = searchResultsLoading,
            useCoverBackground = useCoverBackground,
            usePlaylistTrackStyle = usePlaylistTrackStyle,
            showTrackArtwork = showTrackArtwork,
            hasLoadedContent = hasLoadedContent,
            trackNumber = trackNumber,
            landscapeLayout = landscapeLayout,
            usePlaylistPortraitHeader = usePlaylistPortraitHeader,
            favoriteTrackIds = favoriteTrackIds,
            onTrackMore = onTrackMore,
            overlayContent = overlayContent,
            artwork = artwork,
            trackMenuAnchorState = trackMenuAnchorState)
        return
    }
    var menuOpen by remember { mutableStateOf(false) }
    val menuAnchor = rememberGlasmioMenuAnchorState()
    val bottom = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
    MiuixPinnedPage(title = uiData.title, bottomPadding = bottom, onNavigateBack = onBack) { padding ->
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item("native-detail-header") {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AsyncImage(uiData.cover, null, Modifier.widthIn(max = 280.dp).fillMaxWidth(.7f)
                        .aspectRatio(1f).clip(RoundedCornerShape(24.dp)), contentScale = ContentScale.Crop)
                    Text(uiData.title, style = MaterialTheme.typography.headlineSmall)
                    Text(listOf(uiData.creatorName, headerMetadata.orEmpty(), "${uiData.count} 首歌曲")
                        .filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton("播放全部", onPlayAll, enabled = uiData.count > 0)
                        TextButton("随机播放", onShufflePlay, enabled = uiData.count > 0)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (showHeaderAction) TextButton(headerActionLabel, onHeaderAction, enabled = !headerActionPending)
                        onDownload?.let { TextButton("下载", it) }
                        if (detailMenu != null) TextButton("更多", { menuOpen = true },
                            modifier = Modifier.glasmioMenuAnchor(menuAnchor))
                        if (selectionMode) TextButton("完成选择", onSelectionDone)
                    }
                }
            }
            onPlaylistSearchQueryChange?.let { change -> item("native-detail-search") {
                OutlinedTextField(playlistSearchQuery, { onPlaylistSearchActiveChange(true); change(it) },
                    modifier = Modifier.fillMaxWidth(), placeholder = { Text("搜索歌名、歌手或专辑") },
                    singleLine = true, trailingIcon = {
                        if (playlistSearchQuery.isNotEmpty() || isPlaylistSearchActive)
                            TextButton("清除", { change(""); onPlaylistSearchActiveChange(false) })
                    })
            } }
            if (isLoading || searchResultsLoading) item("native-detail-loading") { com.ljyh.mei.ui.style.MusicLinearProgressIndicator(Modifier.fillMaxWidth()) }
            val count = pagingItems?.itemCount ?: uiData.tracks.size
            items(count, key = { index -> "${pagingItems?.peek(index)?.mediaId ?: uiData.tracks.getOrNull(index)?.mediaId}:$index" }) { index ->
                val track = if (pagingItems != null) pagingItems[index] else uiData.tracks.getOrNull(index)
                track?.let { metadata ->
                    Card(insideMargin = PaddingValues(0.dp)) {
                        MiuixListRow(metadata.title,
                            subtitle = metadata.artists.joinToString(" / ") { it.name },
                            detail = if (selectionMode) if (metadata.mediaId in selectedTrackIds) "已选择" else "选择" else null,
                            leading = {
                                if (showTrackArtwork) AsyncImage(metadata.coverUrl, null,
                                    Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                                else Text(trackNumber(metadata, index).toString())
                            }, onClick = { onTrackClick(metadata, index) }, trailing = {
                                com.ljyh.mei.ui.component.item.TrackMenuTrigger(menuAnchorState = trackMenuAnchorState,
                                    onMore = { onTrackMore(metadata, it) }) { anchorModifier, open ->
                                    IconButton(open, modifier = anchorModifier) { io.github.neoruaa.glasmio.icons.SfIcon("ellipsis", "更多") }
                                }
                            })
                    }
                }
            }
            footer?.invoke(this)
        }
        if (menuOpen && detailMenu != null) com.ljyh.mei.ui.coui.CouiCascadingMenu(
            anchorBounds = menuAnchor.bounds, items = detailMenu, menuAnchorState = menuAnchor,
            title = detailMenuTitle, expandedDescription = "展开菜单", collapsedDescription = "收起菜单",
            onDismiss = { menuOpen = false })
        overlayContent()
    }
}
