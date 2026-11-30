package com.ljyh.mei.ui.screen.setting

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import com.ljyh.mei.LocalMusicUiStyle
import com.ljyh.mei.MusicUiStyle
import com.ljyh.mei.ui.style.MusicNativeCard
import com.ljyh.mei.ui.style.MusicText
import io.github.neoruaa.glasmio.core.LocalGlasmioHorizontalSafeAreaEnabled
import top.yukonga.miuix.kmp.theme.MiuixTheme
import io.github.suqi8.coui.kmp.theme.COUITheme
import com.ljyh.mei.ui.navigation.meiloxHeaderAction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.kyant.capsule.ContinuousRoundedRectangle
import com.ljyh.mei.R
import com.ljyh.mei.data.model.room.DownloadStatus
import com.ljyh.mei.data.model.room.DownloadTask
import com.ljyh.mei.di.AppDatabase
import com.ljyh.mei.ui.component.globalProfileHeaderAction
import io.github.neoruaa.glasmio.ui.GlasmioCard
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import com.ljyh.mei.ui.coui.CouiIconButton as GlasmioIconButton
import com.ljyh.mei.ui.coui.CouiListRow as GlasmioListRow
import com.ljyh.mei.ui.navigation.MeiloXPinnedListPage
import io.github.neoruaa.glasmio.ui.GlasmioScrollableTabRow
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.icons.SfSymbol
import com.ljyh.mei.ui.local.LocalNavController
import com.ljyh.mei.ui.local.LocalPlayerAwareWindowInsets
import com.ljyh.mei.ui.screen.main.library.component.groupedLazyItems
import com.ljyh.mei.utils.DownloadManager
import kotlinx.coroutines.launch

private enum class DownloadFilter(val titleRes: Int) {
    All(R.string.download_filter_all),
    Active(R.string.download_filter_active),
    Paused(R.string.download_filter_paused),
    Completed(R.string.download_filter_completed),
    Failed(R.string.download_filter_failed),
}

private data class DownloadTaskAggregation(
    val tasksByFilter: Map<DownloadFilter, List<DownloadTask>>,
    val counts: Map<DownloadFilter, Int>,
)

private fun aggregateDownloadTasks(tasks: List<DownloadTask>): DownloadTaskAggregation {
    val grouped = DownloadFilter.entries.associateWith { mutableListOf<DownloadTask>() }
    tasks.forEach { task ->
        grouped.getValue(DownloadFilter.All).add(task)
        when (task.status) {
            DownloadStatus.PENDING, DownloadStatus.DOWNLOADING -> {
                grouped.getValue(DownloadFilter.Active).add(task)
            }
            DownloadStatus.PAUSED -> grouped.getValue(DownloadFilter.Paused).add(task)
            DownloadStatus.COMPLETED -> grouped.getValue(DownloadFilter.Completed).add(task)
            DownloadStatus.FAILED -> grouped.getValue(DownloadFilter.Failed).add(task)
        }
    }
    return DownloadTaskAggregation(
        tasksByFilter = grouped.mapValues { (_, value) -> value.toList() },
        counts = grouped.mapValues { (_, value) -> value.size },
    )
}

