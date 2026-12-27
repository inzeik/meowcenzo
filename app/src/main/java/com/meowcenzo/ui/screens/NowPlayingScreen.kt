package com.meowcenzo.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.Icons
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.outlined.Bedtime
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
import com.meowcenzo.data.LyricLine
import com.meowcenzo.data.ParsedLyrics
import com.meowcenzo.data.Track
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
import com.meowcenzo.ui.theme.BgBottom
import com.meowcenzo.ui.theme.SurfaceHighlight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.platform.LocalConfiguration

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
    var editingTrack by remember { mutableStateOf<Track?>(null) }
    var addingTrack by remember { mutableStateOf<com.meowcenzo.data.Track?>(null) }
    var showSleep by remember { mutableStateOf(false) }
    addingTrack?.let { AddToPlaylistDialog(viewModel, it) { addingTrack = null } }
    if (showSleep) SleepTimerDialog(viewModel) { showSleep = false }
    var showFullLyrics by remember { mutableStateOf(false) }

    val parsedLyrics: ParsedLyrics? = viewModel.parsedLyrics

    val lyricsPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null && track != null) {
            viewModel.importLyricsFromUri(track, uri)
        }
    }

    val likeTint by animateColorAsState(
        targetValue = if (isLiked) Accent else TextPrimary,
        animationSpec = tween(240),
        label = "likeTint"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BgBottom)
    ) {
        // Landscape: cover on the left, controls on the right. Portrait: one column, capped on tablets.
        val config = LocalConfiguration.current
        val landscape = config.screenWidthDp > config.screenHeightDp
        val art: @Composable (Modifier) -> Unit = { artModifier ->
            Box(
                modifier = artModifier
            ) {
                AlbumArt(
                    path = track?.path,
                    customCoverPath = track?.customCoverPath,
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = 0.dp,
                    iconSize = 120.dp,
                    largeGradient = true,
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(70.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, BgBottom.copy(alpha = 0.8f))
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
                            .padding(start = 10.dp, top = 10.dp)
                    )
                }

                EqualizerBars(
                    isPlaying = viewModel.isPlaying,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                )
            }
        }
        val sheet: @Composable (Modifier) -> Unit = { sheetModifier ->
            Column(
                modifier = sheetModifier
                    .background(SurfaceCard)
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "NOW_PLAYING // SYS_CORE",
                        color = Accent,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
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
                    color = TextPrimary,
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

                Spacer(Modifier.height(12.dp))

                // ---------- UNIFORM ACTION ROW ----------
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
                                tint = TextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(0.dp),
                            color = TextPrimary,
                            modifier = Modifier.clickable {
                                viewModel.closeNowPlaying()
                                viewModel.selectedTab = 1
                            }
                        ) {
                            Text(
                                text = "LISTS·${viewModel.playlists.size}",
                                color = BgBottom,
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
                                tint = TextPrimary,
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
                                tint = TextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { addingTrack = track },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PlaylistAdd,
                                contentDescription = "ADD TO PLAYLIST",
                                tint = TextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { showSleep = true },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Bedtime,
                                contentDescription = "SLEEP TIMER",
                                tint = if (viewModel.isSleepTimerActive) Accent else TextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { editingTrack = track },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MoreHoriz,
                                contentDescription = "EDIT METADATA",
                                tint = TextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // ---------- SHARP SLIDER + CENTER RED DOT TRIGGER ----------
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

                Spacer(Modifier.height(2.dp))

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

                Spacer(Modifier.height(8.dp))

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

                Spacer(Modifier.height(14.dp))

                // ---------- ALWAYS-VISIBLE LYRICS SECTION ----------
                LyricsSection(
                    parsed = parsedLyrics,
                    positionMs = displayPosMs,
                    onLoadLyrics = { lyricsPicker.launch("*/*") },
                    onOpenFull = {
                        if (parsedLyrics != null) showFullLyrics = true
                    }
                )

                Spacer(Modifier.height(10.dp))

                // ---------- SHARP SQUARE QUEUE / UP NEXT CARD ----------
                Surface(
                    shape = RoundedCornerShape(0.dp),
                    color = SurfaceCard,
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, SurfaceHighlight)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "UP NEXT // QUEUE",
                                color = TextPrimary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = "${viewModel.playlistCount} SAVED",
                                color = Accent,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        val nextTrack = viewModel.activeQueue.getOrNull(viewModel.currentIndex + 1)
                        TextButton(onClick = { viewModel.showQueue = true }) { Text("OPEN QUEUE ↗") }
                        Text(
                            text = if (nextTrack != null) {
                                "${cleanUpper(nextTrack.title, "UNTITLED")}  ·  ${cleanUpper(nextTrack.artist, "UNKNOWN ARTIST")}"
                            } else {
                                "TAP PLAYLIST+ TO SAVE THIS TRACK TO YOUR LIST"
                            },
                            color = TextSecondary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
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
                            color = TextPrimary,
                            modifier = Modifier
                                .padding(top = 12.dp)
                                .align(Alignment.CenterHorizontally)
                        ) {
                            Text(
                                text = msg,
                                color = BgBottom,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
            }
        }
        if (landscape) {
            Row(Modifier.fillMaxSize()) {
                art(Modifier.statusBarsPadding().fillMaxHeight().aspectRatio(1f))
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    sheet(Modifier.fillMaxWidth())
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                art(Modifier.widthIn(max = 560.dp).fillMaxWidth().statusBarsPadding().aspectRatio(1f))
                sheet(Modifier.widthIn(max = 560.dp).fillMaxWidth())
            }
        }


        // ---------- CENTER RED DOT WHEN SEEKING ----------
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

        // ---------- FULL-SCREEN LYRICS OVERLAY ----------
        AnimatedVisibility(
            visible = showFullLyrics && parsedLyrics != null,
            enter = fadeIn(tween(200)) + slideInVertically { it / 4 },
            exit = fadeOut(tween(160)),
            modifier = Modifier.fillMaxSize()
        ) {
            FullLyricsOverlay(
                parsed = parsedLyrics!!,
                positionMs = displayPosMs,
                displayTitle = displayTitle,
                displayArtist = displayArtist,
                onClose = { showFullLyrics = false }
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
private fun LyricsSection(
    parsed: ParsedLyrics?,
    positionMs: Long,
    onLoadLyrics: () -> Unit,
    onOpenFull: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(0.dp),
        color = SurfaceCard,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, SurfaceHighlight)
            .clickable(enabled = parsed != null) { onOpenFull() }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        parsed == null -> "LYRICS // NONE FOUND"
                        parsed.isSynced -> "LYRICS // SYNCED"
                        else -> "LYRICS // PLAIN"
                    },
                    color = Accent,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                if (parsed == null) {
                    Surface(
                        shape = RoundedCornerShape(0.dp),
                        color = Accent,
                        modifier = Modifier.clickable(onClick = onLoadLyrics)
                    ) {
                        Text(
                            text = "LOAD .LRC / .TXT",
                            color = TextPrimary,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                } else {
                    Text(
                        text = "${parsed.lines.size} LINES · TAP TO OPEN",
                        color = TextMuted,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            if (parsed == null) {
                Text(
                    text = "NO EMBEDDED LYRICS OR .LRC SIDECAR FOR THIS TRACK.\nPLACE A .LRC FILE NEXT TO THE AUDIO OR TAP LOAD ABOVE.",
                    color = TextMuted,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 14.sp
                )
            } else if (parsed.isSynced) {
                val lines = parsed.lines
                val currentIdx = lines.indexOfLast { it.timestampMs >= 0 && it.timestampMs <= positionMs }

                val current = lines.getOrNull(currentIdx) ?: lines.firstOrNull()
                val next = lines.getOrNull((currentIdx + 1).coerceAtLeast(0))

                if (current != null) {
                    Text(
                        text = current.text,
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 17.sp
                    )
                }
                if (next != null && next != current) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = next.text,
                        color = TextSecondary,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 15.sp
                    )
                }
            } else {
                parsed.lines.take(3).forEach { line ->
                    Text(
                        text = line.text,
                        color = TextSecondary,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 15.sp
                    )
                }
                if (parsed.lines.size > 3) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "+${parsed.lines.size - 3} MORE LINES",
                        color = TextMuted,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
private fun FullLyricsOverlay(
    parsed: ParsedLyrics,
    positionMs: Long,
    displayTitle: String,
    displayArtist: String,
    onClose: () -> Unit
) {
    val listState = rememberLazyListState()
    val lines = parsed.lines
    val currentIdx = if (parsed.isSynced) {
        lines.indexOfLast { it.timestampMs >= 0 && it.timestampMs <= positionMs }
    } else -1

    LaunchedEffect(currentIdx) {
        if (currentIdx >= 0) {
            listState.animateScrollToItem(index = (currentIdx - 2).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgBottom)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "LYRICS // ${if (parsed.isSynced) "SYNCED" else "PLAIN"}",
                    color = Accent,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "$displayTitle · $displayArtist",
                    color = TextSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "CLOSE",
                color = TextPrimary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .border(1.dp, SurfaceHighlight)
                    .clickable(onClick = onClose)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(lines) { idx, line ->
                val active = parsed.isSynced && idx == currentIdx
                Text(
                    text = line.text,
                    color = if (active) TextPrimary else TextSecondary,
                    fontSize = if (active) 16.sp else 13.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    lineHeight = if (active) 22.sp else 19.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                )
            }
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
                    .border(1.5.dp, Accent, androidx.compose.ui.graphics.RectangleShape)
            )
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .background(Accent.copy(alpha = 0.22f), androidx.compose.ui.graphics.RectangleShape)
            )
            Box(
                modifier = Modifier
                    .size(if (isDragging) 15.dp else 13.dp)
                    .border(2.dp, Color.White.copy(alpha = 0.85f), androidx.compose.ui.graphics.RectangleShape)
                    .background(Accent, androidx.compose.ui.graphics.RectangleShape)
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
                    .background(Accent, androidx.compose.ui.graphics.RectangleShape)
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
internal fun SleekSeekBar(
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
            color = SurfaceHighlight,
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
            color = TextPrimary,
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