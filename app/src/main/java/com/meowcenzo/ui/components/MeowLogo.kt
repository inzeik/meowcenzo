package com.meowcenzo.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale

// x, top, bottom of each bar. Together they form a play symbol.
private val bars = listOf(Triple(36f, 32f, 76f), Triple(45f, 36.5f, 71.5f), Triple(54f, 41f, 67f), Triple(63f, 45.5f, 62.5f), Triple(72f, 50f, 58f))

/** The app logo: a play symbol made of sound bars, with soft depth. */
@Composable
fun MeowLogo(modifier: Modifier = Modifier, animated: Boolean = true) {
    val beat by rememberInfiniteTransition(label = "logo").animateFloat(
        0f, 6.2832f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "beat"
    )
    val silver = Brush.verticalGradient(listOf(Color.White, Color(0xFFA0A4AE)))
    Canvas(modifier) {
        val unit = size.minDimension / 48f
        scale(unit, unit, pivot = Offset.Zero) {
            drawContext.transform.translate(-30f, -30f)
            bars.forEachIndexed { i, (x, top, bottom) ->
                val stretch = if (animated) kotlin.math.sin(beat - i * 0.9f) * 2f else 0f
                val start = Offset(x - 3.25f, top - stretch)
                val bar = Size(6.5f, (bottom - top + 2 * stretch).coerceAtLeast(6.5f))
                val round = CornerRadius(3.25f)
                drawRoundRect(Color(0x66000000), start + Offset(0f, 2.5f), bar, round)
                drawRoundRect(silver, start, bar, round)
            }
        }
    }
}