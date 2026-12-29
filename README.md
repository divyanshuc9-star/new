# SoundBridge — Unified Android Music Player & Importer

SoundBridge is a native Android app (**Kotlin + Jetpack Compose + Material 3 + Media3/ExoPlayer + Room**) that lets you import playlists from **Spotify, Amazon Music, Apple Music, and YouTube Music**, auto-match them against local device audio files, and play them seamlessly with hybrid playback.

## How Cross-Platform Importing Works
Because Spotify and Amazon Music encrypt offline audio with DRM, third-party apps cannot copy raw audio files directly. SoundBridge handles this cleanly by:
1. **Importing playlists & track metadata** via:
   - **CSV / M3U / M3U8 / JSON** exports (supports Spotify/Exportify, Amazon Music, Apple Music, TuneMyMusic, and SoundBridge JSON)
   - **Streaming Playlist URLs** (auto-detects Spotify, Amazon Music, Apple Music, YouTube Music)
   - **Local Device Audio Scanning** (`MediaStore.Audio.Media` for MP3, FLAC, M4A, OGG, WAV)
2. **Fuzzy Local Matching** ([`TrackMatcher.kt`](app/src/main/java/com/soundbridge/music/importer/TrackMatcher.kt)): strips `(Remastered)`, `(feat. ...)`, and punctuation noise to match imported streaming tracks to your local audio files.
3. **Hybrid Playback** ([`HybridPlaybackController.kt`](app/src/main/java/com/soundbridge/music/player/HybridPlaybackController.kt)):
   - Plays local & matched tracks natively using **AndroidX Media3 (`ExoPlayer` + `MediaSessionService`)** with background playback.
   - Opens streaming-only tracks directly in **Spotify, Amazon Music, Apple Music, or YouTube Music** via deep-link intents (with HTTPS search fallback).

## Project Structure
```
app/src/main/java/com/soundbridge/music/
├── MainActivity.kt
├── SoundBridgeApplication.kt
├── data/
│   ├── Entities.kt              # Room entities: tracks, playlists, playlist_tracks
│   ├── SoundBridgeDao.kt        # Queries & local match updates
│   ├── SoundBridgeDatabase.kt   # Room DB singleton + TypeConverters
│   └── LibraryRepository.kt     # Orchestrates imports, MediaStore scan, matching & DB
├── importer/
│   ├── ImportModels.kt          # MusicSource, ImportedTrack, ImportedPlaylist, MatchResult
│   ├── PlaylistParsers.kt       # Pure Kotlin CSV, M3U/M3U8, JSON parsers
│   ├── PlaylistUrlParser.kt     # URL detector & deep-link handoff builder
│   ├── TrackMatcher.kt          # Fuzzy Levenshtein + token matcher
│   ├── LocalAudioScanner.kt     # Android MediaStore scanner
│   └── SpotifyConnector.kt      # Extension point for Spotify Web API / OAuth
├── player/
│   ├── PlaybackService.kt       # Media3 MediaSessionService
│   └── HybridPlaybackController.kt # Local playback vs external app handoff
└── ui/
    ├── MainViewModel.kt
    ├── SoundBridgeApp.kt        # Scaffold, Bottom Nav, Mini-Player, Now Playing sheet
    ├── theme/SoundBridgeTheme.kt
    └── screens/
        ├── Components.kt
        ├── LibraryScreen.kt
        ├── ImportScreen.kt
        └── PlaylistsScreen.kt
```

## Optional: Direct Spotify Web API OAuth
See [`SpotifyConnector.kt`](app/src/main/java/com/soundbridge/music/importer/SpotifyConnector.kt) to plug in your Spotify Developer Dashboard `clientId` and redirect URI (`soundbridge://callback`).

## Build & Test
Open this folder in **Android Studio (Ladybug or newer)** with JDK 17+ and Android SDK 35.
Or from the command line:
```bash
gradle testDebugUnitTest
gradle assembleDebug
```
