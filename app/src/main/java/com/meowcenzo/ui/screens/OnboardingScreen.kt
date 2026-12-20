package com.meowcenzo.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meowcenzo.ui.theme.Accent
import com.meowcenzo.ui.theme.SurfaceCard
import com.meowcenzo.ui.theme.SurfaceElevated
import com.meowcenzo.ui.theme.TextMuted
import com.meowcenzo.ui.theme.TextPrimary
import com.meowcenzo.ui.theme.TextSecondary

@Composable
fun OnboardingScreen(
    hasAudioPermission: Boolean,
    hasNotificationPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onComplete: () -> Unit
) {
    var step by remember {
        mutableIntStateOf(if (hasAudioPermission) 1 else 0)
    }

    val infinite = rememberInfiniteTransition(label = "onboardPulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val glow by infinite.animateFloat(
        initialValue = 0.10f,
        targetValue = 0.22f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF08080A))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Accent.copy(alpha = glow), Color.Transparent)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(26.dp))

            Box(
                modifier = Modifier
                    .size(88.dp)
                    .alpha(pulse)
                    .background(SurfaceElevated)
                    .border(1.dp, Accent.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(42.dp)
                )
            }

            Spacer(Modifier.height(18.dp))

            Text(
                text = "WELCOME TO MEOWCENZO",
                color = TextPrimary,
                fontSize = 15.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = "OFFLINE HI-FI AUDIO // RUST ENGINE",
                color = Accent,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.2.sp,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(20.dp))

            // Step dots
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StepSquare(active = step == 0, done = hasAudioPermission)
                StepSquare(active = step == 1, done = hasNotificationPermission)
            }

            Spacer(Modifier.height(18.dp))

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val forward = targetState > initialState
                    val dir = if (forward) 1 else -1
                    (slideInHorizontally(tween(260)) { dir * it / 2 } + fadeIn(tween(200))) togetherWith
                            (slideOutHorizontally(tween(200)) { -dir * it / 2 } + fadeOut(tween(140)))
                },
                modifier = Modifier.fillMaxWidth(),
                label = "onboardStep"
            ) { currentStep ->
                if (currentStep == 0) {
                    PermissionCardSquare(
                        icon = Icons.Outlined.FolderOpen,
                        title = "STEP 1 // LOCAL MUSIC ACCESS",
                        description = "Meowcenzo scans your device Music, Download, and Audio folders to index FLAC, ALAC, M4A, AAC, MP3, WAV, OGG, and Opus files.",
                        granted = hasAudioPermission,
                        grantLabel = "ALLOW AUDIO ACCESS",
                        onGrant = onRequestAudioPermission,
                        onContinue = { step = 1 },
                        finalButtonLabel = "CONTINUE"
                    )
                } else {
                    PermissionCardSquare(
                        icon = Icons.Outlined.NotificationsActive,
                        title = "STEP 2 // NOTIFICATION ACCESS",
                        description = "Allow notifications so playback controls remain available in the notification shade and lock screen during background playback.",
                        granted = hasNotificationPermission,
                        grantLabel = "ALLOW NOTIFICATIONS",
                        onGrant = onRequestNotificationPermission,
                        onContinue = onComplete,
                        allowSkip = true,
                        onSkip = onComplete,
                        finalButtonLabel = "START PLAYER"
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            AnimatedVisibility(
                visible = step == 0 && hasAudioPermission,
                enter = fadeIn() + slideInVertically { it / 3 },
                exit = fadeOut()
            ) {
                Button(
                    onClick = { step = 1 },
                    shape = RoundedCornerShape(0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 18.dp)
                ) {
                    Text(
                        text = "NEXT // NOTIFICATIONS",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }
            }

            if (step == 0) {
                Text(
                    text = "AUDIO ACCESS IS REQUIRED TO PLAY LOCAL FILES",
                    color = TextMuted,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.8.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            } else {
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun StepSquare(active: Boolean, done: Boolean) {
    val color by animateColorAsState(
        targetValue = when {
            done -> Accent
            active -> Accent.copy(alpha = 0.75f)
            else -> Color(0xFF24242E)
        },
        animationSpec = tween(220),
        label = "stepSquareColor"
    )
    Box(
        modifier = Modifier
            .size(if (active) 10.dp else 7.dp)
            .background(color)
    )
}

@Composable
private fun PermissionCardSquare(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    grantLabel: String,
    onGrant: () -> Unit,
    onContinue: () -> Unit,
    allowSkip: Boolean = false,
    onSkip: (() -> Unit)? = null,
    finalButtonLabel: String = "CONTINUE"
) {
    Surface(
        shape = RoundedCornerShape(0.dp),
        color = SurfaceCard,
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFF20202A))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .background(if (granted) Accent.copy(alpha = 0.16f) else SurfaceElevated)
                    .border(1.dp, if (granted) Accent else Color(0xFF2B2B38)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (granted) Icons.Outlined.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (granted) Accent else TextPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = title,
                color = TextPrimary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = description,
                color = TextSecondary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = 16.sp,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(16.dp))

            if (!granted) {
                Button(
                    onClick = onGrant,
                    shape = RoundedCornerShape(0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = grantLabel,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(0.dp),
                    color = Accent.copy(alpha = 0.16f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Accent.copy(alpha = 0.5f))
                        .clickable(onClick = onContinue)
                ) {
                    Text(
                        text = "GRANTED // $finalButtonLabel",
                        color = Accent,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
            }

            if (allowSkip && onSkip != null && !granted) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "SKIP FOR NOW",
                    color = TextMuted,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier
                        .clickable(onClick = onSkip)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}