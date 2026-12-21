package com.meowcenzo.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(
    onFinished: () -> Unit
) {
    val bg = Color(0xFF171717)
    val accent = Color(0xFFD5333B)

    val logoScale = remember { Animatable(0.78f) }
    val logoAlpha = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val waveProgress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch { logoAlpha.animateTo(1f, tween(320)) }
        launch {
            logoScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 260f)
            )
        }
        launch { waveProgress.animateTo(1f, tween(680, easing = FastOutSlowInEasing)) }
        delay(350)
        textAlpha.animateTo(1f, tween(420))
        delay(1000)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(160.dp)
                    .scale(logoScale.value)
                    .alpha(logoAlpha.value),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val cx = w / 2f
                    val cy = h / 2f
                    val s = w / 108f

                    // Studio Dark Backlight Radial Gradient
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF24242C), Color(0xFF121217), bg),
                            center = Offset(cx, cy),
                            radius = w * 0.58f
                        )
                    )

                    // Warm Ambient Crimson Halo
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0x55D5333B), Color(0x00D5333B)),
                            center = Offset(cx, cy),
                            radius = w * 0.45f
                        ),
                        radius = w * 0.45f,
                        center = Offset(cx, cy)
                    )

                    val p = waveProgress.value

                    // Central Play Chevron (Pristine White)
                    val playPath = Path().apply {
                        moveTo(45f * s, 38f * s)
                        lineTo(61f * s, 54f * s)
                        lineTo(45f * s, 70f * s)
                    }

                    drawPath(
                        path = playPath,
                        color = Color.White.copy(alpha = p),
                        style = Stroke(
                            width = 5.5f * s,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    val rayWidth = 5.5f * s
                    val rayCap = StrokeCap.Round

                    // Top Ray
                    drawLine(
                        color = accent.copy(alpha = p),
                        start = Offset(54f * s, 25f * s),
                        end = Offset(54f * s, 25f * s + (8f * s * p)),
                        strokeWidth = rayWidth,
                        cap = rayCap
                    )

                    // Bottom Ray
                    drawLine(
                        color = accent.copy(alpha = p),
                        start = Offset(54f * s, 83f * s),
                        end = Offset(54f * s, 83f * s - (8f * s * p)),
                        strokeWidth = rayWidth,
                        cap = rayCap
                    )

                    // Right Ray
                    drawLine(
                        color = accent.copy(alpha = p),
                        start = Offset(71f * s, 54f * s),
                        end = Offset(71f * s + (8f * s * p), 54f * s),
                        strokeWidth = rayWidth,
                        cap = rayCap
                    )

                    // Left Ray
                    drawLine(
                        color = accent.copy(alpha = p),
                        start = Offset(29f * s, 54f * s),
                        end = Offset(29f * s - (8f * s * p), 54f * s),
                        strokeWidth = rayWidth,
                        cap = rayCap
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            Text(
                text = "MEOWCENZO",
                color = Color.White,
                fontSize = 20.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 4.sp,
                modifier = Modifier.alpha(textAlpha.value)
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = "HI-FI AUDIO CORE",
                color = accent,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.sp,
                modifier = Modifier.alpha(textAlpha.value * 0.9f)
            )
        }
    }
}