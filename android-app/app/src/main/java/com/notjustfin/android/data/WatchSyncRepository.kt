package com.notjustfin.android.data

import com.notjustfin.android.smb.SmbCatalogDatabase
import com.notjustfin.android.smb.SmbClientManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Outcome of an SMB watch-progress sync run.
 */
data class WatchSyncOutcome(
    val message: String,
    val localChangedCount: Int,
    val remoteUpdatedCount: Int
)

/**
 * Two-way timestamp last-write-wins sync repository for SMB watch progress, watched status,
 * and favorites via `notjustfin-watch-sync.json` stored on a connected SMB share.
 */
class WatchSyncRepository(
    private val sessionManager: SessionManager,
    private val smbDb: SmbCatalogDatabase
) {
    private suspend inline fun <T> runSuspendCatching(crossinline block: suspend () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    suspend fun syncSmbWatchProgress(
        prefs: PlaybackPreferences,
        shareIdOverride: String? = null
    ): Result<WatchSyncOutcome> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            val shares = sessionManager.loadSmbShares()
            val targetShareId = shareIdOverride?.takeIf { it.isNotBlank() } ?: prefs.smbWatchSyncShareId
            val targetShare = shares.firstOrNull { it.id == targetShareId }
                ?: shares.firstOrNull()
                ?: error("No connected SMB share available for watch-progress sync.")
            val syncPath = SmbClientManager.sanitizeRelativePath(prefs.smbWatchSyncRelativePath)
                .ifBlank { "notjustfin-watch-sync.json" }

            val sharesById = shares.associateBy { it.id }
            val localRecords = smbDb.getAllMediaItems()
            val localEntries = localRecords.mapNotNull { rec ->
                val share = sharesById[rec.shareId] ?: return@mapNotNull null
                WatchSyncEntry(
                    shareHost = share.host,
                    shareName = share.shareName,
                    relativePath = rec.relativePath,
                    positionMs = rec.positionMs,
                    durationMs = rec.durationMs,
                    watched = rec.watched,
                    favorite = rec.favorite,
                    updatedMs = rec.updatedMs
                )
            }

            val remoteJson = SmbClientManager.readTextFileOrNull(targetShare, syncPath).getOrThrow()
            val remoteEntries = if (remoteJson == null) {
                emptyList()
            } else {
                if (remoteJson.isBlank()) {
                    error("Remote watch-sync file '$syncPath' is empty. Sync aborted to prevent overwriting watch history.")
                }
                runCatching { WatchSyncCodec.decode(remoteJson).entries }.getOrElse { err ->
                    throw IllegalStateException(
                        "Remote watch-sync file '$syncPath' is corrupted or unreadable (${err.message ?: "parse error"}). Sync aborted to prevent overwriting watch history.",
                        err
                    )
                }
            }

            val mergeResult = WatchSyncCodec.merge(localEntries, remoteEntries)
            if (mergeResult.remoteWins.isNotEmpty()) {
                val localByKey = localRecords.mapNotNull { rec ->
                    val share = sharesById[rec.shareId] ?: return@mapNotNull null
                    val key = "${share.host.trim().lowercase()}|${share.shareName.trim().lowercase()}|${SmbPruneDiff.normalizePath(rec.relativePath)}"
                    key to rec
                }.toMap()
                for (win in mergeResult.remoteWins) {
                    val rec = localByKey[win.syncKey()] ?: continue
                    smbDb.upsertMediaItem(
                        rec.copy(
                            positionMs = win.positionMs,
                            durationMs = if (win.durationMs > 0L) win.durationMs else rec.durationMs,
                            watched = win.watched,
                            favorite = win.favorite,
                            updatedMs = win.updatedMs
                        )
                    )
                }
            }

            val encoded = WatchSyncCodec.encode(mergeResult.mergedEntries)
            SmbClientManager.writeTextFileAtomic(targetShare, syncPath, encoded).getOrThrow()

            WatchSyncOutcome(
                message = "Synced with ${targetShare.displayName}: ${mergeResult.localChangedCount} updated locally, ${mergeResult.remoteUpdatedCount} pushed.",
                localChangedCount = mergeResult.localChangedCount,
                remoteUpdatedCount = mergeResult.remoteUpdatedCount
            )
        }
    }
}
