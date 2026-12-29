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

    @Test
    fun parseM3u_stripsBomAndHandlesDecimalExtInfDuration() {
        val m3u = "\uFEFF#EXTM3U\n#EXTINF:200.45,The Weeknd - Blinding Lights\nhttps://music.amazon.in/tracks/B08XYZ123"
        val playlist = PlaylistParsers.parseM3u(m3u, "Amazon M3U")
        assertEquals(1, playlist.tracks.size)
        assertEquals("Blinding Lights", playlist.tracks[0].title)
        assertEquals("The Weeknd", playlist.tracks[0].artist)
        assertEquals(200_450L, playlist.tracks[0].durationMs)
        assertEquals(MusicSource.AMAZON_MUSIC, playlist.tracks[0].source)
        assertEquals(MusicSource.AMAZON_MUSIC, playlist.source)
    }

    @Test
    fun parseJson_stripsBomAndSupportsExtraShapesAndAmazonUriDetection() {
        val json = "\uFEFF" + """
            {
              "name": "Amazon Chill",
              "songs": [
                {
                  "songTitle": "Midnight Sky",
                  "artists": "Miley Cyrus",
                  "duration": "03:43.25",
                  "amazonUrl": "https://music.amazon.co.uk/tracks/B09ABC"
                }
              ]
            }
        """.trimIndent()

        val playlist = PlaylistParsers.parseJson(json, "Fallback")
        assertEquals("Amazon Chill", playlist.name)
        assertEquals(MusicSource.AMAZON_MUSIC, playlist.source)
        assertEquals(1, playlist.tracks.size)
        assertEquals("Midnight Sky", playlist.tracks[0].title)
        assertEquals("Miley Cyrus", playlist.tracks[0].artist)
        assertEquals(223_250L, playlist.tracks[0].durationMs)
        assertEquals(MusicSource.AMAZON_MUSIC, playlist.tracks[0].source)
    }

    @Test
    fun parseCsv_autoDetectsSemicolonAndTabDelimitersAndAmazonAliases() {
        val semiCsv = """
            Track Number;Song Name;Artist(s);Album;Duration (sec);ASIN
            1;Levitating;Dua Lipa;Future Nostalgia;203.8;B08675309
        """.trimIndent()
        val semiPlaylist = PlaylistParsers.parseCsv(semiCsv, "Semicolon Export")
        assertEquals(MusicSource.AMAZON_MUSIC, semiPlaylist.source)
        assertEquals(1, semiPlaylist.tracks.size)
        assertEquals("Levitating", semiPlaylist.tracks[0].title)
        assertEquals("Dua Lipa", semiPlaylist.tracks[0].artist)
        assertEquals(203_800L, semiPlaylist.tracks[0].durationMs)

        val tsv = "Track Number\tTrack Title\tPrimary Artist\tTime\tSource URL\n" +
            "1\tPeaches\tJustin Bieber\t3:18.50\thttps://music.amazon.com/tracks/B09XYZ"
        val tsvPlaylist = PlaylistParsers.parseByExtension(tsv, "export.tsv")
        assertEquals(1, tsvPlaylist.tracks.size)
        assertEquals("Peaches", tsvPlaylist.tracks[0].title)
        assertEquals("Justin Bieber", tsvPlaylist.tracks[0].artist)
        assertEquals(198_500L, tsvPlaylist.tracks[0].durationMs)
        assertEquals(MusicSource.AMAZON_MUSIC, tsvPlaylist.tracks[0].source)
    }

    @Test
    fun parseCsv_doesNotMatchTrackNumberAsTitle() {
        val csv = """
            Track Number,Track ID,Song Name,Artist Name
            1,TRK01,Night Changes,One Direction
        """.trimIndent()
        val playlist = PlaylistParsers.parseCsv(csv, "Aliases")
        assertEquals("Night Changes", playlist.tracks[0].title)
        assertEquals("One Direction", playlist.tracks[0].artist)
    }

    @Test
    fun parsePlainText_supportsNumberedHyphenAndByFormats() {
        val text = """
            # My Amazon Music playlist
            1. The Weeknd - Blinding Lights
            2) Dua Lipa - Levitating

            Bohemian Rhapsody by Queen
        """.trimIndent()
        val playlist = PlaylistParsers.parseByExtension(text, "notes.txt")
        assertEquals(MusicSource.AMAZON_MUSIC, playlist.source)
        assertEquals(3, playlist.tracks.size)
        assertEquals("Blinding Lights", playlist.tracks[0].title)
        assertEquals("The Weeknd", playlist.tracks[0].artist)
        assertEquals("Levitating", playlist.tracks[1].title)
        assertEquals("Dua Lipa", playlist.tracks[1].artist)
        assertEquals("Bohemian Rhapsody", playlist.tracks[2].title)
        assertEquals("Queen", playlist.tracks[2].artist)
    }
}
