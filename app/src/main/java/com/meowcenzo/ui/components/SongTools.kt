package com.meowcenzo.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meowcenzo.data.Track
import com.meowcenzo.ui.theme.*
import com.meowcenzo.viewmodel.PlayerViewModel
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- long-press menu

@Composable
fun SongMenu(viewModel: PlayerViewModel, track: Track, onEdit: () -> Unit, onDismiss: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    if (adding) {
        AddToPlaylistsDialog(viewModel, listOf(track), onDismiss = onDismiss)
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = {
            Column {
                Text(track.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                MenuRow(Icons.Outlined.SkipNext, "Play next") { viewModel.playNextMany(listOf(track)); onDismiss() }
                MenuRow(Icons.Outlined.QueueMusic, "Add to queue") { viewModel.addToQueue(listOf(track)); onDismiss() }
                MenuRow(Icons.Outlined.PlaylistAdd, "Add to playlist") { adding = true }
                MenuRow(Icons.Outlined.Album, "Go to album") { viewModel.openBrowse(0, track.album); onDismiss() }
                MenuRow(Icons.Outlined.Person, "Go to artist") { viewModel.openBrowse(1, track.artist); onDismiss() }
                MenuRow(Icons.Outlined.CheckCircle, "Select") { viewModel.toggleSelected(track.path); onDismiss() }
                MenuRow(Icons.Outlined.Edit, "Edit info") { onEdit(); onDismiss() }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("CLOSE") } }
    )
}

@Composable
private fun MenuRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Accent)
        Spacer(Modifier.width(14.dp))
        Text(label.uppercase(), color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

/** Adds one or many songs to a playlist, or to a new one. */
@Composable
fun AddToPlaylistsDialog(
    viewModel: PlayerViewModel,
    tracks: List<Track>,
    onDismiss: () -> Unit,
    onDone: () -> Unit = {}
) {
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    val paths = tracks.map { it.path }

    if (creating) {
        AlertDialog(
            onDismissRequest = onDismiss,
            containerColor = SurfaceElevated,
            title = { Text("NEW PLAYLIST", fontWeight = FontWeight.Bold) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(
                    {
                        viewModel.createPlaylist(name)
                        viewModel.addManyTo(name.trim(), paths)
                        onDone()
                        onDismiss()
                    },
                    enabled = name.isNotBlank()
                ) { Text("SAVE") }
            },
            dismissButton = { TextButton(onDismiss) { Text("CANCEL") } }
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceElevated,
        title = { Text("ADD ${tracks.size} TO PLAYLIST", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                MenuRow(Icons.Outlined.Add, "New playlist") { creating = true }
                viewModel.playlists.keys.toList().forEach { playlist ->
                    MenuRow(Icons.Outlined.QueueMusic, playlist) {
                        viewModel.addManyTo(playlist, paths)
                        onDone()
                        onDismiss()
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("CANCEL") } }
    )
}

// ---------------------------------------------------------------- multi-select

@Composable
fun SelectionBar(viewModel: PlayerViewModel, modifier: Modifier = Modifier) {
    var adding by remember { mutableStateOf(false) }
    BackHandler(
        enabled = viewModel.selecting && !viewModel.nowPlayingExpanded && !viewModel.showSettings &&
                !viewModel.showQueue && !viewModel.showBrowse
    ) { viewModel.clearSelection() }

    AnimatedVisibility(
        visible = viewModel.selecting,
        modifier = modifier,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut()
    ) {
        Row(
            Modifier.fillMaxWidth().background(SurfaceElevated).border(1.dp, Accent.copy(alpha = 0.4f)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton({ viewModel.clearSelection() }) { Icon(Icons.Outlined.Close, "Clear selection", tint = TextPrimary) }
            Text(
                "${viewModel.selectedPaths.size} SELECTED", Modifier.weight(1f),
                color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold
            )
            IconButton({ viewModel.selectAllVisible() }) { Icon(Icons.Outlined.SelectAll, "Select all", tint = TextSecondary) }
            IconButton({ viewModel.playNextMany(viewModel.selectedTracks()); viewModel.clearSelection() }) {
                Icon(Icons.Outlined.SkipNext, "Play next", tint = TextSecondary)
            }
            IconButton({ viewModel.addToQueue(viewModel.selectedTracks()); viewModel.clearSelection() }) {
                Icon(Icons.Outlined.QueueMusic, "Add to queue", tint = TextSecondary)
            }
            IconButton({ adding = true }) { Icon(Icons.Outlined.PlaylistAdd, "Add to playlist", tint = Accent) }
        }
    }
    if (adding) {
        AddToPlaylistsDialog(
            viewModel, viewModel.selectedTracks(),
            onDismiss = { adding = false },
            onDone = { viewModel.clearSelection() }
        )
    }
}

// ---------------------------------------------------------------- undo

@Composable
fun UndoBar(viewModel: PlayerViewModel, modifier: Modifier = Modifier) {
    val message = viewModel.undoMessage
    var last by remember { mutableStateOf("") }
    LaunchedEffect(message) { if (message != null) last = message }

    AnimatedVisibility(
        visible = message != null,
        modifier = modifier.padding(horizontal = 12.dp),
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut()
    ) {
        Row(
            Modifier.fillMaxWidth().background(SurfaceHighlight).border(1.dp, Accent.copy(alpha = 0.4f))
                .padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(message ?: last, Modifier.weight(1f), color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            TextButton({ viewModel.performUndo() }) { Text("UNDO", color = Accent, fontWeight = FontWeight.Bold) }
        }
    }
}

// ---------------------------------------------------------------- A-Z scroller

private fun letterOf(title: String): Char {
    val c = title.trim().firstOrNull()?.uppercaseChar() ?: '#'
    return if (c in 'A'..'Z') c else '#'
}

/** Fast scroller for a list sorted by title A-Z. Drag along the letters to jump. */
@Composable
fun AlphaScroller(tracks: List<Track>, state: LazyListState, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val alphabet = remember { ('A'..'Z').toList() + '#' }
    val firstIndex = remember(tracks) {
        val map = HashMap<Char, Int>()
        tracks.forEachIndexed { i, t -> map.putIfAbsent(letterOf(t.title), i) }
        map
    }
    var active by remember { mutableStateOf<Char?>(null) }
    var stripHeight by remember { mutableIntStateOf(1) }

    fun jump(y: Float) {
        val slot = (y / stripHeight * alphabet.size).toInt().coerceIn(0, alphabet.size - 1)
        val letter = alphabet[slot]
        active = letter
        val target = if (letter == '#') {
            firstIndex['#'] ?: 0
        } else {
            alphabet.subList(slot, 26).firstNotNullOfOrNull { firstIndex[it] } ?: (tracks.size - 1)
        }
        scope.launch { state.scrollToItem(target.coerceAtLeast(0)) }
    }

    Box(modifier, contentAlignment = Alignment.CenterEnd) {
        active?.let { letter ->
            Box(Modifier.align(Alignment.Center).size(64.dp).background(Accent), contentAlignment = Alignment.Center) {
                Text(letter.toString(), color = TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            }
        }
        Column(
            Modifier
                .fillMaxHeight(0.8f)
                .width(30.dp)
                .onSizeChanged { stripHeight = it.height.coerceAtLeast(1) }
                .pointerInput(tracks) {
                    detectTapGestures(onPress = {
                        jump(it.y)
                        tryAwaitRelease()
                        active = null
                    })
                }
                .pointerInput(tracks) {
                    detectVerticalDragGestures(
                        onDragStart = { jump(it.y) },
                        onDragEnd = { active = null },
                        onDragCancel = { active = null }
                    ) { change, _ ->
                        change.consume()
                        jump(change.position.y)
                    }
                },
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            alphabet.forEach { c ->
                Text(
                    c.toString(),
                    color = when {
                        c == active -> Accent
                        c in firstIndex -> TextSecondary
                        else -> TextMuted
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}