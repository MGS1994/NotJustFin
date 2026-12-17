package com.notjustfin.android.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.WindowManager
import androidx.annotation.OptIn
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
import com.notjustfin.android.data.SmbShareConfig
import com.notjustfin.android.player.TvFrameRateMatcher
import com.notjustfin.android.smb.SmbDataSource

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
