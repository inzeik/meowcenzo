package com.meowcenzo.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.meowcenzo.data.Track
import com.meowcenzo.ui.components.rememberM3uActions
import com.meowcenzo.ui.theme.*
import com.meowcenzo.viewmodel.PlayerViewModel

@Composable
fun PlaylistsPane(viewModel: PlayerViewModel) {
    var open by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    val openName = open
    val paths = if (openName != null) viewModel.playlists[openName] else null
    var smart by remember { mutableStateOf<String?>(null) }
    val m3u = rememberM3uActions(viewModel)
    val smartSongs = remember(smart, viewModel.allTracks) { smart?.let { viewModel.smartTracks(it) }.orEmpty() }
    BackHandler(enabled = (paths != null || smart != null) && !viewModel.nowPlayingExpanded && !viewModel.showSettings) {
        if (smart != null) smart = null else open = null
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 140.dp)) {
        val smartName = smart
        if (smartName != null) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ smart = null }) { Icon(Icons.Outlined.ArrowBack, "Back", tint = TextPrimary) }
                    Text(smartName, Modifier.weight(1f), color = TextPrimary, maxLines = 1)
                    IconButton({ viewModel.playTrackAt(0, smartSongs) }, enabled = smartSongs.isNotEmpty()) {
                        Icon(Icons.Outlined.PlayArrow, "Play all", tint = Accent)
                    }
                }
            }
            if (smartSongs.isEmpty()) item { Line(Icons.Outlined.Info, "Nothing here yet", "Play some music and check back") {} }
            itemsIndexed(smartSongs) { i, t ->
                Line(Icons.Outlined.MusicNote, t.title, t.artist) { viewModel.playTrackAt(i, smartSongs) }
            }
        } else if (paths == null) {
            items(viewModel.smartListNames) { n ->
                Line(Icons.Outlined.AutoAwesome, n, "Updates automatically") { smart = n }
            }
            item { Line(Icons.Outlined.Add, "New playlist", "Create a collection") { creating = true } }
            item { Line(Icons.Outlined.FileDownload, "Import playlist", ".m3u or .m3u8 file") { m3u.importPlaylist() } }
            items(viewModel.playlists.keys.toList()) { name ->
                Line(Icons.Outlined.QueueMusic, name, "${viewModel.playlists[name]?.size ?: 0} songs") { open = name }
            }
        } else {
            
            val name = openName.orEmpty()
            val byPath = viewModel.allTracks.associateBy { it.path }
            val songs: List<Track> = paths.mapNotNull { byPath[it] }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ open = null }) { Icon(Icons.Outlined.ArrowBack, "Back", tint = TextPrimary) }
                    Text(name, Modifier.weight(1f), color = TextPrimary, maxLines = 1)
                    IconButton({ viewModel.playTrackAt(0, songs) }) { Icon(Icons.Outlined.PlayArrow, "Play all", tint = Accent) }
                    IconButton({ m3u.exportPlaylist(name) }) { Icon(Icons.Outlined.FileUpload, "Export as M3U", tint = TextPrimary) }
                    IconButton({ renaming = true }) { Icon(Icons.Outlined.Edit, "Rename", tint = TextPrimary) }
                    IconButton({ viewModel.deletePlaylist(name); open = null }) { Icon(Icons.Outlined.Delete, "Delete", tint = TextSecondary) }
                }
            }
            itemsIndexed(songs) { i, t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        Line(Icons.Outlined.MusicNote, t.title, t.artist) { viewModel.playTrackAt(i, songs) }
                    }
                    IconButton({ viewModel.removeFrom(name, t.path) }) { Icon(Icons.Outlined.Close, "Remove", tint = TextMuted) }
                }
            }
        }
    }

    if (creating) NameDialog("New playlist", "", { creating = false }) { viewModel.createPlaylist(it) }
    if (renaming) NameDialog("Rename playlist", open.orEmpty(), { renaming = false }) {
        if (viewModel.renamePlaylist(open.orEmpty(), it)) open = it.trim()
    }
}

@Composable
fun AddToPlaylistDialog(viewModel: PlayerViewModel, track: Track, onDismiss: () -> Unit) {
    var creating by remember { mutableStateOf(false) }
    if (creating) {
        NameDialog("New playlist", "", onDismiss) {
            viewModel.createPlaylist(it)
            viewModel.addTo(it.trim(), track.path)
        }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = { Text("Add to playlist") },
        text = {
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                item { Line(Icons.Outlined.Add, "New playlist", "Create and add") { creating = true } }
                items(viewModel.playlists.keys.toList()) { name ->
                    Line(Icons.Outlined.QueueMusic, name, "${viewModel.playlists[name]?.size ?: 0} songs") {
                        viewModel.addTo(name, track.path)
                        onDismiss()
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun SleepTimerDialog(viewModel: PlayerViewModel, onDismiss: () -> Unit) {
    val left = viewModel.sleepRemainingSec
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = {
            Text(if (viewModel.isSleepTimerActive) "Stops in %d:%02d".format(left / 60, left % 60) else "Sleep timer")
        },
        text = {
            Column {
                listOf(5, 15, 30, 45, 60, 90).forEach { m ->
                    Line(Icons.Outlined.Bedtime, "$m minutes", "") {
                        viewModel.startSleepTimer(m)
                        onDismiss()
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Close") } },
        dismissButton = {
            if (viewModel.isSleepTimerActive) {
                TextButton({ viewModel.cancelSleepTimer(); onDismiss() }) { Text("Turn off") }
            }
        }
    )
}

@Composable
private fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = { Text(title) },
        text = { OutlinedTextField(text, { text = it }, singleLine = true) },
        confirmButton = {
            TextButton({ onOk(text); onDismiss() }, enabled = text.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun Line(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Accent)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, color = TextPrimary, maxLines = 1)
            if (sub.isNotEmpty()) Text(sub, color = TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
    }
}