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
                    val cx = w / 2f
                    val cy = size.height / 2f
                    val s = w / 108f

                    // Deep Obsidian Radial Backlight
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF22222A), Color(0xFF121217), bg),
                            center = Offset(cx, cy),
                            radius = w * 0.58f
                        )
                    )

                    val p = waveProgress.value
                    val cap = StrokeCap.Round
                    val strokeW = 6.5f * s

                    // 1. Left Dash
                    drawLine(
                        color = Color.White.copy(alpha = p),
                        start = Offset(32f * s, 54f * s),
                        end = Offset(40f * s, 54f * s),
                        strokeWidth = strokeW,
                        cap = cap
                    )

                    // 2. Center Play/Next Chevron
                    val chevronPath = Path().apply {
                        moveTo(44f * s, 39f * s)
                        lineTo(56f * s, 54f * s)
                        lineTo(44f * s, 69f * s)
                    }

                    drawPath(
                        path = chevronPath,
                        color = Color.White.copy(alpha = p),
                        style = Stroke(
                            width = strokeW,
                            cap = cap,
                            join = StrokeJoin.Round
                        )
                    )

                    // 3. Right Sound Rays
                    // Top Ray
                    drawLine(
                        color = Color.White.copy(alpha = p),
                        start = Offset(62f * s, 43f * s),
                        end = Offset(62f * s + (4f * s * p), 43f * s - (5f * s * p)),
                        strokeWidth = strokeW,
                        cap = cap
                    )

                    // Middle Ray
                    drawLine(
                        color = Color.White.copy(alpha = p),
                        start = Offset(63f * s, 54f * s),
                        end = Offset(63f * s + (11f * s * p), 54f * s),
                        strokeWidth = strokeW,
                        cap = cap
                    )

                    // Bottom Ray
                    drawLine(
                        color = Color.White.copy(alpha = p),
                        start = Offset(62f * s, 65f * s),
                        end = Offset(62f * s + (4f * s * p), 65f * s + (5f * s * p)),
                        strokeWidth = strokeW,
                        cap = cap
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