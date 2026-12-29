package com.soundbridge.music.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.soundbridge.music.data.PlaylistEntity
import com.soundbridge.music.data.PlaylistWithTracks
import com.soundbridge.music.data.TrackEntity
import com.soundbridge.music.importer.MusicSource
import com.soundbridge.music.ui.theme.NothingBorder
import com.soundbridge.music.ui.theme.NothingElevated
import com.soundbridge.music.ui.theme.NothingMuted
import com.soundbridge.music.ui.theme.NothingRed
import com.soundbridge.music.ui.theme.NothingSurface
import com.soundbridge.music.ui.theme.NothingWhite

@Composable
fun PlaylistsScreen(
    playlists: List<PlaylistWithTracks>,
    localTracks: List<TrackEntity>,
    currentTrackId: Long?,
    onPlayPlaylist: (PlaylistWithTracks) -> Unit,
    onPlayTrackInPlaylist: (PlaylistWithTracks, TrackEntity) -> Unit,
    onOpenSource: (TrackEntity) -> Unit,
    onOpenPlaylistUrl: (PlaylistEntity) -> Unit,
    onFetchTracksFromUrl: (PlaylistEntity) -> Unit,
    onManualMatchTrack: (Long, String) -> Unit,
    onUnlinkTrack: (Long) -> Unit,
    onDeletePlaylist: (Long) -> Unit
) {
    var pendingDeletePlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }
    var trackToMatch by remember { mutableStateOf<TrackEntity?>(null) }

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
                    text = "QUEUED // LISTS",
                    style = MaterialTheme.typography.labelSmall,
                    color = NothingMuted
                )
                Text(
                    text = "PLAYLISTS",
                    style = MaterialTheme.typography.headlineSmall,
                    color = NothingWhite
                )
            }
            Text(
                text = "%02d LISTS".format(playlists.size),
                style = MaterialTheme.typography.labelSmall,
                color = NothingMuted
            )
        }
        Spacer(modifier = Modifier.height(14.dp))

        if (playlists.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                LedDot(color = NothingRed, size = 12.dp)
                Spacer(modifier = Modifier.height(12.dp))
                Text("NO PLAYLISTS YET", style = MaterialTheme.typography.titleMedium, color = NothingWhite)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "USE IMP TAB TO ADD AMAZON MUSIC OR SPOTIFY LISTS.",
                    style = MaterialTheme.typography.labelSmall,
                    color = NothingMuted
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 140.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(playlists, key = { it.playlist.id }) { item ->
                    PlaylistCard(
                        item = item,
                        currentTrackId = currentTrackId,
                        onPlayPlaylist = { onPlayPlaylist(item) },
                        onPlayTrack = { track -> onPlayTrackInPlaylist(item, track) },
                        onOpenSource = onOpenSource,
                        onOpenPlaylistUrl = { onOpenPlaylistUrl(item.playlist) },
                        onFetchTracksFromUrl = { onFetchTracksFromUrl(item.playlist) },
                        onRequestManualMatch = { track -> trackToMatch = track },
                        onUnlinkTrack = onUnlinkTrack,
                        onRequestDelete = { pendingDeletePlaylist = item.playlist }
                    )
                }
            }
        }
    }

    pendingDeletePlaylist?.let { playlist ->
        AlertDialog(
            onDismissRequest = { pendingDeletePlaylist = null },
            containerColor = NothingSurface,
            title = { Text("DELETE PLAYLIST?", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    "Remove \"${playlist.name}\" from SoundBridge? Local audio files will not be deleted.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NothingMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePlaylist(playlist.id)
                        pendingDeletePlaylist = null
                    },
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text("DELETE", style = MaterialTheme.typography.labelSmall)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePlaylist = null }) {
                    Text("CANCEL", style = MaterialTheme.typography.labelSmall, color = NothingMuted)
                }
            }
        )
    }

    trackToMatch?.let { target ->
        ManualMatchDialog(
            targetTrack = target,
            localTracks = localTracks,
            onDismiss = { trackToMatch = null },
            onSelectLocal = { local ->
                val uri = local.localContentUri
                if (!uri.isNullOrBlank()) {
                    onManualMatchTrack(target.id, uri)
                }
                trackToMatch = null
            }
        )
    }
}

