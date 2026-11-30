package com.ljyh.mei.ui.style

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import com.ljyh.mei.LocalMusicUiStyle
import com.ljyh.mei.MusicUiStyle
import io.github.neoruaa.glasmio.scaffold.LocalGlasmioRefreshIndicator

@Composable
internal fun MusicRefreshStyle(content: @Composable () -> Unit) {
    val indicator: (@Composable (Boolean, () -> Float, Modifier) -> Unit)? =
        if (LocalMusicUiStyle.current == MusicUiStyle.Glass) null else { refreshing, progress, modifier ->
            if (refreshing) MusicCircularProgressIndicator(modifier = modifier)
            else MusicCircularProgressIndicator(progress = progress, modifier = modifier)
        }
    CompositionLocalProvider(LocalGlasmioRefreshIndicator provides indicator, content = content)
}
