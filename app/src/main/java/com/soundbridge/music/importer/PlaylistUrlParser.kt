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
    private val amazonRegex = Regex("""music\.amazon\.[a-z.]+/(?:user-playlists|playlists|albums|tracks)/([A-Za-z0-9-]+)""")
    private val appleRegex = Regex("""music\.apple\.com/[a-z-]+/(playlist|album|song)/[^/]+/([A-Za-z0-9.]+)""")
    private val youtubeRegex = Regex("""(?:music\.)?youtube\.com/(?:playlist\?list=|watch\?v=)([A-Za-z0-9_-]+)""")

    fun detectSource(url: String): MusicSource {
        val lower = url.trim().lowercase()
        return when {
            "spotify.com" in lower || lower.startsWith("spotify:") -> MusicSource.SPOTIFY
            "music.amazon." in lower || "amazon." in lower -> MusicSource.AMAZON_MUSIC
            "music.apple.com" in lower -> MusicSource.APPLE_MUSIC
            "music.youtube.com" in lower || "youtube.com" in lower || "youtu.be" in lower -> MusicSource.YOUTUBE_MUSIC
            else -> MusicSource.UNKNOWN
        }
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
            val type = when {
                "/user-playlists/" in url || "/playlists/" in url -> "playlist"
                "/albums/" in url -> "album"
                "/tracks/" in url -> "track"
                else -> "playlist"
            }
            return ParsedMusicUrl(
                originalUrl = url,
                source = MusicSource.AMAZON_MUSIC,
                entityType = type,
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
     */
    fun buildPlaybackHandoffUrl(title: String, artist: String, source: MusicSource, sourceUri: String?): String {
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
            MusicSource.AMAZON_MUSIC -> "https://music.amazon.com/search/$query"
            MusicSource.APPLE_MUSIC -> "https://music.apple.com/us/search?term=$query"
            MusicSource.YOUTUBE_MUSIC -> "https://music.youtube.com/search?q=$query"
            else -> "https://open.spotify.com/search/$query"
        }
    }
}
