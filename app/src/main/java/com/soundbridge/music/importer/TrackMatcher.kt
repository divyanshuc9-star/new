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
    val contentUri: String,
    val isrc: String? = null,
    val displayName: String? = null,
    val relativePath: String? = null
)

/**
 * Fuzzy metadata matcher that links imported Spotify/Amazon/Apple playlist tracks
 * to local audio files scanned via MediaStore so they can play offline in Media3/ExoPlayer.
 */
object TrackMatcher {

    const val MATCH_THRESHOLD: Float = 0.72f

    private val noisePattern = Regex(
        """\s*(?:\((?:feat\.?|ft\.?|featuring|with|remaster(?:ed)?|\d{4}\s*remaster(?:ed)?|live|acoustic|deluxe|radio edit|album version|single version|bonus track|original motion picture soundtrack|from\s+"[^"]*"|from\s+'[^']*'|explicit|clean)[^)]*\)|\[(?:feat\.?|ft\.?|featuring|with|remaster(?:ed)?|\d{4}\s*remaster(?:ed)?|live|acoustic|explicit|clean|official)[^\]]*\]|\s-\s*(?:remaster(?:ed)?(?:\s+\d{4})?|\d{4}\s*remaster(?:ed)?|\d{4}\s*mix|single version|album version|radio edit|acoustic|live|explicit|clean)(?:\s+.*)?)$""",
        RegexOption.IGNORE_CASE
    )
    private val nonAlnumPattern = Regex("""[^a-z0-9\s]""")
    private val multiSpacePattern = Regex("""\s+""")
    private val artistStopWords = setOf("the", "and", "feat", "ft", "featuring", "with")

    fun matchTrack(
        imported: ImportedTrack,
        localLibrary: List<LocalAudioCandidate>
    ): MatchResult {
        if (localLibrary.isEmpty()) {
            return MatchResult(imported, null, null, 0f, "No local audio files scanned")
        }

        // Fast-path 1: exact ISRC match
        val importedIsrc = imported.isrc?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
        if (importedIsrc != null) {
            localLibrary.firstOrNull { candidate ->
                candidate.isrc?.trim()?.uppercase() == importedIsrc
            }?.let { candidate ->
                return MatchResult(
                    importedTrack = imported,
                    localTrackId = candidate.id,
                    localContentUri = candidate.contentUri,
                    confidence = 1.0f,
                    reason = "Exact ISRC match"
                )
            }
        }

        val normTitle = normalize(imported.title)
        val normArtist = normalize(imported.artist)

        // Fast-path 2: exact normalized (title, artist) map lookup
        val exactIndex = HashMap<Pair<String, String>, LocalAudioCandidate>(localLibrary.size)
        for (candidate in localLibrary) {
            val key = normalize(effectiveTitle(candidate)) to normalize(candidate.artist)
            exactIndex.putIfAbsent(key, candidate)
        }
        if (normTitle.isNotBlank() && normArtist.isNotBlank()) {
            exactIndex[normTitle to normArtist]?.let { candidate ->
                return MatchResult(
                    importedTrack = imported,
                    localTrackId = candidate.id,
                    localContentUri = candidate.contentUri,
                    confidence = 1.0f,
                    reason = "Exact title & artist match"
                )
            }
        }

        val importedArtistTokens = artistTokens(normArtist)
        val importedArtistMissing = isPlaceholderArtist(normArtist)

        var bestCandidate: LocalAudioCandidate? = null
        var bestScore = 0f
        var bestReason = "No match found"

        for (candidate in localLibrary) {
            val candTitle = normalize(effectiveTitle(candidate))
            val candArtist = normalize(candidate.artist)
            val candArtistTokens = artistTokens(candArtist)
            val candArtistMissing = isPlaceholderArtist(candArtist)

            val titleScore = similarity(normTitle, candTitle)
            val durationBonus = if (imported.durationMs > 0L && candidate.durationMs > 0L) {
                val diffMs = kotlin.math.abs(imported.durationMs - candidate.durationMs)
                when {
                    diffMs <= 3_000L -> 0.08f
                    diffMs <= 8_000L -> 0.03f
                    else -> -0.05f
                }
            } else 0f

            val score = if (importedArtistMissing || candArtistMissing) {
                // When artist metadata is missing (e.g., "Unknown Artist" from Amazon Music SPA),
                // avoid penalizing real local artist tags by matching on normalized title directly.
                if (titleScore >= 0.82f) {
                    (titleScore * 0.92f + durationBonus).coerceIn(0f, 1f)
                } else {
                    (titleScore * 0.65f + durationBonus).coerceIn(0f, 1f)
                }
            } else {
                val artistScore = when {
                    normArtist == candArtist -> 1.0f
                    importedArtistTokens.intersect(candArtistTokens).isNotEmpty() -> {
                        val overlap = importedArtistTokens.intersect(candArtistTokens).size.toFloat()
                        val union = importedArtistTokens.union(candArtistTokens).size.toFloat()
                        max(0.75f, overlap / max(1f, union))
                    }
                    else -> similarity(normArtist, candArtist)
                }
                ((titleScore * 0.65f) + (artistScore * 0.35f) + durationBonus).coerceIn(0f, 1f)
            }

            if (score > bestScore) {
                bestScore = score
                bestCandidate = candidate
                bestReason = when {
                    normTitle == candTitle && normArtist == candArtist -> "Exact title & artist match"
                    (importedArtistMissing || candArtistMissing) && titleScore >= 0.82f -> "Title match (artist missing)"
                    titleScore >= 0.85f -> "High-confidence fuzzy match"
                    else -> "Low-confidence similarity"
                }
            }
        }

        val matched = bestCandidate != null && bestScore >= MATCH_THRESHOLD
        return MatchResult(
            importedTrack = imported,
            localTrackId = if (matched) bestCandidate?.id else null,
            localContentUri = if (matched) bestCandidate?.contentUri else null,
            confidence = bestScore,
            reason = if (matched) bestReason else "No close local file match"
        )
    }

    private fun isPlaceholderArtist(normalizedArtist: String): Boolean =
        normalizedArtist.isBlank() || normalizedArtist in setOf(
            "unknown",
            "unknown artist",
            "various artists",
            "artist",
            "none",
            "na"
        )

    private fun effectiveTitle(candidate: LocalAudioCandidate): String {
        val raw = candidate.title.trim()
        if (raw.isNotBlank() && !raw.equals("<unknown>", ignoreCase = true) && !raw.equals("Untitled Track", ignoreCase = true)) {
            return raw
        }
        return candidate.displayName
            ?.trim()
            ?.substringBeforeLast('.')
            ?.replace('_', ' ')
            ?.takeIf { it.isNotBlank() }
            ?: raw
    }

    internal fun normalize(raw: String): String {
        var cleaned = raw.trim().lowercase()
        var previous: String
        var guard = 0
        do {
            previous = cleaned
            cleaned = cleaned.replace(noisePattern, "").trim()
            guard++
        } while (cleaned != previous && guard < 8)
        cleaned = cleaned.replace("&", " and ")
        cleaned = cleaned.replace(nonAlnumPattern, " ")
        cleaned = cleaned.replace(multiSpacePattern, " ")
        return cleaned.trim()
    }

    private fun artistTokens(normalizedArtist: String): Set<String> =
        normalizedArtist.split(" ")
            .map { it.trim() }
            .filter { it.length >= 2 && it !in artistStopWords }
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
