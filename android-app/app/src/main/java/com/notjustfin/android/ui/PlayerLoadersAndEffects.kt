package com.notjustfin.android.ui

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import com.notjustfin.android.MainActivity
import com.notjustfin.android.data.AbLoopController
import com.notjustfin.android.data.JellyfinClient
import com.notjustfin.android.data.OfflineDownloadManager
import com.notjustfin.android.data.PlaybackPreferences
import com.notjustfin.android.data.PlaybackProgressPayload
import com.notjustfin.android.data.ScrobbleManager
import com.notjustfin.android.data.ServerSession
import com.notjustfin.android.data.SessionManager
import com.notjustfin.android.data.SleepFadeCalculator
import com.notjustfin.android.data.SyncPlayManager
import com.notjustfin.android.data.SyncPlayRemoteEvent
import com.notjustfin.android.data.SyncPlayUiState
import com.notjustfin.android.data.UnifiedMediaItem
import com.notjustfin.android.notifications.PlaybackNotificationController
import com.notjustfin.android.player.CinemaFormatBadge
import com.notjustfin.android.player.DisplayDynamicRangeCaps
import com.notjustfin.android.player.HdmiAudioCapabilitiesHelper
import com.notjustfin.android.player.HdmiAudioCapabilitySummary
import com.notjustfin.android.player.LanguageCatalog
import com.notjustfin.android.player.MpvPlayerController
import com.notjustfin.android.player.OffsetSubtitleParserFactory
import com.notjustfin.android.player.PlaybackPersistenceCoordinator
import com.notjustfin.android.player.ScrubPreviewProvider
import com.notjustfin.android.player.SkipSegment
import com.notjustfin.android.player.SkipSegmentType
import com.notjustfin.android.player.SmbProxyForegroundService
import com.notjustfin.android.player.TvFrameRateMatcher
import com.notjustfin.android.smb.SmbCatalogDatabase
import com.notjustfin.android.smb.SmbClientManager
import com.notjustfin.android.smb.SmbDataSourceFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun PlayerMpvLoaderEffect(
    context: Context,
    isUsingMpv: Boolean,
    initialItem: UnifiedMediaItem,
    jellyfinSession: ServerSession?,
    isExternal: Boolean,
    isOffline: Boolean,
    isSmb: Boolean,
    effectiveProfile: StreamProfile,
    hlsAudioKey: Int?,
    initialStartPosMs: Long,
    effectivePlaybackPreferences: PlaybackPreferences,
    sessionState: PlayerSessionState,
    itemState: PlayerItemState
) {
    LaunchedEffect(
        itemState.mpvController,
        isUsingMpv,
        initialItem.id,
        effectiveProfile,
        hlsAudioKey,
        itemState.disableSmbExternalSubs,
        itemState.retryCounter
    ) {
        val ctrl = itemState.mpvController
        if (!isUsingMpv || ctrl == null) return@LaunchedEffect

        val isEpisodeSwitch = sessionState.lastLoadedItemId != initialItem.id
        sessionState.lastLoadedItemId = initialItem.id
        itemState.playerError = null
        itemState.playerErrorDetail = null
        sessionState.isBuffering = true
        itemState.isPlaybackEnded = false

        val resumeTarget = if (isEpisodeSwitch) {
            initialStartPosMs
        } else {
            maxOf(
                ctrl.currentPositionMs().coerceAtLeast(0L),
                itemState.latestPositionRef.get().coerceAtLeast(0L),
                itemState.positionMs.coerceAtLeast(0L)
            )
        }

        when {
            isExternal -> {
                val extUri = initialItem.externalUri.orEmpty()
                var mpvUrl = extUri
                if (extUri.startsWith("content://", ignoreCase = true)) {
                    val fd = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openFileDescriptor(Uri.parse(extUri), "r")?.detachFd()
                        }.getOrNull()
                    }
                    if (fd != null && fd >= 0) {
                        mpvUrl = "fdclose://$fd"
                    } else {
                        sessionState.isBuffering = false
                        itemState.playerError = "Could not read local video file descriptor for Built-in MPV."
                        return@LaunchedEffect
                    }
                }
                val extSubs = buildList {
                    itemState.pickedLocalSub?.takeIf { File(it.localPath).exists() }?.let { picked ->
                        add(picked.localPath to picked.displayName)
                    }
                }
                ctrl.loadMedia(
                    url = mpvUrl,
                    startPositionMs = resumeTarget,
                    externalSubtitles = extSubs,
                    preferences = effectivePlaybackPreferences,
                    speed = sessionState.playbackSpeed,
                    resizeModeIndex = sessionState.resizeModeIndex,
                    subtitleDelayMs = itemState.subtitleOffsetMs,
                    audioDelayMs = itemState.audioOffsetMs
                )
            }

            isOffline -> {
                val localPath = initialItem.localFilePath
                val videoFile = localPath?.let { File(it) }
                if (videoFile == null || !videoFile.exists()) {
                    sessionState.isBuffering = false
                    itemState.playerError = "Downloaded video file could not be found on this device."
                    return@LaunchedEffect
                }
                val extSubs = buildList {
                    val subPath = initialItem.localSubtitlePath
                    if (!subPath.isNullOrBlank() && File(subPath).exists()) {
                        add(subPath to "Downloaded Subtitle")
                    }
                    itemState.pickedLocalSub?.takeIf { File(it.localPath).exists() }?.let { picked ->
                        add(picked.localPath to picked.displayName)
                    }
                }
                ctrl.loadMedia(
                    url = videoFile.absolutePath,
                    startPositionMs = resumeTarget,
                    externalSubtitles = extSubs,
                    preferences = effectivePlaybackPreferences,
                    speed = sessionState.playbackSpeed,
                    resizeModeIndex = sessionState.resizeModeIndex,
                    subtitleDelayMs = itemState.subtitleOffsetMs,
                    audioDelayMs = itemState.audioOffsetMs
                )
            }

            isSmb -> {
                val share = initialItem.smbShare
                val relPath = initialItem.smbRelativePath
                if (share == null || relPath.isNullOrBlank()) {
                    sessionState.isBuffering = false
                    itemState.playerError = "SMB share credentials or file path are missing for this video."
                    return@LaunchedEffect
                }
                val cachedSubs = if (itemState.disableSmbExternalSubs) {
                    emptyList()
                } else {
                    withContext(Dispatchers.IO) {
                        SmbClientManager.findAndCacheSiblingSubtitles(context, share, relPath)
                            .filter { it.localFile.exists() && it.localFile.length() > 0L }
                    }
                }
                itemState.smbExternalSubs = cachedSubs
                val proxyUrl = runCatching {
                    withContext(Dispatchers.IO) {
                        SmbProxyForegroundService.registerInAppStream(share, relPath)
                    }
                }.getOrElse { err ->
                    sessionState.isBuffering = false
                    itemState.playerError = "Could not open SMB stream in Built-in MPV (${err.message ?: "connection error"})."
                    return@LaunchedEffect
                }
                itemState.activeInAppSmbProxyUrlRef.set(proxyUrl)
                val smbSubsForMpv = buildList {
                    cachedSubs.forEach { add(it.localFile.absolutePath to it.label) }
                    itemState.pickedLocalSub?.takeIf { File(it.localPath).exists() }?.let { picked ->
                        add(picked.localPath to picked.displayName)
                    }
                }
                ctrl.loadMedia(
                    url = proxyUrl,
                    startPositionMs = resumeTarget,
                    externalSubtitles = smbSubsForMpv,
                    preferences = effectivePlaybackPreferences,
                    speed = sessionState.playbackSpeed,
                    resizeModeIndex = sessionState.resizeModeIndex,
                    subtitleDelayMs = itemState.subtitleOffsetMs,
                    audioDelayMs = itemState.audioOffsetMs
                )
            }

            else -> {
                val sess = jellyfinSession
                val currentJf = itemState.jfItem ?: initialItem.jellyfinItem
                if (sess == null || currentJf == null) {
                    sessionState.isBuffering = false
                    itemState.playerError = "Jellyfin session unavailable."
                    return@LaunchedEffect
                }

                val resolvedUrl: String
                val resolvedSessionId: String?
                val resolvedSourceId: String
                if (effectiveProfile.isHls) {
                    val negotiated = withContext(Dispatchers.IO) {
                        JellyfinClient.requestHlsPlayback(
                            session = sess,
                            item = currentJf,
                            maxBitrate = effectiveProfile.bitrate,
                            audioStreamIndex = itemState.selectedServerAudioIndex
                        )
                    }
                    resolvedUrl = negotiated.url
                    resolvedSessionId = negotiated.playSessionId
                    resolvedSourceId = negotiated.mediaSourceId
                } else {
                    resolvedSessionId = null
                    resolvedSourceId = currentJf.primaryMediaSource?.id?.takeIf { it.isNotBlank() } ?: currentJf.id
                    val candidates = JellyfinClient.directStreamUrls(sess, currentJf)
                    val chosen = candidates.firstOrNull()
                    if (chosen == null) {
                        sessionState.isBuffering = false
                        itemState.playerError = "No playable Jellyfin stream URL available."
                        return@LaunchedEffect
                    }
                    itemState.activeDirectEndpointLabel = chosen.first
                    resolvedUrl = chosen.second
                }

                itemState.activePlaySessionId = resolvedSessionId
                itemState.activeMediaSourceId = resolvedSourceId
                val extSubs = buildList {
                    val subIdx = itemState.selectedExternalSubIndex
                    if (subIdx != null) {
                        val subTrack = currentJf.subtitleStreams.firstOrNull { it.index == subIdx }
                        val subUrl = JellyfinClient.subtitleVttUrl(sess, currentJf, subIdx)
                        add(subUrl to (subTrack?.displayTitle ?: "Subtitles"))
                    }
                    itemState.pickedLocalSub?.takeIf { File(it.localPath).exists() }?.let { picked ->
                        add(picked.localPath to picked.displayName)
                    }
                }
                ctrl.loadMedia(
                    url = resolvedUrl,
                    headers = JellyfinClient.httpHeaders(sess),
                    startPositionMs = resumeTarget,
                    externalSubtitles = extSubs,
                    preferences = effectivePlaybackPreferences,
                    speed = sessionState.playbackSpeed,
                    resizeModeIndex = sessionState.resizeModeIndex,
                    subtitleDelayMs = itemState.subtitleOffsetMs,
                    audioDelayMs = itemState.audioOffsetMs
                )

                runCatching {
                    val service = JellyfinClient.createService(sess.serverUrl)
                    service.reportPlaybackStart(
                        JellyfinClient.authHeader(sess.deviceId, sess.accessToken),
                        PlaybackProgressPayload(
                            itemId = currentJf.id,
                            mediaSourceId = resolvedSourceId,
                            positionTicks = resumeTarget * 10_000L,
                            isPaused = false,
                            playMethod = if (effectiveProfile.isHls) "Transcode" else "DirectStream",
                            playSessionId = resolvedSessionId
                        )
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun PlayerExoLoaderEffect(
    context: Context,
    exoPlayer: ExoPlayer,
    isUsingMpv: Boolean,
    initialItem: UnifiedMediaItem,
    jellyfinSession: ServerSession?,
    isExternal: Boolean,
    isOffline: Boolean,
    isSmb: Boolean,
    effectiveProfile: StreamProfile,
    hlsAudioKey: Int?,
    initialStartPosMs: Long,
    sessionState: PlayerSessionState,
    itemState: PlayerItemState
) {
    LaunchedEffect(
        exoPlayer,
        isUsingMpv,
        initialItem.id,
        effectiveProfile,
        hlsAudioKey,
        itemState.selectedExternalSubIndex,
        itemState.pickedLocalSub,
        itemState.disableSmbExternalSubs,
        itemState.preferExtensionDecoders,
        itemState.directEndpointStage,
        itemState.retryCounter
    ) {
        if (isUsingMpv) return@LaunchedEffect
        itemState.activeInAppSmbProxyUrlRef.getAndSet(null)?.let { oldProxyUrl ->
            SmbProxyForegroundService.unregisterInAppStream(oldProxyUrl)
        }

        val isEpisodeSwitch = sessionState.lastLoadedItemId != initialItem.id
        sessionState.lastLoadedItemId = initialItem.id
        if (isEpisodeSwitch) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
        }
        exoPlayer.playWhenReady = true
        itemState.playerError = null
        itemState.playerErrorDetail = null
        sessionState.isBuffering = true
        itemState.isPlaybackEnded = false

        val resumeTarget = if (isEpisodeSwitch) {
            initialStartPosMs
        } else {
            maxOf(
                exoPlayer.currentPosition.coerceAtLeast(0L),
                itemState.latestPositionRef.get().coerceAtLeast(0L),
                itemState.positionMs.coerceAtLeast(0L)
            )
        }

        when {
            isExternal -> {
                val extUri = initialItem.externalUri.orEmpty()
                val mediaBuilder = MediaItem.Builder().setUri(Uri.parse(extUri))
                itemState.pickedLocalSub?.let { picked ->
                    val pickedFile = File(picked.localPath)
                    if (pickedFile.exists()) {
                        mediaBuilder.setSubtitleConfigurations(
                            listOf(
                                MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(pickedFile))
                                    .setMimeType(picked.mimeType)
                                    .setLabel(picked.displayName)
                                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                                    .build()
                            )
                        )
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                            .buildUpon()
                            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                            .setIgnoredTextSelectionFlags(0)
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .build()
                    }
                }
                exoPlayer.setMediaItem(mediaBuilder.build())
                exoPlayer.prepare()
                if (resumeTarget > 2000L) exoPlayer.seekTo(resumeTarget)
                exoPlayer.setPlaybackSpeed(sessionState.playbackSpeed)
            }

            isOffline -> {
                val localPath = initialItem.localFilePath
                val videoFile = localPath?.let { File(it) }
                if (videoFile == null || !videoFile.exists()) {
                    sessionState.isBuffering = false
                    itemState.playerError = "Downloaded video file could not be found on this device."
                    return@LaunchedEffect
                }
                val mediaBuilder = MediaItem.Builder().setUri(Uri.fromFile(videoFile))
                val offlineSubConfigs = mutableListOf<MediaItem.SubtitleConfiguration>()
                val localSubPath = initialItem.localSubtitlePath
                if (!localSubPath.isNullOrBlank()) {
                    val subFile = File(localSubPath)
                    if (subFile.exists()) {
                        val mime = when (subFile.extension.lowercase()) {
                            "vtt" -> MimeTypes.TEXT_VTT
                            "ass", "ssa" -> MimeTypes.TEXT_SSA
                            else -> MimeTypes.APPLICATION_SUBRIP
                        }
                        offlineSubConfigs.add(
                            MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(subFile))
                                .setMimeType(mime)
                                .setLabel("Downloaded Subtitle")
                                .setSelectionFlags(if (itemState.pickedLocalSub == null) C.SELECTION_FLAG_DEFAULT else 0)
                                .build()
                        )
                    }
                }
                itemState.pickedLocalSub?.let { picked ->
                    val pickedFile = File(picked.localPath)
                    if (pickedFile.exists()) {
                        offlineSubConfigs.add(
                            MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(pickedFile))
                                .setMimeType(picked.mimeType)
                                .setLabel(picked.displayName)
                                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                                .build()
                        )
                    }
                }
                if (offlineSubConfigs.isNotEmpty()) {
                    mediaBuilder.setSubtitleConfigurations(offlineSubConfigs)
                    if (itemState.pickedLocalSub != null) {
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                            .buildUpon()
                            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                            .setIgnoredTextSelectionFlags(0)
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .build()
                    }
                }
                exoPlayer.setMediaItem(mediaBuilder.build())
                exoPlayer.prepare()
                if (resumeTarget > 2000L) exoPlayer.seekTo(resumeTarget)
                exoPlayer.setPlaybackSpeed(sessionState.playbackSpeed)
            }

            isSmb -> {
                val share = initialItem.smbShare
                val relPath = initialItem.smbRelativePath
                if (share == null || relPath.isNullOrBlank()) {
                    sessionState.isBuffering = false
                    itemState.playerError = "SMB share credentials or file path are missing for this video."
                    return@LaunchedEffect
                }

                val cachedSubs = if (itemState.disableSmbExternalSubs) {
                    emptyList()
                } else {
                    SmbClientManager.findAndCacheSiblingSubtitles(context, share, relPath)
                        .filter { it.localFile.exists() && it.localFile.length() > 0L }
                }
                itemState.smbExternalSubs = cachedSubs

                val virtualUri = buildSmbVirtualUri(share.host, relPath)
                val smbSubtitleParserFactory = OffsetSubtitleParserFactory { sessionState.subtitleOffsetRef.get() }
                val smbExtractorsFactory = DefaultExtractorsFactory()
                    .setConstantBitrateSeekingEnabled(true)
                    .setSubtitleParserFactory(smbSubtitleParserFactory)
                    .experimentalSetTextTrackTranscodingEnabled(true)

                val pickedSubForSmb = itemState.pickedLocalSub?.let { picked ->
                    val pickedFile = File(picked.localPath)
                    if (pickedFile.exists()) {
                        MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(pickedFile))
                            .setMimeType(picked.mimeType)
                            .setLabel(picked.displayName)
                            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                            .build()
                    } else null
                }

                val finalSource: MediaSource = if (cachedSubs.isNotEmpty() || pickedSubForSmb != null) {
                    val subConfigs = buildList {
                        cachedSubs.forEachIndexed { idx, sub ->
                            add(
                                MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(sub.localFile))
                                    .setMimeType(sub.mimeType)
                                    .setLanguage(sub.language)
                                    .setLabel(sub.label)
                                    .setSelectionFlags(if (idx == 0 && pickedSubForSmb == null) C.SELECTION_FLAG_DEFAULT else 0)
                                    .build()
                            )
                        }
                        pickedSubForSmb?.let { add(it) }
                    }
                    val mediaItemWithSubs = MediaItem.Builder()
                        .setUri(virtualUri)
                        .setSubtitleConfigurations(subConfigs)
                        .build()
                    if (pickedSubForSmb != null) {
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                            .buildUpon()
                            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                            .setIgnoredTextSelectionFlags(0)
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .build()
                    }
                    DefaultMediaSourceFactory(
                        DataSource.Factory { SmbAndLocalFileDataSource(share, relPath) },
                        smbExtractorsFactory
                    )
                        .setSubtitleParserFactory(smbSubtitleParserFactory)
                        .experimentalParseSubtitlesDuringExtraction(true)
                        .createMediaSource(mediaItemWithSubs)
                } else {
                    val videoItem = MediaItem.Builder()
                        .setUri(virtualUri)
                        .build()
                    ProgressiveMediaSource.Factory(
                        SmbDataSourceFactory(share, relPath),
                        smbExtractorsFactory
                    ).createMediaSource(videoItem)
                }

                exoPlayer.setMediaSource(finalSource)
                exoPlayer.prepare()
                if (resumeTarget > 2000L) exoPlayer.seekTo(resumeTarget)
                exoPlayer.setPlaybackSpeed(sessionState.playbackSpeed)
            }

            else -> {
                val sess = jellyfinSession
                val currentJf = itemState.jfItem ?: initialItem.jellyfinItem
                if (sess == null || currentJf == null) {
                    sessionState.isBuffering = false
                    itemState.playerError = "Jellyfin session unavailable."
                    return@LaunchedEffect
                }

                val resolvedUrl: String
                val resolvedSessionId: String?
                val resolvedSourceId: String

                if (effectiveProfile.isHls) {
                    val negotiated = withContext(Dispatchers.IO) {
                        JellyfinClient.requestHlsPlayback(
                            session = sess,
                            item = currentJf,
                            maxBitrate = effectiveProfile.bitrate,
                            audioStreamIndex = itemState.selectedServerAudioIndex
                        )
                    }
                    resolvedUrl = negotiated.url
                    resolvedSessionId = negotiated.playSessionId
                    resolvedSourceId = negotiated.mediaSourceId
                } else {
                    resolvedSessionId = null
                    resolvedSourceId = currentJf.primaryMediaSource?.id?.takeIf { it.isNotBlank() } ?: currentJf.id
                    val candidates = JellyfinClient.directStreamUrls(sess, currentJf)
                    val stageIdx = itemState.directEndpointStage.coerceIn(0, (candidates.size - 1).coerceAtLeast(0))
                    val chosen = candidates.getOrNull(stageIdx)
                    if (chosen == null) {
                        sessionState.isBuffering = false
                        itemState.playerError = "No playable Jellyfin stream URL available."
                        return@LaunchedEffect
                    }
                    itemState.activeDirectEndpointLabel = chosen.first
                    resolvedUrl = chosen.second
                }

                itemState.activePlaySessionId = resolvedSessionId
                itemState.activeMediaSourceId = resolvedSourceId

                val mediaBuilder = MediaItem.Builder().setUri(Uri.parse(resolvedUrl))
                if (effectiveProfile.isHls) {
                    mediaBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
                }
                val jfSubConfigs = mutableListOf<MediaItem.SubtitleConfiguration>()
                val subIndex = itemState.selectedExternalSubIndex
                if (subIndex != null) {
                    val subTrack = currentJf.subtitleStreams.firstOrNull { it.index == subIndex }
                    val subUrl = JellyfinClient.subtitleVttUrl(sess, currentJf, subIndex)
                    jfSubConfigs.add(
                        MediaItem.SubtitleConfiguration.Builder(Uri.parse(subUrl))
                            .setMimeType(MimeTypes.TEXT_VTT)
                            .setLanguage(subTrack?.language ?: "en")
                            .setLabel(subTrack?.displayTitle ?: "Subtitles")
                            .setSelectionFlags(if (itemState.pickedLocalSub == null) C.SELECTION_FLAG_DEFAULT else 0)
                            .build()
                    )
                }
                itemState.pickedLocalSub?.let { picked ->
                    val pickedFile = File(picked.localPath)
                    if (pickedFile.exists()) {
                        jfSubConfigs.add(
                            MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(pickedFile))
                                .setMimeType(picked.mimeType)
                                .setLabel(picked.displayName)
                                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                                .build()
                        )
                    }
                }
                if (jfSubConfigs.isNotEmpty()) {
                    mediaBuilder.setSubtitleConfigurations(jfSubConfigs)
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                        .setIgnoredTextSelectionFlags(0)
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .build()
                }

                exoPlayer.setMediaItem(mediaBuilder.build())
                exoPlayer.prepare()
                if (resumeTarget > 2000L) exoPlayer.seekTo(resumeTarget)
                exoPlayer.setPlaybackSpeed(sessionState.playbackSpeed)

                runCatching {
                    val service = JellyfinClient.createService(sess.serverUrl)
                    service.reportPlaybackStart(
                        JellyfinClient.authHeader(sess.deviceId, sess.accessToken),
                        PlaybackProgressPayload(
                            itemId = currentJf.id,
                            mediaSourceId = resolvedSourceId,
                            positionTicks = resumeTarget * 10_000L,
                            isPaused = false,
                            playMethod = if (effectiveProfile.isHls) "Transcode" else "DirectStream",
                            playSessionId = resolvedSessionId
                        )
                    )
                }
            }
        }
    }
}

