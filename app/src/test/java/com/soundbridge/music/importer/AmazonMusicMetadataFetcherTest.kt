package com.soundbridge.music.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmazonMusicMetadataFetcherTest {

    @Test
    fun parseHtml_extractsMusicPlaylistFromJsonLdAndOgTitle() {
        val html = """
            <!doctype html>
            <html>
              <head>
                <meta property="og:title" content="Workout Hits - Amazon Music" />
                <meta property="og:description" content="High energy tracks" />
                <script type="application/ld+json">
                  {
                    "@context": "https://schema.org",
                    "@type": "MusicPlaylist",
                    "name": "Workout Hits",
                    "track": {
                      "@type": "ItemList",
                      "itemListElement": [
                        {
                          "@type": "ListItem",
                          "position": 1,
                          "item": {
                            "@type": "MusicRecording",
                            "name": "Blinding Lights",
                            "byArtist": { "@type": "MusicGroup", "name": "The Weeknd" },
                            "inAlbum": { "@type": "MusicAlbum", "name": "After Hours" },
                            "duration": "PT3M20S",
                            "isrcCode": "USUG11904158",
                            "url": "/tracks/B08XYZ1"
                          }
                        },
                        {
                          "@type": "MusicRecording",
                          "name": "Believer",
                          "byArtist": ["Imagine Dragons"],
                          "duration": "PT3M24.5S"
                        }
                      ]
                    }
                  }
                </script>
              </head>
              <body></body>
            </html>
        """.trimIndent()

        val result = AmazonMusicMetadataFetcher.parseHtml(html, "https://music.amazon.in/user-playlists/abc123")
        assertTrue(result.warnings.isEmpty())
        val playlist = result.playlist
        assertNotNull(playlist)
        assertEquals("Workout Hits", playlist!!.name)
        assertEquals("High energy tracks", playlist.description)
        assertEquals(MusicSource.AMAZON_MUSIC, playlist.source)
        assertEquals(2, playlist.tracks.size)

        assertEquals("Blinding Lights", playlist.tracks[0].title)
        assertEquals("The Weeknd", playlist.tracks[0].artist)
        assertEquals("After Hours", playlist.tracks[0].album)
        assertEquals(200_000L, playlist.tracks[0].durationMs)
        assertEquals("USUG11904158", playlist.tracks[0].isrc)
        assertEquals("https://music.amazon.in/tracks/B08XYZ1", playlist.tracks[0].sourceUri)

        assertEquals("Believer", playlist.tracks[1].title)
        assertEquals("Imagine Dragons", playlist.tracks[1].artist)
        assertEquals(204_500L, playlist.tracks[1].durationMs)
    }

    @Test
    fun parseHtml_extractsMusicAlbumFromGraph() {
        val html = """
            <html>
              <head>
                <title>Random Access Memories | Amazon Music</title>
                <script type="application/ld+json">
                  {
                    "@context": "https://schema.org",
                    "@graph": [
                      {
                        "@type": "MusicAlbum",
                        "name": "Random Access Memories",
                        "byArtist": { "name": "Daft Punk" },
                        "track": [
                          { "@type": "MusicRecording", "name": "Get Lucky", "duration": "PT4M8S" }
                        ]
                      }
                    ]
                  }
                </script>
              </head>
            </html>
        """.trimIndent()

        val result = AmazonMusicMetadataFetcher.parseHtml(html, "https://music.amazon.com/albums/B00RAM")
        val playlist = result.playlist
        assertNotNull(playlist)
        assertEquals("Random Access Memories", playlist!!.name)
        assertEquals(1, playlist.tracks.size)
        assertEquals("Get Lucky", playlist.tracks[0].title)
        assertEquals("Daft Punk", playlist.tracks[0].artist)
        assertEquals("Random Access Memories", playlist.tracks[0].album)
        assertEquals(248_000L, playlist.tracks[0].durationMs)
    }

    @Test
    fun parseIsoDurationMs_parsesHoursMinutesAndSeconds() {
        assertEquals(45_000L, AmazonMusicMetadataFetcher.parseIsoDurationMs("PT45S"))
        assertEquals(225_000L, AmazonMusicMetadataFetcher.parseIsoDurationMs("PT3M45S"))
        assertEquals(3_723_000L, AmazonMusicMetadataFetcher.parseIsoDurationMs("PT1H2M3S"))
        assertEquals(195_500L, AmazonMusicMetadataFetcher.parseIsoDurationMs("PT3M15.5S"))
    }

    @Test
    fun parseHtml_returnsHelpfulFallbackWarningWhenNoTracksEmbedded() {
        val jsOnlyHtml = """
            <html>
              <head><meta property="og:title" content="My Private Playlist on Amazon Music" /></head>
              <body><div id="root">Loading...</div></body>
            </html>
        """.trimIndent()

        val result = AmazonMusicMetadataFetcher.parseHtml(jsOnlyHtml, "https://music.amazon.in/user-playlists/priv")
        assertNull(result.playlist)
        assertTrue(result.warnings.isNotEmpty())
        val warning = result.warnings.first()
        assertTrue("My Private Playlist" in warning)
        assertTrue("CSV" in warning && "M3U" in warning && "JSON" in warning)
    }

    @Test
    fun parseHtml_returnsFallbackOnEmptyHtml() {
        val result = AmazonMusicMetadataFetcher.parseHtml("", "https://music.amazon.com/playlists/empty")
        assertNull(result.playlist)
        assertTrue(result.warnings.isNotEmpty())
    }
}
