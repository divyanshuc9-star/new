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

    @Test
    fun parseAmazonMusicUrls_supportsRegionalDomainsLocaleAndEntityTypes() {
        val ukAlbum = PlaylistUrlParser.parse("https://music.amazon.co.uk/albums/B08EXAMPLE?ref=dm_sh")
        assertEquals(MusicSource.AMAZON_MUSIC, ukAlbum.source)
        assertEquals("album", ukAlbum.entityType)
        assertEquals("B08EXAMPLE", ukAlbum.entityId)

        val deTrack = PlaylistUrlParser.parse("https://music.amazon.de/tracks/B09TRACK1")
        assertEquals(MusicSource.AMAZON_MUSIC, deTrack.source)
        assertEquals("track", deTrack.entityType)
        assertEquals("B09TRACK1", deTrack.entityId)

        val localePlaylist = PlaylistUrlParser.parse("https://music.amazon.com/es-us/playlists/B07LOCALE9")
        assertEquals(MusicSource.AMAZON_MUSIC, localePlaylist.source)
        assertEquals("playlist", localePlaylist.entityType)
        assertEquals("B07LOCALE9", localePlaylist.entityId)

        val jpCatalog = PlaylistUrlParser.parse("https://music.amazon.co.jp/catalog/B01CAT123")
        assertEquals(MusicSource.AMAZON_MUSIC, jpCatalog.source)
        assertEquals("catalog", jpCatalog.entityType)
        assertEquals("B01CAT123", jpCatalog.entityId)
    }

    @Test
    fun parseAmazonShortLinks_detectsAmazonMusic() {
        val amznTo = PlaylistUrlParser.parse("https://amzn.to/3AbCdEf")
        assertEquals(MusicSource.AMAZON_MUSIC, amznTo.source)
        assertEquals("3AbCdEf", amznTo.entityId)

        val amznEu = PlaylistUrlParser.parse("https://amzn.eu/d/xyz987")
        assertEquals(MusicSource.AMAZON_MUSIC, amznEu.source)

        val aCo = PlaylistUrlParser.parse("https://a.co/abc123")
        assertEquals(MusicSource.AMAZON_MUSIC, aCo.source)
        assertEquals("abc123", aCo.entityId)
    }

    @Test
    fun buildPlaybackHandoffUrl_preservesPreferredRegionalAmazonHost() {
        val handoff = PlaylistUrlParser.buildPlaybackHandoffUrl(
            title = "Kesariya",
            artist = "Arijit Singh",
            source = MusicSource.AMAZON_MUSIC,
            sourceUri = null,
            preferredHost = "music.amazon.in"
        )
        assertTrue(handoff.startsWith("https://music.amazon.in/search/"))
        assertTrue("Kesariya" in handoff)
    }
}
