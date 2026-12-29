package com.soundbridge.music.importer

/**
 * Supported music sources for unified library tracks and imported playlists.
 */
enum class MusicSource(
    val displayName: String,
    val shortLabel: String,
    val androidPackage: String? = null
) {
    LOCAL("Local Device", "Local", null),
    SPOTIFY("Spotify", "Spotify", "com.spotify.music"),
    AMAZON_MUSIC("Amazon Music", "Amazon", "com.amazon.mp3"),
    APPLE_MUSIC("Apple Music", "Apple", "com.apple.android.music"),
    YOUTUBE_MUSIC("YouTube Music", "YouTube", "com.google.android.apps.youtube.music"),
    STREAM("Direct Stream", "Stream", null),
    UNKNOWN("Imported", "Imported", null);

    companion object {
        fun fromString(raw: String?): MusicSource {
            if (raw.isNullOrBlank()) return UNKNOWN
            val value = raw.trim().lowercase()
            return when {
                "spotify" in value -> SPOTIFY
                "amazon" in value -> AMAZON_MUSIC
                "apple" in value -> APPLE_MUSIC
                "youtube" in value || "youtu.be" in value -> YOUTUBE_MUSIC
                "stream" in value || "subsonic" in value || "navidrome" in value || "self" in value -> STREAM
                "local" in value || "device" in value -> LOCAL
                else -> UNKNOWN
            }
        }
    }
}

/**
 * Intermediate track model emitted by CSV, M3U, JSON, URL, or MediaStore scanners.
 */
data class ImportedTrack(
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val isrc: String? = null,
    val source: MusicSource = MusicSource.UNKNOWN,
    val sourceUri: String? = null,
    val localContentUri: String? = null
)

/**
 * Intermediate playlist model emitted by an importer.
 */
data class ImportedPlaylist(
    val name: String,
    val description: String = "",
    val source: MusicSource = MusicSource.UNKNOWN,
    val sourceUrl: String? = null,
    val tracks: List<ImportedTrack> = emptyList()
)

/**
 * Result of matching an imported streaming track against local device audio.
 */
data class MatchResult(
    val importedTrack: ImportedTrack,
    val localTrackId: Long?,
    val localContentUri: String?,
    val confidence: Float,
    val reason: String
) {
    val isMatched: Boolean get() = localContentUri != null && confidence >= TrackMatcher.MATCH_THRESHOLD
}

/**
 * Summary returned after running a playlist import.
 */
data class ImportResult(
    val playlistId: Long,
    val playlistName: String,
    val source: MusicSource,
    val importedCount: Int,
    val matchedLocalCount: Int,
    val warnings: List<String> = emptyList()
)
