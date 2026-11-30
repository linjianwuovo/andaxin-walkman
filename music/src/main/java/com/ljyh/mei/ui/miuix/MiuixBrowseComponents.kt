/*
 * SPDX-License-Identifier: GPL-3.0-only
 * Presentation adapted from Melox, commit ecd04c5e8d77993071263a38b4cee5b5ddcec8ba.
 * Modified for Andaxin: existing provider data, navigation, actions and playback owners;
 * official Miuix 0.9.5-beta04 APIs. No Melox backend or artwork is included.
 * Exact source paths and modification details: assets/licenses/melox-adaptations.txt.
 */
package com.ljyh.mei.ui.miuix

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.*
import com.ljyh.mei.R
import com.ljyh.mei.LocalMusicUiStyle
import com.ljyh.mei.MusicUiStyle
import com.ljyh.mei.ui.navigation.MeiloXPinnedPage
import com.ljyh.mei.ui.navigation.MeiloXPinnedListPage
import com.ljyh.mei.ui.navigation.LocalMeiloXPageTitleEnabled
import com.ljyh.mei.ui.navigation.registerMeiloXNavigationViewport
import io.github.neoruaa.glasmio.core.*
import io.github.neoruaa.glasmio.glass.*
import io.github.neoruaa.glasmio.scaffold.*
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.*
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val isMiuix: Boolean
    @Composable get() = LocalMusicUiStyle.current == MusicUiStyle.Miuix

@Composable
fun MiuixPinnedPage(
    title: String,
    bottomPadding: Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onNavigateBack: (() -> Unit)? = null,
    navigateBackContentDescription: String = stringResource(R.string.navigation_back),
    actions: @Composable () -> List<GlasmioHeaderAction> = { emptyList() },
    actionsStyle: GlasmioToolbarActionStyle = GlasmioToolbarActionStyle.Merged,
    actionsSeparationProgress: Float? = null,
    actionSearch: GlasmioHeaderSearchState? = null,
    collapseProgress: Float = 1f,
    collapseProgressProvider: (() -> Float)? = null,
    backgroundColor: Color? = null,
    topBarBlurProgress: Float = 0f,
    topBarBlurProgressProvider: (() -> Float)? = null,
    backgroundBrush: Brush? = null,
    background: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.(PaddingValues) -> Unit,
) {
    if (!isMiuix) {
        MeiloXPinnedPage(title, bottomPadding, modifier, subtitle, onNavigateBack,
            navigateBackContentDescription, actions, actionsStyle, actionsSeparationProgress,
            actionSearch, collapseProgress, collapseProgressProvider, backgroundColor,
            topBarBlurProgress, topBarBlurProgressProvider, backgroundBrush, background, content)
        return
    }
    Column(modifier.fillMaxSize().background(MiuixTheme.colorScheme.background)) {
        TopAppBar(title = title, subtitle = subtitle.orEmpty(), expandable = false,
            defaultWindowInsetsPadding = !com.ljyh.mei.ui.component.utils.rememberDeviceInfo().isLandscape,
            navigationIcon = {
                onNavigateBack?.let { back ->
                    IconButton(onClick = back) { SfIcon("chevron.left", navigateBackContentDescription) }
                }
            }, actions = {
                actions().forEach { action ->
                    key(action.key) {
                        IconButton(onClick = action.onClick, enabled = action.enabled,
                            modifier = action.menuAnchor?.let {
                                Modifier.glasmioMenuAnchor(it, action.onClick.takeIf { action.enabled })
                            } ?: Modifier) { action.content() }
                    }
                }
            })
        actionSearch?.let { search ->
            androidx.compose.material3.OutlinedTextField(search.query, search::updateQuery,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text(stringResource(R.string.search_bar_search)) }, singleLine = true)
        }
        Box(Modifier.weight(1f)) {
            content(PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPadding + 16.dp))
        }
    }
}

@Composable
fun MiuixPinnedListPage(
    title: String,
    bottomPadding: Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
    horizontalContentPadding: Dp = IosPageHorizontalPadding,
    topContentPaddingAdjustment: Dp = 0.dp,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    listState: LazyListState = rememberLazyListState(),
    showsLargeTitle: Boolean = true,
    collapseEnterBreakpoint: Dp = GlasmioHeaderCollapseDefaults.EnterBreakpoint,
    collapseExitBreakpoint: Dp = GlasmioHeaderCollapseDefaults.ExitBreakpoint,
    collapseAnimationSpec: AnimationSpec<Float> = GlasmioHeaderCollapseDefaults.Spring,
    largeTitleHorizontalPadding: Dp = 4.dp,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(10.dp),
    onNavigateBack: (() -> Unit)? = null,
    navigateBackContentDescription: String = stringResource(R.string.navigation_back),
    actions: @Composable () -> List<GlasmioHeaderAction> = { emptyList() },
    actionsStyle: GlasmioToolbarActionStyle = GlasmioToolbarActionStyle.Merged,
    actionsSeparationProgress: Float? = null,
    actionSearch: GlasmioHeaderSearchState? = null,
    backgroundColor: Color? = null,
    backgroundBrush: Brush? = null,
    bottomPaddingValues: PaddingValues? = null,
    isRefreshing: Boolean = false,
    onRefresh: (() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    if (!isMiuix) {
        MeiloXPinnedListPage(title, bottomPadding, horizontalContentPadding,
            topContentPaddingAdjustment, modifier, subtitle, listState, showsLargeTitle,
            collapseEnterBreakpoint, collapseExitBreakpoint, collapseAnimationSpec,
            largeTitleHorizontalPadding, verticalArrangement, onNavigateBack,
            navigateBackContentDescription, actions, actionsStyle, actionsSeparationProgress,
            actionSearch, backgroundColor, backgroundBrush, bottomPaddingValues,
            isRefreshing, onRefresh, content)
        return
    }
    registerMeiloXNavigationViewport(listState)
    MiuixPinnedPage(title = title, modifier = modifier, subtitle = subtitle,
        bottomPadding = bottomPaddingValues?.calculateBottomPadding() ?: bottomPadding,
        onNavigateBack = onNavigateBack, actions = actions, actionSearch = actionSearch) { padding ->
        val body: @Composable () -> Unit = {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = horizontalContentPadding, end = horizontalContentPadding,
                    top = 12.dp, bottom = padding.calculateBottomPadding()),
                verticalArrangement = verticalArrangement, content = content)
        }
        if (onRefresh != null) GlasmioPullToRefreshBox(isRefreshing = isRefreshing,
            onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) { body() }
        else body()
    }
}

@Composable
internal fun MiuixNavigationScaffold(
    motion: GlasmioHeaderMotion,
    nativePage: Boolean = true,
    header: @Composable (Any) -> GlasmioHeaderSpec,
    modifier: Modifier = Modifier,
    bottomBar: @Composable BoxScope.() -> Unit = {},
    topBar: (@Composable (Dp) -> Unit)? = null,
    topBarPreferredWidth: Dp? = null,
    contentBackdrop: io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop,
    content: @Composable (PaddingValues) -> Unit,
) {
    if (!isMiuix || !nativePage) {
        GlasmioNavigationScaffold(motion, header, modifier, bottomBar, topBar,
            topBarPreferredWidth, contentBackdrop, content)
    } else {
        CompositionLocalProvider(LocalMeiloXPageTitleEnabled provides false) {
            BoxWithConstraints(modifier.fillMaxSize()) {
                val availableWidth = maxWidth
                Column {
                    topBar?.invoke(availableWidth)
                    Box(Modifier.weight(1f)) { content(PaddingValues()) }
                }
                bottomBar()
            }
        }
    }
}
