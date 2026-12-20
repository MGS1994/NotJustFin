# Privacy Policy — NotJustFin

_Last updated: December 20, 2026_

NotJustFin is a native Android, Android TV, and Google TV client for self-hosted **Jellyfin** servers and local **SMB2/SMB3** network shares. Your privacy is central to how the app is built.

## 1. Zero Telemetry, Analytics, or Ads
- NotJustFin contains **no** analytics SDKs, crash-reporting beacons, advertising networks, or third-party tracking servers.
- NotJustFin does **not** operate a cloud backend, user-account database, or telemetry collection endpoint.

## 2. Direct Connections Only
- All media browsing, playback, downloads, and watch-status synchronization travel **directly** between your Android device and the Jellyfin server or local LAN SMB shares you configure.
- Your media streams, viewing history, and credentials are never routed through any intermediary proxy or developer-operated server.

## 3. Encrypted Credential Storage (AES-256-GCM)
- Jellyfin access tokens, saved multi-profile sessions, and SMB share passwords are stored exclusively on your device using AndroidX **`EncryptedSharedPreferences`** backed by **AES-256-GCM** encryption via the Android Keystore.
- Credentials are never transmitted anywhere other than the specific Jellyfin server or SMB share you configured them for.

## 4. Local On-Device Storage (SQLite)
- Scraped SMB library metadata, cached artwork references, playback preferences, per-series track memory, and local resume/watched/favorites state are stored locally in an on-device **SQLite** database.
- Offline video downloads and cached subtitle files (phones and tablets) remain strictly inside app-managed local storage until you delete them.

## 5. Optional Public Metadata Lookups (SMB Scraper)
- When you choose to index and scrape an SMB folder that does not already have local `.nfo` or artwork files, NotJustFin queries free, public, read-only catalog endpoints—**Cinemeta**, **TVMaze**, **IMDb Suggest**, and **Wikipedia**—using only the parsed movie or series title.
- No API keys, user accounts, file paths, IP addresses, or credentials are sent to these services.

## 6. Optional Third-Party Integrations
- **Trakt / Simkl Scrobbling**: Completely optional and disabled by default. When enabled by you, playback progress is sent directly to the respective service using your own authorized token stored locally on-device.
- **In-App Updates**: When checking for updates, NotJustFin queries the public GitHub Releases API (`api.github.com`) for version metadata only.
- **JSON Backup & Restore**: Backup files (`notjustfin-backup.json`) are created and restored locally or over your own SMB share. Passwords and server access tokens are **excluded by default** unless you explicitly toggle inclusion on during export.

## 7. Data Deletion & Control
- You can remove saved Jellyfin profiles, delete SMB shares, clear offline downloads, or reset playback preferences at any time inside the app.
- Uninstalling NotJustFin removes all local SQLite databases, cached artwork, offline downloads, and encrypted credential stores from your device.

## 8. Contact
For privacy questions or security reports, please open an issue in the [NotJustFin GitHub repository](https://github.com/MGS1994/NotJustFin/issues).
