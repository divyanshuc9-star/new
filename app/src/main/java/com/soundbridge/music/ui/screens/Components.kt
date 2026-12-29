package com.soundbridge.music.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.sin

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

/**
 * Renders the track's embedded album art poster as a crisp Nothing OS halftone dot-matrix LED grid.
 * Falls back to a deterministic animated dot-matrix waveform poster when no artwork is embedded.
 */
@Composable
fun DotMatrixArtwork(
    track: TrackEntity,
    isPlaying: Boolean,
    gridSize: Int = 26,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var matrix by remember(track.id, track.localContentUri) { mutableStateOf<FloatArray?>(null) }

    LaunchedEffect(track.id, track.localContentUri) {
        val uri = track.localContentUri
        matrix = if (!uri.isNullOrBlank()) {
            loadDotMatrixPoster(context, uri, gridSize)
        } else null
    }

    val phase by rememberInfiniteTransition(label = "posterWave").animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "posterPhase"
    )

    val seed = remember(track.title, track.artist) {
        abs((track.title + "|" + track.artist).hashCode())
    }

    Box(
        modifier = modifier
            .size(220.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color.Black)
            .border(1.dp, NothingBorder, RoundedCornerShape(24.dp))
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cellW = size.width / gridSize
            val cellH = size.height / gridSize
            val maxRadius = (minOf(cellW, cellH) * 0.44f)
            val data = matrix

            if (data != null && data.size == gridSize * gridSize) {
                for (row in 0 until gridSize) {
                    for (col in 0 until gridSize) {
                        val lum = data[row * gridSize + col].coerceIn(0f, 1f)
                        val cx = col * cellW + cellW / 2f
                        val cy = row * cellH + cellH / 2f
                        if (lum < 0.08f) {
                            // Subtle unlit LED matrix pixel
                            drawCircle(
                                color = Color(0xFF141414),
                                radius = maxRadius * 0.24f,
                                center = Offset(cx, cy)
                            )
                        } else {
                            // Slight breathing shimmer on brightest pixels while playing
                            val boost = if (isPlaying && lum > 0.72f) {
                                0.92f + 0.08f * sin(phase + (row + col) * 0.25f)
                            } else 1f
                            val r = (maxRadius * (0.24f + 0.76f * lum) * boost).coerceAtLeast(1f)
                            val dotColor = if (lum > 0.90f && (row + col + seed) % 13 == 0) {
                                NothingRed
                            } else {
                                NothingWhite.copy(alpha = (0.35f + 0.65f * lum).coerceIn(0f, 1f))
                            }
                            drawCircle(color = dotColor, radius = r, center = Offset(cx, cy))
                        }
                    }
                }
            } else {
                // Fallback deterministic dot-matrix equalizer poster (never a blank black disk!)
                val animShift = if (isPlaying) phase else 0f
                for (col in 0 until gridSize) {
                    val colSeed = ((seed / (col + 3)) % 17) / 17f
                    val wave = 0.28f + 0.48f * abs(sin(animShift + col * 0.42f + colSeed * 4f))
                    val barHeight = (wave * gridSize).toInt().coerceIn(3, gridSize - 2)
                    val startRow = (gridSize - barHeight) / 2
                    val endRow = startRow + barHeight

                    for (row in 0 until gridSize) {
                        val cx = col * cellW + cellW / 2f
                        val cy = row * cellH + cellH / 2f
                        val inBar = row in startRow until endRow
                        if (!inBar) {
                            drawCircle(
                                color = Color(0xFF161616),
                                radius = maxRadius * 0.22f,
                                center = Offset(cx, cy)
                            )
                        } else {
                            val distFromCenter = abs(row - gridSize / 2f) / (barHeight / 2f).coerceAtLeast(1f)
                            val isPeak = row == startRow || row == endRow - 1
                            drawCircle(
                                color = if (isPeak) NothingRed else NothingWhite.copy(alpha = (0.95f - distFromCenter * 0.35f).coerceIn(0.4f, 1f)),
                                radius = maxRadius * (if (isPeak) 0.85f else 0.72f),
                                center = Offset(cx, cy)
                            )
                        }
                    }
                }
            }
        }
    }
}

