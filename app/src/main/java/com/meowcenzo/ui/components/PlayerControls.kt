package com.meowcenzo.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.meowcenzo.ui.theme.Accent
import com.meowcenzo.ui.theme.TextMuted
import com.meowcenzo.ui.theme.TextPrimary

@Composable
fun PlayerControls(
    isPlaying: Boolean,
    shuffle: Boolean,
    repeatMode: Int,
    canSkip: Boolean,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shuffleTint by animateColorAsState(
        targetValue = if (shuffle) Accent else TextMuted,
        animationSpec = tween(220),
        label = "shuffleTint"
    )
    val repeatTint by animateColorAsState(
        targetValue = if (repeatMode != 0) Accent else TextMuted,
        animationSpec = tween(220),
        label = "repeatTint"
    )

    val playInteraction = remember { MutableInteractionSource() }
    val playPressed by playInteraction.collectIsPressedAsState()
    val playScale by animateFloatAsState(
        targetValue = if (playPressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "playScale"
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onToggleShuffle) {
            Icon(
                imageVector = Icons.Outlined.Shuffle,
                contentDescription = "SHUFFLE",
                tint = shuffleTint,
                modifier = Modifier.size(24.dp)
            )
        }

        IconButton(
            onClick = onPrev,
            enabled = canSkip,
            modifier = Modifier.size(52.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.SkipPrevious,
                contentDescription = "PREVIOUS",
                tint = if (canSkip) TextPrimary else TextMuted,
                modifier = Modifier.size(32.dp)
            )
        }

        IconButton(
            onClick = onPlayPause,
            interactionSource = playInteraction,
            modifier = Modifier
                .size(68.dp)
                .graphicsLayer {
                    scaleX = playScale
                    scaleY = playScale
                }
                .clip(androidx.compose.ui.graphics.RectangleShape)
                .background(Accent)
        ) {
            Box(contentAlignment = Alignment.Center) {
                AnimatedContent(
                    targetState = isPlaying,
                    transitionSpec = {
                        (fadeIn(tween(180)) + scaleIn(initialScale = 0.7f)) togetherWith
                                (fadeOut(tween(120)) + scaleOut(targetScale = 0.7f))
                    },
                    label = "playPauseMorph"
                ) { playing ->
                    Icon(
                        imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = "PLAY_PAUSE",
                        tint = com.meowcenzo.ui.theme.OnAccent,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
        }

        IconButton(
            onClick = onNext,
            enabled = canSkip,
            modifier = Modifier.size(52.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.SkipNext,
                contentDescription = "NEXT",
                tint = if (canSkip) TextPrimary else TextMuted,
                modifier = Modifier.size(32.dp)
            )
        }

        IconButton(onClick = onCycleRepeat) {
            Icon(
                imageVector = if (repeatMode == 2) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat,
                contentDescription = "REPEAT",
                tint = repeatTint,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}