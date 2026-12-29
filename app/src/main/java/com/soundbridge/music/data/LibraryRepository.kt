package com.soundbridge.music.data

import android.content.Context
import android.net.Uri
import com.soundbridge.music.importer.ImportResult
import com.soundbridge.music.importer.ImportedPlaylist
import com.soundbridge.music.importer.ImportedTrack
import com.soundbridge.music.importer.LocalAudioCandidate
import com.soundbridge.music.importer.LocalAudioScanner
import com.soundbridge.music.importer.MusicSource
import com.soundbridge.music.importer.PlaylistParsers
import com.soundbridge.music.importer.PlaylistUrlParser
import com.soundbridge.music.importer.TrackMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class LibraryRepository(
    private val context: Context,
    private val dao: SoundBridgeDao
) {
    private val localScanner = LocalAudioScanner(context)

    fun observeAllTracks(): Flow<List<TrackEntity>> = dao.observeAllTracks()

    fun observePlaylists(): Flow<List<PlaylistWithTracks>> = dao.observePlaylistsWithTracks()

    /**
     * Scans local device audio via MediaStore, inserts new tracks, and automatically
     * re-matches previously imported Spotify / Amazon Music tracks to local files.
     */
    suspend fun scanLocalAudioAndMatch(): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val scanned = localScanner.scanAudioFiles()
        var inserted = 0
        for (track in scanned) {
            val existing = dao.findTrackByTitleAndArtist(track.title, track.artist)
            if (existing == null) {
                dao.insertTrack(
                    TrackEntity(
                        title = track.title,
                        artist = track.artist,
                        album = track.album,
                        durationMs = track.durationMs,
                        source = MusicSource.LOCAL,
                        sourceUri = track.sourceUri,
                        localContentUri = track.localContentUri,
                        matchConfidence = 1.0f
                    )
                )
                inserted++
            } else if (existing.localContentUri.isNullOrBlank() && track.localContentUri != null) {
                dao.updateLocalMatch(existing.id, track.localContentUri, 1.0f)
            }
        }
        val rematched = rematchAllUnmatchedTracks()
        inserted to rematched
    }

    /**
     * Imports a playlist from a CSV, M3U/M3U8, or JSON file selected via Android SAF.
     */
    suspend fun importFromFileUri(uri: Uri, displayName: String): ImportResult =
        withContext(Dispatchers.IO) {
            val content = context.contentResolver.openInputStream(uri)
                ?.bufferedReader()
                ?.use { it.readText() }
                .orEmpty()
            val parsed = PlaylistParsers.parseByExtension(content, displayName)
            persistImportedPlaylist(parsed)
        }

    /**
     * Imports raw playlist text (CSV/M3U/JSON) directly.
     */
    suspend fun importFromRawText(
        content: String,
        playlistName: String,
        sourceHint: MusicSource = MusicSource.UNKNOWN
    ): ImportResult = withContext(Dispatchers.IO) {
        val parsed = PlaylistParsers.parseByExtension(
            content = content,
            fileName = "$playlistName.csv",
            fallbackSource = sourceHint
        )
        persistImportedPlaylist(parsed)
    }

    /**
     * Parses a pasted streaming URL (Spotify, Amazon Music, Apple Music, YouTube Music)
     * and creates a linked playlist entry ready for handoff or companion CSV import.
     */
    suspend fun importFromUrl(rawUrl: String, customName: String? = null): ImportResult =
        withContext(Dispatchers.IO) {
            val parsed = PlaylistUrlParser.parse(rawUrl)
            val label = customName?.takeIf { it.isNotBlank() }
                ?: "${parsed.source.displayName} ${parsed.entityType.replaceFirstChar { it.uppercase() }}"

            val playlist = ImportedPlaylist(
                name = label,
                description = "Linked from ${parsed.source.displayName} (${parsed.originalUrl})",
                source = parsed.source,
                sourceUrl = parsed.originalUrl,
                tracks = listOf(
                    ImportedTrack(
                        title = label,
                        artist = parsed.source.displayName,
                        source = parsed.source,
                        sourceUri = parsed.originalUrl
                    )
                )
            )

            persistImportedPlaylist(
                playlist,
                warnings = listOf(
                    "Direct URL saved for ${parsed.source.displayName}. For full tracklists, export the playlist as CSV/JSON and import it above."
                )
            )
        }

    /**
     * Loads sample Spotify and Amazon Music playlists so users can explore the UI immediately.
     */
    suspend fun seedSampleImports() = withContext(Dispatchers.IO) {
        val spotifyCsv = """
            Track Name,Artist Name(s),Album Name,Duration (ms),ISRC,Track URI
            Blinding Lights,The Weeknd,After Hours,200040,USUG11904158,spotify:track:0VjIjW4GlUZAMYd2vXMi3b
            Levitating,Dua Lipa,Future Nostalgia,203064,GBAHT1901300,spotify:track:463CkQjx2Zk1yXoBuierM9
            Heat Waves,Glass Animals,Dreamland,238805,GBUM72000433,spotify:track:3USxtqRwSYz57Ewm6wWRMp
            Midnight City,M83,Hurry Up We're Dreaming,243960,FR6V81101120,spotify:track:1eyzqe2QqGZUmfcPZtrIyt
        """.trimIndent()

        val amazonCsv = """
            Title,Artist,Album,Duration,URL
            Starboy,The Weeknd; Daft Punk,Starboy,3:50,https://music.amazon.com/search/Starboy+The+Weeknd
            As It Was,Harry Styles,Harry's House,2:47,https://music.amazon.com/search/As+It+Was+Harry+Styles
            Lose Yourself,Eminem,8 Mile,5:26,https://music.amazon.com/search/Lose+Yourself+Eminem
            Believer,Imagine Dragons,Evolve,3:24,https://music.amazon.com/search/Believer+Imagine+Dragons
        """.trimIndent()

        persistImportedPlaylist(
            PlaylistParsers.parseCsv(spotifyCsv, "Spotify Night Drive", MusicSource.SPOTIFY)
        )
        persistImportedPlaylist(
            PlaylistParsers.parseCsv(amazonCsv, "Amazon Prime Workout", MusicSource.AMAZON_MUSIC)
        )
    }

    /**
     * Attempts to fuzzy-match all imported streaming tracks against local device audio files.
     */
    suspend fun rematchAllUnmatchedTracks(): Int = withContext(Dispatchers.IO) {
        val localCandidates = dao.getLocalPlayableTracks().map {
            LocalAudioCandidate(
                id = it.id,
                title = it.title,
                artist = it.artist,
                album = it.album,
                durationMs = it.durationMs,
                contentUri = it.localContentUri.orEmpty()
            )
        }
        if (localCandidates.isEmpty()) return@withContext 0

        var matchedCount = 0
        val unmatched = dao.getAllTracksOnce().filter { it.localContentUri.isNullOrBlank() }
        for (track in unmatched) {
            val imported = ImportedTrack(
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs,
                source = track.source,
                sourceUri = track.sourceUri
            )
            val result = TrackMatcher.matchTrack(imported, localCandidates)
            if (result.isMatched && result.localContentUri != null) {
                dao.updateLocalMatch(track.id, result.localContentUri, result.confidence)
                matchedCount++
            }
        }
        matchedCount
    }

    suspend fun deletePlaylist(playlistId: Long) = withContext(Dispatchers.IO) {
        dao.deletePlaylist(playlistId)
    }

    private suspend fun persistImportedPlaylist(
        playlist: ImportedPlaylist,
        warnings: List<String> = emptyList()
    ): ImportResult {
        val localCandidates = dao.getLocalPlayableTracks().map {
            LocalAudioCandidate(
                id = it.id,
                title = it.title,
                artist = it.artist,
                album = it.album,
                durationMs = it.durationMs,
                contentUri = it.localContentUri.orEmpty()
            )
        }

        val playlistId = dao.insertPlaylist(
            PlaylistEntity(
                name = playlist.name,
                description = playlist.description,
                source = playlist.source,
                sourceUrl = playlist.sourceUrl
            )
        )

        var matchedLocalCount = 0
        playlist.tracks.forEachIndexed { index, track ->
            val match = if (track.localContentUri == null) {
                TrackMatcher.matchTrack(track, localCandidates)
            } else null

            val resolvedLocalUri = track.localContentUri ?: match?.localContentUri
            val confidence = if (track.localContentUri != null) 1f else match?.confidence ?: 0f
            if (resolvedLocalUri != null) matchedLocalCount++

            val existing = dao.findTrackByTitleAndArtist(track.title, track.artist)
            val trackId = if (existing != null) {
                if (existing.localContentUri.isNullOrBlank() && resolvedLocalUri != null) {
                    dao.updateLocalMatch(existing.id, resolvedLocalUri, confidence)
                }
                existing.id
            } else {
                dao.insertTrack(
                    TrackEntity(
                        title = track.title,
                        artist = track.artist,
                        album = track.album,
                        durationMs = track.durationMs,
                        isrc = track.isrc,
                        source = track.source,
                        sourceUri = track.sourceUri,
                        localContentUri = resolvedLocalUri,
                        matchConfidence = confidence
                    )
                )
            }

            dao.insertPlaylistTrackCrossRef(
                PlaylistTrackCrossRef(
                    playlistId = playlistId,
                    trackId = trackId,
                    position = index
                )
            )
        }

        return ImportResult(
            playlistId = playlistId,
            playlistName = playlist.name,
            source = playlist.source,
            importedCount = playlist.tracks.size,
            matchedLocalCount = matchedLocalCount,
            warnings = warnings
        )
    }
}
