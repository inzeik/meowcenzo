package com.meowcenzo.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meowcenzo.data.Track
import com.meowcenzo.ui.theme.*
import com.meowcenzo.viewmodel.PlayerViewModel
import java.io.File

private val tabs = listOf("ALBUMS", "ARTISTS", "FOLDERS")

/** Albums, artists and folders, each opening into its songs. */
@Composable
fun BrowseScreen(viewModel: PlayerViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(viewModel.browseTab) }
    var openKey by rememberSaveable { mutableStateOf<String?>(viewModel.browseKey) }
    LaunchedEffect(Unit) {
        viewModel.browseTab = 0
        viewModel.browseKey = null
    }
    val all = viewModel.allTracks
    val groups = remember(all, tab) {
        all.groupBy {
            when (tab) {
                0 -> it.album
                1 -> it.artist
                else -> File(it.path).parent.orEmpty()
            }
        }.toList().sortedBy { label(it.first, tab).lowercase() }
    }
    val songs: List<Track>? = groups.firstOrNull { it.first == openKey }?.second

    BackHandler(enabled = !viewModel.nowPlayingExpanded && !viewModel.showSettings) {
        if (openKey != null) openKey = null else viewModel.showBrowse = false
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(BgBottom)
            .pointerInput(Unit) { detectTapGestures { } }
            .statusBarsPadding()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Chip("BACK", false) {
                if (openKey != null) openKey = null else viewModel.showBrowse = false
            }
            tabs.forEachIndexed { i, name ->
                Chip(name, i == tab) { tab = i; openKey = null }
            }
        }

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 140.dp)
        ) {
            if (songs == null) {
                itemsIndexed(groups) { _, (key, list) ->
                    Entry(label(key, tab), "${list.size} songs", false) { openKey = key }
                }
            } else {
                item {
                    Chip("PLAY ALL", true) { viewModel.playTrackAt(0, songs) }
                }
                itemsIndexed(songs) { i, t ->
                    Entry(t.title, t.artist, viewModel.currentTrack?.path == t.path) {
                        viewModel.playTrackAt(i, songs)
                    }
                }
            }
        }
    }
}

private fun label(key: String, tab: Int) =
    (if (tab == 2) File(key).name else key).ifBlank { "Unknown" }

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(4.dp)
            .background(if (selected) Accent else SurfaceElevated)
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (selected) OnAccent else TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Entry(title: String, subtitle: String, current: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            title, color = if (current) Accent else TextPrimary, fontSize = 15.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Text(subtitle, color = TextSecondary, fontSize = 12.sp, maxLines = 1)
    }
}