@Composable
private fun PlaylistCard(
    item: PlaylistWithTracks,
    currentTrackId: Long?,
    onPlayPlaylist: () -> Unit,
    onPlayTrack: (TrackEntity) -> Unit,
    onOpenSource: (TrackEntity) -> Unit,
    onOpenPlaylistUrl: () -> Unit,
    onFetchTracksFromUrl: () -> Unit,
    onRequestManualMatch: (TrackEntity) -> Unit,
    onUnlinkTrack: (Long) -> Unit,
    onRequestDelete: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val orderedTracks = remember(item) { item.orderedTracks }
    val percent = (item.matchRatio * 100).toInt().coerceIn(0, 100)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = NothingSurface,
        border = BorderStroke(1.dp, NothingBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = item.playlist.name.uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            color = NothingWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        SourceBadge(source = item.playlist.source)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${orderedTracks.size} TRACKS // ${item.localMatchedCount} LOCAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = NothingMuted
                    )
                }

                IconButton(onClick = onRequestDelete) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "Delete playlist",
                        tint = NothingMuted
                    )
                }
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = "Toggle tracks",
                        tint = NothingWhite
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DotMatrixProgressBar(ratio = item.matchRatio)
                Text(
                    text = "$percent%",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = NothingWhite
                )
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (orderedTracks.isEmpty() && item.playlist.source == MusicSource.AMAZON_MUSIC && !item.playlist.sourceUrl.isNullOrBlank()) {
                    Button(
                        onClick = onFetchTracksFromUrl,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            "FETCH TRACKS",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                } else {
                    Button(
                        onClick = onPlayPlaylist,
                        enabled = item.localMatchedCount > 0,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (item.localMatchedCount > 0) "PLAY (${item.localMatchedCount})"
                            else "NO LOCAL",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                if (!item.playlist.sourceUrl.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = onOpenPlaylistUrl,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, NothingBorder),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = NothingWhite)
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "OPEN ${item.playlist.source.shortLabel.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NothingWhite,
                            maxLines = 1
                        )
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (orderedTracks.isEmpty()) {
                        Text(
                            text = "NO TRACKS SAVED YET. PASTE TRACKLIST OR IMPORT CSV/M3U/JSON IN IMP TAB.",
                            style = MaterialTheme.typography.labelSmall,
                            color = NothingMuted,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                    } else {
                        orderedTracks.forEach { track ->
                            TrackRow(
                                track = track,
                                isCurrent = track.id == currentTrackId,
                                onPlay = { onPlayTrack(track) },
                                onOpenSource = { onOpenSource(track) },
                                trailingAction = {
                                    when {
                                        !track.isPlayableLocally -> {
                                            IconButton(onClick = { onRequestManualMatch(track) }) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Link,
                                                    contentDescription = "Match local file",
                                                    tint = NothingRed
                                                )
                                            }
                                        }
                                        track.source != MusicSource.LOCAL -> {
                                            IconButton(onClick = { onUnlinkTrack(track.id) }) {
                                                Icon(
                                                    imageVector = Icons.Rounded.LinkOff,
                                                    contentDescription = "Unlink local file",
                                                    tint = NothingMuted
                                                )
                                            }
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManualMatchDialog(
    targetTrack: TrackEntity,
    localTracks: List<TrackEntity>,
    onDismiss: () -> Unit,
    onSelectLocal: (TrackEntity) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, localTracks) {
        if (query.isBlank()) {
            localTracks
        } else {
            localTracks.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.artist.contains(query, ignoreCase = true) ||
                    it.album.contains(query, ignoreCase = true)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NothingSurface,
        title = {
            Column {
                Text("MATCH LOCAL FILE", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${targetTrack.title.uppercase()} // ${targetTrack.artist.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = NothingMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (localTracks.isEmpty()) {
                    Text(
                        text = "NO LOCAL FILES SCANNED YET. RUN IMP // SCAN DEVICE FIRST.",
                        style = MaterialTheme.typography.labelSmall,
                        color = NothingMuted
                    )
                } else {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("SEARCH LOCAL...", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { it.id }) { local ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = NothingElevated,
                                border = BorderStroke(1.dp, NothingBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectLocal(local) }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = local.title.uppercase(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = NothingWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append(local.artist.uppercase())
                                            if (local.durationMs > 0) {
                                                append(" // ")
                                                append(formatDuration(local.durationMs))
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NothingMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CLOSE", style = MaterialTheme.typography.labelSmall, color = NothingWhite)
            }
        }
    )
}
