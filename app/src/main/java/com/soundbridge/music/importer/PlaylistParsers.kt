package com.soundbridge.music.importer

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure Kotlin parsers for CSV, M3U/M3U8, and JSON playlist exports.
 * Supports Spotify (Exportify / GDPR export), Amazon Music, Apple Music, TuneMyMusic, and SoundBridge formats.
 */
object PlaylistParsers {

    private val leadingNumberRegex = Regex("""^\s*\d+[.)\]]\s+""")
    private val bySeparatorRegex = Regex("""^(.+?)\s+by\s+(.+)$""", RegexOption.IGNORE_CASE)
    private val csvHeaderKeywords = setOf(
        "title", "track", "song", "name", "artist", "album", "duration", "length", "time", "isrc", "uri", "url", "asin"
    )
    private val nonTitleTrackSuffixes = listOf(" number", " uri", " id", " index", " count", " url", " link")

    internal fun stripBom(content: String): String =
        if (content.startsWith('\uFEFF')) content.substring(1) else content

    fun parseByExtension(
        content: String,
        fileName: String,
        fallbackSource: MusicSource = MusicSource.UNKNOWN
    ): ImportedPlaylist {
        val cleanContent = stripBom(content)
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val baseName = fileName.substringBeforeLast('.', fileName)
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
            .ifBlank { "Imported Playlist" }

        return when (ext) {
            "csv", "tsv" -> parseCsv(cleanContent, baseName, fallbackSource)
            "m3u", "m3u8" -> parseM3u(cleanContent, baseName, fallbackSource)
            "json" -> parseJson(cleanContent, baseName, fallbackSource)
            "txt" -> sniffAndParse(cleanContent, baseName, fallbackSource, preferPlainText = true)
            else -> sniffAndParse(cleanContent, baseName, fallbackSource, preferPlainText = false)
        }
    }

    private fun sniffAndParse(
        content: String,
        playlistName: String,
        fallbackSource: MusicSource,
        preferPlainText: Boolean
    ): ImportedPlaylist {
        val trimmed = content.trimStart()
        return when {
            trimmed.startsWith("#EXTM3U", ignoreCase = true) -> parseM3u(content, playlistName, fallbackSource)
            trimmed.startsWith("{") || trimmed.startsWith("[") -> parseJson(content, playlistName, fallbackSource)
            looksLikeDelimitedCsv(trimmed) -> parseCsv(content, playlistName, fallbackSource)
            else -> parsePlainText(
                content = content,
                playlistName = playlistName,
                source = if (preferPlainText && fallbackSource == MusicSource.UNKNOWN) {
                    MusicSource.AMAZON_MUSIC
                } else {
                    fallbackSource
                }
            )
        }
    }

    private fun looksLikeDelimitedCsv(trimmed: String): Boolean {
        val firstLine = trimmed.lineSequence().firstOrNull { it.isNotBlank() } ?: return false
        val delimiter = detectDelimiter(firstLine)
        if (delimiter !in firstLine) return false
        val lower = firstLine.lowercase()
        return csvHeaderKeywords.any { it in lower }
    }

