# Lumen

Flagship, zero-bloat, dual-mode Android video app written in Kotlin + Jetpack Compose, tuned for **Nothing Phone (4a)** (Snapdragon 7s Gen 4, 120Hz AMOLED, Android 17 / API 37) and **GOBOULT Z60** earbuds.

## Architecture

- `ui/player/` — Pure `#000000` AMOLED Local Player library (Continue Watching strip, MX-style Folder View, All Videos, Audio filter, Offline Downloads folder), Universal Downloader sheet, and shared `SurfaceView` 120Hz player.
- `ui/stream/` — Infuse / Apple TV–style `#000000` AMOLED Stream & Download Hub (Continue Watching hero backdrop, `Home`, `Movies`, `Series`, `Anime / K-Drama`, `Search`, detail pages with watched checkmarks, unified quality/language picker, sources manager).
- `engine/` — Shared Media3 (`ExoPlayer`) + Jellyfin FFmpeg audio decoder (`AC3`/`EAC3`/`DTS`/`TrueHD`/`FLAC`/`Opus`/`AAC`), HW-first decoding with one-tap `HW`/`SW` toggle and automatic SW fallback on error/audio loss/stutter, `DialogueBoostAudioProcessor` (soft compressor + 200% software gain), `BluetoothAudioMonitor` auto-pause, external `.srt`/`.ass`/`.vtt` parser with live sync offset (`+/- ms`), PiP, background audio `MediaSessionService`, and pure Kotlin `GestureMath`.
- `sources/` — Pluggable `StreamSourceProvider` interface supporting user-supplied TMDB v3 API key, direct HTTP/HTTPS & HLS/M3U8 master playlists, WebDAV / Open Directory listings, and Stremio-compatible JSON/add-on manifest URLs (zero hardcoded scrapers). Includes Hindi-Dubbed Priority and Smart 4K mobile-data filter.
- `downloads/` — Lazy `yt-dlp` (`youtubedl-android`) + FFmpeg muxing pipeline via WorkManager with pause/resume (`.part` continuation), auto-retry, Video/Audio (`M4A`/`Opus`/`MP3`) format picker, and automatic MediaStore hand-off into Side 1's **Offline Downloads** folder or **Audio** filter.
- `data/` — Separated Room databases (`lumen_player.db` and `lumen_stream.db`), DataStore preferences, MediaStore repository, and Hilt DI modules.
- `theme/` — Pure `#000000` AMOLED color tokens, tabular-number typography, 120Hz spring `MotionTokens`, automatic `PowerManager.isPowerSaveMode` simplified fallback, and strict global haptic suppression (`LocalHapticFeedback` disabled app-wide; ONLY video speed changes invoke `LocalSpeedChangeHaptics`).

## Cold Launch & External Player

- Defaults to **Player** mode with zero idle network calls.
- Disables splash animation via `installSplashScreen().setOnExitAnimationListener { it.remove() }`.
- Full `ACTION_VIEW` intent handling for video MIME types and HTTP/HTTPS stream URLs (reading `title`, `subs`, `subs.name`, `subtitles_location`, and `position` extras) for Stremio, browsers, and file managers.
- Full `ACTION_SEND` (`text/plain`) share-menu handling routing shared URLs straight into the Universal Downloader.

## Building

Run via GitHub Actions (`.github/workflows/build-apk.yml`) with `workflow_dispatch` or push to `main`. Targets `arm64-v8a` only with R8 full mode and resource shrinking enabled. Falls back to debug signing when no `KEYSTORE_BASE64` secret is set.
