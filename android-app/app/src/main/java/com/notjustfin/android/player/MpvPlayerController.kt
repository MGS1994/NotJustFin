package com.notjustfin.android.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.notjustfin.android.data.PlaybackPreferences
import dev.jdtech.mpv.MPVLib
import java.io.File
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.util.Base64
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.math.roundToLong

data class MpvTrackOption(
    val id: Int,
    val type: String, // "audio" or "sub"
    val label: String,
    val language: String?,
    val codec: String?,
    val selected: Boolean,
    val rawTitle: String? = null
)

data class MpvTelemetrySnapshot(
    val width: Int = 0,
    val height: Int = 0,
    val videoCodec: String = "Built-in MPV",
    val hwdecCurrent: String = "",
    val frameRate: Float = 0f,
    val videoBitrateBps: Long = 0L,
    val hdrTag: String = "",
    val isToneMapped: Boolean = false,
    val audioCodec: String = "",
    val audioChannels: String = "",
    val activeSubtitleLabel: String = "Off",
    val droppedFrames: Long = 0L
)

data class MpvPlaybackState(
    val isInitialized: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = true,
    val isEnded: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedMs: Long = 0L,
    val audioTracks: List<MpvTrackOption> = emptyList(),
    val subtitleTracks: List<MpvTrackOption> = emptyList(),
    val secondarySid: Int? = null,
    val telemetry: MpvTelemetrySnapshot = MpvTelemetrySnapshot(),
    val errorMessage: String? = null,
    val errorDetail: String? = null
)

/**
 * Lifecycle-safe wrapper around `dev.jdtech.mpv.MPVLib` providing universal FFmpeg decoding,
 * real-time GPU HDR10/HLG/Dolby Vision -> SDR tone-mapping (`gpu-next` / `libplacebo`),
 * and native `libass` ASS/SSA subtitle rendering inside NotJustFin's PlayerScreen.
 */
