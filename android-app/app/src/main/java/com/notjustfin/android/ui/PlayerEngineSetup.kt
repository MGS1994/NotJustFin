package com.notjustfin.android.ui

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.Looper
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.text.TextRenderer
import androidx.media3.extractor.DefaultExtractorsFactory
import com.notjustfin.android.MainActivity
import com.notjustfin.android.data.JellyfinClient
import com.notjustfin.android.data.OfflineDownloadManager
import com.notjustfin.android.data.PlaybackPreferences
import com.notjustfin.android.data.SeriesTrackMemoryResolver
import com.notjustfin.android.data.SeriesTrackPreference
import com.notjustfin.android.data.ServerSession
import com.notjustfin.android.data.SmbShareConfig
import com.notjustfin.android.data.SyncPlayManager
import com.notjustfin.android.data.TrackMatchCandidate
import com.notjustfin.android.data.UnifiedMediaItem
import com.notjustfin.android.data.UnifiedMediaMapper
import com.notjustfin.android.player.DisplayDynamicRangeCaps
import com.notjustfin.android.player.DisplayHdrCapabilitiesHelper
import com.notjustfin.android.player.DolbyVisionFallbackCodecSelector
import com.notjustfin.android.player.ExternalPlayerLauncher
import com.notjustfin.android.player.HdmiAudioCapabilitiesHelper
import com.notjustfin.android.player.HdmiAudioCapabilitySummary
import com.notjustfin.android.player.LanguageCatalog
import com.notjustfin.android.player.OffsetTextRenderer
import com.notjustfin.android.player.PlaybackPersistenceCoordinator
import com.notjustfin.android.player.PlayerEngineRouter
import com.notjustfin.android.player.TvFrameRateMatcher
import com.notjustfin.android.smb.OfflineDownloadRecord
import com.notjustfin.android.smb.OpenMetadataClient
import com.notjustfin.android.smb.SmbCatalogDatabase
import com.notjustfin.android.smb.SmbMediaRecord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.ArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

