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
}
