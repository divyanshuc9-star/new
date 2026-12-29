package com.soundbridge.music.importer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Configuration for a self-hosted Subsonic / OpenSubsonic compatible server
 * (e.g. Navidrome, Airsonic, Gonic, Ampache, Funkwhale).
 */
data class SubsonicServerConfig(
    val serverUrl: String,
    val username: String,
    val password: String,
    val clientName: String = "SoundBridge",
    val apiVersion: String = "1.16.1"
)

data class SubsonicPlaylistSummary(
    val id: String,
    val name: String,
    val songCount: Int
)

data class SelfHostedSyncResult(
    val serverVersion: String,
    val playlists: List<ImportedPlaylist>,
    val libraryTracks: List<ImportedTrack>
)

/**
 * Zero-dependency OpenSubsonic / Subsonic REST API client for self-hosted music streaming.
 * Uses standard salted MD5 token authentication (`t = md5(password + salt)`).
 * Credentials are never logged or committed.
 */
object SelfHostedClient {

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private val random = SecureRandom()

    fun generateSalt(length: Int = 8): String {
        val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
        return buildString(length) {
            repeat(length) { append(chars[random.nextInt(chars.length)]) }
        }
    }

    fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isBlank()) return ""
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) trimmed else "https://$trimmed"
    }

    fun buildSubsonicUrl(
        config: SubsonicServerConfig,
        endpoint: String,
        extraParams: Map<String, String> = emptyMap(),
        salt: String = generateSalt()
    ): String {
        val base = normalizeBaseUrl(config.serverUrl)
        val cleanEndpoint = endpoint.trimStart('/')
        val token = md5Hex(config.password + salt)

        val params = LinkedHashMap<String, String>()
        params["u"] = config.username
        params["t"] = token
        params["s"] = salt
        params["v"] = config.apiVersion
        params["c"] = config.clientName
        params["f"] = "json"
        params.putAll(extraParams)

        val query = params.entries.joinToString("&") { (k, v) ->
            "${enc(k)}=${enc(v)}"
        }
        return "$base/rest/$cleanEndpoint?$query"
    }

    fun buildStreamUrl(
        config: SubsonicServerConfig,
        songId: String,
        salt: String = generateSalt()
    ): String = buildSubsonicUrl(
        config = config,
        endpoint = "stream.view",
        extraParams = mapOf("id" to songId),
        salt = salt
    )

    suspend fun syncServer(config: SubsonicServerConfig): SelfHostedSyncResult =
        withContext(Dispatchers.IO) {
            val base = normalizeBaseUrl(config.serverUrl)
            require(base.isNotBlank()) { "Enter your server URL first." }
            require(config.username.isNotBlank()) { "Enter your server username." }
            require(config.password.isNotBlank()) { "Enter your server password." }

            // 1. Ping server & verify credentials
            val pingJson = httpGet(buildSubsonicUrl(config, "ping.view"))
            val serverVersion = parsePingVersion(pingJson)

            // 2. Fetch playlists and their tracks
            val playlistsJson = httpGet(buildSubsonicUrl(config, "getPlaylists.view"))
            val summaries = parseSubsonicPlaylistsJson(playlistsJson)

            val playlists = mutableListOf<ImportedPlaylist>()
            for (summary in summaries) {
                val detailJson = httpGet(
                    buildSubsonicUrl(config, "getPlaylist.view", mapOf("id" to summary.id))
                )
                val tracks = parseSubsonicPlaylistTracksJson(detailJson, config)
                if (tracks.isNotEmpty()) {
                    playlists += ImportedPlaylist(
                        name = summary.name,
                        description = "Self-hosted playlist from $base",
                        source = MusicSource.STREAM,
                        sourceUrl = base,
                        tracks = tracks
                    )
                }
            }

            // 3. Also fetch up to 200 library songs via search3 (fallback to getRandomSongs)
            val libraryTracks = runCatching {
                val searchJson = httpGet(
                    buildSubsonicUrl(
                        config,
                        "search3.view",
                        mapOf("query" to "", "songCount" to "200", "albumCount" to "0", "artistCount" to "0")
                    )
                )
                parseSubsonicSearchSongsJson(searchJson, config)
            }.getOrDefault(emptyList()).ifEmpty {
                runCatching {
                    val randomJson = httpGet(
                        buildSubsonicUrl(config, "getRandomSongs.view", mapOf("size" to "100"))
                    )
                    parseSubsonicRandomSongsJson(randomJson, config)
                }.getOrDefault(emptyList())
            }

            SelfHostedSyncResult(
                serverVersion = serverVersion,
                playlists = playlists,
                libraryTracks = libraryTracks
            )
        }

    fun parsePingVersion(json: String): String {
        val root = extractSubsonicResponse(json)
        return root.optString("version").ifBlank { "unknown" }
    }

    fun parseSubsonicPlaylistsJson(json: String): List<SubsonicPlaylistSummary> {
        val root = extractSubsonicResponse(json)
        val arr = root.optJSONObject("playlists")?.optJSONArray("playlist") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val name = obj.optString("name").trim()
                if (id.isNotBlank() && name.isNotBlank()) {
                    add(SubsonicPlaylistSummary(id, name, obj.optInt("songCount", 0)))
                }
            }
        }
    }

    fun parseSubsonicPlaylistTracksJson(json: String, config: SubsonicServerConfig): List<ImportedTrack> {
        val root = extractSubsonicResponse(json)
        val entries = root.optJSONObject("playlist")?.optJSONArray("entry") ?: JSONArray()
        return parseSongArray(entries, config)
    }

    fun parseSubsonicSearchSongsJson(json: String, config: SubsonicServerConfig): List<ImportedTrack> {
        val root = extractSubsonicResponse(json)
        val songs = root.optJSONObject("searchResult3")?.optJSONArray("song") ?: JSONArray()
        return parseSongArray(songs, config)
    }

    fun parseSubsonicRandomSongsJson(json: String, config: SubsonicServerConfig): List<ImportedTrack> {
        val root = extractSubsonicResponse(json)
        val songs = root.optJSONObject("randomSongs")?.optJSONArray("song") ?: JSONArray()
        return parseSongArray(songs, config)
    }

    private fun parseSongArray(arr: JSONArray, config: SubsonicServerConfig): List<ImportedTrack> =
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val title = obj.optString("title").trim()
                if (id.isBlank() || title.isBlank()) continue
                val artist = obj.optString("artist").trim().ifBlank { "Unknown Artist" }
                val album = obj.optString("album").trim()
                val durationMs = obj.optLong("duration", 0L).coerceAtLeast(0L) * 1000L
                add(
                    ImportedTrack(
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = durationMs,
                        source = MusicSource.STREAM,
                        sourceUri = buildStreamUrl(config, id)
                    )
                )
            }
        }

    private fun extractSubsonicResponse(json: String): JSONObject {
        val wrapper = JSONObject(json)
        val resp = wrapper.optJSONObject("subsonic-response")
            ?: throw IllegalStateException("Server did not return a valid Subsonic JSON response.")
        val status = resp.optString("status")
        if (status.equals("failed", ignoreCase = true)) {
            val errorMsg = resp.optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() }
                ?: "Authentication or server error"
            throw IllegalStateException("Subsonic error: $errorMsg")
        }
        return resp
    }

    private fun httpGet(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("Server returned HTTP $code.")
            }
            body
        } finally {
            conn.disconnect()
        }
    }

    private fun enc(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())
}
