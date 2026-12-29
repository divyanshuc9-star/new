# SoundBridge — Unified Android Music Player & Amazon Music Importer

SoundBridge is a native Android app (**Kotlin + Jetpack Compose + Material 3 + Media3/ExoPlayer + Room**) that lets you import playlists from **Amazon Music, Spotify, Apple Music, and YouTube Music**, auto-match (or manually link) them against local audio files on your phone, and play them continuously with **AndroidX Media3**.

## Importing an Amazon Music Playlist & Playing Locally
Because Amazon Music and Spotify encrypt offline audio with DRM, third-party apps cannot extract raw encrypted audio files directly. SoundBridge handles this cleanly:

1. **Share directly from Amazon Music (`ACTION_SEND`)** or paste a public URL (`music.amazon.com`, `.in`, `.co.uk`, `amzn.to`, `amzn.eu`, `a.co`) in the **Import** tab. SoundBridge fetches public OpenGraph / JSON-LD metadata when available.
2. **Paste a Tracklist** (`Artist - Title`, numbered lists, CSV/TSV, M3U/M3U8, or JSON) — ideal for private Amazon Music playlists.
3. **Import a Playlist File** (`.csv`, `.tsv`, `.m3u`, `.m3u8`, `.json`, `.txt` via file picker or **Share Sheet** / **Open With**), including exports from TuneMyMusic, Soundiiz, and Exportify.
4. **Scan Local Audio** (`MediaStore.Audio.Media` for MP3, FLAC, M4A, OGG, WAV). SoundBridge matches imported tracks automatically via ISRC, normalized `(title, artist)`, and fuzzy Levenshtein matching.
5. **Play Locally as a Queue**: Open the **Playlists** tab and tap **Play Local** to play every matched song continuously with lock-screen / notification controls, **Skip Previous / Next**, and smooth seeking.
   - For any unmatched track, tap the **Link** icon to manually choose a local audio file on your phone, or tap **Open in Amazon** to launch it in Amazon Music (preserving your regional domain).

## Project Structure
```
app/src/main/java/com/soundbridge/music/
├── MainActivity.kt              # Share Sheet (ACTION_SEND / ACTION_VIEW) & edge-to-edge host
├── SoundBridgeApplication.kt
├── data/
│   ├── Entities.kt              # Room entities & ordered PlaylistWithTracks
│   ├── SoundBridgeDao.kt        # Queries, local match/unlink, metadata enrichment
│   ├── SoundBridgeDatabase.kt   # Room DB singleton + TypeConverters
│   └── LibraryRepository.kt     # Orchestrates imports, URL fetch, MediaStore scan & DB
├── importer/
│   ├── ImportModels.kt          # MusicSource, ImportedTrack, ImportedPlaylist, MatchResult
│   ├── PlaylistParsers.kt       # BOM-safe CSV/TSV, M3U/M3U8, JSON, and plain-text parsers
│   ├── PlaylistUrlParser.kt     # Regional Amazon Music URL detector & handoff builder
│   ├── AmazonMusicMetadataFetcher.kt # Best-effort public HTML/OpenGraph/JSON-LD fetcher
│   ├── TrackMatcher.kt          # ISRC, exact, and fuzzy Levenshtein + token matcher
│   ├── LocalAudioScanner.kt     # Hardened Android MediaStore scanner
│   └── SpotifyConnector.kt      # Extension point for Spotify Web API / OAuth
├── player/
│   ├── PlaybackService.kt       # Media3 MediaSessionService with session activity
│   └── HybridPlaybackController.kt # Local Media3 queue playback + external app handoff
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

## Install on Your Phone (GitHub Actions APK)
Every push to `main` builds the debug APK via `.github/workflows/build-apk.yml`:
1. Open the repository's **Actions** tab on GitHub.
2. Select the latest successful **Build Debug APK** run.
3. Download the **`SoundBridge-debug-apk`** artifact and unzip `app-debug.apk`.
4. Transfer/open it on your Android phone to install (allow "Install unknown apps" if prompted).

## Local Build & Test
Open this folder in **Android Studio (Ladybug or newer)** with JDK 17+ and Android SDK 35, or run:
```bash
gradle testDebugUnitTest
gradle assembleDebug
```
