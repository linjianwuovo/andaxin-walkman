package com.ljyh.mei.ui.style

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import com.ljyh.mei.LocalMusicUiStyle
import com.ljyh.mei.MusicUiStyle
import io.github.neoruaa.glasmio.ui.GlasmioReorderPresentation
import io.github.neoruaa.glasmio.ui.LocalGlasmioReorderPresentation

@Composable
internal fun MusicReorderStyle(content: @Composable () -> Unit) {
    val presentation = if (LocalMusicUiStyle.current == MusicUiStyle.Glass) null else {
        val surfaceColor = musicSurfaceColor
        val textStyle = MusicTypography.body
        GlasmioReorderPresentation(
            elevatedBackground = surfaceColor,
            separator = musicSeparatorColor,
            handleColor = musicSecondaryColor,
            surface = { modifier, groupContent ->
                MusicNativeCard(modifier = modifier.fillMaxWidth(), color = surfaceColor) {
                    CompositionLocalProvider(androidx.compose.material3.LocalTextStyle provides textStyle) {
                        groupContent()
                    }
                }
            },
        )
    }
    CompositionLocalProvider(LocalGlasmioReorderPresentation provides presentation, content = content)
}
