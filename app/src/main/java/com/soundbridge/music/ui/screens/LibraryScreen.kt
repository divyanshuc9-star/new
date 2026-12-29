package com.soundbridge.music.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.soundbridge.music.data.TrackEntity
import com.soundbridge.music.importer.MusicSource
import com.soundbridge.music.ui.MainUiState
import com.soundbridge.music.ui.theme.NothingBorder
import com.soundbridge.music.ui.theme.NothingMuted
import com.soundbridge.music.ui.theme.NothingRed
import com.soundbridge.music.ui.theme.NothingSurface
import com.soundbridge.music.ui.theme.NothingWhite

@Composable
fun LibraryScreen(
    uiState: MainUiState,
    currentTrackId: Long?,
    onSearchChange: (String) -> Unit,
    onSelectSource: (MusicSource?) -> Unit,
    onPlayTrack: (TrackEntity) -> Unit,
    onOpenSource: (TrackEntity) -> Unit,
    onLoadSamples: () -> Unit,
    onNavigateToImport: () -> Unit
) {
    val totalCount = uiState.tracks.size
    val playableCount = uiState.tracks.count { it.isPlayableInApp }
    val matchRatio = if (totalCount == 0) 0f else playableCount.toFloat() / totalCount.toFloat()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column {
                Text(
                    text = "UNIFIED // AUDIO",
                    style = MaterialTheme.typography.labelSmall,
                    color = NothingMuted
                )
                Text(
                    text = "LIBRARY",
                    style = MaterialTheme.typography.headlineSmall,
                    color = NothingWhite
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "%02d".format(totalCount),
                    style = MaterialTheme.typography.titleMedium,
                    color = NothingWhite
                )
                Text(
                    text = "TRACKS",
                    style = MaterialTheme.typography.labelSmall,
                    color = NothingMuted
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchChange,
            placeholder = {
                Text(
                    "SEARCH TRACKS...",
                    style = MaterialTheme.typography.labelSmall,
                    color = NothingMuted
                )
            },
            leadingIcon = {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = null,
                    tint = NothingMuted
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(999.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = NothingWhite,
                unfocusedBorderColor = NothingBorder,
                focusedContainerColor = NothingSurface,
                unfocusedContainerColor = NothingSurface,
                focusedTextColor = NothingWhite,
                unfocusedTextColor = NothingWhite,
                cursorColor = NothingRed
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Monochrome Pill Source Filters
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val filters: List<Pair<MusicSource?, String>> = listOf(
                null to "ALL",
                MusicSource.LOCAL to "LOCAL",
                MusicSource.STREAM to "STREAM",
                MusicSource.AMAZON_MUSIC to "AMAZON",
                MusicSource.SPOTIFY to "SPOTIFY",
                MusicSource.APPLE_MUSIC to "APPLE",
                MusicSource.YOUTUBE_MUSIC to "YOUTUBE"
            )
            filters.forEach { (source, label) ->
                val selected = uiState.selectedSourceFilter == source
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) NothingWhite else Color.Transparent)
                        .border(1.dp, if (selected) NothingWhite else NothingBorder, RoundedCornerShape(999.dp))
                        .clickable { onSelectSource(source) }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) Color.Black else NothingMuted
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Nothing OS Mini Widget Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = NothingSurface,
                border = BorderStroke(1.dp, NothingBorder),
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("PLAYABLE", style = MaterialTheme.typography.labelSmall, color = NothingMuted)
                        Text(
                            "%02d/%02d".format(playableCount, totalCount),
                            style = MaterialTheme.typography.titleMedium,
                            color = NothingWhite
                        )
                    }
                    Canvas(modifier = Modifier.size(30.dp)) {
                        drawCircle(
                            color = NothingBorder,
                            style = Stroke(
                                width = 2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f))
                            )
                        )
                        drawArc(
                            color = NothingRed,
                            startAngle = -90f,
                            sweepAngle = 360f * matchRatio,
                            useCenter = false,
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = NothingSurface,
                border = BorderStroke(1.dp, NothingBorder),
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onNavigateToImport)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("ACTION", style = MaterialTheme.typography.labelSmall, color = NothingMuted)
                        Text("IMPORT ↗", style = MaterialTheme.typography.titleMedium, color = NothingWhite)
                    }
                    LedDot(color = NothingRed, size = 8.dp)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (uiState.tracks.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                LedDot(color = NothingRed, size = 12.dp, pulsing = true)
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "NO TRACKS YET",
                    style = MaterialTheme.typography.titleMedium,
                    color = NothingWhite
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "IMPORT AN AMAZON MUSIC OR SPOTIFY PLAYLIST, SCAN YOUR DEVICE AUDIO, OR LOAD SAMPLES.",
                    style = MaterialTheme.typography.labelSmall,
                    color = NothingMuted,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onLoadSamples,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text("LOAD SAMPLES", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onNavigateToImport,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, NothingBorder)
                    ) {
                        Text("IMPORT", style = MaterialTheme.typography.labelSmall, color = NothingWhite)
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 140.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(uiState.tracks, key = { it.id }) { track ->
                    TrackRow(
                        track = track,
                        isCurrent = track.id == currentTrackId,
                        onPlay = { onPlayTrack(track) },
                        onOpenSource = { onOpenSource(track) }
                    )
                }
            }
        }
    }
}
