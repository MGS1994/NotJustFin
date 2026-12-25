package com.notjustfin.android.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream

/**
 * Lightweight Android connectivity inspector for Wi-Fi-only downloads and graceful Offline Mode.
 */
object NetworkConnectivityHelper {

    fun isNetworkAvailable(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        }.getOrDefault(true)
    }

    /**
     * Strict unmetered connectivity check for Wi-Fi-only downloads.
     * Uses `!cm.isActiveNetworkMetered` (after verifying active connectivity) so VPN/Tailscale
     * over Wi-Fi or Ethernet is allowed while metered cellular/hotspots remain blocked.
     * Fails closed (`false`) if ConnectivityManager or active network capabilities cannot be verified.
     */
    fun isWifiOrEthernetConnected(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            val hasSupportedTransport = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            hasSupportedTransport && !cm.isActiveNetworkMetered
        }.getOrDefault(false)
    }
}

/**
 * Copies a user-picked local subtitle document (SAF URI) into app cache so both
 * Media3 ExoPlayer and embedded libmpv can load it reliably without URI permission expiration.
 */
data class PickedSubtitleFile(
    val localPath: String,
    val displayName: String,
    val mimeType: String
)

object LocalSubtitleImporter {

    private val SUPPORTED_EXTENSIONS = setOf("srt", "ass", "ssa", "vtt")

    fun mimeTypeForExtension(ext: String): String = when (ext.lowercase()) {
        "vtt" -> "text/vtt"
        "ass", "ssa" -> "text/x-ssa"
        else -> "application/x-subrip"
    }

    fun importFromUri(context: Context, uri: Uri): Result<PickedSubtitleFile> = runCatching {
        val resolver = context.contentResolver
        var fileName = "subtitle.srt"
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (col >= 0) {
                    val queried = cursor.getString(col)
                    if (!queried.isNullOrBlank()) fileName = queried
                }
            }
        }

        val ext = fileName.substringAfterLast('.', "").lowercase()
        val finalExt = if (ext in SUPPORTED_EXTENSIONS) ext else "srt"
        val cleanBase = fileName.substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
            .take(48)
            .ifBlank { "local_subtitle" }

        val dir = File(context.cacheDir, "picked_subs").apply { mkdirs() }
        val outFile = File(dir, "${cleanBase}_${System.currentTimeMillis()}.$finalExt")

        resolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output ->
                val buf = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > 20L * 1024L * 1024L) {
                        throw IllegalArgumentException("Subtitle file is too large (max 20 MB)")
                    }
                    output.write(buf, 0, n)
                }
            }
        } ?: throw IllegalStateException("Could not open selected subtitle file")

        PickedSubtitleFile(
            localPath = outFile.absolutePath,
            displayName = fileName,
            mimeType = mimeTypeForExtension(finalExt)
        )
    }
}

/**
 * Validator and display-name extractor for Play File / Stream URL launcher and ACTION_VIEW intents.
 * Supports local content/file URIs and HTTP/HTTPS/RTSP network streams; rejects magnet links with a clear error.
 */
object ExternalMediaUriHelper {

    private val SUPPORTED_SCHEMES = setOf("content", "file", "http", "https", "rtsp")

    fun schemeOf(rawUri: String?): String {
        val trimmed = rawUri?.trim().orEmpty()
        val idx = trimmed.indexOf("://")
        if (idx > 0) return trimmed.substring(0, idx).lowercase()
        val colonIdx = trimmed.indexOf(':')
        return if (colonIdx > 0) trimmed.substring(0, colonIdx).lowercase() else ""
    }

    fun isMagnetUri(rawUri: String?): Boolean =
        rawUri?.trim()?.startsWith("magnet:", ignoreCase = true) == true

    fun isRtspUri(rawUri: String?): Boolean =
        rawUri?.trim()?.startsWith("rtsp://", ignoreCase = true) == true

    fun isSupportedExternalMediaUri(rawUri: String?): Boolean {
        val trimmed = rawUri?.trim().orEmpty()
        if (trimmed.isBlank() || isMagnetUri(trimmed)) return false
        val scheme = schemeOf(trimmed)
        return scheme in SUPPORTED_SCHEMES
    }

    fun extractDisplayName(rawUri: String, cursorDisplayName: String? = null): String {
        val cleanCursor = cursorDisplayName?.trim()?.takeIf { it.isNotBlank() }
        if (cleanCursor != null) return cleanCursor

        val withoutQuery = rawUri.trim().substringBefore('?').substringBefore('#')
        val segment = withoutQuery.substringAfterLast('/').substringAfterLast('\\')
        val decoded = runCatching { java.net.URLDecoder.decode(segment, "UTF-8") }.getOrDefault(segment)
        return decoded.trim().takeIf { it.isNotBlank() && !it.endsWith(":") } ?: "External Video"
    }
}

/**
 * Pure-JVM A-B dialogue loop state & wrap-around resolver for language learning and sync checks.
 */
