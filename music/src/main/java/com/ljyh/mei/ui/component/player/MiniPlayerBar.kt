package com.ljyh.mei.ui.component.player

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.ljyh.mei.ui.coui.CouiMaterialIconButton as IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.kyant.capsule.ContinuousRoundedRectangle
import com.kyant.shapes.Capsule
import com.ljyh.mei.constants.MiniPlayerInlineVerticalTravel
import com.ljyh.mei.constants.ThumbnailCornerRadius
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.GlassSurfaceStyle
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.icons.SfSymbol
import kotlin.math.roundToInt

/** 下一首按钮随收胶囊一起把宽度让出去（40dp → 0dp），否则文字会被它挤成一条缝。 */
private fun Modifier.compactNextButtonWidth(
    compactProgress: State<Float>,
): Modifier = layout { measurable, constraints ->
    val visibility = 1f - compactProgress.value.coerceIn(0f, 1f)
    val width = (40.dp.toPx() * visibility).roundToInt()
        .coerceIn(constraints.minWidth, constraints.maxWidth)
    val placeable = measurable.measure(
        constraints.copy(minWidth = width, maxWidth = width),
    )
    layout(width, placeable.height) {
        placeable.placeRelative(0, 0)
    }
}

/**
 * 宿主复用的迷你播放条：[MiniPlayer] 的"只吃字符串"版本。
 *
 * 原版 MiniPlayer 要 LocalPlayerConnection（真播放器 + Room 队列），宿主那条只用得上
 * 标题/歌手/封面/播放态，所以这里把数据摊成参数，视觉照抄 MiniPlayer.kt 的数值：
 * 玻璃胶囊 + 32dp 圆角封面 + 15sp/12sp 双行 + 40dp 两个按钮 22dp 图标。
 */
@Composable
fun MiniPlayerBar(
    title: String,
    artist: String,
    coverUrl: String?,
    playing: Boolean,
    canSkipNext: Boolean,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onClick: () -> Unit,
    compactProgress: State<Float>,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    val density = LocalDensity.current
    val largeText = density.fontScale > 1.3f
    val controlIconSize = with(density) { 22.dp.toSp() }
    val showNextButton by remember(compactProgress) {
        derivedStateOf { 1f - compactProgress.value.coerceIn(0f, 1f) > 0.001f }
    }
    // morphProgress 吃的是同一颗物理弹簧（MeiloXNavigationScrollState 的 nativeNavigationSpring，
    // dampingRatio=0.8，注释就写着 "including its small overshoot"），收敛到端点时会停在
    // ±1e-4 这种非零余量上。而玻璃库只认严格端点：GlassSurface.kt:1093-1097
    // `it != 0f && it != 1f` → morphing=true，胶囊就留在 GlassMorphRenderer 的离屏捕获分支，
    // 正常材质（navigationGlassBackgroundResolved）不再绘制，静止后整条胶囊只剩内容和描边
    // ——就是用户报的"滑动后停止胶囊变透明"。这里把端点吸死，中间段仍是连续值，动画不受影响。
    val morphProgress = remember(compactProgress) {
        derivedStateOf {
            compactProgress.value.let { p ->
                if (p < 0.001f) 0f else if (p > 0.999f) 1f else p
            }
        }
    }
    // 材质与底栏统一（m06119）：底色走 colors.container（RootShell.shelfGlassColors 已对齐 MeiloX
    // 的 #F8F8FA@0.64 / 暗 #1C1C1E@0.54），与 GlassBottomBar 用的是同一个键。
    //
    // multiplier 不传，吃 GlassSurface 的默认 1.25f —— 底栏那边也是默认。
    // GlassBottomBar.kt:456-463 调 navigationGlassBackground 时没有传 containerAlphaMultiplier，
    // 用的是它自己的默认 1.25f（0.64 × 1.25 = 0.80）。早前这里显式给 1f（0.64），
    // 结果同一屏里胶囊比底栏亮 3 级。两边都不传，材质才是同一块玻璃（m06119）。
    HostedMiniPlayerSurface(
        modifier = modifier
            .fillMaxWidth()
            .compactMiniPlayerHeight(compactProgress)
            .compactMiniPlayerHorizontalPadding(compactProgress),
        morphProgress = morphProgress,
        onClick = onClick,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 2.dp),
        ) {
            Box(modifier = Modifier.padding(4.dp).size(32.dp)) {
                val cover = coverUrl?.takeIf { it.isNotBlank() }
                if (cover != null) {
                    AsyncImage(
                        model = cover,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(ContinuousRoundedRectangle(ThumbnailCornerRadius)),
                    )
                } else {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(ContinuousRoundedRectangle(ThumbnailCornerRadius))
                            .background(colors.container),
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon(
                            symbol = SfSymbol.MusicNote,
                            contentDescription = null,
                            tint = colors.secondaryContent,
                            size = 18.dp,
                            weight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
            ) {
                Text(
                    text = if (largeText && artist.isNotBlank()) "$title · $artist" else title,
                    color = colors.content,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.basicMarquee(),
                )
                if (artist.isNotBlank() && !largeText) {
                    Text(
                        text = artist,
                        color = colors.secondaryContent,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.basicMarquee(),
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onTogglePlay, modifier = Modifier.size(40.dp)) {
                    SfIcon(
                        symbol = if (playing) SfSymbol.PauseFilled else SfSymbol.PlayFilled,
                        contentDescription = if (playing) "暂停" else "播放",
                        tint = colors.content,
                        size = 22.dp,
                        fontSize = controlIconSize,
                        weight = FontWeight.SemiBold,
                    )
                }
                if (showNextButton) {
                    Box(
                        modifier = Modifier
                            .compactNextButtonWidth(compactProgress)
                            .graphicsLayer {
                                val nextVisibility = 1f - compactProgress.value.coerceIn(0f, 1f)
                                alpha = nextVisibility
                                val scale = 0.82f + 0.18f * nextVisibility
                                scaleX = scale
                                scaleY = scale
                                clip = true
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        IconButton(
                            onClick = onNext,
                            modifier = Modifier.size(40.dp),
                            enabled = canSkipNext,
                        ) {
                            SfIcon(
                                symbol = SfSymbol.ForwardFilled,
                                contentDescription = "下一首",
                                tint = if (canSkipNext) colors.content else colors.secondaryContent.copy(alpha = 0.35f),
                                size = 22.dp,
                                fontSize = controlIconSize,
                                weight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HostedMiniPlayerSurface(
    modifier: Modifier,
    morphProgress: State<Float>,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    when (com.ljyh.mei.LocalMusicUiStyle.current) {
        com.ljyh.mei.MusicUiStyle.Miuix -> top.yukonga.miuix.kmp.basic.Card(
            modifier = modifier,
            insideMargin = androidx.compose.foundation.layout.PaddingValues(0.dp),
            onClick = onClick,
        ) { content() }
        com.ljyh.mei.MusicUiStyle.COUI -> io.github.suqi8.coui.kmp.basic.Card(
            modifier = modifier,
            insideMargin = androidx.compose.foundation.layout.PaddingValues(0.dp),
            onClick = onClick,
        ) { content() }
        com.ljyh.mei.MusicUiStyle.Glass -> GlassSurface(
            modifier = modifier,
            backdrop = LocalGlassBackdrop.current,
            shape = Capsule(),
            style = GlassSurfaceStyle.Navigation,
            morphProgress = morphProgress,
            morphVerticalTravel = MiniPlayerInlineVerticalTravel,
            onClick = onClick,
        ) { content() }
    }
}
