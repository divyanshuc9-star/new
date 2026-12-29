package com.soundbridge.music.importer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Result of a best-effort public metadata fetch for an Amazon Music playlist/album/track URL.
 * Contains only public metadata (never protected audio streams or DRM content).
 */
data class MetadataFetchResult(
    val playlist: ImportedPlaylist?,
    val resolvedUrl: String?,
    val warnings: List<String> = emptyList()
)

/**
 * Best-effort public metadata fetcher for Amazon Music URLs using only standard
 * [HttpURLConnection] (zero extra dependencies).
 *
 * Respects DRM: only reads publicly embedded OpenGraph and JSON-LD metadata from HTML pages
 * and follows share-link redirects (`amzn.to`, `amzn.eu`, `a.co`). When a page is private,
 * JS-only, or bot-checked, returns clear instructions for importing via CSV, M3U, JSON, or
 * plain-text tracklist paste.
 */
object AmazonMusicMetadataFetcher {

    private const val MAX_REDIRECTS = 5
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 12_000
    private const val MAX_HTML_BYTES = 1_500_000
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private val metaTagRegex = Regex("""<meta\b[^>]*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val attrRegex = Regex("""([a-zA-Z_:][-a-zA-Z0-9_:.]*)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+))""")
    private val titleTagRegex = Regex("""<title\b[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val jsonLdScriptRegex = Regex(
        """<script\b[^>]*type\s*=\s*["']application/ld\+json["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val isoDurationRegex = Regex("""^P(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+(?:\.\d+)?)S)?)$""", RegexOption.IGNORE_CASE)
    private val amazonTitleSuffixRegex = Regex(
        """\s*(?:[-|·]\s*Amazon Music(?:\s+Unlimited)?|\s+on\s+Amazon Music(?:\s+Unlimited)?)$""",
        RegexOption.IGNORE_CASE
    )

    suspend fun fetchPlaylist(rawUrl: String): MetadataFetchResult = withContext(Dispatchers.IO) {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext MetadataFetchResult(
                playlist = null,
                resolvedUrl = null,
                warnings = listOf(
                    "Invalid Amazon Music URL. Paste a full https:// link or import your playlist as CSV, M3U, JSON, or plain text."
                )
            )
        }

        try {
            var currentUrl = trimmed
            var hops = 0

            while (hops <= MAX_REDIRECTS) {
                val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                }

                try {
                    val status = connection.responseCode
                    if (status in listOf(301, 302, 303, 307, 308)) {
                        val location = connection.getHeaderField("Location")?.trim()
                        if (location.isNullOrBlank()) {
                            return@withContext fallbackResult(
                                resolvedUrl = currentUrl,
                                reason = "Amazon Music redirect did not include a destination URL."
                            )
                        }
                        val nextUrl = URL(URL(currentUrl), location).toString()
                        if (!nextUrl.startsWith("http://", ignoreCase = true) &&
                            !nextUrl.startsWith("https://", ignoreCase = true)
                        ) {
                            return@withContext fallbackResult(
                                resolvedUrl = currentUrl,
                                reason = "Unsupported redirect protocol from Amazon Music link."
                            )
                        }
                        currentUrl = nextUrl
                        hops++
                        continue
                    }

                    if (status !in 200..299) {
                        return@withContext fallbackResult(
                            resolvedUrl = currentUrl,
                            reason = "Amazon Music returned HTTP $status (the playlist may be private or temporarily blocked)."
                        )
                    }

                    val html = connection.inputStream.buffered().use { input ->
                        val buffer = ByteArray(8192)
                        val out = java.io.ByteArrayOutputStream()
                        var total = 0
                        while (total < MAX_HTML_BYTES) {
                            val read = input.read(buffer, 0, minOf(buffer.size, MAX_HTML_BYTES - total))
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                            total += read
                        }
                        out.toString(Charsets.UTF_8.name())
                    }

                    return@withContext parseHtml(html, currentUrl)
                } finally {
                    connection.disconnect()
                }
            }

            fallbackResult(
                resolvedUrl = currentUrl,
                reason = "Amazon Music share link redirected too many times (over $MAX_REDIRECTS hops)."
            )
        } catch (e: Exception) {
            fallbackResult(
                resolvedUrl = trimmed,
                reason = "Could not reach Amazon Music (${e.message ?: e::class.simpleName})."
            )
        }
    }

    /**
     * Pure HTML parser that extracts public OpenGraph title/description and JSON-LD
     * (`MusicPlaylist`, `MusicAlbum`, `MusicRecording`, `@graph`) track metadata.
     */
    fun parseHtml(html: String, sourceUrl: String): MetadataFetchResult {
        if (html.isBlank()) {
            return fallbackResult(
                resolvedUrl = sourceUrl,
                reason = "Amazon Music returned an empty page."
            )
        }

        val ogTitle = extractMetaContent(html, "og:title")
        val ogDescription = extractMetaContent(html, "og:description").orEmpty()
        val rawTitle = ogTitle ?: extractTitleTag(html)
        var playlistTitle = rawTitle?.let(::cleanPlaylistTitle)?.takeIf { it.isNotBlank() }

        val extractedTracks = mutableListOf<ImportedTrack>()
        var jsonLdTitle: String? = null
        var jsonLdDescription: String? = null

        jsonLdScriptRegex.findAll(html).forEach { match ->
            val rawJson = match.groupValues[1].trim()
            if (rawJson.isEmpty()) return@forEach
            val parsed = runCatching {
                when {
                    rawJson.startsWith("[") -> JSONArray(rawJson)
                    rawJson.startsWith("{") -> JSONObject(rawJson)
                    else -> null
                }
            }.getOrNull() ?: return@forEach

            val collector = JsonLdCollector(sourceUrl)
            collector.visit(parsed)
            if (jsonLdTitle.isNullOrBlank() && !collector.title.isNullOrBlank()) {
                jsonLdTitle = collector.title
            }
            if (jsonLdDescription.isNullOrBlank() && !collector.description.isNullOrBlank()) {
                jsonLdDescription = collector.description
            }
            extractedTracks += collector.tracks
        }

        if (playlistTitle.isNullOrBlank()) {
            playlistTitle = jsonLdTitle?.let(::cleanPlaylistTitle)?.takeIf { it.isNotBlank() }
        } else if (!jsonLdTitle.isNullOrBlank() && playlistTitle.equals("Amazon Music", ignoreCase = true)) {
            playlistTitle = cleanPlaylistTitle(jsonLdTitle!!)
        }

        val dedupedTracks = dedupeTracks(extractedTracks)
        if (dedupedTracks.isEmpty()) {
            val detail = if (!playlistTitle.isNullOrBlank()) {
                "Found \"$playlistTitle\" on Amazon Music, but no public tracklist was embedded in the page."
            } else {
                "No public tracklist was embedded in this Amazon Music page (it may be private, JS-only, or bot-checked)."
            }
            return fallbackResult(resolvedUrl = sourceUrl, reason = detail)
        }

        val finalName = playlistTitle ?: "Amazon Music Playlist"
        val finalDescription = ogDescription.ifBlank { jsonLdDescription.orEmpty() }

        return MetadataFetchResult(
            playlist = ImportedPlaylist(
                name = finalName,
                description = finalDescription,
                source = MusicSource.AMAZON_MUSIC,
                sourceUrl = sourceUrl,
                tracks = dedupedTracks
            ),
            resolvedUrl = sourceUrl,
            warnings = emptyList()
        )
    }

    internal fun parseIsoDurationMs(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val trimmed = raw.trim()
        isoDurationRegex.matchEntire(trimmed)?.let { match ->
            val hours = match.groupValues[1].toLongOrNull() ?: 0L
            val minutes = match.groupValues[2].toLongOrNull() ?: 0L
            val seconds = match.groupValues[3].toDoubleOrNull() ?: 0.0
            val totalMs = ((hours * 3600 + minutes * 60) * 1000.0 + seconds * 1000.0).toLong()
            return totalMs.coerceAtLeast(0L)
        }
        return PlaylistParsers.parseDurationMs(trimmed)
    }

    private fun fallbackResult(resolvedUrl: String?, reason: String): MetadataFetchResult {
        return MetadataFetchResult(
            playlist = null,
            resolvedUrl = resolvedUrl,
            warnings = listOf(
                "$reason To import all tracks, export the playlist as CSV, M3U, or JSON (e.g. via TuneMyMusic or Soundiiz) or paste a plain-text tracklist ('Artist - Title') in SoundBridge."
            )
        )
    }

    private fun dedupeTracks(tracks: List<ImportedTrack>): List<ImportedTrack> {
        val seen = LinkedHashSet<Pair<String, String>>()
        val result = mutableListOf<ImportedTrack>()
        for (track in tracks) {
            val key = track.title.trim().lowercase() to track.artist.trim().lowercase()
            if (seen.add(key)) {
                result += track
            }
        }
        return result
    }

    private fun extractMetaContent(html: String, targetProperty: String): String? {
        metaTagRegex.findAll(html).forEach { match ->
            val attrs = mutableMapOf<String, String>()
            attrRegex.findAll(match.value).forEach { attrMatch ->
                val key = attrMatch.groupValues[1].lowercase()
                val value = attrMatch.groupValues[2]
                    .ifEmpty { attrMatch.groupValues[3] }
                    .ifEmpty { attrMatch.groupValues[4] }
                attrs[key] = value
            }
            val prop = attrs["property"] ?: attrs["name"]
            if (prop.equals(targetProperty, ignoreCase = true)) {
                val content = attrs["content"]?.let(::unescapeHtml)?.trim()
                if (!content.isNullOrBlank()) return content
            }
        }
        return null
    }

    private fun extractTitleTag(html: String): String? =
        titleTagRegex.find(html)?.groupValues?.get(1)?.let(::unescapeHtml)?.trim()?.takeIf { it.isNotBlank() }

    private fun cleanPlaylistTitle(raw: String): String =
        raw.trim().replace(amazonTitleSuffixRegex, "").trim()

    private fun unescapeHtml(raw: String): String = raw
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")
        .replace(Regex("&#(\\d+);")) { m ->
            m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: m.value
        }

    private class JsonLdCollector(private val sourceUrl: String) {
        var title: String? = null
        var description: String? = null
        val tracks = mutableListOf<ImportedTrack>()

        fun visit(node: Any?) {
            when (node) {
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        visit(node.opt(i))
                    }
                }
                is JSONObject -> {
                    val graph = node.optJSONArray("@graph")
                    if (graph != null) {
                        visit(graph)
                    }

                    val types = extractTypes(node)
                    when {
                        "MusicPlaylist" in types || "MusicAlbum" in types -> {
                            if (title.isNullOrBlank()) {
                                title = node.optString("name").trim().takeIf { it.isNotBlank() }
                            }
                            if (description.isNullOrBlank()) {
                                description = node.optString("description").trim().takeIf { it.isNotBlank() }
                            }
                            val defaultAlbum = if ("MusicAlbum" in types) node.optString("name").trim() else ""
                            val albumArtist = extractArtist(node.opt("byArtist"))
                            extractTrackList(node.opt("track"), defaultAlbum, albumArtist)
                        }
                        "MusicRecording" in types -> {
                            parseRecording(node, "", "")?.let { tracks += it }
                        }
                    }
                }
            }
        }

        private fun extractTrackList(trackNode: Any?, defaultAlbum: String, fallbackArtist: String) {
            when (trackNode) {
                is JSONArray -> {
                    for (i in 0 until trackNode.length()) {
                        val item = trackNode.optJSONObject(i) ?: continue
                        val nested = item.optJSONObject("item") ?: item
                        parseRecording(nested, defaultAlbum, fallbackArtist)?.let { tracks += it }
                    }
                }
                is JSONObject -> {
                    val listElements = trackNode.optJSONArray("itemListElement")
                    if (listElements != null) {
                        extractTrackList(listElements, defaultAlbum, fallbackArtist)
                    } else {
                        parseRecording(trackNode, defaultAlbum, fallbackArtist)?.let { tracks += it }
                    }
                }
            }
        }

        private fun parseRecording(obj: JSONObject, defaultAlbum: String, fallbackArtist: String): ImportedTrack? {
            val trackTitle = obj.optString("name").trim()
            if (trackTitle.isBlank()) return null

            val artist = extractArtist(obj.opt("byArtist"))
                .ifBlank { fallbackArtist }
                .ifBlank { "Unknown Artist" }

            val album = when (val inAlbum = obj.opt("inAlbum")) {
                is JSONObject -> inAlbum.optString("name").trim()
                is String -> inAlbum.trim()
                else -> ""
            }.ifBlank { defaultAlbum }

            val durationMs = parseIsoDurationMs(obj.optString("duration").takeIf { it.isNotBlank() })
            val isrc = obj.optString("isrcCode").ifBlank { obj.optString("isrc") }.trim().takeIf { it.isNotBlank() }
            val rawTrackUrl = obj.optString("url").trim().takeIf { it.isNotBlank() }
            val resolvedTrackUrl = rawTrackUrl?.let {
                runCatching { URL(URL(sourceUrl), it).toString() }.getOrDefault(it)
            }

            return ImportedTrack(
                title = trackTitle,
                artist = artist,
                album = album,
                durationMs = durationMs,
                isrc = isrc,
                source = MusicSource.AMAZON_MUSIC,
                sourceUri = resolvedTrackUrl
            )
        }

        private fun extractArtist(node: Any?): String = when (node) {
            is String -> node.trim()
            is JSONObject -> node.optString("name").trim()
            is JSONArray -> {
                val names = buildList {
                    for (i in 0 until node.length()) {
                        val item = node.opt(i)
                        when (item) {
                            is String -> item.trim().takeIf { it.isNotBlank() }?.let(::add)
                            is JSONObject -> item.optString("name").trim().takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }
                names.joinToString(", ")
            }
            else -> ""
        }

        private fun extractTypes(obj: JSONObject): Set<String> {
            return when (val typeNode = obj.opt("@type")) {
                is String -> setOf(typeNode.substringAfterLast('/'))
                is JSONArray -> buildSet {
                    for (i in 0 until typeNode.length()) {
                        typeNode.optString(i).takeIf { it.isNotBlank() }?.let {
                            add(it.substringAfterLast('/'))
                        }
                    }
                }
                else -> emptySet()
            }
        }
    }
}
