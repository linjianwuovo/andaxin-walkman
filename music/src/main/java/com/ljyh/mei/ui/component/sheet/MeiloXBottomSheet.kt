package com.ljyh.mei.ui.component.sheet

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import com.ljyh.mei.LocalMusicUiStyle
import com.ljyh.mei.MusicUiStyle
import com.ljyh.mei.ui.style.*
import io.github.neoruaa.glasmio.ui.LocalGlasmioSheetSurfaceRenderer
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberCanvasBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioSheetState
import io.github.neoruaa.glasmio.ui.rememberGlasmioSheetState

// Nested modals retain their original presenter instead of inheriting a menu-only source.
private val LocalMeiloXSheetPresenterBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** Keep modal controls on the sheet's neutral material instead of the presenting album/page. */
@Composable
fun MeiloXBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    skipPartiallyExpanded: Boolean = true,
    sheetState: GlasmioSheetState = rememberGlasmioSheetState(skipPartiallyExpanded),
    contentWindowInsets: @Composable () -> WindowInsets = { WindowInsets.statusBars.union(WindowInsets.ime) },
    visible: Boolean = true,
    fitContent: Boolean = false,
    dismissOnClickOutside: Boolean = true,
    dismissOnBackPress: Boolean = true,
    title: String = "Sheet",
    topBar: (@Composable () -> Unit)? = null,
    topBarBlurProgress: Float = 0f,
    content: @Composable ColumnScope.() -> Unit,
) {
    val presenterBackdrop = LocalMeiloXSheetPresenterBackdrop.current ?: LocalBlurBackdrop.current
    val style = LocalMusicUiStyle.current
    val originalColors = LocalGlassColors.current
    val surfaceColor = musicSurfaceColor
    val foreground = musicContentColor
    val sheetColors = if (style == MusicUiStyle.Glass) originalColors else originalColors.copy(
        groupedBackground = surfaceColor, elevatedBackground = surfaceColor,
        content = foreground, secondaryContent = musicSecondaryColor, tertiaryContent = musicSecondaryColor,
        accent = musicAccentColor, separator = musicSeparatorColor,
    )
    val renderer: (@Composable (Modifier, Shape, @Composable BoxScope.() -> Unit) -> Unit)? =
        if (style == MusicUiStyle.Glass) null else { surfaceModifier, surfaceShape, surfaceContent ->
            when (style) {
                MusicUiStyle.Miuix -> top.yukonga.miuix.kmp.basic.Surface(
                    modifier = surfaceModifier, shape = surfaceShape, color = surfaceColor, contentColor = foreground,
                ) { MusicNativeContentColor(foreground) { Box(content = surfaceContent) } }
                MusicUiStyle.COUI -> io.github.suqi8.coui.kmp.basic.Surface(
                    modifier = surfaceModifier, shape = surfaceShape, color = surfaceColor, contentColor = foreground,
                ) { MusicNativeContentColor(foreground) { Box(content = surfaceContent) } }
                MusicUiStyle.Glass -> error("Glass uses its original sheet renderer")
            }
        }
    CompositionLocalProvider(
        LocalMeiloXSheetPresenterBackdrop provides presenterBackdrop,
        LocalGlassColors provides sheetColors,
        LocalGlasmioSheetSurfaceRenderer provides renderer,
    ) {
        GlasmioBottomSheet(
            onDismissRequest = onDismissRequest,
            modifier = modifier,
            skipPartiallyExpanded = skipPartiallyExpanded,
            backdrop = presenterBackdrop,
            sheetState = sheetState,
            contentWindowInsets = contentWindowInsets,
            visible = visible,
            fitContent = fitContent,
            dismissOnClickOutside = dismissOnClickOutside,
            dismissOnBackPress = dismissOnBackPress,
            title = title,
            topBar = (topBar ?: if (style != MusicUiStyle.Glass) ({
                com.ljyh.mei.ui.coui.CouiSheetTopToolbar(title)
            }) else null)?.let { toolbar ->
                {
                    val menuBackdrop = rememberSheetControlBackdrop()
                    // The toolbar keeps Glasmio's body capture. Only its popup menus use this source.
                    CompositionLocalProvider(LocalBlurBackdrop provides menuBackdrop) { toolbar() }
                }
            },
            topBarBlurProgress = topBarBlurProgress,
        ) {
            val controlBackdrop = rememberSheetControlBackdrop()
            CompositionLocalProvider(
                LocalGlassBackdrop provides controlBackdrop,
                LocalBlurBackdrop provides controlBackdrop,
            ) { content() }
        }
    }
}

@Composable
private fun rememberSheetControlBackdrop(): Backdrop {
    val surfaceColor = LocalGlassColors.current.groupedBackground.copy(alpha = 1f)
    return rememberCanvasBackdrop { drawRect(surfaceColor) }
}