@Composable
internal fun PlayerSyncPlayEffects(
    isSyncPlayActive: Boolean,
    syncPlayState: SyncPlayUiState,
    jellyfinSession: ServerSession?,
    initialItem: UnifiedMediaItem,
    sessionState: PlayerSessionState,
    itemState: PlayerItemState,
    transport: PlayerTransportCoordinator
) {
    LaunchedEffect(isSyncPlayActive, initialItem.id) {
        if (!isSyncPlayActive) return@LaunchedEffect
        SyncPlayManager.remoteEvents.collect { evt ->
            if (evt is SyncPlayRemoteEvent.PlaybackCommand) {
                SyncPlayManager.markIncomingCommandApplied()
                when {
                    evt.command.equals("Pause", ignoreCase = true) ||
                        evt.command.equals("Stop", ignoreCase = true) -> {
                        transport.pauseActivePlayer(false)
                        if (evt.positionMs > 0L && SyncPlayManager.shouldSeekForDrift(transport.currentActivePositionMs(), evt.positionMs)) {
                            transport.seekActivePlayer(evt.positionMs, false)
                            itemState.positionMs = evt.positionMs
                            itemState.latestPositionRef.set(evt.positionMs)
                        }
                        sessionState.toastLabel = "SyncPlay · Paused"
                    }
                    evt.command.equals("Unpause", ignoreCase = true) ||
                        evt.command.equals("Play", ignoreCase = true) -> {
                        val target = SyncPlayManager.computeDriftCorrectedTargetMs(
                            targetPositionMs = evt.positionMs,
                            whenEpochMs = evt.whenEpochMs,
                            nowEpochMs = System.currentTimeMillis(),
                            isPlaying = true,
                            roundTripMs = syncPlayState.lastPingMs
                        )
                        if (SyncPlayManager.shouldSeekForDrift(transport.currentActivePositionMs(), target)) {
                            transport.seekActivePlayer(target, false)
                            itemState.positionMs = target
                            itemState.latestPositionRef.set(target)
                        }
                        transport.playActivePlayer(false)
                        sessionState.toastLabel = "SyncPlay · Playing"
                    }
                    evt.command.equals("Seek", ignoreCase = true) -> {
                        transport.seekActivePlayer(evt.positionMs, false)
                        itemState.positionMs = evt.positionMs
                        itemState.latestPositionRef.set(evt.positionMs)
                        sessionState.toastLabel = "SyncPlay · Seeked"
                    }
                }
            }
        }
    }

    LaunchedEffect(isSyncPlayActive, sessionState.isBuffering, initialItem.id) {
        if (!isSyncPlayActive) return@LaunchedEffect
        val playlistId = initialItem.jellyfinItem?.id ?: initialItem.id.removePrefix("jf:")
        SyncPlayManager.reportBufferingState(
            session = jellyfinSession,
            isBuffering = sessionState.isBuffering,
            positionMs = transport.currentActivePositionMs(),
            isPlaying = transport.isActivePlaying(),
            playlistItemId = playlistId
        )
    }
}

