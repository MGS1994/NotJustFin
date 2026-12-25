package com.notjustfin.android.data

import com.notjustfin.android.smb.IndexedSmbFolder
import com.notjustfin.android.smb.SmbCatalogDatabase
import com.notjustfin.android.smb.SmbClientManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Result of restoring a backup payload into local storage, containing the refreshed state
 * snapshots needed by the ViewModel to update UI state on the main thread.
 */
data class BackupRestoreOutcome(
    val summary: NotJustFinBackupImportSummary,
    val playbackPreferences: PlaybackPreferences,
    val savedSessions: List<ServerSession>,
    val activeSession: ServerSession?,
    val mergedShares: List<SmbShareConfig>,
    val indexedFolders: List<IndexedSmbFolder>
)

/**
 * Handles local JSON backup export/import (plain or AES-256-GCM encrypted) and SMB backup upload.
 */
class BackupRepository(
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

    suspend fun exportBackupJson(
        playbackPreferences: PlaybackPreferences,
        includeSmbPasswords: Boolean,
        passphrase: String? = null
    ): String = withContext(Dispatchers.IO) {
        val jellyfinServers = sessionManager.loadSavedSessions().map { s ->
            BackupJellyfinServer(
                serverUrl = s.serverUrl,
                serverName = s.serverName,
                username = s.username,
                userId = s.userId,
                accessToken = if (includeSmbPasswords) s.accessToken else "",
                deviceId = if (includeSmbPasswords) s.deviceId else ""
            )
        }
        val cleanPass = passphrase?.takeIf { it.isNotBlank() }
        if (cleanPass != null) {
            NotJustFinBackupCodec.encodeEncrypted(
                playbackPreferences = playbackPreferences,
                seriesTrackPreferences = sessionManager.loadSeriesTrackPreferences(),
                smbShares = sessionManager.loadSmbShares(),
                indexedFolders = smbDb.getIndexedFolders(),
                smbMediaRecords = smbDb.getAllMediaItems(),
                includeSmbPasswords = includeSmbPasswords,
                jellyfinServers = jellyfinServers,
                passphrase = cleanPass
            )
        } else {
            NotJustFinBackupCodec.encode(
                playbackPreferences = playbackPreferences,
                seriesTrackPreferences = sessionManager.loadSeriesTrackPreferences(),
                smbShares = sessionManager.loadSmbShares(),
                indexedFolders = smbDb.getIndexedFolders(),
                smbMediaRecords = smbDb.getAllMediaItems(),
                includeSmbPasswords = includeSmbPasswords,
                jellyfinServers = jellyfinServers
            )
        }
    }

    suspend fun exportBackupToSmb(
        playbackPreferences: PlaybackPreferences,
        share: SmbShareConfig,
        folderRelativePath: String,
        includeSmbPasswords: Boolean,
        passphrase: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            val json = exportBackupJson(
                playbackPreferences = playbackPreferences,
                includeSmbPasswords = includeSmbPasswords,
                passphrase = passphrase
            )
            val cleanFolder = SmbClientManager.sanitizeRelativePath(folderRelativePath)
            val targetPath = if (cleanFolder.isBlank()) {
                "notjustfin-backup.json"
            } else {
                "$cleanFolder\\notjustfin-backup.json"
            }
            SmbClientManager.writeTextFile(share, targetPath, json).getOrThrow()
            val displayPath = "/${share.shareName}/" + targetPath.replace('\\', '/')
            if (!passphrase.isNullOrBlank()) {
                "Encrypted backup saved to $displayPath"
            } else {
                "Backup saved to $displayPath"
            }
        }
    }

    suspend fun importBackupJson(
        rawJson: String,
        passphrase: String? = null
    ): Result<BackupRestoreOutcome> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            val payload = NotJustFinBackupCodec.decode(rawJson, passphrase = passphrase)

            // Restore playback preferences & merge per-series track memory
            sessionManager.savePlaybackPreferences(payload.playbackPreferences)
            if (payload.seriesTrackPreferences.isNotEmpty()) {
                val mergedTracks = sessionManager.loadSeriesTrackPreferences().toMutableMap()
                mergedTracks.putAll(payload.seriesTrackPreferences)
                sessionManager.saveSeriesTrackPreferences(mergedTracks)
            }

            // Restore Jellyfin server sessions (when tokens are included) or prefill last server hints
            val defaultDeviceId = sessionManager.getOrCreateDeviceId()
            val fullJellyfinSessions = payload.jellyfinServers.mapNotNull { entry ->
                if (entry.serverUrl.isBlank() || entry.userId.isBlank() || entry.accessToken.isBlank()) {
                    null
                } else {
                    ServerSession(
                        serverUrl = entry.serverUrl,
                        serverName = entry.serverName.ifBlank { "Jellyfin" },
                        userId = entry.userId,
                        username = entry.username.ifBlank { "User" },
                        accessToken = entry.accessToken,
                        deviceId = entry.deviceId.ifBlank { defaultDeviceId }
                    )
                }
            }
            val updatedSessions = if (fullJellyfinSessions.isNotEmpty()) {
                sessionManager.saveRestoredSessions(fullJellyfinSessions)
            } else {
                sessionManager.loadSavedSessions()
            }
            payload.jellyfinServers.firstOrNull()?.let { hint ->
                if (hint.serverUrl.isNotBlank()) {
                    sessionManager.saveLastServerHints(hint.serverUrl, hint.username)
                }
            }

            // Merge SMB shares preserving local share IDs (when host+share match) and remapping folder/record IDs
            val existingShares = sessionManager.loadSmbShares()
            val mergeResult = SmbBackupMergePlanner.merge(
                existingShares = existingShares,
                incomingShares = payload.smbShares,
                incomingFolders = payload.indexedFolders,
                incomingRecords = payload.smbMediaRecords
            )
            if (payload.smbShares.isNotEmpty()) {
                sessionManager.saveSmbShares(mergeResult.mergedShares)
            }

            // Restore remapped indexed SMB folders and SMB media records (including watch progress/favorites)
            for (folder in mergeResult.remappedFolders) {
                smbDb.upsertIndexedFolder(folder)
            }
            for (record in mergeResult.remappedMediaRecords) {
                smbDb.upsertMediaItem(record)
            }

            BackupRestoreOutcome(
                summary = NotJustFinBackupImportSummary(
                    sharesRestored = payload.smbShares.size,
                    foldersRestored = mergeResult.remappedFolders.size,
                    mediaRecordsRestored = mergeResult.remappedMediaRecords.size,
                    seriesTrackPrefsRestored = payload.seriesTrackPreferences.size,
                    jellyfinServersRestored = payload.jellyfinServers.size
                ),
                playbackPreferences = payload.playbackPreferences,
                savedSessions = updatedSessions,
                activeSession = sessionManager.loadSession(),
                mergedShares = mergeResult.mergedShares,
                indexedFolders = smbDb.getIndexedFolders()
            )
        }
    }
}
