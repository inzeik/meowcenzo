package com.meowcenzo.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meowcenzo.ui.components.formatMs
import com.meowcenzo.ui.theme.Accent
import com.meowcenzo.ui.theme.SurfaceCard
import com.meowcenzo.ui.theme.SurfaceElevated
import com.meowcenzo.ui.theme.TextMuted
import com.meowcenzo.ui.theme.TextPrimary
import com.meowcenzo.ui.theme.TextSecondary
import com.meowcenzo.viewmodel.PlayerViewModel

@Composable
fun SettingsScreen(
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF08080A))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top bar matching cyber theme
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { viewModel.showSettings = false }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "BACK",
                        tint = TextPrimary
                    )
                }
                Text(
                    text = "SYS://SETTINGS_AND_ABOUT",
                    color = Accent,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
            }
            Box(
                modifier = Modifier
                    .padding(end = 12.dp)
                    .background(Accent.copy(alpha = 0.15f))
                    .border(1.dp, Accent)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "ONLINE",
                    color = Accent,
                    fontSize = 8.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // About Section
            TechCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Info, null, tint = Accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = "SYS://ABOUT_MEOWCENZO",
                            color = TextPrimary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }
                    Text(
                        text = "V1.0.0",
                        color = TextMuted,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "OFFLINE HI-FI AUDIO ENGINE // ZERO LATENCY\nPOWERED BY JETPACK COMPOSE UI + RUST SYMPHONIA + NATIVE AAUDIO.",
                    color = TextSecondary,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 15.sp
                )
                Spacer(Modifier.height(10.dp))
                DetailLine("DEVELOPER", "INZEIK")
                DetailLine("REPOSITORY", "GITHUB.COM/INZEIK/MEOWCENZO")
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "© 2025 INZEIK. ALL RIGHTS RESERVED.",
                    color = TextMuted,
                    fontSize = 8.5.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.6.sp
                )
            }

            // Audio Engine Specs
            TechCard {
                Text(
                    text = "SYS://AUDIO_ENGINE_SPECS",
                    color = TextPrimary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(Modifier.height(8.dp))
                DetailLine("DECODER ENGINE", "RUST + SYMPHONIA")
                DetailLine("AUDIO OUTPUT", "ANDROID AAUDIO LOW-LATENCY")
                DetailLine("LOSSLESS CODECS", "FLAC / ALAC / WAV / AIFF")
                DetailLine("HI-RES AUDIOPHILE", "24-BIT / 96KHZ SUPPORT")
                DetailLine("COMPRESSED AUDIO", "M4A / AAC / MP3 / OGG")
            }

            // Library Stats
            TechCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.LibraryMusic, null, tint = Accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = "SYS://LIBRARY_METRICS",
                        color = TextPrimary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }
                Spacer(Modifier.height(8.dp))
                DetailLine("INDEXED TRACKS", "${viewModel.allTracks.size}")
                DetailLine("TOTAL RUNTIME", formatMs(viewModel.totalDurationMs))
                DetailLine("QUEUE LIST ITEMS", "${viewModel.playlistTracks.size}")
                DetailLine("FAVORITE TRACKS", "${viewModel.likedPaths.size}")
                DetailLine("RECENT EXECUTIONS", "${viewModel.recentTracks.size}")
            }

            // Theme Accent
            TechCard {
                Text(
                    text = "SYS://ACCENT_THEME",
                    color = TextPrimary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeChip("CRIMSON", 0, viewModel)
                    ThemeChip("CYAN", 1, viewModel)
                    ThemeChip("LIME", 2, viewModel)
                    ThemeChip("VIOLET", 3, viewModel)
                }
            }

            // Sleep Timer
            TechCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Timer, null, tint = Accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = "SYS://SLEEP_TIMER",
                        color = TextPrimary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimerChip("5M", 5, viewModel)
                    TimerChip("15M", 15, viewModel)
                    TimerChip("30M", 30, viewModel)
                    TimerChip("OFF", 0, viewModel)
                }
            }

            // System Actions
            TechCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Settings, null, tint = Accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = "SYS://SYSTEM_ACTIONS",
                        color = TextPrimary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }
                Spacer(Modifier.height(12.dp))

                Button(
                    onClick = { viewModel.scanLibrary() },
                    enabled = !viewModel.isScanning,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = Color.White,
                        disabledContainerColor = SurfaceElevated,
                        disabledContentColor = TextMuted
                    ),
                    shape = RoundedCornerShape(0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, if (!viewModel.isScanning) Accent else Color(0xFF282834))
                ) {
                    Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = if (viewModel.isScanning) "SCANNING..." else "RESCAN STORAGE",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                }

                Spacer(Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { viewModel.clearRecent() },
                    enabled = viewModel.recentTracks.isNotEmpty(),
                    shape = RoundedCornerShape(0.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = TextPrimary,
                        disabledContentColor = TextMuted
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0xFF282834))
                ) {
                    Icon(Icons.Outlined.Delete, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = "CLEAR RECENT HISTORY",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                }

                Spacer(Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { viewModel.clearPlaylist() },
                    enabled = viewModel.playlistTracks.isNotEmpty(),
                    shape = RoundedCornerShape(0.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = TextPrimary,
                        disabledContentColor = TextMuted
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0xFF282834))
                ) {
                    Icon(Icons.Outlined.Delete, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = "CLEAR PLAYLIST",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun TechCard(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceCard)
            .border(1.dp, Color(0xFF202028))
            .padding(14.dp)
    ) {
        Column {
            content()
        }
    }
}

@Composable
private fun ThemeChip(label: String, index: Int, viewModel: PlayerViewModel) {
    val selected = viewModel.accentIndex == index
    Surface(
        shape = RoundedCornerShape(0.dp),
        color = if (selected) Accent else SurfaceElevated,
        modifier = Modifier
            .border(1.dp, if (selected) Accent else Color(0xFF282834))
            .clickable { viewModel.selectAccentIndex(index) }
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else TextSecondary,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun TimerChip(label: String, minutes: Int, viewModel: PlayerViewModel) {
    val selected = if (minutes == 0) {
        !viewModel.isSleepTimerActive
    } else {
        viewModel.isSleepTimerActive && viewModel.sleepTimerMinutes == minutes
    }
    Surface(
        shape = RoundedCornerShape(0.dp),
        color = if (selected) Accent else SurfaceElevated,
        modifier = Modifier
            .border(1.dp, if (selected) Accent else Color(0xFF282834))
            .clickable {
                if (minutes == 0) viewModel.cancelSleepTimer() else viewModel.startSleepTimer(minutes)
            }
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else TextSecondary,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = TextSecondary,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.6.sp
        )
        Text(
            text = value,
            color = TextPrimary,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}