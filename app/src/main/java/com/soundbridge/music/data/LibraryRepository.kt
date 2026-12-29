package com.soundbridge.music.data

import android.content.Context
import android.net.Uri
import com.soundbridge.music.importer.AmazonMusicMetadataFetcher
import com.soundbridge.music.importer.ImportResult
import com.soundbridge.music.importer.ImportedPlaylist
import com.soundbridge.music.importer.ImportedTrack
import com.soundbridge.music.importer.LocalAudioCandidate
import com.soundbridge.music.importer.LocalAudioScanner
import com.soundbridge.music.importer.MusicSource
import com.soundbridge.music.importer.PlaylistParsers
import com.soundbridge.music.importer.PlaylistUrlParser
import com.soundbridge.music.importer.SelfHostedClient
import com.soundbridge.music.importer.SubsonicServerConfig
import com.soundbridge.music.importer.TrackMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.IOException

class LibraryRepository(
    private val context: Context,
    private val dao: SoundBridgeDao
) {
    private val localScanner = LocalAudioScanner(context)

    fun observeAllTracks(): Flow<List<TrackEntity>> = dao.observeAllTracks()

    fun observeLocalTracks(): Flow<List<TrackEntity>> = dao.observeLocalTracks()

    fun observePlaylists(): Flow<List<PlaylistWithTracks>> = dao.observePlaylistsWithTracks()

    suspend fun getLocalTracks(): List<TrackEntity> = withContext(Dispatchers.IO) {
        dao.getLocalPlayableTracks()
    }

    /**
     * Scans local device audio via MediaStore, clears stale URIs for removed files,
     * inserts new tracks, and automatically re-matches imported streaming tracks.
     */
    suspend fun scanLocalAudioAndMatch(): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val scanned = localScanner.scanAudioCandidates()
        val currentUris = scanned.map { it.contentUri }.toSet()

        // Clear stale localContentUri references only when MediaStore returned audio files,
        // so an empty scan (permission loss, partial access, unmounted storage, or transient
        // failure) never wipes existing local/matched URIs.
        if (currentUris.isNotEmpty()) {
            val existingLocalTracks = dao.getLocalPlayableTracks()
            for (existingLocal in existingLocalTracks) {
                val uri = existingLocal.localContentUri
                if (!uri.isNullOrBlank() && uri !in currentUris) {
                    dao.clearLocalMatchByUri(uri)
                }
            }
        }

        var inserted = 0
        for (candidate in scanned) {
            val existing = dao.findTrackByTitleAndArtist(candidate.title, candidate.artist)
            if (existing == null) {
                dao.insertTrack(
                    TrackEntity(
                        title = candidate.title,
                        artist = candidate.artist,
                        album = candidate.album,
                        durationMs = candidate.durationMs,
                        isrc = candidate.isrc,
                        source = MusicSource.LOCAL,
                        sourceUri = candidate.contentUri,
                        localContentUri = candidate.contentUri,
                        matchConfidence = 1.0f
                    )
                )
                inserted++
            } else {
                if (existing.localContentUri.isNullOrBlank()) {
                    dao.updateLocalMatch(existing.id, candidate.contentUri, 1.0f)
                }
                if (candidate.isrc != null || existing.sourceUri.isNullOrBlank()) {
                    dao.updateTrackSourceMetadata(existing.id, candidate.isrc, candidate.contentUri)
                }
            }
        }
        val rematched = rematchAllUnmatchedTracks()
        inserted to rematched
    }

    /**
     * Imports a playlist from a CSV, TSV, M3U/M3U8, JSON, or TXT file selected via Android SAF
     * or shared via Android intent.
     */
    suspend fun importFromFileUri(uri: Uri, displayName: String): ImportResult =
        withContext(Dispatchers.IO) {
            val content = try {
                val stream = context.contentResolver.openInputStream(uri)
                    ?: throw IOException("Unable to open selected file \"$displayName\".")
                stream.bufferedReader().use { it.readText() }
            } catch (e: SecurityException) {
                throw IllegalStateException(
                    "Permission denied while reading \"$displayName\". Please pick the file again.",
                    e
                )
            } catch (e: IOException) {
                throw IllegalStateException(
                    "Could not read \"$displayName\": ${e.message ?: "I/O error"}",
                    e
                )
            }

            if (content.isBlank()) {
                throw IllegalStateException("\"$displayName\" is empty.")
            }

            val parsed = PlaylistParsers.parseByExtension(content, displayName)
            val warnings = if (parsed.tracks.isEmpty()) {
                listOf("No tracks were detected in \"$displayName\". Check that it is a valid CSV, M3U/M3U8, JSON, or 'Artist - Title' text file.")
            } else {
                emptyList()
            }
            persistImportedPlaylist(parsed, warnings = warnings)
        }

    /**
     * Imports raw playlist text (auto-detecting M3U, JSON, CSV/TSV, or plain-text 'Artist - Title').
     */
    suspend fun importFromRawText(
        content: String,
        playlistName: String,
        sourceHint: MusicSource = MusicSource.AMAZON_MUSIC
    ): ImportResult = withContext(Dispatchers.IO) {
        val cleanName = playlistName.trim().ifBlank { "Imported Playlist" }
        val parsed = PlaylistParsers.parseByExtension(
            content = content,
            fileName = "",
            fallbackSource = sourceHint
        )
        val playlist = parsed.copy(name = cleanName)
        val warnings = if (playlist.tracks.isEmpty()) {
            listOf("No tracks found in pasted text. Try lines like 'Artist - Title', or paste CSV/M3U/JSON.")
        } else {
            emptyList()
        }
        persistImportedPlaylist(playlist, warnings = warnings)
    }

    /**
     * Persists a playlist already extracted via the in-app Amazon Music WebView metadata reader
     * and auto-matches tracks against local device audio files.
     */
    suspend fun importPlaylist(playlist: ImportedPlaylist): ImportResult =
        withContext(Dispatchers.IO) {
            val warnings = if (playlist.tracks.isEmpty()) {
                listOf("No tracks were extracted from \"${playlist.name}\".")
            } else {
                emptyList()
            }
            persistImportedPlaylist(playlist, warnings = warnings)
        }

    /**
     * Adds a direct HTTP/HTTPS audio stream URL (MP3, FLAC, M4A, AAC, OGG, WAV, OPUS, HLS .m3u8)
     * so Media3/ExoPlayer plays it natively inside SoundBridge.
     */
    suspend fun addDirectStreamTrack(
        rawUrl: String,
        title: String? = null,
        artist: String? = null
    ): TrackEntity = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        require(url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) {
            "Enter a valid http:// or https:// audio stream URL."
        }
        val inferredTitle = url.substringBefore('?').substringBefore('#')
            .substringAfterLast('/')
            .substringBeforeLast('.')
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .ifBlank { "Live Audio Stream" }
        val finalTitle = title?.trim()?.takeIf { it.isNotBlank() } ?: inferredTitle
        val finalArtist = artist?.trim()?.takeIf { it.isNotBlank() } ?: "Direct Stream"

        val existing = dao.findTrackByTitleAndArtist(finalTitle, finalArtist)
        val entity = TrackEntity(
            id = existing?.id ?: 0,
            title = finalTitle,
            artist = finalArtist,
            album = "Direct Stream",
            source = MusicSource.STREAM,
            sourceUri = url,
            localContentUri = existing?.localContentUri,
            matchConfidence = existing?.matchConfidence ?: 1.0f
        )
        val insertedId = dao.insertTrack(entity)
        entity.copy(id = if (insertedId > 0L) insertedId else entity.id)
    }

    /**
     * Connects to a self-hosted Subsonic / OpenSubsonic / Navidrome server, imports playlists
     * and library songs with authenticated `/rest/stream.view` URLs for native Media3 playback.
     */
    suspend fun syncSelfHostedServer(config: SubsonicServerConfig): Triple<Int, Int, String> =
        withContext(Dispatchers.IO) {
            val result = SelfHostedClient.syncServer(config)
            var totalTracks = 0
            for (playlist in result.playlists) {
                val res = persistImportedPlaylist(playlist)
                totalTracks += res.importedCount
            }
            if (result.libraryTracks.isNotEmpty()) {
                val libraryPlaylist = ImportedPlaylist(
                    name = "Self-Hosted Library",
                    description = "Synced from ${SelfHostedClient.normalizeBaseUrl(config.serverUrl)}",
                    source = MusicSource.STREAM,
                    sourceUrl = SelfHostedClient.normalizeBaseUrl(config.serverUrl),
                    tracks = result.libraryTracks
                )
                val res = persistImportedPlaylist(libraryPlaylist)
                totalTracks += res.importedCount
            }
            Triple(result.playlists.size, totalTracks, result.serverVersion)
        }

    /**
     * Parses a streaming playlist URL. For Amazon Music URLs, performs a best-effort public
     * metadata fetch via [AmazonMusicMetadataFetcher] (OpenGraph / JSON-LD) and auto-matches
     * extracted tracks to local device audio. Falls back gracefully with clear DRM-respecting
     * guidance when a playlist is private, JS-only, or blocked.
     */
    suspend fun importFromUrl(rawUrl: String, customName: String? = null): ImportResult =
        withContext(Dispatchers.IO) {
            val parsed = PlaylistUrlParser.parse(rawUrl)
            val cleanCustomName = customName?.trim()?.takeIf { it.isNotBlank() }

            if (parsed.source == MusicSource.AMAZON_MUSIC) {
                val fetchResult = AmazonMusicMetadataFetcher.fetchPlaylist(parsed.originalUrl)
                val resolvedUrl = fetchResult.resolvedUrl ?: parsed.originalUrl
                val fetchedPlaylist = fetchResult.playlist
                if (fetchedPlaylist != null && fetchedPlaylist.tracks.isNotEmpty()) {
                    val playlist = fetchedPlaylist.copy(
                        name = cleanCustomName ?: fetchedPlaylist.name,
                        sourceUrl = resolvedUrl
                    )
                    return@withContext persistImportedPlaylist(playlist, warnings = fetchResult.warnings)
                }

                val fallbackName = cleanCustomName
                    ?: "${parsed.source.displayName} ${parsed.entityType.replaceFirstChar { it.uppercase() }}"
                val bookmark = ImportedPlaylist(
                    name = fallbackName,
                    description = "Linked from Amazon Music ($resolvedUrl)",
                    source = MusicSource.AMAZON_MUSIC,
                    sourceUrl = resolvedUrl,
                    tracks = emptyList()
                )
                return@withContext persistImportedPlaylist(
                    playlist = bookmark,
                    warnings = fetchResult.warnings.ifEmpty {
                        listOf(
                            "Saved Amazon Music URL. To import all tracks, export as CSV/M3U/JSON (e.g. via TuneMyMusic or Soundiiz) or paste the tracklist above."
                        )
                    }
                )
            }

            val label = cleanCustomName
                ?: "${parsed.source.displayName} ${parsed.entityType.replaceFirstChar { it.uppercase() }}"
            val playlist = ImportedPlaylist(
                name = label,
                description = "Linked from ${parsed.source.displayName} (${parsed.originalUrl})",
                source = parsed.source,
                sourceUrl = parsed.originalUrl,
                tracks = emptyList()
            )

            persistImportedPlaylist(
                playlist = playlist,
                warnings = listOf(
                    "Direct URL saved for ${parsed.source.displayName}. For full tracklists, export the playlist as CSV, M3U, or JSON, or paste the tracklist in the Import tab."
                )
            )
        }

    /**
     * Loads sample Spotify and Amazon Music playlists (deduplicated so repeated taps won't duplicate).
     * Returns the number of newly added sample playlists.
     */
    suspend fun seedSampleImports(): Int = withContext(Dispatchers.IO) {
        var added = 0
        if (!dao.playlistExists("Spotify Night Drive", MusicSource.SPOTIFY)) {
            val spotifyCsv = """
                Track Name,Artist Name(s),Album Name,Duration (ms),ISRC,Track URI
                Blinding Lights,The Weeknd,After Hours,200040,USUG11904158,spotify:track:0VjIjW4GlUZAMYd2vXMi3b
                Levitating,Dua Lipa,Future Nostalgia,203064,GBAHT1901300,spotify:track:463CkQjx2Zk1yXoBuierM9
                Heat Waves,Glass Animals,Dreamland,238805,GBUM72000433,spotify:track:3USxtqRwSYz57Ewm6wWRMp
                Midnight City,M83,Hurry Up We're Dreaming,243960,FR6V81101120,spotify:track:1eyzqe2QqGZUmfcPZtrIyt
            """.trimIndent()
            persistImportedPlaylist(
                PlaylistParsers.parseCsv(spotifyCsv, "Spotify Night Drive", MusicSource.SPOTIFY)
            )
            added++
        }

        if (!dao.playlistExists("Amazon Prime Workout", MusicSource.AMAZON_MUSIC)) {
            val amazonCsv = """
                Title,Artist,Album,Duration,URL
                Starboy,The Weeknd; Daft Punk,Starboy,3:50,https://music.amazon.com/search/Starboy+The+Weeknd
                As It Was,Harry Styles,Harry's House,2:47,https://music.amazon.com/search/As+It+Was+Harry+Styles
                Lose Yourself,Eminem,8 Mile,5:26,https://music.amazon.com/search/Lose+Yourself+Eminem
                Believer,Imagine Dragons,Evolve,3:24,https://music.amazon.com/search/Believer+Imagine+Dragons
            """.trimIndent()
            persistImportedPlaylist(
                PlaylistParsers.parseCsv(amazonCsv, "Amazon Prime Workout", MusicSource.AMAZON_MUSIC)
            )
            added++
        }
        added
    }

    /**
     * Attempts to fuzzy-match (and ISRC-match) all unmatched streaming tracks against local audio files.
     */
    suspend fun rematchAllUnmatchedTracks(): Int = withContext(Dispatchers.IO) {
        val localCandidates = dao.getLocalPlayableTracks().map {
            LocalAudioCandidate(
                id = it.id,
                title = it.title,
                artist = it.artist,
                album = it.album,
                durationMs = it.durationMs,
                contentUri = it.localContentUri.orEmpty(),
                isrc = it.isrc
            )
        }
        if (localCandidates.isEmpty()) return@withContext 0

        var matchedCount = 0
        val unmatched = dao.getAllTracksOnce().filter {
            it.source != MusicSource.LOCAL && it.localContentUri.isNullOrBlank()
        }
        for (track in unmatched) {
            val imported = ImportedTrack(
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs,
                isrc = track.isrc,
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

    suspend fun manualMatchTrack(trackId: Long, localUri: String) = withContext(Dispatchers.IO) {
        dao.updateLocalMatch(trackId, localUri, 1.0f)
    }

    suspend fun unlinkLocalMatch(trackId: Long) = withContext(Dispatchers.IO) {
        dao.clearLocalMatch(trackId)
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
                contentUri = it.localContentUri.orEmpty(),
                isrc = it.isrc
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
            } else {
                null
            }

            val resolvedLocalUri = track.localContentUri ?: match?.localContentUri
            val confidence = if (track.localContentUri != null) 1f else match?.confidence ?: 0f
            if (resolvedLocalUri != null) matchedLocalCount++

            val existing = dao.findTrackByTitleAndArtist(track.title, track.artist)
            val trackId = if (existing != null) {
                if (existing.localContentUri.isNullOrBlank() && resolvedLocalUri != null) {
                    dao.updateLocalMatch(existing.id, resolvedLocalUri, confidence)
                }
                if (!track.isrc.isNullOrBlank() || !track.sourceUri.isNullOrBlank()) {
                    dao.updateTrackSourceMetadata(existing.id, track.isrc, track.sourceUri)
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
