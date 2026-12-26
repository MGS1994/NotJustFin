# NotJustFin Roadmap

Planned improvements and upcoming releases for **NotJustFin** (Android, Android TV & Google TV).

## Next Update (v0.43.0 — Detail Page Redesign & UI Polish)

### Movie & Show Detail Page Redesign (Phone / Tablet)
- [ ] **Compact Action Row**: Replace the stacked 5-row button wall with **1 primary CTA** (`Play` / `Resume`) and **1 compact icon-action bar** (`List`, `Watched`, `Save`/Download, `SyncPlay`, `More` menu for External Player / Fix Match).
- [ ] **Remove Duplicate Cast Button**: Drop the redundant full-width `Cast to Chromecast` button since Cast is already available in the top-right header icon.
- [ ] **Expandable Synopsis**: Clamp the synopsis to 3 lines with tap-to-expand (`… More`) so the **Season picker** and **Episode list** appear closer to the fold.
- [ ] **Hero Header Polish**:
  - Render Jellyfin transparent **clearlogo** when available (falling back to bold title text).
  - Replace `X.X / 10` with a compact star rating (`★ X.X`) and lighten codec/source pill borders (`1080p`, `AAC`, `Jellyfin`).
  - Add a subtle top gradient scrim behind the status bar, back button, and Cast icon for legibility over bright artwork.
  - Show a slim resume progress bar and remaining time (`Resume S2 E1 · Xm left`) on the primary button when an item is in progress.
- [ ] **TV-First Compatibility**: Keep horizontal D-pad focusable buttons on **Android TV / Google TV** for effortless remote navigation.

### UI Fixes
- [ ] **Sources & Account Dialog**: Fix the clipped `"Encrypt export with passphrase (AES-2..."` toggle label so it wraps cleanly.

## Future / Backlog
- [ ] **ViewModel Modularization**: Extract `SyncPlay`, `Scrobble` (Trakt/Simkl), and `AppUpdater` logic out of `NotJustFinViewModel.kt`.
- [ ] **README Media**: Add landscape player and Android TV screenshots (and optional short demo GIF/video) to `README.md`.
