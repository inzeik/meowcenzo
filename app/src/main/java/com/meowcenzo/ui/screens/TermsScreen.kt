package com.meowcenzo.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meowcenzo.data.Legal
import com.meowcenzo.ui.components.MeowLogo
import com.meowcenzo.ui.theme.*

/** First-launch screen: the user must accept the terms and licence to continue. */
@Composable
fun TermsScreen(onAccept: () -> Unit, onDecline: () -> Unit) {
    BackHandler { onDecline() }

    Column(
        Modifier.fillMaxSize().background(BgBottom).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MeowLogo(Modifier.size(30.dp))
            Spacer(Modifier.width(12.dp))
            TermsMono("Meowcenzo", 13, TextPrimary, bold = true)
        }
        Spacer(Modifier.height(20.dp))
        TermsMono("Terms and licence", 22, TextPrimary, bold = true)
        Spacer(Modifier.height(4.dp))
        TermsMono("Please read before you continue", 11, TextSecondary)
        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = SurfaceHighlight)

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
            Legal.sections.forEachIndexed { i, section ->
                Reveal(i * 90) {
                    Column(Modifier.padding(bottom = 18.dp)) {
                        TermsMono("0${i + 1}  ${section.title}", 12, Accent, bold = true)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            section.body,
                            color = TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = SurfaceHighlight)
        Spacer(Modifier.height(12.dp))
        TermsMono("By continuing you accept these terms and the licence.", 10, TextMuted)
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onAccept,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RectangleShape,
            colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = TextPrimary)
        ) { TermsMono("Agree and continue", 14, TextPrimary, bold = true) }
        TextButton(onDecline, Modifier.align(Alignment.CenterHorizontally)) {
            TermsMono("Decline and exit", 11, TextSecondary)
        }
    }
}

@Composable
private fun Reveal(delayMs: Int, content: @Composable () -> Unit) {
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(500, delayMillis = delayMs, easing = FastOutSlowInEasing)) }
    Box(Modifier.graphicsLayer { alpha = t.value; translationY = (1f - t.value) * 30f }) { content() }
}

@Composable
private fun TermsMono(text: String, size: Int, color: Color, bold: Boolean = false) {
    Text(
        text.uppercase(),
        color = color,
        fontSize = size.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        letterSpacing = 1.2.sp
    )
}