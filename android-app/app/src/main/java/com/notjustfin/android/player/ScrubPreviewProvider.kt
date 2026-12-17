package com.notjustfin.android.player

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.notjustfin.android.data.JellyfinClient
import com.notjustfin.android.data.JellyfinItem
import com.notjustfin.android.data.ServerSession
import com.notjustfin.android.data.TrickplayInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import kotlin.math.abs

/**
 * Immutable scrub preview frame referencing either a sub-rectangle inside a cached
 * Jellyfin Trickplay sprite sheet or a full local keyframe extracted from an offline file.
 */
data class ScrubPreviewFrame(
    val bitmap: ImageBitmap,
    val srcOffset: IntOffset,
    val srcSize: IntSize
)

/**
 * Per-item timeline scrub preview provider supporting:
 * 1. Jellyfin 10.9+ Trickplay sprite sheets (RGB_565 decoded, capped at 3 cached sheets for low-RAM TV sticks).
 * 2. Offline local video keyframe extraction via MediaMetadataRetriever (API 26 safe + mutex-guarded release).
 * 3. Graceful fallback (no visual frames) for SMB shares or Jellyfin libraries without Trickplay enabled.
 */
class ScrubPreviewProvider(
    private val jellyfinSession: ServerSession?,
    private val jellyfinItem: JellyfinItem?,
    private val mediaSourceId: String?,
    private val localFilePath: String?
) {
    private data class ResolvedTrickplay(
        val itemId: String,
        val mediaSourceId: String?,
        val info: TrickplayInfo
    )

    private val trickplay: ResolvedTrickplay? = resolveTrickplay(jellyfinSession, jellyfinItem, mediaSourceId)
    private val offlineFile: File? = localFilePath
        ?.takeIf { it.isNotBlank() }
        ?.let { File(it) }
        ?.takeIf { it.exists() && it.isFile }

    val hasVisualPreview: Boolean
        get() = trickplay != null || offlineFile != null

    val isOfflineSource: Boolean
        get() = trickplay == null && offlineFile != null

    private val tileCacheLock = Any()
    private val trickplaySheetCache = LruCache<Int, ImageBitmap>(MAX_TRICKPLAY_SHEETS)
    private val failedTileIndices = HashSet<Int>()

    private val offlineCacheLock = Any()
    private val offlineFrameCache = LruCache<Long, ImageBitmap>(MAX_OFFLINE_FRAMES)

    private val retrieverLock = Any()
    private var retriever: MediaMetadataRetriever? = null
    private var retrieverInitFailed = false

    @Volatile
    private var released = false

    /**
     * Zero-allocation synchronous lookup for already-cached Trickplay tiles or offline buckets.
     */
    fun getCachedFrame(positionMs: Long): ScrubPreviewFrame? {
        if (released) return null
        val tp = trickplay
        if (tp != null) {
            val coords = computeTileCoords(tp.info, positionMs) ?: return null
            val sheet = synchronized(tileCacheLock) { trickplaySheetCache.get(coords.tileIndex) } ?: return null
            return cropFrame(sheet, tp.info, coords.col, coords.row)
        }
        if (offlineFile != null) {
            val bucketMs = quantizeOfflineBucket(positionMs)
            val cached = synchronized(offlineCacheLock) { offlineFrameCache.get(bucketMs) } ?: return null
            return ScrubPreviewFrame(
                bitmap = cached,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(cached.width, cached.height)
            )
        }
        return null
    }

    /**
     * Resolves a preview frame off the main thread from either Jellyfin Trickplay or the offline file.
     */
    suspend fun loadFrame(positionMs: Long): ScrubPreviewFrame? {
        if (released) return null
        getCachedFrame(positionMs)?.let { return it }

        val tp = trickplay
        if (tp != null && jellyfinSession != null) {
            return loadTrickplayFrame(jellyfinSession, tp, positionMs)
        }
        val file = offlineFile
        if (file != null) {
            return loadOfflineFrame(file, positionMs)
        }
        return null
    }

    fun release() {
        released = true
        synchronized(retrieverLock) {
            runCatching { retriever?.release() }
            retriever = null
        }
        synchronized(tileCacheLock) {
            trickplaySheetCache.evictAll()
            failedTileIndices.clear()
        }
        synchronized(offlineCacheLock) {
            offlineFrameCache.evictAll()
        }
    }

    private suspend fun loadTrickplayFrame(
        session: ServerSession,
        tp: ResolvedTrickplay,
        positionMs: Long
    ): ScrubPreviewFrame? {
        val coords = computeTileCoords(tp.info, positionMs) ?: return null
        synchronized(tileCacheLock) {
            trickplaySheetCache.get(coords.tileIndex)?.let { sheet ->
                return cropFrame(sheet, tp.info, coords.col, coords.row)
            }
            if (coords.tileIndex in failedTileIndices) return null
        }

        val url = JellyfinClient.trickplayTileUrl(
            session = session,
            itemId = tp.itemId,
            mediaSourceId = tp.mediaSourceId,
            width = tp.info.width,
            tileIndex = coords.tileIndex
        )

        val decodedSheet: ImageBitmap? = withContext(Dispatchers.IO) {
            if (released) return@withContext null
            runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("Authorization", JellyfinClient.authHeader(session.deviceId, session.accessToken))
                    .header("X-Emby-Token", session.accessToken)
                    .get()
                    .build()

                JellyfinClient.sharedOkHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        if (response.code == 404) {
                            synchronized(tileCacheLock) { failedTileIndices.add(coords.tileIndex) }
                        }
                        return@use null
                    }
                    val bytes = response.body?.bytes() ?: return@use null
                    if (released || bytes.isEmpty()) return@use null
                    val opts = BitmapFactory.Options().apply {
                        // RGB_565 halves RAM footprint (~11.5 MB vs ~23 MB for 3200x1800 sheets)
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return@use null
                    if (released) {
                        bmp.recycle()
                        return@use null
                    }
                    bmp.asImageBitmap()
                }
            }.getOrNull()
        }

        if (decodedSheet == null || released) return null
        synchronized(tileCacheLock) {
            if (!released) {
                trickplaySheetCache.put(coords.tileIndex, decodedSheet)
            }
        }
        return cropFrame(decodedSheet, tp.info, coords.col, coords.row)
    }

    private suspend fun loadOfflineFrame(file: File, positionMs: Long): ScrubPreviewFrame? {
        val bucketMs = quantizeOfflineBucket(positionMs)
        synchronized(offlineCacheLock) {
            offlineFrameCache.get(bucketMs)?.let { cached ->
                return ScrubPreviewFrame(
                    bitmap = cached,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(cached.width, cached.height)
                )
            }
        }

        val extracted: ImageBitmap? = withContext(Dispatchers.IO) {
            synchronized(retrieverLock) {
                if (released || retrieverInitFailed) return@withContext null
                val mmr = retriever ?: runCatching {
                    MediaMetadataRetriever().apply { setDataSource(file.absolutePath) }
                }.onFailure {
                    retrieverInitFailed = true
                }.getOrNull()?.also { retriever = it } ?: return@withContext null

                if (released) return@withContext null
                val timeUs = bucketMs * 1_000L
                val bmp: Bitmap? = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        mmr.getScaledFrameAtTime(
                            timeUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            OFFLINE_PREVIEW_WIDTH,
                            OFFLINE_PREVIEW_HEIGHT
                        )
                    } else {
                        val raw = mmr.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            ?: return@runCatching null
                        if (raw.width <= OFFLINE_PREVIEW_WIDTH && raw.height <= OFFLINE_PREVIEW_HEIGHT) {
                            raw
                        } else {
                            val scale = minOf(
                                OFFLINE_PREVIEW_WIDTH.toFloat() / raw.width.coerceAtLeast(1),
                                OFFLINE_PREVIEW_HEIGHT.toFloat() / raw.height.coerceAtLeast(1)
                            )
                            val targetW = (raw.width * scale).toInt().coerceAtLeast(1)
                            val targetH = (raw.height * scale).toInt().coerceAtLeast(1)
                            val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
                            if (scaled !== raw) raw.recycle()
                            scaled
                        }
                    }
                }.getOrNull()

                if (bmp == null) return@withContext null
                if (released) {
                    bmp.recycle()
                    return@withContext null
                }
                bmp.asImageBitmap()
            }
        }

        if (extracted == null || released) return null
        synchronized(offlineCacheLock) {
            if (!released) {
                offlineFrameCache.put(bucketMs, extracted)
            }
        }
        return ScrubPreviewFrame(
            bitmap = extracted,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(extracted.width, extracted.height)
        )
    }

    private data class TileCoords(
        val tileIndex: Int,
        val col: Int,
        val row: Int
    )

    private fun computeTileCoords(info: TrickplayInfo, positionMs: Long): TileCoords? {
        if (!info.isValid) return null
        val intervalMs = info.interval.toLong()
        val framesPerTile = info.tileWidth * info.tileHeight
        if (intervalMs <= 0L || framesPerTile <= 0 || info.tileWidth <= 0) return null
        val maxIndex = (info.thumbnailCount - 1).coerceAtLeast(0)
        val frameIndex = (positionMs.coerceAtLeast(0L) / intervalMs).toInt().coerceIn(0, maxIndex)
        val tileIndex = frameIndex / framesPerTile
        val indexInTile = frameIndex % framesPerTile
        val col = indexInTile % info.tileWidth
        val row = indexInTile / info.tileWidth
        return TileCoords(tileIndex = tileIndex, col = col, row = row)
    }

    private fun cropFrame(
        sheet: ImageBitmap,
        info: TrickplayInfo,
        col: Int,
        row: Int
    ): ScrubPreviewFrame? {
        if (!info.isValid || sheet.width <= 0 || sheet.height <= 0) return null
        val cellW = info.width.coerceAtMost(sheet.width)
        val cellH = info.height.coerceAtMost(sheet.height)
        val left = (col * cellW).coerceIn(0, (sheet.width - cellW).coerceAtLeast(0))
        val top = (row * cellH).coerceIn(0, (sheet.height - cellH).coerceAtLeast(0))
        val safeW = cellW.coerceAtMost(sheet.width - left)
        val safeH = cellH.coerceAtMost(sheet.height - top)
        if (safeW <= 0 || safeH <= 0) return null
        return ScrubPreviewFrame(
            bitmap = sheet,
            srcOffset = IntOffset(left, top),
            srcSize = IntSize(safeW, safeH)
        )
    }

    private fun quantizeOfflineBucket(positionMs: Long): Long {
        return (positionMs.coerceAtLeast(0L) / OFFLINE_BUCKET_MS) * OFFLINE_BUCKET_MS
    }

    private fun resolveTrickplay(
        session: ServerSession?,
        item: JellyfinItem?,
        preferredMediaSourceId: String?
    ): ResolvedTrickplay? {
        if (session == null || item == null) return null
        val map = item.trickplay ?: return null
        if (map.isEmpty()) return null

        val matchedKey = preferredMediaSourceId?.takeIf { map.containsKey(it) }
            ?: item.primaryMediaSource?.id?.takeIf { map.containsKey(it) }
            ?: item.id.takeIf { map.containsKey(it) }
            ?: map.keys.firstOrNull()
            ?: return null

        val resolutions = map[matchedKey] ?: return null
        val bestInfo = resolutions.values
            .filter { it.isValid }
            .minByOrNull { abs(it.width - TARGET_TRICKPLAY_WIDTH) }
            ?: return null

        return ResolvedTrickplay(
            itemId = item.id,
            mediaSourceId = matchedKey,
            info = bestInfo
        )
    }

    companion object {
        private const val TARGET_TRICKPLAY_WIDTH = 320
        private const val MAX_TRICKPLAY_SHEETS = 3
        private const val MAX_OFFLINE_FRAMES = 16
        private const val OFFLINE_BUCKET_MS = 2_000L
        private const val OFFLINE_PREVIEW_WIDTH = 320
        private const val OFFLINE_PREVIEW_HEIGHT = 180
    }
}
