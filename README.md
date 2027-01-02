<!-- AUTO_VERSION_START -->
# NotJustFin (v0.47.0)
<!-- AUTO_VERSION_END -->

[![Latest Release](https://img.shields.io/github/v/release/MGS1994/NotJustFin?style=flat-square&color=f59e0b&label=Release)](https://github.com/MGS1994/NotJustFin/releases/latest)
[![Android APK Build](https://img.shields.io/github/actions/workflow/status/MGS1994/NotJustFin/build-android-apk.yml?branch=main&style=flat-square&label=Android%20APK)](https://github.com/MGS1994/NotJustFin/actions/workflows/build-android-apk.yml)
![Android](https://img.shields.io/badge/Android-8.0%2B%20%7C%20Kotlin%20%7C%20Media3-3ddc84?style=flat-square&logo=android&logoColor=white)
![Android TV & Google TV](https://img.shields.io/badge/Android%20TV%20%26%20Google%20TV-Leanback%20%7C%20Play%20Next-f59e0b?style=flat-square&logo=android&logoColor=white)

<!-- AUTO_DESCRIPTION_START -->
A modern, fluid **Jellyfin** & **Nova-style SMB** cinema streaming client (**v0.47.0**) built natively for **Android, Android TV & Google TV** (Kotlin, Jetpack Compose, Media3 ExoPlayer + Jellyfin FFmpeg all-codec decoder + SMB2/SMB3).
<!-- AUTO_DESCRIPTION_END -->

---

## Download

<!-- AUTO_DOWNLOAD_START -->
- **Latest Universal APK (v0.47.0)**: [Download NotJustFin-v0.47.0.apk](https://github.com/MGS1994/NotJustFin/releases/download/v0.47.0/NotJustFin-v0.47.0.apk) _(Android Phones, Tablets, Android TV & Google TV)_
- **All Releases & History**: [View GitHub Releases](https://github.com/MGS1994/NotJustFin/releases)
<!-- AUTO_DOWNLOAD_END -->

> **Sideloading & Play Protect Note**: Because NotJustFin is distributed directly via GitHub Releases rather than the Play Store, Android may prompt you to allow **"Install unknown apps"** for your browser/file manager or display a Google Play Protect notice for unrecognized developers. Choose **More details → Install anyway** to install, and use NotJustFin's built-in **Check for Updates** afterwards for seamless signed in-place upgrades.

---

## Latest Release Notes

<!-- AUTO_RELEASE_NOTES_START -->
### v0.47.0 (2027-01-02)
- feat(v0.47.0): remote subtitle search, episode/season watched toggles, trailer button, and ViewModel split (`5fca812`)

_Latest update: feat(v0.47.0): remote subtitle search, episode/season watched toggles, trailer button, and ViewModel split. See [CHANGELOG.md](CHANGELOG.md) for full release history._
<!-- AUTO_RELEASE_NOTES_END -->

---

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/search.jpg" width="210" alt="Search and Genre Filtering" /><br /><sub><b>Search &amp; Genre Filters</b></sub></td>
    <td align="center"><img src="docs/screenshots/series.jpg" width="210" alt="Series Library" /><br /><sub><b>Series Library</b></sub></td>
    <td align="center"><img src="docs/screenshots/sources-and-tailscale.jpg" width="210" alt="Sources and Tailscale Failover" /><br /><sub><b>Sources &amp; Tailscale Failover</b></sub></td>
    <td align="center"><img src="docs/screenshots/sync-and-backup.jpg" width="210" alt="SMB Watch Sync and Encrypted Backup" /><br /><sub><b>Watch Sync &amp; Backups</b></sub></td>
  </tr>
</table>

---

## Privacy & Security

- **Zero Telemetry or Tracking**: NotJustFin includes no analytics SDKs, crash-reporting beacons, ads, or third-party tracking servers.
- **Direct Connections Only**: All media streaming, browsing, and sync traffic goes **directly** between your Android device and your Jellyfin server or local LAN SMB shares—never through a cloud proxy or relay.
- **Encrypted Credential Storage (AES-256-GCM)**: Jellyfin access tokens, multi-profile sessions, and SMB share passwords are stored locally on-device using AndroidX `EncryptedSharedPreferences` backed by AES-256-GCM hardware/keystore encryption.
- **Local On-Device SMB Catalog**: Scraped SMB metadata, cached folder artwork, and local resume/watched/favorites state live exclusively in an on-device SQLite database. When scraping SMB folders without local `.nfo` or poster files, NotJustFin queries free public read-only catalog endpoints (**Cinemeta**, **TVMaze**, **IMDb Suggest**, and **Wikipedia**) using only the parsed movie or series title—no API keys or accounts required.

See the full [Privacy Policy](PRIVACY_POLICY.md) for complete details.

---

## Requirements & Source Modes

NotJustFin runs on **Android 8.0 (API 26) or newer** across phones, tablets, Android TV, and Google TV.

| Capability | Jellyfin Server | SMB2/SMB3 Shares | Offline Downloads |
| :--- | :--- | :--- | :--- |
| **Network Requirement** | Local LAN (`http://`) or remote (`https://`) Jellyfin 10.9+ | Home Wi-Fi / LAN with SMB2 or SMB3 share (Windows, NAS, Samba) | None after download (100% offline playback) |
| **Authentication** | Username/Password or Quick Connect (multi-profile supported) | Username/Password, Domain, or Guest/Anonymous | Uses existing Jellyfin or SMB source at download time |
| **Streaming & Playback** | Direct Play (with Direct Play Only toggle) + server-negotiated HLS transcoding | Direct seekable SMB2/SMB3 streaming (1 MB read-ahead + auto-reconnect) | Direct local file playback with Media3 + FFmpeg decoder |
| **Metadata & Artwork** | Provided directly by your Jellyfin server | Zero-key scraper (Cinemeta, TVMaze, IMDb Suggest, Wikipedia) + `.nfo` & local artwork | Cached title metadata, artwork & text subtitles stored locally |
| **Watch Progress & Subtitles** | Synced live with Jellyfin + server/embedded subtitles | Saved locally in SQLite + auto-loaded sibling/`Subs/` subtitles | Saved locally in SQLite + downloaded/embedded subtitles |
| **Supported Devices** | Phones, Tablets, Android TV & Google TV | Phones, Tablets, Android TV & Google TV | Phones & Tablets |

---

## Quick-Start Guide (Jellyfin & SMB)

### 1. Choose Your Source Mode
On first launch, choose how you want to stream in NotJustFin:
- **Jellyfin Server** — Stream from your self-hosted Jellyfin server with watch sync.
- **SMB Network Shares** — Stream directly from Windows PCs, NAS boxes, or Samba shares with Nova-style zero-key poster scraping and raw folder browsing.
- **Both (Jellyfin + SMB)** — Combine both libraries into one unified cinema home screen with quick `All / Jellyfin / SMB` filtering.

You can switch modes or add/remove sources anytime from the top-right **Account / Sources** icon.

### 2. Connect a Jellyfin Server
1. Enter your local LAN URL (e.g. `http://192.168.1.10:8096`) or remote `https://` address.
2. Sign in with your username/password or switch to **Quick Connect** to approve from another logged-in Jellyfin device.

### 3. Connect SMB Shares & Auto-Scrape Your Library (Zero API Keys Required)
1. Open the **Folders** tab (or complete the SMB setup screen on first launch).
2. Tap **Scan LAN** to auto-discover Windows PCs and NAS devices on your Wi-Fi, or tap **+** to enter a host/IP, share name (e.g. `Movies` or `Media`), and login (or enable **Guest / Anonymous**).
3. Tap a connected share to browse folders and play any video directly—adjacent `.srt`, `.ass`, `.ssa`, and `.vtt` subtitles (including `Subs/` subfolders) load automatically.
4. To populate the **Movies** and **Series** shelves with HD posters, backdrops, cast, ratings, and episode thumbnails, open a folder and tap **Index & Scrape This Folder** (`Auto-Detect`, `Movies Only`, or `TV Shows Only`).
5. **No API keys needed** — NotJustFin automatically fetches posters, backdrops, overviews, cast, and episode details using free public catalogs (**Cinemeta**, **TVMaze**, **IMDb Suggest**, and **Wikipedia**), with automatic local `.nfo` and folder artwork (`poster.jpg`, `folder.jpg`, `fanart.jpg`) fallback. Already-indexed items missing posters refresh automatically on app launch.
6. If any movie or TV show matches the wrong title, open its detail screen and tap **Fix Match** to search and select the exact match with poster previews.

---

## Features

### Native Android, Android TV & Google TV App (`android-app/`)
- **Single Universal APK (Phones, Tablets, Android TV & Google TV)** — Automatically adapts between a floating glass bottom dock on phones and a 10-foot **left navigation rail** with Cinema Amber D-pad focus rings on TVs.
- **Native Android TV & Google TV Experience** — Dedicated 16:9 TV launcher banner, **Quick Connect** default Jellyfin sign-in on TV (no remote typing), full hardware TV remote player controls (`OK`/Play-Pause, `Left`/`Right` `-10s`/`+30s` seek, `Up`/`Down` HUD & drawers, `Next` episode), and automatic **Google TV Play Next** home screen row sync with deep-link playback.
- **Dual-Source Setup (Jellyfin, SMB, or Both)** — First-launch 3-option mode picker to use **Jellyfin**, **Nova-style SMB2/SMB3 Network Shares**, or **Both** unified in one library (switchable anytime in Settings).
- **Nova-Style SMB2/SMB3 Player & Zero-Key Scraper** — Automatic local Wi-Fi network scan (NSD + LAN port-445) & manual share setup, raw folder browser, recursive folder indexing with automatic zero-API-key online poster/backdrop/cast/episode scraping (**Cinemeta**, **TVMaze**, **IMDb Suggest**, **Wikipedia**) + local `.nfo`/artwork fallback, automatic launch backfill for missing posters, key-free **Fix Match**, auto-loaded `.srt`/`.ass`/`.ssa`/`.vtt` subtitles from SMB folders, and local SQLite resume/watched tracking.
- **Modern Fluid Cinema UI & Rich Media Badges** — True edge-to-edge transparent system bars, swipeable full-bleed hero carousel, crisp **4K / 1080p**, **Dolby Vision / HDR10+ / HDR10 / HLG**, and **Dolby Atmos / Dolby Digital+ / TrueHD / DTS-HD MA** badges on Movies, Series, and Episode rows, spring press/focus physics, and 150 MB Coil disk/memory artwork cache.
- **In-App Automatic Updates** — Automatically checks GitHub Releases on launch (and on-demand in Settings), verifies APK signature compatibility, downloads the latest R8-minified APK with live progress inside the app, and launches Android's native installer directly.
- **Multi-Server & Multi-Profile Switching** — Save multiple Jellyfin servers and user accounts in encrypted storage, switch profiles in one tap, or add new accounts anytime from Sources & Account.
- **Offline Video Downloads (Phones & Tablets)** — Download movies and individual episodes from either Jellyfin or local SMB2/SMB3 shares with cached offline subtitles, live progress indicators, a dedicated Offline Downloads hub with storage readout, and automatic local playback.
- **All-Codec Cinema Player (Media3 ExoPlayer + Jellyfin FFmpeg)**
  - Hardware acceleration + bundled FFmpeg decoder fallback (with automatic decoder-error recovery & manual FFmpeg priority toggle) for AC3, E-AC3, Atmos, DTS, DTS-HD, TrueHD, FLAC, Opus, Vorbis, HEVC, Dolby Vision, VP9, and AV1
  - Resilient seekable SMB2/SMB3 streaming (1 MB read-ahead buffer + transparent auto-reconnect + tuned 60s high-bitrate buffering) and Jellyfin Direct Play (with Direct Play Only mode + external player option) + automatic HLS transcode fallback
  - **Subtitle Styling & Live Sync Delay** — Customize text size (`Small`–`XL`), color (`White`, `Amber`, `Yellow`, `Cyan`), background (`None`, `Frosted`, `Solid`), vertical position, and live `±250ms` timing offset (`±10s`) with zero rebuffering
  - **Skip Intro, Skip Recap & Skip Credits** — Uses Jellyfin 10.10+ `/MediaSegments` with automatic chapter-title fallback plus optional Auto-Skip Intro
  - **Auto-Play Next Episode Countdown** — Animated 10-second Up Next card with episode artwork, Play Now, and Cancel controls
  - **TV Auto Frame-Rate Matching & Dialogue Audio Boost** — Automatically matches Android TV / Google TV display refresh rate (`24Hz`/`50Hz`/`60Hz`) to native cinema frame rate and provides native DSP loudness boost (`Off` to `+12 dB`)
  - **Playback Preferences** — Configure Direct Play Only, default audio & subtitle languages, configurable rewind/forward seek intervals, auto-play, auto-skip, audio boost, and default subtitle appearance
  - Minimalist immersive landscape cinema HUD featuring **transparent movie/show title logos**, floating transport controls, **vertical side Volume & Brightness slider pills** (touch), Cinema Amber vertical-thumb scrubber, **Sleep Timer**, **Picture-in-Picture (PiP)**, live **`4K | DIRECT` / `OFFLINE`** quality badge, unified **Audio, Subtitles & Style/Sync** drawer, **Media Info** panel, **Lock**, **Rotate**, and **Fit / Zoom / Fill**.
- **Library Browsing & Discovery** — Continue Watching, Next Up, **Recently Added**, **Jellyfin Collections & Box Sets** shelf + Collection Detail view, **Movies/Series Sort Bar** (`Newest`, `A–Z`, `Year`, `Top Rated`, `Unwatched`), Genre filters, My List (Favorites), Watched sync, and instant Search.
- **Local LAN Support** — Connects directly to `http://192.168.x.x` Jellyfin servers and SMB shares on home Wi-Fi as well as `https://` remote servers.

---

## Automated Releases (CI/CD)

Every push to `main` automatically runs `.github/workflows/build-android-apk.yml`:
1. Computes the next semantic minor version (`v0.3.0` → `v0.4.0` → `v0.5.0`...) and monotonically increasing Android `versionCode` (`300` → `400` → `500`...).
2. Compiles Kotlin (`compileDebugKotlin`) and runs the pure-JVM Android unit test suite (`testDebugUnitTest`) before building the versioned R8-minified Android APK (`NotJustFin-vX.Y.0.apk`) with the live release version stamped into the app.
3. Generates commit-based release notes, updates `README.md` and `CHANGELOG.md` (committed with `[skip ci]` to prevent loops), and publishes a live **GitHub Release** with the APK attached.
4. To trigger a custom `patch` or `major` (e.g. `v1.0.0`) release, open **Actions → Build & Release NotJustFin Android APK → Run workflow** and select the desired bump level.
5. *(Recommended for Permanent In-App Updates)* By default, CI auto-generates and caches a consistent signing keystore. For a **permanent, never-expiring** signing key across months of inactivity, generate one locally (`keytool -genkeypair -v -keystore notjustfin.jks -storetype PKCS12 -alias notjustfin -keyalg RSA -keysize 2048 -validity 10000`), base64-encode it (`base64 -w 0 notjustfin.jks`), and add `NOTJUSTFIN_KEYSTORE_BASE64`, `NOTJUSTFIN_KEYSTORE_PASSWORD`, `NOTJUSTFIN_KEY_ALIAS`, and `NOTJUSTFIN_KEY_PASSWORD` under **Settings → Secrets and variables → Actions** (existing `REELFIN_KEYSTORE_*` secrets also continue to work as fallback).
6. *(Optional)* To also auto-update the GitHub repository's top-right **About** description on every release, add a Fine-Grained Personal Access Token with *Repository Administration: Read & Write* as a repository secret named `REPO_ADMIN_TOKEN`.

---

## Build Locally

### Android Studio (Phone, Android TV & Google TV)
1. Open the `android-app/` folder in **Android Studio** (Ladybug / Meerkat or newer).
2. Wait for Gradle to sync (Android SDK 35, JDK 17).
3. Select a Phone, Android TV, or Google TV emulator/device and click **Run** or **Build → Build APK(s)**.
