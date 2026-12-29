package com.soundbridge.music.importer

/**
 * Extension point for integrating official streaming SDKs / Web APIs.
 *
 * To enable direct Spotify OAuth playlist sync and playback control:
 * 1. Register an app at https://developer.spotify.com/dashboard
 * 2. Set your redirect URI to `soundbridge://callback`
 * 3. Add the Spotify Android App Remote AAR dependency in `app/build.gradle.kts`
 * 4. Implement [fetchUserPlaylists] using Spotify Web API (`GET /v1/me/playlists`).
 */
interface StreamingConnector {
    val source: MusicSource
    fun isConfigured(): Boolean
    suspend fun fetchUserPlaylists(accessToken: String): List<ImportedPlaylist>
}

class SpotifyConnector(
    private val clientId: String = "",
    private val redirectUri: String = "soundbridge://callback"
) : StreamingConnector {
    override val source: MusicSource = MusicSource.SPOTIFY

    override fun isConfigured(): Boolean = clientId.isNotBlank()

    override suspend fun fetchUserPlaylists(accessToken: String): List<ImportedPlaylist> {
        check(isConfigured()) {
            "Spotify Client ID is not configured. Use CSV/JSON/URL import or configure OAuth in SpotifyConnector."
        }
        // Hook in OkHttp / Retrofit calls to https://api.spotify.com/v1/me/playlists here.
        return emptyList()
    }
}
