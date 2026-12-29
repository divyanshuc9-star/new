package com.soundbridge.music.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.soundbridge.music.data.TrackEntity
import com.soundbridge.music.importer.MusicSource
import com.soundbridge.music.player.PlayerUiState
import com.soundbridge.music.ui.theme.NothingBorder
import com.soundbridge.music.ui.theme.NothingElevated
import com.soundbridge.music.ui.theme.NothingMuted
import com.soundbridge.music.ui.theme.NothingRed
import com.soundbridge.music.ui.theme.NothingSurface
import com.soundbridge.music.ui.theme.NothingWhite

@Composable
fun LedDot(
    color: Color = NothingRed,
    size: Dp = 7.dp,
    pulsing: Boolean = false,
    modifier: Modifier = Modifier
) {
    val alphaValue = if (pulsing) {
        val transition = rememberInfiniteTransition(label = "ledPulse")
        val animated by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 750, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "ledAlpha"
        )
        animated
    } else 1f

    Box(
        modifier = modifier
            .size(size)
            .alpha(alphaValue)
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
fun SourceBadge(source: MusicSource, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(NothingElevated)
            .border(1.dp, NothingBorder, RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = source.shortLabel.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = NothingWhite,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun DotMatrixProgressBar(
    ratio: Float,
    dotCount: Int = 10,
    modifier: Modifier = Modifier
) {
    val clamped = ratio.coerceIn(0f, 1f)
    val litCount = (clamped * dotCount).toInt().coerceIn(0, dotCount)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until dotCount) {
            LedDot(
                color = if (i < litCount) NothingRed else NothingBorder,
                size = 7.dp
            )
        }
    }
}

@Composable
fun DotMatrixVinylDisc(
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "vinylSpin")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "vinylAngle"
    )

    Box(
        modifier = modifier
            .size(196.dp)
            .clip(CircleShape)
            .background(NothingSurface)
            .border(1.dp, NothingBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .size(178.dp)
                .graphicsLayer {
                    rotationZ = if (isPlaying) angle else 0f
                }
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension / 2f

            drawCircle(
                color = NothingBorder,
                radius = maxR * 0.92f,
                center = center,
                style = Stroke(
                    width = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 12f)),
                    cap = StrokeCap.Round
                )
            )
            drawCircle(
                color = NothingMuted,
                radius = maxR * 0.72f,
                center = center,
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 16f)),
                    cap = StrokeCap.Round
                )
            )
            drawCircle(
                color = NothingWhite.copy(alpha = 0.7f),
                radius = maxR * 0.52f,
                center = center,
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 14f)),
                    cap = StrokeCap.Round
                )
            )
            drawCircle(
                color = NothingBorder,
                radius = maxR * 0.34f,
                center = center,
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 9f)),
                    cap = StrokeCap.Round
                )
            )
            // Nothing Red spindle hub
            drawCircle(color = NothingRed, radius = maxR * 0.16f, center = center)
            drawCircle(color = Color.Black, radius = maxR * 0.045f, center = center)
            // Spinning LED marker dot
            drawCircle(
                color = NothingRed,
                radius = 4.dp.toPx(),
                center = Offset(center.x, center.y - maxR * 0.72f)
            )
        }
    }
}

@Composable
fun TrackRow(
    track: TrackEntity,
    isCurrent: Boolean,
    onPlay: () -> Unit,
    onOpenSource: () -> Unit,
    trailingAction: (@Composable () -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isCurrent) NothingElevated else NothingSurface,
        border = BorderStroke(1.dp, if (isCurrent) NothingWhite else NothingBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(NothingElevated)
                    .border(1.dp, NothingBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                LedDot(
                    color = when {
                        isCurrent -> NothingRed
                        track.isPlayableLocally -> NothingRed
                        else -> NothingMuted.copy(alpha = 0.55f)
                    },
                    size = 7.dp,
                    pulsing = isCurrent
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title.uppercase(),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = NothingWhite
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${track.artist.uppercase()} // ${track.source.shortLabel.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = NothingMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            trailingAction?.invoke()

            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.clickable(onClick = if (track.isPlayableLocally) onPlay else onOpenSource)
            ) {
                if (track.durationMs > 0) {
                    Text(
                        text = formatDuration(track.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = NothingWhite
                    )
                }
                Text(
                    text = if (track.isPlayableLocally) "LOCAL" else "LINK ↗",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (track.isPlayableLocally) NothingWhite else NothingMuted
                )
            }
        }
    }
}

@Composable
fun MiniPlayerBar(
    playerState: PlayerUiState,
    onTogglePlayPause: () -> Unit,
    onOpenNowPlaying: () -> Unit
) {
    val track = playerState.currentTrack ?: return

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = NothingSurface,
            border = BorderStroke(1.dp, NothingBorder),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenNowPlaying)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(NothingElevated)
                        .border(1.dp, NothingBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    LedDot(
                        color = if (playerState.isPlaying || !track.isPlayableLocally) NothingRed else NothingMuted,
                        size = 8.dp,
                        pulsing = playerState.isPlaying
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title.uppercase(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = NothingWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = (playerState.statusBanner ?: "${track.artist} // ${if (track.isPlayableLocally) "LOCAL" else "LINK"}").uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = NothingMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(NothingWhite)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            track.isPlayableLocally && playerState.isPlaying -> Icons.Rounded.Pause
                            track.isPlayableLocally -> Icons.Rounded.PlayArrow
                            else -> Icons.Rounded.OpenInNew
                        },
                        contentDescription = "Play or open track",
                        tint = Color.Black,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%02d:%02d".format(minutes, seconds)
}
