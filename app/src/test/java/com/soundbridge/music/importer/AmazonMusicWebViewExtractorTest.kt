package com.soundbridge.music.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmazonMusicWebViewExtractorTest {

    @Test
    fun parseExtractorJson_unwrapsQuotedEvaluateJavascriptResult() {
        val raw = "\"{\\\"url\\\":\\\"https://music.amazon.in/user-playlists/abc\\\",\\\"title\\\":\\\"My Chill Mix\\\",\\\"tracks\\\":[{\\\"title\\\":\\\"Blinding Lights\\\",\\\"artist\\\":\\\"The Weeknd\\\",\\\"album\\\":\\\"After Hours\\\",\\\"duration\\\":\\\"3:20\\\",\\\"url\\\":\\\"https://music.amazon.in/tracks/B01\\\"},{\\\"title\\\":\\\"Starboy\\\",\\\"artist\\\":\\\"The Weeknd\\\",\\\"album\\\":\\\"\\\",\\\"duration\\\":\\\"3:50\\\",\\\"url\\\":\\\"\\\"}]}\""

        val playlist = AmazonMusicWebViewExtractor.parseExtractorJson(raw, "https://music.amazon.in/fallback")
        assertNotNull(playlist)
        assertEquals("My Chill Mix", playlist!!.name)
        assertEquals(MusicSource.AMAZON_MUSIC, playlist.source)
        assertEquals("https://music.amazon.in/user-playlists/abc", playlist.sourceUrl)
        assertEquals(2, playlist.tracks.size)
        assertEquals("Blinding Lights", playlist.tracks[0].title)
        assertEquals("The Weeknd", playlist.tracks[0].artist)
        assertEquals("After Hours", playlist.tracks[0].album)
        assertEquals(200_000L, playlist.tracks[0].durationMs)
        assertEquals(230_000L, playlist.tracks[1].durationMs)
    }

    @Test
    fun parseExtractorJson_handlesNullAndBlankResults() {
        assertNull(AmazonMusicWebViewExtractor.parseExtractorJson(null, "https://music.amazon.in/"))
        assertNull(AmazonMusicWebViewExtractor.parseExtractorJson("null", "https://music.amazon.in/"))
        assertNull(AmazonMusicWebViewExtractor.parseExtractorJson("", "https://music.amazon.in/"))
    }

    @Test
    fun parseExtractorJson_handlesEmptyTracksArray() {
        val raw = """{"url":"https://music.amazon.in/user-playlists/empty","title":"Empty List","tracks":[]}"""
        val playlist = AmazonMusicWebViewExtractor.parseExtractorJson(raw, "https://music.amazon.in/")
        assertNotNull(playlist)
        assertEquals("Empty List", playlist!!.name)
        assertTrue(playlist.tracks.isEmpty())
    }
}
