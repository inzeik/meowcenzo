package com.meowcenzo.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val Square = RoundedCornerShape(0.dp)
private val SquareShapes = Shapes(Square, Square, Square, Square, Square)

@Composable
fun MeowcenzoTheme(
    content: @Composable () -> Unit
) {
    val colors = darkColorScheme(
        primary = Accent,
        onPrimary = TextPrimary,
        secondary = Accent,
        onSecondary = TextPrimary,
        background = BgBottom,
        onBackground = TextPrimary,
        surface = SurfaceCard,
        onSurface = TextPrimary,
        surfaceVariant = SurfaceHighlight,
        onSurfaceVariant = TextSecondary,
        outline = BorderColor
    )

    MaterialTheme(
        colorScheme = colors,
        typography = Typography,
        shapes = SquareShapes,
        content = content
    )
}