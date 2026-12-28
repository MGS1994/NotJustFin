package com.notjustfin.android.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.FileDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import com.notjustfin.android.data.MediaSegmentInfo
import com.notjustfin.android.data.PickedSubtitleFile
import com.notjustfin.android.data.SmbShareConfig
import com.notjustfin.android.data.UnifiedMediaItem
import com.notjustfin.android.notifications.PlaybackNotificationController
import com.notjustfin.android.player.AudioBoostController
import com.notjustfin.android.player.CinemaFormatBadge
import com.notjustfin.android.player.DisplayHdrCapabilitiesHelper
import com.notjustfin.android.player.MpvPlaybackState
import com.notjustfin.android.player.MpvPlayerController
import com.notjustfin.android.player.ScrubPreviewFrame
import com.notjustfin.android.player.TvFrameRateMatcher
import com.notjustfin.android.smb.CachedSmbSubtitle
import com.notjustfin.android.smb.SmbDataSource
import kotlinx.coroutines.Job
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

internal enum class StreamProfile(
    val label: String,
    val shortLabel: String,
    val isHls: Boolean,
    val bitrate: Int
) {
    DIRECT("Direct Play · All Codecs", "DIRECT", false, 0),
    HLS_1080("HLS Transcode · 1080p", "HLS 1080p", true, 14_000_000),
    HLS_720("HLS Transcode · 720p", "HLS 720p", true, 6_000_000),
    HLS_480("HLS Transcode · 480p", "HLS 480p", true, 2_500_000)
}

internal enum class PlayerDrawerTab(val label: String) {
    TRACKS("Audio & Subtitles"),
    EPISODES("Episodes"),
    SETTINGS("Playback & Quality"),
    SPEED("Playback Speed"),
    SLEEP("Sleep Timer"),
    INFO("Media Info")
}

internal enum class SleepTimerOption(
    val label: String,
    val minutes: Int,
    val endOfVideo: Boolean = false
) {
    OFF("Off", 0),
    MIN_15("15 minutes", 15),
    MIN_30("30 minutes", 30),
    MIN_45("45 minutes", 45),
    MIN_60("60 minutes", 60),
    END_OF_VIDEO("End of video", 0, endOfVideo = true)
}

internal data class EmbeddedTrackOption(
    val group: Tracks.Group? = null,
    val trackIndex: Int = 0,
    val label: String,
    val selected: Boolean,
    val mpvTrackId: Int? = null,
    val language: String? = null,
    val trackTitle: String? = null
)

internal data class LiveMediaTelemetry(
    val resolutionTag: String = "",
    val dimensionsText: String = "",
    val hdrTag: String = "",
    val videoCodec: String = "Hardware / FFmpeg",
    val frameRate: String = "",
    val videoBitrate: String = "",
    val audioCodec: String = "",
    val audioChannels: String = "",
    val activeSubtitle: String = "Off"
)

internal data class PlayerErrorDiagnostic(
    val httpStatus: Int?,
    val summary: String,
    val detail: String
)

/**
 * Builds a clean hierarchical smb:// URI with individual path segments so Media3 extractors
 * inspect the real filename/container extension via lastPathSegment.
 */
internal fun buildSmbVirtualUri(host: String, relativePath: String): Uri {
    val cleanHost = host.trim()
        .removePrefix("smb://")
        .removePrefix("SMB://")
        .trimEnd('/')
        .ifBlank { "localhost" }
    val builder = Uri.Builder()
        .scheme("smb")
        .encodedAuthority(cleanHost)
    com.notjustfin.android.smb.SmbClientManager.buildPathSegments(relativePath).forEach { segment ->
        builder.appendPath(segment)
    }
    return builder.build()
}

/**
 * Routes Media3 requests between custom SMB2/SMB3 DataSource (for smb:// video URIs)
 * and local FileDataSource (for cached .srt / .ass / .vtt subtitles copied from SMB folders),
 * forwarding TransferListeners cleanly to each active delegate.
 */