private suspend fun loadDotMatrixPoster(
    context: Context,
    contentUri: String,
    gridSize: Int
): FloatArray? = withContext(Dispatchers.IO) {
    runCatching {
        val uri = Uri.parse(contentUri)
        val bitmap: Bitmap? = extractEmbeddedBitmap(context, uri)
            ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching { context.contentResolver.loadThumbnail(uri, Size(128, 128), null) }.getOrNull()
            } else null

        if (bitmap == null) return@runCatching null

        // Center-crop to square so portrait/landscape posters don't stretch
        val side = minOf(bitmap.width, bitmap.height)
        val offsetX = (bitmap.width - side) / 2
        val offsetY = (bitmap.height - side) / 2
        val square = if (bitmap.width == bitmap.height) {
            bitmap
        } else {
            Bitmap.createBitmap(bitmap, offsetX, offsetY, side, side)
        }
        val scaled = Bitmap.createScaledBitmap(square, gridSize, gridSize, true)

        val result = FloatArray(gridSize * gridSize)
        var minLum = 1f
        var maxLum = 0f

        for (y in 0 until gridSize) {
            for (x in 0 until gridSize) {
                val pixel = scaled.getPixel(x, y)
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                result[y * gridSize + x] = lum
                if (lum < minLum) minLum = lum
                if (lum > maxLum) maxLum = lum
            }
        }

        // Normalize contrast so dark or washed-out album covers still render crisply on OLED black
        val range = (maxLum - minLum).coerceAtLeast(0.15f)
        for (i in result.indices) {
            result[i] = ((result[i] - minLum) / range).coerceIn(0f, 1f)
        }

        if (scaled !== bitmap && scaled !== square) scaled.recycle()
        if (square !== bitmap) square.recycle()
        bitmap.recycle()

        result
    }.getOrNull()
}

private fun extractEmbeddedBitmap(context: Context, uri: Uri): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        val bytes = retriever.embeddedPicture ?: return null
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (_: Exception) {
        null
    } finally {
        runCatching { retriever.release() }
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
                        track.isPlayableInApp -> NothingRed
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
                modifier = Modifier.clickable(onClick = if (track.isPlayableInApp) onPlay else onOpenSource)
            ) {
                if (track.durationMs > 0) {
                    Text(
                        text = formatDuration(track.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = NothingWhite
                    )
                }
                Text(
                    text = when {
                        track.isPlayableLocally -> "LOCAL"
                        track.isDirectStream -> "STREAM"
                        else -> "LINK ↗"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (track.isPlayableInApp) NothingWhite else NothingMuted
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
                        color = if (playerState.isPlaying || track.isPlayableInApp) NothingRed else NothingMuted,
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
                        text = (playerState.statusBanner ?: "${track.artist} // ${
                            when {
                                track.isPlayableLocally -> "LOCAL"
                                track.isDirectStream -> "STREAM"
                                else -> "UNMATCHED"
                            }
                        }").uppercase(),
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
                            track.isPlayableInApp && playerState.isPlaying -> Icons.Rounded.Pause
                            track.isPlayableInApp -> Icons.Rounded.PlayArrow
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

/**
 * Custom Nothing OS dot-style seek bar replacing Material 3's bulky default Slider.
 * Supports both tap-to-seek and smooth horizontal drag scrubbing.
 */
@Composable
fun NothingSeekBar(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    var isDragging by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(valueRange) {
                detectTapGestures { offset ->
                    val ratio = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onValueChange(valueRange.start + ratio * span)
                    onValueChangeFinished()
                }
            }
            .pointerInput(valueRange) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        val ratio = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + ratio * span)
                    },
                    onDragEnd = {
                        isDragging = false
                        onValueChangeFinished()
                    },
                    onDragCancel = {
                        isDragging = false
                        onValueChangeFinished()
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val ratio = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + ratio * span)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
        ) {
            val cy = size.height / 2f
            val horizontalPad = 8.dp.toPx()
            val trackStart = horizontalPad
            val trackEnd = (size.width - horizontalPad).coerceAtLeast(trackStart)
            val trackWidth = trackEnd - trackStart
            val thumbX = trackStart + trackWidth * fraction

            // Inactive dotted track
            val dotSpacing = 7.dp.toPx()
            val dotRadius = 1.4.dp.toPx()
            var x = trackStart
            while (x <= trackEnd) {
                if (x > thumbX) {
                    drawCircle(
                        color = NothingBorder,
                        radius = dotRadius,
                        center = Offset(x, cy)
                    )
                }
                x += dotSpacing
            }

            // Active thin Nothing Red line
            if (thumbX > trackStart) {
                drawLine(
                    color = NothingRed,
                    start = Offset(trackStart, cy),
                    end = Offset(thumbX, cy),
                    strokeWidth = 2.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Crisp circular thumb (red dot with white ring)
            val outerR = if (isDragging) 9.dp.toPx() else 7.dp.toPx()
            val innerR = if (isDragging) 6.dp.toPx() else 4.5.dp.toPx()
            drawCircle(color = NothingWhite, radius = outerR, center = Offset(thumbX, cy))
            drawCircle(color = NothingRed, radius = innerR, center = Offset(thumbX, cy))
        }
    }
}

fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%02d:%02d".format(minutes, seconds)
}
