package com.meowcenzo.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meowcenzo.data.ParsedLyrics
import com.meowcenzo.ui.components.AlbumArt
import com.meowcenzo.ui.components.EditMetadataDialog
import com.meowcenzo.ui.components.PlayerControls
import com.meowcenzo.ui.components.formatMs
import com.meowcenzo.ui.theme.Accent
import com.meowcenzo.ui.theme.SurfaceCard
import com.meowcenzo.ui.theme.TextMuted
import com.meowcenzo.ui.theme.TextPrimary
import com.meowcenzo.ui.theme.TextSecondary
import com.meowcenzo.viewmodel.PlayerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private fun cleanUpper(raw: String?, fallback: String): String {
    if (raw.isNullOrBlank()) return fallback
    val t = raw.trim()
    return if (t.equals("<unknown>", ignoreCase = true) || t.equals("unknown", ignoreCase = true)) {
        fallback
    } else {
        t.uppercase()
    }
}

@Composable
fun NowPlayingScreen(
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier
) {
    val track = viewModel.currentTrack
    val displayTitle = cleanUpper(track?.title, "NOTHING PLAYING")
    val displayArtist = cleanUpper(track?.artist, "UNKNOWN ARTIST")
    val displayAlbum = cleanUpper(track?.album, "SINGLE")
    val isLiked = track?.let { viewModel.likedPaths.contains(it.path) } == true

    val duration = viewModel.durationMs
    val displayPosMs = viewModel.seekDragMs?.toLong() ?: viewModel.positionMs

    val scope = rememberCoroutineScope()
    var isSeeking by remember { mutableStateOf(false) }
    var showSeekRedDot by remember { mutableStateOf(false) }
    var editingTrack by remember { mutableStateOf<com.meowcenzo.data.Track?>(null) }

    val likeTint by animateColorAsState(
        targetValue = if (isLiked) Accent else Color(0xFFF1F1F1),
        animationSpec = tween(240),
        label = "likeTint"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF08080A))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            // ---------- STATIC ALBUM COVER + CODEC BADGE + EQUALIZER ----------
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp)
            ) {
                AlbumArt(
                    path = track?.path,
                    customCoverPath = track?.customCoverPath,
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = 0.dp,
                    iconSize = 120.dp,
                    largeGradient = true
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xEE0C0C10))
                            )
                        )
                )

                if (track != null) {
                    val codecText = if (track.codecInfo.isNotBlank()) {
                        track.codecInfo
                    } else {
                        track.fileName.substringAfterLast('.', "AUDIO").uppercase(Locale.US)
                    }
                    SharpCodecBadge(
                        codecText = codecText,
                        isPlaying = viewModel.isPlaying,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(start = 12.dp, top = 12.dp)
                    )
                }

                EqualizerBars(
                    isPlaying = viewModel.isPlaying,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(14.dp)
                )
            }

            // ---------- BOTTOM SHEET & CONTROLS ----------
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0C0C10))
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "NOW_PLAYING // SYS_CORE",
                        color = Accent,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    )
                    Text(
                        text = if (viewModel.isPlaying) "STATE: RUNNING" else "STATE: IDLE",
                        color = TextMuted,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.8.sp
                    )
                }

                Text(
                    text = displayTitle,
                    color = Color.White,
                    fontSize = 19.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(4.dp))

                Text(
                    text = "$displayArtist  ·  $displayAlbum  ·  ${formatMs(track?.durationMs ?: 0L)}",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                AnimatedVisibility(visible = viewModel.isSleepTimerActive) {
                    Text(
                        text = "SLEEP TIMER · ${viewModel.sleepRemainingSec / 60}M ${viewModel.sleepRemainingSec % 60}S",
                        color = Accent,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }

                Spacer(Modifier.height(14.dp))

                // ---------- ACTION BUTTON ROW ----------
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clickable {
                                    viewModel.closeNowPlaying()
                                    viewModel.selectedTab = 1
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.QueueMusic,
                                contentDescription = "PLAYLIST",
                                tint = Color(0xFFF1F1F1),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(0.dp),
                            color = Color.White,
                            modifier = Modifier.clickable {
                                viewModel.closeNowPlaying()
                                viewModel.selectedTab = 1
                            }
                        ) {
                            Text(
                                text = "LIST·${viewModel.playlistCount}",
                                color = Color.Black,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        IconButton(
                            onClick = { viewModel.toggleLike(track) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ThumbUp,
                                contentDescription = "LIKE",
                                tint = likeTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.dislikeTrack(track) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ThumbDown,
                                contentDescription = "DISLIKE",
                                tint = Color(0xFFF1F1F1),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.shareTrack(track) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = "SHARE",
                                tint = Color(0xFFF1F1F1),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.addToPlaylist(track) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PlaylistAdd,
                                contentDescription = "ADD TO PLAYLIST",
                                tint = Color(0xFFF1F1F1),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.cyclePlaybackSpeed() },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Text(
                                text = "${viewModel.playbackSpeed}X",
                                color = Accent,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        IconButton(
                            onClick = { editingTrack = track },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreHoriz,
                                contentDescription = "EDIT METADATA",
                                tint = Color(0xFFF1F1F1),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // ---------- SLEEK SEEK BAR & TIME ----------
                SleekSeekBar(
                    positionMs = displayPosMs,
                    durationMs = duration,
                    onSeekStart = {
                        isSeeking = true
                        showSeekRedDot = true
                    },
                    onDrag = { fraction ->
                        viewModel.seekDragMs = (fraction * duration).toFloat()
                    },
                    onDragFinished = {
                        isSeeking = false
                        val target = viewModel.seekDragMs?.toLong() ?: viewModel.positionMs
                        viewModel.seekDragMs = null
                        viewModel.seekTo(target)
                        scope.launch {
                            delay(700)
                            if (!isSeeking) showSeekRedDot = false
                        }
                    }
                )

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatMs(displayPosMs),
                        color = if (isSeeking) Accent else TextMuted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (isSeeking) FontWeight.Bold else FontWeight.Normal
                    )
                    Text(
                        text = formatMs(duration),
                        color = TextMuted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Spacer(Modifier.height(10.dp))

                PlayerControls(
                    isPlaying = viewModel.isPlaying,
                    shuffle = viewModel.shuffle,
                    repeatMode = viewModel.repeatMode,
                    canSkip = viewModel.activeQueue.isNotEmpty(),
                    onPlayPause = { viewModel.togglePlayPause() },
                    onPrev = { viewModel.previous() },
                    onNext = { viewModel.next() },
                    onToggleShuffle = { viewModel.toggleShuffle() },
                    onCycleRepeat = { viewModel.cycleRepeat() }
                )

                Spacer(Modifier.height(16.dp))

                // ---------- REAL-TIME TIME-SYNCED LYRICS SECTION ----------
                Surface(
                    shape = RoundedCornerShape(0.dp),
                    color = SurfaceCard,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0xFF202028))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        val parsed = viewModel.currentParsedLyrics
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "LYRICS // EMBEDDED_STREAM",
                                color = Accent,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                            val lyricsStateTag = when {
                                viewModel.isLyricsLoading -> "[LOADING]"
                                parsed?.isSynced == true -> "[SYNCED]"
                                parsed != null -> "[EMBEDDED]"
                                else -> "[INSTRUMENTAL]"
                            }
                            Box(
                                modifier = Modifier
                                    .background(if (parsed != null) Accent.copy(alpha = 0.15f) else Color(0xFF1E1E26))
                                    .border(1.dp, if (parsed != null) Accent else Color(0xFF2E2E38))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = lyricsStateTag,
                                    color = if (parsed != null) Accent else TextMuted,
                                    fontSize = 8.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        if (viewModel.isLyricsLoading) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .background(Color(0xFF08080B))
                                    .border(1.dp, Color(0xFF181822)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "SCANNING EMBEDDED LYRICS & SYNC STREAMS...",
                                    color = TextMuted,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 0.8.sp
                                )
                            }
                        } else if (parsed != null) {
                            InteractiveSyncedLyricsView(
                                parsedLyrics = parsed,
                                positionMs = displayPosMs,
                                onSeekTo = { viewModel.seekTo(it) }
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF08080B))
                                    .border(1.dp, Color(0xFF181822))
                                    .padding(16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "NO EMBEDDED LYRICS DETECTED",
                                        color = TextSecondary,
                                        fontSize = 10.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.sp,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = "THIS TRACK HAS NO EMBEDDED USLT/SYNCED LYRICS TAGS.\nENJOY THE INSTRUMENTAL HI-FI SOUNDSCAPE.",
                                        color = TextMuted,
                                        fontSize = 9.sp,
                                        fontFamily = FontFamily.Monospace,
                                        letterSpacing = 0.5.sp,
                                        textAlign = TextAlign.Center,
                                        lineHeight = 14.sp
                                    )
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = viewModel.toastMessage != null,
                    enter = fadeIn(tween(200)) + slideInVertically { it / 2 } + scaleIn(initialScale = 0.9f),
                    exit = fadeOut(tween(180))
                ) {
                    val msg = viewModel.toastMessage
                    if (msg != null) {
                        Surface(
                            shape = RoundedCornerShape(0.dp),
                            color = Color.White,
                            modifier = Modifier
                                .padding(top = 12.dp)
                                .align(Alignment.CenterHorizontally)
                        ) {
                            Text(
                                text = msg,
                                color = Color.Black,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }

        // ---------- RED DOT APPEARING ON NOW PLAYING SCREEN WHEN SEEKING ----------
        AnimatedVisibility(
            visible = showSeekRedDot,
            enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.6f),
            exit = fadeOut(tween(260)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            SeekLaserRedDot(
                timeText = formatMs(displayPosMs),
                isDragging = isSeeking
            )
        }
    }

    editingTrack?.let { t ->
        EditMetadataDialog(
            track = t,
            onDismiss = { editingTrack = null },
            onSave = { tr, title, artist, album, cover ->
                viewModel.saveTrackMetadata(tr, title, artist, album, cover)
            },
            onReset = { tr ->
                viewModel.resetTrackMetadata(tr)
            }
        )
    }
}

@Composable
private fun InteractiveSyncedLyricsView(
    parsedLyrics: ParsedLyrics,
    positionMs: Long,
    onSeekTo: (Long) -> Unit
) {
    if (parsedLyrics.isSynced) {
        val activeIndex = remember(positionMs, parsedLyrics) {
            val idx = parsedLyrics.lines.indexOfLast { it.timestampMs >= 0L && it.timestampMs <= positionMs }
            if (idx >= 0) idx else 0
        }

        val listState = rememberLazyListState()

        LaunchedEffect(activeIndex) {
            if (activeIndex in parsedLyrics.lines.indices) {
                listState.animateScrollToItem(
                    index = (activeIndex - 1).coerceAtLeast(0)
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .background(Color(0xFF08080B))
                .border(1.dp, Color(0xFF181822)),
            contentPadding = PaddingValues(vertical = 12.dp, horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(parsedLyrics.lines) { index, line ->
                val isActive = (index == activeIndex)
                val lineBg by animateColorAsState(
                    targetValue = if (isActive) Accent.copy(alpha = 0.15f) else Color.Transparent,
                    animationSpec = tween(200),
                    label = "lyricsLineBg"
                )
                val textColor by animateColorAsState(
                    targetValue = if (isActive) Accent else Color(0xD9FFFFFF),
                    animationSpec = tween(200),
                    label = "lyricsTextColor"
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(lineBg)
                        .border(
                            1.dp,
                            if (isActive) Accent.copy(alpha = 0.4f) else Color.Transparent
                        )
                        .clickable {
                            if (line.timestampMs >= 0L) {
                                onSeekTo(line.timestampMs)
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = line.text,
                        color = textColor,
                        fontSize = if (isActive) 14.5.sp else 12.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        letterSpacing = 0.4.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier.weight(1f)
                    )

                    if (line.timestampMs >= 0L) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = formatMs(line.timestampMs),
                            color = if (isActive) Accent else TextMuted,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 140.dp, max = 260.dp)
                .background(Color(0xFF08080B))
                .border(1.dp, Color(0xFF181822))
                .padding(14.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = parsedLyrics.rawText,
                color = TextPrimary,
                fontSize = 12.5.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = 22.sp,
                letterSpacing = 0.4.sp
            )
        }
    }
}

@Composable
private fun SeekLaserRedDot(
    timeText: String,
    isDragging: Boolean
) {
    val infinite = rememberInfiniteTransition(label = "redDotPulse")
    val ringAlpha by infinite.animateFloat(
        initialValue = 0.75f,
        targetValue = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ringAlpha"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier.size(64.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .alpha(ringAlpha)
                    .border(1.5.dp, Accent, CircleShape)
            )
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .background(Accent.copy(alpha = 0.22f), CircleShape)
            )
            Box(
                modifier = Modifier
                    .size(if (isDragging) 15.dp else 13.dp)
                    .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                    .background(Accent, CircleShape)
            )
        }

        Surface(
            shape = RoundedCornerShape(0.dp),
            color = Color(0xE608080A),
            modifier = Modifier.border(1.dp, Accent.copy(alpha = 0.7f))
        ) {
            Text(
                text = "SEEK // $timeText",
                color = Color.White,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun SharpCodecBadge(
    codecText: String,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "codecDotBlink")
    val blinkAlpha by infinite.animateFloat(
        initialValue = 1.0f,
        targetValue = 0.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "blinkAlpha"
    )

    val dotAlpha = if (isPlaying) blinkAlpha else 0.30f

    Surface(
        shape = RoundedCornerShape(0.dp),
        color = Color(0xD908080A),
        modifier = modifier.border(1.dp, Color.White.copy(alpha = 0.18f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(4.5.dp)
                    .alpha(dotAlpha)
                    .background(Accent, CircleShape)
            )
            Text(
                text = codecText,
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 7.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun SleekSeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeekStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragFinished: () -> Unit
) {
    var barSize by remember { mutableStateOf(IntSize.Zero) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val progress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val activeFraction = if (isDragging) dragFraction else progress

    val thumbScale by animateFloatAsState(
        targetValue = if (isDragging) 1.35f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 450f),
        label = "seekThumbScale"
    )

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .onSizeChanged { barSize = it }
            .pointerInput(durationMs) {
                if (durationMs <= 0L) return@pointerInput
                detectTapGestures { offset ->
                    val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    dragFraction = fraction
                    onSeekStart()
                    onDrag(fraction)
                    onDragFinished()
                }
            }
            .pointerInput(durationMs) {
                if (durationMs <= 0L) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeekStart()
                        onDrag(dragFraction)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onDrag(dragFraction)
                    },
                    onDragEnd = {
                        isDragging = false
                        onDragFinished()
                    },
                    onDragCancel = {
                        isDragging = false
                        onDragFinished()
                    }
                )
            }
    ) {
        val w = size.width
        val h = size.height
        val cy = h / 2f
        val trackHeight = 4.dp.toPx()
        val padding = 7.dp.toPx()
        val usableW = (w - padding * 2f).coerceAtLeast(1f)

        drawRect(
            color = Color(0xFF282832),
            topLeft = Offset(padding, cy - trackHeight / 2f),
            size = Size(usableW, trackHeight)
        )

        val activeW = usableW * activeFraction
        if (activeW > 0f) {
            drawRect(
                color = Accent,
                topLeft = Offset(padding, cy - trackHeight / 2f),
                size = Size(activeW, trackHeight)
            )
        }

        val thumbX = padding + activeW
        if (isDragging) {
            drawCircle(
                color = Accent.copy(alpha = 0.28f),
                radius = 12.dp.toPx() * thumbScale,
                center = Offset(thumbX, cy)
            )
        }

        val thumbSize = 10.dp.toPx() * thumbScale
        drawRect(
            color = Color.White,
            topLeft = Offset(thumbX - thumbSize / 2f, cy - thumbSize / 2f),
            size = Size(thumbSize, thumbSize)
        )
        drawRect(
            color = Accent,
            topLeft = Offset(
                thumbX - (thumbSize * 0.62f) / 2f,
                cy - (thumbSize * 0.62f) / 2f
            ),
            size = Size(thumbSize * 0.62f, thumbSize * 0.62f)
        )
    }
}

@Composable
private fun EqualizerBars(
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "npEq")
    val bars = List(6) { index ->
        val h by transition.animateFloat(
            initialValue = 0.2f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = 260 + index * 80,
                    easing = FastOutSlowInEasing
                ),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bar$index"
        )
        h
    }

    val pausedLevel by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.25f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 180f),
        label = "eqPauseCollapse"
    )

    Surface(
        shape = RoundedCornerShape(0.dp),
        color = Color(0xAA000000),
        modifier = modifier.border(1.dp, Color.White.copy(alpha = 0.15f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            bars.forEachIndexed { idx, h ->
                val base = 0.2f + (idx * 0.04f)
                val level = if (isPlaying) h else base
                Box(
                    modifier = Modifier
                        .width(2.5.dp)
                        .height((4 + level * pausedLevel * 16).dp)
                        .background(Accent)
                )
            }
        }
    }
}