class MpvPlayerController(
    context: Context,
    private val displayCaps: DisplayDynamicRangeCaps,
    private val forceToneMapping: Boolean,
    private val isTv: Boolean = false,
    private val forceStereoDownmix: Boolean = false,
    private val onStateChanged: (MpvPlaybackState) -> Unit
) : MPVLib.EventObserver, MPVLib.LogObserver, SurfaceHolder.Callback {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val logLock = Any()
    private val recentErrorLogs = ArrayDeque<String>(12)
    private val hdmiCapabilities: HdmiAudioCapabilitySummary by lazy {
        detectHdmiCapabilities()
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun detectHdmiCapabilities(): HdmiAudioCapabilitySummary =
        runCatching { HdmiAudioCapabilitiesHelper.detectCapabilities(appContext) }
            .getOrDefault(HdmiAudioCapabilitySummary(emptyList(), false))

    @Volatile
    private var state = MpvPlaybackState()

    @Volatile
    private var initialized = false

    @Volatile
    private var destroyed = false

    private val nativeDestroyed = AtomicBoolean(false)

    @Volatile
    private var surfaceAttached = false

    @Volatile
    private var activeVo = "gpu-next,gpu"

    @Volatile
    private var pendingMediaUrl: String? = null

    @Volatile
    private var pendingHeaders: Map<String, String> = emptyMap()

    @Volatile
    private var pendingStartPosMs: Long = 0L

    @Volatile
    private var pendingExternalSubs: List<Pair<String, String>> = emptyList()

    @Volatile
    private var pendingResizeModeIndex: Int = 0

    @Volatile
    private var pendingSpeed: Float = 1f

    @Volatile
    private var pendingSubDelayMs: Long = 0L

    @Volatile
    private var pendingAudioDelayMs: Long = 0L

    @Volatile
    private var pendingPrefs: PlaybackPreferences = PlaybackPreferences()

    @Volatile
    private var pendingVolumeMultiplier: Float = 1f

    @Volatile
    private var pendingSecondarySid: Int? = null

    @Volatile
    private var pendingSeekApplied = false

    @Volatile
    private var pendingLoadQueued = false

    @Volatile
    private var loadCommandIssued = false

    @Volatile
    private var pendingSkipEndFiles = 0

    @Volatile
    private var hadCustomHeaders = false

    @Volatile
    private var fileLoaded = false

    @Volatile
    private var reachedEof = false

    @Volatile
    private var userManuallySelectedSub = false

    private var currentSurfaceView: SurfaceView? = null

    fun createSurfaceView(viewContext: Context): SurfaceView {
        val sv = SurfaceView(viewContext)
        sv.keepScreenOn = true
        sv.holder.addCallback(this)
        currentSurfaceView = sv
        return sv
    }

    fun initialize(): Boolean {
        synchronized(mpvLock) {
            if (initialized && !destroyed) return true
            return runCatching {
                if (activeInstance != null && activeInstance !== this) {
                    activeInstance?.releaseInternalLocked()
                }

                MPVLib.create(appContext)
                configureBaseOptionsLocked()
                MPVLib.init()
                MPVLib.addObserver(this)
                MPVLib.addLogObserver(this)
                observeCorePropertiesLocked()

                initialized = true
                destroyed = false
                activeInstance = this
                updateState { it.copy(isInitialized = true, errorMessage = null, errorDetail = null) }
                true
            }.onFailure { err ->
                val detail = "${err.javaClass.simpleName}: ${err.message ?: "init error"}"
                updateState {
                    it.copy(
                        isInitialized = false,
                        isBuffering = false,
                        errorMessage = "Built-in MPV initialization failed: ${err.message ?: err.javaClass.simpleName}",
                        errorDetail = "Engine: Built-in MPV · $detail"
                    )
                }
            }.getOrDefault(false)
        }
    }

    private fun configureBaseOptionsLocked() {
        val cacheDir = File(appContext.cacheDir, "mpv_shaders").apply { mkdirs() }
        // TV zero-copy GPU profile avoids heavy libplacebo DV shader stalls & OOM on TV SoCs
        activeVo = if (isTv) "gpu,gpu-next" else "gpu-next,gpu"
        MPVLib.setOptionString("vo", "null") // Switched to activeVo once SurfaceView is ready
        MPVLib.setOptionString("force-window", "no")
        MPVLib.setOptionString("gpu-context", "android")
        MPVLib.setOptionString("opengl-es", "yes")
        MPVLib.setOptionString("gpu-shader-cache-dir", cacheDir.absolutePath)
        MPVLib.setOptionString("hwdec", "mediacodec,mediacodec-copy")
        MPVLib.setOptionString("hwdec-codecs", "h264,hevc,mpeg4,mpeg2video,vp8,vp9,av1")
        MPVLib.setOptionString("framedrop", "vo")
        MPVLib.setOptionString("vd-lavc-dr", "yes")
        MPVLib.setOptionString("vd-lavc-threads", "0")
        MPVLib.setOptionString("vd-lavc-fast", "yes")
        MPVLib.setOptionString("ao", "audiotrack,opensles")
        val initialChannels = resolveAudioChannelLayout(
            mode = pendingPrefs.audioPassthroughMode,
            hdmiCaps = hdmiCapabilities,
            forceStereoDownmix = forceStereoDownmix
        )
        MPVLib.setOptionString("audio-channels", initialChannels)
        MPVLib.setOptionString("audio-normalize-downmix", if (initialChannels == "stereo") "yes" else "no")
        MPVLib.setOptionString("volume-max", "200")

        // Real-time GPU HDR / Dolby Vision tone-mapping configuration (bt.2390 works on both gpu & gpu-next)
        val shouldToneMapToSdr = forceToneMapping || !displayCaps.supportsAnyHdr
        if (shouldToneMapToSdr) {
            MPVLib.setOptionString("tone-mapping", "bt.2390")
            MPVLib.setOptionString("hdr-compute-peak", "no")
            MPVLib.setOptionString("target-trc", "srgb")
            MPVLib.setOptionString("target-prim", "bt.709")
            MPVLib.setOptionString("gamut-mapping-mode", "perceptual")
        } else {
            MPVLib.setOptionString("tone-mapping", "auto")
            MPVLib.setOptionString("hdr-compute-peak", "no")
            MPVLib.setOptionString("target-colorspace-hint", "yes")
        }

        // Streaming & SMB/HTTP demuxer resilience with TV-safe native RAM limits
        MPVLib.setOptionString("ytdl", "no")
        MPVLib.setOptionString("load-scripts", "no")
        MPVLib.setOptionString("cache", "yes")
        MPVLib.setOptionString("cache-pause-initial", "yes")
        MPVLib.setOptionString("demuxer-max-bytes", if (isTv) "24MiB" else "48MiB")
        MPVLib.setOptionString("demuxer-max-back-bytes", if (isTv) "8MiB" else "16MiB")
        MPVLib.setOptionString("network-timeout", "30")
        MPVLib.setOptionString("tls-verify", "yes")
        ensureAndroidCaBundleFile(appContext)?.let { caFile ->
            MPVLib.setOptionString("tls-ca-file", caFile.absolutePath)
        }
        MPVLib.setOptionString("user-agent", "NotJustFin-Android")
        MPVLib.setOptionString("keep-open", "always")
        MPVLib.setOptionString("save-position-on-quit", "no")
        MPVLib.setOptionString("osd-level", "0")
        MPVLib.setOptionString("msg-level", "all=warn")

        // Subtitles & ASS/SSA support (libass) with Android system font directory for reliable glyph rendering
        MPVLib.setOptionString("sub-auto", "no")
        MPVLib.setOptionString("sub-visibility", "yes")
        MPVLib.setOptionString("sub-scale-by-window", "yes")
        MPVLib.setOptionString("embeddedfonts", "yes")
        MPVLib.setOptionString("sub-ass-vsfilter-aspect-compat", "yes")
        resolveMpvFontsDir(appContext)?.let { fontsDir ->
            MPVLib.setOptionString("sub-fonts-dir", fontsDir)
        }
        resolveMpvFontName("bold_sans")?.let { fontFamily ->
            MPVLib.setOptionString("sub-font", fontFamily)
        }
    }

    private fun observeCorePropertiesLocked() {
        MPVLib.observeProperty("time-pos", MPVLib.MPV_FORMAT_DOUBLE)
        MPVLib.observeProperty("duration", MPVLib.MPV_FORMAT_DOUBLE)
        MPVLib.observeProperty("pause", MPVLib.MPV_FORMAT_FLAG)
        MPVLib.observeProperty("paused-for-cache", MPVLib.MPV_FORMAT_FLAG)
        MPVLib.observeProperty("demuxer-cache-time", MPVLib.MPV_FORMAT_DOUBLE)
        MPVLib.observeProperty("eof-reached", MPVLib.MPV_FORMAT_FLAG)
        MPVLib.observeProperty("track-list/count", MPVLib.MPV_FORMAT_INT64)
        MPVLib.observeProperty("aid", MPVLib.MPV_FORMAT_STRING)
        MPVLib.observeProperty("sid", MPVLib.MPV_FORMAT_STRING)
        MPVLib.observeProperty("hwdec-current", MPVLib.MPV_FORMAT_STRING)
    }

    fun loadMedia(
        url: String,
        headers: Map<String, String> = emptyMap(),
        startPositionMs: Long = 0L,
        externalSubtitles: List<Pair<String, String>> = emptyList(),
        preferences: PlaybackPreferences = pendingPrefs,
        speed: Float = pendingSpeed,
        resizeModeIndex: Int = pendingResizeModeIndex,
        subtitleDelayMs: Long = pendingSubDelayMs,
        audioDelayMs: Long = pendingAudioDelayMs
    ) {
        pendingMediaUrl = url
        pendingHeaders = headers
        pendingStartPosMs = startPositionMs.coerceAtLeast(0L)
        pendingExternalSubs = externalSubtitles
        pendingPrefs = preferences
        pendingSpeed = speed
        pendingResizeModeIndex = resizeModeIndex
        pendingSubDelayMs = subtitleDelayMs
        pendingAudioDelayMs = audioDelayMs
        pendingSeekApplied = false
        fileLoaded = false
        reachedEof = false
        userManuallySelectedSub = externalSubtitles.isNotEmpty()
        synchronized(logLock) { recentErrorLogs.clear() }

        synchronized(mpvLock) {
            if (!initialized && !destroyed) {
                initialize()
            }
            if (!initialized || destroyed) return
            updateState {
                it.copy(
                    isBuffering = true,
                    isEnded = false,
                    errorMessage = null,
                    errorDetail = null,
                    positionMs = pendingStartPosMs
                )
            }
            applyPreferencesLocked(preferences)
            applyResizeModeLocked(resizeModeIndex)
            applySpeedLocked(speed)
            applySubtitleDelayLocked(subtitleDelayMs)
            applyAudioDelayLocked(audioDelayMs)
            applyHeadersLocked(headers)

            // Attach an already-valid SurfaceView immediately if callback hasn't run yet
            if (!surfaceAttached) {
                val existingSurface = currentSurfaceView?.holder?.surface
                if (existingSurface != null && existingSurface.isValid) {
                    attachSurfaceLocked(existingSurface)
                }
            }

            if (surfaceAttached) {
                pendingLoadQueued = false
                issueLoadFileLocked()
            } else {
                // Defer loadfile until surfaceCreated() binds EGL/VO so libmpv never reconfigures VO mid-open
                pendingLoadQueued = true
                mainHandler.postDelayed({
                    synchronized(mpvLock) {
                        if (!destroyed && initialized && pendingLoadQueued && !pendingMediaUrl.isNullOrBlank()) {
                            pendingLoadQueued = false
                            issueLoadFileLocked()
                        }
                    }
                }, 1_200L)
            }
        }
    }

    private fun issueLoadFileLocked() {
        val url = pendingMediaUrl ?: return
        if (pendingStartPosMs > 2_000L) {
            val startSec = String.format(Locale.US, "%.2f", pendingStartPosMs / 1000.0)
            runCatching { MPVLib.setPropertyString("start", startSec) }
        } else {
            runCatching { MPVLib.setPropertyString("start", "none") }
        }
        if (loadCommandIssued && !fileLoaded) {
            pendingSkipEndFiles++
        }
        loadCommandIssued = true
        runCatching { MPVLib.setPropertyBoolean("pause", false) }
        runCatching { MPVLib.command(arrayOf("loadfile", url, "replace")) }
    }

    private fun applyHeadersLocked(headers: Map<String, String>) {
        val formatted = formatMpvHttpHeaderFields(headers)
        if (formatted.isEmpty()) {
            if (hadCustomHeaders) {
                runCatching { MPVLib.setPropertyString("http-header-fields", "") }
                hadCustomHeaders = false
            }
            return
        }
        runCatching { MPVLib.setPropertyString("http-header-fields", formatted) }
        hadCustomHeaders = true
    }

    fun play() {
        synchronized(mpvLock) {
            if (!initialized || destroyed) return
            if (reachedEof) {
                reachedEof = false
                runCatching { MPVLib.command(arrayOf("seek", "0", "absolute")) }
            }
            runCatching { MPVLib.setPropertyBoolean("pause", false) }
        }
    }

    fun pause() {
        synchronized(mpvLock) {
            if (!initialized || destroyed) return
            runCatching { MPVLib.setPropertyBoolean("pause", true) }
        }
    }

    fun togglePlayPause() {
        if (state.isPlaying) pause() else play()
    }

    fun seekTo(positionMs: Long) {
        val clampedSec = (positionMs.coerceAtLeast(0L) / 1000.0)
        synchronized(mpvLock) {
            if (!initialized || destroyed) return
            reachedEof = false
            runCatching {
                MPVLib.command(arrayOf("seek", String.format(Locale.US, "%.3f", clampedSec), "absolute"))
            }
        }
        updateState { it.copy(positionMs = positionMs.coerceAtLeast(0L), isEnded = false) }
    }

    fun setSpeed(speed: Float) {
        pendingSpeed = speed
        synchronized(mpvLock) {
            if (!initialized || destroyed) return
            applySpeedLocked(speed)
        }
    }

    private fun applySpeedLocked(speed: Float) {
        runCatching { MPVLib.setPropertyDouble("speed", speed.coerceIn(0.25f, 3.0f).toDouble()) }
    }

    fun setSubtitleDelayMs(delayMs: Long) {
        pendingSubDelayMs = delayMs
        synchronized(mpvLock) {
            if (!initialized || destroyed) return
            applySubtitleDelayLocked(delayMs)
        }
    }

    private fun applySubtitleDelayLocked(delayMs: Long) {
        runCatching { MPVLib.setPropertyDouble("sub-delay", delayMs / 1000.0) }
    }

    fun setAudioDelayMs(delayMs: Long) {
        val clamped = delayMs.coerceIn(-2_000L, 2_000L)
        pendingAudioDelayMs = clamped
        synchronized(mpvLock) {
            if (!initialized || destroyed) return
            applyAudioDelayLocked(clamped)
        }
    }

    private fun applyAudioDelayLocked(delayMs: Long) {
        runCatching { MPVLib.setPropertyDouble("audio-delay", delayMs / 1000.0) }
    }

    fun setResizeMode(resizeModeIndex: Int) {
        pendingResizeModeIndex = resizeModeIndex
        synchronized(mpvLock) {
            if (!initialized || destroyed) return
            applyResizeModeLocked(resizeModeIndex)
        }
    }

    private fun applyResizeModeLocked(resizeModeIndex: Int) {
        when (resizeModeIndex) {
            1 -> { // Zoom (crop to fill screen while preserving aspect ratio)
                runCatching { MPVLib.setPropertyString("keepaspect", "yes") }
                runCatching { MPVLib.setPropertyDouble("panscan", 1.0) }
            }
            2 -> { // Fill (stretch to fill)
                runCatching { MPVLib.setPropertyDouble("panscan", 0.0) }
                runCatching { MPVLib.setPropertyString("keepaspect", "no") }
            }
            else -> { // Fit (default letterbox/pillarbox)
                runCatching { MPVLib.setPropertyString("keepaspect", "yes") }
                runCatching { MPVLib.setPropertyDouble("panscan", 0.0) }
            }
        }
    }

    fun applyPreferences(prefs: PlaybackPreferences) {
        pendingPrefs = prefs
        synchronized(mpvLock) {
            if (!initialized || destroyed) return
            applyPreferencesLocked(prefs)
        }
    }

    private fun applyPreferencesLocked(prefs: PlaybackPreferences) {
        val colorHex = when (prefs.subtitleColorKey) {
            "amber" -> "#FFF5A623"
            "yellow" -> "#FFFDE047"
            "cyan" -> "#FF67E8F9"
            else -> "#FFFFFFFF"
        }
        val backHex = when (prefs.subtitleBgStyle) {
            "none" -> "#00000000"
            "solid" -> "#E00A0C12"
            else -> "#910A0C12"
        }
        val subPos = when {
            prefs.subtitleBottomPadding <= 0.08f -> 96
            prefs.subtitleBottomPadding >= 0.15f -> 84
            else -> 92
        }
        val scaledSize = (46.0 * prefs.subtitleSizeScale.coerceIn(0.75f, 1.6f)).toInt()

        val mpvSubBold = prefs.subtitleFontKey == "bold_sans" || prefs.subtitleFontKey.isBlank()
        val fontFamily = resolveMpvFontName(prefs.subtitleFontKey)

        runCatching { MPVLib.setPropertyString("sub-color", colorHex) }
        runCatching { MPVLib.setPropertyString("sub-back-color", backHex) }
        runCatching { MPVLib.setPropertyInt("sub-pos", subPos) }
        runCatching { MPVLib.setPropertyInt("sub-font-size", scaledSize) }
        if (fontFamily != null) {
            runCatching { MPVLib.setPropertyString("sub-font", fontFamily) }
        }
        runCatching { MPVLib.setPropertyString("sub-bold", if (mpvSubBold) "yes" else "no") }
        runCatching {
            MPVLib.setPropertyString(
                "sub-ass-override",
                if (prefs.preserveEmbeddedAssStyles) "no" else "strip"
            )
        }
        // Dialogue boost + Night Mode via MPV native software volume (avoids lavfi since FFmpeg disables filters)
        val nightBoost = if (prefs.nightModeAudioEnabled && prefs.audioBoostDb <= 0) 4 else prefs.audioBoostDb
        val gainDb = nightBoost.coerceIn(0, 12)
        val baseVolume = (100.0 + gainDb * 8.33).coerceIn(100.0, 200.0)
        val targetVolume = (baseVolume * pendingVolumeMultiplier.coerceIn(0f, 1f)).coerceIn(0.0, 200.0)
        runCatching { MPVLib.setPropertyDouble("volume", targetVolume) }
        val spdifCodecs = buildAudioSpdifOption(
            mode = prefs.audioPassthroughMode,
            hdmiCaps = hdmiCapabilities,
            forceStereoDownmix = forceStereoDownmix
        )
        runCatching { MPVLib.setPropertyString("audio-spdif", spdifCodecs) }
        val targetChannels = resolveAudioChannelLayout(
            mode = prefs.audioPassthroughMode,
            hdmiCaps = hdmiCapabilities,
            forceStereoDownmix = forceStereoDownmix
        )
        runCatching { MPVLib.setPropertyString("audio-channels", targetChannels) }
        runCatching {
            val normalizeDownmix = targetChannels == "stereo" || prefs.nightModeAudioEnabled
            MPVLib.setPropertyString("audio-normalize-downmix", if (normalizeDownmix) "yes" else "no")
        }
        if (prefs.preferredAudioLanguage != "auto") {
            val iso2 = LanguageCatalog.toIso2(prefs.preferredAudioLanguage)
            val alangVal = listOfNotNull(prefs.preferredAudioLanguage, iso2).distinct().joinToString(",")
            runCatching { MPVLib.setPropertyString("alang", alangVal) }
        }
        if (prefs.preferredSubtitleLanguage != "off") {
            val iso2 = LanguageCatalog.toIso2(prefs.preferredSubtitleLanguage)
            val slangVal = listOfNotNull(prefs.preferredSubtitleLanguage, iso2).distinct().joinToString(",")
            runCatching { MPVLib.setPropertyString("slang", slangVal) }
        }
    }

    fun selectAudioTrack(trackId: Int) {
        synchronized(mpvLock) {
            if (!initialized || destroyed) return
            runCatching { MPVLib.setPropertyInt("aid", trackId) }
            refreshTracksAndTelemetryLocked()
        }
    }

    fun selectSubtitleTrack(trackId: Int) {
        userManuallySelectedSub = true
        synchronized(mpvLock) {
            if (!initialized || destroyed) return
            runCatching { MPVLib.setPropertyString("sub-visibility", "yes") }
            runCatching { MPVLib.setPropertyInt("sid", trackId) }
            refreshTracksAndTelemetryLocked()
        }
    }

    fun disableSubtitles() {
        userManuallySelectedSub = true
        synchronized(mpvLock) {
            if (!initialized || destroyed) return
            runCatching { MPVLib.setPropertyString("sid", "no") }
            refreshTracksAndTelemetryLocked()
        }
    }

    fun setSecondarySubtitleTrack(trackId: Int?) {
        pendingSecondarySid = trackId
        synchronized(mpvLock) {
            if (!initialized || destroyed) return
            if (trackId == null) {
                runCatching { MPVLib.setPropertyString("secondary-sid", "no") }
            } else {
                runCatching { MPVLib.setPropertyString("sub-visibility", "yes") }
                runCatching { MPVLib.setPropertyInt("secondary-sub-pos", 12) }
                runCatching { MPVLib.setPropertyInt("secondary-sid", trackId) }
            }
            updateState { it.copy(secondarySid = trackId) }
        }
    }

    fun setSleepFadeMultiplier(multiplier: Float) {
        val clamped = multiplier.coerceIn(0f, 1f)
        pendingVolumeMultiplier = clamped
        synchronized(mpvLock) {
            if (!initialized || destroyed) return
            val nightBoost = if (pendingPrefs.nightModeAudioEnabled && pendingPrefs.audioBoostDb <= 0) 4 else pendingPrefs.audioBoostDb
            val baseVolume = (100.0 + nightBoost.coerceIn(0, 12) * 8.33).coerceIn(100.0, 200.0)
            runCatching { MPVLib.setPropertyDouble("volume", (baseVolume * clamped).coerceIn(0.0, 200.0)) }
        }
    }

    fun addAndSelectExternalSubtitle(urlOrPath: String, title: String) {
        userManuallySelectedSub = true
        synchronized(mpvLock) {
            if (!initialized || destroyed) return
            runCatching { MPVLib.setPropertyString("sub-visibility", "yes") }
            runCatching {
                MPVLib.command(arrayOf("sub-add", urlOrPath, "select", title))
            }
            refreshTracksAndTelemetryLocked()
        }
    }

    fun currentPositionMs(): Long = state.positionMs
    fun currentDurationMs(): Long = state.durationMs
    fun isCurrentlyPlaying(): Boolean = state.isPlaying

    /**
     * Fast, deadlock-safe pre-exit hook invoked BEFORE route pop and orientation change.
     * Immediately halts native callbacks/state updates, removes the SurfaceHolder callback,
     * pauses playback, and detaches the EGL surface while the Android Surface is still valid.
     */
    fun prepareForExit() {
        destroyed = true
        pendingLoadQueued = false
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { currentSurfaceView?.holder?.removeCallback(this) }
        currentSurfaceView = null
        synchronized(mpvLock) {
            if (!initialized || nativeDestroyed.get()) return
            runCatching { MPVLib.removeObserver(this) }
            runCatching { MPVLib.removeLogObserver(this) }
            runCatching { MPVLib.setPropertyBoolean("pause", true) }
            runCatching { MPVLib.command(arrayOf("stop")) }
            if (surfaceAttached) {
                runCatching { MPVLib.setPropertyString("vo", "null") }
                runCatching { MPVLib.setPropertyString("force-window", "no") }
                runCatching { MPVLib.detachSurface() }
                surfaceAttached = false
            }
        }
    }

    fun detachSurfaceView(view: SurfaceView?) {
        runCatching { view?.holder?.removeCallback(this) }
        if (currentSurfaceView === view) {
            currentSurfaceView = null
        }
        synchronized(mpvLock) {
            if (!initialized || nativeDestroyed.get() || !surfaceAttached) return
            runCatching { MPVLib.setPropertyString("vo", "null") }
            runCatching { MPVLib.setPropertyString("force-window", "no") }
            runCatching { MPVLib.detachSurface() }
            surfaceAttached = false
        }
    }

    fun release() {
        // Flip destroyed BEFORE acquiring mpvLock so any native event callback exits immediately
        destroyed = true
        pendingLoadQueued = false
        mainHandler.removeCallbacksAndMessages(null)
        synchronized(mpvLock) {
            releaseInternalLocked()
        }
    }

    private fun releaseInternalLocked() {
        destroyed = true
        pendingLoadQueued = false
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { currentSurfaceView?.holder?.removeCallback(this) }
        currentSurfaceView = null
        if (initialized && nativeDestroyed.compareAndSet(false, true)) {
            runCatching { MPVLib.removeObserver(this) }
            runCatching { MPVLib.removeLogObserver(this) }
            runCatching { MPVLib.setPropertyBoolean("pause", true) }
            runCatching { MPVLib.command(arrayOf("stop")) }
            if (surfaceAttached) {
                runCatching { MPVLib.setPropertyString("vo", "null") }
                runCatching { MPVLib.setPropertyString("force-window", "no") }
                runCatching { MPVLib.detachSurface() }
                surfaceAttached = false
            }
            runCatching { MPVLib.destroy() }
            initialized = false
        }
        if (activeInstance === this) {
            activeInstance = null
        }
    }

    // --- SurfaceHolder.Callback ---

    override fun surfaceCreated(holder: SurfaceHolder) {
        if (destroyed) return
        attachSurface(holder.surface)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        if (destroyed) return
        synchronized(mpvLock) {
            if (!initialized || destroyed || nativeDestroyed.get()) return
            if (!surfaceAttached) {
                attachSurfaceLocked(holder.surface)
            }
            if (width > 0 && height > 0) {
                runCatching { MPVLib.setPropertyString("android-surface-size", "${width}x${height}") }
            }
        }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        synchronized(mpvLock) {
            if (!initialized || nativeDestroyed.get() || !surfaceAttached) return
            runCatching { MPVLib.setPropertyString("vo", "null") }
            runCatching { MPVLib.setPropertyString("force-window", "no") }
            runCatching { MPVLib.detachSurface() }
            surfaceAttached = false
        }
    }

    private fun attachSurface(surface: Surface) {
        synchronized(mpvLock) {
            if (!initialized && !destroyed) {
                initialize()
            }
            if (!initialized || destroyed) return
            attachSurfaceLocked(surface)
        }
    }

    private fun attachSurfaceLocked(surface: Surface) {
        if (!surface.isValid) return
        runCatching {
            MPVLib.attachSurface(surface)
            MPVLib.setPropertyString("force-window", "yes")
            MPVLib.setPropertyString("vo", activeVo)
            surfaceAttached = true
        }.onFailure {
            activeVo = "gpu"
            runCatching {
                MPVLib.setPropertyString("vo", "gpu")
                surfaceAttached = true
            }
        }
        if (surfaceAttached && pendingLoadQueued && !pendingMediaUrl.isNullOrBlank()) {
            pendingLoadQueued = false
            issueLoadFileLocked()
        }
    }

    // --- MPVLib.LogObserver ---

    override fun logMessage(prefix: String, level: Int, text: String) {
        if (destroyed) return
        if (level > MPVLib.MPV_LOG_LEVEL_NONE && level <= MPVLib.MPV_LOG_LEVEL_WARN) {
            val cleaned = text.trim().replace(Regex("\\s+"), " ")
            if (cleaned.isNotBlank()) {
                val entry = "[$prefix] $cleaned".take(160)
                runCatching { Log.w("NotJustFinMPV", entry) }
                synchronized(logLock) {
                    if (recentErrorLogs.size >= 12) {
                        recentErrorLogs.removeFirst()
                    }
                    recentErrorLogs.addLast(entry)
                }
            }
        }
    }

    private fun buildErrorDiagnosticDetail(): String {
        val url = pendingMediaUrl.orEmpty()
        val proxyErr = if (url.startsWith("http://127.0.0.1:")) {
            SmbProxyForegroundService.lastProxyError()
        } else {
            null
        }
        val mpvLines = synchronized(logLock) {
            val actionable = recentErrorLogs.filter { line ->
                !line.contains("ytdl_hook", ignoreCase = true) &&
                    !line.contains("youtube-dl", ignoreCase = true) &&
                    !line.contains("fontconfig", ignoreCase = true) &&
                    !line.contains("sub-font", ignoreCase = true)
            }
            val chosen = if (actionable.isNotEmpty()) actionable else recentErrorLogs.toList()
            chosen.distinct().takeLast(2)
        }
        return buildList {
            add("Engine: Built-in MPV")
            if (!proxyErr.isNullOrBlank()) add(proxyErr)
            addAll(mpvLines)
        }.joinToString(" · ").take(260)
    }

    // --- MPVLib.EventObserver (invoked on libmpv native event thread) ---

    override fun eventProperty(property: String) {
        // No-value property invalidation
    }

    override fun eventProperty(property: String, value: Long) {
        if (destroyed) return
        if (property == "track-list/count") {
            synchronized(mpvLock) {
                if (initialized && !destroyed) refreshTracksAndTelemetryLocked()
            }
        }
    }

    override fun eventProperty(property: String, value: Double) {
        if (destroyed) return
        when (property) {
            "time-pos" -> {
                if (!value.isNaN() && value >= 0.0) {
                    val posMs = (value * 1000.0).roundToLong()
                    updateState { it.copy(positionMs = posMs) }
                }
            }
            "duration" -> {
                if (!value.isNaN() && value > 0.0) {
                    val durMs = (value * 1000.0).roundToLong()
                    updateState { it.copy(durationMs = durMs) }
                }
            }
            "demuxer-cache-time" -> {
                if (!value.isNaN() && value >= 0.0) {
                    val bufMs = (value * 1000.0).roundToLong()
                    updateState { it.copy(bufferedMs = bufMs) }
                }
            }
        }
    }

    override fun eventProperty(property: String, value: Boolean) {
        if (destroyed) return
        when (property) {
            "pause" -> updateState { it.copy(isPlaying = !value && !it.isBuffering && !it.isEnded) }
            "paused-for-cache" -> updateState {
                it.copy(
                    isBuffering = value,
                    isPlaying = !value && !(MPVLib.getPropertyBoolean("pause") ?: false) && !it.isEnded
                )
            }
            "eof-reached" -> {
                if (value && fileLoaded) {
                    reachedEof = true
                    updateState {
                        it.copy(
                            isEnded = true,
                            isPlaying = false,
                            isBuffering = false,
                            positionMs = it.durationMs.takeIf { d -> d > 0L } ?: it.positionMs
                        )
                    }
                }
            }
        }
    }

    override fun eventProperty(property: String, value: String) {
        if (destroyed) return
        when (property) {
            "aid", "sid", "hwdec-current" -> {
                synchronized(mpvLock) {
                    if (initialized && !destroyed) refreshTracksAndTelemetryLocked()
                }
            }
        }
    }

    override fun event(eventId: Int) {
        if (destroyed) return
        when (eventId) {
            MPVLib.MPV_EVENT_FILE_LOADED -> {
                fileLoaded = true
                synchronized(mpvLock) {
                    if (!initialized || destroyed) return
                    // Attach any sideloaded SMB/offline subtitles
                    val subs = pendingExternalSubs
                    runCatching { MPVLib.setPropertyString("sub-visibility", "yes") }
                    subs.forEachIndexed { idx, (path, label) ->
                        val mode = if (idx == 0 && (pendingPrefs.preferredSubtitleLanguage != "off" || userManuallySelectedSub)) "select" else "auto"
                        runCatching { MPVLib.command(arrayOf("sub-add", path, mode, label)) }
                    }
                    if (!userManuallySelectedSub && pendingPrefs.preferredSubtitleLanguage == "off" && subs.isEmpty()) {
                        runCatching { MPVLib.setPropertyString("sid", "no") }
                    }
                    if (pendingStartPosMs > 2_000L && !pendingSeekApplied) {
                        pendingSeekApplied = true
                        val curPos = ((MPVLib.getPropertyDouble("time-pos") ?: 0.0) * 1000.0).roundToLong()
                        if (kotlin.math.abs(curPos - pendingStartPosMs) > 3_000L) {
                            runCatching {
                                MPVLib.command(
                                    arrayOf(
                                        "seek",
                                        String.format(Locale.US, "%.2f", pendingStartPosMs / 1000.0),
                                        "absolute"
                                    )
                                )
                            }
                        }
                    }
                    refreshTracksAndTelemetryLocked()
                }
                val paused = synchronized(mpvLock) {
                    runCatching { MPVLib.getPropertyBoolean("pause") ?: false }.getOrDefault(false)
                }
                updateState {
                    it.copy(
                        isBuffering = false,
                        isPlaying = !paused,
                        isEnded = false,
                        errorMessage = null
                    )
                }
            }

            MPVLib.MPV_EVENT_VIDEO_RECONFIG,
            MPVLib.MPV_EVENT_AUDIO_RECONFIG,
            MPVLib.MPV_EVENT_PLAYBACK_RESTART -> {
                synchronized(mpvLock) {
                    if (initialized && !destroyed) refreshTracksAndTelemetryLocked()
                }
                if (eventId == MPVLib.MPV_EVENT_PLAYBACK_RESTART) {
                    val paused = synchronized(mpvLock) {
                        runCatching { MPVLib.getPropertyBoolean("pause") ?: false }.getOrDefault(false)
                    }
                    updateState { it.copy(isBuffering = false, isPlaying = !paused) }
                }
            }

            MPVLib.MPV_EVENT_END_FILE -> {
                if (pendingSkipEndFiles > 0) {
                    pendingSkipEndFiles--
                    return
                }
                if (loadCommandIssued && !pendingLoadQueued && !fileLoaded && pendingMediaUrl != null) {
                    loadCommandIssued = false
                    val diagDetail = buildErrorDiagnosticDetail()
                    updateState {
                        it.copy(
                            isBuffering = false,
                            isPlaying = false,
                            errorMessage = "Built-in MPV could not open this media stream.",
                            errorDetail = diagDetail
                        )
                    }
                }
            }
        }
    }

    private fun refreshTracksAndTelemetryLocked() {
        val count = runCatching { MPVLib.getPropertyInt("track-list/count") ?: 0 }.getOrDefault(0)
        val audioList = mutableListOf<MpvTrackOption>()
        val subList = mutableListOf<MpvTrackOption>()
        var activeSubLabel = "Off"
        var selectedAudioCodecRaw = ""
        var selectedAudioTitleRaw = ""
        var selectedAudioChCount = 0

        for (i in 0 until count) {
            val type = runCatching { MPVLib.getPropertyString("track-list/$i/type") }.getOrNull() ?: continue
            val id = runCatching { MPVLib.getPropertyInt("track-list/$i/id") }.getOrNull() ?: continue
            val selected = runCatching { MPVLib.getPropertyBoolean("track-list/$i/selected") ?: false }.getOrDefault(false)
            val lang = runCatching { MPVLib.getPropertyString("track-list/$i/lang") }.getOrNull()?.takeIf { it.isNotBlank() }
            val title = runCatching { MPVLib.getPropertyString("track-list/$i/title") }.getOrNull()?.takeIf { it.isNotBlank() }
            val codec = runCatching { MPVLib.getPropertyString("track-list/$i/codec") }.getOrNull()?.takeIf { it.isNotBlank() }

            when (type) {
                "audio" -> {
                    val chCount = runCatching { MPVLib.getPropertyInt("track-list/$i/demux-channel-count") ?: 0 }.getOrDefault(0)
                    val chLabel = channelLabelForCount(chCount)
                    val prettyCodec = formatMpvAudioCodec(codec, title)
                    val displayLabel = listOfNotNull(
                        title ?: lang?.uppercase(Locale.US) ?: "Track $id",
                        prettyCodec.takeIf { it.isNotBlank() },
                        chLabel.takeIf { it.isNotBlank() }
                    ).distinct().joinToString(" · ")
                    audioList.add(
                        MpvTrackOption(
                            id = id,
                            type = "audio",
                            label = displayLabel,
                            language = lang,
                            codec = prettyCodec,
                            selected = selected,
                            rawTitle = title
                        )
                    )
                    if (selected) {
                        selectedAudioCodecRaw = codec.orEmpty()
                        selectedAudioTitleRaw = title.orEmpty()
                        selectedAudioChCount = chCount
                    }
                }

                "sub" -> {
                    val displayLabel = listOfNotNull(
                        title ?: lang?.uppercase(Locale.US) ?: "Subtitle $id",
                        codec?.uppercase(Locale.US)?.takeIf { it == "ASS" || it == "SSA" || it == "PGS" }
                    ).distinct().joinToString(" · ")
                    if (selected) activeSubLabel = displayLabel
                    subList.add(
                        MpvTrackOption(
                            id = id,
                            type = "sub",
                            label = displayLabel,
                            language = lang,
                            codec = codec,
                            selected = selected,
                            rawTitle = title
                        )
                    )
                }
            }
        }

        val width = runCatching { MPVLib.getPropertyInt("video-params/w") ?: 0 }.getOrDefault(0)
        val height = runCatching { MPVLib.getPropertyInt("video-params/h") ?: 0 }.getOrDefault(0)
        val rawVCodec = runCatching { MPVLib.getPropertyString("video-codec") }.getOrNull().orEmpty()
        val hwdecCur = runCatching { MPVLib.getPropertyString("hwdec-current") }.getOrNull().orEmpty()
        val fps = runCatching { (MPVLib.getPropertyDouble("container-fps") ?: 0.0).toFloat() }.getOrDefault(0f)
        val vBitrate = runCatching { (MPVLib.getPropertyDouble("video-bitrate") ?: 0.0).roundToLong() }.getOrDefault(0L)
        val gamma = runCatching { MPVLib.getPropertyString("video-params/gamma") }.getOrNull().orEmpty().lowercase(Locale.US)
        val colormatrix = runCatching { MPVLib.getPropertyString("video-params/colormatrix") }.getOrNull().orEmpty().lowercase(Locale.US)
        val primaries = runCatching { MPVLib.getPropertyString("video-params/primaries") }.getOrNull().orEmpty().lowercase(Locale.US)
        val sigPeak = runCatching { MPVLib.getPropertyDouble("video-params/sig-peak") ?: 1.0 }.getOrDefault(1.0)
        val audioCodecName = runCatching { MPVLib.getPropertyString("audio-codec-name") }.getOrNull().orEmpty()
        val audioChRuntime = runCatching { MPVLib.getPropertyInt("audio-params/channel-count") ?: 0 }.getOrDefault(0)

        val detectedHdr = when {
            colormatrix.contains("dolbyvision") || gamma.contains("dolbyvision") || rawVCodec.contains("dolby", ignoreCase = true) -> "Dolby Vision"
            gamma == "pq" || gamma.contains("2084") -> "HDR10"
            gamma == "hlg" -> "HLG"
            primaries == "bt.2020" && sigPeak > 1.2 -> "HDR10"
            else -> ""
        }
        val isToneMapped = detectedHdr.isNotBlank() && (forceToneMapping || !displayCaps.supportsAnyHdr)

        val prettyVideoCodec = formatMpvVideoCodec(rawVCodec, hwdecCur)
        val prettyAudioCodec = formatMpvAudioCodec(
            selectedAudioCodecRaw.ifBlank { audioCodecName },
            selectedAudioTitleRaw
        )
        val chCountFinal = if (selectedAudioChCount > 0) selectedAudioChCount else audioChRuntime

        val droppedFrames = runCatching {
            val voDrop = MPVLib.getPropertyInt("frame-drop-count") ?: 0
            val decDrop = MPVLib.getPropertyInt("decoder-frame-drop-count") ?: 0
            (voDrop + decDrop).coerceAtLeast(0).toLong()
        }.getOrDefault(0L)

        val telemetry = MpvTelemetrySnapshot(
            width = width,
            height = height,
            videoCodec = prettyVideoCodec,
            hwdecCurrent = hwdecCur,
            frameRate = fps,
            videoBitrateBps = vBitrate,
            hdrTag = detectedHdr,
            isToneMapped = isToneMapped,
            audioCodec = prettyAudioCodec,
            audioChannels = channelLabelForCount(chCountFinal),
            activeSubtitleLabel = activeSubLabel,
            droppedFrames = droppedFrames
        )

        updateState {
            it.copy(
                audioTracks = audioList,
                subtitleTracks = subList,
                telemetry = telemetry
            )
        }
    }

    private fun updateState(transform: (MpvPlaybackState) -> MpvPlaybackState) {
        val next = transform(state)
        state = next
        mainHandler.post {
            if (!destroyed) {
                onStateChanged(next)
            }
        }
    }

    companion object {
        private val mpvLock = Any()

        @Volatile
        private var activeInstance: MpvPlayerController? = null

        private val caBundleLock = Any()

        /**
         * Exports Android's system and user-trusted X.509 CA certificates into a PEM bundle inside
         * app cache so libmpv's GnuTLS/FFmpeg backend verifies Jellyfin HTTPS certificates with
         * `tls-verify=yes`, including user-installed private homelab CAs.
         */
        internal fun ensureAndroidCaBundleFile(context: Context): File? {
            return synchronized(caBundleLock) {
                runCatching {
                    val target = File(context.cacheDir, "mpv_android_ca_bundle.pem")
                    val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
                        init(null as KeyStore?)
                    }
                    val encoder = Base64.getMimeEncoder(64, byteArrayOf('\n'.code.toByte()))
                    val certs = tmf.trustManagers
                        .filterIsInstance<X509TrustManager>()
                        .flatMap { it.acceptedIssuers?.toList().orEmpty() }
                        .distinctBy { cert: X509Certificate -> cert.encoded.contentHashCode() }
                    if (certs.isEmpty()) return@runCatching target.takeIf { it.exists() && it.length() > 0L }

                    val pem = buildString(certs.size * 1500) {
                        for (cert in certs) {
                            append("-----BEGIN CERTIFICATE-----\n")
                            append(encoder.encodeToString(cert.encoded))
                            append("\n-----END CERTIFICATE-----\n")
                        }
                    }
                    val tempFile = File(context.cacheDir, "mpv_android_ca_bundle.pem.tmp")
                    tempFile.writeText(pem, Charsets.US_ASCII)
                    if (!tempFile.renameTo(target)) {
                        target.writeText(pem, Charsets.US_ASCII)
                        runCatching { tempFile.delete() }
                    }
                    target.takeIf { it.exists() && it.length() > 0L }
                }.getOrNull()
            }
        }

        internal fun resolveAudioChannelLayout(
            mode: String,
            hdmiCaps: HdmiAudioCapabilitySummary,
            forceStereoDownmix: Boolean = false
        ): String {
            if (forceStereoDownmix) return "stereo"
            return when (mode.lowercase(Locale.US)) {
                "pcm" -> "stereo"
                "force" -> "auto-safe"
                else -> if (!hdmiCaps.hasExternalBitstreamSink || !hdmiCaps.supportsPassthrough) {
                    "stereo"
                } else {
                    "auto-safe"
                }
            }
        }

        /**
         * Maps NotJustFin's `audioPassthroughMode` preference and detected HDMI sink capabilities to
         * mpv's `audio-spdif` codec list (`""` forces PCM decode).
         */
        internal fun buildAudioSpdifOption(
            mode: String,
            hdmiCaps: HdmiAudioCapabilitySummary,
            forceStereoDownmix: Boolean = false
        ): String {
            if (forceStereoDownmix && !mode.equals("force", ignoreCase = true)) return ""
            return when (mode.lowercase(Locale.US)) {
                "pcm" -> ""
                "force" -> "ac3,eac3,dts,dts-hd,truehd"
                else -> { // "auto"
                    if (!hdmiCaps.supportsPassthrough || !hdmiCaps.hasExternalBitstreamSink) return ""
                    val spdif = linkedSetOf<String>()
                    hdmiCaps.supportedLabels.forEach { label ->
                        when (label.uppercase(Locale.US)) {
                            "AC3" -> spdif += "ac3"
                            "E-AC3", "ATMOS" -> spdif += "eac3"
                            "DTS" -> spdif += "dts"
                            "DTS-HD" -> spdif += "dts-hd"
                            "TRUEHD" -> spdif += "truehd"
                        }
                    }
                    spdif.joinToString(",")
                }
            }
        }

        /**
         * Formats HTTP headers safely for mpv's comma-delimited `http-header-fields` list.
         * Strips headers containing commas or CR/LF (e.g., Jellyfin's `Authorization: MediaBrowser ...`
         * header) that mpv would otherwise split into malformed HTTP header lines; Jellyfin endpoints
         * authenticate cleanly via `X-Emby-Token` and the URL's `api_key` parameter.
         */
        internal fun formatMpvHttpHeaderFields(headers: Map<String, String>): String {
            if (headers.isEmpty()) return ""
            return headers.entries
                .mapNotNull { (rawKey, rawVal) ->
                    val k = rawKey.trim()
                    val v = rawVal.trim()
                    if (k.isBlank() || v.isBlank()) return@mapNotNull null
                    if (k.contains(',') || k.contains('\r') || k.contains('\n')) return@mapNotNull null
                    if (v.contains(',') || v.contains('\r') || v.contains('\n')) return@mapNotNull null
                    "$k: $v"
                }
                .joinToString(",")
        }

        private fun channelLabelForCount(count: Int): String = when (count) {
            8 -> "7.1"
            6 -> "5.1"
            2 -> "Stereo"
            1 -> "Mono"
            else -> if (count > 0) "${count}ch" else ""
        }

        private fun formatMpvVideoCodec(rawCodec: String, hwdec: String): String {
            val lower = rawCodec.lowercase(Locale.US)
            val base = when {
                lower.contains("hevc") || lower.contains("h265") -> "HEVC (H.265)"
                lower.contains("h264") || lower.contains("avc") -> "AVC (H.264)"
                lower.contains("av1") || lower.contains("dav1d") -> "AV1"
                lower.contains("vp9") -> "VP9"
                lower.contains("mpeg2") -> "MPEG-2"
                lower.contains("vc1") -> "VC-1"
                lower.contains("wmv") -> "WMV"
                rawCodec.isNotBlank() -> rawCodec.substringBefore(' ').uppercase(Locale.US)
                else -> "Built-in MPV"
            }
            val mode = if (hwdec.isNotBlank() && hwdec != "no") "HW" else "SW"
            return "$base · MPV $mode"
        }

        private fun resolveMpvFontsDir(context: Context): String? {
            val customDir = File(context.filesDir, "mpv_fonts")
            val hasCustomFonts = customDir.isDirectory && customDir.listFiles()?.any { f ->
                f.isFile && f.extension.lowercase(Locale.US) in setOf("ttf", "otf", "ttc")
            } == true
            if (hasCustomFonts) return customDir.absolutePath
            return if (File("/system/fonts").isDirectory) "/system/fonts" else null
        }

        private fun resolveFallbackAndroidFont(): String? {
            val candidates = listOf(
                "/system/fonts/Roboto-Regular.ttf",
                "/system/fonts/Roboto-Medium.ttf",
                "/system/fonts/NotoSans-Regular.ttf",
                "/system/fonts/NotoSansCJK-Regular.ttc",
                "/system/fonts/NotoSansCJK-Regular.ttf",
                "/system/fonts/DroidSansFallback.ttf",
                "/system/fonts/DroidSans.ttf"
            )
            return candidates.firstOrNull { File(it).isFile }
        }

        private fun resolveMpvFontName(fontKey: String): String? {
            return when (fontKey) {
                "serif" -> if (File("/system/fonts/NotoSerif-Regular.ttf").isFile) "Noto Serif" else "Droid Serif"
                "mono" -> if (File("/system/fonts/DroidSansMono.ttf").isFile) "Droid Sans Mono" else "monospace"
                else -> resolveFallbackAndroidFont()?.let { path ->
                    when {
                        path.contains("Roboto", ignoreCase = true) -> "Roboto"
                        path.contains("NotoSansCJK", ignoreCase = true) -> "Noto Sans CJK JP"
                        else -> "Noto Sans"
                    }
                }
            }
        }

        private fun formatMpvAudioCodec(rawCodec: String?, titleHint: String?): String {
            val c = rawCodec?.lowercase(Locale.US).orEmpty()
            val t = titleHint?.lowercase(Locale.US).orEmpty()
            return when {
                t.contains("atmos") || c.contains("atmos") -> "Dolby Atmos"
                c.contains("truehd") -> "TrueHD"
                t.contains("dts:x") || t.contains("dts-x") || c.contains("dtsx") -> "DTS:X"
                t.contains("dts-hd") || c.contains("dts-hd") -> "DTS-HD MA"
                c.contains("dts") || c.contains("dca") -> "DTS"
                c.contains("eac3") || c.contains("e-ac-3") -> "Dolby Digital+"
                c.contains("ac3") -> "Dolby Digital"
                c.contains("flac") -> "FLAC"
                c.contains("opus") -> "Opus"
                c.contains("aac") -> "AAC"
                c.contains("mp3") -> "MP3"
                c.isNotBlank() -> c.uppercase(Locale.US)
                else -> ""
            }
        }
    }
}
