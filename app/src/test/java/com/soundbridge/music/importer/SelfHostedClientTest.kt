package com.soundbridge.music.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfHostedClientTest {

    private val config = SubsonicServerConfig(
        serverUrl = "music.example.com",
        username = "alice",
        password = "secret"
    )

    @Test
    fun buildSubsonicUrl_normalizesHttpsAndComputesMd5Token() {
        val url = SelfHostedClient.buildSubsonicUrl(
            config = config,
            endpoint = "ping.view",
            salt = "12345678"
        )
        val expectedToken = SelfHostedClient.md5Hex("secret12345678")
        assertTrue(url.startsWith("https://music.example.com/rest/ping.view?"))
        assertTrue("u=alice" in url)
        assertTrue("t=$expectedToken" in url)
        assertTrue("s=12345678" in url)
        assertTrue("f=json" in url)
    }

    @Test
    fun isDirectAudioUrl_detectsStreamsAndRejectsWalledGardens() {
        assertTrue(PlaylistUrlParser.isDirectAudioUrl("https://cdn.example.com/tracks/ghost.mp3"))
        assertTrue(PlaylistUrlParser.isDirectAudioUrl("https://cdn.example.com/live/radio.m3u8?token=abc"))
        assertTrue(PlaylistUrlParser.isDirectAudioUrl("https://music.example.com/rest/stream.view?id=42&f=json"))
        assertFalse(PlaylistUrlParser.isDirectAudioUrl("https://music.amazon.in/user-playlists/abc"))
        assertFalse(PlaylistUrlParser.isDirectAudioUrl("https://open.spotify.com/track/123"))
        assertFalse(PlaylistUrlParser.isDirectAudioUrl("not-a-url"))
    }

    @Test
    fun parseSubsonicPlaylistsAndTracks_extractsMetadataAndStreamUrls() {
        val playlistsJson = """
            {
              "subsonic-response": {
                "status": "ok",
                "version": "1.16.1",
                "playlists": {
                  "playlist": [
                    { "id": "pl-1", "name": "Favorites", "songCount": 1 }
                  ]
                }
              }
            }
        """.trimIndent()
        val summaries = SelfHostedClient.parseSubsonicPlaylistsJson(playlistsJson)
        assertEquals(1, summaries.size)
        assertEquals("pl-1", summaries[0].id)
        assertEquals("Favorites", summaries[0].name)

        val tracksJson = """
            {
              "subsonic-response": {
                "status": "ok",
                "version": "1.16.1",
                "playlist": {
                  "id": "pl-1",
                  "name": "Favorites",
                  "entry": [
                    {
                      "id": "song-99",
                      "title": "Ghost",
                      "artist": "Diljit Dosanjh",
                      "album": "Ghost",
                      "duration": 165
                    }
                  ]
                }
              }
            }
        """.trimIndent()
        val tracks = SelfHostedClient.parseSubsonicPlaylistTracksJson(tracksJson, config)
        assertEquals(1, tracks.size)
        assertEquals("Ghost", tracks[0].title)
        assertEquals("Diljit Dosanjh", tracks[0].artist)
        assertEquals(165_000L, tracks[0].durationMs)
        assertEquals(MusicSource.STREAM, tracks[0].source)
        assertTrue(tracks[0].sourceUri?.contains("/rest/stream.view") == true)
        assertTrue(tracks[0].sourceUri?.contains("id=song-99") == true)
    }

    @Test(expected = IllegalStateException::class)
    fun parsePingVersion_throwsOnFailedSubsonicStatus() {
        val errJson = """
            {
              "subsonic-response": {
                "status": "failed",
                "error": { "code": 40, "message": "Wrong username or password" }
              }
            }
        """.trimIndent()
        SelfHostedClient.parsePingVersion(errJson)
    }
}
