package com.notjustfin.android.player

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.notjustfin.android.data.JellyfinClient
import com.notjustfin.android.data.MediaOrigin
import com.notjustfin.android.data.OfflineDownloadManager
import com.notjustfin.android.data.ServerSession
import com.notjustfin.android.data.UnifiedMediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class ExternalPlayerLaunchSpec(
    val mediaUri: Uri,
    val mimeType: String,
    val title: String,
    val positionMs: Long,
    val subtitleUris: List<Uri> = emptyList(),
    val usesLocalProxy: Boolean = false
)

/**
 * Resolves Jellyfin streams, Offline Downloads (FileProvider), and SMB2/SMB3 shares
 * (via SmbProxyForegroundService loopback HTTP Range proxy) into an Android ACTION_VIEW Intent
 * populated with VLC, mpv-android, MX Player, Kodi, and Nova extras.
 */
object ExternalPlayerLauncher {

    suspend fun resolveSpec(
        context: Context,
        jellyfinSession: ServerSession?,
        item: UnifiedMediaItem,
        overridePositionMs: Long? = null
    ): Result<ExternalPlayerLaunchSpec> = withContext(Dispatchers.IO) {
        runCatching {
            val appCtx = context.applicationContext
            val displayTitle = buildDisplayTitle(item)
            val startPosMs = (overridePositionMs ?: if (!item.isPlayed && item.playbackPositionSeconds > 10L) {
                item.playbackPositionSeconds * 1000L
            } else {
                0L
            }).coerceAtLeast(0L)

            // 1. Offline Download (or locally cached completed download)
            val localVideoPath = item.localFilePath?.takeIf { it.isNotBlank() }
                ?: OfflineDownloadManager.getCompletedDownload(item.id)?.localVideoPath
            if (localVideoPath != null) {
                val videoFile = File(localVideoPath)
                if (!videoFile.exists() || !videoFile.canRead()) {
                    throw IllegalStateException("Offline video file is unavailable on device storage.")
                }
                val authority = "${appCtx.packageName}.fileprovider"
                val contentUri = FileProvider.getUriForFile(appCtx, authority, videoFile)
                val subUris = mutableListOf<Uri>()
                val localSubPath = item.localSubtitlePath?.takeIf { it.isNotBlank() }
                    ?: OfflineDownloadManager.getCompletedDownload(item.id)?.localSubtitlePath
                if (localSubPath != null) {
                    val subFile = File(localSubPath)
                    if (subFile.exists() && subFile.canRead()) {
                        runCatching { FileProvider.getUriForFile(appCtx, authority, subFile) }
                            .getOrNull()?.let { subUris.add(it) }
                    }
                }
                return@runCatching ExternalPlayerLaunchSpec(
                    mediaUri = contentUri,
                    mimeType = guessMimeTypeFromName(videoFile.name),
                    title = displayTitle,
                    positionMs = startPosMs,
                    subtitleUris = subUris,
                    usesLocalProxy = false
                )
            }

            // 2. SMB2/SMB3 Share via Foreground-Service Loopback HTTP Range Proxy
            if (item.origin == MediaOrigin.SMB) {
                val share = item.smbShare
                    ?: throw IllegalStateException("SMB share configuration is missing for this item.")
                val relPath = item.smbRelativePath?.takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("SMB file path is missing for this item.")
                val proxyUrl = SmbProxyForegroundService.startAndRegister(
                    context = appCtx,
                    share = share,
                    relativePath = relPath,
                    displayTitle = displayTitle
                )
                return@runCatching ExternalPlayerLaunchSpec(
                    mediaUri = Uri.parse(proxyUrl),
                    mimeType = guessMimeTypeFromName(relPath),
                    title = displayTitle,
                    positionMs = startPosMs,
                    subtitleUris = emptyList(),
                    usesLocalProxy = true
                )
            }

            // 3. Jellyfin Direct Stream URL (already includes api_key query param)
            val sess = jellyfinSession
                ?: throw IllegalStateException("Jellyfin session is required to open this stream.")
            var jf = item.jellyfinItem
            if (jf == null || jf.mediaSources.isNullOrEmpty()) {
                val service = JellyfinClient.createService(sess.serverUrl)
                val auth = JellyfinClient.authHeader(sess.deviceId, sess.accessToken)
                jf = runCatching {
                    service.getItemDetail(auth, sess.userId, item.jellyfinItem?.id ?: item.id.removePrefix("jf:"))
                }.getOrNull() ?: jf
            }
            val resolvedJf = jf
                ?: throw IllegalStateException("Could not resolve Jellyfin media stream.")
            val directCandidates = JellyfinClient.directStreamUrls(sess, resolvedJf)
            val directUrl = directCandidates.firstOrNull()?.second
                ?: throw IllegalStateException("No playable Jellyfin stream URL available.")

            val subUris = resolvedJf.subtitleStreams
                .filter { it.isTextSubtitleStream }
                .take(4)
                .map { sub -> Uri.parse(JellyfinClient.subtitleVttUrl(sess, resolvedJf, sub.index)) }

            val container = resolvedJf.primaryMediaSource?.container
            ExternalPlayerLaunchSpec(
                mediaUri = Uri.parse(directUrl),
                mimeType = if (!container.isNullOrBlank()) guessMimeTypeFromName("video.$container") else "video/*",
                title = displayTitle,
                positionMs = startPosMs,
                subtitleUris = subUris,
                usesLocalProxy = false
            )
        }
    }

