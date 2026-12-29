package com.soundbridge.music.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import com.soundbridge.music.ui.theme.accentColor

@Composable
fun PlaylistsScreen(
    playlists: List<PlaylistWithTracks>,
    localTracks: List<TrackEntity>,
    currentTrackId: Long?,
    onPlayPlaylist: (PlaylistWithTracks) -> Unit,
    onPlayTrackInPlaylist: (PlaylistWithTracks, TrackEntity) -> Unit,
    onOpenSource: (TrackEntity) -> Unit,
    onOpenPlaylistUrl: (PlaylistEntity) -> Unit,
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
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Playlists",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "${playlists.size} unified playlists with local queue playback",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (playlists.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.QueueMusic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text("No imported playlists yet", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Use the Import tab to add playlists from Amazon Music or Spotify.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 120.dp),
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
            title = { Text("Delete playlist?") },
            text = {
                Text("Remove \"${playlist.name}\" from SoundBridge? Your local audio files will not be deleted.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePlaylist(playlist.id)
                        pendingDeletePlaylist = null
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePlaylist = null }) {
                    Text("Cancel")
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
    onRequestManualMatch: (TrackEntity) -> Unit,
    onUnlinkTrack: (Long) -> Unit,
    onRequestDelete: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val orderedTracks = remember(item) { item.orderedTracks }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
                            text = item.playlist.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        SourceBadge(source = item.playlist.source)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${orderedTracks.size} tracks • ${item.localMatchedCount} matched locally",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(onClick = onRequestDelete) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "Delete playlist",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = "Toggle tracks"
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { item.matchRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp),
                color = item.playlist.source.accentColor(),
                trackColor = MaterialTheme.colorScheme.outline
            )

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPlayPlaylist,
                    enabled = item.localMatchedCount > 0,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (item.localMatchedCount > 0) "Play Local (${item.localMatchedCount})"
                        else "No Local Matches",
                        maxLines = 1
                    )
                }

                if (!item.playlist.sourceUrl.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = onOpenPlaylistUrl,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Open in ${item.playlist.source.shortLabel}", maxLines = 1)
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
                            text = "No tracks saved yet. Export this playlist as CSV/M3U/JSON or paste the tracklist in the Import tab.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        track.source != MusicSource.LOCAL -> {
                                            IconButton(onClick = { onUnlinkTrack(track.id) }) {
                                                Icon(
                                                    imageVector = Icons.Rounded.LinkOff,
                                                    contentDescription = "Unlink local file",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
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
        title = {
            Column {
                Text("Match Local File", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${targetTrack.title} • ${targetTrack.artist}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (localTracks.isEmpty()) {
                    Text(
                        text = "No local audio files scanned yet. Go to Import → Scan Device first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search local songs...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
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
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectLocal(local) }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = local.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append(local.artist)
                                            if (local.durationMs > 0) {
                                                append(" • ")
                                                append(formatDuration(local.durationMs))
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                Text("Close")
            }
        }
    )
}
