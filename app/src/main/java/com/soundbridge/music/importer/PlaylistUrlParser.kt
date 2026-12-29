package com.soundbridge.music.importer

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Parsed metadata extracted from a shareable music URL (Spotify, Amazon Music, Apple Music, YouTube Music).
 */
data class ParsedMusicUrl(
    val originalUrl: String,
    val source: MusicSource,
    val entityType: String, // "playlist", "track", "album", or "unknown"
    val entityId: String?
)

/**
 * Detects streaming platforms from pasted URLs and constructs deep-link intents with HTTPS fallbacks.
 */
object PlaylistUrlParser {

    private val spotifyRegex = Regex("""open\.spotify\.com/(?:intl-[a-z]+/)?(playlist|track|album)/([A-Za-z0-9]+)""")
    private val spotifyUriRegex = Regex("""spotify:(playlist|track|album):([A-Za-z0-9]+)""")
    private val amazonRegex = Regex(
        """(music\.amazon\.[a-z.]+)/(?:[a-z]{2}-[a-z]{2}/)?(?:my/)?(user-playlists|playlists|albums|tracks|catalog)/([A-Za-z0-9-]+)""",
        RegexOption.IGNORE_CASE
    )
    private val amazonHostRegex = Regex("""https?://(music\.amazon\.[a-z.]+)""", RegexOption.IGNORE_CASE)
    private val amazonShortLinkRegex = Regex("""(?:^|://|\b)(?:amzn\.to|amzn\.eu|a\.co)/([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE)
    private val appleRegex = Regex("""music\.apple\.com/[a-z-]+/(playlist|album|song)/[^/]+/([A-Za-z0-9.]+)""")
    private val youtubeRegex = Regex("""(?:music\.)?youtube\.com/(?:playlist\?list=|watch\?v=)([A-Za-z0-9_-]+)""")
    private val directAudioExtRegex = Regex("""\.(?:mp3|flac|m4a|aac|ogg|oga|opus|wav|m3u8)(?:[?#]|$)""", RegexOption.IGNORE_CASE)

    /**
     * Returns true when [url] points directly to an audio file, HLS playlist, or Subsonic/Navidrome
     * stream endpoint that Media3/ExoPlayer can play natively inside SoundBridge.
     */
    fun isDirectAudioUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) return false
        val lower = trimmed.lowercase()
        // Never treat walled-garden web pages as direct audio streams
        if ("music.amazon." in lower || "open.spotify.com" in lower || "music.apple.com" in lower) {
            return false
        }
        return directAudioExtRegex.containsMatchIn(lower) ||
            "/rest/stream" in lower ||
            "/stream?" in lower ||
            "/audio/" in lower
    }

    fun detectSource(url: String): MusicSource {
        val lower = url.trim().lowercase()
        return when {
            "spotify.com" in lower || lower.startsWith("spotify:") -> MusicSource.SPOTIFY
            "music.amazon." in lower || "amazon." in lower || amazonShortLinkRegex.containsMatchIn(lower) -> MusicSource.AMAZON_MUSIC
            "music.apple.com" in lower -> MusicSource.APPLE_MUSIC
            "music.youtube.com" in lower || "youtube.com" in lower || "youtu.be" in lower -> MusicSource.YOUTUBE_MUSIC
            isDirectAudioUrl(url) -> MusicSource.STREAM
            else -> MusicSource.UNKNOWN
        }
    }

    fun extractAmazonHost(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val trimmed = url.trim()
        amazonHostRegex.find(trimmed)?.let { return it.groupValues[1].lowercase() }
        val bare = trimmed.lowercase().substringBefore('/').substringBefore('?')
        return if (bare.startsWith("music.amazon.")) bare else null
    }

    fun parse(rawUrl: String): ParsedMusicUrl {
        val url = rawUrl.trim()

        spotifyUriRegex.find(url)?.let { match ->
            return ParsedMusicUrl(
                originalUrl = url,
                source = MusicSource.SPOTIFY,
                entityType = match.groupValues[1],
                entityId = match.groupValues[2]
            )
        }

        spotifyRegex.find(url)?.let { match ->
            return ParsedMusicUrl(
                originalUrl = url,
                source = MusicSource.SPOTIFY,
                entityType = match.groupValues[1],
                entityId = match.groupValues[2]
            )
        }

        amazonRegex.find(url)?.let { match ->
            val section = match.groupValues[2].lowercase()
            val type = when (section) {
                "user-playlists", "playlists" -> "playlist"
                "albums" -> "album"
                "tracks" -> "track"
                "catalog" -> "catalog"
                else -> "playlist"
            }
            return ParsedMusicUrl(
                originalUrl = url,
                source = MusicSource.AMAZON_MUSIC,
                entityType = type,
                entityId = match.groupValues[3]
            )
        }

        amazonShortLinkRegex.find(url)?.let { match ->
            return ParsedMusicUrl(
                originalUrl = url,
                source = MusicSource.AMAZON_MUSIC,
                entityType = "playlist",
                entityId = match.groupValues[1]
            )
        }

        appleRegex.find(url)?.let { match ->
            val rawType = match.groupValues[1]
            val type = if (rawType == "song") "track" else rawType
            return ParsedMusicUrl(
                originalUrl = url,
                source = MusicSource.APPLE_MUSIC,
                entityType = type,
                entityId = match.groupValues[2]
            )
        }

        youtubeRegex.find(url)?.let { match ->
            val type = if ("list=" in url) "playlist" else "track"
            return ParsedMusicUrl(
                originalUrl = url,
                source = MusicSource.YOUTUBE_MUSIC,
                entityType = type,
                entityId = match.groupValues[1]
            )
        }

        return ParsedMusicUrl(
            originalUrl = url,
            source = detectSource(url),
            entityType = "unknown",
            entityId = null
        )
    }

    /**
     * Builds the best deep-link URI or search URL to open a track in its original streaming app.
     * Preserves regional Amazon Music domains (e.g. music.amazon.in) when available via [preferredHost] or [sourceUri].
     */
    fun buildPlaybackHandoffUrl(
        title: String,
        artist: String,
        source: MusicSource,
        sourceUri: String?,
        preferredHost: String? = null
    ): String {
        if (!sourceUri.isNullOrBlank()) {
            val parsed = parse(sourceUri)
            if (parsed.source == MusicSource.SPOTIFY && parsed.entityId != null) {
                return "spotify:${parsed.entityType}:${parsed.entityId}"
            }
            if (sourceUri.startsWith("https://") || sourceUri.startsWith("http://") || sourceUri.startsWith("spotify:")) {
                return sourceUri
            }
        }

        val query = URLEncoder.encode("$title $artist", StandardCharsets.UTF_8.name())
        return when (source) {
            MusicSource.SPOTIFY -> "https://open.spotify.com/search/$query"
            MusicSource.AMAZON_MUSIC -> {
                val host = extractAmazonHost(preferredHost)
                    ?: extractAmazonHost(sourceUri)
                    ?: "music.amazon.com"
                "https://$host/search/$query"
            }
            MusicSource.APPLE_MUSIC -> "https://music.apple.com/us/search?term=$query"
            MusicSource.YOUTUBE_MUSIC -> "https://music.youtube.com/search?q=$query"
            else -> "https://open.spotify.com/search/$query"
        }
    }
}