@Stable
internal class PlayerTransportCoordinator(
    private val context: Context,
    private val activity: Activity?,
    private val mainActivity: MainActivity?,
    private val audioManager: AudioManager,
    private val maxMusicVol: Int,
    private val scope: CoroutineScope,
    private val initialItem: UnifiedMediaItem,
    private val isTv: Boolean,
    private val skipBackSeconds: Int,
    private val skipForwardSeconds: Int,
    private val sessionState: PlayerSessionState,
    private val itemState: PlayerItemState,
    private val getExoPlayer: () -> ExoPlayer,
    private val getJellyfinSession: () -> ServerSession?,
    private val getIsUsingMpv: () -> Boolean,
    private val getIsSyncPlayActive: () -> Boolean,
    private val onExternalProgress: (UnifiedMediaItem, Long) -> Unit,
    private val onBack: () -> Unit
) {
    fun currentActivePositionMs(): Long {
        return if (getIsUsingMpv()) {
            sessionState.latestMpvController.get()?.currentPositionMs()?.coerceAtLeast(0L) ?: itemState.positionMs
        } else {
            runCatching { getExoPlayer().currentPosition.coerceAtLeast(0L) }.getOrDefault(itemState.positionMs)
        }
    }

    fun currentActiveDurationMs(): Long {
        return if (getIsUsingMpv()) {
            sessionState.latestMpvController.get()?.currentDurationMs()?.coerceAtLeast(0L) ?: itemState.durationMs
        } else {
            runCatching { getExoPlayer().duration.coerceAtLeast(0L) }.getOrDefault(itemState.durationMs)
        }
    }

    fun isActivePlaying(): Boolean {
        return if (getIsUsingMpv()) {
            sessionState.latestMpvController.get()?.isCurrentlyPlaying() ?: sessionState.isPlaying
        } else {
            runCatching { getExoPlayer().isPlaying }.getOrDefault(sessionState.isPlaying)
        }
    }

    fun playActivePlayer(emitSyncPlay: Boolean = true) {
        if (getIsUsingMpv()) {
            sessionState.latestMpvController.get()?.play()
        } else {
            getExoPlayer().play()
        }
        if (emitSyncPlay && getIsSyncPlayActive()) {
            SyncPlayManager.sendUnpause(getJellyfinSession())
        }
    }

    fun pauseActivePlayer(emitSyncPlay: Boolean = true) {
        if (getIsUsingMpv()) {
            sessionState.latestMpvController.get()?.pause()
        } else {
            getExoPlayer().pause()
        }
        if (emitSyncPlay && getIsSyncPlayActive()) {
            SyncPlayManager.sendPause(getJellyfinSession())
        }
    }

    fun toggleActivePlayPause() {
        if (isActivePlaying()) pauseActivePlayer(emitSyncPlay = true) else playActivePlayer(emitSyncPlay = true)
    }

    fun seekActivePlayer(targetMs: Long, emitSyncPlay: Boolean = true) {
        val clamped = targetMs.coerceAtLeast(0L)
        if (getIsUsingMpv()) {
            sessionState.latestMpvController.get()?.seekTo(clamped)
        } else {
            getExoPlayer().seekTo(clamped)
        }
        if (emitSyncPlay && getIsSyncPlayActive()) {
            SyncPlayManager.sendSeek(getJellyfinSession(), clamped)
        }
    }

    fun seekByDelta(deltaMs: Long) {
        val target = (currentActivePositionMs() + deltaMs).coerceIn(0L, itemState.durationMs.coerceAtLeast(1L))
        seekActivePlayer(target)
        itemState.positionMs = target
        itemState.latestPositionRef.set(target)
        sessionState.seekBadgeOnLeft = deltaMs < 0L
        sessionState.seekBadgeText = if (deltaMs < 0L) "-${skipBackSeconds}s" else "+${skipForwardSeconds}s"
        sessionState.hudInteractionTick++
    }

    fun switchToBuiltInMpv(reason: String, showToast: Boolean = true) {
        val capturedPos = maxOf(
            runCatching { getExoPlayer().currentPosition.coerceAtLeast(0L) }.getOrDefault(0L),
            itemState.latestPositionRef.get(),
            itemState.positionMs
        )
        if (capturedPos > 0L) {
            itemState.latestPositionRef.set(capturedPos)
            itemState.positionMs = capturedPos
        }
        runCatching {
            val exo = getExoPlayer()
            exo.playWhenReady = false
            exo.stop()
            exo.clearMediaItems()
        }
        itemState.activeCompressedPassthrough = false
        itemState.playerError = null
        itemState.playerErrorDetail = null
        itemState.autoRetryCount = 0
        sessionState.isBuffering = true
        itemState.mpvFallbackReason = reason
        itemState.mpvFallbackTriggered = true
        if (showToast) {
            sessionState.toastLabel = "Built-in MPV · $reason"
        }
    }

    fun applyVolumeFraction(nextFraction: Float) {
        val clamped = nextFraction.coerceIn(0f, 1f)
        sessionState.volumeFraction = clamped
        val targetVol = (clamped * maxMusicVol).toInt().coerceIn(0, maxMusicVol)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
        sessionState.showVolumePill = true
        sessionState.showBrightnessPill = false
        sessionState.pillHideTick++
        sessionState.hudInteractionTick++
    }

    fun applyBrightnessFraction(nextFraction: Float) {
        val clamped = nextFraction.coerceIn(0.05f, 1f)
        sessionState.brightnessLevel = clamped
        activity?.window?.let { win ->
            val lp = win.attributes
            lp.screenBrightness = clamped
            win.attributes = lp
        }
        sessionState.showBrightnessPill = true
        sessionState.showVolumePill = false
        sessionState.pillHideTick++
        sessionState.hudInteractionTick++
    }

    fun cancelTvTimelineScrub() {
        sessionState.scrubCommitJob?.cancel()
        sessionState.scrubCommitJob = null
        itemState.isScrubbing = false
        itemState.scrubPositionMs = itemState.positionMs
        itemState.scrubStreakCount = 0
        itemState.scrubLastDir = 0
        itemState.scrubStepLabel = ""
        sessionState.hudInteractionTick++
    }

    fun commitTvTimelineScrub() {
        sessionState.scrubCommitJob?.cancel()
        sessionState.scrubCommitJob = null
        if (!itemState.isScrubbing) return
        val target = itemState.scrubPositionMs.coerceIn(0L, itemState.durationMs.coerceAtLeast(1L))
        seekActivePlayer(target)
        itemState.positionMs = target
        itemState.latestPositionRef.set(target)
        itemState.isScrubbing = false
        itemState.scrubStreakCount = 0
        itemState.scrubLastDir = 0
        itemState.scrubStepLabel = ""
        sessionState.hudInteractionTick++
    }

    fun stepTvTimelineScrub(direction: Int) {
        val safeDur = itemState.durationMs.coerceAtLeast(1L)
        val now = System.currentTimeMillis()
        if (!itemState.isScrubbing) {
            val base = currentActivePositionMs().coerceAtLeast(0L)
            itemState.scrubOriginMs = base
            itemState.scrubPositionMs = base
            itemState.isScrubbing = true
            itemState.scrubStreakCount = 1
            itemState.scrubLastDir = direction
        } else if (direction == itemState.scrubLastDir && (now - itemState.scrubLastEventMs) <= 650L) {
            itemState.scrubStreakCount++
        } else {
            itemState.scrubStreakCount = 1
            itemState.scrubLastDir = direction
        }
        itemState.scrubLastEventMs = now
        val (stepMs, stepLabel) = when {
            itemState.scrubStreakCount <= 3 -> 10_000L to "10s"
            itemState.scrubStreakCount <= 7 -> 30_000L to "30s"
            itemState.scrubStreakCount <= 12 -> 60_000L to "1m"
            itemState.scrubStreakCount <= 18 -> 120_000L to "2m"
            else -> 300_000L to "5m"
        }
        itemState.scrubStepLabel = stepLabel
        itemState.scrubPositionMs = (itemState.scrubPositionMs + direction * stepMs).coerceIn(0L, safeDur)
        sessionState.hudInteractionTick++
        sessionState.scrubCommitJob?.cancel()
        sessionState.scrubCommitJob = scope.launch {
            delay(450L)
            commitTvTimelineScrub()
        }
    }

    fun exitPlayerSafely() {
        if (sessionState.exitRequested) return
        sessionState.exitRequested = true
        mainActivity?.isPlayerActiveForPip = false
        sessionState.playbackNotifRef.getAndSet(null)?.release()
        val capPos = currentActivePositionMs()
        val capDur = currentActiveDurationMs()
        if (capPos > 0L) itemState.latestPositionRef.set(capPos)
        if (capDur > 0L) itemState.latestDurationRef.set(capDur)
        if (getIsUsingMpv()) {
            sessionState.latestMpvController.get()?.prepareForExit()
        } else {
            runCatching {
                val exo = getExoPlayer()
                exo.playWhenReady = false
                exo.pause()
            }
        }
        restoreNonPlayerWindow(activity, isTv)
        onBack()
    }

    fun handlePlayerBack(
        isSkipPillVisible: Boolean,
        activeSkipKey: String?,
        isUpNextVisible: Boolean
    ) {
        when {
            itemState.drawerTab != null -> itemState.drawerTab = null
            itemState.isScrubbing -> cancelTvTimelineScrub()
            isTv && isSkipPillVisible && itemState.skipPillFocused && !sessionState.showHud -> {
                itemState.dismissedSkipSegmentKey = activeSkipKey
                itemState.skipPillFocused = false
            }
            isTv && isUpNextVisible && itemState.upNextFocused -> {
                itemState.upNextDismissed = true
                itemState.upNextFocused = false
            }
            sessionState.isLocked -> {
                sessionState.showHud = true
                sessionState.hudInteractionTick++
            }
            isTv && sessionState.showHud -> sessionState.showHud = false
            else -> exitPlayerSafely()
        }
    }

    fun launchInExternalPlayer(
        launcher: ManagedActivityResultLauncher<android.content.Intent, androidx.activity.result.ActivityResult>
    ) {
        val livePos = maxOf(currentActivePositionMs(), itemState.latestPositionRef.get(), itemState.positionMs).coerceAtLeast(0L)
        if (getIsUsingMpv()) {
            sessionState.latestMpvController.get()?.pause()
        } else {
            val exo = getExoPlayer()
            exo.playWhenReady = false
            exo.pause()
        }
        itemState.latestPositionRef.set(livePos)
        itemState.drawerTab = null
        scope.launch {
            val itemForExternal = initialItem.copy(jellyfinItem = itemState.jfItem ?: initialItem.jellyfinItem)
            val resolved = ExternalPlayerLauncher.resolveSpec(context, getJellyfinSession(), itemForExternal, livePos)
            resolved.onSuccess { spec ->
                val baseIntent = ExternalPlayerLauncher.buildIntent(spec)
                if (!ExternalPlayerLauncher.hasCompatiblePlayer(context, baseIntent)) {
                    sessionState.toastLabel = "No external video player installed (install VLC, mpv, or Kodi)"
                    return@onSuccess
                }
                val launched = runCatching {
                    launcher.launch(ExternalPlayerLauncher.buildChooserIntent(spec))
                    true
                }.getOrDefault(false)
                sessionState.toastLabel = if (launched) "Opening in external player..." else "Could not open external player"
            }.onFailure { err ->
                sessionState.toastLabel = err.message ?: "Unable to prepare external playback"
            }
        }
    }

    fun onExternalPlayerReturned(returnedMs: Long?) {
        if (returnedMs != null && returnedMs > 0L) {
            seekActivePlayer(returnedMs)
            itemState.positionMs = returnedMs
            itemState.latestPositionRef.set(returnedMs)
            onExternalProgress(initialItem, returnedMs)
            sessionState.toastLabel = "Synced position from external player"
        }
    }
}

