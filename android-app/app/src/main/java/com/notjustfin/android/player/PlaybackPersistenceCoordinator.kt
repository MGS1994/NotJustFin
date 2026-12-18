package com.notjustfin.android.player

import android.content.Context
import com.notjustfin.android.data.JellyfinClient
import com.notjustfin.android.data.OfflineDownloadManager
import com.notjustfin.android.data.PlaybackPreferences
import com.notjustfin.android.data.PlaybackProgressPayload
import com.notjustfin.android.data.ScrobbleManager
import com.notjustfin.android.data.ServerSession
import com.notjustfin.android.data.SessionManager
import com.notjustfin.android.data.UnifiedMediaItem
import com.notjustfin.android.smb.SmbCatalogDatabase
import com.notjustfin.android.tv.TvWatchNextManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/**
 * Application-lifetime coordinator for player teardown persistence.
 *
 * Uses a dedicated [SupervisorJob] + [Dispatchers.IO] scope that outlives Compose's
 * composition tree so Jellyfin `Sessions/Playing/Stopped` notifications, final resume
 * timestamps (Jellyfin, SMB, Offline), Trakt/Simkl stop scrobbles, and Android TV Watch Next
 * updates are never cancelled when the user exits the video player.
 */
object PlaybackPersistenceCoordinator {

    private val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _persistedItemIds = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val persistedItemIds: SharedFlow<String> = _persistedItemIds.asSharedFlow()

    fun persistExit(
        context: Context,
        itemId: String,
        isOffline: Boolean,
        isSmb: Boolean,
        isExternal: Boolean = false,
        isTv: Boolean,
        positionMs: Long,
        durationMs: Long,
        jellyfinSession: ServerSession?,
        jellyfinItemId: String?,
        mediaSourceId: String?,
        playSessionId: String?,
        wasTranscoding: Boolean,
        scrobbleItem: UnifiedMediaItem? = null,
        playbackPreferences: PlaybackPreferences? = null
    ) {
        if (isExternal) {
            _persistedItemIds.tryEmit(itemId)
            return
        }
        val appContext = context.applicationContext
        val safePos = positionMs.coerceAtLeast(0L)
        val safeDur = durationMs.coerceAtLeast(0L)

        persistenceScope.launch {
            try {
                if (isTv && safeDur > 0L && safePos.toDouble() / safeDur.toDouble() >= 0.92) {
                    runCatching { TvWatchNextManager.removeFromWatchNext(appContext, itemId) }
                }

                when {
                    isOffline -> {
                        if (safePos > 2000L) {
                            OfflineDownloadManager.updateOfflinePosition(appContext, itemId, safePos, safeDur)
                        }
                    }
                    isSmb -> {
                        if (safePos > 2000L) {
                            runCatching {
                                SmbCatalogDatabase.getInstance(appContext)
                                    .updatePlaybackProgress(itemId, safePos, safeDur)
                            }
                        }
                    }
                    jellyfinSession != null && !jellyfinItemId.isNullOrBlank() -> {
                        runCatching {
                            val service = JellyfinClient.createService(jellyfinSession.serverUrl)
                            service.reportPlaybackStopped(
                                JellyfinClient.authHeader(jellyfinSession.deviceId, jellyfinSession.accessToken),
                                PlaybackProgressPayload(
                                    itemId = jellyfinItemId,
                                    mediaSourceId = mediaSourceId ?: jellyfinItemId,
                                    positionTicks = safePos * 10_000L,
                                    isPaused = true,
                                    playMethod = if (wasTranscoding) "Transcode" else "DirectStream",
                                    playSessionId = playSessionId
                                )
                            )
                        }
                    }
                }

                if (scrobbleItem != null && playbackPreferences != null && safePos > 2000L) {
                    runCatching {
                        ScrobbleManager.scrobblePlaybackEvent(
                            sessionManager = SessionManager(appContext),
                            prefs = playbackPreferences,
                            item = scrobbleItem,
                            action = "stop",
                            positionMs = safePos,
                            durationMs = safeDur
                        )
                    }
                }
            } finally {
                _persistedItemIds.tryEmit(itemId)
            }
        }
    }

    fun removeWatchNextAsync(context: Context, itemId: String) {
        val appContext = context.applicationContext
        persistenceScope.launch {
            runCatching { TvWatchNextManager.removeFromWatchNext(appContext, itemId) }
        }
    }
}
