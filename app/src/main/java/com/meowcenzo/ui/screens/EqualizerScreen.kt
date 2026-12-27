package com.meowcenzo.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meowcenzo.ui.theme.*
import com.meowcenzo.viewmodel.PlayerViewModel
import kotlin.math.roundToInt

private val bands = listOf("31", "62", "125", "250", "500", "1K", "2K", "4K", "8K", "16K")
private val presets = linkedMapOf(
    "FLAT" to listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    "BASS" to listOf(7, 6, 4, 2, 0, 0, 0, 0, 0, 0),
    "VOCAL" to listOf(-2, -1, 0, 1, 3, 4, 3, 2, 0, -1),
    "TREBLE" to listOf(0, 0, 0, 0, 0, 1, 2, 4, 5, 6),
    "ROCK" to listOf(5, 3, 1, -1, -2, -1, 1, 3, 4, 5)
)

@Composable
fun EqualizerScreen(viewModel: PlayerViewModel) {
    BackHandler { viewModel.showEqualizer = false }
    val gains = viewModel.eqGains

    Column(
        Modifier.fillMaxSize().background(BgBottom)
            .pointerInput(Unit) { detectTapGestures { } }
            .statusBarsPadding().navigationBarsPadding()
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ viewModel.showEqualizer = false }) { Icon(Icons.Outlined.ArrowBack, "Back", tint = TextPrimary) }
            Text("EQUALISER", Modifier.weight(1f), color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Switch(viewModel.eqEnabled, { viewModel.setEqualizer(enabled = it) }, Modifier.padding(end = 12.dp))
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            presets.forEach { (name, values) ->
                val selected = gains.map { it.roundToInt() } == values
                Text(
                    name,
                    color = if (selected) OnAccent else TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                    modifier = Modifier.padding(4.dp)
                        .background(if (selected) Accent else SurfaceElevated)
                        .border(1.dp, SurfaceHighlight)
                        .clickable { viewModel.setEqualizer(true, values.map { it.toFloat() }) }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                )
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            bands.forEachIndexed { i, label ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.width(40.dp), color = TextSecondary, fontSize = 12.sp)
                    Slider(
                        value = gains[i],
                        onValueChange = { v ->
                            viewModel.setEqualizer(true, gains.toMutableList().also { it[i] = v.roundToInt().toFloat() })
                        },
                        valueRange = -12f..12f,
                        modifier = Modifier.weight(1f)
                    )
                    Text("%+d".format(gains[i].roundToInt()), Modifier.width(38.dp).padding(start = 8.dp),
                        color = TextPrimary, fontSize = 12.sp)
                }
            }
            Text("Values are in dB. Boosting a band lowers overall volume slightly to avoid distortion.",
                color = TextMuted, fontSize = 12.sp)
        }
    }
}