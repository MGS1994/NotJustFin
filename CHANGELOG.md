# Changelog

All notable updates to **NotJustFin** are documented automatically on every GitHub release.

## v0.47.0 (2027-01-02)

- feat(v0.47.0): remote subtitle search, episode/season watched toggles, trailer button, and ViewModel split (`5fca812`)

## v0.46.0 (2026-12-28)

- feat(player): add long-press 2x boost, Stats for Nerds overlay, and Tailscale HUD notice (`c6040b7`)

## v0.45.0 (2026-12-27)

- fix(audio): replace buggy Media3 stereo downmix matrix and guard passthrough flag (`1e5d0cd`)

## v0.44.0 (2026-12-26)

- feat(browse,refactor): refine Movies/Series browse grid and split large UI files (`b5abe13`)

## v0.43.0 (2026-12-26)

- feat(ui,diagnostics): redesign mobile detail page, add crash log export, and clean up warnings (`c5eb596`)

## v0.42.0 (2026-12-25)

- fix(session): prevent Gson null NPE in ServerSession.hashCode on upgrade from v0.40.0 (`3f61e49`)

## v0.41.0 (2026-12-25)

- feat(smb): add toggle to auto-index indexed SMB folders on launch (`2fcec6b`)
- feat(tailscale): add automatic LAN <-> Tailscale failover and connected indicator (`6271a4e`)

## v0.40.0 (2026-12-25)

- refactor(data): split enhancement helpers and extract backup/watch-sync repositories (`9380475`)
- fix(sync,updater): harden SMB watch sync, VPN check, backup remap, and clean up repo (`1fd3ff4`)

## v0.39.0 (2026-12-24)

- feat(player): pass PiP mode state to player loaders and effects (`ab354e8`)
- feat(player): add AB loop, night mode audio, and download queue features (`a1fde49`)

## v0.38.0 (2026-12-21)

- fix(smb): handle blank safe names and import missing theme color (`093e7dd`)
- fix(backup): handle encrypted backup envelope parsing correctly (`f4c15f2`)
- feat(data,smb,player): add backup encryption, SMB watch sync, and MPV font resolution (`3f64996`)

## v0.37.0 (2026-12-20)

- feat(backup): add Jellyfin server backup and restore support (`e1e0324`)

## v0.36.0 (2026-12-19)

- feat(player): improve subtitle rendering and player options (`e337ab4`)

## v0.35.0 (2026-12-18)

- fix(ui/smb): improve TV focus handling and error resilience (`3407fda`)

## v0.34.0 (2026-12-18)

- test(android): update unit tests for model and router changes (`2a8ffed`)
- refactor(player): import unused MIME types and SMB data source factory (`7539504`)
- refactor(player): modularize player setup and refactor detail screen layouts (`23bcbec`)
- feat(tv): add Android TV global voice search integration (`183d491`)

## v0.33.0 (2026-12-17)

- refactor(branding): rename application from ReelFin to NotJustFin (`7bebeb9`)

## v0.32.0 (2026-12-16)

- fix(data): sanitize SMB relative paths robustly (`5de7238`)
- feat(player): add series track memory and improved track hints (`775aa7a`)

## v0.31.0 (2026-12-15)

- fix(backup): validate JSON structure and app schema during decode (`6bc70d9`)
- test: Update SMB media record position unit test for milliseconds (`7a453a7`)
- feat: add similar items API, download wifi controls, and subtitle options (`4cda9fb`)

## v0.30.0 (2026-12-15)

- fix(player): update Jellyfin API client initialization and auth header (`87dad8b`)
- feat(player): add episodes drawer tab and overlay button (`a024850`)

## v0.29.0 (2026-12-15)

- feat(cast, notifications): add Google Cast and MediaStyle notifications (`17e00f5`)

## v0.28.0 (2026-12-14)

- fix(player): improve player exit handling and window state cleanup (`661e5f8`)

## v0.27.0 (2026-12-14)

- fix(player): enhance MPV stability and stream handling (`9d36d7a`)

## v0.26.0 (2026-12-14)

- fix(player): enhance MPV stability and SMB proxy streaming (`df1cd1b`)

