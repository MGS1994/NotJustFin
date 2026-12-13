# Cinema Playback Pro Upgrade: External Player, Dolby Vision Fallback & HDMI Audio Passthrough

Upgrade ReelFin's playback engine and controls for Android phones, tablets, and Android TV by adding universal **Open in External Player** support (Jellyfin, Offline Downloads, and SMB2/SMB3 shares), automatic **Dolby Vision Profile 7/8 -> HDR10 fallback**, and explicit **HDMI Audio Passthrough** controls.

---

## 0. Prerequisites (Fix Before Feature Work)

Resolve these existing P0/P1 stability issues first, because both the live external-player handoff and the loopback SMB proxy depend on them:

1. **P0 — `PlayerScreen.kt` `DisposableEffect` & `AndroidView` Cleanup:** Persist final `currentPosition` and `duration` *before* calling `exoPlayer.release()`, guard empty `directStreamUrls` (`getOrNull(stageIdx)`), and add `onRelease = { it.player = null }` to `AndroidView`.
2. **P0/P1 — `ReelFinViewModel.kt` Coroutines & I/O:** Rethrow `CancellationException` inside `refreshLibrary()` instead of swallowing it via `runCatching`, move `smbDb.*` / `sessionManager.load*()` calls onto `Dispatchers.IO`, and track/cancel `scrapeJob` and `playbackJob`.
3. **P1 — `SmbClientManager` / `SmbDataSource.kt` Session Pooling:** Pool `SMBClient`, `Connection`, and `Session` per share so seeking and concurrent HTTP `Range` requests reuse an authenticated session rather than repeating TCP/SMB handshakes.

---

## User Review & Critical Decisions

> [!IMPORTANT]
> All core scope, defaults, and Android platform safety guards are incorporated below.

- **Confirmed Decision — External Player Sources**: Support **all three sources** — Jellyfin direct streams, Offline Downloads (via `FileProvider`), and SMB2/SMB3 shares (via a Foreground-Service-hosted `127.0.0.1` HTTP `Range` proxy).
- **Confirmed Decision — External Player Entry Points**: Available in **both** the Detail screen action bar (TV & Mobile) and the in-player Settings drawer (abandoning audio focus, pausing internal playback, and handing off the live playback position).
- **Confirmed Decision — Defaults**: **Auto** Dolby Vision fallback (automatically falls back to HDR10 on displays that do not advertise Dolby Vision, while protecting Profile 5) and **Auto** HDMI Audio Passthrough (uses system-reported HDMI capabilities with automatic PCM fallback if `AudioSink` initialization fails).
- **Bonus In-Player Polish Included**: Add a lightweight **"Preserve Embedded ASS Styles"** toggle alongside subtitle styling so anime fans can optionally keep embedded `.ass`/`.ssa` colors and positioning even before reaching for an external player.

---

## 1. Overview & Core Concept

- **What It Does**: Gives enthusiasts three cinema-grade escape hatches and hardware controls directly inside ReelFin:
  1. Launch any Jellyfin, downloaded, or SMB movie/episode in an installed external video player (such as **mpv-android**, **VLC**, **Kodi**, or **Nova**) with player-specific resume timestamp, title, and subtitle extras.
  2. Automatically (or manually) decode Dolby Vision Profile 7 and Profile 8 remuxes as clean **HDR10** on non-DV TVs or picky Android TV hardware decoders—without green/purple tint or black screens, and without breaking Profile 5 streams.
  3. Explicitly control **HDMI Audio Passthrough** (`Auto`, `Force HDMI Passthrough`, or `PCM Only`) for AC3, E-AC3, Atmos (E-AC3 JOC), DTS, DTS-HD, and Dolby TrueHD, complete with a live readout of detected HDMI audio capabilities and automatic PCM fallback on `AudioSink` failure.
- **Target Audience**: Android TV / Google TV home-theater viewers connected to AVRs or soundbars, anime viewers watching complex styled `.ass`/`.ssa` releases, and mobile/tablet power users with local SMB or offline libraries.

---

## 2. User Experience & Visual Design

### Key User Flows

1. **Open in External Player (from Detail Screen)**
   - On **Mobile/Tablet**, a compact **External Player** action sits cleanly in the secondary actions section below the primary Play/Resume row.
   - On **Android TV**, an **External** pill button joins the horizontal action bar with deterministic left/right/down D-pad focus wiring so remote navigation remains seamless.
   - Tapping it resolves the playable target on `Dispatchers.IO` (direct Jellyfin URL with token, `FileProvider` content URI for offline files, or an ephemeral `127.0.0.1` HTTP `Range` URL from the Foreground Service SMB proxy), populates player-specific resume/title/subtitle extras, and opens Android's player chooser (VLC, mpv-android, Kodi, etc.). If no external video player is installed, a non-blocking status toast informs the user.
