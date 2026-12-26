# NotJustFin Roadmap

Planned improvements and upcoming releases for **NotJustFin** (Android, Android TV & Google TV).

## v0.44.0 — Movies & Series Browse Grid Refinements

- [ ] **1. Simplify Stacked Filter Rows**:
  - Collapse the two stacked rows (`Newest | All | 4K / HDR | ...` + `All | Anime | Fantasy | ...`) into **one clean row**: `⇅ Newest` · `4K / HDR` · `Unwatched` · `Downloaded` · **`Genres ▾`** (opens a quick multi-select sheet).
  - Reserve bright cyan borders **only** for active/non-default filters; keep inactive chips and default sort subtly bordered.
  - Add a **soft horizontal fade-out edge** on scrollable chip rows so right-edge labels don't chop mid-letter.
- [ ] **2. Fix Truncated Audio Labels & Titles Under Posters**:
  - Keep compact grid subtitles short and legible (`2026 · ★ 6.5`), dropping long audio strings (`Dolby D...`) or using short tags (`DD+`, `Atmos`, `DTS`).
  - Allow **up to 2 lines** for titles (`maxLines = 2`) with consistent card heights.
- [ ] **3. Unify & Soften Poster Corner Badges**:
  - Switch both Movies quality pills and Series episode pills to **translucent dark frosted pills** so badges don't overpower poster art.
  - Consistent placement: **top-left** for quality (`4K` / `DV`), **top-right** for watch status / unwatched count (e.g. `3 left`, checkmark when watched).
  - Add a slim **progress bar** along the bottom edge of in-progress Series/Movie cards.
- [ ] **4. Browse UX Extras**:
  - **Live filtered count**: Show e.g. `2 / 6` next to `Movies` / `Series` when a filter is active.
  - **View density toggle**: Allow switching between **2-column** (larger artwork) and **3-column** (compact) grids on phones/tablets.
  - **Long-press quick menu on poster cards**: `Play`, `Mark Watched`, `Add to My List`, `Fix Match` (SMB).

## v0.45.0 — Player Enhancements & Further Modularization

- [ ] **Long-Press `2x` Speed Boost**: Hold anywhere on the player surface to temporarily play at `2x` speed (snaps back on release).
- [ ] **Stats for Nerds Overlay**: Live dropped frames, decode mode (`HW` / `FFmpeg` / `MPV libplacebo`), buffer health, and bitrate.
- [ ] **Tailscale Stream Notice**: Subtle indicator in the player HUD when streaming over Tailscale.
- [ ] **Further Modularization**: Split `PlayerOverlays.kt`, `PlayerDrawer.kt`, `DetailScreen.kt`, and extract `SyncPlay` / `Scrobble` / `AppUpdater` from `NotJustFinViewModel.kt`.

## Completed — v0.43.0 (Detail Page Redesign, Crash Log Export & Polish)

### Movie & Show Detail Page Redesign (Phone / Tablet)
- [x] **Compact Action Row**: Replace the stacked 5-row button wall with **1 primary CTA** (`Play` / `Resume`) and **1 compact icon-action bar** (`My List`, `Watched`, `Download`, `SyncPlay`, `More` menu for `Start Over` / `External Player` / `Fix Match`).
- [x] **Remove Duplicate Cast Button**: Drop the redundant full-width `Cast to Chromecast` button (Cast remains in the top-right header icon).
- [x] **Expandable Synopsis**: Clamp the synopsis to 3 lines with tap-to-expand (`More` / `Show less`) so Seasons & Episodes appear closer to the fold.
- [x] **Hero Header Polish**: Clearlogo support with bold text fallback, compact `★ X.X` rating, softer tech pill borders, stronger top scrim, and slim resume progress bar.
- [x] **TV-First Compatibility**: Keep horizontal D-pad focusable buttons on **Android TV / Google TV**.

### Fixes, Diagnostics & Hygiene
- [x] **Sources & Account Dialog**: Fix clipped `"Encrypt export with passphrase (AES-256)"` toggle label.
- [x] **In-App Crash Log Saver & Export**: Capture fatal stack traces locally (`CrashLogStore`) and add **Copy Log / Clear** buttons in **Sources & Account** (zero telemetry).
- [x] **SMB Proxy Error Handling**: Narrow `catch (_: Throwable)` to `catch (e: Exception)` with warning logging in `SmbProxyForegroundService`.
- [x] **Deprecation & Warning Cleanup**: Migrate `LocalLifecycleOwner`, `Icons.AutoMirrored.Filled.VolumeUp/Off`, and remove redundant null checks in `NotJustFinViewModel`.

## Future / Backlog
- [ ] **In-App Remote Subtitle Search**: Jellyfin `/Items/{id}/RemoteSearch/Subtitles` inside the player Subtitles drawer.
- [ ] **README Media**: Add landscape player and Android TV screenshots (and optional short demo GIF/video).
