package com.meowcenzo.ui.screens

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meowcenzo.ui.theme.*
import com.meowcenzo.viewmodel.PlayerViewModel

/** Shows what is playing and which output it is going to, so the sample rate story is clear. */
@Composable
fun OutputInfoScreen(viewModel: PlayerViewModel) {
    BackHandler { viewModel.showOutputInfo = false }
    val context = LocalContext.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var refresh by remember { mutableIntStateOf(0) }

    val devices = remember(refresh) { audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }
    val inUse: Set<Int> = remember(refresh) {
        if (Build.VERSION.SDK_INT >= 33) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            audio.getAudioDevicesForAttributes(attrs).map { it.id }.toSet()
        } else emptySet()
    }
    val mixerRate = remember(refresh) { audio.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() }
    val buffer = remember(refresh) { audio.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER) }

    val track = viewModel.currentTrack
    val fileRate = track?.codecInfo?.let { info ->
        Regex("""(\d+(?:\.\d+)?)\s*KHZ""", RegexOption.IGNORE_CASE).find(info)
            ?.groupValues?.get(1)?.toDoubleOrNull()?.times(1000)?.toInt()
    }

    Column(
        Modifier.fillMaxSize().background(BgBottom)
            .pointerInput(Unit) { detectTapGestures { } }
            .statusBarsPadding()
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ viewModel.showOutputInfo = false }) { Icon(Icons.Outlined.ArrowBack, "Back", tint = TextPrimary) }
            Text("AUDIO OUTPUT", Modifier.weight(1f), color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(
                "REFRESH", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { refresh++ }.padding(12.dp)
            )
        }

        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Section("Now playing file")
            if (track == null) {
                Value("Nothing playing", "Start a song to see its format here.")
            } else {
                Value("Title", track.title)
                Value("Format", track.codecInfo.ifBlank { "Unknown" })
            }

            Section("Android mixer")
            Value("Output sample rate", mixerRate?.let { "$it Hz" } ?: "Unknown")
            Value("Frames per buffer", buffer ?: "Unknown")
            if (fileRate != null && mixerRate != null) {
                Note(
                    when {
                        fileRate > mixerRate ->
                            "This file is $fileRate Hz and the phone's mixer runs at $mixerRate Hz, so it is converted down before it reaches the speaker or headphones."
                        fileRate < mixerRate ->
                            "This file is $fileRate Hz and the mixer runs at $mixerRate Hz, so it is converted up."
                        else -> "The file's sample rate matches the mixer, so no conversion is needed."
                    }
                )
            }

            Section("Output devices")
            if (devices.isEmpty()) Value("None found", "No output devices reported.")
            devices.forEach { device ->
                val active = device.id in inUse
                Column(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        .border(1.dp, if (active) Accent else SurfaceHighlight)
                        .background(SurfaceCard).padding(12.dp)
                ) {
                    Text(
                        (device.productName?.toString()?.takeIf { it.isNotBlank() } ?: typeName(device.type)).uppercase(),
                        color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold
                    )
                    Text(
                        typeName(device.type).uppercase() + if (active) "  ·  IN USE" else "",
                        color = if (active) Accent else TextSecondary, fontSize = 11.sp
                    )
                    Text(
                        "RATES: " + (device.sampleRates.takeIf { it.isNotEmpty() }?.joinToString(", ") { "${it / 1000.0}K" } ?: "ANY"),
                        color = TextSecondary, fontSize = 11.sp
                    )
                    Text(
                        "CHANNELS: " + (device.channelCounts.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "ANY"),
                        color = TextSecondary, fontSize = 11.sp
                    )
                }
            }
            Note("Android normally mixes everything at one fixed rate. Some USB DACs can take higher rates directly, which this screen shows when the device reports it.")
        }
    }
}

@Composable
private fun Section(text: String) {
    Text(
        text.uppercase(), color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 18.dp, bottom = 6.dp)
    )
}

@Composable
private fun Value(label: String, value: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label.uppercase(), color = TextMuted, fontSize = 10.sp)
        Text(value, color = TextPrimary, fontSize = 14.sp)
    }
}

@Composable
private fun Note(text: String) {
    Text(text, color = TextSecondary, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(vertical = 8.dp))
}

private fun typeName(type: Int): String = when (type) {
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Built-in speaker"
    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
    AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired headset"
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired headphones"
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth"
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth (calls)"
    AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB audio"
    AudioDeviceInfo.TYPE_HDMI -> "HDMI"
    26 -> "Bluetooth LE"
    else -> "Other output"
}