2. **Open in External Player (from Active Player)**
   - Inside the in-player **Settings Drawer** (both TV and Mobile), an **Open in External Player** button pauses ExoPlayer, abandons Android **Audio Focus** (so ReelFin does not duck or pause the external app), flushes current progress, and hands off the exact live millisecond position.
   - Where supported (e.g., VLC and MX Player via `ActivityResultLauncher`), ReelFin reads back the returned playback position when the user exits the external player and updates watch progress. For players that do not return a result (e.g., mpv-android), ReelFin surfaces a subtle note that external playback progress is not auto-synced.
3. **Dolby Vision Fallback Control**
   - Located in the Player Settings Drawer and Playback Preferences: **Dolby Vision** selector with three pills — `Auto` *(default)*, `Force HDR10`, and `Native DV`.
   - Switching modes cleanly rebuilds the Media3 renderer pipeline while preserving the exact playback position and selected tracks, showing a brief confirmation toast (e.g., `Dolby Vision: Auto (HDR10 Fallback)`).
4. **HDMI Audio Passthrough Control & Capability Readout**
   - Located in the Player Settings Drawer and Playback Preferences: **Audio Output** selector with three pills — `Auto (HDMI)`, `Force Passthrough`, and `PCM Only`.
   - Directly beneath the selector, a muted single-line readout shows the surround formats currently reported by the TV/AVR over HDMI (for example: `HDMI Ready: AC3 · E-AC3 · Atmos · DTS` or `HDMI Ready: Stereo PCM`).
   - When compressed passthrough is actively outputting a bitstream, ReelFin shows an inline note that **Dialogue Boost** and **Playback Speed** are bypassed (`1.0x`) to keep the bitstream intact. If `Force Passthrough` fails on unsupported hardware, ReelFin automatically falls back to `PCM Only` with an explanatory toast.

### Visual Identity & Theme

- **Aesthetic Direction**: Matches ReelFin's existing dark cinema aesthetic across Mobile and 10-foot Android TV layouts (`ObsidianBg`, `CarbonSurface`, `CarbonElevated`, `ElectricCyan`, `CinemaAmber`, `ExpressiveIndigoContainer`, and `FocusHaloWhite` 3dp TV focus halos).
- **Typography & Layout**: Compact segmented pills in the existing frosted-glass player drawer (`GlassSurface` + `HairlineBorder`) so every setting remains readable from 10 feet away on TV and thumb-friendly on phones without overflowing vertically.

---

## 3. Key Product Decisions & Safety Guards

- **Decision 1: Foreground-Service-Hosted Loopback HTTP Range Proxy for SMB External Playback**
  - *Chosen Approach*: Host `LoopbackSmbHttpProxy` inside a dedicated **Foreground Service** (`foregroundServiceType="mediaPlayback"` with a dismissible notification that includes a "Stop Proxy" action) bound strictly to `127.0.0.1` on an OS-assigned ephemeral port with a cryptographically random 128-bit URL path token. It translates HTTP `HEAD` and `GET` byte-`Range` requests (`206 Partial Content`) into concurrent-safe, pooled `smbj` file reads.
  - *Why Foreground Service*: When ReelFin launches an external player, ReelFin moves to the background. On Android 12–15+ and aggressive Android TV OEMs, an unhosted background socket server can be throttled or killed mid-movie.
  - *Lifecycle & Security Guards*: Strictly loopback-only (`InetAddress.getLoopbackAddress()`), single active registered file at a time, constant-time token check, strict byte-range bounds clamping, and automatic service shutdown after idle timeout (e.g., 15 minutes with no active HTTP reads) or explicit user stop.

- **Decision 2: Player-Specific Intent Extras & `FileProvider` Manifest Setup**
  - *Chosen Approach*: Because Android's `ACTION_VIEW` has no universal standard for resume position, titles, or external subtitles, populate the major player-specific keys together:
    - **Position:** `extra_position` (`Long` ms, VLC) + `position` (`Int` ms, MX Player / Nova) + `from_start` (`Boolean = false`, VLC).
    - **Title & Subtitles:** `title` (`String`), `subtitles_location` (`Uri`, VLC), `subs` (`Array<Parcelable>` of `Uri`, MX/Nova), plus `Intent.FLAG_GRANT_READ_URI_PERMISSION` (and `ClipData` when multiple URIs are attached).
    - **Return Position:** Launch via `ActivityResultLauncher` so VLC (`org.videolan.vlc.player.result` -> `extra_position`) and MX Player return results can update ReelFin's saved progress.
  - *Manifest & XML*: Add `androidx.core.content.FileProvider` to `AndroidManifest.xml` and `res/xml/file_paths.xml` covering `OfflineDownloadManager`'s exact internal/external download directories.