data class AbLoopState(
    val startMs: Long? = null,
    val endMs: Long? = null
) {
    val isActive: Boolean
        get() = startMs != null && endMs != null && endMs > startMs + MIN_LOOP_SPAN_MS

    companion object {
        const val MIN_LOOP_SPAN_MS = 500L
    }
}

object AbLoopController {
    fun setPointA(current: AbLoopState, positionMs: Long): AbLoopState {
        val safePos = positionMs.coerceAtLeast(0L)
        val validEnd = current.endMs?.takeIf { it > safePos + AbLoopState.MIN_LOOP_SPAN_MS }
        return AbLoopState(startMs = safePos, endMs = validEnd)
    }

    fun setPointB(current: AbLoopState, positionMs: Long): AbLoopState {
        val safePos = positionMs.coerceAtLeast(0L)
        val start = current.startMs ?: return AbLoopState(startMs = safePos, endMs = null)
        return if (safePos > start + AbLoopState.MIN_LOOP_SPAN_MS) {
            current.copy(endMs = safePos)
        } else {
            // If user marks B before A, gracefully swap so the loop stays usable
            AbLoopState(startMs = safePos, endMs = start)
                .takeIf { it.isActive }
                ?: AbLoopState(startMs = safePos, endMs = null)
        }
    }

    fun clear(): AbLoopState = AbLoopState()

    fun resolveLoopSeekTarget(state: AbLoopState, positionMs: Long): Long? {
        if (!state.isActive) return null
        val start = state.startMs ?: return null
        val end = state.endMs ?: return null
        return if (positionMs >= end) start else null
    }
}

/**
 * Smooth volume fade-out calculator over the final 30 seconds of a sleep timer.
 */
object SleepFadeCalculator {
    const val DEFAULT_FADE_WINDOW_MS = 30_000L

    fun volumeMultiplier(remainingMs: Long, fadeWindowMs: Long = DEFAULT_FADE_WINDOW_MS): Float {
        if (fadeWindowMs <= 0L) return 1f
        if (remainingMs <= 0L) return 0f
        if (remainingMs >= fadeWindowMs) return 1f
        val linear = (remainingMs.toFloat() / fadeWindowMs.toFloat()).coerceIn(0f, 1f)
        // Ease-out curve feels more natural to human ears than a linear drop
        return linear * linear
    }
}

/**
 * Formats estimated finish time and remaining duration for the OLED-safe ambient pause screen.
 */
object AmbientFinishTimeFormatter {
    fun remainingDurationMs(positionMs: Long, durationMs: Long, playbackSpeed: Float): Long {
        if (durationMs <= 0L) return 0L
        val rawRemaining = (durationMs - positionMs).coerceAtLeast(0L)
        val speed = playbackSpeed.coerceIn(0.25f, 3.0f)
        return (rawRemaining / speed).toLong()
    }

    fun formatFinishClock(
        positionMs: Long,
        durationMs: Long,
        playbackSpeed: Float,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): String {
        val remMs = remainingDurationMs(positionMs, durationMs, playbackSpeed)
        if (remMs <= 0L) return ""
        val sdf = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).apply {
            this.timeZone = timeZone
        }
        return sdf.format(java.util.Date(nowMs + remMs))
    }

    fun formatCurrentClock(
        nowMs: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): String {
        val sdf = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).apply {
            this.timeZone = timeZone
        }
        return sdf.format(java.util.Date(nowMs))
    }

    fun formatRemainingLabel(remainingMs: Long): String {
        val totalMin = ((remainingMs + 59_999L) / 60_000L).toInt().coerceAtLeast(0)
        if (totalMin == 0) return "<1m left"
        val hrs = totalMin / 60
        val mins = totalMin % 60
        return if (hrs > 0) "${hrs}h ${mins}m left" else "${mins}m left"
    }
}

/**
 * Pure-JVM planner that picks ONLY already-watched completed downloads (oldest first)
 * to free space when a user-configured offline storage cap is exceeded.
 */
data class QuotaDownloadEntry(
    val itemId: String,
    val sizeBytes: Long,
    val isCompleted: Boolean,
    val isWatched: Boolean,
    val createdMs: Long
)

object OfflineQuotaPlanner {
    fun selectWatchedIdsToPrune(
        entries: List<QuotaDownloadEntry>,
        storageCapBytes: Long,
        incomingBytes: Long = 0L
    ): List<String> {
        if (storageCapBytes <= 0L) return emptyList()
        var projected = entries.filter { it.isCompleted }.sumOf { it.sizeBytes.coerceAtLeast(0L) } +
            incomingBytes.coerceAtLeast(0L)
        if (projected <= storageCapBytes) return emptyList()

        val candidates = entries
            .filter { it.isCompleted && it.isWatched && it.sizeBytes > 0L }
            .sortedBy { it.createdMs }

        val toDelete = mutableListOf<String>()
        for (item in candidates) {
            if (projected <= storageCapBytes) break
            toDelete.add(item.itemId)
            projected -= item.sizeBytes
        }
        return toDelete
    }
}
