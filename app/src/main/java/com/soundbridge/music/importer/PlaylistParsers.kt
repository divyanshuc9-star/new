package com.soundbridge.music.importer

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure Kotlin parsers for CSV, M3U/M3U8, and JSON playlist exports.
 * Supports Spotify (Exportify / GDPR export), Amazon Music, Apple Music, TuneMyMusic, and SoundBridge formats.
 */
object PlaylistParsers {

    fun parseByExtension(
        content: String,
        fileName: String,
        fallbackSource: MusicSource = MusicSource.UNKNOWN
    ): ImportedPlaylist {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val baseName = fileName.substringBeforeLast('.', fileName)
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .ifBlank { "Imported Playlist" }

        return when (ext) {
            "csv" -> parseCsv(content, baseName, fallbackSource)
            "m3u", "m3u8" -> parseM3u(content, baseName, fallbackSource)
            "json" -> parseJson(content, baseName, fallbackSource)
            else -> {
                val trimmed = content.trimStart()
                when {
                    trimmed.startsWith("#EXTM3U") -> parseM3u(content, baseName, fallbackSource)
                    trimmed.startsWith("{") || trimmed.startsWith("[") ->
                        parseJson(content, baseName, fallbackSource)
                    else -> parseCsv(content, baseName, fallbackSource)
                }
            }
        }
    }

    /**
     * Parses CSV exports from Spotify (Exportify), Amazon Music, Apple Music, or generic tables.
     */
    fun parseCsv(
        csvContent: String,
        playlistName: String,
        fallbackSource: MusicSource = MusicSource.UNKNOWN
    ): ImportedPlaylist {
        val rows = parseCsvRows(csvContent)
        if (rows.isEmpty()) {
            return ImportedPlaylist(name = playlistName, source = fallbackSource)
        }

        val headers = rows.first().map { normalizeHeader(it) }
        val detectedSource = detectSourceFromHeaders(headers, fallbackSource)

        val titleIdx = findColumn(headers, "track name", "title", "song", "name", "track")
        val artistIdx = findColumn(headers, "artist name(s)", "artist name", "artists", "artist", "performer")
        val albumIdx = findColumn(headers, "album name", "album", "release")
        val durationIdx = findColumn(headers, "duration (ms)", "duration ms", "duration", "length")
        val isrcIdx = findColumn(headers, "isrc")
        val uriIdx = findColumn(headers, "track uri", "spotify uri", "uri", "url", "link", "track url")

        val tracks = rows.drop(1).mapNotNull { row ->
            val title = row.getOrNull(titleIdx)?.trim().orEmpty()
            if (title.isBlank()) return@mapNotNull null

            val rawArtist = row.getOrNull(artistIdx)?.trim().orEmpty().ifBlank { "Unknown Artist" }
            val artist = rawArtist.replace(";", ", ").replace(Regex("\\s+"), " ").trim()
            val album = row.getOrNull(albumIdx)?.trim().orEmpty()
            val durationMs = parseDurationMs(row.getOrNull(durationIdx))
            val isrc = row.getOrNull(isrcIdx)?.trim()?.takeIf { it.isNotBlank() }
            val uri = row.getOrNull(uriIdx)?.trim()?.takeIf { it.isNotBlank() }

            val trackSource = when {
                uri?.startsWith("spotify:") == true || uri?.contains("spotify.com") == true -> MusicSource.SPOTIFY
                uri?.contains("amazon.") == true -> MusicSource.AMAZON_MUSIC
                uri?.contains("music.apple.com") == true -> MusicSource.APPLE_MUSIC
                uri?.contains("music.youtube.com") == true -> MusicSource.YOUTUBE_MUSIC
                else -> detectedSource
            }

            ImportedTrack(
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs,
                isrc = isrc,
                source = trackSource,
                sourceUri = uri
            )
        }

        return ImportedPlaylist(
            name = playlistName,
            source = detectedSource,
            tracks = tracks
        )
    }

