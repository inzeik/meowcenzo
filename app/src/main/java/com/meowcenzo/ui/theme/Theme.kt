package com.meowcenzo.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val Square = RoundedCornerShape(0.dp)
private val SquareShapes = Shapes(Square, Square, Square, Square, Square)

@Composable
fun MeowcenzoTheme(
    content: @Composable () -> Unit
) {
    val colors = if (IsLightTheme) {
        lightColorScheme(
            primary = Accent, onPrimary = OnAccent, secondary = Accent, onSecondary = OnAccent,
            background = BgBottom, onBackground = TextPrimary,
            surface = SurfaceCard, onSurface = TextPrimary,
            surfaceVariant = SurfaceHighlight, onSurfaceVariant = TextSecondary,
            outline = BorderColor
        )
    } else {
        darkColorScheme(
            primary = Accent, onPrimary = OnAccent, secondary = Accent, onSecondary = OnAccent,
            background = BgBottom, onBackground = TextPrimary,
            surface = SurfaceCard, onSurface = TextPrimary,
            surfaceVariant = SurfaceHighlight, onSurfaceVariant = TextSecondary,
            outline = BorderColor
        )
    }

    // Dark icons in the status and navigation bars on the light theme.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = IsLightTheme
            controller.isAppearanceLightNavigationBars = IsLightTheme
        }
    }

    MaterialTheme(
        colorScheme = colors,
        typography = Typography,
        shapes = SquareShapes,
        content = content
    )
}