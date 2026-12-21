package com.meowcenzo.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform

/** The app logo: a dark turntable with a red label. The label turns slowly when animated. */
@Composable
fun MeowLogo(modifier: Modifier = Modifier, animated: Boolean = true) {
    val spin by rememberInfiniteTransition(label = "logo").animateFloat(
        0f, 360f, infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "spin"
    )
    Canvas(modifier) {
        // The artwork sits at 80% of the tile, so it reads smaller and keeps its margin.
        val u = size.minDimension * 0.8f / 108f
        val ox = (size.width - 108f * u) / 2f
        val oy = (size.height - 108f * u) / 2f
        fun p(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
        val c = p(54f, 54f)

        drawRoundRect(
            Brush.linearGradient(
                listOf(Color(0xFF2A1113), Color(0xFF0B0B0C)),
                start = Offset.Zero, end = Offset(size.width, size.height)
            ),
            cornerRadius = CornerRadius(size.minDimension * 0.23f)
        )
        drawCircle(Color(0x66000000), 34f * u, c + Offset(0f, 2f * u))
        drawCircle(Color(0xFF1A1718), 34f * u, c)
        drawCircle(Color(0xFF3A3436), 34f * u, c, style = Stroke(1.2f * u))
        drawCircle(Color(0xFF464042), 26f * u, c, style = Stroke(1f * u))
        withTransform({ rotate(if (animated) spin else 0f, c) }) {
            drawCircle(Color(0xFFDD383F), 13f * u, c)
        }
        drawCircle(Color(0xFF0B0B0C), 1.6f * u, c)
        drawLine(Color(0xFFF3E9D5), p(90f, 18f), p(68f, 58f), 3.2f * u, StrokeCap.Round)
        drawCircle(Color(0xFF2A2526), 5.5f * u, p(90f, 18f))
        drawCircle(Color(0xFFF3E9D5), 5.5f * u, p(90f, 18f), style = Stroke(1.4f * u))
        drawCircle(Color(0xFFDD383F), 2f * u, p(24f, 88f))
        drawCircle(Color(0x78F3E9D5), 2f * u, p(31f, 88f))
    }
}