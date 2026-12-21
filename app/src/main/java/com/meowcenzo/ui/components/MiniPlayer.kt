package com.meowcenzo.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meowcenzo.data.Track
import com.meowcenzo.ui.screens.SleekSeekBar
import com.meowcenzo.ui.theme.*
import kotlinx.coroutines.launch

/** style: CARD (floating, tinted), BAR (edge to edge) or MINIMAL (one thin row). */
@Composable
fun MiniPlayer(
    track: Track,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    style: String,
    showArtwork: Boolean,
    barStyle: String,
    showPrevious: Boolean,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onQueue: () -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var lift by remember { mutableFloatStateOf(0f) }
    val expand by rememberUpdatedState(onExpand)
    val minimal = style == "MINIMAL"
    val progress by animateFloatAsState(
        if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
        label = "progress"
    )

    Column(
        modifier
            .fillMaxWidth()
            .padding(if (style == "CARD") 10.dp else 0.dp)
            .graphicsLayer { translationY = lift }
            .background(SurfaceElevated)
            .background(Accent.copy(alpha = if (style == "CARD") 0.18f else 0f))
            .border(1.dp, Accent.copy(alpha = 0.35f))
            .pointerInput(Unit) {
                // Follows the finger upwards and opens the player past a threshold.
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (lift < -60f) expand()
                        scope.launch { animate(lift, 0f) { v, _ -> lift = v } }
                    },
                    onDragCancel = { lift = 0f }
                ) { _, dy -> lift = (lift + dy).coerceIn(-220f, 0f) }
            }
            .clickable(onClick = onExpand)
            .animateContentSize()
    ) {
        if (barStyle == "SLIDER") {
            var target by remember { mutableFloatStateOf(0f) }
            Box(Modifier.padding(horizontal = 6.dp)) {
                SleekSeekBar(
                    positionMs = positionMs,
                    durationMs = durationMs,
                    onSeekStart = {},
                    onDrag = { target = it },
                    onDragFinished = { onSeek((target * durationMs).toLong()) }
                )
            }
        } else if (barStyle == "LINE") {
            Box(Modifier.fillMaxWidth().height(3.dp).background(SurfaceHighlight)) {
                Box(Modifier.fillMaxWidth(progress).height(3.dp).background(Accent))
            }
        }
        Row(
            Modifier.padding(start = 10.dp, end = 4.dp, bottom = 6.dp, top = if (barStyle == "SLIDER") 0.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showArtwork && !minimal) {
                AlbumArt(
                    path = track.path,
                    customCoverPath = track.customCoverPath,
                    iconSize = 22.dp,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(Modifier.width(10.dp))
            }
            AnimatedContent(
                targetState = track,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                contentKey = { it.path },
                label = "song",
                modifier = Modifier.weight(1f)
            ) { song ->
                Column {
                    Text(song.title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!minimal) Text(song.artist, color = TextSecondary, fontSize = 12.sp, maxLines = 1)
                }
            }
            if (showPrevious) IconButton(onPrevious) { Icon(Icons.Outlined.SkipPrevious, "Previous", tint = TextPrimary) }
            IconButton(onPlayPause) {
                AnimatedContent(
                    targetState = isPlaying,
                    transitionSpec = { (scaleIn() + fadeIn()) togetherWith (scaleOut() + fadeOut()) },
                    label = "playPause"
                ) { playing ->
                    Icon(if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, "Play or pause",
                        tint = Accent, modifier = Modifier.size(30.dp))
                }
            }
            IconButton(onNext) { Icon(Icons.Outlined.SkipNext, "Next", tint = TextPrimary) }
            if (!minimal) IconButton(onQueue) { Icon(Icons.Outlined.QueueMusic, "Queue", tint = TextSecondary) }
        }
    }
}