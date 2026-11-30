package io.github.neoruaa.glasmio.ui

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

class GlasmioContainerPresentation(
    val card: @Composable (Modifier, @Composable BoxScope.() -> Unit) -> Unit,
    val group: @Composable (Modifier, @Composable ColumnScope.() -> Unit) -> Unit,
)

val LocalGlasmioContainerPresentation = staticCompositionLocalOf<GlasmioContainerPresentation?> { null }