    /**
     * Parses M3U / M3U8 playlists with `#EXTINF:duration,Artist - Title` metadata.
     */
    fun parseM3u(
        content: String,
        playlistName: String,
        fallbackSource: MusicSource = MusicSource.LOCAL
    ): ImportedPlaylist {
        val lines = content.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()

        val tracks = mutableListOf<ImportedTrack>()
        var pendingTitle: String? = null
        var pendingArtist = "Unknown Artist"
        var pendingDurationMs = 0L

        for (line in lines) {
            when {
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val info = line.substringAfter(":")
                    val secondsPart = info.substringBefore(",").trim().toLongOrNull() ?: 0L
                    pendingDurationMs = if (secondsPart > 0) secondsPart * 1000L else 0L
                    val label = info.substringAfter(",", "").trim()
                    if (" - " in label) {
                        pendingArtist = label.substringBefore(" - ").trim().ifBlank { "Unknown Artist" }
                        pendingTitle = label.substringAfter(" - ").trim()
                    } else {
                        pendingArtist = "Unknown Artist"
                        pendingTitle = label
                    }
                }
                line.startsWith("#") -> continue
                else -> {
                    val inferredTitle = line.substringAfterLast('/')
                        .substringAfterLast('\\')
                        .substringBeforeLast('.')
                        .ifBlank { line }
                    val title = pendingTitle?.takeIf { it.isNotBlank() } ?: inferredTitle
                    val source = when {
                        line.startsWith("http", ignoreCase = true) -> PlaylistUrlParser.detectSource(line)
                        else -> fallbackSource
                    }
                    tracks += ImportedTrack(
                        title = title,
                        artist = pendingArtist,
                        durationMs = pendingDurationMs,
                        source = source,
                        sourceUri = if (line.startsWith("http", ignoreCase = true)) line else null,
                        localContentUri = if (line.startsWith("content://") || line.startsWith("file://")) line else null
                    )
                    pendingTitle = null
                    pendingArtist = "Unknown Artist"
                    pendingDurationMs = 0L
                }
            }
        }

