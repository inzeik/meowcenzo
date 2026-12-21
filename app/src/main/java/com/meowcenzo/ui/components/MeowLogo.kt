package com.meowcenzo.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform

@Composable
fun MeowLogo(modifier: Modifier = Modifier, animated: Boolean = true) {
    val spin by rememberInfiniteTransition(label = "logo").animateFloat(
        0f, 360f, infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "spin"
    )
    Canvas(modifier) {
        // White tile full size
        drawRoundRect(
            Brush.linearGradient(
                listOf(Color(0xFFF9F8F6), Color(0xFFEAE6DF)),
                start = Offset.Zero, end = Offset(size.width, size.height)
            ),
            cornerRadius = CornerRadius(size.minDimension * 0.23f)
        )

        // Art scaled to 0.78 inside the tile (same as adaptive icon)
        val artScale = 0.78f
        val u = size.minDimension * 0.8f * artScale / 108f
        val ox = (size.width - 108f * u) / 2f
        val oy = (size.height - 108f * u) / 2f
        fun p(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
        val c = p(54f, 54f)

        drawCircle(Color(0x22000000), 34f * u, c + Offset(0f, 2f * u))
        drawCircle(Color(0xFF171516), 34f * u, c)
        drawCircle(Color(0xFF3A3436), 34f * u, c, style = Stroke(1.2f * u))
        drawCircle(Color(0xFF4A4446), 26f * u, c, style = Stroke(1f * u))

        withTransform({ rotate(if (animated) spin else 0f, c) }) {
            drawCircle(Color(0xFFD5333B), 13f * u, c)
        }

        drawCircle(Color(0xFF101012), 1.6f * u, c)

        val armStart = p(90f, 18f)
        val armEnd = p(68f, 58f)
        drawLine(Color(0x33000000), armStart, armEnd, 3.6f * u, StrokeCap.Round)
        drawLine(Color(0xFFF3E9D5), armStart, armEnd, 3.2f * u, StrokeCap.Round)

        drawCircle(Color(0xFF2A2526), 5.5f * u, armStart)
        drawCircle(Color(0xFFF3E9D5), 5.5f * u, armStart, style = Stroke(1.4f * u))

        drawCircle(Color(0xFFD5333B), 2f * u, p(24f, 88f))
        drawCircle(Color(0xFFB9AC98), 2f * u, p(31f, 88f))
    }
}