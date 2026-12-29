package com.soundbridge.music.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.soundbridge.music.data.TrackEntity
import com.soundbridge.music.importer.AmazonMusicWebViewDialog
import com.soundbridge.music.importer.MusicSource
import com.soundbridge.music.player.PlaybackMode
import com.soundbridge.music.ui.screens.DotMatrixArtwork
import com.soundbridge.music.ui.screens.ImportScreen
import com.soundbridge.music.ui.screens.LibraryScreen
import com.soundbridge.music.ui.screens.ManualMatchDialog
import com.soundbridge.music.ui.screens.MiniPlayerBar
import com.soundbridge.music.ui.screens.PlaylistsScreen
import com.soundbridge.music.ui.screens.SourceBadge
import com.soundbridge.music.ui.screens.formatDuration
import com.soundbridge.music.ui.theme.NothingBlack
import com.soundbridge.music.ui.theme.NothingBorder
import com.soundbridge.music.ui.theme.NothingMuted
import com.soundbridge.music.ui.theme.NothingRed
import com.soundbridge.music.ui.theme.NothingSurface
import com.soundbridge.music.ui.theme.NothingWhite
import com.soundbridge.music.ui.theme.dotGridBackground

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundBridgeApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val playerState by viewModel.playerState.collectAsState()
    val requestedTab by viewModel.requestedTab.collectAsState()
    val webViewTarget by viewModel.webViewTarget.collectAsState()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var matchDialogTrack by remember { mutableStateOf<TrackEntity?>(null) }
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
        containerColor = NothingBlack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NothingBlack)
                    .navigationBarsPadding()
            ) {
                MiniPlayerBar(
                    playerState = playerState,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onOpenNowPlaying = { showNowPlaying = true }
                )
                Surface(
                    color = NothingSurface,
                    border = BorderStroke(1.dp, NothingBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val navItems = listOf(0 to "LIB", 1 to "IMP", 2 to "LISTS")
                        navItems.forEach { (index, label) ->
                            val selected = selectedTab == index
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) NothingWhite else Color.Transparent)
                                    .border(
                                        1.dp,
                                        if (selected) NothingWhite else NothingBorder,
                                        RoundedCornerShape(999.dp)
                                    )
                                    .clickable { selectedTab = index }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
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
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .dotGridBackground()
                .padding(padding)
        ) {
            when (selectedTab) {
                0 -> LibraryScreen(
                    uiState = uiState,
                    currentTrackId = playerState.currentTrack?.id,
                    onSearchChange = viewModel::setSearchQuery,
                    onSelectSource = viewModel::setSourceFilter,
                    onPlayTrack = { track ->
                        viewModel.playTrack(track)
                        if (!track.isPlayableInApp) showNowPlaying = true
                    },
                    onOpenSource = { track ->
                        viewModel.playTrack(track)
                        showNowPlaying = true
                    },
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
                    onAddDirectStream = { url, title, artist ->
                        viewModel.addDirectStream(url, title, artist, playNow = true)
                    },
                    onSyncSelfHosted = viewModel::syncSelfHostedServer,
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
                    onFetchTracksFromUrl = { playlist ->
                        val url = playlist.sourceUrl ?: "https://music.amazon.in/"
                        viewModel.openAmazonWebView(url, playlist.name)
                    },
                    onManualMatchTrack = viewModel::manualMatchTrack,
                    onUnlinkTrack = viewModel::unlinkLocalMatch,
                    onDeletePlaylist = viewModel::deletePlaylist
                )
            }
        }
    }

    webViewTarget?.let { target ->
        AmazonMusicWebViewDialog(
            initialUrl = target.url,
            customPlaylistName = target.customName,
            onDismiss = viewModel::dismissAmazonWebView,
            onImportPlaylist = viewModel::importExtractedPlaylist
        )
    }

    if (showNowPlaying && playerState.currentTrack != null) {
        val track = playerState.currentTrack!!
        var isDraggingSlider by remember(track.id) { mutableStateOf(false) }
        var sliderPosition by remember(track.id) { mutableFloatStateOf(playerState.positionMs.toFloat()) }
        val displayedPositionMs = if (isDraggingSlider) sliderPosition.toLong() else playerState.positionMs

        ModalBottomSheet(
            onDismissRequest = { showNowPlaying = false },
            containerColor = NothingBlack
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .dotGridBackground()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SourceBadge(source = track.source)
                Spacer(Modifier.height(18.dp))

                DotMatrixArtwork(
                    track = track,
                    isPlaying = track.isPlayableInApp && playerState.isPlaying
                )

                Spacer(Modifier.height(20.dp))
                Text(
                    text = track.title.uppercase(),
                    style = MaterialTheme.typography.headlineSmall,
                    color = NothingWhite,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${track.artist.uppercase()} // ${
                        when {
                            track.isPlayableLocally -> "LOCAL MATCH"
                            track.isDirectStream -> "DIRECT STREAM"
                            else -> "NO LOCAL FILE"
                        }
                    }",
                    style = MaterialTheme.typography.labelSmall,
                    color = NothingMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (playerState.durationMs > 0 && track.isPlayableInApp) {
                    Spacer(Modifier.height(16.dp))
                    Slider(
                        value = displayedPositionMs.toFloat().coerceIn(0f, playerState.durationMs.toFloat()),
                        onValueChange = {
                            isDraggingSlider = true
                            sliderPosition = it
                        },
                        onValueChangeFinished = {
                            isDraggingSlider = false
                            viewModel.seekTo(sliderPosition.toLong())
                        },
                        valueRange = 0f..playerState.durationMs.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = NothingRed,
                            activeTrackColor = NothingRed,
                            inactiveTrackColor = NothingBorder
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatDuration(displayedPositionMs), style = MaterialTheme.typography.labelSmall, color = NothingMuted)
                        Text(formatDuration(playerState.durationMs), style = MaterialTheme.typography.labelSmall, color = NothingMuted)
                    }
                }

                Spacer(Modifier.height(20.dp))
                if (track.isPlayableInApp) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(NothingSurface)
                                .border(1.dp, NothingBorder, CircleShape)
                                .clickable(onClick = viewModel::skipPrevious),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = NothingWhite)
                        }
                        Box(
                            modifier = Modifier
                                .size(66.dp)
                                .clip(CircleShape)
                                .background(NothingWhite)
                                .clickable(onClick = viewModel::togglePlayPause),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = Color.Black,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(NothingSurface)
                                .border(1.dp, NothingBorder, CircleShape)
                                .clickable(onClick = viewModel::skipNext),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = NothingWhite)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                } else {
                    Button(
                        onClick = { matchDialogTrack = track },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Link, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "MATCH LOCAL FILE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }

                if (track.source != MusicSource.LOCAL && track.source != MusicSource.STREAM) {
                    OutlinedButton(
                        onClick = { viewModel.openInSourceApp(track) },
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, NothingBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = NothingWhite)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "OPEN IN ${track.source.shortLabel.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NothingWhite
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    matchDialogTrack?.let { target ->
        ManualMatchDialog(
            targetTrack = target,
            localTracks = uiState.localTracks,
            onDismiss = { matchDialogTrack = null },
            onSelectLocal = { local ->
                val uri = local.localContentUri
                if (!uri.isNullOrBlank()) {
                    viewModel.manualMatchTrack(target.id, uri)
                }
                matchDialogTrack = null
                showNowPlaying = false
            }
        )
    }
}