@OptIn(UnstableApi::class)
internal fun buildPlayerExoInstance(
    context: Context,
    isTv: Boolean,
    preferExtensionDecoders: Boolean,
    fallbackDvToHevc: Boolean,
    audioPassthroughMode: String,
    runtimeForceStereoPcm: Boolean,
    hdmiAudioSummary: HdmiAudioCapabilitySummary,
    jellyfinSession: ServerSession?,
    subtitleOffsetRef: AtomicLong
): ExoPlayer {
    val effectiveExtensionMode = when {
        runtimeForceStereoPcm && preferExtensionDecoders ->
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
        audioPassthroughMode.equals("force", ignoreCase = true) ->
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
        preferExtensionDecoders ->
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
        else ->
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
    }
    val renderersFactory = object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean
        ): AudioSink {
            return HdmiAudioCapabilitiesHelper.buildAudioSink(
                context = context,
                mode = audioPassthroughMode,
                enableFloatOutput = enableFloatOutput,
                enableAudioTrackPlaybackParams = enableAudioTrackPlaybackParams,
                forceStereoPcm = runtimeForceStereoPcm,
                hdmiCaps = hdmiAudioSummary
            )
        }

        override fun buildTextRenderers(
            context: Context,
            output: TextOutput,
            outputLooper: Looper,
            extensionRendererMode: Int,
            out: ArrayList<Renderer>
        ) {
            val startIdx = out.size
            super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, out)
            for (i in startIdx until out.size) {
                (out[i] as? TextRenderer)?.experimentalSetLegacyDecodingEnabled(true)
                out[i] = OffsetTextRenderer(out[i]) { subtitleOffsetRef.get() }
            }
        }
    }
        .setMediaCodecSelector(DolbyVisionFallbackCodecSelector(fallbackDvToHevc))
        .setExtensionRendererMode(effectiveExtensionMode)
        .setEnableDecoderFallback(true)
        .setAllowedVideoJoiningTimeMs(5_000L)

    val streamingOkHttp = JellyfinClient.newHttpClientBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .apply {
            if (jellyfinSession != null) {
                val targetHost = runCatching { Uri.parse(jellyfinSession.serverUrl).host }.getOrNull()
                val headers = JellyfinClient.httpHeaders(jellyfinSession)
                addInterceptor { chain ->
                    val req = chain.request()
                    val shouldAttachAuth = targetHost.isNullOrBlank() ||
                        req.url.host.equals(targetHost, ignoreCase = true)
                    val nextReq = if (shouldAttachAuth) {
                        req.newBuilder().apply {
                            headers.forEach { (k, v) -> header(k, v) }
                        }.build()
                    } else {
                        req
                    }
                    chain.proceed(nextReq)
                }
            }
        }
        .build()

    val okHttpFactory = OkHttpDataSource.Factory(streamingOkHttp)
        .setUserAgent("NotJustFin-Android")
    @Suppress("DEPRECATION")
    val extractorsFactory = DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true)
        .experimentalSetTextTrackTranscodingEnabled(false)
    @Suppress("DEPRECATION")
    val mediaSourceFactory = DefaultMediaSourceFactory(
        DefaultDataSource.Factory(context, okHttpFactory),
        extractorsFactory
    ).experimentalParseSubtitlesDuringExtraction(false)

    val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            if (isTv) 15_000 else 20_000,
            if (isTv) 35_000 else 60_000,
            2_000,
            4_000
        )
        .setPrioritizeTimeOverSizeThresholds(true)
        .build()

    val audioAttrs = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()

    return ExoPlayer.Builder(context, renderersFactory)
        .setMediaSourceFactory(mediaSourceFactory)
        .setLoadControl(loadControl)
        .setAudioAttributes(audioAttrs, true)
        .setHandleAudioBecomingNoisy(true)
        .build().apply {
            playWhenReady = true
        }
}

