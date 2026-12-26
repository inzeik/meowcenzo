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
    var terms by remember { mutableStateOf(false) }
    val backupActions = com.meowcenzo.ui.components.rememberBackupActions(viewModel)
    var folders by remember { mutableStateOf(false) }
    val version = remember {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
    }

    Column(modifier.fillMaxSize().background(BgBottom).statusBarsPadding().navigationBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
            IconButton({ viewModel.showSettings = false }) { Icon(Icons.Outlined.ArrowBack, "Back", tint = TextPrimary) }
            Text("SETTINGS", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Header("Playback")
            Setting(
                Icons.Outlined.Bedtime, "Sleep timer",
                if (viewModel.isSleepTimerActive) "%d min left".format((viewModel.sleepRemainingSec + 59) / 60) else "Off"
            ) { sleep = true }
            Setting(Icons.Outlined.Shuffle, "Shuffle", onOff(viewModel.shuffle)) { viewModel.toggleShuffle() }
            Setting(
                Icons.Outlined.Waves, "Fade between songs",
                if (viewModel.fadeSec == 0) "Off" else "${viewModel.fadeSec} sec out, then in"
            ) { viewModel.cycleFade() }
            Setting(
                Icons.Outlined.Tune, "Volume levelling",
                when (viewModel.gainMode) {
                    0 -> "Off"
                    1 -> "Track gain · needs ReplayGain tags"
                    else -> "Album gain · needs ReplayGain tags"
                }
            ) { viewModel.cycleGainMode() }
            Setting(Icons.Outlined.GraphicEq, "Equaliser", "10 bands · ${onOff(viewModel.eqEnabled)}") { viewModel.showEqualizer = true }
            Setting(Icons.Outlined.Speaker, "Audio output", "Device and sample rate") { viewModel.showOutputInfo = true }

            Header("Data")
            Setting(Icons.Outlined.Backup, "Back up", "Playlists, likes and settings to a file") { backupActions.backup() }
            Setting(Icons.Outlined.Restore, "Restore", "From a backup file") { backupActions.restore() }

            Header("Appearance")
            Setting(Icons.Outlined.Palette, "Album art colours", onOff(viewModel.dynamicColor)) { viewModel.toggleDynamicColor() }
            Setting(Icons.Outlined.ViewAgenda, "Mini player style", viewModel.miniStyle) { viewModel.cycleMiniStyle() }
            Setting(Icons.Outlined.Image, "Mini player artwork", onOff(viewModel.miniArtwork)) { viewModel.toggleMiniArtwork() }
            Setting(Icons.Outlined.LinearScale, "Mini player bar", viewModel.miniBar) { viewModel.cycleMiniBar() }
            Setting(Icons.Outlined.SkipPrevious, "Mini player previous button", onOff(viewModel.miniPrevious)) { viewModel.toggleMiniPrevious() }

            Header("Library")
            Setting(
                Icons.Outlined.Refresh, "Rescan music",
                if (viewModel.isScanning) "Scanning…" else "${viewModel.allTracks.size} songs found"
            ) { viewModel.scanLibrary() }
            Setting(Icons.Outlined.HighQuality, "Lossless only", onOff(viewModel.losslessOnly)) { viewModel.toggleLosslessOnly() }
            Setting(
                Icons.Outlined.FolderOff, "Hide folders",
                if (viewModel.excludedFolders.isEmpty()) "None hidden" else "${viewModel.excludedFolders.size} hidden"
            ) { folders = true }
            Setting(
                Icons.Outlined.Timer, "Hide short files",
                if (viewModel.minDurationSec == 0) "Off" else "Under ${viewModel.minDurationSec} sec"
            ) { viewModel.cycleMinDuration() }
            Setting(Icons.Outlined.History, "Clear recently played", "Removes the history list") { viewModel.clearRecent() }

            Header("App")
            Setting(Icons.Outlined.Security, "Permissions", "Open Android app settings") {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                )
            }

            Header("About")
            Setting(Icons.Outlined.MusicNote, "Meowcenzo $version", "Offline music player") {}
            Setting(Icons.Outlined.GraphicEq, "Formats", "FLAC, ALAC, WAV, AIFF, MP3, AAC, Vorbis") {}
            Setting(Icons.Outlined.Code, "Source code", "github.com/inzeik/meowcenzo") {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/inzeik/meowcenzo")))
                }
            }
            Setting(Icons.Outlined.BugReport, "Debug log", "Logs and crash info") { viewModel.showDebugLog = true }
            Setting(Icons.Outlined.Gavel, "Terms and licence", "Version ${com.meowcenzo.data.Legal.VERSION} · accepted") { terms = true }
            Setting(Icons.Outlined.Description, "Third-party licences", "Symphonia audio decoder (MPL 2.0)") {}
            Text(
                "© 2026 INZEIK · ALL RIGHTS RESERVED",
                color = TextMuted, fontSize = 11.sp,
                modifier = Modifier.padding(20.dp).align(Alignment.CenterHorizontally)
            )
        }
    }
    if (folders) {
        AlertDialog(
            onDismissRequest = { folders = false },
            containerColor = SurfaceElevated,
            title = { Text("HIDE FOLDERS", fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Tick a folder to hide its songs.", color = TextSecondary, fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 8.dp))
                    viewModel.libraryFolders.forEach { (folder, count) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { viewModel.toggleFolder(folder) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(folder in viewModel.excludedFolders, { viewModel.toggleFolder(folder) })
                            Column {
                                Text(folderLabel(folder), color = TextPrimary, fontSize = 14.sp)
                                Text("$count songs", color = TextSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton({ folders = false }) { Text("DONE") } }
        )
    }
    if (terms) {
        AlertDialog(
            onDismissRequest = { terms = false },
            containerColor = SurfaceElevated,
            title = { Text("TERMS AND LICENCE", fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    com.meowcenzo.data.Legal.sections.forEach { section ->
                        Text(section.title.uppercase(), color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(section.body, color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(bottom = 14.dp))
                    }
                }
            },
            confirmButton = { TextButton({ terms = false }) { Text("CLOSE") } }
        )
    }
    if (sleep) SleepTimerDialog(viewModel) { sleep = false }
}

@Composable
private fun Header(text: String) {
    Text(text.uppercase(), color = Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold,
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
            Text(title.uppercase(), color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(value.uppercase(), color = TextSecondary, fontSize = 11.sp)
        }
    }
}
private fun onOff(on: Boolean) = if (on) "On" else "Off"

private fun folderLabel(path: String): String {
    val f = java.io.File(path)
    return "${f.parentFile?.name.orEmpty()}/${f.name}".trimStart('/')
}