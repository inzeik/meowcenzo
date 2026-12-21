package com.meowcenzo.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.Font
import com.meowcenzo.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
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
    var asked by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .background(BgBottom)
            .navigationBarsPadding()
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            MeowPoster(Modifier.fillMaxWidth().aspectRatio(1f))
            Headline()
            InfoRow(0, "About", "A music player for the files on your phone.") {
                Detail("Meowcenzo plays your own library. Browse albums, artists and folders, build playlists, set a sleep timer and pick up where you left off.")
            }
            InfoRow(1, "Formats", "Lossless and everyday audio.") {
                Detail("FLAC, ALAC, WAV, MP3, AAC, M4A, OGG and Opus. Bit depth and sample rate are shown when the file provides them.")
            }
            InfoRow(2, "Offline", "Your music stays on the device.") {
                Detail("Songs are read from local storage. No account is needed to listen.")
            }
            InfoRow(3, "Repository", "github.com/inzeik/meowcenzo") {
                Detail("Developed by inzeik. The source code is on GitHub.")
                TextButton({
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/inzeik/meowcenzo")))
                    }
                }) { Text("Open on GitHub ↗") }
            }
        }

        Column(Modifier.background(SurfaceCard).padding(horizontal = 20.dp, vertical = 14.dp)) {
            PermissionTile(
                Icons.Outlined.LibraryMusic, "Music access", "Required to find your songs",
                hasAudioPermission
            ) {
                asked = true
                onRequestAudioPermission()
            }
            Spacer(Modifier.height(8.dp))
            PermissionTile(
                Icons.Outlined.Notifications, "Notifications", "Optional lock screen controls",
                hasNotificationPermission, onRequestNotificationPermission
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onComplete,
                enabled = hasAudioPermission,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RectangleShape,
                colors = ButtonDefaults.buttonColors(
                    disabledContainerColor = SurfaceHighlight,
                    disabledContentColor = TextMuted
                )
            ) {
                Text("Start listening", fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            // Android stops showing the prompt after repeated denials.
            if (asked && !hasAudioPermission) {
                TextButton({
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    )
                }, Modifier.align(Alignment.CenterHorizontally)) { Text("Not working? Open app settings") }
            }
        }
    }
}

@Composable
private fun PermissionTile(
    icon: ImageVector,
    title: String,
    note: String,
    granted: Boolean,
    onAllow: () -> Unit
) {
    val edge by animateColorAsState(if (granted) Accent else SurfaceHighlight, label = "edge")
    Row(
        Modifier
            .fillMaxWidth()
            .border(1.dp, edge)
            .clickable(enabled = !granted, onClick = onAllow)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(44.dp).background(Accent), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = TextPrimary)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, color = TextPrimary, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(note, color = TextSecondary, fontFamily = Poppins, fontSize = 11.sp)
        }
        AnimatedContent(
            targetState = granted,
            transitionSpec = { (scaleIn() + fadeIn()) togetherWith (scaleOut() + fadeOut()) },
            label = "state"
        ) { done ->
            if (done) Icon(Icons.Outlined.CheckCircle, "Allowed", tint = Accent)
            else Text("Allow", color = Accent, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
    }
}

private val Poppins = FontFamily(
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_bold, FontWeight.Bold)
)

@Composable
private fun Headline() {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = Accent)) { append("FEEL ") }
            append("EVERY NOTE OF YOUR ")
            withStyle(SpanStyle(color = Accent)) { append("OWN MUSIC.") }
        },
        color = TextPrimary, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 36.sp,
        modifier = Modifier.padding(24.dp)
    )
}

/** Numbered row between hairlines that slides in and expands on tap. */
@Composable
private fun InfoRow(index: Int, title: String, summary: String, more: @Composable ColumnScope.() -> Unit) {
    var open by remember { mutableStateOf(false) }
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(500, delayMillis = 500 + index * 140)) }
    val turn by animateFloatAsState(if (open) -90f else 0f, label = "arrow")

    Column(
        Modifier
            .graphicsLayer { alpha = enter.value; translationX = (1f - enter.value) * 200f }
            .padding(horizontal = 24.dp)
            .clickable { open = !open }
            .animateContentSize()
    ) {
        HorizontalDivider(color = TextMuted)
        Row(Modifier.padding(vertical = 14.dp)) {
            Text("0${index + 1}", color = TextMuted, fontSize = 11.sp, modifier = Modifier.width(34.dp))
            Column(Modifier.weight(1f)) {
                Text(title.uppercase(), color = TextPrimary, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(summary, color = TextSecondary, fontFamily = Poppins, fontSize = 12.sp)
                if (open) more()
            }
            Text("↘", color = Accent, fontSize = 18.sp, modifier = Modifier.graphicsLayer { rotationZ = turn })
        }
    }
}

@Composable
private fun Detail(text: String) {
    Text(text, color = TextSecondary, fontFamily = Poppins, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 10.dp))
}