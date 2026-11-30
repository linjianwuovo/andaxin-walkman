package com.andaxin.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.haooz.softglass.GlassMaterialLevel
import com.haooz.softglass.SoftGlassTheme
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Home's service heading only; this backdrop records a decorative sibling, never the controls. */
@Composable
internal fun XiaomiSoftGlassHeading(text: String, modifier: Modifier = Modifier) {
    val dark = LocalInk.current.dark
    val accent = MiuixTheme.colorScheme.primary
    val surface = MiuixTheme.colorScheme.surfaceContainer
    val backdrop = rememberLayerBackdrop()
    SoftGlassTheme(isDark = dark, level = GlassMaterialLevel.SOFT) {
        Box(modifier.fillMaxWidth()) {
            Box(
                Modifier.matchParentSize().layerBackdrop(backdrop).background(
                    Brush.linearGradient(listOf(surface, accent.copy(alpha = if (dark) 0.30f else 0.18f), surface)),
                ),
            )
            Box(
                Modifier.fillMaxWidth().drawBackdrop(
                    backdrop = backdrop,
                    shape = { ContinuousRoundedRectangle(18.dp) },
                    effects = { blur(12.dp.toPx()) },
                ).background(Color.White.copy(alpha = if (dark) 0.02f else 0.12f)),
            ) {
                BasicComponent(title = text, insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp))
            }
        }
    }
}
