package com.soundbridge.music.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackMatcherTest {

    private val localFiles = listOf(
        LocalAudioCandidate(
            id = 1L,
            title = "Blinding Lights",
            artist = "The Weeknd",
            durationMs = 200_500L,
            contentUri = "content://media/external/audio/media/1"
        ),
        LocalAudioCandidate(
            id = 2L,
            title = "Starboy",
            artist = "The Weeknd",
            durationMs = 230_000L,
            contentUri = "content://media/external/audio/media/2"
        )
    )

    @Test
    fun matchTrack_matchesExactWithRemasterNoise() {
        val imported = ImportedTrack(
            title = "Blinding Lights (Remastered 2024)",
            artist = "The Weeknd",
            durationMs = 200_040L,
            source = MusicSource.SPOTIFY
        )
        val result = TrackMatcher.matchTrack(imported, localFiles)
        assertTrue(result.isMatched)
        assertEquals(1L, result.localTrackId)
    }

    @Test
    fun matchTrack_matchesFeaturingArtistOverlap() {
        val imported = ImportedTrack(
            title = "Starboy (feat. Daft Punk)",
            artist = "The Weeknd, Daft Punk",
            durationMs = 230_400L,
            source = MusicSource.AMAZON_MUSIC
        )
        val result = TrackMatcher.matchTrack(imported, localFiles)
        assertTrue(result.isMatched)
        assertEquals(2L, result.localTrackId)
    }

    @Test
    fun matchTrack_returnsUnmatchedForDifferentSong() {
        val imported = ImportedTrack(
            title = "Bohemian Rhapsody",
            artist = "Queen",
            durationMs = 354_000L,
            source = MusicSource.AMAZON_MUSIC
        )
        val result = TrackMatcher.matchTrack(imported, localFiles)
        assertFalse(result.isMatched)
        assertEquals(null, result.localTrackId)
    }

    @Test
    fun matchTrack_stripsStackedAndExpandedAmazonSuffixes() {
        val stacked = ImportedTrack(
            title = "Blinding Lights (2024 Remaster) (feat. Rosalía) [Explicit]",
            artist = "The Weeknd featuring Rosalía",
            durationMs = 200_500L,
            source = MusicSource.AMAZON_MUSIC
        )
        val result = TrackMatcher.matchTrack(stacked, localFiles)
        assertTrue(result.isMatched)
        assertEquals(1L, result.localTrackId)
        assertTrue(result.confidence >= 0.95f)

        assertEquals("song", TrackMatcher.normalize("Song - Live at Madison Square Garden"))
        assertEquals("song", TrackMatcher.normalize("Song - Acoustic"))
        assertEquals("song", TrackMatcher.normalize("Song (Bonus Track) (with Drake)"))
        assertEquals("song", TrackMatcher.normalize("Song - 2024 Mix"))
    }

    @Test
    fun matchTrack_prefersExactIsrcMatch() {
        val candidates = listOf(
            LocalAudioCandidate(
                id = 10L,
                title = "Completely Different Local Tag",
                artist = "Unknown",
                durationMs = 200_000L,
                contentUri = "content://media/external/audio/media/10",
                isrc = "usug11904158"
            )
        )
        val imported = ImportedTrack(
            title = "Blinding Lights",
            artist = "The Weeknd",
            isrc = "USUG11904158",
            source = MusicSource.AMAZON_MUSIC
        )
        val result = TrackMatcher.matchTrack(imported, candidates)
        assertTrue(result.isMatched)
        assertEquals(10L, result.localTrackId)
        assertEquals(1.0f, result.confidence, 0.001f)
        assertEquals("Exact ISRC match", result.reason)
    }

    @Test
    fun matchTrack_fallsBackToDisplayNameWhenTitleIsUnknown() {
        val candidates = listOf(
            LocalAudioCandidate(
                id = 20L,
                title = "<unknown>",
                artist = "The Weeknd",
                durationMs = 200_500L,
                contentUri = "content://media/external/audio/media/20",
                displayName = "Blinding_Lights.mp3"
            )
        )
        val imported = ImportedTrack(
            title = "Blinding Lights",
            artist = "The Weeknd",
            durationMs = 200_500L,
            source = MusicSource.AMAZON_MUSIC
        )
        val result = TrackMatcher.matchTrack(imported, candidates)
        assertTrue(result.isMatched)
        assertEquals(20L, result.localTrackId)
    }

    @Test
    fun matchTrack_matchesUnknownArtistByTitleOnly() {
        val imported = ImportedTrack(
            title = "Blinding Lights",
            artist = "Unknown Artist",
            source = MusicSource.AMAZON_MUSIC
        )
        val result = TrackMatcher.matchTrack(imported, localFiles)
        assertTrue(result.isMatched)
        assertEquals(1L, result.localTrackId)
        assertEquals("Title match (artist missing)", result.reason)
    }
}