@Composable
fun DownloadManageScreen(
    @Suppress("UNUSED_PARAMETER") scrollBehavior: TopAppBarScrollBehavior,
    isNavigationTab: Boolean = false,
) {
    val navController = LocalNavController.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val downloadDao = remember(context) { AppDatabase.getDatabase(context).downloadDao() }
    val allTasksFlow = remember(downloadDao) { downloadDao.getAll() }
    val allTasks by allTasksFlow.collectAsState(initial = emptyList())
    var selectedFilter by remember { mutableStateOf(DownloadFilter.All) }
    val insets = LocalPlayerAwareWindowInsets.current.asPaddingValues()
    val taskAggregation = remember(allTasks) { aggregateDownloadTasks(allTasks) }
    val filteredTasks = taskAggregation.tasksByFilter.getValue(selectedFilter)

    MeiloXPinnedListPage(
        title = stringResource(R.string.download_management),
        bottomPadding = insets.calculateBottomPadding(),
        verticalArrangement = Arrangement.spacedBy(0.dp),
        onNavigateBack = if (isNavigationTab) null else ({ navController.navigateUp() }),
        actions = {
            listOfNotNull(
                if (allTasks.isNotEmpty()) meiloxHeaderAction(
                    key = "downloads.clear",
                    contentDescription = stringResource(R.string.clear_downloads),
                    onClick = { DownloadManager.deleteAll(context) },
                ) { SfIcon("trash", null) } else null,
                if (isNavigationTab) globalProfileHeaderAction() else null,
            )
        },
    ) {
        item(key = "download-filters") {
            DownloadFilterTabs(
                items = DownloadFilter.entries.map { it to "${stringResource(it.titleRes)} ${taskAggregation.counts.getValue(it)}" },
                selected = selectedFilter,
                onSelected = { selectedFilter = it },
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            )
        }
        if (filteredTasks.isEmpty()) {
            item(key = "download-empty") {
                GlasmioCard(Modifier.fillMaxWidth().padding(vertical = 28.dp)) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 52.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SfIcon(SfSymbol.Download, null, size = 46.dp)
                    Text(
                        stringResource(R.string.no_download_tasks, stringResource(selectedFilter.titleRes)),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            }
        } else {
            groupedLazyItems(
                items = filteredTasks,
                key = { "download-${it.songId}" },
                contentType = "download-task",
            ) { task, index ->
                DownloadTaskItem(
                    task = task,
                    showTopSeparator = index > 0,
                    onPause = { DownloadManager.pauseSong(context, task.songId) },
                    onResume = {
                        scope.launch {
                            DownloadManager.resumeSong(
                                context,
                                task.songId,
                                context.getString(R.string.resumed_download),
                            )
                        }
                    },
                    onDelete = { DownloadManager.deleteTask(context, task.songId) },
                )
            }
        }
    }
}

@Composable
private fun DownloadTaskItem(
    task: DownloadTask,
    showTopSeparator: Boolean,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
) {
    val statusSymbol = when (task.status) {
        DownloadStatus.DOWNLOADING -> "arrow.down.circle.fill"
        DownloadStatus.COMPLETED -> "checkmark.circle.fill"
        DownloadStatus.FAILED -> "exclamationmark.circle.fill"
        DownloadStatus.PENDING -> "clock"
        DownloadStatus.PAUSED -> "pause.circle.fill"
    }
    val statusText = when (task.status) {
        DownloadStatus.PENDING -> stringResource(R.string.download_waiting)
        DownloadStatus.DOWNLOADING -> "${task.progress}%"
        DownloadStatus.PAUSED -> stringResource(R.string.download_paused)
        DownloadStatus.COMPLETED -> stringResource(R.string.download_completed)
        DownloadStatus.FAILED -> stringResource(R.string.download_failed)
    }
    GlasmioListRow(
        title = task.songTitle.ifBlank { task.songId },
        subtitle = task.songArtist,
        detail = statusText,
        showTopSeparator = showTopSeparator,
        leading = {
            Box(Modifier.size(44.dp)) {
                AsyncImage(
                    model = task.songCover.ifBlank { null },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(ContinuousRoundedRectangle(10.dp)),
                )
                SfIcon(
                    statusSymbol,
                    null,
                    size = 17.dp,
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
            }
        },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
            if (task.status == DownloadStatus.PENDING || task.status == DownloadStatus.DOWNLOADING) {
                GlasmioIconButton(onPause, modifier = Modifier.padding(start = 6.dp)) {
                    SfIcon("pause", stringResource(R.string.pause), size = 17.dp)
                }
            } else if (task.status == DownloadStatus.PAUSED || task.status == DownloadStatus.FAILED) {
                GlasmioIconButton(onResume, modifier = Modifier.padding(start = 6.dp)) {
                    SfIcon("play.fill", stringResource(R.string.resume), size = 17.dp)
                }
            }
            GlasmioIconButton(onDelete, modifier = Modifier.padding(start = 6.dp)) {
                SfIcon("trash", stringResource(R.string.delete), size = 17.dp)
            }
            }
        },
    )
}

