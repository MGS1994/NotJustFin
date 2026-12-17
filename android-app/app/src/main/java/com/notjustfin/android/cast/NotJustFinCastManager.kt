package com.notjustfin.android.cast

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.HlsSegmentFormat
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.MediaTrack
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.images.WebImage
import com.notjustfin.android.data.JellyfinClient
import com.notjustfin.android.data.MediaOrigin
import com.notjustfin.android.data.ServerSession
import com.notjustfin.android.data.UnifiedMediaItem
import com.notjustfin.android.smb.SmbClientManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

enum class CastConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED
}

data class CastDeviceItem(
    val routeId: String,
    val name: String,
    val description: String,
    val isSelected: Boolean,
    val isConnecting: Boolean
)

data class CastUiState(
    val isCastAvailable: Boolean = false,
    val devices: List<CastDeviceItem> = emptyList(),
    val connectionState: CastConnectionState = CastConnectionState.DISCONNECTED,
    val connectedDeviceName: String? = null,
    val activeItem: UnifiedMediaItem? = null,
    val isLoadingMedia: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 0.7f,
    val isMuted: Boolean = false,
    val subtitlesAvailable: Boolean = false,
    val subtitlesEnabled: Boolean = false,
    val castError: String? = null
)

/**
 * Central Google Cast coordinator supporting universal casting across Jellyfin (direct/HLS transcode),
 * SMB shares (via local Wi-Fi HTTP Range + CORS relay), and Offline downloads.
 * Safely degrades to `isCastAvailable = false` on Android TV and non-GMS devices.
 */
object NotJustFinCastManager {

