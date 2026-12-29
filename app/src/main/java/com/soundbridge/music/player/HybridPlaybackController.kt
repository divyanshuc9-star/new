package com.soundbridge.music.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.soundbridge.music.data.TrackEntity
import com.soundbridge.music.importer.MusicSource
import com.soundbridge.music.importer.PlaylistUrlParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class PlaybackMode {
    LOCAL_MEDIA3,
    EXTERNAL_HANDOFF
}

data class PlayerUiState(
    val currentTrack: TrackEntity? = null,
    val isPlaying: Boolean = false,
    val playbackMode: PlaybackMode = PlaybackMode.LOCAL_MEDIA3,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val statusBanner: String? = null
)

/**
 * Coordinates hybrid playback:
 * - Local/matched tracks play directly inside Media3/ExoPlayer.
 * - Streaming-only tracks (Spotify, Amazon Music, Apple Music, YouTube Music) open in their native app
 *   with a safe HTTPS search/deep-link fallback.
 */
class HybridPlaybackController(private val context: Context) {

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val controller = mediaController ?: return
            _state.update {
                it.copy(
                    positionMs = controller.currentPosition.coerceAtLeast(0L),
                    durationMs = controller.duration.takeIf { d -> d > 0 } ?: it.durationMs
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
                        mediaController = future.get().also { controller ->
                            controller.addListener(playerListener)
                        }
                    }
                },
                MoreExecutors.directExecutor()
            )
        }
    }

    fun playTrack(track: TrackEntity) {
        if (track.isPlayableLocally && !track.localContentUri.isNullOrBlank()) {
            playLocalTrack(track)
        } else {
            openInSourceApp(track)
        }
    }

    private fun playLocalTrack(track: TrackEntity) {
        val controller = mediaController
        val localUri = track.localContentUri ?: return

        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(localUri))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .build()
            )
            .build()

        _state.value = PlayerUiState(
            currentTrack = track,
            isPlaying = true,
            playbackMode = PlaybackMode.LOCAL_MEDIA3,
            durationMs = track.durationMs,
            statusBanner = "Playing locally via Media3"
        )

        if (controller != null) {
            controller.setMediaItem(mediaItem)
            controller.prepare()
            controller.play()
        }
    }

    fun openInSourceApp(track: TrackEntity) {
        val targetSource = if (track.source == MusicSource.LOCAL || track.source == MusicSource.UNKNOWN) {
            MusicSource.SPOTIFY
        } else {
            track.source
        }
        val handoffUrl = PlaylistUrlParser.buildPlaybackHandoffUrl(
            title = track.title,
            artist = track.artist,
            source = targetSource,
            sourceUri = track.sourceUri
        )

        val launched = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(handoffUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                targetSource.androidPackage?.let { setPackage(it) }
            }
            context.startActivity(intent)
        }.isSuccess || runCatching {
            val fallback = Intent(Intent.ACTION_VIEW, Uri.parse(handoffUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }.isSuccess

        _state.value = PlayerUiState(
            currentTrack = track,
            isPlaying = false,
            playbackMode = PlaybackMode.EXTERNAL_HANDOFF,
            durationMs = track.durationMs,
            statusBanner = if (launched) {
                "Opened in ${targetSource.displayName}"
            } else {
                "Install ${targetSource.displayName} or match a local audio file"
            }
        )
    }

    fun togglePlayPause() {
        val controller = mediaController
        val current = _state.value
        if (current.playbackMode == PlaybackMode.LOCAL_MEDIA3 && controller != null) {
            if (controller.isPlaying) controller.pause() else controller.play()
        } else {
            current.currentTrack?.let { openInSourceApp(it) }
        }
    }

    fun seekTo(positionMs: Long) {
        mediaController?.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun clearBanner() {
        _state.update { it.copy(statusBanner = null) }
    }

    fun release() {
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }
}
