package com.ljyh.mei.ui.component.shimmer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import com.valentinilk.shimmer.defaultShimmerTheme
import com.ljyh.mei.ui.component.utils.rememberLifecycleStarted
import kotlinx.coroutines.isActive

@Stable
class ShimmerProgress internal constructor() {
    internal var activeHosts by mutableIntStateOf(0)
    internal val fraction = mutableFloatStateOf(0f)
    internal var startedNanos: Long? = null
}

val LocalShimmerProgress = staticCompositionLocalOf<ShimmerProgress?> { null }

// Read this state only in skeleton hosts, without recomposing the retained page.
val LocalShimmerHostVisible = staticCompositionLocalOf<State<Boolean>?> { null }

internal fun shimmerFraction(elapsedMillis: Long): Float =
    (((elapsedMillis % 1_050L) - 250L) / 800f).coerceIn(0f, 1f)

/** Request frames only for visible skeletons while their lifecycle is started. */
@Composable
fun rememberShimmerProgress(): ShimmerProgress {
    val progress = remember { ShimmerProgress() }
    val lifecycleStarted by rememberLifecycleStarted()
    val active = lifecycleStarted && progress.activeHosts > 0
    LaunchedEffect(progress, active) {
        if (!active) return@LaunchedEffect
        val started = progress.startedNanos ?: withFrameNanos { it }.also { progress.startedNanos = it }
        while (isActive) {
            withFrameNanos { frame ->
                val elapsedMillis = (frame - started) / 1_000_000L
                progress.fraction.floatValue = shimmerFraction(elapsedMillis)
            }
        }
    }
    return progress
}

@Composable
fun ShimmerHost(
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: @Composable ColumnScope.() -> Unit,
) {
    val progress = LocalShimmerProgress.current ?: rememberShimmerProgress()
    val visible = LocalShimmerHostVisible.current?.value ?: true
    DisposableEffect(progress, visible) {
        if (visible) progress.activeHosts++
        onDispose { if (visible) progress.activeHosts-- }
    }
    Column(
        horizontalAlignment = horizontalAlignment,
        verticalArrangement = verticalArrangement,
        modifier = modifier
            .graphicsLayer(alpha = 0.99f)
            .drawWithContent {
                drawContent()
                val travel = size.width.coerceAtLeast(1f) * 2.4f
                val center = -size.width * 0.7f + travel * progress.fraction.floatValue
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.25f),
                            Color.Black.copy(alpha = 0.50f),
                            Color.Black.copy(alpha = 0.25f),
                        ),
                        start = Offset(center - size.width * 0.35f, 0f),
                        end = Offset(center + size.width * 0.35f, 0f),
                    ),
                    blendMode = BlendMode.DstIn,
                )
                drawRect(
                    brush = Brush.verticalGradient(listOf(Color.Black, Color.Transparent)),
                    blendMode = BlendMode.DstIn
                )
            },
        content = content
    )
}

val ShimmerTheme = defaultShimmerTheme.copy(
    animationSpec = infiniteRepeatable(
        animation = tween(
            durationMillis = 800,
            easing = LinearEasing,
            delayMillis = 250,
        ),
        repeatMode = RepeatMode.Restart
    ),
    shaderColors = listOf(
        Color.Unspecified.copy(alpha = 0.25f),
        Color.Unspecified.copy(alpha = 0.50f),
        Color.Unspecified.copy(alpha = 0.25f),
    ),
)
