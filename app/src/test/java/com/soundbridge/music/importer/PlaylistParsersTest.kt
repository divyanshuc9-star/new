package com.soundbridge.music.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistParsersTest {

    @Test
    fun parseSpotifyExportifyCsv_extractsTracksAndSource() {
        val csv = """
            Track Name,Artist Name(s),Album Name,Duration (ms),ISRC,Track URI
            "Blinding Lights","The Weeknd","After Hours",200040,USUG11904158,spotify:track:0VjIjW4GlUZAMYd2vXMi3b
            "Starboy","The Weeknd;Daft Punk","Starboy",230453,USUG11600675,spotify:track:7MXVkk9YMctZqd1Srtv4MB
        """.trimIndent()

        val playlist = PlaylistParsers.parseCsv(csv, "Night Drive")
        assertEquals(MusicSource.SPOTIFY, playlist.source)
        assertEquals(2, playlist.tracks.size)
        assertEquals("Blinding Lights", playlist.tracks[0].title)
        assertEquals("The Weeknd", playlist.tracks[0].artist)
        assertEquals("USUG11904158", playlist.tracks[0].isrc)
        assertEquals(200040L, playlist.tracks[0].durationMs)
        assertEquals("The Weeknd, Daft Punk", playlist.tracks[1].artist)
    }

    @Test
    fun parseAmazonCsv_handlesMmSsDurationAndQuotedCommas() {
        val csv = """
            Title,Artist,Album,Duration,URL
            "Hello, World",Adele,25,4:55,https://music.amazon.com/tracks/B0012345
            "Believer",Imagine Dragons,Evolve,3:24,https://music.amazon.com/tracks/B0067890
        """.trimIndent()

        val playlist = PlaylistParsers.parseCsv(csv, "Amazon Favorites", MusicSource.AMAZON_MUSIC)
        assertEquals(2, playlist.tracks.size)
        assertEquals("Hello, World", playlist.tracks[0].title)
        assertEquals(295_000L, playlist.tracks[0].durationMs)
        assertEquals(MusicSource.AMAZON_MUSIC, playlist.tracks[0].source)
    }

    @Test
    fun parseM3u_parsesExtInfArtistTitleAndDuration() {
        val m3u = """
            #EXTM3U
            #EXTINF:200,The Weeknd - Blinding Lights
            /storage/emulated/0/Music/blinding_lights.mp3
            #EXTINF:185,Dua Lipa - Levitating
            content://media/external/audio/media/42
        """.trimIndent()

        val playlist = PlaylistParsers.parseM3u(m3u, "Roadtrip")
        assertEquals(2, playlist.tracks.size)
        assertEquals("The Weeknd", playlist.tracks[0].artist)
        assertEquals("Blinding Lights", playlist.tracks[0].title)
        assertEquals(200_000L, playlist.tracks[0].durationMs)
        assertEquals("content://media/external/audio/media/42", playlist.tracks[1].localContentUri)
    }

    @Test
    fun parseJson_parsesSpotifyShapedItemsArray() {
        val json = """
            {
              "name": "Discover Weekly",
              "source": "spotify",
              "items": [
                {
                  "track": {
                    "name": "Midnight City",
                    "artists": [{"name": "M83"}],
                    "album": {"name": "Hurry Up, We're Dreaming"},
                    "duration_ms": 243960,
                    "uri": "spotify:track:1eyzqe2QqGZUmfcPZtrIyt"
                  }
                }
              ]
            }
        """.trimIndent()

        val playlist = PlaylistParsers.parseJson(json, "Fallback")
        assertEquals("Discover Weekly", playlist.name)
        assertEquals(MusicSource.SPOTIFY, playlist.source)
        assertEquals(1, playlist.tracks.size)
        assertEquals("Midnight City", playlist.tracks[0].title)
        assertEquals("M83", playlist.tracks[0].artist)
        assertEquals("Hurry Up, We're Dreaming", playlist.tracks[0].album)
        assertTrue(playlist.tracks[0].sourceUri?.startsWith("spotify:track:") == true)
    }
}
