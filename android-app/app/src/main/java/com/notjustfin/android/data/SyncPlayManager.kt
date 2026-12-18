package com.notjustfin.android.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.time.Instant

data class SyncPlayUiState(
    val isConnectedSocket: Boolean = false,
    val availableGroups: List<SyncPlayGroupInfo> = emptyList(),
    val activeGroup: SyncPlayGroupInfo? = null,
    val isLoading: Boolean = false,
    val statusMessage: String? = null,
    val error: String? = null,
    val lastPingMs: Long = 0L
) {
    val isInGroup: Boolean get() = activeGroup != null
}

sealed interface SyncPlayRemoteEvent {
    data class PlaybackCommand(
        val command: String, // "Play", "Unpause", "Pause", "Seek", "Stop"
        val positionMs: Long,
        val whenEpochMs: Long,
        val playlistItemId: String? = null
    ) : SyncPlayRemoteEvent

    data class QueueItemChanged(
        val itemId: String,
        val startPositionMs: Long
    ) : SyncPlayRemoteEvent
}

/**
 * Jellyfin 10.9+ SyncPlay Watch Together coordinator (REST + OkHttp WebSocket).
 * Reuses [JellyfinClient.sharedOkHttpClient] and compensates for network latency
 * while suppressing echo loops from incoming remote commands.
 */
object SyncPlayManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(SyncPlayUiState())
    val state: StateFlow<SyncPlayUiState> = _state.asStateFlow()

    private val _remoteEvents = MutableSharedFlow<SyncPlayRemoteEvent>(extraBufferCapacity = 24)
    val remoteEvents: SharedFlow<SyncPlayRemoteEvent> = _remoteEvents.asSharedFlow()

    @Volatile
    private var activeSession: ServerSession? = null

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    private var keepAliveJob: Job? = null

    @Volatile
    private var lastQueueItemEmitted: String? = null

    @Volatile
    private var suppressOutgoingUntilMs: Long = 0L

    fun markIncomingCommandApplied(windowMs: Long = 1600L) {
        suppressOutgoingUntilMs = System.currentTimeMillis() + windowMs
    }

    fun shouldSuppressOutgoingCommand(nowMs: Long = System.currentTimeMillis()): Boolean =
        nowMs < suppressOutgoingUntilMs

    fun buildWebSocketUrl(session: ServerSession): String {
        val base = JellyfinClient.normalizeUrl(session.serverUrl)
        val wsBase = when {
            base.startsWith("https://", ignoreCase = true) -> "wss://" + base.substring(8)
            base.startsWith("http://", ignoreCase = true) -> "ws://" + base.substring(7)
            else -> "ws://$base"
        }
        val token = JellyfinClient.encodeQueryParam(session.accessToken)
        val dev = JellyfinClient.encodeQueryParam(session.deviceId)
        return "$wsBase/socket?api_key=$token&deviceId=$dev"
    }

    fun ticksToMs(ticks: Long): Long = (ticks / 10_000L).coerceAtLeast(0L)

    fun msToTicks(ms: Long): Long = ms.coerceAtLeast(0L) * 10_000L

    fun computeDriftCorrectedTargetMs(
        targetPositionMs: Long,
        whenEpochMs: Long,
        nowEpochMs: Long,
        isPlaying: Boolean,
        roundTripMs: Long
    ): Long {
        if (!isPlaying || whenEpochMs <= 0L) return targetPositionMs.coerceAtLeast(0L)
        val elapsedMs = (nowEpochMs - whenEpochMs).coerceIn(0L, 15_000L)
        val oneWayLatency = (roundTripMs / 2L).coerceIn(0L, 1500L)
        return (targetPositionMs + elapsedMs + oneWayLatency).coerceAtLeast(0L)
    }

    fun shouldSeekForDrift(
        localPositionMs: Long,
        expectedPositionMs: Long,
        thresholdMs: Long = 1200L
    ): Boolean = kotlin.math.abs(localPositionMs - expectedPositionMs) > thresholdMs

    suspend fun refreshGroups(session: ServerSession) {
        activeSession = session
        _state.update { it.copy(isLoading = true, error = null) }
        try {
            val service = JellyfinClient.createService(session.serverUrl)
            val auth = JellyfinClient.authHeader(session.deviceId, session.accessToken)
            val groups = service.getSyncPlayGroups(auth)
            val currentGroupId = _state.value.activeGroup?.groupId
            val updatedActive = currentGroupId?.let { id -> groups.firstOrNull { it.groupId == id } }
                ?: groups.firstOrNull { group ->
                    group.participants.any { it.equals(session.username, ignoreCase = true) }
                }
            _state.update {
                it.copy(
                    availableGroups = groups,
                    activeGroup = updatedActive,
                    isLoading = false,
                    error = null
                )
            }
            if (updatedActive != null) {
                ensureWebSocketConnected(session)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            _state.update {
                it.copy(
                    isLoading = false,
                    error = t.message ?: "Unable to fetch SyncPlay rooms from Jellyfin."
                )
            }
        }
    }

    suspend fun createRoom(session: ServerSession, groupName: String) {
        val cleanName = groupName.trim().ifBlank { "${session.username}'s Watch Party" }
        activeSession = session
        _state.update { it.copy(isLoading = true, error = null, statusMessage = null) }
        try {
            ensureWebSocketConnected(session)
            val service = JellyfinClient.createService(session.serverUrl)
            val auth = JellyfinClient.authHeader(session.deviceId, session.accessToken)
            service.createSyncPlayGroup(auth, SyncPlayCreateGroupRequest(cleanName))
            refreshGroups(session)
            _state.update { it.copy(statusMessage = "Created SyncPlay room \"$cleanName\"") }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            _state.update { it.copy(isLoading = false, error = t.message ?: "Failed to create room.") }
        }
    }

    suspend fun joinRoom(session: ServerSession, groupId: String) {
        activeSession = session
        _state.update { it.copy(isLoading = true, error = null, statusMessage = null) }
        try {
            ensureWebSocketConnected(session)
            val service = JellyfinClient.createService(session.serverUrl)
            val auth = JellyfinClient.authHeader(session.deviceId, session.accessToken)
            service.joinSyncPlayGroup(auth, SyncPlayJoinGroupRequest(groupId))
            refreshGroups(session)
            val joined = _state.value.activeGroup
            if (joined != null && !joined.playingItemId.isNullOrBlank()) {
                _remoteEvents.tryEmit(
                    SyncPlayRemoteEvent.QueueItemChanged(
                        itemId = joined.playingItemId,
                        startPositionMs = ticksToMs(joined.positionTicks)
                    )
                )
            }
            _state.update { it.copy(statusMessage = "Joined SyncPlay room") }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            _state.update { it.copy(isLoading = false, error = t.message ?: "Failed to join room.") }
        }
    }

    suspend fun leaveRoom(session: ServerSession?) {
        val sess = session ?: activeSession
        lastQueueItemEmitted = null
        if (sess != null) {
            runCatching {
                val service = JellyfinClient.createService(sess.serverUrl)
                val auth = JellyfinClient.authHeader(sess.deviceId, sess.accessToken)
                service.leaveSyncPlayGroup(auth)
            }
        }
        closeWebSocket()
        _state.update {
            it.copy(
                activeGroup = null,
                isConnectedSocket = false,
                statusMessage = "Left SyncPlay room"
            )
        }
        if (sess != null) {
            runCatching { refreshGroups(sess) }
        }
    }

    suspend fun startItemInRoom(
        session: ServerSession,
        jellyfinItemId: String,
        startPositionMs: Long = 0L
    ) {
        if (_state.value.activeGroup == null) return
        ensureWebSocketConnected(session)
        runCatching {
            val service = JellyfinClient.createService(session.serverUrl)
            val auth = JellyfinClient.authHeader(session.deviceId, session.accessToken)
            lastQueueItemEmitted = jellyfinItemId
            service.setSyncPlayQueue(
                auth,
                SyncPlayPlayRequest(
                    playingQueue = listOf(jellyfinItemId),
                    playingItemPosition = 0,
                    startPositionTicks = msToTicks(startPositionMs)
                )
            )
            refreshGroups(session)
        }
    }

    fun sendPause(session: ServerSession?) {
        val sess = session ?: return
        if (_state.value.activeGroup == null || shouldSuppressOutgoingCommand()) return
        scope.launch {
            runCatching {
                JellyfinClient.createService(sess.serverUrl)
                    .pauseSyncPlay(JellyfinClient.authHeader(sess.deviceId, sess.accessToken))
            }
        }
    }

    fun sendUnpause(session: ServerSession?) {
        val sess = session ?: return
        if (_state.value.activeGroup == null || shouldSuppressOutgoingCommand()) return
        scope.launch {
            runCatching {
                JellyfinClient.createService(sess.serverUrl)
                    .unpauseSyncPlay(JellyfinClient.authHeader(sess.deviceId, sess.accessToken))
            }
        }
    }

    fun sendSeek(session: ServerSession?, positionMs: Long) {
        val sess = session ?: return
        if (_state.value.activeGroup == null || shouldSuppressOutgoingCommand()) return
        scope.launch {
            runCatching {
                JellyfinClient.createService(sess.serverUrl)
                    .seekSyncPlay(
                        JellyfinClient.authHeader(sess.deviceId, sess.accessToken),
                        SyncPlaySeekRequest(msToTicks(positionMs))
                    )
            }
        }
    }

    fun reportBufferingState(
        session: ServerSession?,
        isBuffering: Boolean,
        positionMs: Long,
        isPlaying: Boolean,
        playlistItemId: String
    ) {
        val sess = session ?: return
        if (_state.value.activeGroup == null) return
        scope.launch {
            runCatching {
                val service = JellyfinClient.createService(sess.serverUrl)
                val auth = JellyfinClient.authHeader(sess.deviceId, sess.accessToken)
                val whenIso = Instant.now().toString()
                if (isBuffering) {
                    service.reportSyncPlayBuffering(
                        auth,
                        SyncPlayBufferingRequest(whenIso, msToTicks(positionMs), isPlaying, playlistItemId)
                    )
                } else {
                    service.reportSyncPlayReady(
                        auth,
                        SyncPlayReadyRequest(whenIso, msToTicks(positionMs), isPlaying, playlistItemId)
                    )
                }
            }
        }
    }

    fun clearMessage() {
        _state.update { it.copy(statusMessage = null, error = null) }
    }

    private fun ensureWebSocketConnected(session: ServerSession) {
        if (webSocket != null && activeSession?.profileKey == session.profileKey && _state.value.isConnectedSocket) {
            return
        }
        closeWebSocket()
        activeSession = session

        val req = Request.Builder()
            .url(buildWebSocketUrl(session))
            .build()

        webSocket = JellyfinClient.sharedOkHttpClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _state.update { it.copy(isConnectedSocket = true) }
                startKeepAliveLoop(session, webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleSocketMessage(session, webSocket, text)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _state.update { it.copy(isConnectedSocket = false) }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _state.update { it.copy(isConnectedSocket = false) }
            }
        })
    }

    private fun closeWebSocket() {
        keepAliveJob?.cancel()
        keepAliveJob = null
        runCatching { webSocket?.close(1000, "SyncPlay closed") }
        webSocket = null
    }

    private fun startKeepAliveLoop(session: ServerSession, socket: WebSocket) {
        keepAliveJob?.cancel()
        keepAliveJob = scope.launch {
            while (isActive && webSocket === socket) {
                delay(20_000L)
                runCatching {
                    socket.send("""{"MessageType":"KeepAlive"}""")
                    val t0 = System.currentTimeMillis()
                    JellyfinClient.createService(session.serverUrl).pingSyncPlay(
                        JellyfinClient.authHeader(session.deviceId, session.accessToken),
                        SyncPlayPingRequest(_state.value.lastPingMs)
                    )
                    val rtt = (System.currentTimeMillis() - t0).coerceIn(1L, 5000L)
                    _state.update { it.copy(lastPingMs = rtt) }
                }
            }
        }
    }

    private fun handleSocketMessage(session: ServerSession, socket: WebSocket, raw: String) {
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val msgType = json.optString("MessageType", "")
        val data = json.optJSONObject("Data")

        when {
            msgType.equals("ForceKeepAlive", ignoreCase = true) ||
                msgType.equals("KeepAlive", ignoreCase = true) -> {
                runCatching { socket.send("""{"MessageType":"KeepAlive"}""") }
            }

            msgType.equals("SyncPlayCommand", ignoreCase = true) && data != null -> {
                val command = data.optString("Command", "")
                val posTicks = data.optLong("PositionTicks", 0L)
                val whenStr = data.optString("When", "")
                val whenMs = runCatching { Instant.parse(whenStr).toEpochMilli() }.getOrDefault(0L)
                val playlistItemId = data.optString("PlaylistItemId", "").takeIf { it.isNotBlank() }
                if (command.isNotBlank()) {
                    _remoteEvents.tryEmit(
                        SyncPlayRemoteEvent.PlaybackCommand(
                            command = command,
                            positionMs = ticksToMs(posTicks),
                            whenEpochMs = whenMs,
                            playlistItemId = playlistItemId
                        )
                    )
                }
            }

            msgType.equals("SyncPlayGroupUpdate", ignoreCase = true) && data != null -> {
                val updateType = data.optString("Type", "")
                scope.launch {
                    refreshGroups(session)
                    if (updateType.equals("PlayQueue", ignoreCase = true) ||
                        updateType.equals("GroupJoined", ignoreCase = true)
                    ) {
                        val active = _state.value.activeGroup
                        val itemId = active?.playingItemId?.takeIf { it.isNotBlank() }
                        if (itemId != null && itemId != lastQueueItemEmitted) {
                            lastQueueItemEmitted = itemId
                            _remoteEvents.tryEmit(
                                SyncPlayRemoteEvent.QueueItemChanged(
                                    itemId = itemId,
                                    startPositionMs = ticksToMs(active.positionTicks)
                                )
                            )
                        }
                    } else if (updateType.equals("GroupLeft", ignoreCase = true) ||
                        updateType.equals("NotInGroup", ignoreCase = true)
                    ) {
                        _state.update { it.copy(activeGroup = null) }
                    }
                }
            }
        }
    }
}
