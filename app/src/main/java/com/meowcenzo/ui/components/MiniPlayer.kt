package com.meowcenzo.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meowcenzo.data.Track
import com.meowcenzo.ui.theme.Accent
import com.meowcenzo.ui.theme.TextPrimary
import com.meowcenzo.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun MiniPlayer(
    track: Track,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    canSkip: Boolean,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit = {},
    onSeekStart: () -> Unit = {},
    onSeekEnd: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 500f),
        label = "miniPressScale"
    )

    // Sliding bar reveal animation whenever track changes / track is clicked
    val slideReveal = remember(track.path) { Animatable(0f) }
    val handleSweep = remember { Animatable(0f) }

    LaunchedEffect(track.path) {
        slideReveal.snapTo(0f)
        slideReveal.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing)
        )
    }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            while (true) {
                handleSweep.snapTo(0f)
                handleSweep.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(1600, easing = FastOutSlowInEasing)
                )
            }
        } else {
            handleSweep.snapTo(0.5f)
        }
    }

    val progress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val animatedProgress by animateFloatAsState(
        targetValue = progress * slideReveal.value,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 220f),
        label = "miniProgressSweep"
    )

    val ext = track.fileName.substringAfterLast('.', "AUDIO").uppercase(Locale.US)
    val codecMicro = if (track.codecInfo.isNotBlank()) track.codecInfo else ext

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(RoundedCornerShape(2.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF16161E), Color(0xFF0E0E13))
                )
            )
            .border(1.dp, Color(0xFF262633))
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, dragAmount ->
                    change.consume()
                    if (dragAmount < -14f) {
                        onExpand()
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onExpand() },
                    onLongPress = { onExpand() }
                )
            }
    ) {
        // Top sliding pull-up handle bar with sweeping accent glow
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(46.dp)
                    .height(3.dp)
                    .background(Color(0xFF2A2A36))
            )
            Box(
                modifier = Modifier
                    .width(18.dp)
                    .height(3.dp)
                    .graphicsLayer {
                        translationX = (handleSweep.value - 0.5f) * 36f
                    }
                    .alpha(if (isPlaying) 1f else 0.4f)
                    .background(Accent)
            )
        }

        // Main row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 6.dp, bottom = 6.dp, top = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .border(
                        1.dp,
                        if (isPlaying) Accent.copy(alpha = 0.65f) else Color(0xFF2A2A36)
                    )
            ) {
                AlbumArt(
                    path = track.path,
                    customCoverPath = track.customCoverPath,
                    modifier = Modifier.size(44.dp),
                    cornerRadius = 0.dp,
                    iconSize = 18.dp
                )
            }

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title.uppercase(Locale.US),
                    color = TextPrimary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = track.artist.uppercase(Locale.US),
                        color = TextSecondary,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "· $codecMicro",
                        color = Accent.copy(alpha = 0.85f),
                        fontSize = 8.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            MiniBarsIndicator(isPlaying = isPlaying)

            IconButton(
                onClick = onPlayPause,
                modifier = Modifier.size(38.dp)
            ) {
                AnimatedContent(
                    targetState = isPlaying,
                    transitionSpec = {
                        (fadeIn(tween(150)) + scaleIn(initialScale = 0.7f)) togetherWith
                                (fadeOut(tween(110)) + scaleOut(targetScale = 0.7f))
                    },
                    label = "miniPlayPause"
                ) { playing ->
                    Icon(
                        imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = "PLAY_PAUSE",
                        tint = TextPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            IconButton(
                onClick = onNext,
                enabled = canSkip,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.SkipNext,
                    contentDescription = "NEXT",
                    tint = if (canSkip) TextPrimary else TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Sliding scrubber / seek bar (appears with animation & draggable)
        MiniSlidingSeekBar(
            positionMs = positionMs,
            durationMs = durationMs,
            animatedFraction = animatedProgress,
            onSeekStart = onSeekStart,
            onSeek = onSeek,
            onSeekEnd = onSeekEnd,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .padding(bottom = 6.dp)
        )
    }
}

@Composable
private fun MiniSlidingSeekBar(
    positionMs: Long,
    durationMs: Long,
    animatedFraction: Float,
    onSeekStart: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val fraction = if (isDragging) dragFraction else animatedFraction.coerceIn(0f, 1f)

    val thumbScale by animateFloatAsState(
        targetValue = if (isDragging) 1.35f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 480f),
        label = "miniThumbScale"
    )

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp)
                .pointerInput(durationMs) {
                    if (durationMs <= 0L) return@pointerInput
                    detectTapGestures { offset ->
                        val f = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        dragFraction = f
                        onSeekStart()
                        onSeek((f * durationMs).toLong())
                        onSeekEnd()
                    }
                }
                .pointerInput(durationMs) {
                    if (durationMs <= 0L) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            onSeekStart()
                            onSeek((dragFraction * durationMs).toLong())
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            onSeek((dragFraction * durationMs).toLong())
                        },
                        onDragEnd = {
                            isDragging = false
                            onSeekEnd()
                        },
                        onDragCancel = {
                            isDragging = false
                            onSeekEnd()
                        }
                    )
                }
        ) {
            val w = size.width
            val cy = size.height / 2f
            val trackH = 3.dp.toPx()
            val pad = 4.dp.toPx()
            val usableW = (w - pad * 2f).coerceAtLeast(1f)

            // Track background
            drawRect(
                color = Color(0xFF23232D),
                topLeft = Offset(pad, cy - trackH / 2f),
                size = Size(usableW, trackH)
            )

            // Active progress
            val activeW = usableW * fraction
            if (activeW > 0f) {
                drawRect(
                    color = Accent,
                    topLeft = Offset(pad, cy - trackH / 2f),
                    size = Size(activeW, trackH)
                )
            }

            // Sliding thumb
            val thumbX = pad + activeW
            val thumbSize = 7.dp.toPx() * thumbScale
            drawRect(
                color = Color.White,
                topLeft = Offset(thumbX - thumbSize / 2f, cy - thumbSize / 2f),
                size = Size(thumbSize, thumbSize)
            )
            drawRect(
                color = Accent,
                topLeft = Offset(
                    thumbX - (thumbSize * 0.58f) / 2f,
                    cy - (thumbSize * 0.58f) / 2f
                ),
                size = Size(thumbSize * 0.58f, thumbSize * 0.58f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatMs(if (isDragging) (dragFraction * durationMs).toLong() else positionMs),
                color = if (isDragging) Accent else TextSecondary,
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = "SLIDE UP // NOW PLAYING",
                color = TextSecondary.copy(alpha = 0.75f),
                fontSize = 7.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.8.sp
            )
            Text(
                text = formatMs(durationMs),
                color = TextSecondary,
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun MiniBarsIndicator(isPlaying: Boolean) {
    val infinite = rememberInfiniteTransition(label = "miniBars")
    val h1 by infinite.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(300, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "mb1"
    )
    val h2 by infinite.animateFloat(
        initialValue = 0.85f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(380, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "mb2"
    )
    val h3 by infinite.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(260, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "mb3"
    )

    Row(
        modifier = Modifier.padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(h1, h2, h3).forEachIndexed { idx, h ->
            val level = if (isPlaying) h else 0.2f + idx * 0.05f
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height((4 + level * 10).dp)
                    .background(if (isPlaying) Accent else Color(0xFF444455))
            )
        }
    }
}