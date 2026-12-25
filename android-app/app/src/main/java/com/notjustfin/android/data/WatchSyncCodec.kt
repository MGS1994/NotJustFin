package com.notjustfin.android.data

import com.google.gson.GsonBuilder
import com.google.gson.JsonParser

/**
 * Lightweight SMB watch-progress sync envelope (`notjustfin-watch-sync.json`).
 * Syncs watched/resume/favorite state across phones and TVs on the same LAN using
 * deterministic timestamp last-write-wins merging — no external cloud account required.
 */
data class WatchSyncEntry(
    val shareHost: String = "",
    val shareName: String = "",
    val relativePath: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val watched: Boolean = false,
    val favorite: Boolean = false,
    val updatedMs: Long = 0L
) {
    fun syncKey(): String {
        val host = shareHost.trim().lowercase()
        val share = shareName.trim().lowercase()
        val path = SmbPruneDiff.normalizePath(relativePath)
        return "$host|$share|$path"
    }
}

data class WatchSyncPayload(
    val app: String = "NotJustFin",
    val schemaVersion: Int = 1,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val entries: List<WatchSyncEntry> = emptyList()
)

data class WatchSyncMergeResult(
    val mergedEntries: List<WatchSyncEntry>,
    val remoteWins: List<WatchSyncEntry>,
    val localChangedCount: Int,
    val remoteUpdatedCount: Int
)

object WatchSyncCodec {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun encode(entries: List<WatchSyncEntry>, updatedAtMs: Long = System.currentTimeMillis()): String {
        val cleaned = entries
            .filter { it.shareHost.isNotBlank() && it.shareName.isNotBlank() && it.relativePath.isNotBlank() }
            .sortedBy { it.syncKey() }
        return gson.toJson(
            WatchSyncPayload(
                app = "NotJustFin",
                schemaVersion = 1,
                updatedAtMs = updatedAtMs,
                entries = cleaned
            )
        )
    }

    fun decode(json: String): WatchSyncPayload {
        val trimmed = json.trim()
        if (trimmed.isEmpty()) return WatchSyncPayload(entries = emptyList())
        val el = runCatching { JsonParser.parseString(trimmed) }
            .getOrElse { throw IllegalArgumentException("Invalid watch sync JSON.", it) }
        require(el != null && el.isJsonObject) { "Watch sync file is not a valid JSON object." }
        val obj = el.asJsonObject
        val app = obj.get("app")?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asString }.getOrNull() }
        require(app.equals("NotJustFin", ignoreCase = true)) { "Unrecognized watch sync file." }
        val parsed = gson.fromJson(obj, WatchSyncPayload::class.java)
            ?: return WatchSyncPayload(entries = emptyList())
        val safeEntries = (parsed.entries as List<WatchSyncEntry>?).orEmpty()
            .filter {
                (it.shareHost as String?).orEmpty().isNotBlank() &&
                    (it.shareName as String?).orEmpty().isNotBlank() &&
                    (it.relativePath as String?).orEmpty().isNotBlank()
            }
            .map {
                it.copy(
                    shareHost = it.shareHost.trim(),
                    shareName = it.shareName.trim(),
                    relativePath = it.relativePath.trim(),
                    positionMs = it.positionMs.coerceAtLeast(0L),
                    durationMs = it.durationMs.coerceAtLeast(0L),
                    updatedMs = it.updatedMs.coerceAtLeast(0L)
                )
            }
        return parsed.copy(entries = safeEntries)
    }

    /**
     * Merges local and remote entries by normalized `(host, shareName, relativePath)` using
     * timestamp last-write-wins. Entries where remote is strictly newer are returned in
     * [WatchSyncMergeResult.remoteWins] so callers can persist them into local SQLite.
     */
    fun merge(
        localEntries: List<WatchSyncEntry>,
        remoteEntries: List<WatchSyncEntry>
    ): WatchSyncMergeResult {
        val merged = LinkedHashMap<String, WatchSyncEntry>()
        val remoteWins = mutableListOf<WatchSyncEntry>()
        var remoteUpdated = 0

        val localByKey = LinkedHashMap<String, WatchSyncEntry>()
        for (l in localEntries) {
            val k = l.syncKey()
            val prev = localByKey[k]
            if (prev == null || l.updatedMs > prev.updatedMs) {
                localByKey[k] = l
            }
        }
        val remoteByKey = LinkedHashMap<String, WatchSyncEntry>()
        for (r in remoteEntries) {
            val k = r.syncKey()
            val prev = remoteByKey[k]
            if (prev == null || r.updatedMs > prev.updatedMs) {
                remoteByKey[k] = r
            }
        }

        val allKeys = (localByKey.keys + remoteByKey.keys).toSortedSet()
        for (key in allKeys) {
            val local = localByKey[key]
            val remote = remoteByKey[key]
            when {
                local != null && remote == null -> {
                    merged[key] = local
                    remoteUpdated++
                }
                local == null && remote != null -> {
                    merged[key] = remote
                    remoteWins.add(remote)
                }
                local != null && remote != null -> {
                    if (remote.updatedMs > local.updatedMs) {
                        merged[key] = remote
                        if (remote.positionMs != local.positionMs ||
                            remote.durationMs != local.durationMs ||
                            remote.watched != local.watched ||
                            remote.favorite != local.favorite
                        ) {
                            remoteWins.add(remote)
                        }
                    } else {
                        merged[key] = local
                        if (local.updatedMs > remote.updatedMs) {
                            remoteUpdated++
                        }
                    }
                }
            }
        }

        return WatchSyncMergeResult(
            mergedEntries = merged.values.toList(),
            remoteWins = remoteWins,
            localChangedCount = remoteWins.size,
            remoteUpdatedCount = remoteUpdated
        )
    }
}