        return ImportedPlaylist(
            name = playlistName,
            source = fallbackSource,
            tracks = tracks
        )
    }

    /**
     * Parses JSON exports:
     * 1. SoundBridge / generic object `{ "name": "...", "source": "...", "tracks": [...] }`
     * 2. Spotify Web API shape `{ "name": "...", "items": [{ "track": { ... } }] }`
     * 3. Plain JSON array `[{ "title": "...", "artist": "..." }]`
     */
    fun parseJson(
        jsonContent: String,
        playlistName: String,
        fallbackSource: MusicSource = MusicSource.UNKNOWN
    ): ImportedPlaylist {
        val trimmed = jsonContent.trim()
        if (trimmed.isEmpty()) return ImportedPlaylist(name = playlistName, source = fallbackSource)

        return if (trimmed.startsWith("[")) {
            val array = JSONArray(trimmed)
            val tracks = parseJsonTrackArray(array, fallbackSource)
            ImportedPlaylist(name = playlistName, source = fallbackSource, tracks = tracks)
        } else {
            val root = JSONObject(trimmed)
            val name = root.optString("name").takeIf { it.isNotBlank() } ?: playlistName
            val description = root.optString("description", "")
            val source = MusicSource.fromString(root.optString("source"))
                .takeIf { it != MusicSource.UNKNOWN } ?: fallbackSource

            val itemsArray = when {
                root.has("tracks") && root.opt("tracks") is JSONArray -> root.getJSONArray("tracks")
                root.has("tracks") && root.opt("tracks") is JSONObject ->
                    root.getJSONObject("tracks").optJSONArray("items") ?: JSONArray()
                root.has("items") -> root.optJSONArray("items") ?: JSONArray()
                else -> JSONArray()
            }

            val tracks = parseJsonTrackArray(itemsArray, source)
            ImportedPlaylist(
                name = name,
                description = description,
                source = source,
                sourceUrl = root.optString("sourceUrl").takeIf { it.isNotBlank() },
                tracks = tracks
            )
        }
    }

    private fun parseJsonTrackArray(array: JSONArray, defaultSource: MusicSource): List<ImportedTrack> {
        val tracks = mutableListOf<ImportedTrack>()
        for (i in 0 until array.length()) {
            val rawObj = array.optJSONObject(i) ?: continue
            val obj = rawObj.optJSONObject("track") ?: rawObj

            val title = obj.optString("title")
                .ifBlank { obj.optString("name") }
                .ifBlank { obj.optString("trackName") }
                .trim()
            if (title.isBlank()) continue

            val artist = extractJsonArtist(obj)
            val album = when {
                obj.opt("album") is JSONObject -> obj.optJSONObject("album")?.optString("name").orEmpty()
                else -> obj.optString("album")
                    .ifBlank { obj.optString("albumName") }
            }.trim()

            val durationMs = when {
                obj.has("durationMs") -> obj.optLong("durationMs", 0L)
                obj.has("duration_ms") -> obj.optLong("duration_ms", 0L)
                else -> parseDurationMs(obj.optString("duration"))
            }

            val isrc = obj.optJSONObject("external_ids")?.optString("isrc")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optString("isrc").takeIf { it.isNotBlank() }

            val uri = obj.optString("sourceUri")
                .ifBlank { obj.optString("uri") }
                .ifBlank { obj.optJSONObject("external_urls")?.optString("spotify").orEmpty() }
                .takeIf { it.isNotBlank() }

            val source = MusicSource.fromString(obj.optString("source"))
                .takeIf { it != MusicSource.UNKNOWN }
                ?: if (uri?.contains("spotify") == true) MusicSource.SPOTIFY else defaultSource

            tracks += ImportedTrack(
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs,
                isrc = isrc,
                source = source,
                sourceUri = uri
            )
        }
        return tracks
    }

    private fun extractJsonArtist(obj: JSONObject): String {
        val artistsNode = obj.opt("artists")
        if (artistsNode is JSONArray && artistsNode.length() > 0) {
            val names = buildList {
                for (j in 0 until artistsNode.length()) {
                    val item = artistsNode.opt(j)
                    when (item) {
                        is JSONObject -> item.optString("name").takeIf { it.isNotBlank() }?.let(::add)
                        is String -> item.takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
            if (names.isNotEmpty()) return names.joinToString(", ")
        }
        return obj.optString("artist")
            .ifBlank { obj.optString("artistName") }
            .ifBlank { "Unknown Artist" }
            .trim()
    }

    internal fun parseCsvRows(input: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0

        // Strip UTF-8 BOM if present (common in Exportify / Amazon CSV exports)
        val text = if (input.startsWith('\uFEFF')) input.substring(1) else input

        while (i < text.length) {
            val c = text[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < text.length && text[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == ',' && !inQuotes -> {
                    currentRow += field.toString()
                    field.clear()
                }
                (c == '\n' || c == '\r') && !inQuotes -> {
                    if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                    currentRow += field.toString()
                    field.clear()
                    if (currentRow.any { it.isNotBlank() }) {
                        rows += currentRow.toList()
                    }
                    currentRow.clear()
                }
                else -> field.append(c)
            }
            i++
        }

        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow += field.toString()
            if (currentRow.any { it.isNotBlank() }) {
                rows += currentRow.toList()
            }
        }

        return rows
    }

    private fun normalizeHeader(header: String): String =
        header.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun findColumn(headers: List<String>, vararg candidates: String): Int {
        for (candidate in candidates) {
            val exact = headers.indexOfFirst { it == candidate }
            if (exact >= 0) return exact
        }
        for (candidate in candidates) {
            val partial = headers.indexOfFirst { candidate in it }
            if (partial >= 0) return partial
        }
        return -1
    }

    private fun detectSourceFromHeaders(headers: List<String>, fallback: MusicSource): MusicSource {
        if (headers.any { "spotify" in it || it == "track uri" || it == "artist name(s)" }) {
            return MusicSource.SPOTIFY
        }
        if (headers.any { "amazon" in it || it == "asin" }) {
            return MusicSource.AMAZON_MUSIC
        }
        if (headers.any { "apple" in it }) {
            return MusicSource.APPLE_MUSIC
        }
        return fallback
    }

    internal fun parseDurationMs(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val trimmed = raw.trim()
        // Plain milliseconds or seconds
        trimmed.toLongOrNull()?.let { value ->
            return if (value > 10_000L) value else value * 1000L
        }
        // mm:ss or hh:mm:ss
        val parts = trimmed.split(":").mapNotNull { it.trim().toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60 + parts[1]) * 1000L
            3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000L
            else -> 0L
        }
    }
}
