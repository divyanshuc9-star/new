package com.soundbridge.music.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistUrlParserTest {

    @Test
    fun parseSpotifyPlaylistUrl_extractsSourceTypeAndId() {
        val parsed = PlaylistUrlParser.parse("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc")
        assertEquals(MusicSource.SPOTIFY, parsed.source)
        assertEquals("playlist", parsed.entityType)
        assertEquals("37i9dQZF1DXcBWIGoYBM5M", parsed.entityId)
    }

    @Test
    fun parseAmazonMusicPlaylistUrl_detectsAmazonMusic() {
        val parsed = PlaylistUrlParser.parse("https://music.amazon.in/user-playlists/abc123def456")
        assertEquals(MusicSource.AMAZON_MUSIC, parsed.source)
        assertEquals("playlist", parsed.entityType)
        assertEquals("abc123def456", parsed.entityId)
    }

    @Test
    fun buildPlaybackHandoffUrl_convertsSpotifyHttpToAppUri() {
        val handoff = PlaylistUrlParser.buildPlaybackHandoffUrl(
            title = "Blinding Lights",
            artist = "The Weeknd",
            source = MusicSource.SPOTIFY,
            sourceUri = "https://open.spotify.com/track/0VjIjW4GlUZAMYd2vXMi3b"
        )
        assertEquals("spotify:track:0VjIjW4GlUZAMYd2vXMi3b", handoff)
    }

    @Test
    fun buildPlaybackHandoffUrl_fallsBackToAmazonSearch() {
        val handoff = PlaylistUrlParser.buildPlaybackHandoffUrl(
            title = "Starboy",
            artist = "The Weeknd",
            source = MusicSource.AMAZON_MUSIC,
            sourceUri = null
        )
        assertTrue(handoff.startsWith("https://music.amazon.com/search/"))
        assertTrue("Starboy" in handoff)
    }
}
