package com.soundbridge.music.importer

import kotlin.math.max
import kotlin.math.min

/**
 * Lightweight local audio candidate used by [TrackMatcher].
 */
data class LocalAudioCandidate(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val contentUri: String
)

/**
 * Fuzzy metadata matcher that links imported Spotify/Amazon/Apple playlist tracks
 * to local audio files scanned via MediaStore so they can play offline in Media3/ExoPlayer.
 */
object TrackMatcher {

    private val noisePattern = Regex(
        """\s*(\((?:feat\.?|ft\.?|remaster(?:ed)?|live|acoustic|deluxe|radio edit|explicit|clean)[^)]*\)|\[(?:feat\.?|ft\.?|remaster(?:ed)?|live|official)[^\]]*\]|\s-\s*(?:remaster(?:ed)?|\d{4}\s*remaster|single version|radio edit).*)$""",
        RegexOption.IGNORE_CASE
    )
    private val nonAlnumPattern = Regex("""[^a-z0-9\s]""")
    private val multiSpacePattern = Regex("""\s+""")

    fun matchTrack(
        imported: ImportedTrack,
        localLibrary: List<LocalAudioCandidate>
    ): MatchResult {
        if (localLibrary.isEmpty()) {
            return MatchResult(imported, null, null, 0f, "No local audio files scanned")
        }

        val normTitle = normalize(imported.title)
        val normArtist = normalize(imported.artist)
        val importedArtistTokens = artistTokens(normArtist)

        var bestCandidate: LocalAudioCandidate? = null
        var bestScore = 0f
        var bestReason = "No match found"

        for (candidate in localLibrary) {
            val candTitle = normalize(candidate.title)
            val candArtist = normalize(candidate.artist)
            val candArtistTokens = artistTokens(candArtist)

            val titleScore = similarity(normTitle, candTitle)
            val artistScore = when {
                normArtist.isBlank() || candArtist.isBlank() -> 0.5f
                normArtist == candArtist -> 1.0f
                importedArtistTokens.intersect(candArtistTokens).isNotEmpty() -> {
                    val overlap = importedArtistTokens.intersect(candArtistTokens).size.toFloat()
                    val union = importedArtistTokens.union(candArtistTokens).size.toFloat()
                    max(0.75f, overlap / max(1f, union))
                }
                else -> similarity(normArtist, candArtist)
            }

            val durationBonus = if (imported.durationMs > 0L && candidate.durationMs > 0L) {
                val diffMs = kotlin.math.abs(imported.durationMs - candidate.durationMs)
                when {
                    diffMs <= 3_000L -> 0.08f
                    diffMs <= 8_000L -> 0.03f
                    else -> -0.05f
                }
            } else 0f

            val score = ((titleScore * 0.65f) + (artistScore * 0.35f) + durationBonus).coerceIn(0f, 1f)
            if (score > bestScore) {
                bestScore = score
                bestCandidate = candidate
                bestReason = when {
                    normTitle == candTitle && normArtist == candArtist -> "Exact title & artist match"
                    titleScore >= 0.85f && artistScore >= 0.70f -> "High-confidence fuzzy match"
                    else -> "Low-confidence similarity"
                }
            }
        }

        val matched = bestCandidate != null && bestScore >= 0.72f
        return MatchResult(
            importedTrack = imported,
            localTrackId = if (matched) bestCandidate?.id else null,
            localContentUri = if (matched) bestCandidate?.contentUri else null,
            confidence = bestScore,
            reason = if (matched) bestReason else "No close local file match"
        )
    }

    internal fun normalize(raw: String): String {
        var cleaned = raw.trim().lowercase()
        cleaned = cleaned.replace(noisePattern, "")
        cleaned = cleaned.replace("&", " and ")
        cleaned = cleaned.replace(nonAlnumPattern, " ")
        cleaned = cleaned.replace(multiSpacePattern, " ")
        return cleaned.trim()
    }

    private fun artistTokens(normalizedArtist: String): Set<String> =
        normalizedArtist.split(" ")
            .map { it.trim() }
            .filter { it.length >= 2 && it !in setOf("the", "and", "feat", "ft") }
            .toSet()

    internal fun similarity(a: String, b: String): Float {
        if (a.isEmpty() && b.isEmpty()) return 1f
        if (a.isEmpty() || b.isEmpty()) return 0f
        if (a == b) return 1f

        val maxLen = max(a.length, b.length)
        val distance = levenshtein(a, b)
        return (1f - distance.toFloat() / maxLen.toFloat()).coerceIn(0f, 1f)
    }

    private fun levenshtein(a: String, b: String): Int {
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)

        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            System.arraycopy(curr, 0, prev, 0, prev.size)
        }
        return prev[b.length]
    }
}
