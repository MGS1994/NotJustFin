# NotJustFin Roadmap

Planned improvements and upcoming releases for **NotJustFin** (Android, Android TV & Google TV).

## v0.43.0 — Detail Page Redesign, Crash Log Export & Polish

### Movie & Show Detail Page Redesign (Phone / Tablet)
- [x] **Compact Action Row**: Replace the stacked 5-row button wall with **1 primary CTA** (`Play` / `Resume`) and **1 compact icon-action bar** (`My List`, `Watched`, `Download`, `SyncPlay`, `More` menu for `Start Over` / `External Player` / `Fix Match`).
- [x] **Remove Duplicate Cast Button**: Drop the redundant full-width `Cast to Chromecast` button (Cast remains in the top-right header icon).
- [x] **Expandable Synopsis**: Clamp the synopsis to 3 lines with tap-to-expand (`More` / `Show less`) so Seasons & Episodes appear closer to the fold.
- [x] **Hero Header Polish**:
  - Render Jellyfin transparent **clearlogo** when available (falling back to bold title text).
  - Replace `X.X / 10` with compact star rating (`★ X.X`) and soften non-highlighted tech pill borders.
  - Strengthen top gradient scrim behind status bar, back button, and Cast icon.
  - Add slim resume progress bar under the primary button for partially watched items.
- [x] **TV-First Compatibility**: Keep horizontal D-pad focusable buttons on **Android TV / Google TV**.

### Fixes, Diagnostics & Hygiene
- [x] **Sources & Account Dialog**: Fix clipped `"Encrypt export with passphrase (AES-256)"` toggle label.
- [x] **In-App Crash Log Saver & Export**: Capture fatal stack traces locally (`CrashLogStore`) and add **Copy Log / Clear** buttons in **Sources & Account** (zero telemetry).
- [x] **SMB Proxy Error Handling**: Narrow `catch (_: Throwable)` to `catch (e: Exception)` with warning logging in `SmbProxyForegroundService`.
- [x] **Deprecation & Warning Cleanup**: Migrate `LocalLifecycleOwner`, `Icons.AutoMirrored.Filled.VolumeUp/Off`, and remove redundant null checks in `NotJustFinViewModel`.

## Future / Backlog
- [ ] **In-App Remote Subtitle Search**: Jellyfin `/Items/{id}/RemoteSearch/Subtitles` inside the player Subtitles drawer.
- [ ] **Long-Press `2x` Speed Boost**: Hold anywhere on the player surface to temporarily play at `2x`.
- [ ] **Stats for Nerds Overlay**: Live dropped frames, decode mode (`HW` / `FFmpeg` / `MPV libplacebo`), buffer health, and bitrate.
- [ ] **Tailscale Stream Notice**: Subtle indicator in player HUD when streaming over Tailscale.
- [ ] **Further Modularization**: Split `PlayerOverlays.kt`, `PlayerDrawer.kt`, `DetailScreen.kt`, and extract `SyncPlay` / `Scrobble` / `AppUpdater` from `NotJustFinViewModel.kt`.
- [ ] **README Media**: Add landscape player and Android TV screenshots (and optional short demo GIF/video).