@UnstableApi
internal class SmbAndLocalFileDataSource(
    private val share: SmbShareConfig,
    private val relativePath: String
) : DataSource {
    private val transferListeners = mutableListOf<TransferListener>()
    private var activeDelegate: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        if (transferListener !in transferListeners) {
            transferListeners.add(transferListener)
        }
        activeDelegate?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        runCatching { activeDelegate?.close() }
        val delegate: DataSource = if (dataSpec.uri.scheme == "file") {
            FileDataSource()
        } else {
            SmbDataSource(share, relativePath)
        }
        transferListeners.forEach { delegate.addTransferListener(it) }
        activeDelegate = delegate
        return delegate.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        return activeDelegate?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
    }

    override fun getUri(): Uri? = activeDelegate?.uri

    override fun close() {
        runCatching { activeDelegate?.close() }
        activeDelegate = null
    }
}

@OptIn(UnstableApi::class)
internal fun extractErrorDiagnostic(error: PlaybackException): PlayerErrorDiagnostic {
    var httpStatus: Int? = null
    var deepestCause: Throwable = error
    var cur: Throwable? = error
    var depth = 0
    while (cur != null && depth < 10) {
        if (cur is HttpDataSource.InvalidResponseCodeException && httpStatus == null) {
            httpStatus = cur.responseCode
        }
        deepestCause = cur
        cur = cur.cause
        depth++
    }
    val causeName = deepestCause.javaClass.simpleName.ifBlank { "Error" }
    val causeMsg = deepestCause.message
        ?.replace(Regex("api_key=[^&\\s]+", RegexOption.IGNORE_CASE), "api_key=***")
        ?.trim()
        ?.take(150)
        .orEmpty()
    val originFrame = deepestCause.stackTrace.firstOrNull { frame ->
        val cls = frame.className
        !cls.startsWith("com.google.common.base.Preconditions") &&
            !cls.startsWith("com.google.common.collect.")
    }?.let { frame ->
        val shortClass = frame.className.substringAfterLast('.')
        "$shortClass.${frame.methodName}:${frame.lineNumber}"
    }
    val summary = when {
        httpStatus != null -> "HTTP $httpStatus · ${error.errorCodeName}"
        causeName != "ExoPlaybackException" && causeName != "PlaybackException" -> "${error.errorCodeName} ($causeName)"
        else -> error.errorCodeName
    }
    val detail = buildString {
        if (httpStatus != null) append("HTTP $httpStatus · ")
        append(causeName)
        if (causeMsg.isNotBlank() && !causeMsg.equals(causeName, ignoreCase = true)) {
            append(": ")
            append(causeMsg)
        }
        if (!originFrame.isNullOrBlank()) {
            append(" [")
            append(originFrame)
            append("]")
        }
    }.take(220)
    return PlayerErrorDiagnostic(httpStatus = httpStatus, summary = summary, detail = detail)
}

internal fun launchExternalVideoPlayer(
    context: Context,
    streamUrl: String,
    title: String,
    positionMs: Long
): Boolean {
    return runCatching {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(streamUrl), "video/*")
            putExtra("title", title)
            putExtra("position", positionMs.coerceAtLeast(0L).toInt())
            putExtra("from_start", false)
            putExtra("return_result", false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Open video in external player").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        true
    }.getOrDefault(false)
}

internal fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

/**
 * Restores normal non-player window state cleanly when leaving playback:
 * - On Android phones (< 600dp smallest width), forces Portrait so the app never gets stuck
 *   in landscape after exiting a landscape video when Auto-Rotate is disabled.
 * - On tablets (>= 600dp), restores UNSPECIFIED so both orientations remain usable.
 * - On Android TV / Google TV, never touches requestedOrientation and restores default display refresh rate.
 * - Always clears FLAG_KEEP_SCREEN_ON, resets manual brightness override, and shows system bars.
 */