    /**
     * Parses CSV/TSV exports from Spotify (Exportify), Amazon Music, TuneMyMusic, Soundiiz,
     * Apple Music, or generic tables. Auto-detects `,`, `;`, or `\t` delimiter.
     */
    fun parseCsv(
        csvContent: String,
        playlistName: String,
        fallbackSource: MusicSource = MusicSource.UNKNOWN
    ): ImportedPlaylist {
        val rows = parseCsvRows(stripBom(csvContent))
        if (rows.isEmpty()) {
            return ImportedPlaylist(name = playlistName, source = fallbackSource)
        }

        val headers = rows.first().map { normalizeHeader(it) }
        val detectedSource = detectSourceFromHeaders(headers, fallbackSource)

        val titleIdx = findColumn(headers, "track name", "title", "song name", "track title", "song", "name", "track")
        val artistIdx = findColumn(
            headers,
            "artist name(s)", "artist(s)", "artist name", "primary artist", "artists", "artist", "album artist", "performer"
        )
        val albumIdx = findColumn(headers, "album name", "album", "release")
        val durationIdx = findColumn(
            headers,
            "duration (ms)", "duration ms", "length (ms)", "duration (sec)", "duration sec", "track duration", "duration", "time", "length"
        )
        val isrcIdx = findColumn(headers, "isrc")
        val uriIdx = findColumn(
            headers,
            "track uri", "spotify uri", "amazon url", "amazon uri", "external url", "source url", "track url", "uri", "url", "link", "asin"
        )

        val tracks = rows.drop(1).mapNotNull { row ->
            val title = row.getOrNull(titleIdx)?.trim().orEmpty()
            if (title.isBlank()) return@mapNotNull null

            val rawArtist = row.getOrNull(artistIdx)?.trim().orEmpty().ifBlank { "Unknown Artist" }
            val artist = rawArtist
                .replace(";", ", ")
                .replace(" / ", ", ")
                .replace("|", ", ")
                .replace(Regex("\\s+"), " ")
                .trim()
            val album = row.getOrNull(albumIdx)?.trim().orEmpty()
            val durationHeader = headers.getOrNull(durationIdx).orEmpty()
            val durationMs = parseDurationMs(row.getOrNull(durationIdx), durationHeader)
            val isrc = row.getOrNull(isrcIdx)?.trim()?.takeIf { it.isNotBlank() }
            val uri = row.getOrNull(uriIdx)?.trim()?.takeIf { it.isNotBlank() }

            val trackSource = detectSourceFromUri(uri) ?: detectedSource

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

        val playlistSource = if (detectedSource != MusicSource.UNKNOWN) {
            detectedSource
        } else {
            tracks.firstOrNull { it.source != MusicSource.UNKNOWN }?.source ?: fallbackSource
        }

        return ImportedPlaylist(
            name = playlistName,
            source = playlistSource,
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
        val lines = stripBom(content).lineSequence()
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
                    val secondsPart = info.substringBefore(",").trim().toDoubleOrNull() ?: 0.0
                    pendingDurationMs = if (secondsPart > 0.0) (secondsPart * 1000.0).toLong() else 0L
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

        val playlistSource = if (fallbackSource != MusicSource.LOCAL && fallbackSource != MusicSource.UNKNOWN) {
            fallbackSource
        } else {
            tracks.firstOrNull { it.source != MusicSource.LOCAL && it.source != MusicSource.UNKNOWN }?.source ?: fallbackSource
        }

        return ImportedPlaylist(
            name = playlistName,
            source = playlistSource,
            tracks = tracks
        )
    }

    /**
     * Parses plain-text tracklists such as:
     * - `Artist - Title`
     * - `1. Artist - Title` or `1) Artist - Title`
     * - `Title by Artist`
     * Skips blank lines and `#` comment lines.
     */
    fun parsePlainText(
        content: String,
        playlistName: String = "Imported Playlist",
        source: MusicSource = MusicSource.AMAZON_MUSIC
    ): ImportedPlaylist {
        val tracks = stripBom(content).lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { rawLine ->
                val line = rawLine.replace(leadingNumberRegex, "").trim()
                if (line.isBlank()) return@mapNotNull null

                val (title, artist) = when {
                    " - " in line -> {
                        val left = line.substringBefore(" - ").trim()
                        val right = line.substringAfter(" - ").trim()
                        if (left.isBlank() || right.isBlank()) return@mapNotNull null
                        right to left
                    }
                    " – " in line -> {
                        val left = line.substringBefore(" – ").trim()
                        val right = line.substringAfter(" – ").trim()
                        if (left.isBlank() || right.isBlank()) return@mapNotNull null
                        right to left
                    }
                    bySeparatorRegex.matches(line) -> {
                        val match = bySeparatorRegex.matchEntire(line)!!
                        val songTitle = match.groupValues[1].trim()
                        val songArtist = match.groupValues[2].trim()
                        if (songTitle.isBlank()) return@mapNotNull null
                        songTitle to songArtist.ifBlank { "Unknown Artist" }
                    }
                    else -> line to "Unknown Artist"
                }

                ImportedTrack(
                    title = title,
                    artist = artist,
                    source = source
                )
            }
            .toList()

        return ImportedPlaylist(
            name = playlistName,
            source = source,
            tracks = tracks
        )
    }

    /**
     * Parses JSON exports:
     * 1. SoundBridge / generic object `{ "name": "...", "source": "...", "tracks"|"songs"|"playlist"|"data": [...] }`
     * 2. Spotify Web API shape `{ "name": "...", "items": [{ "track": { ... } }] }`
     * 3. Plain JSON array `[{ "title": "...", "artist": "..." }]`
     */
    fun parseJson(
        jsonContent: String,
        playlistName: String,
        fallbackSource: MusicSource = MusicSource.UNKNOWN
    ): ImportedPlaylist {
        val trimmed = stripBom(jsonContent).trim()
        if (trimmed.isEmpty()) return ImportedPlaylist(name = playlistName, source = fallbackSource)

        return if (trimmed.startsWith("[")) {
            val array = JSONArray(trimmed)
            val tracks = parseJsonTrackArray(array, fallbackSource)
            val detected = if (fallbackSource != MusicSource.UNKNOWN) {
                fallbackSource
            } else {
                tracks.firstOrNull { it.source != MusicSource.UNKNOWN }?.source ?: fallbackSource
            }
            ImportedPlaylist(name = playlistName, source = detected, tracks = tracks)
        } else {
            val root = JSONObject(trimmed)
            val name = root.optString("name").takeIf { it.isNotBlank() } ?: playlistName
            val description = root.optString("description", "")
            val source = MusicSource.fromString(root.optString("source"))
                .takeIf { it != MusicSource.UNKNOWN } ?: fallbackSource

            val itemsArray = extractJsonItemsArray(root)
            val tracks = parseJsonTrackArray(itemsArray, source)
            val finalSource = if (source != MusicSource.UNKNOWN) {
                source
            } else {
                tracks.firstOrNull { it.source != MusicSource.UNKNOWN }?.source ?: fallbackSource
            }
            ImportedPlaylist(
                name = name,
                description = description,
                source = finalSource,
                sourceUrl = root.optString("sourceUrl")
                    .ifBlank { root.optString("url") }
                    .takeIf { it.isNotBlank() },
                tracks = tracks
            )
        }
    }

    private fun extractJsonItemsArray(root: JSONObject): JSONArray {
        val containerKeys = listOf("tracks", "items", "songs", "playlist", "data")
        for (key in containerKeys) {
            if (!root.has(key)) continue
            val value = root.opt(key)
            when (value) {
                is JSONArray -> return value
                is JSONObject -> {
                    value.optJSONArray("items")?.let { return it }
                    value.optJSONArray("tracks")?.let { return it }
                    value.optJSONArray("songs")?.let { return it }
                }
            }
        }
        return JSONArray()
    }

    private fun parseJsonTrackArray(array: JSONArray, defaultSource: MusicSource): List<ImportedTrack> {
        val tracks = mutableListOf<ImportedTrack>()
        for (i in 0 until array.length()) {
            val rawObj = array.optJSONObject(i) ?: continue
            val obj = rawObj.optJSONObject("track") ?: rawObj

            val title = obj.optString("title")
                .ifBlank { obj.optString("name") }
                .ifBlank { obj.optString("trackName") }
                .ifBlank { obj.optString("songTitle") }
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
                .ifBlank { obj.optString("amazonUrl") }
                .ifBlank { obj.optString("url") }
                .ifBlank { obj.optString("link") }
                .ifBlank { obj.optJSONObject("external_urls")?.optString("spotify").orEmpty() }
                .ifBlank { obj.optJSONObject("external_urls")?.optString("amazon").orEmpty() }
                .takeIf { it.isNotBlank() }

            val source = MusicSource.fromString(obj.optString("source"))
                .takeIf { it != MusicSource.UNKNOWN }
                ?: detectSourceFromUri(uri)
                ?: defaultSource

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
        } else if (artistsNode is String && artistsNode.isNotBlank()) {
            return artistsNode.trim()
        }
        return obj.optString("artist")
            .ifBlank { obj.optString("artistName") }
            .ifBlank { "Unknown Artist" }
            .trim()
    }

    private fun detectSourceFromUri(uri: String?): MusicSource? {
        if (uri.isNullOrBlank()) return null
        val lower = uri.lowercase()
        return when {
            lower.startsWith("spotify:") || "spotify.com" in lower -> MusicSource.SPOTIFY
            "amazon." in lower || "amzn.to/" in lower || "amzn.eu/" in lower || "a.co/" in lower -> MusicSource.AMAZON_MUSIC
            "music.apple.com" in lower -> MusicSource.APPLE_MUSIC
            "music.youtube.com" in lower || "youtube.com" in lower || "youtu.be" in lower -> MusicSource.YOUTUBE_MUSIC
            else -> null
        }
    }

    internal fun detectDelimiter(sample: String): Char {
        var inQuotes = false
        var commas = 0
        var semicolons = 0
        var tabs = 0
        val line = sample.lineSequence().firstOrNull { it.isNotBlank() } ?: return ','

        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        i += 2
                        continue
                    }
                    inQuotes = !inQuotes
                }
                !inQuotes && c == ',' -> commas++
                !inQuotes && c == ';' -> semicolons++
                !inQuotes && c == '\t' -> tabs++
            }
            i++
        }

        return when {
            tabs >= semicolons && tabs >= commas && tabs > 0 -> '\t'
            semicolons > commas && semicolons > 0 -> ';'
            else -> ','
        }
    }

    internal fun parseCsvRows(input: String): List<List<String>> {
        val text = stripBom(input)
        val delimiter = detectDelimiter(text)
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0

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
                c == delimiter && !inQuotes -> {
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
            val partial = headers.indexOfFirst { header ->
                if (candidate !in header) return@indexOfFirst false
                if (candidate == "track" || candidate == "song") {
                    nonTitleTrackSuffixes.none { suffix -> header.endsWith(suffix) }
                } else {
                    true
                }
            }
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
        if (headers.any { "youtube" in it }) {
            return MusicSource.YOUTUBE_MUSIC
        }
        return fallback
    }

    internal fun parseDurationMs(raw: String?, headerHint: String = ""): Long {
        if (raw.isNullOrBlank()) return 0L
        val trimmed = raw.trim()
        val hintLower = headerHint.lowercase()

        // Plain integer or decimal milliseconds / seconds
        trimmed.toDoubleOrNull()?.let { value ->
            if (value <= 0.0) return 0L
            return when {
                "ms" in hintLower -> value.toLong()
                "sec" in hintLower -> (value * 1000.0).toLong()
                value > 10_000.0 -> value.toLong()
                else -> (value * 1000.0).toLong()
            }
        }

        // mm:ss(.ff) or hh:mm:ss(.ff)
        val rawParts = trimmed.split(":")
        if (rawParts.size !in 2..3) return 0L
        val lastSec = rawParts.last().trim().toDoubleOrNull() ?: return 0L
        val leadingParts = rawParts.dropLast(1).mapNotNull { it.trim().toLongOrNull() }
        if (leadingParts.size != rawParts.size - 1) return 0L

        return when (leadingParts.size) {
            1 -> ((leadingParts[0] * 60) * 1000.0 + lastSec * 1000.0).toLong()
            2 -> ((leadingParts[0] * 3600 + leadingParts[1] * 60) * 1000.0 + lastSec * 1000.0).toLong()
            else -> 0L
        }
    }
}
