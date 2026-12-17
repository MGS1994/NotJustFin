# NotJustFin for Android, Android TV & Google TV

Native Kotlin + Jetpack Compose (Material 3) client for **Jellyfin** and **SMB2/SMB3 network shares**, powered by **AndroidX Media3 ExoPlayer 1.6.1** (`OkHttpDataSource` + Jellyfin FFmpeg all-codec decoder).

## Key Capabilities
- **Dual-Source Streaming**: Connect to **Jellyfin** servers (Direct Play + negotiated HLS transcoding, Quick Connect, multi-profile), **SMB2/SMB3** network shares (`smbj` with 1 MB read-ahead and auto-reconnect), or **Both** in one unified library.
- **Zero-Key SMB Scraper**: Recursive folder indexing with automatic Cinemeta, TVMaze, IMDb Suggest, and Wikipedia lookups plus `.nfo` and local folder artwork fallback.
- **Universal Phone & 10-Foot TV UI**: Adaptive bottom dock on phones/tablets and D-pad navigation rail on Android TV / Google TV with `WatchNextPrograms` Play Next sync and display frame-rate matching.
- **Offline Downloads**: Download movies and episodes from Jellyfin or SMB shares with cached subtitles for offline playback on phones and tablets.

## Build the APK in Android Studio

1. Open the `android-app/` folder in **Android Studio** (Ladybug / Meerkat or newer).
2. Let Gradle sync dependencies (Android SDK 35, JDK 17).
3. Connect an Android phone, tablet, Android TV, or Google TV device/emulator and click **Run**, or choose **Build → Build Bundle(s) / APK(s) → Build APK(s)** to generate a standalone `.apk`.