@Composable
internal fun PlayerProgressAndScrobbleEffects(
    context: Context,
    exoPlayer: ExoPlayer,
    audioManager: AudioManager,
    maxMusicVol: Int,
    mainActivity: MainActivity?,
    smbDb: SmbCatalogDatabase,
    scrobbleSessionManager: SessionManager,
    isUsingMpv: Boolean,
    isExternal: Boolean,
    isOffline: Boolean,
    isSmb: Boolean,
    isTv: Boolean,
    initialItem: UnifiedMediaItem,
    jellyfinSession: ServerSession?,
    effectiveProfile: StreamProfile,
    latestPlaybackPreferencesProvider: () -> PlaybackPreferences,
    sessionState: PlayerSessionState,
    itemState: PlayerItemState,
    transport: PlayerTransportCoordinator
) {
    LaunchedEffect(exoPlayer, isUsingMpv, initialItem.id) {
        var ticks = 0
        while (true) {
            delay(400)
            val livePos = transport.currentActivePositionMs()
            val liveDur = transport.currentActiveDurationMs()
            val livePlaying = transport.isActivePlaying()
            if (!isUsingMpv) {
                if (!itemState.isScrubbing) {
                    itemState.positionMs = livePos
                }
                if (livePos > 0L) itemState.latestPositionRef.set(livePos)
                val bufPos = exoPlayer.bufferedPosition.coerceAtLeast(0L)
                itemState.bufferedMs = bufPos
                sessionState.liveBufferAheadSec = ((bufPos - livePos).coerceAtLeast(0L)) / 1000f
                sessionState.liveDroppedFrames = runCatching {
                    exoPlayer.videoDecoderCounters?.droppedBufferCount?.toLong()?.coerceAtLeast(0L) ?: 0L
                }.getOrDefault(0L)
                if (liveDur > 0L) {
                    itemState.durationMs = liveDur
                    itemState.latestDurationRef.set(liveDur)
                }
                sessionState.isPlaying = livePlaying
                mainActivity?.isPlayerActiveForPip = livePlaying
            }
            sessionState.volumeFraction = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxMusicVol.toFloat()

            ticks++
            if (!isExternal && ticks >= 25 && livePos > 0L) {
                ticks = 0
                val curDur = liveDur.coerceAtLeast(itemState.durationMs)
                val jfItem = itemState.jfItem
                if (isOffline) {
                    OfflineDownloadManager.updateOfflinePosition(context, initialItem.id, livePos, curDur)
                } else if (isSmb) {
                    launch(Dispatchers.IO) {
                        smbDb.updatePlaybackProgress(initialItem.id, livePos, curDur)
                    }
                } else if (jellyfinSession != null && jfItem != null) {
                    runCatching {
                        val service = JellyfinClient.createService(jellyfinSession.serverUrl)
                        service.reportPlaybackProgress(
                            JellyfinClient.authHeader(jellyfinSession.deviceId, jellyfinSession.accessToken),
                            PlaybackProgressPayload(
                                itemId = jfItem.id,
                                mediaSourceId = itemState.activeMediaSourceId
                                    ?: jfItem.primaryMediaSource?.id?.takeIf { it.isNotBlank() }
                                    ?: jfItem.id,
                                positionTicks = livePos * 10_000L,
                                isPaused = !livePlaying,
                                playMethod = if (effectiveProfile.isHls) "Transcode" else "DirectStream",
                                playSessionId = itemState.activePlaySessionId
                            )
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(initialItem.id, sessionState.isPlaying, sessionState.isBuffering) {
        if (isExternal) return@LaunchedEffect
        if (sessionState.isPlaying && !sessionState.isBuffering) {
            if (!itemState.hasSentStartScrobble || !itemState.prevScrobblePlaying) {
                itemState.hasSentStartScrobble = true
                itemState.prevScrobblePlaying = true
                ScrobbleManager.scrobblePlaybackEvent(
                    sessionManager = scrobbleSessionManager,
                    prefs = latestPlaybackPreferencesProvider(),
                    item = initialItem,
                    action = "start",
                    positionMs = transport.currentActivePositionMs(),
                    durationMs = transport.currentActiveDurationMs()
                )
            }
        } else if (!sessionState.isPlaying && itemState.hasSentStartScrobble && itemState.prevScrobblePlaying &&
            !sessionState.exitRequested && !itemState.isPlaybackEnded
        ) {
            itemState.hasSentStartScrobble = true
            itemState.prevScrobblePlaying = false
            ScrobbleManager.scrobblePlaybackEvent(
                sessionManager = scrobbleSessionManager,
                prefs = latestPlaybackPreferencesProvider(),
                item = initialItem,
                action = "pause",
                positionMs = transport.currentActivePositionMs(),
                durationMs = transport.currentActiveDurationMs()
            )
        }
    }

    DisposableEffect(initialItem.id, isTv) {
        if (isTv) {
            onDispose {}
        } else {
            val controller = PlaybackNotificationController(
                context = context,
                isTv = false,
                onTogglePlayPause = { transport.toggleActivePlayPause() },
                onRewind10s = { transport.seekByDelta(-10_000L) },
                onForward30s = { transport.seekByDelta(30_000L) },
                onSeekTo = { pos ->
                    transport.seekActivePlayer(pos)
                    itemState.positionMs = pos
                    itemState.latestPositionRef.set(pos)
                },
                onClosePlayer = { transport.exitPlayerSafely() }
            )
            sessionState.playbackNotifRef.set(controller)
            val title = initialItem.seriesName?.takeIf { it.isNotBlank() } ?: initialItem.name
            val subtitle = if (!initialItem.seriesName.isNullOrBlank()) {
                listOfNotNull(
                    if (initialItem.seasonNumber != null && initialItem.episodeNumber != null) {
                        "S${initialItem.seasonNumber} E${initialItem.episodeNumber}"
                    } else null,
                    initialItem.name
                ).joinToString(" · ")
            } else {
                listOfNotNull(initialItem.productionYear?.toString(), initialItem.origin.label).joinToString(" · ")
            }
            controller.updateMetadata(
                title = title,
                subtitle = subtitle,
                artworkUrl = initialItem.posterUrl.ifBlank { initialItem.backdropUrl },
                durationMs = itemState.durationMs.coerceAtLeast(initialItem.runtimeSeconds * 1000L)
            )
            onDispose {
                sessionState.playbackNotifRef.compareAndSet(controller, null)
                controller.release()
            }
        }
    }

    LaunchedEffect(
        initialItem.id,
        sessionState.isPlaying,
        sessionState.isBuffering,
        itemState.positionMs,
        itemState.durationMs,
        sessionState.playbackSpeed,
        sessionState.exitRequested
    ) {
        if (!isTv && !sessionState.exitRequested) {
            sessionState.playbackNotifRef.get()?.updatePlaybackState(
                isPlaying = sessionState.isPlaying,
                isBuffering = sessionState.isBuffering,
                positionMs = itemState.positionMs,
                durationMs = itemState.durationMs,
                speed = sessionState.playbackSpeed
            )
        }
    }
}

@Composable
internal fun PlayerWindowAndEngineLifecycleEffects(
    context: Context,
    activity: Activity?,
    mainActivity: MainActivity?,
    lifecycleOwner: LifecycleOwner,
    scope: CoroutineScope,
    smbDb: SmbCatalogDatabase,
    exoPlayer: ExoPlayer,
    initialItem: UnifiedMediaItem,
    jellyfinSession: ServerSession?,
    isTv: Boolean,
    isInPipMode: Boolean,
    isExternal: Boolean,
    isOffline: Boolean,
    isSmb: Boolean,
    isUsingMpv: Boolean,
    enableMpvToneMapping: Boolean,
    displaySupportsDv: Boolean,
    displayHdrCaps: DisplayDynamicRangeCaps,
    hdmiAudioSummary: HdmiAudioCapabilitySummary,
    effectiveProfile: StreamProfile,
    effectivePreferredAudioLang: String,
    effectivePreferredSubLang: String,
    effectivePlaybackPreferences: PlaybackPreferences,
    sessionState: PlayerSessionState,
    itemState: PlayerItemState,
    transport: PlayerTransportCoordinator,
    getLatestDirectPlayOnly: () -> Boolean,
    getLatestEffectiveProfile: () -> StreamProfile,
    getLatestAudioPassthroughMode: () -> String,
    getLatestFallbackDvToHevc: () -> Boolean,
    getLatestIsDolbyVisionItem: () -> Boolean,
    getLatestPlaybackPreferences: () -> PlaybackPreferences,
    getLatestJellyfinSession: () -> ServerSession?,
    getLatestIsUsingMpv: () -> Boolean,
    onUpdatePreferences: (PlaybackPreferences) -> Unit
) {
    DisposableEffect(initialItem.id) {
        onDispose {
            sessionState.scrubCommitJob?.cancel()
            sessionState.scrubCommitJob = null
        }
    }

    DisposableEffect(mainActivity) {
        mainActivity?.isPlayerActiveForPip = true
        onDispose { mainActivity?.isPlayerActiveForPip = false }
    }

    LaunchedEffect(isInPipMode) {
        if (isInPipMode) {
            sessionState.showHud = false
            itemState.drawerTab = null
            sessionState.showVolumePill = false
            sessionState.showBrightnessPill = false
        }
    }

    LaunchedEffect(getLatestDirectPlayOnly()) {
        if (getLatestDirectPlayOnly() && itemState.streamProfile.isHls) {
            itemState.directEndpointStage = 0
            itemState.streamProfile = StreamProfile.DIRECT
        }
    }

    var lastAppliedSubOffsetMs by remember(initialItem.id) { mutableLongStateOf(itemState.subtitleOffsetMs) }
    LaunchedEffect(itemState.subtitleOffsetMs) {
        sessionState.subtitleOffsetRef.set(itemState.subtitleOffsetMs)
        if (itemState.subtitleOffsetMs == lastAppliedSubOffsetMs) return@LaunchedEffect
        lastAppliedSubOffsetMs = itemState.subtitleOffsetMs
        if (getLatestIsUsingMpv()) return@LaunchedEffect
        delay(300L)
        if (getLatestIsUsingMpv() || itemState.isScrubbing) return@LaunchedEffect
        val state = exoPlayer.playbackState
        if (state == Player.STATE_READY || state == Player.STATE_BUFFERING) {
            val targetPos = (exoPlayer.currentPosition - 1L).coerceAtLeast(0L)
            exoPlayer.seekTo(targetPos)
        }
    }

    DisposableEffect(activity, sessionState.isLandscape, isInPipMode, isTv, sessionState.exitRequested) {
        val win = activity?.window
        if (activity != null && win != null && !isInPipMode && !sessionState.exitRequested) {
            if (!isTv) {
                activity.requestedOrientation = if (sessionState.isLandscape) {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
            }
            win.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val controller = WindowCompat.getInsetsController(win, win.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {}
    }

    DisposableEffect(isTv) {
        onDispose { restoreNonPlayerWindow(activity, isTv) }
    }

    LaunchedEffect(exoPlayer, initialItem.id, effectivePreferredAudioLang, effectivePreferredSubLang) {
        val prefAudioIso = LanguageCatalog.toIso2(effectivePreferredAudioLang)
        val prefSubIso = LanguageCatalog.toIso2(effectivePreferredSubLang)
        val builder = exoPlayer.trackSelectionParameters.buildUpon()
            .setIgnoredTextSelectionFlags(0)
        if (prefAudioIso != null) builder.setPreferredAudioLanguage(prefAudioIso)
        if (!itemState.appliedSubDisambiguation &&
            itemState.selectedExternalSubIndex == null &&
            itemState.pickedLocalSub == null
        ) {
            if (effectivePreferredSubLang == "off") {
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            } else if (prefSubIso != null) {
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                builder.setPreferredTextLanguage(prefSubIso)
            }
        }
        exoPlayer.trackSelectionParameters = builder.build()
    }

    LaunchedEffect(
        exoPlayer,
        effectivePlaybackPreferences.audioBoostDb,
        effectivePlaybackPreferences.nightModeAudioEnabled,
        sessionState.isPlaying,
        itemState.activeCompressedPassthrough
    ) {
        val effectiveBoostDb = if (itemState.activeCompressedPassthrough) 0 else effectivePlaybackPreferences.audioBoostDb
        val effectiveNightMode = !itemState.activeCompressedPassthrough && effectivePlaybackPreferences.nightModeAudioEnabled
        sessionState.audioBoostController.applyBoost(
            audioSessionId = exoPlayer.audioSessionId,
            boostDb = effectiveBoostDb,
            nightMode = effectiveNightMode
        )
    }

    DisposableEffect(lifecycleOwner, exoPlayer, isInPipMode, isUsingMpv) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !isInPipMode) {
                if (isUsingMpv) {
                    sessionState.latestMpvController.get()?.pause()
                } else {
                    exoPlayer.pause()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(initialItem.id, itemState.jfItem, itemState.activeMediaSourceId, itemState.activePlaySessionId, effectiveProfile) {
        itemState.itemJfRef.set(itemState.jfItem ?: initialItem.jellyfinItem)
        itemState.itemMediaSourceIdRef.set(itemState.activeMediaSourceId)
        itemState.itemPlaySessionIdRef.set(itemState.activePlaySessionId)
        itemState.itemWasTranscodingRef.set(effectiveProfile.isHls)
    }

    val audioPassthroughMode = getLatestAudioPassthroughMode()
    val mpvStereoDownmix = itemState.runtimeForceStereoPcm ||
        HdmiAudioCapabilitiesHelper.shouldUseStereoPcm(audioPassthroughMode, hdmiAudioSummary, itemState.runtimeForceStereoPcm)
    DisposableEffect(isUsingMpv, initialItem.id, enableMpvToneMapping, isTv, mpvStereoDownmix) {
        if (!isUsingMpv) {
            sessionState.latestMpvController.set(null)
            itemState.mpvController = null
            onDispose { }
        } else {
            runCatching {
                exoPlayer.playWhenReady = false
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
            }
            itemState.activeCompressedPassthrough = false
            val controller = MpvPlayerController(
                context = context,
                displayCaps = displayHdrCaps,
                forceToneMapping = enableMpvToneMapping,
                isTv = isTv,
                forceStereoDownmix = mpvStereoDownmix,
                onStateChanged = { itemState.mpvState = it }
            )
            controller.initialize()
            itemState.mpvController = controller
            sessionState.latestMpvController.set(controller)
            onDispose {
                val capPos = controller.currentPositionMs()
                val capDur = controller.currentDurationMs()
                if (capPos > 0L) itemState.latestPositionRef.set(capPos)
                if (capDur > 0L) itemState.latestDurationRef.set(capDur)
                controller.release()
                SmbProxyForegroundService.unregisterInAppStream(itemState.activeInAppSmbProxyUrlRef.getAndSet(null))
                if (sessionState.latestMpvController.get() === controller) sessionState.latestMpvController.set(null)
                if (itemState.mpvController === controller) itemState.mpvController = null
            }
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            val capturedPos = runCatching { exoPlayer.currentPosition }.getOrDefault(0L)
            val capturedDur = runCatching { exoPlayer.duration }.getOrDefault(0L)
            if (capturedPos > 0L) itemState.latestPositionRef.set(capturedPos)
            if (capturedDur > 0L) itemState.latestDurationRef.set(capturedDur)
            sessionState.audioBoostController.release()
            exoPlayer.release()
        }
    }

    DisposableEffect(exoPlayer, initialItem.id) {
        val listener = createExoPlayerListener(
            exoPlayer = exoPlayer,
            context = context,
            activity = activity,
            mainActivity = mainActivity,
            scope = scope,
            smbDb = smbDb,
            initialItem = initialItem,
            jellyfinSession = jellyfinSession,
            isExternal = isExternal,
            isOffline = isOffline,
            isSmb = isSmb,
            isTv = isTv,
            displaySupportsDv = displaySupportsDv,
            displayHdrCaps = displayHdrCaps,
            hdmiAudioSummary = hdmiAudioSummary,
            sessionState = sessionState,
            itemState = itemState,
            transport = transport,
            getLatestDirectPlayOnly = getLatestDirectPlayOnly,
            getLatestEffectiveProfile = getLatestEffectiveProfile,
            getLatestAudioPassthroughMode = getLatestAudioPassthroughMode,
            getLatestFallbackDvToHevc = getLatestFallbackDvToHevc,
            getLatestIsDolbyVisionItem = getLatestIsDolbyVisionItem,
            getLatestPlaybackPreferences = getLatestPlaybackPreferences,
            onUpdatePreferences = onUpdatePreferences
        )
        exoPlayer.addListener(listener)
        onDispose {
            val posSnapshot = runCatching { exoPlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
            if (posSnapshot > 0L) itemState.latestPositionRef.set(posSnapshot)
            val durSnapshot = runCatching { exoPlayer.duration.coerceAtLeast(0L) }.getOrDefault(0L)
            if (durSnapshot > 0L) itemState.latestDurationRef.set(durSnapshot)
            exoPlayer.removeListener(listener)
        }
    }

    DisposableEffect(initialItem.id) {
        onDispose {
            val usingMpvNow = getLatestIsUsingMpv()
            val livePos = if (usingMpvNow) {
                sessionState.latestMpvController.get()?.currentPositionMs() ?: 0L
            } else {
                runCatching { exoPlayer.currentPosition }.getOrDefault(0L)
            }
            val liveDur = if (usingMpvNow) {
                sessionState.latestMpvController.get()?.currentDurationMs() ?: 0L
            } else {
                runCatching { exoPlayer.duration }.getOrDefault(0L)
            }
            val currentJf = itemState.itemJfRef.get()
            PlaybackPersistenceCoordinator.persistExit(
                context = context,
                itemId = initialItem.id,
                isOffline = isOffline,
                isSmb = isSmb,
                isExternal = isExternal,
                isTv = isTv,
                positionMs = maxOf(livePos, itemState.latestPositionRef.get()).coerceAtLeast(0L),
                durationMs = maxOf(liveDur, itemState.latestDurationRef.get()).coerceAtLeast(0L),
                jellyfinSession = getLatestJellyfinSession(),
                jellyfinItemId = currentJf?.id,
                mediaSourceId = itemState.itemMediaSourceIdRef.get()
                    ?: currentJf?.primaryMediaSource?.id?.takeIf { it.isNotBlank() }
                    ?: currentJf?.id,
                playSessionId = itemState.itemPlaySessionIdRef.get(),
                wasTranscoding = itemState.itemWasTranscodingRef.get(),
                scrobbleItem = initialItem,
                playbackPreferences = getLatestPlaybackPreferences()
            )
            SmbProxyForegroundService.unregisterInAppStream(itemState.activeInAppSmbProxyUrlRef.getAndSet(null))
        }
    }
}

@Composable
internal fun PlayerMpvSyncAndTimersEffects(
    context: Context,
    activity: Activity?,
    mainActivity: MainActivity?,
    scope: CoroutineScope,
    smbDb: SmbCatalogDatabase,
    exoPlayer: ExoPlayer,
    initialItem: UnifiedMediaItem,
    isTv: Boolean,
    isExternal: Boolean,
    isOffline: Boolean,
    isSmb: Boolean,
    isUsingMpv: Boolean,
    directPlayOnly: Boolean,
    effectiveProfile: StreamProfile,
    playbackPreferences: PlaybackPreferences,
    effectivePlaybackPreferences: PlaybackPreferences,
    sessionState: PlayerSessionState,
    itemState: PlayerItemState,
    transport: PlayerTransportCoordinator,
    isInPipMode: Boolean = false
) {
    LaunchedEffect(isUsingMpv, itemState.mpvState) {
        if (!isUsingMpv) return@LaunchedEffect
        val mpvState = itemState.mpvState
        sessionState.isBuffering = mpvState.isBuffering
        sessionState.isPlaying = mpvState.isPlaying
        mainActivity?.isPlayerActiveForPip = mpvState.isPlaying
        if (!itemState.isScrubbing && mpvState.positionMs > 0L) itemState.positionMs = mpvState.positionMs
        if (mpvState.positionMs > 0L) itemState.latestPositionRef.set(mpvState.positionMs)
        if (mpvState.bufferedMs > 0L) {
            itemState.bufferedMs = mpvState.bufferedMs
            sessionState.liveBufferAheadSec = ((mpvState.bufferedMs - mpvState.positionMs).coerceAtLeast(0L)) / 1000f
        }
        sessionState.liveDroppedFrames = mpvState.telemetry.droppedFrames
        if (mpvState.durationMs > 0L) {
            itemState.durationMs = mpvState.durationMs
            itemState.latestDurationRef.set(mpvState.durationMs)
        }
        if (mpvState.isEnded && !itemState.isPlaybackEnded) {
            if (sessionState.sleepOption.endOfVideo) {
                itemState.sleepEndedPlayback = true
                itemState.mpvController?.pause()
                sessionState.sleepOption = SleepTimerOption.OFF
            }
            itemState.isPlaybackEnded = true
            if (isTv) PlaybackPersistenceCoordinator.removeWatchNextAsync(context, initialItem.id)
        }
        if (!mpvState.errorMessage.isNullOrBlank()) {
            if (!isExternal && !isOffline && !isSmb &&
                !directPlayOnly && !effectiveProfile.isHls && !itemState.mpvHlsRecoveryTried
            ) {
                itemState.mpvHlsRecoveryTried = true
                itemState.mpvFallbackTriggered = false
                itemState.mpvFallbackReason = ""
                itemState.streamProfile = StreamProfile.HLS_1080
                itemState.playerError = null
                itemState.playerErrorDetail = null
                sessionState.toastLabel = "Direct play unsupported on TV — switching to Jellyfin HLS"
            } else {
                itemState.playerError = mpvState.errorMessage
                itemState.playerErrorDetail = mpvState.errorDetail?.takeIf { it.isNotBlank() } ?: "Engine: Built-in MPV"
            }
        }
        val mt = mpvState.telemetry
        if (mt.width > 0 && mt.height > 0) {
            sessionState.videoWidth = mt.width
            sessionState.videoHeight = mt.height
            mainActivity?.activeVideoWidth = mt.width
            mainActivity?.activeVideoHeight = mt.height
        }
        if (isTv && playbackPreferences.tvAutoFrameRate && itemState.matchedDisplayHz == null && mt.frameRate > 15f) {
            val appliedHz = TvFrameRateMatcher.matchFrameRate(activity, mt.frameRate)
            if (appliedHz != null) {
                itemState.matchedDisplayHz = appliedHz
                sessionState.toastLabel = String.format("Display matched: %.2f Hz", appliedHz)
            }
        }
        val finalRes = if (mt.width > 0 && mt.height > 0) resolutionLabelFor(mt.width, mt.height) else initialItem.resolutionLabel.orEmpty()
        val finalHdr = mt.hdrTag.ifBlank { initialItem.hdrLabel.orEmpty() }
        val finalAudio = mt.audioCodec.ifBlank { initialItem.audioLabel.orEmpty() }
        itemState.telemetry = LiveMediaTelemetry(
            resolutionTag = finalRes,
            dimensionsText = if (mt.width > 0 && mt.height > 0) "${mt.width} × ${mt.height}" else "",
            hdrTag = if (mt.isToneMapped && finalHdr.isNotBlank()) "$finalHdr (Tone-Mapped)" else finalHdr,
            videoCodec = mt.videoCodec,
            frameRate = if (mt.frameRate > 0f) String.format("%.2f fps", mt.frameRate) else "",
            videoBitrate = if (mt.videoBitrateBps > 0L) String.format("%.1f Mbps", mt.videoBitrateBps / 1_000_000f) else "",
            audioCodec = finalAudio,
            audioChannels = mt.audioChannels,
            activeSubtitle = mt.activeSubtitleLabel
        )
        itemState.embeddedAudioTracks = mpvState.audioTracks.map { t ->
            EmbeddedTrackOption(trackIndex = t.id, label = t.label, selected = t.selected, mpvTrackId = t.id, language = t.language, trackTitle = t.rawTitle)
        }
        itemState.embeddedSubtitleTracks = mpvState.subtitleTracks.map { t ->
            EmbeddedTrackOption(trackIndex = t.id, label = t.label, selected = t.selected, mpvTrackId = t.id, language = t.language, trackTitle = t.rawTitle)
        }
        if (isSmb && (finalRes.isNotBlank() || finalHdr.isNotBlank() || finalAudio.isNotBlank())) {
            scope.launch(Dispatchers.IO) {
                smbDb.updateTechSpecs(initialItem.id, finalRes.takeIf { it.isNotBlank() }, finalHdr.takeIf { it.isNotBlank() }, finalAudio.takeIf { it.isNotBlank() })
            }
        }
    }

    val effectivePlaybackSpeed = if (sessionState.isLongPressBoostActive) 2f else sessionState.playbackSpeed
    LaunchedEffect(itemState.mpvController, effectivePlaybackSpeed) {
        itemState.mpvController?.setSpeed(effectivePlaybackSpeed)
    }
    LaunchedEffect(itemState.mpvController, itemState.subtitleOffsetMs) {
        itemState.mpvController?.setSubtitleDelayMs(itemState.subtitleOffsetMs)
    }
    LaunchedEffect(itemState.mpvController, itemState.audioOffsetMs) {
        itemState.mpvController?.setAudioDelayMs(itemState.audioOffsetMs)
    }
    LaunchedEffect(itemState.mpvController, sessionState.resizeModeIndex) {
        itemState.mpvController?.setResizeMode(sessionState.resizeModeIndex)
    }
    LaunchedEffect(itemState.mpvController, effectivePlaybackPreferences) {
        itemState.mpvController?.applyPreferences(effectivePlaybackPreferences)
    }

    LaunchedEffect(exoPlayer, effectivePlaybackSpeed, itemState.activeCompressedPassthrough) {
        exoPlayer.setPlaybackSpeed(if (itemState.activeCompressedPassthrough) 1f else effectivePlaybackSpeed)
    }
    LaunchedEffect(sessionState.showHud, sessionState.isPlaying, itemState.drawerTab, sessionState.hudInteractionTick, itemState.isScrubbing) {
        if (sessionState.showHud && sessionState.isPlaying && itemState.drawerTab == null && !itemState.isScrubbing) {
            delay(if (isTv) 5500L else 3800L)
            sessionState.showHud = false
        }
    }
    LaunchedEffect(sessionState.seekBadgeText) {
        if (sessionState.seekBadgeText != null) {
            delay(850)
            sessionState.seekBadgeText = null
        }
    }
    LaunchedEffect(sessionState.toastLabel) {
        if (sessionState.toastLabel != null) {
            delay(1400)
            sessionState.toastLabel = null
        }
    }
    LaunchedEffect(sessionState.pillHideTick) {
        if (sessionState.showVolumePill || sessionState.showBrightnessPill) {
            delay(1500)
            sessionState.showVolumePill = false
            sessionState.showBrightnessPill = false
        }
    }
    LaunchedEffect(
        sessionState.sleepOption,
        sessionState.sleepEndMs,
        effectivePlaybackPreferences.sleepTimerFadeEnabled
    ) {
        fun restoreVolume() {
            sessionState.sleepFadeMultiplier = 1f
            runCatching { exoPlayer.volume = 1f }
            itemState.mpvController?.setSleepFadeMultiplier(1f)
        }
        if (sessionState.sleepOption == SleepTimerOption.OFF || sessionState.sleepOption.endOfVideo) {
            sessionState.sleepRemainingMin = 0
            restoreVolume()
            return@LaunchedEffect
        }
        try {
            while (sessionState.sleepEndMs > 0L) {
                val leftMs = sessionState.sleepEndMs - System.currentTimeMillis()
                if (leftMs <= 0L) {
                    transport.pauseActivePlayer()
                    restoreVolume()
                    sessionState.sleepOption = SleepTimerOption.OFF
                    sessionState.sleepEndMs = 0L
                    sessionState.sleepRemainingMin = 0
                    sessionState.toastLabel = "Sleep timer paused playback"
                    break
                }
                val mult = if (effectivePlaybackPreferences.sleepTimerFadeEnabled) {
                    SleepFadeCalculator.volumeMultiplier(leftMs)
                } else 1f
                if (sessionState.sleepFadeMultiplier != mult) {
                    sessionState.sleepFadeMultiplier = mult
                    runCatching { exoPlayer.volume = mult }
                    itemState.mpvController?.setSleepFadeMultiplier(mult)
                }
                sessionState.sleepRemainingMin = ((leftMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
                delay(if (leftMs <= SleepFadeCalculator.DEFAULT_FADE_WINDOW_MS + 1_000L) 500L else 5_000L)
            }
        } finally {
            restoreVolume()
        }
    }
    LaunchedEffect(exoPlayer, itemState.mpvController, sessionState.sleepFadeMultiplier) {
        val mult = sessionState.sleepFadeMultiplier.coerceIn(0f, 1f)
        runCatching { exoPlayer.volume = mult }
        itemState.mpvController?.setSleepFadeMultiplier(mult)
    }
    LaunchedEffect(itemState.abLoopState, sessionState.isPlaying, initialItem.id) {
        val loop = itemState.abLoopState
        if (!loop.isActive || !sessionState.isPlaying) return@LaunchedEffect
        while (itemState.abLoopState.isActive && sessionState.isPlaying) {
            val pos = transport.currentActivePositionMs()
            val target = AbLoopController.resolveLoopSeekTarget(itemState.abLoopState, pos)
            if (target != null) {
                transport.seekActivePlayer(target)
                itemState.positionMs = target
                itemState.latestPositionRef.set(target)
            }
            delay(250L)
        }
    }
    LaunchedEffect(
        isTv,
        effectivePlaybackPreferences.tvAmbientPauseDimEnabled,
        sessionState.isPlaying,
        sessionState.isBuffering,
        sessionState.showHud,
        itemState.drawerTab,
        isInPipMode,
        itemState.playerError,
        initialItem.id
    ) {
        val eligible = isTv &&
            effectivePlaybackPreferences.tvAmbientPauseDimEnabled &&
            !sessionState.isPlaying &&
            !sessionState.isBuffering &&
            !sessionState.showHud &&
            itemState.drawerTab == null &&
            !isInPipMode &&
            itemState.playerError == null
        if (!eligible) {
            sessionState.ambientPauseVisible = false
            return@LaunchedEffect
        }
        delay(20_000L)
        sessionState.ambientPauseVisible = true
        while (true) {
            delay(60_000L)
            sessionState.ambientShiftTick++
        }
    }
}

@Composable
internal fun PlayerOverlayAndFocusEffects(
    activity: Activity?,
    mainActivity: MainActivity?,
    initialItem: UnifiedMediaItem,
    nextEpisode: UnifiedMediaItem?,
    isTv: Boolean,
    isEpisodeSession: Boolean,
    playbackPreferences: PlaybackPreferences,
    activeSkipSegment: SkipSegment?,
    isSkipPillVisible: Boolean,
    activeSkipKey: String?,
    showUpNext: Boolean,
    isUpNextVisible: Boolean,
    activeCinemaBadge: CinemaFormatBadge,
    scrubPreviewProvider: ScrubPreviewProvider,
    focusRefs: PlayerFocusRefs,
    sessionState: PlayerSessionState,
    itemState: PlayerItemState,
    transport: PlayerTransportCoordinator,
    onPlayNext: ((UnifiedMediaItem) -> Unit)?,
    onPlaybackCompleted: (UnifiedMediaItem) -> Unit
) {
    DisposableEffect(scrubPreviewProvider) {
        onDispose { scrubPreviewProvider.release() }
    }
    LaunchedEffect(scrubPreviewProvider, itemState.isScrubbing, itemState.scrubPositionMs) {
        if (!itemState.isScrubbing || !scrubPreviewProvider.hasVisualPreview) return@LaunchedEffect
        val cached = scrubPreviewProvider.getCachedFrame(itemState.scrubPositionMs)
        if (cached != null) {
            itemState.scrubPreviewFrame = cached
            return@LaunchedEffect
        }
        if (scrubPreviewProvider.isOfflineSource) delay(70L)
        scrubPreviewProvider.loadFrame(itemState.scrubPositionMs)?.let { itemState.scrubPreviewFrame = it }
    }

    LaunchedEffect(activeSkipSegment, playbackPreferences.autoSkipIntro, itemState.autoSkippedIntro) {
        val seg = activeSkipSegment
        if (seg != null && seg.type == SkipSegmentType.INTRO && playbackPreferences.autoSkipIntro && !itemState.autoSkippedIntro) {
            itemState.autoSkippedIntro = true
            transport.seekActivePlayer(seg.endMs)
            itemState.positionMs = seg.endMs
            itemState.latestPositionRef.set(seg.endMs)
            sessionState.toastLabel = "Skipped Intro"
        }
    }

    LaunchedEffect(initialItem.id, itemState.isPlaybackEnded, nextEpisode, itemState.upNextDismissed, itemState.sleepEndedPlayback) {
        val shouldAutoClose = itemState.isPlaybackEnded &&
            (nextEpisode == null || onPlayNext == null || itemState.upNextDismissed || itemState.sleepEndedPlayback)
        if (shouldAutoClose && !itemState.completionExitTriggered) {
            itemState.completionExitTriggered = true
            sessionState.exitRequested = true
            mainActivity?.isPlayerActiveForPip = false
            sessionState.latestMpvController.get()?.prepareForExit()
            restoreNonPlayerWindow(activity, isTv)
            onPlaybackCompleted(initialItem)
        }
    }

    BackHandler {
        transport.handlePlayerBack(
            isSkipPillVisible = isSkipPillVisible,
            activeSkipKey = activeSkipKey,
            isUpNextVisible = isUpNextVisible
        )
    }

    LaunchedEffect(
        isTv,
        sessionState.showHud,
        itemState.drawerTab,
        itemState.playerError,
        isSkipPillVisible,
        isUpNextVisible,
        itemState.isScrubbing
    ) {
        if (!isTv || itemState.drawerTab != null || itemState.playerError != null) return@LaunchedEffect
        if (!isSkipPillVisible) itemState.skipPillFocused = false
        if (!isUpNextVisible) itemState.upNextFocused = false
        if (itemState.isScrubbing) return@LaunchedEffect
        withFrameNanos { }
        delay(50)
        val target = when {
            isUpNextVisible && !sessionState.showHud -> focusRefs.upNextPlay
            isSkipPillVisible && !sessionState.showHud -> focusRefs.skipPill
            sessionState.showHud -> when {
                itemState.pendingFocusTimeline -> {
                    itemState.pendingFocusTimeline = false
                    focusRefs.timeline
                }
                itemState.lastOpenedDrawerTab != null -> {
                    val restoreTab = itemState.lastOpenedDrawerTab
                    itemState.lastOpenedDrawerTab = null
                    when (restoreTab) {
                        PlayerDrawerTab.SETTINGS -> focusRefs.settings
                        PlayerDrawerTab.SPEED -> focusRefs.speed
                        PlayerDrawerTab.SLEEP -> focusRefs.sleep
                        PlayerDrawerTab.TRACKS -> focusRefs.subtitles
                        PlayerDrawerTab.EPISODES -> if (isEpisodeSession) focusRefs.episodes else focusRefs.info
                        PlayerDrawerTab.INFO -> focusRefs.info
                        null -> focusRefs.playPause
                    }
                }
                isUpNextVisible -> focusRefs.upNextPlay
                else -> focusRefs.playPause
            }
            else -> {
                itemState.pendingFocusTimeline = false
                focusRefs.root
            }
        }
        runCatching { target.requestFocus() }
    }

    LaunchedEffect(itemState.drawerTab, initialItem.id) {
        val prev = itemState.previousDrawerTab
        if (itemState.drawerTab == PlayerDrawerTab.EPISODES && prev != PlayerDrawerTab.EPISODES) {
            if (transport.isActivePlaying() || sessionState.isPlaying) {
                itemState.pausedByEpisodesDrawer = true
                transport.pauseActivePlayer()
            } else {
                itemState.pausedByEpisodesDrawer = false
            }
        } else if (prev == PlayerDrawerTab.EPISODES && itemState.drawerTab != PlayerDrawerTab.EPISODES) {
            if (itemState.pausedByEpisodesDrawer) {
                itemState.pausedByEpisodesDrawer = false
                if (!sessionState.exitRequested && itemState.playerError == null && !itemState.sleepEndedPlayback) {
                    transport.playActivePlayer()
                }
            }
        }
        itemState.previousDrawerTab = itemState.drawerTab
    }

    LaunchedEffect(showUpNext, playbackPreferences.autoPlayNextEpisode, initialItem.id) {
        if (showUpNext && playbackPreferences.autoPlayNextEpisode) {
            itemState.upNextCountdownSec = 10
            while (itemState.upNextCountdownSec > 0) {
                delay(1_000L)
                itemState.upNextCountdownSec--
            }
            nextEpisode?.let { onPlayNext?.invoke(it) }
        } else {
            itemState.upNextCountdownSec = 10
        }
    }

    LaunchedEffect(initialItem.id, activeCinemaBadge.badgeKey, sessionState.isBuffering, sessionState.isPlaying) {
        if (sessionState.isBuffering || activeCinemaBadge.isEmpty || activeCinemaBadge.badgeKey == itemState.lastShownBadgeKey) {
            return@LaunchedEffect
        }
        delay(320L)
        itemState.lastShownBadgeKey = activeCinemaBadge.badgeKey
        itemState.visibleCinemaBadge = activeCinemaBadge
        delay(3500L)
        itemState.visibleCinemaBadge = null
    }
}
