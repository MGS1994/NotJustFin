# NotJustFin Roadmap

Planned improvements and upcoming releases for **NotJustFin** (Android, Android TV & Google TV).

## Completed — v0.47.0 (Subtitle Search, Episode Watched Toggles, Trailers & ViewModel Modularization)

- [x] **ViewModel Modularization**: Extracted `SyncPlayController.kt`, `ScrobbleController.kt` (Trakt/Simkl), and `AppUpdaterController.kt` from `NotJustFinViewModel.kt`.
- [x] **In-App Remote Subtitle Search**: Search and download subtitles via Jellyfin (`/Items/{id}/RemoteSearch/Subtitles`) directly inside the player **Subtitles** drawer.
- [x] **Mark Episode & Season Watched**: Per-episode watched/unwatched toggle (mobile) and **Mark Season Watched / Unwatched** pill (mobile & TV) for both Jellyfin and SMB.
- [x] **Trailer Button & Cast/Director Filmography**: Added quick **Trailer** button (Jellyfin `RemoteTrailers` with YouTube search fallback) on mobile & TV detail pages alongside interactive cast/director filmography.

## Completed — v0.46.0 (Player Enhancements)

- [x] **Long-Press `2x` Speed Boost**: Hold anywhere on the player surface to temporarily play at `2x` speed (snaps back on release).
- [x] **Stats for Nerds Overlay**: Live dropped frames, decode mode (`HW` / `FFmpeg` / `MPV libplacebo`), buffer health, and bitrate.
- [x] **Tailscale Stream Notice**: Subtle indicator in the player HUD when streaming over Tailscale.

## Completed — v0.45.0 (Stereo Downmix & Passthrough Hotfix)

- [x] **Fixed Missing Dialogue on 5.1/7.1 Downmix**: Replaced buggy Media3 `ChannelMixingMatrix.createForConstantPower(n, 2)` (`androidx/media#3646`) with explicit ITU-R BS.775 stereo downmix matrices preserving center dialogue and muting LFE.
- [x] **Fixed False HDMI Passthrough Flag on Phones**: Guarded `activeCompressedPassthrough` with `!HdmiAudioCapabilitiesHelper.shouldUseStereoPcm(...)` so Dialogue Boost, Night Mode, and Playback Speed stay enabled on Stereo PCM output.

## Completed — v0.44.0 (Browse Grid Refinements & UI Modularization)

- [x] **1. Simplify Stacked Filter Rows**: Collapsed the two stacked rows into **one clean row** (`⇅ Newest` · `4K / HDR` · `Unwatched` · `Downloaded` · **`Genres ▾`**), cyan borders only when active/non-default, and soft horizontal right-edge fade.
- [x] **2. Fix Truncated Audio Labels & Titles Under Posters**: Short legible subtitles (`2026 · ★ 6.5`), up to **2 lines** for titles (`maxLines = 2`).
- [x] **3. Unify & Soften Poster Corner Badges**: Translucent dark frosted pills everywhere (`4K` / `DV` top-left, `X left` / checkmark top-right) + slim bottom **progress bar** on in-progress cards.
- [x] **4. Browse UX Extras**: Live filtered count (`2 / 6`), **2-col / 3-col density toggle** on phones/tablets, and **long-press quick menu** (`Play`/`Resume`, `Mark Watched/Unwatched`, `Open Details`).
- [x] **UI Modularization**: Split `PlayerOverlays.kt` → `PlayerSeekBarAndControls.kt`, `PlayerDrawer.kt` → `PlayerDrawerComponents.kt`, and `DetailScreen.kt` → `DetailScreenMobileLayout.kt`.

## Completed — v0.43.0 (Detail Page Redesign, Crash Log Export & Polish)

- [x] **Mobile Detail Page Redesign**: Compact icon-action bar + `More` menu, removed duplicate Cast button, 3-line expandable synopsis, clearlogo support, `★ X.X` rating, softer tech pills, stronger top scrim, slim resume progress bar; TV layout untouched.
- [x] **Fixes, Diagnostics & Hygiene**: Fixed clipped AES-256 label, added local `CrashLogStore` + Copy/Clear card in **Sources & Account**, narrowed `SmbProxyForegroundService` catch with logging, and cleared all Kotlin compiler warnings.

## Future / Backlog
- [ ] **Smart Auto-Download Next Episode(s)**: Automatically queue next 1–3 unwatched episodes over unmetered Wi-Fi.
- [ ] **Shuffle / Play Random Episode & Pick for Me**: One-tap random episode on TV series pages and random unwatched movie picker on Movies browse.
- [ ] **README Media**: Add landscape player and Android TV screenshots (and optional short demo GIF/video).
