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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
    val bg = Color(0xFF08080A)
    val amber = Color(0xFFFFB340)
    val coral = Color(0xFFFF453A)
    val crimson = Color(0xFFD7002B)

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

                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF22222A), Color(0xFF111116), bg),
                            center = Offset(cx, cy * 0.85f),
                            radius = w * 0.68f
                        )
                    )

                    drawCircle(
                        color = Color.Black.copy(alpha = 0.45f),
                        radius = 27f * s,
                        center = Offset(cx, cy + 1.8f * s)
                    )

                    drawCircle(
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFF3A3A45), Color(0xFF1E1E24), Color(0xFF101014)),
                            start = Offset(cx - 18f * s, cy - 26f * s),
                            end = Offset(cx + 18f * s, cy + 28f * s)
                        ),
                        radius = 27f * s,
                        center = Offset(cx, cy)
                    )

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFF121218), Color(0xFF08080B)),
                            center = Offset(cx, cy - 6f * s),
                            radius = 24f * s
                        ),
                        radius = 21.5f * s,
                        center = Offset(cx, cy)
                    )

                    val p = waveProgress.value
                    val bars = listOf(
                        Triple(38.8f, 13f, 4.2f),
                        Triple(46.3f, 22f, 4.2f),
                        Triple(51.4f, 33f, 5.2f),
                        Triple(57.7f, 22f, 4.2f),
                        Triple(65.0f, 13f, 4.2f)
                    )

                    bars.forEach { (bx, targetH, bw) ->
                        val barH = targetH * s * p
                        val left = cx + (bx - 54f) * s
                        val top = cy - barH / 2f

                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(amber, coral, crimson),
                                startY = top,
                                endY = top + barH
                            ),
                            topLeft = Offset(left, top),
                            size = Size(bw * s, barH),
                            cornerRadius = CornerRadius((bw / 2f) * s, (bw / 2f) * s)
                        )
                    }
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
                color = coral,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.sp,
                modifier = Modifier.alpha(textAlpha.value * 0.9f)
            )
        }
    }
}