    private data class PendingCastRequest(
        val item: UnifiedMediaItem,
        val jellyfinSession: ServerSession?,
        val startPositionMs: Long
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val castExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "NotJustFin-CastInit").apply { isDaemon = true }
    }

    private val _state = MutableStateFlow(CastUiState())
    val state: StateFlow<CastUiState> = _state.asStateFlow()

    @Volatile
    private var initialized = false
    @Volatile
    private var appContext: Context? = null
    @Volatile
    private var castContext: CastContext? = null
    @Volatile
    private var mediaRouter: MediaRouter? = null
    @Volatile
    private var routeSelector: MediaRouteSelector? = null
    @Volatile
    private var activeSession: CastSession? = null
    @Volatile
    private var attachedRemoteClient: RemoteMediaClient? = null
    @Volatile
    private var pendingCastRequest: PendingCastRequest? = null
    @Volatile
    private var progressSyncCallback: ((UnifiedMediaItem, Long, Long) -> Unit)? = null
    @Volatile
    private var lastProgressSyncMs: Long = 0L
    @Volatile
    private var firstSubtitleTrackId: Long? = null

    private val routeCallback = object : MediaRouter.Callback() {
        override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshRoutes()
        override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshRoutes()
        override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshRoutes()
        override fun onRouteSelected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) = refreshRoutes()
        override fun onRouteUnselected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) = refreshRoutes()
    }

    private val progressListener = RemoteMediaClient.ProgressListener { progressMs, durationMs ->
        val safePos = progressMs.coerceAtLeast(0L)
        val safeDur = durationMs.coerceAtLeast(0L)
        _state.update {
            it.copy(
                positionMs = safePos,
                durationMs = if (safeDur > 0L) safeDur else it.durationMs
            )
        }
        val activeItem = _state.value.activeItem
        val now = System.currentTimeMillis()
        if (activeItem != null && safePos > 2_000L && now - lastProgressSyncMs >= 15_000L) {
            lastProgressSyncMs = now
            val dur = if (safeDur > 0L) safeDur else activeItem.runtimeSeconds * 1000L
            progressSyncCallback?.invoke(activeItem, safePos, dur)
        }
    }

    private val remoteClientCallback = object : RemoteMediaClient.Callback() {
        override fun onStatusUpdated() {
            syncRemoteMediaStatus()
        }

        override fun onMetadataUpdated() {
            syncRemoteMediaStatus()
        }

        override fun onMediaError(error: com.google.android.gms.cast.MediaError) {
            val activeItem = _state.value.activeItem
            val hint = if (activeItem?.origin == MediaOrigin.SMB || activeItem?.origin == MediaOrigin.OFFLINE) {
                "Your Chromecast couldn't decode this video format directly. Tap 'Resume on Phone' to play it with NotJustFin's Built-in MPV engine."
            } else {
                "Chromecast playback error (${error.reason ?: "unsupported format"})."
            }
            _state.update {
                it.copy(
                    isLoadingMedia = false,
                    isBuffering = false,
                    isPlaying = false,
                    castError = hint
                )
            }
        }
    }

    private val sessionManagerListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarting(session: CastSession) {
            _state.update {
                it.copy(
                    connectionState = CastConnectionState.CONNECTING,
                    connectedDeviceName = session.castDevice?.friendlyName ?: it.connectedDeviceName,
                    castError = null
                )
            }
        }

        override fun onSessionStarted(session: CastSession, sessionId: String) {
            attachSession(session)
        }

        override fun onSessionStartFailed(session: CastSession, error: Int) {
            detachSession()
            _state.update {
                it.copy(
                    connectionState = CastConnectionState.DISCONNECTED,
                    connectedDeviceName = null,
                    isLoadingMedia = false,
                    castError = "Could not connect to Chromecast (code $error). Check that both devices are on the same Wi-Fi."
                )
            }
        }

        override fun onSessionEnding(session: CastSession) {
            flushCurrentProgress()
        }

        override fun onSessionEnded(session: CastSession, error: Int) {
            flushCurrentProgress()
            detachSession()
            appContext?.let { CastLanMediaService.stop(it) }
            _state.update {
                it.copy(
                    connectionState = CastConnectionState.DISCONNECTED,
                    connectedDeviceName = null,
                    activeItem = null,
                    isLoadingMedia = false,
                    isPlaying = false,
                    isBuffering = false,
                    positionMs = 0L,
                    durationMs = 0L,
                    subtitlesAvailable = false,
                    subtitlesEnabled = false
                )
            }
        }

        override fun onSessionResuming(session: CastSession, sessionId: String) {
            _state.update {
                it.copy(
                    connectionState = CastConnectionState.CONNECTING,
                    connectedDeviceName = session.castDevice?.friendlyName
                )
            }
        }

        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) {
            attachSession(session)
        }

        override fun onSessionResumeFailed(session: CastSession, error: Int) {
            detachSession()
        }

        override fun onSessionSuspended(session: CastSession, reason: Int) {
            _state.update { it.copy(connectionState = CastConnectionState.CONNECTING) }
        }
    }

    fun initialize(
        context: Context,
        isTv: Boolean,
        onProgressSync: ((UnifiedMediaItem, Long, Long) -> Unit)? = null
    ) {
        if (onProgressSync != null) {
            progressSyncCallback = onProgressSync
        }
        if (isTv) {
            _state.update { it.copy(isCastAvailable = false) }
            return
        }
        val appCtx = context.applicationContext
        appContext = appCtx
        if (initialized) return
        initialized = true

        // Check Google Play Services availability before touching CastContext
        val gmsStatus = runCatching {
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(appCtx)
        }.getOrDefault(ConnectionResult.SERVICE_MISSING)
        if (gmsStatus != ConnectionResult.SUCCESS) {
            _state.update { it.copy(isCastAvailable = false) }
            return
        }

        runCatching {
            CastContext.getSharedInstance(appCtx, castExecutor)
                .addOnSuccessListener { ctx ->
                    mainHandler.post {
                        castContext = ctx
                        routeSelector = ctx.mergedSelector
                        mediaRouter = MediaRouter.getInstance(appCtx)
                        ctx.sessionManager.addSessionManagerListener(
                            sessionManagerListener,
                            CastSession::class.java
                        )
                        routeSelector?.let { sel ->
                            mediaRouter?.addCallback(
                                sel,
                                routeCallback,
                                MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY
                            )
                        }
                        _state.update { it.copy(isCastAvailable = true) }
                        ctx.sessionManager.currentCastSession?.let { existing ->
                            if (existing.isConnected) attachSession(existing)
                        }
                        refreshRoutes()
                    }
                }
                .addOnFailureListener {
                    _state.update { it.copy(isCastAvailable = false) }
                }
        }.onFailure {
            _state.update { it.copy(isCastAvailable = false) }
        }
    }

    fun startActiveDiscovery() {
        mainHandler.post {
            val router = mediaRouter ?: return@post
            val selector = routeSelector ?: return@post
            runCatching {
                router.removeCallback(routeCallback)
                router.addCallback(
                    selector,
                    routeCallback,
                    MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN or MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY
                )
            }
            refreshRoutes()
        }
    }

    fun stopActiveDiscovery() {
        mainHandler.post {
            val router = mediaRouter ?: return@post
            val selector = routeSelector ?: return@post
            runCatching {
                router.removeCallback(routeCallback)
                router.addCallback(
                    selector,
                    routeCallback,
                    MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY
                )
            }
        }
    }

    fun queuePendingItem(
        item: UnifiedMediaItem,
        jellyfinSession: ServerSession?,
        startPositionMs: Long = 0L
    ) {
        pendingCastRequest = PendingCastRequest(
            item = item,
            jellyfinSession = jellyfinSession,
            startPositionMs = startPositionMs.coerceAtLeast(0L)
        )
    }

    fun selectDevice(routeId: String) {
        mainHandler.post {
            val router = mediaRouter ?: return@post
            val targetRoute = router.routes.firstOrNull { it.id == routeId } ?: return@post
            _state.update {
                it.copy(
                    connectionState = CastConnectionState.CONNECTING,
                    connectedDeviceName = targetRoute.name,
                    castError = null
                )
            }
            runCatching { router.selectRoute(targetRoute) }
        }
    }

    fun disconnect(stopCasting: Boolean = true) {
        mainHandler.post {
            flushCurrentProgress()
            pendingCastRequest = null
            runCatching {
                castContext?.sessionManager?.endCurrentSession(stopCasting)
            }
            appContext?.let { CastLanMediaService.stop(it) }
        }
    }

    fun clearError() {
        _state.update { it.copy(castError = null) }
    }

    fun castMediaItem(
        context: Context,
        item: UnifiedMediaItem,
        jellyfinSession: ServerSession?,
        startPositionMs: Long = item.playbackPositionSeconds * 1000L
    ) {
        val session = activeSession
        if (session == null || !session.isConnected) {
            queuePendingItem(item, jellyfinSession, startPositionMs)
            return
        }

        val appCtx = context.applicationContext
        appContext = appCtx
        val deviceName = session.castDevice?.friendlyName ?: "Chromecast"
        val resumePos = startPositionMs.coerceAtLeast(0L)

        _state.update {
            it.copy(
                activeItem = item,
                isLoadingMedia = true,
                isBuffering = true,
                positionMs = resumePos,
                durationMs = item.runtimeSeconds * 1000L,
                castError = null
            )
        }

        scope.launch {
            try {
                val built = buildCastMediaInfo(appCtx, item, jellyfinSession, deviceName)
                withContext(Dispatchers.Main) {
                    val liveSession = activeSession
                    val client = liveSession?.remoteMediaClient
                    if (liveSession == null || !liveSession.isConnected || client == null) {
                        _state.update {
                            it.copy(
                                isLoadingMedia = false,
                                isBuffering = false,
                                castError = "Chromecast disconnected before playback started."
                            )
                        }
                        return@withContext
                    }

                    firstSubtitleTrackId = built.firstSubtitleTrackId
                    val requestBuilder = MediaLoadRequestData.Builder()
                        .setMediaInfo(built.mediaInfo)
                        .setAutoplay(true)
                        .setCurrentTime(resumePos)
                    if (built.firstSubtitleTrackId != null) {
                        requestBuilder.setActiveTrackIds(longArrayOf(built.firstSubtitleTrackId))
                    }

                    client.load(requestBuilder.build()).setResultCallback { result ->
                        if (!result.status.isSuccess) {
                            val errHint = if (item.origin == MediaOrigin.SMB || item.origin == MediaOrigin.OFFLINE) {
                                "Chromecast could not load this local video (${result.status.statusMessage ?: "codec unsupported"}). Try 'Resume on Phone' with Built-in MPV."
                            } else {
                                "Failed to start casting (${result.status.statusMessage ?: "code ${result.status.statusCode}"})."
                            }
                            _state.update {
                                it.copy(
                                    isLoadingMedia = false,
                                    isBuffering = false,
                                    castError = errHint
                                )
                            }
                        } else {
                            _state.update {
                                it.copy(
                                    isLoadingMedia = false,
                                    subtitlesAvailable = built.firstSubtitleTrackId != null,
                                    subtitlesEnabled = built.firstSubtitleTrackId != null,
                                    castError = null
                                )
                            }
                        }
                    }
                }
            } catch (err: Throwable) {
                withContext(Dispatchers.Main) {
                    _state.update {
                        it.copy(
                            isLoadingMedia = false,
                            isBuffering = false,
                            castError = err.message ?: "Could not prepare video for Chromecast."
                        )
                    }
                }
            }
        }
    }

    fun togglePlayPause() {
        mainHandler.post {
            val client = activeSession?.remoteMediaClient ?: return@post
            runCatching {
                if (client.isPlaying) client.pause() else client.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        mainHandler.post {
            val client = activeSession?.remoteMediaClient ?: return@post
            val clamped = positionMs.coerceAtLeast(0L)
            _state.update { it.copy(positionMs = clamped) }
            runCatching {
                client.seek(
                    com.google.android.gms.cast.MediaSeekOptions.Builder()
                        .setPosition(clamped)
                        .build()
                )
            }
        }
    }

    fun seekRelative(deltaMs: Long) {
        val current = _state.value.positionMs
        val dur = _state.value.durationMs
        val target = (current + deltaMs).coerceIn(0L, if (dur > 0L) dur else Long.MAX_VALUE)
        seekTo(target)
    }

    fun setVolume(volume: Float) {
        mainHandler.post {
            val session = activeSession ?: return@post
            val clamped = volume.coerceIn(0f, 1f)
            _state.update { it.copy(volume = clamped, isMuted = clamped <= 0.001f) }
            runCatching { session.setVolume(clamped.toDouble()) }
        }
    }

    fun toggleMute() {
        mainHandler.post {
            val session = activeSession ?: return@post
            val nextMute = !session.isMute
            _state.update { it.copy(isMuted = nextMute) }
            runCatching { session.setMute(nextMute) }
        }
    }

    fun toggleSubtitles() {
        mainHandler.post {
            val client = activeSession?.remoteMediaClient ?: return@post
            val trackId = firstSubtitleTrackId ?: return@post
            val nextEnabled = !_state.value.subtitlesEnabled
            _state.update { it.copy(subtitlesEnabled = nextEnabled) }
            runCatching {
                client.setActiveMediaTracks(if (nextEnabled) longArrayOf(trackId) else longArrayOf())
            }
        }
    }

    fun currentPositionMs(): Long {
        val live = runCatching { activeSession?.remoteMediaClient?.approximateStreamPosition }.getOrNull()
        return if (live != null && live > 0L) live else _state.value.positionMs
    }

    private fun attachSession(session: CastSession) {
        detachRemoteClient()
        activeSession = session
        val client = session.remoteMediaClient
        if (client != null) {
            attachedRemoteClient = client
            client.registerCallback(remoteClientCallback)
            client.addProgressListener(progressListener, 1000L)
        }
        val devName = session.castDevice?.friendlyName ?: "Chromecast"
        val vol = runCatching { session.volume.toFloat().coerceIn(0f, 1f) }.getOrDefault(0.7f)
        val muted = runCatching { session.isMute }.getOrDefault(false)

        _state.update {
            it.copy(
                connectionState = CastConnectionState.CONNECTED,
                connectedDeviceName = devName,
                volume = vol,
                isMuted = muted,
                castError = null
            )
        }
        refreshRoutes()
        syncRemoteMediaStatus()

        val pending = pendingCastRequest
        val ctx = appContext
        if (pending != null && ctx != null) {
            pendingCastRequest = null
            castMediaItem(ctx, pending.item, pending.jellyfinSession, pending.startPositionMs)
        }
    }

    private fun detachSession() {
        detachRemoteClient()
        activeSession = null
        refreshRoutes()
    }

    private fun detachRemoteClient() {
        val old = attachedRemoteClient ?: return
        runCatching { old.unregisterCallback(remoteClientCallback) }
        runCatching { old.removeProgressListener(progressListener) }
        attachedRemoteClient = null
    }

    private fun flushCurrentProgress() {
        val item = _state.value.activeItem ?: return
        val pos = currentPositionMs()
        val dur = _state.value.durationMs.coerceAtLeast(item.runtimeSeconds * 1000L)
        if (pos > 2_000L) {
            progressSyncCallback?.invoke(item, pos, dur)
        }
    }

    private fun syncRemoteMediaStatus() {
        val client = activeSession?.remoteMediaClient ?: return
        val status = client.mediaStatus
        val playerState = status?.playerState ?: MediaStatus.PLAYER_STATE_UNKNOWN
        val isPlaying = playerState == MediaStatus.PLAYER_STATE_PLAYING
        val isBuffering = playerState == MediaStatus.PLAYER_STATE_BUFFERING ||
            playerState == MediaStatus.PLAYER_STATE_LOADING
        val pos = runCatching { client.approximateStreamPosition }.getOrDefault(_state.value.positionMs).coerceAtLeast(0L)
        val dur = status?.mediaInfo?.streamDuration?.takeIf { it > 0L } ?: _state.value.durationMs
        val activeTracks = status?.activeTrackIds?.toList().orEmpty()
        val subEnabled = firstSubtitleTrackId != null && activeTracks.contains(firstSubtitleTrackId)
        val vol = runCatching { activeSession?.volume?.toFloat()?.coerceIn(0f, 1f) }.getOrNull() ?: _state.value.volume
        val muted = runCatching { activeSession?.isMute }.getOrNull() ?: _state.value.isMuted

        _state.update {
            it.copy(
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                isLoadingMedia = if (isPlaying || playerState == MediaStatus.PLAYER_STATE_PAUSED) false else it.isLoadingMedia,
                positionMs = pos,
                durationMs = dur,
                volume = vol,
                isMuted = muted,
                subtitlesEnabled = if (firstSubtitleTrackId != null) subEnabled else it.subtitlesEnabled
            )
        }
    }

    private fun refreshRoutes() {
        val router = mediaRouter ?: return
        val selector = routeSelector ?: return
        val selectedId = router.selectedRoute.id
        val found = router.routes
            .filter { route ->
                !route.isDefault &&
                    route.isEnabled &&
                    route.matchesSelector(selector)
            }
            .map { route ->
                CastDeviceItem(
                    routeId = route.id,
                    name = route.name.ifBlank { "Chromecast" },
                    description = route.description.orEmpty().ifBlank { "Cast device on Wi-Fi" },
                    isSelected = route.id == selectedId && activeSession?.isConnected == true,
                    isConnecting = route.connectionState == MediaRouter.RouteInfo.CONNECTION_STATE_CONNECTING
                )
            }
            .sortedByDescending { it.isSelected }

        _state.update { it.copy(devices = found) }
    }

    private data class BuiltCastMedia(
        val mediaInfo: MediaInfo,
        val firstSubtitleTrackId: Long?
    )

    private suspend fun buildCastMediaInfo(
        context: Context,
        item: UnifiedMediaItem,
        jellyfinSession: ServerSession?,
        deviceName: String
    ): BuiltCastMedia {
        val metadata = MediaMetadata(
            if (item.type == "Episode") MediaMetadata.MEDIA_TYPE_TV_SHOW else MediaMetadata.MEDIA_TYPE_MOVIE
        ).apply {
            val displayTitle = if (!item.seriesName.isNullOrBlank() && item.seasonNumber != null && item.episodeNumber != null) {
                "${item.seriesName} · S${item.seasonNumber}E${item.episodeNumber} — ${item.name}"
            } else {
                item.name
            }
            putString(MediaMetadata.KEY_TITLE, displayTitle)
            if (!item.seriesName.isNullOrBlank()) {
                putString(MediaMetadata.KEY_SERIES_TITLE, item.seriesName)
                putString(MediaMetadata.KEY_SUBTITLE, item.seriesName)
            } else if (item.productionYear != null) {
                putString(MediaMetadata.KEY_SUBTITLE, item.productionYear.toString())
            }
            val artwork = item.posterUrl.ifBlank { item.backdropUrl }
            if (artwork.startsWith("http://", ignoreCase = true) || artwork.startsWith("https://", ignoreCase = true)) {
                addImage(WebImage(Uri.parse(artwork)))
            }
        }

        val tracks = mutableListOf<MediaTrack>()
        var firstSubId: Long? = null

        return when {
            // 1. Offline downloaded file -> LAN Wi-Fi HTTP Range + CORS relay
            item.origin == MediaOrigin.OFFLINE || !item.localFilePath.isNullOrBlank() -> {
                val localPath = item.localFilePath ?: error("Downloaded video path is missing.")
                val videoFile = File(localPath)
                val subFile = item.localSubtitlePath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
                val endpoint = CastLanMediaService.registerLocalFile(
                    context = context,
                    videoFile = videoFile,
                    subtitleFile = subFile,
                    displayTitle = item.name,
                    deviceName = deviceName
                )
                if (endpoint.subtitleVttUrl != null) {
                    firstSubId = 1L
                    tracks += MediaTrack.Builder(1L, MediaTrack.TYPE_TEXT)
                        .setName("Subtitles")
                        .setSubtype(MediaTrack.SUBTYPE_SUBTITLES)
                        .setContentId(endpoint.subtitleVttUrl)
                        .setContentType("text/vtt")
                        .setLanguage("en")
                        .build()
                }
                val info = MediaInfo.Builder(endpoint.mediaUrl)
                    .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                    .setContentType(endpoint.mimeType)
                    .setMetadata(metadata)
                    .setStreamDuration((item.runtimeSeconds * 1000L).coerceAtLeast(0L))
                    .apply { if (tracks.isNotEmpty()) setMediaTracks(tracks) }
                    .build()
                BuiltCastMedia(info, firstSubId)
            }

            // 2. SMB share file -> LAN Wi-Fi HTTP Range + CORS relay (with optional sibling subtitle)
            item.origin == MediaOrigin.SMB && item.smbShare != null && !item.smbRelativePath.isNullOrBlank() -> {
                val share = item.smbShare
                val relPath = item.smbRelativePath
                val subFile = runCatching {
                    SmbClientManager.findAndCacheSiblingSubtitles(context, share, relPath)
                        .firstOrNull { sub ->
                            val ext = sub.localFile.extension.lowercase()
                            ext == "srt" || ext == "vtt"
                        }?.localFile
                }.getOrNull()
                val endpoint = CastLanMediaService.registerSmbFile(
                    context = context,
                    share = share,
                    relativePath = relPath,
                    subtitleFile = subFile,
                    displayTitle = item.name,
                    deviceName = deviceName
                )
                if (endpoint.subtitleVttUrl != null) {
                    firstSubId = 1L
                    tracks += MediaTrack.Builder(1L, MediaTrack.TYPE_TEXT)
                        .setName("Subtitles")
                        .setSubtype(MediaTrack.SUBTYPE_SUBTITLES)
                        .setContentId(endpoint.subtitleVttUrl)
                        .setContentType("text/vtt")
                        .setLanguage("en")
                        .build()
                }
                val info = MediaInfo.Builder(endpoint.mediaUrl)
                    .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                    .setContentType(endpoint.mimeType)
                    .setMetadata(metadata)
                    .setStreamDuration((item.runtimeSeconds * 1000L).coerceAtLeast(0L))
                    .apply { if (tracks.isNotEmpty()) setMediaTracks(tracks) }
                    .build()
                BuiltCastMedia(info, firstSubId)
            }

            // 3. Jellyfin server item -> Direct Play (safe MP4/H.264/AAC) or Jellyfin HLS Transcode/Remux + WebVTT
            else -> {
                val sess = jellyfinSession ?: error("Connect to your Jellyfin server to cast this video.")
                val rawJf = item.jellyfinItem ?: error("Jellyfin item details are unavailable.")
                val jf = if (rawJf.primaryMediaSource == null) {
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

                // Stop any lingering local LAN relay since Jellyfin streams directly from server to Chromecast
                CastLanMediaService.stop(context)

                // Attach external/text WebVTT subtitles from Jellyfin
                val textSubs = jf.subtitleStreams.filter { it.isTextSubtitleStream }
                textSubs.take(6).forEachIndexed { idx, sub ->
                    val trackId = (idx + 1).toLong()
                    val vttUrl = JellyfinClient.subtitleVttUrl(sess, jf, sub.index)
                    tracks += MediaTrack.Builder(trackId, MediaTrack.TYPE_TEXT)
                        .setName(sub.displayTitle ?: sub.language?.uppercase() ?: "Subtitle ${idx + 1}")
                        .setSubtype(MediaTrack.SUBTYPE_SUBTITLES)
                        .setContentId(vttUrl)
                        .setContentType("text/vtt")
                        .setLanguage(sub.language ?: "en")
                        .build()
                    if (firstSubId == null && (sub.isDefault || idx == 0)) {
                        firstSubId = trackId
                    }
                }

                val container = JellyfinClient.normalizeContainerExtension(jf.primaryMediaSource?.container)
                val videoCodec = jf.primaryMediaSource?.mediaStreams
                    ?.firstOrNull { it.type == "Video" }
                    ?.codec?.lowercase().orEmpty()
                val audioCodec = jf.audioStreams.firstOrNull { it.isDefault }?.codec?.lowercase()
                    ?: jf.audioStreams.firstOrNull()?.codec?.lowercase().orEmpty()
                val canDirectPlayCast = container == "mp4" &&
                    (videoCodec == "h264" || videoCodec == "avc") &&
                    (audioCodec == "aac" || audioCodec == "mp3" || audioCodec == "ac3" || audioCodec == "eac3")

                val infoBuilder = if (canDirectPlayCast) {
                    val directUrl = JellyfinClient.directStreamUrl(sess, jf)
                    MediaInfo.Builder(directUrl)
                        .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                        .setContentType("video/mp4")
                } else {
                    val hls = JellyfinClient.requestHlsPlayback(
                        session = sess,
                        item = jf,
                        maxBitrate = 20_000_000
                    )
                    MediaInfo.Builder(hls.url)
                        .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                        .setContentType("application/x-mpegURL")
                        .setHlsSegmentFormat(HlsSegmentFormat.TS)
                }

                val info = infoBuilder
                    .setMetadata(metadata)
                    .setStreamDuration((item.runtimeSeconds * 1000L).coerceAtLeast(0L))
                    .apply { if (tracks.isNotEmpty()) setMediaTracks(tracks) }
                    .build()

                BuiltCastMedia(info, firstSubId)
            }
        }
    }
}
