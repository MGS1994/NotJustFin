package com.notjustfin.android.data

import android.content.Context
import android.os.Environment
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.fileinformation.FileStandardInformation
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2CreateOptions
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.share.DiskShare
import com.notjustfin.android.notifications.DownloadForegroundService
import com.notjustfin.android.notifications.NotJustFinNotificationHelper
import com.notjustfin.android.smb.OfflineDownloadRecord
import com.notjustfin.android.smb.SmbCatalogDatabase
import com.notjustfin.android.smb.SmbClientManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.EnumSet
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Manages offline video downloads for Android phones and tablets across both
 * Jellyfin direct streams and local SMB2/SMB3 shares, with live progress and subtitle caching.
 */
object OfflineDownloadManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val _downloads = MutableStateFlow<Map<String, OfflineDownloadRecord>>(emptyMap())
    val downloads: StateFlow<Map<String, OfflineDownloadRecord>> = _downloads.asStateFlow()

    @Volatile
    private var initialized = false

    private val downloadHttpClient by lazy {
        JellyfinClient.newHttpClientBuilder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val subtitleHttpClient by lazy {
        JellyfinClient.newHttpClientBuilder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun initialize(context: Context) {
        if (initialized) return
        initialized = true
        val appContext = context.applicationContext
        scope.launch {
            val db = SmbCatalogDatabase.getInstance(appContext)
            val rows = db.getAllDownloads()
            val cleaned = LinkedHashMap<String, OfflineDownloadRecord>()
            for (row in rows) {
                val adjusted = when {
                    row.status == OfflineDownloadRecord.STATUS_DOWNLOADING ||
                        row.status == OfflineDownloadRecord.STATUS_QUEUED -> {
                        val failed = row.copy(
                            status = OfflineDownloadRecord.STATUS_FAILED,
                            errorMessage = "Interrupted — tap to retry"
                        )
                        db.upsertDownload(failed)
                        failed
                    }
                    row.status == OfflineDownloadRecord.STATUS_COMPLETED &&
                        (row.localVideoPath.isBlank() || !File(row.localVideoPath).exists()) -> {
                        db.deleteDownload(row.itemId)
                        null
                    }
                    else -> row
                }
                if (adjusted != null) {
                    cleaned[adjusted.itemId] = adjusted
                }
            }
            _downloads.update { current ->
                // Preserve any downloads started concurrently before initialize() finished loading
                LinkedHashMap<String, OfflineDownloadRecord>(cleaned).apply {
                    putAll(current)
                }
            }
        }
    }

    fun getCompletedDownload(itemId: String): OfflineDownloadRecord? {
        val rec = _downloads.value[itemId] ?: return null
        if (rec.status != OfflineDownloadRecord.STATUS_COMPLETED) return null
        if (rec.localVideoPath.isBlank() || !File(rec.localVideoPath).exists()) return null
        return rec
    }

    fun totalUsedBytes(): Long {
        return _downloads.value.values.sumOf { rec ->
            if (rec.status == OfflineDownloadRecord.STATUS_COMPLETED) {
                val f = File(rec.localVideoPath)
                if (f.exists()) f.length() else rec.downloadedBytes
            } else {
                0L
            }
        }
    }

    fun toPlayableMediaItem(record: OfflineDownloadRecord): UnifiedMediaItem {
        val durationSec = record.durationMs / 1000L
        val posSec = record.positionMs / 1000L
        val pct = if (record.durationMs > 0L) {
            (record.positionMs.toDouble() / record.durationMs.toDouble()) * 100.0
        } else 0.0
        return UnifiedMediaItem(
            id = record.itemId,
            origin = MediaOrigin.OFFLINE,
            name = record.title,
            type = record.mediaType,
            overview = record.overview,
            productionYear = record.year,
            runtimeSeconds = durationSec,
            playbackPositionSeconds = posSec,
            playedPercentage = pct,
            seriesName = record.seriesName,
            seasonNumber = record.seasonNumber,
            episodeNumber = record.episodeNumber,
            resolutionLabel = record.resolutionLabel,
            hdrLabel = record.hdrLabel,
            audioLabel = record.audioLabel,
            posterUrl = record.posterUrl,
            backdropUrl = record.backdropUrl,
            logoUrl = record.logoUrl,
            localFilePath = record.localVideoPath,
            localSubtitlePath = record.localSubtitlePath
        )
    }

    /**
     * Starts a download after checking the optional Wi-Fi-only preference.
     * Returns null on success or a user-facing message if blocked.
     */
    fun startDownloadChecked(
        context: Context,
        item: UnifiedMediaItem,
        jellyfinSession: ServerSession?,
        wifiOnly: Boolean
    ): String? {
        if (wifiOnly && !NetworkConnectivityHelper.isWifiOrEthernetConnected(context)) {
            return "Wi-Fi Only Downloads is enabled. Connect to Wi-Fi to download."
        }
        startDownload(context, item, jellyfinSession)
        return null
    }

    /**
     * Enqueues all non-downloaded episodes of a season into the offline download manager.
     * Returns Pair(enqueuedCount, errorMessageOrNull).
     */
    fun startSeasonDownloads(
        context: Context,
        episodes: List<UnifiedMediaItem>,
        jellyfinSession: ServerSession?,
        wifiOnly: Boolean
    ): Pair<Int, String?> {
        if (wifiOnly && !NetworkConnectivityHelper.isWifiOrEthernetConnected(context)) {
            return 0 to "Wi-Fi Only Downloads is enabled. Connect to Wi-Fi to download this season."
        }
        val toQueue = episodes.filter { ep ->
            val existing = _downloads.value[ep.id]
            existing == null || existing.status == OfflineDownloadRecord.STATUS_FAILED
        }
        if (toQueue.isEmpty()) {
            return 0 to "All episodes in this season are already downloaded or downloading."
        }
        for (ep in toQueue) {
            startDownload(context, ep, jellyfinSession)
        }
        return toQueue.size to null
    }

    fun startDownload(
        context: Context,
        item: UnifiedMediaItem,
        jellyfinSession: ServerSession?
    ) {
        val appContext = context.applicationContext
        initialize(appContext)
        if (activeJobs[item.id]?.isActive == true) return

        val downloadsDir = File(
            appContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: appContext.filesDir,
            "notjustfin_downloads"
        ).apply { mkdirs() }

        val safeBaseName = item.id.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80)
        val initialExt = when {
            item.origin == MediaOrigin.SMB && !item.smbRelativePath.isNullOrBlank() -> {
                item.smbRelativePath.substringAfterLast('.', "mkv").lowercase().take(6)
            }
            !item.jellyfinItem?.primaryMediaSource?.container.isNullOrBlank() -> {
                JellyfinClient.normalizeContainerExtension(item.jellyfinItem!!.primaryMediaSource!!.container) ?: "mkv"
            }
            else -> "mkv"
        }.ifBlank { "mkv" }
        var targetFile = File(downloadsDir, "$safeBaseName.$initialExt")
        var tempFile = File(downloadsDir, "$safeBaseName.$initialExt.part")

        val initial = OfflineDownloadRecord(
            itemId = item.id,
            origin = item.origin.name,
            title = item.name,
            mediaType = item.type,
            seriesName = item.seriesName,
            seasonNumber = item.seasonNumber,
            episodeNumber = item.episodeNumber,
            overview = item.overview,
            year = item.productionYear,
            resolutionLabel = item.resolutionLabel,
            hdrLabel = item.hdrLabel,
            audioLabel = item.audioLabel,
            posterUrl = item.posterUrl,
            backdropUrl = item.backdropUrl,
            logoUrl = item.logoUrl,
            localVideoPath = targetFile.absolutePath,
            totalBytes = item.jellyfinItem?.primaryMediaSource?.size?.coerceAtLeast(0L) ?: 0L,
            downloadedBytes = 0L,
            status = OfflineDownloadRecord.STATUS_DOWNLOADING,
            durationMs = item.runtimeSeconds * 1000L,
            positionMs = item.playbackPositionSeconds * 1000L,
            createdMs = System.currentTimeMillis()
        )

        val db = SmbCatalogDatabase.getInstance(appContext)
        updateState(db, initial)
        DownloadForegroundService.sync(appContext)

        val job = scope.launch {
            try {
                if (tempFile.exists()) tempFile.delete()
                var currentRecord = initial

                if (item.origin == MediaOrigin.SMB) {
                    val share = item.smbShare ?: error("SMB share configuration unavailable.")
                    val relPath = item.smbRelativePath ?: error("SMB file path missing.")

                    val client = SmbClientManager.createClient()
                    try {
                        client.connect(share.host.trim(), share.port).use { conn ->
                            conn.authenticate(SmbClientManager.buildAuth(share)).use { sess ->
                                val diskShare = sess.connectShare(share.shareName.trim()) as? DiskShare
                                    ?: error("Could not open SMB share.")
                                diskShare.use { ds ->
                                    val safePath = SmbClientManager.sanitizeRelativePath(relPath)
                                    val smbFile = ds.openFile(
                                        safePath,
                                        EnumSet.of(AccessMask.GENERIC_READ),
                                        null,
                                        EnumSet.of(
                                            SMB2ShareAccess.FILE_SHARE_READ,
                                            SMB2ShareAccess.FILE_SHARE_WRITE,
                                            SMB2ShareAccess.FILE_SHARE_DELETE
                                        ),
                                        SMB2CreateDisposition.FILE_OPEN,
                                        EnumSet.of(SMB2CreateOptions.FILE_SEQUENTIAL_ONLY)
                                    )
                                    smbFile.use { file ->
                                        val total = file.getFileInformation(FileStandardInformation::class.java).endOfFile
                                        currentRecord = currentRecord.copy(totalBytes = total)
                                        updateState(db, currentRecord)

                                        val buf = ByteArray(64 * 1024)
                                        var offset = 0L
                                        var lastEmit = 0L
                                        FileOutputStream(tempFile).use { out ->
                                            while (isActive) {
                                                val read = file.read(buf, offset, 0, buf.size)
                                                if (read <= 0) break
                                                out.write(buf, 0, read)
                                                offset += read
                                                val now = System.currentTimeMillis()
                                                if (lastEmit == 0L || now - lastEmit >= 350L) {
                                                    lastEmit = now
                                                    currentRecord = currentRecord.copy(downloadedBytes = offset)
                                                    updateState(db, currentRecord)
                                                }
                                            }
                                        }
                                        if (!isActive) throw CancellationException("Download cancelled")
                                        if (offset <= 0L) error("SMB file returned 0 bytes.")
                                        currentRecord = currentRecord.copy(
                                            downloadedBytes = offset,
                                            totalBytes = if (total > 0L) total else offset
                                        )
                                    }
                                }
                            }
                        }
                    } finally {
                        runCatching { client.close() }
                    }

                    // Fetch sibling subtitle safely after video finishes
                    val cachedSub = runCatching {
                        val subs = SmbClientManager.findAndCacheSiblingSubtitles(appContext, share, relPath)
                        subs.firstOrNull()?.localFile?.let { src ->
                            val subOut = File(downloadsDir, "$safeBaseName.${src.extension.ifBlank { "srt" }}")
                            src.copyTo(subOut, overwrite = true)
                            subOut.absolutePath
                        }
                    }.getOrNull()
                    if (cachedSub != null) {
                        currentRecord = currentRecord.copy(localSubtitlePath = cachedSub)
                    }
                } else {
                    val sess = jellyfinSession ?: error("Jellyfin session unavailable.")
                    val rawJf = item.jellyfinItem ?: error("Jellyfin item details unavailable.")

                    // Hydrate full MediaSources metadata when missing so size, container, and source ID are accurate
                    val jf = if (rawJf.primaryMediaSource == null || rawJf.primaryMediaSource?.size == null) {
                        runCatching {
                            JellyfinClient.createService(sess.serverUrl).getItemDetail(
                                JellyfinClient.authHeader(sess.deviceId, sess.accessToken),
                                sess.userId,
                                rawJf.id
                            )
                        }.getOrElse { rawJf }
                    } else {
                        rawJf
                    }

                    val hydratedExt = JellyfinClient.normalizeContainerExtension(jf.primaryMediaSource?.container)
                        ?: initialExt
                    if (hydratedExt != initialExt) {
                        targetFile = File(downloadsDir, "$safeBaseName.$hydratedExt")
                        tempFile = File(downloadsDir, "$safeBaseName.$hydratedExt.part")
                        if (tempFile.exists()) tempFile.delete()
                    }

                    val knownSize = jf.primaryMediaSource?.size?.coerceAtLeast(0L) ?: 0L
                    if (knownSize > 0L || currentRecord.localVideoPath != targetFile.absolutePath) {
                        currentRecord = currentRecord.copy(
                            totalBytes = knownSize,
                            localVideoPath = targetFile.absolutePath
                        )
                        updateState(db, currentRecord)
                    }

                    // Video-FIRST download: try /Items/{id}/Download, falling back seamlessly to static direct streams
                    // (handles Jellyfin accounts that have "Allow media downloading" disabled with HTTP 403).
                    val authHeaders = JellyfinClient.httpHeaders(sess)
                    val candidateUrls = (
                        listOf(JellyfinClient.itemDownloadUrl(sess, jf)) +
                            JellyfinClient.directStreamUrls(sess, jf).map { it.second }
                        ).distinct()

                    var lastHttpError: String? = null
                    var downloadedVideoBytes = 0L

                    for (candidateUrl in candidateUrls) {
                        if (!isActive) throw CancellationException("Download cancelled")
                        if (tempFile.exists()) tempFile.delete()

                        val reqBuilder = Request.Builder()
                            .url(candidateUrl)
                            .header("Accept", "*/*")
                        authHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

                        val call = downloadHttpClient.newCall(reqBuilder.build())
                        val attemptOk = try {
                            call.execute().use { resp ->
                                if (!resp.isSuccessful) {
                                    lastHttpError = "Server returned HTTP ${resp.code}"
                                    false
                                } else {
                                    val body = resp.body
                                    if (body == null) {
                                        lastHttpError = "Empty download response"
                                        false
                                    } else {
                                        val contentLen = body.contentLength().coerceAtLeast(0L)
                                        val total = if (contentLen > 0L) contentLen else knownSize
                                        currentRecord = currentRecord.copy(totalBytes = total)
                                        updateState(db, currentRecord)

                                        val buf = ByteArray(64 * 1024)
                                        var copied = 0L
                                        var lastEmit = 0L
                                        body.byteStream().use { input ->
                                            FileOutputStream(tempFile).use { out ->
                                                while (isActive) {
                                                    val read = input.read(buf)
                                                    if (read <= 0) break
                                                    out.write(buf, 0, read)
                                                    copied += read
                                                    val now = System.currentTimeMillis()
                                                    if (lastEmit == 0L || now - lastEmit >= 350L) {
                                                        lastEmit = now
                                                        currentRecord = currentRecord.copy(
                                                            downloadedBytes = copied,
                                                            totalBytes = if (total > 0L) total else currentRecord.totalBytes
                                                        )
                                                        updateState(db, currentRecord)
                                                    }
                                                }
                                            }
                                        }
                                        if (!isActive) throw CancellationException("Download cancelled")
                                        if (copied <= 0L) {
                                            lastHttpError = "Server returned 0 bytes"
                                            false
                                        } else {
                                            downloadedVideoBytes = copied
                                            currentRecord = currentRecord.copy(
                                                downloadedBytes = copied,
                                                totalBytes = if (total > 0L) total else copied
                                            )
                                            true
                                        }
                                    }
                                }
                            }
                        } catch (ce: CancellationException) {
                            call.cancel()
                            throw ce
                        } catch (ioErr: Throwable) {
                            lastHttpError = ioErr.message ?: "Network error"
                            false
                        }

                        if (attemptOk) break
                    }

                    if (downloadedVideoBytes <= 0L) {
                        error(lastHttpError ?: "Could not download video from Jellyfin server.")
                    }

                    // Safely fetch text-only subtitle AFTER video finishes (short timeout, never blocks or fails video)
                    val cachedSub = runCatching {
                        val textSubs = jf.subtitleStreams.filter { it.isTextSubtitleStream }
                        val subTrack = textSubs.firstOrNull { it.isExternal && it.isDefault }
                            ?: textSubs.firstOrNull { it.isExternal }
                            ?: textSubs.firstOrNull { it.isDefault }
                            ?: textSubs.firstOrNull()
                        if (subTrack != null) {
                            val subUrl = JellyfinClient.subtitleVttUrl(sess, jf, subTrack.index)
                            val subReqBuilder = Request.Builder().url(subUrl)
                            authHeaders.forEach { (k, v) -> subReqBuilder.header(k, v) }
                            subtitleHttpClient.newCall(subReqBuilder.build()).execute().use { resp ->
                                if (resp.isSuccessful) {
                                    val bodyBytes = resp.body?.bytes()
                                    if (bodyBytes != null && bodyBytes.isNotEmpty()) {
                                        val subOut = File(downloadsDir, "$safeBaseName.vtt")
                                        subOut.writeBytes(bodyBytes)
                                        subOut.absolutePath
                                    } else null
                                } else null
                            }
                        } else null
                    }.getOrNull()

                    if (cachedSub != null) {
                        currentRecord = currentRecord.copy(localSubtitlePath = cachedSub)
                    }
                }

                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }

                val finished = currentRecord.copy(
                    localVideoPath = targetFile.absolutePath,
                    status = OfflineDownloadRecord.STATUS_COMPLETED,
                    errorMessage = null
                )
                updateState(db, finished)
                val epTag = if (finished.seasonNumber != null && finished.episodeNumber != null) {
                    "S${finished.seasonNumber}E${finished.episodeNumber}"
                } else null
                NotJustFinNotificationHelper.postDownloadResultNotification(
                    context = appContext,
                    itemId = finished.itemId,
                    title = finished.seriesName?.takeIf { it.isNotBlank() } ?: finished.title,
                    subtitle = if (!finished.seriesName.isNullOrBlank()) {
                        listOfNotNull(epTag, finished.title).joinToString(" · ")
                    } else null,
                    success = true,
                    detailText = formatBytes(finished.downloadedBytes.coerceAtLeast(targetFile.length()))
                )
            } catch (_: CancellationException) {
                runCatching { tempFile.delete() }
            } catch (err: Throwable) {
                runCatching { tempFile.delete() }
                val failed = initial.copy(
                    status = OfflineDownloadRecord.STATUS_FAILED,
                    errorMessage = err.message?.take(120) ?: "Download failed"
                )
                updateState(db, failed)
                NotJustFinNotificationHelper.postDownloadResultNotification(
                    context = appContext,
                    itemId = failed.itemId,
                    title = failed.seriesName?.takeIf { it.isNotBlank() } ?: failed.title,
                    subtitle = if (!failed.seriesName.isNullOrBlank()) failed.title else null,
                    success = false,
                    detailText = failed.errorMessage ?: "Download failed"
                )
            } finally {
                activeJobs.remove(item.id)
                DownloadForegroundService.sync(appContext)
            }
        }
        activeJobs[item.id] = job
    }

    fun cancelOrDeleteDownload(context: Context, itemId: String) {
        activeJobs.remove(itemId)?.cancel()
        val appContext = context.applicationContext
        var removed: OfflineDownloadRecord? = null
        _downloads.update { current ->
            removed = current[itemId]
            current - itemId
        }
        DownloadForegroundService.sync(appContext)

        scope.launch {
            val db = SmbCatalogDatabase.getInstance(appContext)
            val rec = removed ?: db.getDownloadById(itemId)
            if (rec != null) {
                if (rec.localVideoPath.isNotBlank()) {
                    runCatching { File(rec.localVideoPath).delete() }
                    runCatching { File("${rec.localVideoPath}.part").delete() }
                }
                if (!rec.localSubtitlePath.isNullOrBlank()) {
                    runCatching { File(rec.localSubtitlePath).delete() }
                }
            }
            db.deleteDownload(itemId)
        }
    }

    fun updateOfflinePosition(context: Context, itemId: String, positionMs: Long, durationMs: Long) {
        val appContext = context.applicationContext
        var didUpdate = false
        _downloads.update { current ->
            val existing = current[itemId] ?: return@update current
            didUpdate = true
            val updated = existing.copy(
                positionMs = positionMs.coerceAtLeast(0L),
                durationMs = if (durationMs > 0L) durationMs else existing.durationMs
            )
            current + (itemId to updated)
        }
        if (didUpdate) {
            scope.launch {
                SmbCatalogDatabase.getInstance(appContext)
                    .updateDownloadPlaybackPosition(itemId, positionMs, durationMs)
            }
        }
    }

    private fun updateState(db: SmbCatalogDatabase, record: OfflineDownloadRecord) {
        db.upsertDownload(record)
        _downloads.update { current -> current + (record.itemId to record) }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val kb = bytes / 1024.0
        if (kb < 1024.0) {
            return String.format("%.0f KB", kb)
        }
        val mb = kb / 1024.0
        return when {
            mb >= 1024.0 -> String.format("%.2f GB", mb / 1024.0)
            mb < 10.0 -> String.format("%.1f MB", mb)
            else -> String.format("%.0f MB", mb)
        }
    }
}
