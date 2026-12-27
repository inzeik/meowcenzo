package com.meowcenzo.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meowcenzo.data.Track
import com.meowcenzo.ui.components.AlbumArt
import com.meowcenzo.ui.components.EditMetadataDialog
import com.meowcenzo.ui.components.TrackRow
import com.meowcenzo.ui.components.formatMs
import com.meowcenzo.ui.theme.Accent
import com.meowcenzo.ui.theme.SurfaceCard
import com.meowcenzo.ui.theme.SurfaceElevated
import com.meowcenzo.ui.theme.SurfaceHighlight
import com.meowcenzo.ui.theme.TextMuted
import com.meowcenzo.ui.theme.TextPrimary
import com.meowcenzo.ui.theme.TextSecondary
import com.meowcenzo.ui.theme.BgBottom
import com.meowcenzo.viewmodel.PlayerViewModel
import java.util.Locale
import com.meowcenzo.ui.theme.OnAccent
import androidx.compose.ui.platform.LocalConfiguration

@Composable
fun LibraryScreen(
    viewModel: PlayerViewModel,
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tracks = viewModel.filteredTracks
    val playlist = viewModel.playlistTracks
    val favorites = viewModel.favoriteTracks
    val recent = viewModel.recentTracks

    var editingTrack by remember { mutableStateOf<Track?>(null) }
    var menuTrack by remember { mutableStateOf<Track?>(null) }
    val columns = (LocalConfiguration.current.screenWidthDp / 170).coerceIn(2, 6)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BgBottom)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (viewModel.isPlaying) "SYS://PLAYING_STREAM" else "SYS://LOCAL_AUDIO_CORE",
                    color = Accent,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Row {
                    IconButton(onClick = { viewModel.showSearch = !viewModel.showSearch }) {
                        Icon(
                            imageVector = if (viewModel.showSearch) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = "SEARCH",
                            tint = TextPrimary
                        )
                    }
                    IconButton(
                        onClick = {
                            if (!hasPermission) onRequestPermission()
                            viewModel.scanLibrary()
                        },
                        enabled = !viewModel.isScanning
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "REFRESH",
                            tint = if (viewModel.isScanning) TextMuted else TextPrimary
                        )
                    }
                    IconButton(onClick = { viewModel.showSettings = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "SETTINGS",
                            tint = TextPrimary
                        )
                    }
                }
            }

            // Stats strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                InlineMetric("TRACKS", "${viewModel.allTracks.size}")
                DotSeparator()
                InlineMetric("LIST", "${playlist.size}")
                DotSeparator()
                InlineMetric("FAVS", "${favorites.size}")
                DotSeparator()
                InlineMetric("RUNTIME", formatMs(viewModel.totalDurationMs))
            }

            Spacer(Modifier.height(8.dp))

            // Recently Played Rail
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "RECENT EXECUTIONS // HISTORY",
                    color = TextSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
                if (recent.isNotEmpty()) {
                    Text(
                        text = "CLEAR",
                        color = Accent,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        modifier = Modifier.clickable { viewModel.clearRecent() }
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            AnimatedContent(
                targetState = recent.isEmpty(),
                transitionSpec = {
                    (fadeIn(tween(240)) + slideInVertically { it / 5 }) togetherWith
                            (fadeOut(tween(160)) + slideOutVertically { -it / 5 })
                },
                label = "recentSwitch"
            ) { empty ->
                if (empty) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceCard)
                            .border(1.dp, SurfaceHighlight)
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = "NO RECENT TRACKS // PLAY A SONG TO LOG EXECUTION",
                            color = TextMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 0.8.sp
                        )
                    }
                } else {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(end = 4.dp)
                    ) {
                        items(recent, key = { it.path }) { item ->
                            RecentCard(
                                track = item,
                                isCurrent = item.path == viewModel.currentTrack?.path,
                                isPlaying = item.path == viewModel.currentTrack?.path && viewModel.isPlaying,
                                onClick = {
                                    val idx = recent.indexOfFirst { it.path == item.path }
                                    if (idx >= 0) {
                                        // Plays and slides up MiniPlayer with sliding bar
                                        viewModel.playTrackAt(idx, recent)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceCard)
                    .border(1.dp, SurfaceHighlight)
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                SegmentedTab(
                    title = "SONGS·${viewModel.allTracks.size}",
                    icon = Icons.Outlined.MusicNote,
                    selected = viewModel.selectedTab == 0,
                    onClick = { viewModel.selectedTab = 0 },
                    modifier = Modifier.weight(1f)
                )
                SegmentedTab(
                    title = "LISTS·${viewModel.playlists.size}",
                    icon = Icons.Outlined.QueueMusic,
                    selected = viewModel.selectedTab == 1,
                    onClick = { viewModel.selectedTab = 1 },
                    modifier = Modifier.weight(1f)
                )
                SegmentedTab(
                    title = "FAVS·${favorites.size}",
                    icon = Icons.Outlined.FavoriteBorder,
                    selected = viewModel.selectedTab == 2,
                    onClick = { viewModel.selectedTab = 2 },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(8.dp))

            // Sort & View + Lossless filter controls
            if (viewModel.selectedTab == 0) {
                Column {
                    AnimatedVisibility(visible = viewModel.showSearch) {
                        OutlinedTextField(
                            value = viewModel.searchQuery,
                            onValueChange = { viewModel.searchQuery = it },
                            placeholder = {
                                Text(
                                    "SEARCH TRACKS...",
                                    color = TextMuted,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                            shape = RoundedCornerShape(0.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Accent,
                                unfocusedBorderColor = SurfaceHighlight,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                cursorColor = Accent,
                                focusedContainerColor = SurfaceCard,
                                unfocusedContainerColor = SurfaceCard
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ToolButton(Icons.Outlined.SwapVert, viewModel.sortLabel, false, Modifier.weight(1f)) { viewModel.cycleSortMode() }
                        ToolButton(Icons.Outlined.GridView, viewModel.viewLabel, false, Modifier.weight(1f)) { viewModel.cycleViewMode() }
                        ToolButton(Icons.Outlined.Album, "BROWSE", false, Modifier.weight(1f)) { viewModel.showBrowse = true }
                        ToolButton(Icons.Outlined.HighQuality, "LOSSLESS", viewModel.losslessOnly, Modifier.weight(1f)) { viewModel.toggleLosslessOnly() }
                    }
                }
            }

            // Main content
            AnimatedContent(
                targetState = viewModel.selectedTab,
                transitionSpec = {
                    val forward = targetState > initialState
                    val direction = if (forward) 1 else -1
                    (slideInHorizontally(tween(240)) { direction * it / 4 } + fadeIn(tween(200))) togetherWith
                            (slideOutHorizontally(tween(180)) { -direction * it / 4 } + fadeOut(tween(140)))
                },
                modifier = Modifier.weight(1f),
                label = "libraryTabs"
            ) { tab ->
                Box(modifier = Modifier.fillMaxSize()) {
                    val list = when (tab) {
                        0 -> tracks
                        1 -> playlist
                        else -> favorites
                    }

                    when {
                        tab == 1 -> PlaylistsPane(viewModel)
                        tab == 0 && !hasPermission -> {
                            EmptyStateSquare(
                                title = "AUDIO ACCESS REQUIRED",
                                subtitle = "GRANT PERMISSION TO INDEX YOUR OFFLINE MUSIC LIBRARY",
                                buttonText = "GRANT PERMISSION",
                                onButton = onRequestPermission,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                        list.isEmpty() -> {
                            EmptyStateSquare(
                                title = when (tab) {
                                    0 -> if (viewModel.isScanning) "SCANNING..." else "NO TRACKS FOUND"
                                    1 -> "PLAYLIST EMPTY"
                                    else -> "NO FAVORITES YET"
                                },
                                subtitle = when (tab) {
                                    0 -> if (viewModel.isScanning) "READING LOCAL STORAGE" else "NO AUDIO FILES ON DEVICE"
                                    1 -> "TAP PLAYLIST+ IN NOW PLAYING TO SAVE TRACKS"
                                    else -> "TAP THUMBUP IN NOW PLAYING TO SAVE"
                                },
                                buttonText = if (tab == 0 && !viewModel.isScanning) "RESCAN STORAGE" else null,
                                onButton = if (tab == 0) ({ viewModel.scanLibrary() }) else null,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                        viewModel.viewMode == 1 -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(top = 2.dp, bottom = if (viewModel.currentTrack != null) 118.dp else 20.dp)
                            ) {
                                items(list.chunked(columns)) { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowItems.forEachIndexed { _, track ->
                                            val realIdx = list.indexOf(track)
                                            val isCurrent = track.path == viewModel.currentTrack?.path
                                            GridTrackCard(
                                                track = track,
                                                isCurrent = isCurrent,
                                                isPlaying = isCurrent && viewModel.isPlaying,
                                                modifier = Modifier.weight(1f).then(
                                                    if (track.path in viewModel.selectedPaths) Modifier.border(2.dp, Accent) else Modifier
                                                ),
                                                onClick = {
                                                    if (viewModel.selecting) viewModel.toggleSelected(track.path)
                                                    else viewModel.playTrackAt(realIdx, list)
                                                },
                                                onLongClick = {
                                                    if (viewModel.selecting) viewModel.toggleSelected(track.path)
                                                    else menuTrack = track
                                                }
                                            )
                                        }
                                        repeat(columns - rowItems.size) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                            Box(Modifier.fillMaxSize()) {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    contentPadding = PaddingValues(top = 2.dp, bottom = if (viewModel.currentTrack != null) 118.dp else 20.dp)
                                ) {
                                    itemsIndexed(list, key = { _, t -> t.path }) { idx, track ->
                                        val isCurrent = track.path == viewModel.currentTrack?.path
                                        Box(
                                            Modifier.background(
                                                if (track.path in viewModel.selectedPaths) Accent.copy(alpha = 0.18f)
                                                else androidx.compose.ui.graphics.Color.Transparent
                                            )
                                        ) {
                                            TrackRow(
                                                index = idx,
                                                track = track,
                                                isCurrent = isCurrent,
                                                isPlaying = isCurrent && viewModel.isPlaying,
                                                onClick = {
                                                    if (viewModel.selecting) viewModel.toggleSelected(track.path)
                                                    else viewModel.playTrackAt(idx, list)
                                                },
                                                onLongClick = {
                                                    if (viewModel.selecting) viewModel.toggleSelected(track.path)
                                                    else menuTrack = track
                                                }
                                            )
                                        }
                                    }
                                }
                                if (tab == 0 && viewModel.sortLabel == "TITLE A-Z" && list.size > 30) {
                                    com.meowcenzo.ui.components.AlphaScroller(list, listState, Modifier.fillMaxSize())
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    menuTrack?.let { track ->
        com.meowcenzo.ui.components.SongMenu(
            viewModel = viewModel,
            track = track,
            onEdit = { editingTrack = track },
            onDismiss = { menuTrack = null }
        )
    }

    editingTrack?.let { track ->
        EditMetadataDialog(
            track = track,
            onDismiss = { editingTrack = null },
            onSave = { t, title, artist, album, cover ->
                viewModel.saveTrackMetadata(t, title, artist, album, cover)
            },
            onReset = { t ->
                viewModel.resetTrackMetadata(t)
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridTrackCard(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 450f),
        label = "gridScale"
    )

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .background(if (isCurrent) SurfaceHighlight else SurfaceCard)
            .border(1.dp, if (isCurrent) Accent else SurfaceHighlight)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(8.dp)
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            AlbumArt(
                path = track.path,
                customCoverPath = track.customCoverPath,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
                cornerRadius = 0.dp,
                iconSize = 34.dp
            )
            if (isCurrent && isPlaying) {
                Box(
                    modifier = Modifier
                        .padding(4.dp)
                        .background(Color(0xDD000000))
                        .border(1.dp, Accent)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "LIVE",
                        color = Accent,
                        fontSize = 7.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = track.title.uppercase(Locale.US),
            color = if (isCurrent) Accent else TextPrimary,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = track.artist.uppercase(Locale.US),
            color = TextMuted,
            fontSize = 8.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun InlineMetric(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            color = TextMuted,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.8.sp
        )
        Text(
            text = value,
            color = TextPrimary,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun DotSeparator() {
    Box(
        modifier = Modifier
            .size(2.5.dp)
            .background(TextMuted.copy(alpha = 0.5f))
    )
}

@Composable
private fun RecentCard(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 450f),
        label = "recentScale"
    )

    val cardBg by animateColorAsState(
        targetValue = if (isCurrent) SurfaceHighlight else SurfaceCard,
        animationSpec = tween(240),
        label = "recentBg"
    )

    Column(
        modifier = Modifier
            .width(104.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .background(cardBg)
            .border(
                1.dp,
                if (isCurrent) Accent else SurfaceHighlight
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(6.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            AlbumArt(
                path = track.path,
                customCoverPath = track.customCoverPath,
                modifier = Modifier.size(90.dp),
                cornerRadius = 0.dp,
                iconSize = 26.dp
            )
            if (isCurrent && isPlaying) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .background(Color(0xDD000000))
                        .border(1.dp, Accent)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "LIVE",
                        color = Accent,
                        fontSize = 7.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = track.title.uppercase(),
            color = if (isCurrent) Accent else TextPrimary,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = track.artist.uppercase(),
            color = TextMuted,
            fontSize = 8.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SegmentedTab(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ToolButton(icon, title, selected, modifier, onClick)
}

@Composable
private fun ToolButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val color = if (selected) OnAccent else TextPrimary
    Column(
        modifier
            .background(if (selected) Accent else SurfaceElevated)
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
        Text(label, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun EmptyStateSquare(
    title: String,
    subtitle: String,
    buttonText: String?,
    onButton: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "emptyPulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(1500), RepeatMode.Reverse),
        label = "pulse"
    )

    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicOff,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier
                .size(42.dp)
                .alpha(pulse)
        )
        Text(
            text = title,
            color = TextPrimary,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            textAlign = TextAlign.Center
        )
        Text(
            text = subtitle,
            color = TextMuted,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.6.sp,
            textAlign = TextAlign.Center
        )
        if (buttonText != null && onButton != null) {
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onButton,
                shape = RoundedCornerShape(0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Accent,
                    contentColor = com.meowcenzo.ui.theme.OnAccent
                )
            ) {
                Text(
                    text = buttonText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }
        }
    }
}