    /**
     * Builds an Android ACTION_VIEW Intent populated with extras recognized by
     * VLC, mpv-android, MX Player, Kodi, and Nova Video Player.
     */
    fun buildIntent(spec: ExternalPlayerLaunchSpec): Intent {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(spec.mediaUri, spec.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra("title", spec.title)
            putExtra("return_result", true)
            if (spec.positionMs > 0L) {
                // VLC reads Long `extra_position` + `from_start = false`; MX Player / Nova read Int `position`
                putExtra("extra_position", spec.positionMs)
                putExtra("from_start", false)
                putExtra("position", spec.positionMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            }
            if (spec.subtitleUris.isNotEmpty()) {
                val firstSub = spec.subtitleUris.first()
                // VLC single external subtitle URI
                putExtra("subtitles_location", firstSub)
                // MX Player / Nova subtitle arrays
                putExtra("subs", spec.subtitleUris.toTypedArray())
                putExtra("subs.enable", arrayOf(firstSub))
            }
        }

        // Attach ClipData so FLAG_GRANT_READ_URI_PERMISSION covers both video and local content:// subtitles
        val contentUris = buildList {
            if (spec.mediaUri.scheme.equals("content", ignoreCase = true)) add(spec.mediaUri)
            spec.subtitleUris.filter { it.scheme.equals("content", ignoreCase = true) }.forEach { add(it) }
        }
        if (contentUris.isNotEmpty()) {
            val clip = ClipData.newRawUri(spec.title, contentUris.first())
            for (i in 1 until contentUris.size) {
                clip.addItem(ClipData.Item(contentUris[i]))
            }
            intent.clipData = clip
        }
        return intent
    }

    fun buildChooserIntent(spec: ExternalPlayerLaunchSpec): Intent {
        val base = buildIntent(spec)
        return Intent.createChooser(base, "Open with External Player")
    }

    fun hasCompatiblePlayer(context: Context, intent: Intent): Boolean {
        return runCatching {
            context.packageManager.queryIntentActivities(intent, 0).isNotEmpty()
        }.getOrDefault(false)
    }

    /**
     * Extracts the resume position returned by VLC (`extra_position` Long) or MX Player / Nova
     * (`position` Int/Long) when the user exits the external player.
     */
    fun extractReturnedPositionMs(resultData: Intent?): Long? {
        val extras = resultData?.extras ?: return null
        val vlcPos = extras.getLong("extra_position", -1L)
        if (vlcPos > 0L) return vlcPos
        val longPos = runCatching { extras.getLong("position", -1L) }.getOrDefault(-1L)
        if (longPos > 0L) return longPos
        val intPos = runCatching { extras.getInt("position", -1) }.getOrDefault(-1)
        if (intPos > 0) return intPos.toLong()
        return null
    }

    private fun buildDisplayTitle(item: UnifiedMediaItem): String {
        return if (item.type == "Episode" && !item.seriesName.isNullOrBlank()) {
            val s = item.seasonNumber ?: 1
            val e = item.episodeNumber ?: 1
            "${item.seriesName} · S${s}E${e} · ${item.name}"
        } else {
            item.name
        }
    }

    private fun guessMimeTypeFromName(name: String): String {
        return when (name.substringAfterLast('.', "").lowercase(Locale.US)) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "avi" -> "video/x-msvideo"
            "mov" -> "video/quicktime"
            "ts", "m2ts" -> "video/mp2t"
            else -> "video/*"
        }
    }
}
