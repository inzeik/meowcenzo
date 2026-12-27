package com.meowcenzo.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.meowcenzo.data.Track
import com.meowcenzo.ui.components.AlbumArt
import com.meowcenzo.ui.theme.*
import com.meowcenzo.viewmodel.PlayerViewModel
import kotlinx.coroutines.launch

@Composable
fun QueueScreen(viewModel: PlayerViewModel) {
    BackHandler { viewModel.showQueue = false }
    val queue = viewModel.activeQueue
    val state = rememberLazyListState((viewModel.currentIndex).coerceAtLeast(0))

    Column(
        Modifier.fillMaxSize().background(BgBottom)
            .pointerInput(Unit) { detectTapGestures { } }
            .statusBarsPadding()
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ viewModel.showQueue = false }) { Icon(Icons.Outlined.KeyboardArrowDown, "Close", tint = TextPrimary) }
            Column {
                Text("UP NEXT", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(
                    "${queue.size} songs · hold the handle to move, swipe to remove",
                    color = TextSecondary, fontSize = 12.sp
                )
            }
        }
        LazyColumn(Modifier.weight(1f), state) {
            itemsIndexed(queue, key = { _, t -> t.path }) { i, track ->
                QueueRow(viewModel, track, i, Modifier.animateItem())
            }
            // Lets the last song scroll clear of the navigation bar.
            item { Spacer(Modifier.navigationBarsPadding().height(16.dp)) }
        }
    }
}

@Composable
private fun QueueRow(viewModel: PlayerViewModel, track: Track, index: Int, motion: Modifier) {
    val scope = rememberCoroutineScope()
    val rowHeight = with(LocalDensity.current) { 64.dp.toPx() }
    val position by rememberUpdatedState(index)
    var dragY by remember { mutableFloatStateOf(0f) }
    var swipeX by remember { mutableFloatStateOf(0f) }
    val current = viewModel.currentTrack?.path == track.path

    // The dragged row follows the finger; the others slide into place.
    Box((if (dragY == 0f) motion else Modifier).zIndex(if (dragY != 0f) 1f else 0f).graphicsLayer { translationY = dragY }) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .graphicsLayer {
                    translationX = swipeX
                    alpha = 1f - (kotlin.math.abs(swipeX) / size.width)
                }
                .background(if (current || dragY != 0f) SurfaceElevated else BgBottom)
                .pointerInput(current) {
                    if (current) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (kotlin.math.abs(swipeX) > size.width * 0.35f) viewModel.removeFromQueue(track)
                            else scope.launch { animate(swipeX, 0f) { v, _ -> swipeX = v } }
                        },
                        onDragCancel = { swipeX = 0f }
                    ) { _, dx -> swipeX += dx }
                }
                .clickable { viewModel.playTrackAt(position, viewModel.activeQueue) }
                .padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AlbumArt(path = track.path, customCoverPath = track.customCoverPath, iconSize = 20.dp, modifier = Modifier.size(46.dp))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(track.title, color = if (current) Accent else TextPrimary, fontSize = 14.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (current) "Now playing" else track.artist, color = TextSecondary, fontSize = 12.sp, maxLines = 1)
            }
            if (!current) {
                IconButton({ viewModel.playNext(track) }) { Icon(Icons.Outlined.VerticalAlignTop, "Play next", tint = TextSecondary) }
            }
            Box(
                Modifier.size(52.dp).pointerInput(track.path) {
                    detectDragGestures(
                        onDragEnd = { dragY = 0f },
                        onDragCancel = { dragY = 0f }
                    ) { change, amount ->
                        change.consume()
                        dragY += amount.y
                        val step = if (dragY > rowHeight / 2) 1 else if (dragY < -rowHeight / 2) -1 else 0
                        if (step != 0 && position + step in viewModel.activeQueue.indices) {
                            viewModel.moveInQueue(position, position + step)
                            dragY -= step * rowHeight
                        }
                    }
                },
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Outlined.DragHandle, "Reorder", tint = TextMuted) }
        }
    }
}