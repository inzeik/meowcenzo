package com.meowcenzo.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meowcenzo.ui.theme.*
import com.meowcenzo.viewmodel.PlayerViewModel

@Composable
fun SettingsScreen(viewModel: PlayerViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var sleep by remember { mutableStateOf(false) }
    val version = remember {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
    }

    Column(modifier.fillMaxSize().background(BgBottom).statusBarsPadding().navigationBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
            IconButton({ viewModel.showSettings = false }) { Icon(Icons.Outlined.ArrowBack, "Back", tint = TextPrimary) }
            Text("Settings", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Header("Playback")
            Setting(
                Icons.Outlined.Bedtime, "Sleep timer",
                if (viewModel.isSleepTimerActive) "%d min left".format((viewModel.sleepRemainingSec + 59) / 60) else "Off"
            ) { sleep = true }
            Setting(Icons.Outlined.Shuffle, "Shuffle", if (viewModel.shuffle) "On" else "Off") { viewModel.toggleShuffle() }

            Header("Library")
            Setting(
                Icons.Outlined.Refresh, "Rescan music",
                if (viewModel.isScanning) "Scanning…" else "${viewModel.allTracks.size} songs found"
            ) { viewModel.scanLibrary() }
            Setting(Icons.Outlined.HighQuality, "Lossless only", if (viewModel.losslessOnly) "On" else "Off") {
                viewModel.toggleLosslessOnly()
            }
            Setting(Icons.Outlined.History, "Clear recently played", "Removes the history list") { viewModel.clearRecent() }

            Header("App")
            Setting(Icons.Outlined.Security, "Permissions", "Open Android app settings") {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                )
            }

            Header("About")
            Setting(Icons.Outlined.MusicNote, "Meowcenzo", "Version $version") {}
            Setting(Icons.Outlined.WifiOff, "Offline player", "Plays the music stored on your phone") {}
            Setting(Icons.Outlined.GraphicEq, "Formats", "FLAC, ALAC, WAV, MP3, AAC, OGG, Opus") {}
        }
    }
    if (sleep) SleepTimerDialog(viewModel) { sleep = false }
}

@Composable
private fun Header(text: String) {
    Text(text, color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 6.dp))
}

@Composable
private fun Setting(icon: ImageVector, title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 1.dp).background(SurfaceCard)
            .clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Accent)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, color = TextPrimary, fontSize = 15.sp)
            Text(value, color = TextSecondary, fontSize = 12.sp)
        }
    }
}