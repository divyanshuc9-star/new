package com.soundbridge.music.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.soundbridge.music.data.LibraryRepository
import com.soundbridge.music.data.PlaylistWithTracks
import com.soundbridge.music.data.TrackEntity
import com.soundbridge.music.importer.MusicSource
import com.soundbridge.music.player.HybridPlaybackController
import com.soundbridge.music.player.PlayerUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainUiState(
    val tracks: List<TrackEntity> = emptyList(),
    val playlists: List<PlaylistWithTracks> = emptyList(),
    val selectedSourceFilter: MusicSource? = null,
    val searchQuery: String = "",
    val isBusy: Boolean = false,
    val feedbackMessage: String? = null
)

class MainViewModel(
    private val repository: LibraryRepository,
    private val playbackController: HybridPlaybackController
) : ViewModel() {

    private val _selectedSource = MutableStateFlow<MusicSource?>(null)
    private val _searchQuery = MutableStateFlow("")
    private val _isBusy = MutableStateFlow(false)
    private val _feedback = MutableStateFlow<String?>(null)

    val playerState: StateFlow<PlayerUiState> = playbackController.state

    val uiState: StateFlow<MainUiState> = combine(
        repository.observeAllTracks(),
        repository.observePlaylists(),
        _selectedSource,
        _searchQuery,
        combine(_isBusy, _feedback) { busy, msg -> busy to msg }
    ) { tracks, playlists, sourceFilter, query, (busy, feedback) ->
        val filtered = tracks.filter { track ->
            val matchesSource = sourceFilter == null || track.source == sourceFilter
            val matchesQuery = query.isBlank() ||
                track.title.contains(query, ignoreCase = true) ||
                track.artist.contains(query, ignoreCase = true) ||
                track.album.contains(query, ignoreCase = true)
            matchesSource && matchesQuery
        }

        MainUiState(
            tracks = filtered,
            playlists = playlists,
            selectedSourceFilter = sourceFilter,
            searchQuery = query,
            isBusy = busy,
            feedbackMessage = feedback
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState()
    )

    fun setSourceFilter(source: MusicSource?) {
        _selectedSource.value = source
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    fun playTrack(track: TrackEntity) {
        playbackController.playTrack(track)
    }

    fun openInSourceApp(track: TrackEntity) {
        playbackController.openInSourceApp(track)
    }

    fun togglePlayPause() {
        playbackController.togglePlayPause()
    }

    fun seekTo(positionMs: Long) {
        playbackController.seekTo(positionMs)
    }

    fun scanLocalAudio() {
        runTask("Scanning local device audio...") {
            val (added, matched) = repository.scanLocalAudioAndMatch()
            "Scanned $added new local tracks & auto-matched $matched imported songs."
        }
    }

    fun importFile(uri: Uri, displayName: String) {
        runTask("Importing $displayName...") {
            val result = repository.importFromFileUri(uri, displayName)
            "Imported \"${result.playlistName}\" (${result.importedCount} tracks, ${result.matchedLocalCount} matched locally)."
        }
    }

    fun importUrl(rawUrl: String, customName: String?) {
        if (rawUrl.isBlank()) {
            _feedback.value = "Paste a Spotify, Amazon Music, Apple Music, or YouTube Music URL first."
            return
        }
        runTask("Linking playlist URL...") {
            val result = repository.importFromUrl(rawUrl, customName)
            val warning = result.warnings.firstOrNull()?.let { "\n$it" }.orEmpty()
            "Saved \"${result.playlistName}\" from ${result.source.displayName}.$warning"
        }
    }

    fun loadSampleImports() {
        runTask("Loading sample Spotify & Amazon Music playlists...") {
            repository.seedSampleImports()
            "Loaded sample Spotify & Amazon Music playlists!"
        }
    }

    fun rematchLocalFiles() {
        runTask("Matching imported tracks against local audio...") {
            val matched = repository.rematchAllUnmatchedTracks()
            if (matched > 0) "Matched $matched imported tracks to local files!"
            else "No new local matches found. Scan device audio if you haven't yet."
        }
    }

    fun deletePlaylist(playlistId: Long) {
        runTask("Removing playlist...") {
            repository.deletePlaylist(playlistId)
            "Playlist removed."
        }
    }

    private fun runTask(initialMessage: String, block: suspend () -> String) {
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = initialMessage
            try {
                _feedback.value = block()
            } catch (e: Exception) {
                _feedback.value = "Error: ${e.message ?: "Something went wrong"}"
            } finally {
                _isBusy.value = false
            }
        }
    }

    class Factory(
        private val repository: LibraryRepository,
        private val playbackController: HybridPlaybackController
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            MainViewModel(repository, playbackController) as T
    }
}