@Composable
private fun <T> DownloadFilterTabs(
    items: List<Pair<T, String>>,
    selected: T,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    if (LocalMusicUiStyle.current == MusicUiStyle.Glass) {
        GlasmioScrollableTabRow(items, selected, onSelected, modifier, contentPadding)
        return
    }
    val isCoui = LocalMusicUiStyle.current == MusicUiStyle.COUI
    val colors = if (isCoui) io.github.suqi8.coui.kmp.basic.SegmentButtonDefaults.segmentButtonColors() else null
    val trackColor = colors?.backgroundColor ?: MiuixTheme.colorScheme.surface
    val indicatorColor = colors?.indicatorColor ?: MiuixTheme.colorScheme.surfaceContainer
    val selectedText = colors?.selectedTextColor ?: MiuixTheme.colorScheme.onBackground
    val unselectedText = colors?.unselectedTextColor ?: MiuixTheme.colorScheme.onSurfaceVariantSummary
    LazyRow(
        modifier = modifier.downloadFilterEdgeToEdge(),
        contentPadding = downloadFilterContentPadding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items, key = { it.first.toString() }) { (value, label) ->
            val isSelected = value == selected
            MusicNativeCard(
                color = if (isSelected) indicatorColor else trackColor,
                cornerRadius = if (isCoui) 50.dp else top.yukonga.miuix.kmp.basic.TabRowDefaults.TabRowCornerRadius,
            ) {
                MusicText(
                    text = label,
                    color = if (isSelected) selectedText else unselectedText,
                    style = if (isCoui) COUITheme.textStyles.buttonM else MiuixTheme.textStyles.button,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier
                        .clickable(interactionSource = null, indication = null, role = Role.Tab) { onSelected(value) }
                        .padding(horizontal = 15.dp, vertical = 7.dp),
                )
            }
        }
    }
}

@Composable
private fun Modifier.downloadFilterEdgeToEdge(
    insets: WindowInsets = WindowInsets.safeDrawing,
): Modifier {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val (left, right) = resolveDownloadFilterInsets(insets, density, layoutDirection)
    if (left == 0 && right == 0) return this

    val extraWidth = (left.toLong() + right.toLong()).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    fun plusClamped(value: Int): Int =
        if (value > Int.MAX_VALUE - extraWidth) Int.MAX_VALUE else value + extraWidth
    return layout { measurable, constraints ->
        val expandedConstraints = constraints.copy(
            minWidth = plusClamped(constraints.minWidth),
            maxWidth = if (constraints.hasBoundedWidth) plusClamped(constraints.maxWidth) else Constraints.Infinity,
        )
        val placeable = measurable.measure(expandedConstraints)
        val width = (placeable.width - extraWidth).coerceIn(constraints.minWidth, constraints.maxWidth)
        layout(width, placeable.height) {
            // Insets are physical pixels; keep the viewport extension physical in RTL too.
            placeable.place(-left, 0)
        }
    }
}

/** Adds the horizontal safe-area insets to existing scrolling content padding. */
@Composable
private fun downloadFilterContentPadding(
    contentPadding: PaddingValues = PaddingValues(),
    insets: WindowInsets = WindowInsets.safeDrawing,
): PaddingValues {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val (left, right) = resolveDownloadFilterInsets(insets, density, layoutDirection)
    val startInset = with(density) {
        if (layoutDirection == LayoutDirection.Ltr) left.toDp() else right.toDp()
    }
    val endInset = with(density) {
        if (layoutDirection == LayoutDirection.Ltr) right.toDp() else left.toDp()
    }
    return PaddingValues(
        start = contentPadding.calculateStartPadding(layoutDirection) +
            startInset,
        top = contentPadding.calculateTopPadding(),
        end = contentPadding.calculateEndPadding(layoutDirection) +
            endInset,
        bottom = contentPadding.calculateBottomPadding(),
    )
}

private data class DownloadFilterInsets(val left: Int, val right: Int)

@Composable
private fun resolveDownloadFilterInsets(
    insets: WindowInsets,
    density: androidx.compose.ui.unit.Density,
    layoutDirection: LayoutDirection,
): DownloadFilterInsets {
    if (!LocalGlasmioHorizontalSafeAreaEnabled.current) return DownloadFilterInsets(0, 0)
    val left = insets.getLeft(density, layoutDirection)
    val right = insets.getRight(density, layoutDirection)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return DownloadFilterInsets(left, right)

    // Descendant WindowInsets may already be consumed by the page shell. Keep the platform root
    // as a fallback so horizontal scrollers still reach the physical display edge.
    val rootInsets = LocalView.current.rootWindowInsets
    val systemInsets = rootInsets?.getInsetsIgnoringVisibility(
        android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout(),
    )
    val cutout = rootInsets?.displayCutout
    return DownloadFilterInsets(
        left = maxOf(left, systemInsets?.left ?: 0, cutout?.safeInsetLeft ?: 0),
        right = maxOf(right, systemInsets?.right ?: 0, cutout?.safeInsetRight ?: 0),
    )
}
