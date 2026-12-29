package com.soundbridge.music.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.soundbridge.music.data.TrackEntity
import com.soundbridge.music.importer.MusicSource
import com.soundbridge.music.importer.PlaylistUrlParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class PlaybackMode {
    LOCAL_MEDIA3,
    EXTERNAL_HANDOFF,
    UNMATCHED_LOCAL
}

data class PlayerUiState(
    val currentTrack: TrackEntity? = null,
    val queue: List<TrackEntity> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val playbackMode: PlaybackMode = PlaybackMode.LOCAL_MEDIA3,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val statusBanner: String? = null
) {
    val hasNext: Boolean get() = currentIndex in 0 until (queue.size - 1)
    val hasPrevious: Boolean get() = currentIndex > 0
}

/**
 * Coordinates hybrid playback:
 * - Local/matched tracks play continuously inside Media3/ExoPlayer as a queue.
 * - Streaming-only tracks (Amazon Music, Spotify, Apple Music, YouTube Music) open in their
 *   native app with a safe regional HTTPS search/deep-link fallback.
 */
class HybridPlaybackController(private val context: Context) {

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var positionJob: Job? = null

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingQueue: Pair<List<TrackEntity>, Int>? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                startPositionTicker()
            } else {
                stopPositionTicker()
                syncPositionFromController()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncPositionFromController()
            if (playbackState == Player.STATE_ENDED) {
                stopPositionTicker()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val controller = mediaController ?: return
            val index = controller.currentMediaItemIndex
            _state.update { current ->
                val nextTrack = current.queue.getOrNull(index) ?: current.currentTrack
                current.copy(
                    currentTrack = nextTrack,
                    currentIndex = if (nextTrack != null && index in current.queue.indices) index else current.currentIndex,
                    positionMs = 0L,
                    durationMs = controller.duration.takeIf { d -> d > 0 } ?: nextTrack?.durationMs ?: 0L,
                    statusBanner = null
                )
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            stopPositionTicker()
            val detail = error.localizedMessage?.takeIf { it.isNotBlank() }
            val message = if (detail != null) {
                "Could not play local file: $detail"
            } else {
                "Local file is missing, moved, or unsupported."
            }
            _state.update {
                it.copy(
                    isPlaying = false,
                    statusBanner = message
                )
            }
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(context, sessionToken).buildAsync().also { future ->
            future.addListener(
                {
                    runCatching {
                        val controller = future.get()
                        mediaController = controller
                        controller.addListener(playerListener)
                        pendingQueue?.let { (tracks, startIndex) ->
                            pendingQueue = null
                            applyQueueToController(controller, tracks, startIndex)
                        }
                    }
                },
                MoreExecutors.directExecutor()
            )
        }
    }

    fun playTrack(track: TrackEntity) {
        if (track.isPlayableLocally && !track.localContentUri.isNullOrBlank()) {
            playQueue(listOf(track), startIndex = 0)
        } else {
            // Stay inside SoundBridge — never auto-redirect to Amazon Music / Spotify.
            // User can match a local file in-app or explicitly tap "OPEN IN ..." if desired.
            mediaController?.pause()
            stopPositionTicker()
            _state.value = PlayerUiState(
                currentTrack = track,
                queue = _state.value.queue,
                currentIndex = _state.value.currentIndex,
                isPlaying = false,
                playbackMode = PlaybackMode.UNMATCHED_LOCAL,
                positionMs = 0L,
                durationMs = track.durationMs,
                statusBanner = "NO LOCAL FILE MATCHED // TAP TO MATCH"
            )
        }
    }

    fun playQueue(tracks: List<TrackEntity>, startIndex: Int = 0) {
        val playable = tracks.filter { it.isPlayableLocally && !it.localContentUri.isNullOrBlank() }
        if (playable.isEmpty()) {
            _state.update {
                it.copy(statusBanner = "No locally matched tracks in this playlist yet.")
            }
            return
        }

        val safeIndex = startIndex.coerceIn(0, playable.lastIndex)
        val initialTrack = playable[safeIndex]

        _state.value = PlayerUiState(
            currentTrack = initialTrack,
            queue = playable,
            currentIndex = safeIndex,
            isPlaying = mediaController != null,
            playbackMode = PlaybackMode.LOCAL_MEDIA3,
            positionMs = 0L,
            durationMs = initialTrack.durationMs,
            statusBanner = null
        )

        val controller = mediaController
        if (controller != null) {
            applyQueueToController(controller, playable, safeIndex)
        } else {
            pendingQueue = playable to safeIndex
            connect()
        }
    }

    private fun applyQueueToController(
        controller: MediaController,
        playable: List<TrackEntity>,
        startIndex: Int
    ) {
        val mediaItems = playable.map { track ->
            MediaItem.Builder()
                .setMediaId(track.id.toString())
                .setUri(Uri.parse(track.localContentUri.orEmpty()))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setAlbumTitle(track.album)
                        .build()
                )
                .build()
        }
        controller.setMediaItems(mediaItems, startIndex.coerceIn(0, mediaItems.lastIndex), 0L)
        controller.prepare()
        controller.play()
    }

    fun skipNext() {
        val controller = mediaController ?: return
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        }
    }

    fun skipPrevious() {
        val controller = mediaController ?: return
        if (controller.currentPosition > 3_000L) {
            controller.seekTo(0L)
            _state.update { it.copy(positionMs = 0L) }
        } else if (controller.hasPreviousMediaItem()) {
            controller.seekToPreviousMediaItem()
        } else {
            controller.seekTo(0L)
            _state.update { it.copy(positionMs = 0L) }
        }
    }

    fun openInSourceApp(track: TrackEntity, preferredHost: String? = null) {
        if (track.source == MusicSource.LOCAL) {
            _state.update { it.copy(statusBanner = "This track is already stored locally on your device.") }
            return
        }
        if (track.source == MusicSource.UNKNOWN) {
            val rawUri = track.sourceUri
            if (!rawUri.isNullOrBlank() && (rawUri.startsWith("http://") || rawUri.startsWith("https://"))) {
                openUrl(rawUri, MusicSource.UNKNOWN, track)
            } else {
                _state.update {
                    it.copy(statusBanner = "No streaming app linked. Match a local audio file to play offline.")
                }
            }
            return
        }

        val targetSource = track.source
        val amazonHost = if (targetSource == MusicSource.AMAZON_MUSIC) {
            preferredHost ?: PlaylistUrlParser.extractAmazonHost(track.sourceUri)
        } else {
            null
        }
        val handoffUrl = PlaylistUrlParser.buildPlaybackHandoffUrl(
            title = track.title,
            artist = track.artist,
            source = targetSource,
            sourceUri = track.sourceUri,
            preferredHost = amazonHost
        )
        openUrl(handoffUrl, targetSource, track)
    }

    fun openUrl(url: String, source: MusicSource, track: TrackEntity? = null) {
        val launched = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                source.androidPackage?.let { setPackage(it) }
            }
            context.startActivity(intent)
        }.isSuccess || runCatching {
            val fallback = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }.isSuccess

        val banner = if (launched) {
            "Opened in ${source.displayName}"
        } else {
            "Install ${source.displayName} or match a local audio file"
        }

        if (track != null) {
            _state.value = PlayerUiState(
                currentTrack = track,
                queue = _state.value.queue,
                currentIndex = _state.value.currentIndex,
                isPlaying = false,
                playbackMode = PlaybackMode.EXTERNAL_HANDOFF,
                durationMs = track.durationMs,
                statusBanner = banner
            )
        } else {
            _state.update { it.copy(statusBanner = banner) }
        }
    }

    fun togglePlayPause() {
        val controller = mediaController
        val current = _state.value
        if (current.playbackMode == PlaybackMode.LOCAL_MEDIA3 && controller != null) {
            if (controller.isPlaying) controller.pause() else controller.play()
        } else if (current.currentTrack?.isPlayableLocally == true) {
            current.currentTrack?.let { playQueue(listOf(it), startIndex = 0) }
        } else {
            _state.update {
                it.copy(statusBanner = "NO LOCAL FILE MATCHED // TAP TO MATCH")
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val safePos = positionMs.coerceAtLeast(0L)
        mediaController?.seekTo(safePos)
        _state.update { it.copy(positionMs = safePos) }
    }

    fun clearBanner() {
        _state.update { it.copy(statusBanner = null) }
    }

    private fun startPositionTicker() {
        if (positionJob?.isActive == true) return
        positionJob = controllerScope.launch {
            while (isActive) {
                syncPositionFromController()
                delay(500L)
            }
        }
    }

    private fun stopPositionTicker() {
        positionJob?.cancel()
        positionJob = null
    }

    private fun syncPositionFromController() {
        val controller = mediaController ?: return
        _state.update {
            it.copy(
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                durationMs = controller.duration.takeIf { d -> d > 0 } ?: it.durationMs
            )
        }
    }

    fun release() {
        stopPositionTicker()
        controllerScope.cancel()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }
}