internal fun restoreNonPlayerWindow(activity: Activity?, isTv: Boolean) {
    if (activity == null || activity.isFinishing || activity.isDestroyed) return
    runCatching {
        if (isTv) {
            TvFrameRateMatcher.restoreDefaultMode(activity)
        } else {
            val isTablet = activity.resources.configuration.smallestScreenWidthDp >= 600
            val targetOrientation = if (isTablet) {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
            if (activity.requestedOrientation != targetOrientation) {
                activity.requestedOrientation = targetOrientation
            }
        }
        val win = activity.window ?: return@runCatching
        if (!isTv) {
            val lp = win.attributes
            if (lp.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                win.attributes = lp
            }
        }
        win.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.getInsetsController(win, win.decorView)
            .show(WindowInsetsCompat.Type.systemBars())
    }
}

internal fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, mins, secs)
    } else {
        String.format("%d:%02d", mins, secs)
    }
}

internal fun resolutionLabelFor(width: Int, height: Int): String {
    return when {
        width >= 3600 || height >= 2000 -> "4K"
        width >= 1800 || height >= 1000 -> "1080p"
        width >= 1200 || height >= 700 -> "720p"
        height > 0 -> "${height}p"
        else -> ""
    }
}

internal fun formatAudioCodecLabel(sampleMimeType: String?, codecs: String?): String {
    val mime = sampleMimeType?.lowercase().orEmpty()
    val c = codecs?.lowercase().orEmpty()
    return when {
        mime == MimeTypes.AUDIO_E_AC3_JOC || c.contains("ec+3") || c.contains("atmos") -> "Dolby Atmos"
        mime == MimeTypes.AUDIO_TRUEHD -> "TrueHD"
        mime == MimeTypes.AUDIO_E_AC3 || c.contains("ec-3") -> "Dolby Digital+"
        mime == MimeTypes.AUDIO_AC3 || c.contains("ac-3") -> "Dolby Digital"
        mime == MimeTypes.AUDIO_DTS_X -> "DTS:X"
        mime == MimeTypes.AUDIO_DTS_HD -> "DTS-HD MA"
        mime == MimeTypes.AUDIO_DTS -> "DTS"
        mime == MimeTypes.AUDIO_FLAC -> "FLAC"
        mime == MimeTypes.AUDIO_OPUS -> "Opus"
        mime == MimeTypes.AUDIO_AAC -> "AAC"
        mime.isNotBlank() -> mime.substringAfter("/").uppercase()
        else -> "Audio"
    }
}

@Stable
internal class PlayerFocusRefs {
    val root = FocusRequester()
    val playPause = FocusRequester()
    val timeline = FocusRequester()
    val settings = FocusRequester()
    val speed = FocusRequester()
    val sleep = FocusRequester()
    val stream = FocusRequester()
    val subtitles = FocusRequester()
    val episodes = FocusRequester()
    val info = FocusRequester()
    val skipPill = FocusRequester()
    val upNextPlay = FocusRequester()
    val upNextCancel = FocusRequester()
}

@Stable
internal class PlayerSessionState(
    initialVolumeFraction: Float
) {
    val subtitleOffsetRef = AtomicLong(0L)
    val latestMpvController = AtomicReference<MpvPlayerController?>(null)
    val playbackNotifRef = AtomicReference<PlaybackNotificationController?>(null)
    val audioBoostController = AudioBoostController()

    var videoWidth by mutableIntStateOf(16)
    var videoHeight by mutableIntStateOf(9)
    var playbackSpeed by mutableFloatStateOf(1f)
    var resizeModeIndex by mutableIntStateOf(0)
    var isLandscape by mutableStateOf(true)
    var isLocked by mutableStateOf(false)
    var showHud by mutableStateOf(true)
    var hudInteractionTick by mutableIntStateOf(0)
    var trackSubTab by mutableIntStateOf(0)
    var showElapsedTime by mutableStateOf(false)
    var toastLabel by mutableStateOf<String?>(null)
    var lastLoadedItemId by mutableStateOf<String?>(null)
    var exitRequested by mutableStateOf(false)

    var sleepOption by mutableStateOf(SleepTimerOption.OFF)
    var sleepEndMs by mutableLongStateOf(0L)
    var sleepRemainingMin by mutableIntStateOf(0)
    var sleepFadeMultiplier by mutableFloatStateOf(1f)
    var ambientPauseVisible by mutableStateOf(false)
    var ambientShiftTick by mutableIntStateOf(0)

    var isPlaying by mutableStateOf(false)
    var isBuffering by mutableStateOf(true)
    var scrubCommitJob by mutableStateOf<Job?>(null)

    var volumeFraction by mutableFloatStateOf(initialVolumeFraction)
    var brightnessLevel by mutableFloatStateOf(0.65f)
    var showVolumePill by mutableStateOf(false)
    var showBrightnessPill by mutableStateOf(false)
    var pillHideTick by mutableIntStateOf(0)
    var seekBadgeText by mutableStateOf<String?>(null)
    var seekBadgeOnLeft by mutableStateOf(false)
    var isLongPressBoostActive by mutableStateOf(false)
    var showStatsForNerds by mutableStateOf(false)
    var liveDroppedFrames by mutableLongStateOf(0L)
    var liveBufferAheadSec by mutableFloatStateOf(0f)
}

