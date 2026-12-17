package com.notjustfin.android.tv

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.provider.BaseColumns
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram
import com.notjustfin.android.data.UnifiedMediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * CompositionLocal indicating whether NotJustFin is running in 10-foot Android TV / Google TV mode.
 */
val LocalIsTv = staticCompositionLocalOf { false }

/**
 * Reliably detects Android TV, Google TV, Nvidia Shield, Fire TV, and Leanback TV devices.
 */
fun isAndroidTvDevice(context: Context): Boolean {
    val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    val isTvMode = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
    val pm = context.packageManager
    val hasLeanback = pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    @Suppress("DEPRECATION")
    val hasTelevision = pm.hasSystemFeature(PackageManager.FEATURE_TELEVISION)
    return isTvMode || hasLeanback || hasTelevision
}

/**
 * Publishes NotJustFin's Continue Watching & Next Up titles onto the native
 * Android TV & Google TV "Play Next" home screen row with deep-link playback.
 */
object TvWatchNextManager {

    private const val MAX_WATCH_NEXT_PROGRAMS = 10

    suspend fun syncWatchNext(
        context: Context,
        resumeItems: List<UnifiedMediaItem>,
        nextUpItems: List<UnifiedMediaItem>
    ) = withContext(Dispatchers.IO) {
        if (!isAndroidTvDevice(context)) return@withContext

        runCatching {
            val resolver = context.contentResolver
            val existingIdsByProviderId = queryExistingWatchNextIds(context)

            val desired = LinkedHashMap<String, Pair<UnifiedMediaItem, Int>>()
            resumeItems.forEach { item ->
                if (!item.isPlayed && desired.size < MAX_WATCH_NEXT_PROGRAMS) {
                    desired[item.id] = item to TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE
                }
            }
            nextUpItems.forEach { item ->
                if (!item.isPlayed && !desired.containsKey(item.id) && desired.size < MAX_WATCH_NEXT_PROGRAMS) {
                    desired[item.id] = item to TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_NEXT
                }
            }

            val now = System.currentTimeMillis()
            var offset = 0L

            desired.forEach { (providerId, pair) ->
                val (item, watchNextType) = pair
                val engagementTime = item.lastPlayedMs.takeIf { it > 0L } ?: (now - offset * 1000L)
                offset++

                val program = buildWatchNextProgram(item, watchNextType, engagementTime)
                val existingRowId = existingIdsByProviderId.remove(providerId)
                if (existingRowId != null) {
                    val uri = TvContractCompat.buildWatchNextProgramUri(existingRowId)
                    resolver.update(uri, program.toContentValues(), null, null)
                } else {
                    resolver.insert(
                        TvContractCompat.WatchNextPrograms.CONTENT_URI,
                        program.toContentValues()
                    )
                }
            }

            // Remove completed or stale programs no longer in Continue Watching / Next Up
            existingIdsByProviderId.values.forEach { staleRowId ->
                val uri = TvContractCompat.buildWatchNextProgramUri(staleRowId)
                resolver.delete(uri, null, null)
            }
        }
    }

    suspend fun removeFromWatchNext(context: Context, itemId: String) = withContext(Dispatchers.IO) {
        if (!isAndroidTvDevice(context)) return@withContext
        runCatching {
            val existing = queryExistingWatchNextIds(context)
            val rowId = existing[itemId] ?: return@runCatching
            val uri = TvContractCompat.buildWatchNextProgramUri(rowId)
            context.contentResolver.delete(uri, null, null)
        }
    }

    private fun queryExistingWatchNextIds(context: Context): MutableMap<String, Long> {
        val result = mutableMapOf<String, Long>()
        val projection = arrayOf(
            BaseColumns._ID,
            TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID
        )
        context.contentResolver.query(
            TvContractCompat.WatchNextPrograms.CONTENT_URI,
            projection,
            null,
            null,
            null
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(BaseColumns._ID)
            val providerIdx = cursor.getColumnIndex(TvContractCompat.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID)
            if (idIdx >= 0 && providerIdx >= 0) {
                while (cursor.moveToNext()) {
                    val rowId = cursor.getLong(idIdx)
                    val providerId = cursor.getString(providerIdx)
                    if (!providerId.isNullOrBlank()) {
                        result[providerId] = rowId
                    }
                }
            }
        }
        return result
    }

    private fun buildWatchNextProgram(
        item: UnifiedMediaItem,
        watchNextType: Int,
        engagementTimeMs: Long
    ): WatchNextProgram {
        val isEpisode = item.type == "Episode" || !item.seriesName.isNullOrBlank()
        val artUrl = item.backdropUrl.ifBlank { item.posterUrl }
        val deepLink = Uri.parse("notjustfin://play?id=${Uri.encode(item.id)}")

        val builder = WatchNextProgram.Builder()
            .setType(
                if (isEpisode) TvContractCompat.WatchNextPrograms.TYPE_TV_EPISODE
                else TvContractCompat.WatchNextPrograms.TYPE_MOVIE
            )
            .setWatchNextType(watchNextType)
            .setLastEngagementTimeUtcMillis(engagementTimeMs)
            .setTitle(if (isEpisode && !item.seriesName.isNullOrBlank()) item.seriesName else item.name)
            .setInternalProviderId(item.id)
            .setIntentUri(deepLink)
            .setPosterArtAspectRatio(TvContractCompat.WatchNextPrograms.ASPECT_RATIO_16_9)

        if (isEpisode) {
            builder.setEpisodeTitle(item.name)
            item.seasonNumber?.let { builder.setSeasonNumber(it) }
            item.episodeNumber?.let { builder.setEpisodeNumber(it) }
        }

        item.overview?.takeIf { it.isNotBlank() }?.let {
            builder.setDescription(it.take(260))
        }

        if (artUrl.startsWith("http://", ignoreCase = true) || artUrl.startsWith("https://", ignoreCase = true)) {
            builder.setPosterArtUri(Uri.parse(artUrl))
        }

        val durationMs = (item.runtimeSeconds * 1000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val posMs = (item.playbackPositionSeconds * 1000L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        if (durationMs > 0) {
            builder.setDurationMillis(durationMs)
        }
        if (posMs > 0 && (durationMs == 0 || posMs < durationMs)) {
            builder.setLastPlaybackPositionMillis(posMs)
        }

        return builder.build()
    }
}
