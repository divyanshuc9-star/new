package com.soundbridge.music.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.soundbridge.music.data.LibraryRepository
import com.soundbridge.music.data.PlaylistEntity
import com.soundbridge.music.data.PlaylistWithTracks
import com.soundbridge.music.data.TrackEntity
import com.soundbridge.music.importer.ImportedPlaylist
import com.soundbridge.music.importer.MusicSource
import com.soundbridge.music.importer.PlaylistUrlParser
import com.soundbridge.music.importer.SubsonicServerConfig
import com.soundbridge.music.player.HybridPlaybackController
import com.soundbridge.music.player.PlayerUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class WebViewImportTarget(
    val url: String,
    val customName: String? = null
)

data class ImportStatus(
    val message: String,
    val isError: Boolean = false,
    val isWarning: Boolean = false
)

data class MainUiState(
    val tracks: List<TrackEntity> = emptyList(),
    val localTracks: List<TrackEntity> = emptyList(),
    val playlists: List<PlaylistWithTracks> = emptyList(),
    val selectedSourceFilter: MusicSource? = null,
    val searchQuery: String = "",
    val isBusy: Boolean = false,
    val feedbackMessage: String? = null,
    val importStatus: ImportStatus? = null
)

class MainViewModel(
    private val repository: LibraryRepository,
    private val playbackController: HybridPlaybackController
) : ViewModel() {

    private val _selectedSource = MutableStateFlow<MusicSource?>(null)
    private val _searchQuery = MutableStateFlow("")
    private val _isBusy = MutableStateFlow(false)
    private val _feedback = MutableStateFlow<String?>(null)
    private val _importStatus = MutableStateFlow<ImportStatus?>(null)
    private val _requestedTab = MutableStateFlow<Int?>(null)
    private val _webViewTarget = MutableStateFlow<WebViewImportTarget?>(null)

    private val urlExtractRegex = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

    val playerState: StateFlow<PlayerUiState> = playbackController.state
    val requestedTab: StateFlow<Int?> = _requestedTab.asStateFlow()
    val webViewTarget: StateFlow<WebViewImportTarget?> = _webViewTarget.asStateFlow()

    val uiState: StateFlow<MainUiState> = combine(
        combine(repository.observeAllTracks(), repository.observeLocalTracks()) { all, local -> all to local },
        repository.observePlaylists(),
        _selectedSource,
        _searchQuery,
        combine(_isBusy, _feedback, _importStatus) { busy, msg, status -> Triple(busy, msg, status) }
    ) { (tracks, localTracks), playlists, sourceFilter, query, (busy, feedback, importStatus) ->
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
            localTracks = localTracks,
            playlists = playlists,
            selectedSourceFilter = sourceFilter,
            searchQuery = query,
            isBusy = busy,
            feedbackMessage = feedback,
            importStatus = importStatus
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

    fun clearImportStatus() {
        _importStatus.value = null
    }

    fun notify(message: String) {
        _feedback.value = message
    }

    fun consumeRequestedTab() {
        _requestedTab.value = null
    }

    fun playTrack(track: TrackEntity) {
        playbackController.playTrack(track)
    }

    fun playPlaylist(item: PlaylistWithTracks, startIndex: Int = 0) {
        val playable = item.orderedTracks.filter { it.isPlayableLocally && !it.localContentUri.isNullOrBlank() }
        if (playable.isEmpty()) {
            _feedback.value = "No locally matched tracks in \"${item.playlist.name}\" yet. Scan device audio or match files manually."
            return
        }
        playbackController.playQueue(playable, startIndex)
    }

    fun playTrackInPlaylist(item: PlaylistWithTracks, track: TrackEntity) {
        if (track.isPlayableLocally && !track.localContentUri.isNullOrBlank()) {
            val playable = item.orderedTracks.filter { it.isPlayableLocally && !it.localContentUri.isNullOrBlank() }
            val index = playable.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
            playbackController.playQueue(playable, index)
        } else {
            val preferredHost = PlaylistUrlParser.extractAmazonHost(item.playlist.sourceUrl)
            playbackController.openInSourceApp(track, preferredHost = preferredHost)
        }
    }

    fun skipNext() {
        playbackController.skipNext()
    }

    fun skipPrevious() {
        playbackController.skipPrevious()
    }

    fun openInSourceApp(track: TrackEntity) {
        playbackController.openInSourceApp(track)
    }

    fun openPlaylistInSourceApp(playlist: PlaylistEntity) {
        val url = playlist.sourceUrl
        if (url.isNullOrBlank()) {
            _feedback.value = "No source URL saved for \"${playlist.name}\"."
            return
        }
        playbackController.openUrl(url, playlist.source)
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
            val msg = "Scanned $added new local tracks & auto-matched $matched imported songs."
            _importStatus.value = ImportStatus(msg, isWarning = added == 0 && matched == 0)
            msg
        }
    }

    fun importFile(uri: Uri, displayName: String) {
        runTask("Importing $displayName...") {
            val result = repository.importFromFileUri(uri, displayName)
            val warning = result.warnings.firstOrNull()?.let { "\n$it" }.orEmpty()
            val msg = "Imported \"${result.playlistName}\" (${result.importedCount} tracks, ${result.matchedLocalCount} matched locally).$warning"
            _importStatus.value = ImportStatus(msg, isWarning = result.importedCount == 0 || result.warnings.isNotEmpty())
            msg
        }
    }

    fun importFromRawText(
        playlistName: String,
        rawText: String,
        source: MusicSource = MusicSource.AMAZON_MUSIC
    ) {
        if (rawText.isBlank()) {
            val msg = "Paste a tracklist, CSV, M3U, or JSON first."
            _importStatus.value = ImportStatus(msg, isError = true)
            _feedback.value = msg
            return
        }
        runTask("Importing tracklist...") {
            val result = repository.importFromRawText(
                content = rawText,
                playlistName = playlistName,
                sourceHint = source
            )
            val warning = result.warnings.firstOrNull()?.let { "\n$it" }.orEmpty()
            val msg = "Imported \"${result.playlistName}\" (${result.importedCount} tracks, ${result.matchedLocalCount} matched locally).$warning"
            _importStatus.value = ImportStatus(msg, isWarning = result.importedCount == 0 || result.warnings.isNotEmpty())
            msg
        }
    }

    fun openAmazonWebView(url: String, customName: String? = null) {
        val trimmed = url.trim()
        val extracted = urlExtractRegex.find(trimmed)?.value?.trimEnd('.', ',', ')', ']') ?: trimmed
        val safeUrl = if (extracted.startsWith("http://", ignoreCase = true) ||
            extracted.startsWith("https://", ignoreCase = true)
        ) extracted else "https://music.amazon.in/"
        _webViewTarget.value = WebViewImportTarget(
            url = safeUrl,
            customName = customName?.trim()?.takeIf { it.isNotBlank() }
        )
    }

    fun dismissAmazonWebView() {
        _webViewTarget.value = null
    }

    fun importExtractedPlaylist(playlist: ImportedPlaylist) {
        _webViewTarget.value = null
        runTask("Saving \"${playlist.name}\" (${playlist.tracks.size} tracks)...") {
            val result = repository.importPlaylist(playlist)
            val warning = result.warnings.firstOrNull()?.let { "\n$it" }.orEmpty()
            val msg = "Imported \"${result.playlistName}\" (${result.importedCount} tracks, ${result.matchedLocalCount} matched locally).$warning"
            _importStatus.value = ImportStatus(
                message = msg,
                isWarning = result.importedCount == 0 || result.warnings.isNotEmpty()
            )
            if (result.importedCount > 0) {
                _requestedTab.value = 2 // Jump straight to Playlists tab!
            }
            msg
        }
    }

    fun addDirectStream(
        rawUrl: String,
        title: String? = null,
        artist: String? = null,
        playNow: Boolean = true
    ) {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            val msg = "Paste a direct audio URL (.mp3, .flac, .m4a, .ogg, .wav, .m3u8) first."
            _importStatus.value = ImportStatus(msg, isError = true)
            _feedback.value = msg
            return
        }
        val extracted = urlExtractRegex.find(trimmed)?.value?.trimEnd('.', ',', ')', ']') ?: trimmed
        runTask("Adding direct audio stream...") {
            val track = repository.addDirectStreamTrack(extracted, title, artist)
            if (playNow) playbackController.playTrack(track)
            val msg = "Added stream \"${track.title}\" — playing directly in Media3!"
            _importStatus.value = ImportStatus(msg)
            msg
        }
    }

    fun syncSelfHostedServer(
        serverUrl: String,
        username: String,
        password: String
    ) {
        if (serverUrl.isBlank() || username.isBlank() || password.isBlank()) {
            val msg = "Enter server URL, username, and password to connect."
            _importStatus.value = ImportStatus(msg, isError = true)
            _feedback.value = msg
            return
        }
        runTask("Connecting to self-hosted server...") {
            val config = SubsonicServerConfig(
                serverUrl = serverUrl,
                username = username,
                password = password
            )
            val (playlistCount, trackCount, version) = repository.syncSelfHostedServer(config)
            val msg = "Connected (Subsonic v$version): synced $playlistCount playlists & $trackCount streamable tracks!"
            _importStatus.value = ImportStatus(msg, isWarning = trackCount == 0)
            if (trackCount > 0) _requestedTab.value = 0
            msg
        }
    }

    fun importUrl(rawUrl: String, customName: String?) {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            val msg = "Paste an Amazon Music, Spotify, Apple Music, YouTube Music, or direct stream URL first."
            _importStatus.value = ImportStatus(msg, isError = true)
            _feedback.value = msg
            return
        }
        val extractedUrl = urlExtractRegex.find(trimmed)?.value?.trimEnd('.', ',', ')', ']') ?: trimmed
        val detected = PlaylistUrlParser.detectSource(extractedUrl)

        if (detected == MusicSource.STREAM) {
            addDirectStream(extractedUrl, title = customName, artist = null, playNow = true)
            return
        }

        // Amazon Music is a JavaScript SPA: open the live WebView extractor so real tracks render
        // and can be imported directly (also allows signing in for private playlists).
        if (detected == MusicSource.AMAZON_MUSIC) {
            _importStatus.value = ImportStatus(
                message = "Opening Amazon Music live reader to extract tracks...",
                isWarning = false
            )
            openAmazonWebView(extractedUrl, customName)
            return
        }

        runTask("Fetching playlist from URL...") {
            val result = repository.importFromUrl(extractedUrl, customName)
            val warning = result.warnings.firstOrNull()?.let { "\n$it" }.orEmpty()
            val msg = if (result.importedCount > 0) {
                "Imported \"${result.playlistName}\" (${result.importedCount} tracks, ${result.matchedLocalCount} matched locally).$warning"
            } else {
                "Saved \"${result.playlistName}\" from ${result.source.displayName}.$warning"
            }
            _importStatus.value = ImportStatus(
                message = msg,
                isWarning = result.importedCount == 0 || result.warnings.isNotEmpty()
            )
            msg
        }
    }

    fun handleIncomingShare(textOrUrl: String?, fileUri: Uri?, fileName: String?) {
        _requestedTab.value = 1 // Navigate to Import tab
        if (fileUri != null) {
            val safeName = fileName?.takeIf { it.isNotBlank() } ?: "shared_playlist"
            importFile(fileUri, safeName)
            return
        }

        val text = textOrUrl?.trim().orEmpty()
        if (text.isEmpty()) return

        val nonBlankLines = text.lines().filter { it.isNotBlank() }
        val extractedUrl = urlExtractRegex.find(text)?.value?.trimEnd('.', ',', ')', ']')
        if (extractedUrl != null && nonBlankLines.size <= 2) {
            importUrl(extractedUrl, null)
        } else {
            importFromRawText(
                playlistName = "Shared Playlist",
                rawText = text,
                source = MusicSource.AMAZON_MUSIC
            )
        }
    }

    fun loadSampleImports() {
        runTask("Loading sample Spotify & Amazon Music playlists...") {
            val added = repository.seedSampleImports()
            if (added > 0) {
                "Loaded $added sample playlists!"
            } else {
                "Sample playlists are already in your library."
            }
        }
    }

    fun rematchLocalFiles() {
        runTask("Matching imported tracks against local audio...") {
            val matched = repository.rematchAllUnmatchedTracks()
            if (matched > 0) "Matched $matched imported tracks to local files!"
            else "No new local matches found. Scan device audio or match tracks manually in Playlists."
        }
    }

    fun manualMatchTrack(trackId: Long, localUri: String) {
        runTask("Linking local audio file...") {
            repository.manualMatchTrack(trackId, localUri)
            "Track linked to local audio file!"
        }
    }

    fun unlinkLocalMatch(trackId: Long) {
        runTask("Unlinking local audio file...") {
            repository.unlinkLocalMatch(trackId)
            "Local match removed."
        }
    }

    fun deletePlaylist(playlistId: Long) {
        runTask("Removing playlist...") {
            repository.deletePlaylist(playlistId)
            "Playlist removed."
        }
    }

    private fun runTask(initialMessage: String, block: suspend () -> String) {
        if (_isBusy.value) {
            val msg = "Another import or scan is already running. Please wait."
            _importStatus.value = ImportStatus(msg, isWarning = true)
            _feedback.value = msg
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _importStatus.value = ImportStatus(initialMessage)
            _feedback.value = initialMessage
            try {
                _feedback.value = block()
            } catch (e: Exception) {
                val err = "Error: ${e.message ?: "Something went wrong"}"
                _importStatus.value = ImportStatus(err, isError = true)
                _feedback.value = err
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