- **Decision 3: `Format.codecs` Profile 5 Guard + `MediaCodecSelector` Interception**
  - *Chosen Approach*: Because `MediaCodecSelector.getDecoderInfos(mimeType, ...)` only receives `"video/dolby-vision"` and **cannot** see the codec profile string, inspect `Format.codecs` (from `MediaItem`, `Tracks`, or Jellyfin `MediaStream` metadata) **before** configuring the renderer:
    - If `Format.codecs` indicates **Profile 5** (`dvhe.05` / `dvh1.05`), set `allowDvToHevcFallback = false` (Profile 5 has no HDR10 base layer and turns purple/green if forced through HEVC; surface a brief hint or allow Jellyfin transcoding instead).
    - For **Profile 7 / Profile 8** (or unknown profile on non-DV displays when `Auto` or `Force HDR10` is active), intercept `video/dolby-vision` in `DolbyVisionFallbackSelector` and substitute hardware `video/hevc` decoders.

- **Decision 4: `DefaultAudioSink` Passthrough + `AudioSink.InitializationException` Fallback**
  - *Chosen Approach*: Override `buildAudioSink` in `DefaultRenderersFactory` to inject explicit `AudioCapabilities` matching the chosen mode (`PCM_ONLY`, `AUTO`, or `FORCE_HDMI`), using `AudioManager.getDirectPlaybackSupport()` on API 29+ (and `AudioCapabilities` heuristics on API 26–28). Keep FFmpeg extension audio in `EXTENSION_RENDERER_MODE_ON` (fallback only, never `PREFER`) when passthrough is enabled so `MediaCodecAudioRenderer` can pass bitstreams untouched.
  - *Safety Guards*:
    - Automatically bypass `LoudnessEnhancer` (Dialogue Boost) and pin playback speed to `1.0x` when outputting compressed bitstreams.
    - Catch `AudioSink.InitializationException` in `onPlayerError` when `audioPassthroughMode == FORCE_HDMI`, automatically fall back to `PCM_ONLY` (rebuilding/re-preparing at the current timestamp), and show an explanatory toast so unsupported AVRs/TVs never get stuck with silent video.

---

## 4. Technical Architecture & Data Strategy *(Technical Reference)*

### Architecture & Component Diagram

```text
┌───────────────────────────────────────────────────────────────────────────┐
│                     PlaybackPreferences (Encrypted Prefs)                 │
│  • dolbyVisionFallback: AUTO | FORCE_HDR10 | OFF                          │
│  • audioPassthroughMode: AUTO | FORCE_HDMI | PCM_ONLY                     │
│  • preserveEmbeddedAssStyles: Boolean (default false)                     │
└───────────────────────────────┬───────────────────────────────────────────┘
                                │
        ┌───────────────────────┴────────────────────────┐
        ▼                                                ▼
┌───────────────────────────────┐        ┌──────────────────────────────────┐
│   In-App Media3 ExoPlayer     │        │     External Player Launcher     │
│                               │        │  (Detail Screen & Player Drawer) │
│  Pre-flight Format Inspector  │        │  • Abandons Audio Focus          │
│   • Detects DV Profile 5      │        │  • Populates VLC/MX/Nova extras  │
│     (dvhe.05 / dvh1.05)       │        │  • ActivityResultLauncher        │
│                               │        └───────────────┬──────────────────┘
│  Custom DefaultRenderersFactory                        │
│   ├─ DolbyVisionFallbackSelector                       ├── Jellyfin ──► Direct Stream URL
│   │   • Checks Display HDR caps                        │                + External Sub URIs
│   │   • Maps DV P7/P8 -> HEVC                          ├── Offline  ──► FileProvider Content URI
│   │   • Skips override for P5                          │                (GRANT_READ_URI)
│   ├─ Passthrough AudioSink                             └── SMB Share ─► LoopbackSmbHttpProxy
│   │   • API 29+ DirectPlayback                                          (Foreground Service)
│   │   • Bypasses DSP/speed on                                           127.0.0.1:<port>/<token>
│   │     compressed bitstreams                                           (HEAD + GET Range 206,
│   │   • Auto-fallback on InitEx                                         pooled smbj session)
│   └─ OffsetTextRenderer +
│      SubtitleStyleHelper (ASS)
└───────────────────────────────┘
```

### Data Model & State

- **Persisted Playback Settings**: Extend `PlaybackPreferences` (stored as JSON in encrypted `SessionManager`, backward-compatible via defaults):
  - `dolbyVisionFallbackMode`: `"auto"` *(default)*, `"hdr10"`, `"off"`
  - `audioPassthroughMode`: `"auto"` *(default)*, `"force"`, `"pcm"`
  - `preserveEmbeddedAssStyles`: `Boolean = false`
- **External Launch Payload**: Transient descriptor holding resolved media URI, MIME type (`video/*`), display title, start position in milliseconds, and optional external subtitle URIs.
- **Detected HDMI Capabilities Snapshot**: Computed on-demand from `AudioManager.getDirectPlaybackSupport()` (API 29+) / `AudioCapabilities` and `Display.HdrCapabilities` to drive both `Auto` mode and the live capability readout.