@OptIn(UnstableApi::class)
internal fun createExoPlayerListener(
    exoPlayer: ExoPlayer,
    context: Context,
    activity: Activity?,
    mainActivity: MainActivity?,
    scope: CoroutineScope,
    smbDb: SmbCatalogDatabase,
    initialItem: UnifiedMediaItem,
    jellyfinSession: ServerSession?,
    isExternal: Boolean,
    isOffline: Boolean,
    isSmb: Boolean,
    isTv: Boolean,
    displaySupportsDv: Boolean,
    displayHdrCaps: DisplayDynamicRangeCaps,
    sessionState: PlayerSessionState,
    itemState: PlayerItemState,
    transport: PlayerTransportCoordinator,
    getLatestDirectPlayOnly: () -> Boolean,
    getLatestEffectiveProfile: () -> StreamProfile,
    getLatestAudioPassthroughMode: () -> String,
    getLatestFallbackDvToHevc: () -> Boolean,
    getLatestIsDolbyVisionItem: () -> Boolean,
    getLatestPlaybackPreferences: () -> PlaybackPreferences,
    onUpdatePreferences: (PlaybackPreferences) -> Unit
): Player.Listener = object : Player.Listener {
    override fun onPlaybackStateChanged(playbackState: Int) {
        sessionState.isBuffering = playbackState == Player.STATE_BUFFERING
        if (playbackState == Player.STATE_READY) {
            itemState.playerError = null
            itemState.autoRetryCount = 0
            itemState.isPlaybackEnded = false
            if (exoPlayer.duration > 0L) {
                itemState.durationMs = exoPlayer.duration
                itemState.latestDurationRef.set(exoPlayer.duration)
            }
        } else if (playbackState == Player.STATE_ENDED) {
            val finalDur = maxOf(
                exoPlayer.duration.coerceAtLeast(0L),
                itemState.durationMs,
                itemState.latestDurationRef.get()
            )
            if (finalDur > 0L) {
                itemState.durationMs = finalDur
                itemState.latestDurationRef.set(finalDur)
                itemState.positionMs = finalDur
                itemState.latestPositionRef.set(finalDur)
            }
            if (sessionState.sleepOption.endOfVideo) {
                itemState.sleepEndedPlayback = true
                exoPlayer.pause()
                sessionState.sleepOption = SleepTimerOption.OFF
            }
            itemState.isPlaybackEnded = true
            if (isTv) {
                PlaybackPersistenceCoordinator.removeWatchNextAsync(context, initialItem.id)
            }
        }
    }

    override fun onVideoSizeChanged(videoSize: VideoSize) {
        if (videoSize.width > 0 && videoSize.height > 0) {
            sessionState.videoWidth = videoSize.width
            sessionState.videoHeight = videoSize.height
            mainActivity?.activeVideoWidth = videoSize.width
            mainActivity?.activeVideoHeight = videoSize.height
            val tag = resolutionLabelFor(videoSize.width, videoSize.height)
            itemState.telemetry = itemState.telemetry.copy(
                resolutionTag = tag.ifBlank { itemState.telemetry.resolutionTag },
                dimensionsText = "${videoSize.width} × ${videoSize.height}"
            )
        }
    }

    override fun onTracksChanged(tracks: Tracks) {
        val currentTelemetry = itemState.telemetry
        val audioList = mutableListOf<EmbeddedTrackOption>()
        val subList = mutableListOf<EmbeddedTrackOption>()
        var vCodec = currentTelemetry.videoCodec
        var vRes = currentTelemetry.resolutionTag
        var vDims = currentTelemetry.dimensionsText
        var vHdr = currentTelemetry.hdrTag
        var vFps = currentTelemetry.frameRate
        var vBitrate = currentTelemetry.videoBitrate
        var aCodec = ""
        var aChannels = ""
        var activeSubLabel = "Off"
        var hasAnyAudioGroup = false
        var hasAnySupportedAudio = false
        val prefs = getLatestPlaybackPreferences()

        for (group in tracks.groups) {
            when (group.type) {
                C.TRACK_TYPE_VIDEO -> {
                    for (i in 0 until group.length) {
                        if (group.isTrackSelected(i)) {
                            val fmt = group.getTrackFormat(i)
                            val rawMime = fmt.sampleMimeType?.substringAfter("/")?.uppercase() ?: "VIDEO"
                            val rawCodecs = fmt.codecs?.lowercase().orEmpty()
                            vCodec = when {
                                fmt.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION || rawCodecs.startsWith("dvhe") || rawCodecs.startsWith("dvh1") -> "Dolby Vision (HEVC)"
                                rawMime.contains("HEVC") || rawMime.contains("H265") -> "HEVC (H.265)"
                                rawMime.contains("AVC") || rawMime.contains("H264") -> "AVC (H.264)"
                                rawMime.contains("AV01") -> "AV1"
                                rawMime.contains("VP9") -> "VP9"
                                else -> rawMime
                            }
                            val detectedHdr = when {
                                fmt.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION || rawCodecs.startsWith("dvhe") || rawCodecs.startsWith("dvh1") -> "Dolby Vision"
                                fmt.colorInfo?.colorTransfer == C.COLOR_TRANSFER_ST2084 -> "HDR10"
                                fmt.colorInfo?.colorTransfer == C.COLOR_TRANSFER_HLG -> "HLG"
                                else -> ""
                            }
                            if (detectedHdr.isNotBlank()) vHdr = detectedHdr
                            if (fmt.width > 0 && fmt.height > 0) {
                                vDims = "${fmt.width} × ${fmt.height}"
                                vRes = resolutionLabelFor(fmt.width, fmt.height)
                            }
                            if (fmt.frameRate > 0f) {
                                vFps = String.format("%.2f fps", fmt.frameRate)
                                if (isTv && prefs.tvAutoFrameRate && itemState.matchedDisplayHz == null && fmt.frameRate > 15f) {
                                    val detectedFps = fmt.frameRate
                                    scope.launch(Dispatchers.Main) {
                                        val appliedHz = TvFrameRateMatcher.matchFrameRate(activity, detectedFps)
                                        if (appliedHz != null) {
                                            itemState.matchedDisplayHz = appliedHz
                                            sessionState.toastLabel = String.format("Display matched: %.2f Hz", appliedHz)
                                        }
                                    }
                                }
                            }
                            if (DisplayHdrCapabilitiesHelper.isDolbyVisionProfile5(fmt.codecs) &&
                                !itemState.detectedDvProfile5
                            ) {
                                itemState.detectedDvProfile5 = true
                                if (!displaySupportsDv &&
                                    prefs.playerEngineMode.equals("auto", ignoreCase = true) &&
                                    !itemState.mpvFallbackTriggered
                                ) {
                                    transport.switchToBuiltInMpv("Dolby Vision Profile 5 GPU tone-mapping")
                                    return
                                } else if (getLatestFallbackDvToHevc()) {
                                    sessionState.toastLabel = "Dolby Vision Profile 5 detected — using native decoder"
                                }
                            }
                            if ((isSmb || isOffline) &&
                                detectedHdr.isNotBlank() &&
                                !displayHdrCaps.supportsAnyHdr &&
                                prefs.playerEngineMode.equals("auto", ignoreCase = true) &&
                                !itemState.mpvFallbackTriggered
                            ) {
                                transport.switchToBuiltInMpv("On-device HDR→SDR GPU tone-mapping")
                                return
                            }
                            if (fmt.bitrate > 0) {
                                vBitrate = String.format("%.1f Mbps", fmt.bitrate / 1_000_000f)
                            }
                        }
                    }
                }

                C.TRACK_TYPE_AUDIO -> {
                    hasAnyAudioGroup = true
                    for (i in 0 until group.length) {
                        val supported = group.isTrackSupported(i)
                        if (supported) hasAnySupportedAudio = true
                        val fmt = group.getTrackFormat(i)
                        val lang = fmt.language?.uppercase() ?: "Original"
                        val codec = formatAudioCodecLabel(fmt.sampleMimeType, fmt.codecs)
                        val ch = when (fmt.channelCount) {
                            8 -> "7.1"
                            6 -> "5.1"
                            2 -> "Stereo"
                            1 -> "Mono"
                            else -> ""
                        }
                        val title = listOf(fmt.label ?: lang, codec, ch)
                            .filter { it.isNotBlank() }
                            .joinToString(" · ")
                        if (group.isTrackSelected(i)) {
                            aCodec = codec
                            aChannels = ch
                            itemState.activeCompressedPassthrough =
                                !getLatestAudioPassthroughMode().equals("pcm", ignoreCase = true) &&
                                    HdmiAudioCapabilitiesHelper.isCompressedBitstreamMime(fmt.sampleMimeType) &&
                                    !itemState.preferExtensionDecoders
                        }
                        if (supported) {
                            audioList.add(
                                EmbeddedTrackOption(
                                    group = group,
                                    trackIndex = i,
                                    label = title,
                                    selected = group.isTrackSelected(i),
                                    language = fmt.language,
                                    trackTitle = fmt.label?.trim()?.takeIf { it.isNotBlank() }
                                )
                            )
                        }
                    }
                }

                C.TRACK_TYPE_TEXT -> {
                    for (i in 0 until group.length) {
                        if (group.isTrackSupported(i)) {
                            val fmt = group.getTrackFormat(i)
                            val label = fmt.label ?: fmt.language?.uppercase() ?: "Subtitle ${subList.size + 1}"
                            val selected = group.isTrackSelected(i)
                            if (selected) activeSubLabel = label
                            subList.add(
                                EmbeddedTrackOption(
                                    group = group,
                                    trackIndex = i,
                                    label = label,
                                    selected = selected,
                                    language = fmt.language,
                                    trackTitle = fmt.label?.trim()?.takeIf { it.isNotBlank() }
                                )
                            )
                        }
                    }
                }
            }
        }

        val finalRes = vRes.ifBlank { initialItem.resolutionLabel.orEmpty() }
        val finalHdr = vHdr.ifBlank { initialItem.hdrLabel.orEmpty() }
        val finalAudioBadge = when {
            aCodec.equals("Dolby Atmos", true) || aCodec.equals("DTS:X", true) || aCodec.equals("DTS-HD MA", true) -> aCodec
            aCodec.isNotBlank() && (aChannels == "5.1" || aChannels == "7.1") -> "$aCodec $aChannels"
            aCodec.isNotBlank() -> aCodec
            else -> initialItem.audioLabel.orEmpty()
        }
        itemState.embeddedAudioTracks = audioList
        itemState.embeddedSubtitleTracks = subList
        itemState.telemetry = LiveMediaTelemetry(
            resolutionTag = finalRes,
            dimensionsText = vDims,
            hdrTag = finalHdr,
            videoCodec = vCodec,
            frameRate = vFps,
            videoBitrate = vBitrate,
            audioCodec = aCodec.ifBlank { initialItem.audioLabel.orEmpty() },
            audioChannels = aChannels,
            activeSubtitle = activeSubLabel
        )

        if (isSmb && (finalRes.isNotBlank() || finalHdr.isNotBlank() || finalAudioBadge.isNotBlank())) {
            scope.launch(Dispatchers.IO) {
                smbDb.updateTechSpecs(
                    itemId = initialItem.id,
                    resolution = finalRes.takeIf { it.isNotBlank() },
                    hdrFormat = finalHdr.takeIf { it.isNotBlank() },
                    audioFormat = finalAudioBadge.takeIf { it.isNotBlank() }
                )
            }
        }

        if (hasAnyAudioGroup && !hasAnySupportedAudio) {
            if (!itemState.runtimeForceStereoPcm || !itemState.preferExtensionDecoders) {
                val posSnap = runCatching { exoPlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
                if (posSnap > 0L) itemState.latestPositionRef.set(posSnap)
                itemState.activeCompressedPassthrough = false
                itemState.runtimeForceStereoPcm = true
                itemState.preferExtensionDecoders = true
                itemState.autoRetryCount = 0
                sessionState.toastLabel = "Switched to Stereo PCM + FFmpeg audio"
            } else if (!isExternal && !isOffline && !isSmb && !getLatestDirectPlayOnly() && itemState.streamProfile == StreamProfile.DIRECT) {
                itemState.streamProfile = StreamProfile.HLS_1080
            }
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        val diag = extractErrorDiagnostic(error)
        val curDirectPlayOnly = getLatestDirectPlayOnly()
        val curEffectiveProfile = getLatestEffectiveProfile()
        val curJf = itemState.jfItem ?: initialItem.jellyfinItem
        val posSnap = maxOf(
            runCatching { exoPlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L),
            itemState.latestPositionRef.get(),
            itemState.positionMs
        )
        if (posSnap > 0L) itemState.latestPositionRef.set(posSnap)

        if (isSmb && !itemState.disableSmbExternalSubs && itemState.smbExternalSubs.isNotEmpty()) {
            itemState.disableSmbExternalSubs = true
            itemState.autoRetryCount = 0
            sessionState.toastLabel = "External SMB subtitle failed — retrying video..."
            return
        }

        if (!isExternal && !isOffline && !isSmb && itemState.selectedExternalSubIndex != null) {
            itemState.selectedExternalSubIndex = null
            sessionState.toastLabel = "Subtitle stream failed — retrying video"
            return
        }

        val isAudioSinkInitFailure = error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
            generateSequence<Throwable>(error) { it.cause }.any { it is AudioSink.InitializationException }

        if (isAudioSinkInitFailure && getLatestAudioPassthroughMode().equals("force", ignoreCase = true)) {
            itemState.activeCompressedPassthrough = false
            itemState.autoRetryCount = 0
            itemState.runtimeForceStereoPcm = true
            onUpdatePreferences(getLatestPlaybackPreferences().copy(audioPassthroughMode = "pcm"))
            sessionState.toastLabel = "HDMI passthrough unsupported by device — switched to PCM"
            return
        }

        val recoveryAction = PlayerEngineRouter.nextExoRecoveryAction(
            enginePreference = getLatestPlaybackPreferences().playerEngineMode,
            errorCode = error.errorCode,
            cause = error,
            isDolbyVisionStream = getLatestIsDolbyVisionItem() ||
                curJf?.hdrLabel.equals("Dolby Vision", ignoreCase = true),
            isDolbyVisionProfile5 = itemState.detectedDvProfile5,
            alreadyForcedDvToHevc = getLatestFallbackDvToHevc(),
            alreadyForcedStereoPcm = itemState.runtimeForceStereoPcm,
            alreadyPreferExtensionDecoders = itemState.preferExtensionDecoders,
            alreadyTriedMpv = itemState.mpvFallbackTriggered
        )
        when (recoveryAction) {
            PlayerEngineRouter.ExoRecoveryAction.RETRY_DV_TO_HEVC -> {
                itemState.runtimeForceDvToHevc = true
                itemState.autoRetryCount = 0
                sessionState.toastLabel = "Dolby Vision → HEVC HDR10 fallback"
                return
            }
            PlayerEngineRouter.ExoRecoveryAction.RETRY_STEREO_PCM_AND_FFMPEG -> {
                itemState.activeCompressedPassthrough = false
                itemState.runtimeForceStereoPcm = true
                itemState.preferExtensionDecoders = true
                itemState.autoRetryCount = 0
                sessionState.toastLabel = "Switched to Stereo PCM + FFmpeg audio"
                return
            }
            PlayerEngineRouter.ExoRecoveryAction.FALLBACK_MPV -> {
                transport.switchToBuiltInMpv("Universal codec fallback")
                return
            }
            PlayerEngineRouter.ExoRecoveryAction.NONE -> Unit
        }

        if (!isExternal && !isOffline && !isSmb && (itemState.streamProfile == StreamProfile.DIRECT || curDirectPlayOnly)) {
            val candidates = if (jellyfinSession != null && curJf != null) {
                JellyfinClient.directStreamUrls(jellyfinSession, curJf)
            } else {
                emptyList()
            }
            val currentStage = itemState.directEndpointStage
            if (currentStage + 1 < candidates.size) {
                val nextStage = currentStage + 1
                itemState.directEndpointStage = nextStage
                itemState.autoRetryCount = 0
                sessionState.toastLabel = "Trying ${candidates[nextStage].first} (${nextStage + 1}/${candidates.size})..."
                return
            }
            if (!curDirectPlayOnly && itemState.streamProfile == StreamProfile.DIRECT) {
                itemState.streamProfile = StreamProfile.HLS_1080
                sessionState.toastLabel = "Switching to Jellyfin HLS transcode..."
                return
            }
            if (curDirectPlayOnly && !itemState.preferExtensionDecoders) {
                itemState.preferExtensionDecoders = true
                itemState.directEndpointStage = 0
                sessionState.toastLabel = "Switched to FFmpeg mode (Direct Play)"
                return
            }
        }

        val retries = itemState.autoRetryCount
        if (!isOffline && retries < 2) {
            val nextRetry = retries + 1
            itemState.autoRetryCount = nextRetry
            sessionState.toastLabel = "Reconnecting stream ($nextRetry/2)..."
            scope.launch {
                delay(800L * nextRetry)
                itemState.retryCounter++
            }
            return
        }

        sessionState.isBuffering = false
        itemState.playerErrorDetail = if (!isExternal && !isOffline && !isSmb && !curEffectiveProfile.isHls) {
            "Endpoint: ${itemState.activeDirectEndpointLabel} · ${diag.detail}"
        } else {
            diag.detail
        }
        itemState.playerError = when {
            isExternal -> "External file or stream error (${diag.summary}). Tap Built-in MPV or Retry."
            isOffline -> "Offline file playback error (${diag.summary}). Tap FFmpeg Mode or re-download."
            isSmb -> "SMB stream error (${diag.summary}). Check Wi-Fi or tap Retry / FFmpeg Mode below."
            curDirectPlayOnly -> "Direct Play interrupted (${diag.summary}). Try Retry or External Player below."
            curEffectiveProfile.isHls -> "Jellyfin transcoding failed (${diag.summary}). Tap Direct Play, FFmpeg Mode, or External Player below."
            else -> "Playback interrupted (${diag.summary}). Tap Retry, FFmpeg Mode, or External Player below."
        }
    }
}

@Composable
internal fun PlayerHydrationEffect(
    initialItem: UnifiedMediaItem,
    isExternal: Boolean,
    isOffline: Boolean,
    isSmb: Boolean,
    jellyfinSession: ServerSession?,
    smbDb: SmbCatalogDatabase,
    effectivePreferredAudioLang: String,
    itemState: PlayerItemState
) {
    LaunchedEffect(initialItem.id) {
        if (!isExternal && !isOffline && !isSmb && jellyfinSession != null && initialItem.jellyfinItem != null) {
            val auth = JellyfinClient.authHeader(jellyfinSession.deviceId, jellyfinSession.accessToken)
            val service = JellyfinClient.createService(jellyfinSession.serverUrl)
            runCatching {
                val full = service.getItemDetail(auth, jellyfinSession.userId, initialItem.jellyfinItem.id)
                itemState.jfItem = full
                if (!itemState.detectedDvProfile5 && DisplayHdrCapabilitiesHelper.itemHasDolbyVisionProfile5(full)) {
                    itemState.detectedDvProfile5 = true
                }
                if (itemState.resolvedLogoUrl.isBlank()) {
                    itemState.resolvedLogoUrl = JellyfinClient.logoUrl(jellyfinSession, full)
                    itemState.logoLoadFailed = false
                }
                if (itemState.selectedServerAudioIndex == null) {
                    val prefAudioIso2 = LanguageCatalog.toIso2(effectivePreferredAudioLang)
                    itemState.selectedServerAudioIndex = full.audioStreams.firstOrNull {
                        effectivePreferredAudioLang != "auto" && (
                            it.language.equals(effectivePreferredAudioLang, ignoreCase = true) ||
                                (prefAudioIso2 != null && it.language.equals(prefAudioIso2, ignoreCase = true))
                            )
                    }?.index
                        ?: full.audioStreams.firstOrNull { it.isDefault }?.index
                        ?: full.audioStreams.firstOrNull()?.index
                }
                if (full.runtimeSeconds > 0) {
                    itemState.durationMs = full.runtimeSeconds * 1000L
                    itemState.latestDurationRef.set(itemState.durationMs)
                }
            }
            runCatching {
                val segResp = service.getMediaSegments(auth, initialItem.jellyfinItem.id)
                itemState.serverSegments = segResp.items
            }
        } else if (isSmb && initialItem.smbShare != null && initialItem.smbRelativePath != null) {
            val existing = smbDb.getMediaById(initialItem.id)
            if (existing == null) {
                val fileName = initialItem.smbRelativePath.substringAfterLast('\\').substringAfterLast('/')
                smbDb.upsertMediaItem(
                    SmbMediaRecord(
                        id = initialItem.id,
                        shareId = initialItem.smbShare.id,
                        relativePath = initialItem.smbRelativePath,
                        fileName = fileName,
                        title = initialItem.name,
                        mediaType = initialItem.type,
                        seriesKey = initialItem.smbSeriesKey,
                        seriesTitle = initialItem.seriesName,
                        seasonNumber = initialItem.seasonNumber,
                        episodeNumber = initialItem.episodeNumber,
                        posterUrl = initialItem.posterUrl.ifBlank { null },
                        backdropUrl = initialItem.backdropUrl.ifBlank { null },
                        logoUrl = initialItem.logoUrl.ifBlank { null }
                    )
                )
            } else if (itemState.resolvedLogoUrl.isBlank() && !existing.logoUrl.isNullOrBlank()) {
                itemState.resolvedLogoUrl = existing.logoUrl
            }

            if (itemState.resolvedLogoUrl.isBlank()) {
                val isEp = initialItem.type == "Episode" || !initialItem.seriesName.isNullOrBlank()
                val queryTitle = initialItem.seriesName ?: initialItem.name
                val meta = if (isEp) {
                    OpenMetadataClient.resolveSeries(queryTitle, initialItem.productionYear)
                } else {
                    OpenMetadataClient.resolveMovie(queryTitle, initialItem.productionYear)
                }
                val fetchedLogo = meta?.logoUrl
                if (!fetchedLogo.isNullOrBlank()) {
                    itemState.resolvedLogoUrl = fetchedLogo
                    itemState.logoLoadFailed = false
                    if (!initialItem.smbSeriesKey.isNullOrBlank()) {
                        smbDb.updateSeriesLogoUrl(initialItem.smbSeriesKey, fetchedLogo)
                    } else {
                        smbDb.updateLogoUrl(initialItem.id, fetchedLogo)
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlayerTrackDisambiguationEffects(
    initialItemId: String,
    isUsingMpv: Boolean,
    exoPlayer: ExoPlayer,
    itemState: PlayerItemState,
    rememberedSeriesTrack: SeriesTrackPreference?,
    effectivePreferredAudioLang: String,
    effectivePreferredSubLang: String
) {
    LaunchedEffect(initialItemId, isUsingMpv) {
        itemState.appliedAudioDisambiguation = false
        itemState.appliedSubDisambiguation = false
    }

    LaunchedEffect(initialItemId, isUsingMpv, itemState.embeddedAudioTracks, rememberedSeriesTrack) {
        if (itemState.appliedAudioDisambiguation || itemState.embeddedAudioTracks.isEmpty()) return@LaunchedEffect
        val audioHint = rememberedSeriesTrack?.audioTitleHint?.takeIf { it.isNotBlank() }
        if (audioHint != null || (rememberedSeriesTrack?.audioLanguage != null && effectivePreferredAudioLang != "auto")) {
            val candidates = itemState.embeddedAudioTracks.mapIndexed { idx, opt ->
                TrackMatchCandidate(index = idx, language = opt.language, title = opt.trackTitle ?: opt.label)
            }
            val match = SeriesTrackMemoryResolver.findBestMatchingTrack(
                candidates = candidates,
                preferredLanguage = effectivePreferredAudioLang,
                titleHint = audioHint
            )
            itemState.appliedAudioDisambiguation = true
            val target = match?.let { itemState.embeddedAudioTracks.getOrNull(it.index) }
            if (target != null && !target.selected) {
                if (isUsingMpv) {
                    target.mpvTrackId?.let { itemState.mpvController?.selectAudioTrack(it) }
                } else {
                    target.group?.let { grp ->
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                            .buildUpon()
                            .setOverrideForType(TrackSelectionOverride(grp.mediaTrackGroup, target.trackIndex))
                            .build()
                    }
                }
            }
        }
    }

    LaunchedEffect(
        initialItemId,
        isUsingMpv,
        itemState.embeddedSubtitleTracks,
        rememberedSeriesTrack,
        itemState.pickedLocalSub,
        itemState.selectedExternalSubIndex
    ) {
        if (itemState.appliedSubDisambiguation || itemState.pickedLocalSub != null || itemState.selectedExternalSubIndex != null) {
            return@LaunchedEffect
        }
        val subHint = rememberedSeriesTrack?.subtitleTitleHint?.takeIf { it.isNotBlank() }
        if (effectivePreferredSubLang == "off") {
            if (itemState.embeddedSubtitleTracks.any { it.selected }) {
                itemState.appliedSubDisambiguation = true
                if (isUsingMpv) {
                    itemState.mpvController?.disableSubtitles()
                } else {
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .build()
                }
            }
        } else if (itemState.embeddedSubtitleTracks.isNotEmpty() && (subHint != null || rememberedSeriesTrack?.subtitleLanguage != null)) {
            val candidates = itemState.embeddedSubtitleTracks.mapIndexed { idx, opt ->
                TrackMatchCandidate(index = idx, language = opt.language, title = opt.trackTitle ?: opt.label)
            }
            val match = SeriesTrackMemoryResolver.findBestMatchingTrack(
                candidates = candidates,
                preferredLanguage = effectivePreferredSubLang,
                titleHint = subHint
            )
            itemState.appliedSubDisambiguation = true
            val target = match?.let { itemState.embeddedSubtitleTracks.getOrNull(it.index) }
            if (target != null && !target.selected) {
                if (isUsingMpv) {
                    target.mpvTrackId?.let { itemState.mpvController?.selectSubtitleTrack(it) }
                } else {
                    target.group?.let { grp ->
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .setOverrideForType(TrackSelectionOverride(grp.mediaTrackGroup, target.trackIndex))
                            .build()
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlayerEpisodesLoaderEffect(
    drawerOpen: Boolean,
    isEpisodeSession: Boolean,
    seriesIdentityKey: String,
    initialItem: UnifiedMediaItem,
    isOffline: Boolean,
    isSmb: Boolean,
    smbDb: SmbCatalogDatabase,
    smbShares: List<SmbShareConfig>,
    jellyfinSession: ServerSession?,
    itemState: PlayerItemState,
    seriesState: PlayerSeriesDrawerState
) {
    LaunchedEffect(
        drawerOpen,
        isEpisodeSession,
        seriesIdentityKey,
        initialItem.id,
        seriesState.selectedEpisodeSeasonKey,
        seriesState.episodesReloadTick
    ) {
        if (!drawerOpen || !isEpisodeSession) return@LaunchedEffect

        val episodeChangedSinceSync = seriesState.lastSyncedEpisodeIdForDrawer != initialItem.id
        if (episodeChangedSinceSync) {
            seriesState.lastSyncedEpisodeIdForDrawer = initialItem.id
        }

        if (isOffline) {
            seriesState.isLoadingEpisodes = true
            seriesState.episodesError = null
            try {
                val targetSeries = initialItem.seriesName?.trim().orEmpty()
                val completed = OfflineDownloadManager.downloads.value.values
                    .filter { rec ->
                        rec.status == OfflineDownloadRecord.STATUS_COMPLETED &&
                            rec.mediaType.equals("Episode", ignoreCase = true) &&
                            (targetSeries.isNotBlank() && rec.seriesName.equals(targetSeries, ignoreCase = true) ||
                                rec.itemId == initialItem.id)
                    }
                    .map { OfflineDownloadManager.toPlayableMediaItem(it) }
                    .let { list -> if (list.any { it.id == initialItem.id }) list else list + initialItem }
                val grouped = completed.groupBy { it.seasonNumber ?: 1 }
                val sortedSeasonNums = grouped.keys.sortedWith(compareBy { if (it <= 0) Int.MAX_VALUE else it })
                val seasons = sortedSeasonNums.map { sNum -> "S$sNum" to (if (sNum <= 0) "Specials" else "Season $sNum") }
                val mapped = sortedSeasonNums.associate { sNum ->
                    "S$sNum" to grouped[sNum].orEmpty().sortedWith(
                        compareBy<UnifiedMediaItem>({ it.episodeNumber ?: Int.MAX_VALUE }, { it.name.lowercase() })
                    )
                }
                seriesState.episodeSeasons = seasons
                seriesState.episodesBySeasonMap = mapped
                val curSeasonKey = "S${initialItem.seasonNumber ?: 1}"
                if (episodeChangedSinceSync || seriesState.selectedEpisodeSeasonKey == null || seriesState.selectedEpisodeSeasonKey !in mapped.keys) {
                    seriesState.selectedEpisodeSeasonKey = if (curSeasonKey in mapped.keys) curSeasonKey else seasons.firstOrNull()?.first
                }
            } catch (t: Throwable) {
                seriesState.episodesError = t.message ?: "Unable to load downloaded episodes"
            } finally {
                seriesState.isLoadingEpisodes = false
            }
            return@LaunchedEffect
        }

        if (isSmb) {
            seriesState.isLoadingEpisodes = true
            seriesState.episodesError = null
            try {
                val sharesById = smbShares.associateBy { it.id }
                val smbEps = withContext(Dispatchers.IO) {
                    val targetSeriesKey = initialItem.smbSeriesKey?.takeIf { it.isNotBlank() }
                    val targetSeriesTitle = initialItem.seriesName?.trim()?.takeIf { it.isNotBlank() }
                    smbDb.getAllMediaItems()
                        .filter { rec ->
                            rec.mediaType.equals("Episode", ignoreCase = true) && when {
                                targetSeriesKey != null -> rec.seriesKey == targetSeriesKey
                                targetSeriesTitle != null -> rec.seriesTitle.equals(targetSeriesTitle, ignoreCase = true)
                                else -> rec.id == initialItem.id
                            }
                        }
                        .map { rec -> UnifiedMediaMapper.fromSmbRecord(rec, sharesById[rec.shareId] ?: initialItem.smbShare) }
                }
                val allEps = if (smbEps.any { it.id == initialItem.id }) smbEps else smbEps + initialItem
                val grouped = allEps.groupBy { it.seasonNumber ?: 1 }
                val sortedSeasonNums = grouped.keys.sortedWith(compareBy { if (it <= 0) Int.MAX_VALUE else it })
                val seasons = sortedSeasonNums.map { sNum -> "S$sNum" to (if (sNum <= 0) "Specials" else "Season $sNum") }
                val mapped = sortedSeasonNums.associate { sNum ->
                    "S$sNum" to grouped[sNum].orEmpty().sortedWith(
                        compareBy<UnifiedMediaItem>({ it.episodeNumber ?: Int.MAX_VALUE }, { it.name.lowercase() })
                    )
                }
                seriesState.episodeSeasons = seasons
                seriesState.episodesBySeasonMap = mapped
                val curSeasonKey = "S${initialItem.seasonNumber ?: 1}"
                if (episodeChangedSinceSync || seriesState.selectedEpisodeSeasonKey == null || seriesState.selectedEpisodeSeasonKey !in mapped.keys) {
                    seriesState.selectedEpisodeSeasonKey = if (curSeasonKey in mapped.keys) curSeasonKey else seasons.firstOrNull()?.first
                }
            } catch (t: Throwable) {
                seriesState.episodesError = t.message ?: "Unable to load SMB episodes"
            } finally {
                seriesState.isLoadingEpisodes = false
            }
            return@LaunchedEffect
        }

        val session = jellyfinSession
        if (session == null) {
            seriesState.episodesError = "Not connected to Jellyfin"
            return@LaunchedEffect
        }

        val forceRefresh = seriesState.episodesReloadTick != seriesState.lastHandledReloadTick
        if (forceRefresh) seriesState.lastHandledReloadTick = seriesState.episodesReloadTick
        if (!episodeChangedSinceSync &&
            !forceRefresh &&
            seriesState.episodeSeasons.isNotEmpty() &&
            seriesState.selectedEpisodeSeasonKey != null &&
            seriesState.episodesBySeasonMap.containsKey(seriesState.selectedEpisodeSeasonKey)
        ) {
            return@LaunchedEffect
        }

        seriesState.isLoadingEpisodes = true
        seriesState.episodesError = null
        try {
            val api = JellyfinClient.createService(session.serverUrl)
            val auth = JellyfinClient.authHeader(session.deviceId, session.accessToken)
            var resolvedSeriesId = (itemState.jfItem ?: initialItem.jellyfinItem)?.seriesId?.takeIf { it.isNotBlank() }
                ?: initialItem.seriesId?.takeIf { it.isNotBlank() }
            var resolvedSeasonId = (itemState.jfItem ?: initialItem.jellyfinItem)?.seasonId?.takeIf { it.isNotBlank() }

            if (resolvedSeriesId == null) {
                val hydrated = withContext(Dispatchers.IO) { api.getItemDetail(auth, session.userId, initialItem.id) }
                if (itemState.jfItem == null) itemState.jfItem = hydrated
                resolvedSeriesId = hydrated.seriesId?.takeIf { it.isNotBlank() }
                resolvedSeasonId = hydrated.seasonId?.takeIf { it.isNotBlank() }
            }

            val finalSeriesId = resolvedSeriesId?.takeIf { it.isNotBlank() }
            if (finalSeriesId == null) {
                seriesState.episodesError = "Series information unavailable"
                return@LaunchedEffect
            }

            var seasonsList = seriesState.episodeSeasons
            var matchedSeasonIdByNumber: String? = null
            if (seasonsList.isEmpty() || forceRefresh) {
                val seasonsResp = withContext(Dispatchers.IO) { api.getSeriesSeasons(auth, finalSeriesId, session.userId) }
                val rawSeasons = seasonsResp.items
                matchedSeasonIdByNumber = rawSeasons.firstOrNull { s ->
                    initialItem.seasonNumber != null && s.episodeNumber == initialItem.seasonNumber
                }?.id
                seasonsList = if (rawSeasons.isNotEmpty()) {
                    rawSeasons.map { season ->
                        val label = season.name.takeIf { it.isNotBlank() && it != "Untitled" }
                            ?: season.episodeNumber?.let { if (it <= 0) "Specials" else "Season $it" }
                            ?: "Season"
                        season.id to label
                    }
                } else {
                    listOf("__ALL__" to "All Episodes")
                }
                seriesState.episodeSeasons = seasonsList
            }

            val desiredSeasonKey = when {
                !episodeChangedSinceSync && seriesState.selectedEpisodeSeasonKey != null &&
                    seasonsList.any { it.first == seriesState.selectedEpisodeSeasonKey } -> seriesState.selectedEpisodeSeasonKey
                resolvedSeasonId != null && seasonsList.any { it.first == resolvedSeasonId } -> resolvedSeasonId
                matchedSeasonIdByNumber != null && seasonsList.any { it.first == matchedSeasonIdByNumber } -> matchedSeasonIdByNumber
                else -> {
                    val fromCache = seriesState.episodesBySeasonMap.entries.firstOrNull { (_, eps) ->
                        eps.any { it.id == initialItem.id }
                    }?.key
                    fromCache ?: seasonsList.firstOrNull()?.first
                }
            }

            if (desiredSeasonKey != seriesState.selectedEpisodeSeasonKey) {
                seriesState.selectedEpisodeSeasonKey = desiredSeasonKey
            }

            if (desiredSeasonKey != null && (forceRefresh || !seriesState.episodesBySeasonMap.containsKey(desiredSeasonKey))) {
                val epResp = withContext(Dispatchers.IO) {
                    api.getSeriesEpisodes(auth, finalSeriesId, session.userId, desiredSeasonKey.takeUnless { it == "__ALL__" })
                }
                val mappedEps = epResp.items
                    .map { UnifiedMediaMapper.fromJellyfin(session, it) }
                    .sortedWith(
                        compareBy<UnifiedMediaItem>({ it.seasonNumber ?: 0 }, { it.episodeNumber ?: Int.MAX_VALUE }, { it.name.lowercase() })
                    )
                seriesState.episodesBySeasonMap = seriesState.episodesBySeasonMap + (desiredSeasonKey to mappedEps)
            }
        } catch (t: Throwable) {
            seriesState.episodesError = t.message ?: "Unable to load episodes"
        } finally {
            seriesState.isLoadingEpisodes = false
        }
    }
}
