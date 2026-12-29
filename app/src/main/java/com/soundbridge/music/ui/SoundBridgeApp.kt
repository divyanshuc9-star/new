package com.soundbridge.music.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.soundbridge.music.importer.MusicSource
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
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val playerState by viewModel.playerState.collectAsState()
    val requestedTab by viewModel.requestedTab.collectAsState()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var requestedNotifPermission by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Playback works without notifications; controls appear if granted. */ }

    LaunchedEffect(playerState.isPlaying) {
        if (playerState.isPlaying &&
            !requestedNotifPermission &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            requestedNotifPermission = true
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(requestedTab) {
        val tab = requestedTab
        if (tab != null) {
            selectedTab = tab
            viewModel.consumeRequestedTab()
        }
    }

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
                    importStatus = uiState.importStatus,
                    onDismissStatus = viewModel::clearImportStatus,
                    onImportFile = viewModel::importFile,
                    onImportUrl = viewModel::importUrl,
                    onImportRawText = viewModel::importFromRawText,
                    onScanLocalAudio = viewModel::scanLocalAudio,
                    onRematchLocal = viewModel::rematchLocalFiles,
                    onLoadSamples = viewModel::loadSampleImports,
                    onOpenPlaylists = { selectedTab = 2 },
                    onPermissionDenied = viewModel::notify
                )
                2 -> PlaylistsScreen(
                    playlists = uiState.playlists,
                    localTracks = uiState.localTracks,
                    currentTrackId = playerState.currentTrack?.id,
                    onPlayPlaylist = viewModel::playPlaylist,
                    onPlayTrackInPlaylist = viewModel::playTrackInPlaylist,
                    onOpenSource = viewModel::openInSourceApp,
                    onOpenPlaylistUrl = viewModel::openPlaylistInSourceApp,
                    onManualMatchTrack = viewModel::manualMatchTrack,
                    onUnlinkTrack = viewModel::unlinkLocalMatch,
                    onDeletePlaylist = viewModel::deletePlaylist
                )
            }
        }
    }

    if (showNowPlaying && playerState.currentTrack != null) {
        val track = playerState.currentTrack!!
        var isDraggingSlider by remember(track.id) { mutableStateOf(false) }
        var sliderPosition by remember(track.id) { mutableFloatStateOf(playerState.positionMs.toFloat()) }
        val displayedPositionMs = if (isDraggingSlider) sliderPosition.toLong() else playerState.positionMs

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
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!playerState.statusBanner.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = playerState.statusBanner.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (playerState.durationMs > 0 && track.isPlayableLocally) {
                    Spacer(Modifier.height(16.dp))
                    val safeDuration = playerState.durationMs.toFloat().coerceAtLeast(1f)
                    Slider(
                        value = displayedPositionMs.toFloat().coerceIn(0f, safeDuration),
                        onValueChange = { value ->
                            isDraggingSlider = true
                            sliderPosition = value
                        },
                        onValueChangeFinished = {
                            isDraggingSlider = false
                            viewModel.seekTo(sliderPosition.toLong())
                        },
                        valueRange = 0f..safeDuration
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatDuration(displayedPositionMs), style = MaterialTheme.typography.labelSmall)
                        Text(formatDuration(playerState.durationMs), style = MaterialTheme.typography.labelSmall)
                    }
                }

                if (track.isPlayableLocally && playerState.queue.size > 1) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Queue ${playerState.currentIndex + 1} of ${playerState.queue.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(16.dp))
                if (track.isPlayableLocally) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = viewModel::skipPrevious,
                            enabled = playerState.hasPrevious || playerState.positionMs > 3_000L
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = "Previous track",
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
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
                        Spacer(Modifier.width(12.dp))
                        IconButton(
                            onClick = viewModel::skipNext,
                            enabled = playerState.hasNext
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Next track",
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                }

                if (track.source != MusicSource.LOCAL && track.source != MusicSource.UNKNOWN) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { viewModel.openInSourceApp(track) },
                        modifier = Modifier.fillMaxWidth()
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