## v0.25.0 (2026-12-14)

- feat(player): integrate embedded libmpv engine and selection options (`3169f82`)

## v0.24.0 (2026-12-13)

- fix(player): update UI chip props and resolve media IDs correctly (`87f64e7`)
- fix(player): improve DV profile detection and API calls (`a5c4c4a`)
- feat(player): add foreground service and SMB proxy for robust playback (`fd0ff67`)

## v0.23.0 (2026-12-12)

- feat(playback): add start from beginning option and optimize Coil init (`0c33556`)

## v0.22.0 (2026-12-11)

- feat(player): add video scrub preview with Jellyfin trickplay support (`7a285e6`)

## v0.21.0 (2026-12-11)

- fix(ui): improve player skip focus and detail item syncing (`9d306a9`)

## v0.20.0 (2026-12-11)

- feat(ui): enhance player controls and focus management (`f43ce19`)

## v0.19.0 (2026-12-11)

- fix(player): refine overlay visibility conditions and enable legacy text decoding (`8b1bda2`)

## v0.18.0 (2026-12-10)

- fix(smb): update smbj protocol and file info APIs (`64ac726`)
- feat(media): enhance Jellyfin series playback states and SMB streaming reliability (`0515841`)

## v0.17.0 (2026-12-09)

- refactor(ui): update navigation focus handling and theme colors (`6040c44`)

## v0.16.0 (2026-12-09)

- fix(ui): update color palette and improve back navigation (`390bb6f`)

## v0.15.0 (2026-12-09)

- feat(ui): improve keyboard handling and focus navigation (`2207685`)

## v0.14.0 (2026-12-09)

- docs: update README files and application metadata (`ea31691`)

## v0.13.0 (2026-12-09)

- test(player): update chapter name in SegmentResolverTest (`ca61484`)
- feat(android): add Android unit tests and improve client networking (`1e0126d`)

## v0.12.0 (2026-12-09)

- feat(player): upgrade media3 data source to use okhttp and improve stream handling (`b4a2463`)

## v0.11.0 (2026-12-09)

- feat(playback): add direct play preferences and media source info (`97a0690`)

## v0.10.0 (2026-12-09)

- fix(ui): fix sorting type for community rating (`1d9d8e4`)
- feat: add media collections, segments, and offline downloads support (`1082d46`)

## v0.9.0 (2026-12-09)

- feat(tv): add native Android TV and Google TV support (`1eadc5d`)

## v0.8.0 (2026-12-09)

- feat(ci/cd): add robust APK release signing and signature verification (`67dcea4`)

## v0.7.0 (2026-12-09)

- fix(playback, api): improve data sanitization and resilience (`8401faf`)

## v0.6.0 (2026-12-09)

- feat(updater): add in-app GitHub releases auto-updater and R8 rules (`ab4c195`)

## v0.5.0 (2026-12-08)

- feat(player): add picture-in-picture and transparent title logos (`7d8f0f6`)

## v0.4.0 (2026-12-08)

- feat(smb): replace TMDB API key with zero-key metadata scraper (`0b7f169`)

## v0.3.0 (2026-12-08)

- docs: update README and release documentation for SMB support (`99cf3e8`)
- fix(android): resolve smbj java bytecode compatibility issues (`f92b03f`)
- fix(android): enable core library desugaring and update SMBJ dependencies (`9af61d3`)
- feat(core): bump version to 0.3.0 and add SMB network share support (`251aff2`)

## v0.2.0 (2026-12-08)

- feat(release): bump version to 0.2.0 and automate release workflow (`8fe3510`)
- feat(player): upgrade HLS streaming capabilities and UI theme (`34e9e4d`)
- ci(android): add automated APK release workflow (`95f6b61`)
- chore: bump version to 0.1.0 across platforms and add README (`c580d82`)
- feat: enhance player capabilities and update app metadata (`8bc25a7`)
- feat(core): initialize ReelFin cinema streaming client (`1854233`)
- Initial commit (`9381a15`)

## v0.1.0

- Initial ReelFin Android and Web/PWA release with Jellyfin authentication, Quick Connect, encrypted persistent sessions, library shelves, and HLS/Direct Play video playback.