@Stable
internal class PlayerSeriesDrawerState {
    var episodeSeasons by mutableStateOf<List<Pair<String, String>>>(emptyList())
    var selectedEpisodeSeasonKey by mutableStateOf<String?>(null)
    var episodesBySeasonMap by mutableStateOf<Map<String, List<UnifiedMediaItem>>>(emptyMap())
    var isLoadingEpisodes by mutableStateOf(false)
    var episodesError by mutableStateOf<String?>(null)
    var episodesReloadTick by mutableIntStateOf(0)
    var lastHandledReloadTick by mutableIntStateOf(0)
    var lastSyncedEpisodeIdForDrawer by mutableStateOf<String?>(null)
}

@Stable
internal class PlayerItemState(
    initialItem: UnifiedMediaItem,
    initialStartPosMs: Long,
    isExternal: Boolean,
    isOffline: Boolean,
    isSmb: Boolean
) {
    var jfItem by mutableStateOf(initialItem.jellyfinItem)
    var resolvedLogoUrl by mutableStateOf(initialItem.logoUrl)
    var logoLoadFailed by mutableStateOf(false)

    var detectedDvProfile5 by mutableStateOf(
        DisplayHdrCapabilitiesHelper.itemHasDolbyVisionProfile5(initialItem.jellyfinItem)
    )
    var runtimeForceDvToHevc by mutableStateOf(false)
    var runtimeForceStereoPcm by mutableStateOf(false)
    var mpvHlsRecoveryTried by mutableStateOf(false)
    var activeCompressedPassthrough by mutableStateOf(false)

    var mpvFallbackTriggered by mutableStateOf(false)
    var mpvFallbackReason by mutableStateOf("")
    var mpvController by mutableStateOf<MpvPlayerController?>(null)
    var mpvState by mutableStateOf(MpvPlaybackState())
    val activeInAppSmbProxyUrlRef = AtomicReference<String?>(null)

    var streamProfile by mutableStateOf(StreamProfile.DIRECT)
    var preferExtensionDecoders by mutableStateOf(false)
    var directEndpointStage by mutableIntStateOf(0)
    var activeDirectEndpointLabel by mutableStateOf("Static Stream")
    var playerErrorDetail by mutableStateOf<String?>(null)
    var activePlaySessionId by mutableStateOf<String?>(null)
    var activeMediaSourceId by mutableStateOf(
        initialItem.jellyfinItem?.primaryMediaSource?.id?.takeIf { it.isNotBlank() } ?: initialItem.jellyfinItem?.id
    )
    var retryCounter by mutableIntStateOf(0)
    var autoRetryCount by mutableIntStateOf(0)
    var selectedServerAudioIndex by mutableStateOf(
        initialItem.jellyfinItem?.audioStreams?.firstOrNull { it.isDefault }?.index
            ?: initialItem.jellyfinItem?.audioStreams?.firstOrNull()?.index
    )
    var selectedExternalSubIndex by mutableStateOf<Int?>(null)
    var pickedLocalSub by mutableStateOf<PickedSubtitleFile?>(null)
    var smbExternalSubs by mutableStateOf<List<CachedSmbSubtitle>>(emptyList())
    var disableSmbExternalSubs by mutableStateOf(false)

    var subtitleOffsetMs by mutableLongStateOf(0L)
    var audioOffsetMs by mutableLongStateOf(0L)
    var abLoopState by mutableStateOf(com.notjustfin.android.data.AbLoopState())
    var secondarySubTrackId by mutableStateOf<Int?>(null)

    var serverSegments by mutableStateOf<List<MediaSegmentInfo>>(emptyList())
    var autoSkippedIntro by mutableStateOf(false)
    var isPlaybackEnded by mutableStateOf(false)
    var upNextDismissed by mutableStateOf(false)
    var upNextCountdownSec by mutableIntStateOf(10)
    var matchedDisplayHz by mutableStateOf<Float?>(null)

    var embeddedAudioTracks by mutableStateOf<List<EmbeddedTrackOption>>(emptyList())
    var embeddedSubtitleTracks by mutableStateOf<List<EmbeddedTrackOption>>(emptyList())
    var appliedAudioDisambiguation by mutableStateOf(false)
    var appliedSubDisambiguation by mutableStateOf(false)
    var telemetry by mutableStateOf(
        LiveMediaTelemetry(
            resolutionTag = initialItem.resolutionLabel.orEmpty(),
            hdrTag = initialItem.hdrLabel.orEmpty(),
            videoCodec = when {
                isExternal -> "Local File / Stream"
                isOffline -> "Offline Local · FFmpeg"
                isSmb -> "SMB Direct · FFmpeg"
                else -> "Hardware + FFmpeg"
            },
            audioCodec = initialItem.audioLabel.orEmpty()
        )
    )

    var drawerTab by mutableStateOf<PlayerDrawerTab?>(null)
    var pausedByEpisodesDrawer by mutableStateOf(false)
    var previousDrawerTab by mutableStateOf<PlayerDrawerTab?>(null)

    var positionMs by mutableLongStateOf(initialStartPosMs)
    var bufferedMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(initialItem.runtimeSeconds * 1000L)
    var isScrubbing by mutableStateOf(false)
    var scrubPositionMs by mutableLongStateOf(0L)
    var scrubOriginMs by mutableLongStateOf(0L)
    var scrubStreakCount by mutableIntStateOf(0)
    var scrubLastDir by mutableIntStateOf(0)
    var scrubLastEventMs by mutableLongStateOf(0L)
    var scrubStepLabel by mutableStateOf("")
    var lastOpenedDrawerTab by mutableStateOf<PlayerDrawerTab?>(null)
    var pendingFocusTimeline by mutableStateOf(false)
    var dismissedSkipSegmentKey by mutableStateOf<String?>(null)
    var skipPillFocused by mutableStateOf(false)
    var upNextFocused by mutableStateOf(false)
    var sleepEndedPlayback by mutableStateOf(false)
    var completionExitTriggered by mutableStateOf(false)
    var playerError by mutableStateOf<String?>(null)

    var hasSentStartScrobble by mutableStateOf(false)
    var prevScrobblePlaying by mutableStateOf(false)
    var scrubPreviewFrame by mutableStateOf<ScrubPreviewFrame?>(null)
    var visibleCinemaBadge by mutableStateOf<CinemaFormatBadge?>(null)
    var lastShownBadgeKey by mutableStateOf<String?>(null)

    val latestPositionRef = AtomicLong(initialStartPosMs)
    val latestDurationRef = AtomicLong(initialItem.runtimeSeconds * 1000L)
    val itemJfRef = AtomicReference(initialItem.jellyfinItem)
    val itemMediaSourceIdRef = AtomicReference(
        initialItem.jellyfinItem?.primaryMediaSource?.id?.takeIf { it.isNotBlank() } ?: initialItem.jellyfinItem?.id
    )
    val itemPlaySessionIdRef = AtomicReference<String?>(null)
    val itemWasTranscodingRef = AtomicBoolean(false)
}

