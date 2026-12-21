package com.meowcenzo.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.meowcenzo.ui.components.MeowLogo
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.font.FontFamily
import com.meowcenzo.ui.components.MeowPoster
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meowcenzo.ui.theme.*

@Composable
fun OnboardingScreen(
    hasAudioPermission: Boolean,
    hasNotificationPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onComplete: () -> Unit
) {
    val context = LocalContext.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    var asked by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = step > 0) { step-- }

    Column(
        Modifier.fillMaxSize().background(BgBottom).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MeowLogo(Modifier.size(32.dp))
            Spacer(Modifier.width(12.dp))
            Mono("Meowcenzo", 14, TextPrimary, Modifier.weight(1f))
            Mono("Step ${step + 1}/4", 11, TextSecondary)
        }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(4) { i ->
                val fill by animateFloatAsState(if (i <= step) 1f else 0f, tween(500), label = "bar")
                Box(Modifier.weight(1f).height(3.dp).background(SurfaceHighlight)) {
                    Box(Modifier.fillMaxWidth(fill).height(3.dp).background(Accent))
                }
            }
        }

        AnimatedContent(
            targetState = step,
            modifier = Modifier.weight(1f),
            transitionSpec = {
                val forward = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(420)) { it * forward } + fadeIn(tween(420))) togetherWith
                        (slideOutHorizontally(tween(320)) { -it * forward } + fadeOut(tween(200)))
            },
            label = "step"
        ) { page ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when (page) {
                    0 -> {
                        MeowPoster(Modifier.fillMaxWidth().height(280.dp).border(1.dp, TextSecondary))
                        Words("Your music.\nOffline.", "FLAC, ALAC, WAV, MP3 and more, played straight from your phone.")
                    }
                    1 -> {
                        Emblem(Icons.Outlined.LibraryMusic, hasAudioPermission)
                        Words("Find your songs", "Music access is required to list the audio on this phone.")
                    }
                    2 -> {
                        Emblem(Icons.Outlined.Notifications, hasNotificationPermission)
                        Words("Stay in control", "Notifications put play, skip and seek on your lock screen. Optional.")
                    }
                    else -> {
                        Emblem(Icons.Outlined.Headphones, true)
                        Words("All set", "Press play and enjoy.")
                    }
                }
            }
        }

        val needsAudio = step == 1 && !hasAudioPermission
        val needsNotification = step == 2 && !hasNotificationPermission
        Button(
            onClick = {
                when {
                    needsAudio -> { asked = true; onRequestAudioPermission() }
                    needsNotification -> onRequestNotificationPermission()
                    step < 3 -> step++
                    else -> onComplete()
                }
            },
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RectangleShape
        ) {
            Mono(
                when {
                    needsAudio -> "Allow music access"
                    needsNotification -> "Allow notifications"
                    step == 3 -> "Start listening"
                    else -> "Next"
                }, 14, TextPrimary
            )
        }
        Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
            if (needsNotification) {
                TextButton({ step++ }) { Mono("Skip", 11, TextSecondary) }
            } else if (needsAudio && asked) {
                // Android stops showing the prompt after repeated denials.
                TextButton({
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    )
                }) { Mono("Open app settings", 11, TextSecondary) }
            }
        }
    }
}

@Composable
private fun Mono(text: String, size: Int, color: Color, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), modifier = modifier, color = color, fontSize = size.sp,
        fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp
    )
}

@Composable
private fun Words(title: String, body: String) {
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(600, delayMillis = 200)) }
    Column(
        Modifier.padding(top = 28.dp).graphicsLayer { alpha = rise.value; translationY = (1f - rise.value) * 60f },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            title.uppercase(), color = TextPrimary, fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 32.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
        Text(
            body.uppercase(), color = TextSecondary, fontFamily = FontFamily.Monospace,
            fontSize = 12.sp, lineHeight = 20.sp, textAlign = TextAlign.Center
        )
    }
}

/** Large icon with rings that ripple until the step is complete. */
@Composable
private fun Emblem(icon: ImageVector, done: Boolean) {
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1800)), label = "ring"
    )
    Box(Modifier.padding(top = 24.dp).size(200.dp), contentAlignment = Alignment.Center) {
        if (!done) listOf(0f, 0.5f).forEach { delay ->
            Box(
                Modifier.size(110.dp).graphicsLayer {
                    val t = (pulse + delay) % 1f
                    scaleX = 1f + t * 0.8f
                    scaleY = scaleX
                    alpha = 1f - t
                }.border(2.dp, Accent)
            )
        }
        Box(Modifier.size(110.dp).background(Accent), contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = done,
                transitionSpec = { (scaleIn() + fadeIn()) togetherWith (scaleOut() + fadeOut()) },
                label = "done"
            ) { ok ->
                Icon(
                    if (ok && icon != Icons.Outlined.Headphones) Icons.Outlined.Check else icon,
                    null, tint = TextPrimary, modifier = Modifier.size(52.dp)
                )
            }
        }
    }
}