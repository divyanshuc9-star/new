package com.soundbridge.music.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.soundbridge.music.ui.screens.ImportScreen
import com.soundbridge.music.ui.screens.LibraryScreen
import com.soundbridge.music.ui.screens.MiniPlayerBar
import com.soundbridge.music.ui.screens.PlaylistsScreen
import com.soundbridge.music.ui.screens.SourceBadge
import com.soundbridge.music.ui.screens.formatDuration
import com.soundbridge.music.ui.theme.accentColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundBridgeApp(viewModel: MainViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    val playerState by viewModel.playerState.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    var showNowPlaying by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.feedbackMessage) {
        val msg = uiState.feedbackMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Column {
                MiniPlayerBar(
                    playerState = playerState,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onOpenNowPlaying = { showNowPlaying = true }
                )
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Rounded.LibraryMusic, contentDescription = "Library") },
                        label = { Text("Library") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Rounded.UploadFile, contentDescription = "Import") },
                        label = { Text("Import") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Rounded.QueueMusic, contentDescription = "Playlists") },
                        label = { Text("Playlists") }
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (selectedTab) {
                0 -> LibraryScreen(
                    uiState = uiState,
                    currentTrackId = playerState.currentTrack?.id,
                    onSearchChange = viewModel::setSearchQuery,
                    onSelectSource = viewModel::setSourceFilter,
                    onPlayTrack = viewModel::playTrack,
                    onOpenSource = viewModel::openInSourceApp,
                    onLoadSamples = viewModel::loadSampleImports,
                    onNavigateToImport = { selectedTab = 1 }
                )
                1 -> ImportScreen(
                    isBusy = uiState.isBusy,
                    onImportFile = viewModel::importFile,
                    onImportUrl = viewModel::importUrl,
                    onScanLocalAudio = viewModel::scanLocalAudio,
                    onRematchLocal = viewModel::rematchLocalFiles,
                    onLoadSamples = viewModel::loadSampleImports
                )
                2 -> PlaylistsScreen(
                    playlists = uiState.playlists,
                    currentTrackId = playerState.currentTrack?.id,
                    onPlayTrack = viewModel::playTrack,
                    onOpenSource = viewModel::openInSourceApp,
                    onDeletePlaylist = viewModel::deletePlaylist
                )
            }
        }
    }

    if (showNowPlaying && playerState.currentTrack != null) {
        val track = playerState.currentTrack!!
        ModalBottomSheet(
            onDismissRequest = { showNowPlaying = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(200.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    track.source.accentColor().copy(alpha = 0.7f),
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(84.dp)
                    )
                }

                Spacer(Modifier.height(20.dp))
                SourceBadge(source = track.source)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (playerState.durationMs > 0 && track.isPlayableLocally) {
                    Spacer(Modifier.height(16.dp))
                    Slider(
                        value = playerState.positionMs.toFloat(),
                        onValueChange = { viewModel.seekTo(it.toLong()) },
                        valueRange = 0f..playerState.durationMs.toFloat()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatDuration(playerState.positionMs), style = MaterialTheme.typography.labelSmall)
                        Text(formatDuration(playerState.durationMs), style = MaterialTheme.typography.labelSmall)
                    }
                }

                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (track.isPlayableLocally) {
                        Button(
                            onClick = viewModel::togglePlayPause,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(if (playerState.isPlaying) "Pause" else "Play Local")
                        }
                    }
                    OutlinedButton(
                        onClick = { viewModel.openInSourceApp(track) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Open in ${track.source.shortLabel}")
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
