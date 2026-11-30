package io.github.neoruaa.glasmio.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp

class GlasmioMenuPresentation(
    val cornerRadius: Dp,
    val containerColor: Color,
    val contentColor: Color,
    val secondaryContentColor: Color,
    val destructiveColor: Color,
    val separatorColor: Color,
    val bodyStyle: TextStyle,
    val subtitleStyle: TextStyle,
    val surface: @Composable (Modifier, Shape) -> Unit,
    val provideContent: @Composable (Color, @Composable () -> Unit) -> Unit,
    val text: @Composable (String, Color, TextStyle, FontWeight?, Int, TextOverflow) -> Unit,
)

val LocalGlasmioMenuPresentation = staticCompositionLocalOf<GlasmioMenuPresentation?> { null }
