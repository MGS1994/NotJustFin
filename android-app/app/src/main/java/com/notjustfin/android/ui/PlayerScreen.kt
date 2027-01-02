package com.notjustfin.android.ui

import android.content.Context
import android.media.AudioManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import com.notjustfin.android.MainActivity
import com.notjustfin.android.data.LocalSubtitleImporter
import com.notjustfin.android.data.MediaOrigin
import com.notjustfin.android.data.PlaybackPreferences
import com.notjustfin.android.data.SeriesTrackMemoryResolver
import com.notjustfin.android.data.SeriesTrackPreference
import com.notjustfin.android.data.ServerSession
import com.notjustfin.android.data.SessionManager
import com.notjustfin.android.data.SmbShareConfig
import com.notjustfin.android.data.SyncPlayUiState
import com.notjustfin.android.data.UnifiedMediaItem
import com.notjustfin.android.player.ActivePlayerEngine
import com.notjustfin.android.player.CinemaFormatBadgeResolver
import com.notjustfin.android.player.DisplayDynamicRangeCaps
import com.notjustfin.android.player.DisplayHdrCapabilitiesHelper
import com.notjustfin.android.player.ExternalPlayerLauncher
import com.notjustfin.android.player.HdmiAudioCapabilitiesHelper
import com.notjustfin.android.player.PlayerEngineRouter
import com.notjustfin.android.player.ScrubPreviewProvider
import com.notjustfin.android.player.SegmentResolver
import com.notjustfin.android.player.SkipSegmentType
import com.notjustfin.android.smb.SmbCatalogDatabase
import com.notjustfin.android.tv.LocalIsTv
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    jellyfinSession: ServerSession?,
    smbDb: SmbCatalogDatabase,
    smbShares: List<SmbShareConfig> = emptyList(),
    initialItem: UnifiedMediaItem,
    nextEpisode: UnifiedMediaItem? = null,
    startFromBeginning: Boolean = false,
    startPositionMsOverride: Long? = null,
    playbackPreferences: PlaybackPreferences = PlaybackPreferences(),
    onUpdatePreferences: (PlaybackPreferences) -> Unit = {},
    onPlayNext: ((UnifiedMediaItem) -> Unit)? = null,
    onPlaybackCompleted: (UnifiedMediaItem) -> Unit = {},
    onExternalPlaybackProgress: (UnifiedMediaItem, Long) -> Unit = { _, _ -> },
    isCastAvailable: Boolean = false,
    isCastConnected: Boolean = false,
    onCastCurrentPlayback: (UnifiedMediaItem, Long) -> Unit = { _, _ -> },
    syncPlayState: SyncPlayUiState = SyncPlayUiState(),
    onOpenSyncPlayDialog: (() -> Unit)? = null,
    onGetSeriesTrackMemory: (String) -> SeriesTrackPreference? = { null },
    onSaveSeriesTrackMemory: (String, String?, String?, String?, String?) -> Unit = { _, _, _, _, _ -> },
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isTv = LocalIsTv.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = remember(context) { context.findActivity() }
    val mainActivity = activity as? MainActivity
    val isInPipMode = !isTv && mainActivity?.isInPipMode == true

    val focusRefs = remember { PlayerFocusRefs() }
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxMusicVol = remember(audioManager) { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    val scope = rememberCoroutineScope()
    val scrobbleSessionManager = remember(context) { SessionManager(context.applicationContext) }

    val isExternal = initialItem.origin == MediaOrigin.EXTERNAL && !initialItem.externalUri.isNullOrBlank()
    val isOffline = !isExternal && (initialItem.origin == MediaOrigin.OFFLINE || !initialItem.localFilePath.isNullOrBlank())
    val isSmb = !isExternal && !isOffline && initialItem.origin == MediaOrigin.SMB
    val canUseSyncPlay = !isExternal && !isOffline && !isSmb && jellyfinSession != null
    val isSyncPlayActive = canUseSyncPlay && syncPlayState.isInGroup

    val initialStartPosMs = remember(initialItem.id, startFromBeginning, startPositionMsOverride) {
        when {
            startPositionMsOverride != null && startPositionMsOverride >= 0L -> startPositionMsOverride
            !startFromBeginning && !initialItem.isPlayed && initialItem.playbackPositionSeconds > 10 ->
                initialItem.playbackPositionSeconds * 1000L
            else -> 0L
        }
    }

    val sessionState = remember {
        PlayerSessionState(
            initialVolumeFraction = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxMusicVol.toFloat()
        )
    }
    val itemState = remember(initialItem.id) {
        PlayerItemState(
            initialItem = initialItem,
            initialStartPosMs = initialStartPosMs,
            isExternal = isExternal,
            isOffline = isOffline,
            isSmb = isSmb
        )
    }

    val activeSeriesId = (itemState.jfItem ?: initialItem.jellyfinItem)?.seriesId
        ?.takeIf { it.isNotBlank() }
        ?: initialItem.seriesId?.takeIf { it.isNotBlank() }
    val isEpisodeSession = remember(
        initialItem.id,
        initialItem.type,
        initialItem.smbSeriesKey,
        initialItem.seriesName,
        initialItem.episodeNumber,
        activeSeriesId,
        isOffline,
        onPlayNext
    ) {
        onPlayNext != null && (
            initialItem.type.equals("Episode", ignoreCase = true) ||
                !initialItem.smbSeriesKey.isNullOrBlank() ||
                !activeSeriesId.isNullOrBlank() ||
                (isOffline && !initialItem.seriesName.isNullOrBlank() && initialItem.episodeNumber != null)
            )
    }
    val seriesIdentityKey = remember(isOffline, isSmb, activeSeriesId, initialItem.smbSeriesKey, initialItem.seriesName, initialItem.id) {
        when {
            isOffline -> "offline:${initialItem.seriesName?.trim()?.lowercase().orEmpty()}"
            isSmb -> "smb:${initialItem.smbSeriesKey ?: initialItem.seriesName?.trim()?.lowercase().orEmpty()}"
            !activeSeriesId.isNullOrBlank() -> "jf:$activeSeriesId"
            else -> "item:${initialItem.id}"
        }
    }
    val seriesState = remember(seriesIdentityKey) { PlayerSeriesDrawerState() }

    val directPlayOnly = playbackPreferences.directPlayOnly
    val displayHdrCaps = remember(activity) { DisplayDynamicRangeCaps.detect(activity) }
    val displaySupportsDv = displayHdrCaps.supportsDolbyVision
    val hdmiAudioSummary = remember(context) { HdmiAudioCapabilitiesHelper.detectCapabilities(context) }
    val detectedDvProfile7 = remember(initialItem.id, itemState.jfItem?.id) {
        DisplayHdrCapabilitiesHelper.itemHasDolbyVisionProfile7(itemState.jfItem ?: initialItem.jellyfinItem)
    }
    val fallbackDvToHevc = itemState.runtimeForceDvToHevc || DisplayHdrCapabilitiesHelper.shouldFallbackDvToHevc(
        mode = playbackPreferences.dolbyVisionFallbackMode,
        displaySupportsDv = displaySupportsDv,
        isProfile5 = itemState.detectedDvProfile5,
        isProfile7 = detectedDvProfile7
    )
    val audioPassthroughMode = playbackPreferences.audioPassthroughMode
    val isDolbyVisionItem = remember(initialItem.id, initialItem.hdrLabel, itemState.jfItem?.id) {
        PlayerEngineRouter.detectHdrFormat(
            hdrHint = initialItem.hdrLabel,
            fileNameOrPath = PlayerEngineRouter.extractVideoCodecHint(itemState.jfItem ?: initialItem.jellyfinItem)
        ) == "Dolby Vision" || initialItem.hdrLabel.equals("Dolby Vision", ignoreCase = true)
    }

    val initialRouting = remember(
        initialItem.id,
        playbackPreferences.playerEngineMode,
        playbackPreferences.preserveEmbeddedAssStyles,
        displayHdrCaps,
        itemState.detectedDvProfile5,
        itemState.jfItem?.id
    ) {
        val currentJf = itemState.jfItem ?: initialItem.jellyfinItem
        val mediaPathHint = initialItem.externalUri
            ?: initialItem.smbRelativePath
            ?: initialItem.localFilePath
            ?: currentJf?.primaryMediaSource?.container?.takeIf { it.isNotBlank() }?.let { "stream.$it" }
            ?: initialItem.name
        val hasStyledAss = PlayerEngineRouter.itemHasStyledAssSubtitles(currentJf) ||
            PlayerEngineRouter.isStyledSubtitleExtension(initialItem.localSubtitlePath)
        PlayerEngineRouter.decideInitialEngine(
            enginePreference = playbackPreferences.playerEngineMode,
            isSmb = isSmb,
            isOffline = isOffline,
            fileNameOrPath = mediaPathHint,
            videoCodecHint = PlayerEngineRouter.extractVideoCodecHint(currentJf),
            hdrHint = initialItem.hdrLabel,
            isDolbyVisionProfile5 = itemState.detectedDvProfile5,
            preserveEmbeddedAssStyles = playbackPreferences.preserveEmbeddedAssStyles,
            hasStyledAssSubtitles = hasStyledAss,
            displayCaps = displayHdrCaps
        )
    }

    val activeEngine = if (itemState.mpvFallbackTriggered && !playbackPreferences.playerEngineMode.equals("exoplayer", ignoreCase = true)) {
        ActivePlayerEngine.MPV
    } else {
        initialRouting.engine
    }
    val activeEngineReason = if (itemState.mpvFallbackTriggered && activeEngine == ActivePlayerEngine.MPV) {
        itemState.mpvFallbackReason.ifBlank { "Automatic fallback to Built-in MPV" }
    } else {
        initialRouting.reason
    }
    val isUsingMpv = activeEngine == ActivePlayerEngine.MPV
    val enableMpvToneMapping = initialRouting.enableGpuToneMapping || !displayHdrCaps.supportsAnyHdr

    val activeSeriesTrackKey = remember(initialItem.id, itemState.jfItem?.seriesId) {
        SeriesTrackMemoryResolver.seriesKeyFor(initialItem, itemState.jfItem)
    }
    val rememberedSeriesTrack = remember(activeSeriesTrackKey, initialItem.id) {
        activeSeriesTrackKey?.let { onGetSeriesTrackMemory(it) }
    }
    val effectivePreferredAudioLang = SeriesTrackMemoryResolver.effectiveAudioLanguage(
        playbackPreferences.preferredAudioLanguage,
        rememberedSeriesTrack
    )
    val effectivePreferredSubLang = SeriesTrackMemoryResolver.effectiveSubtitleLanguage(
        playbackPreferences.preferredSubtitleLanguage,
        rememberedSeriesTrack
    )
    val effectivePlaybackPreferences = remember(playbackPreferences, effectivePreferredAudioLang, effectivePreferredSubLang) {
        playbackPreferences.copy(
            preferredAudioLanguage = effectivePreferredAudioLang,
            preferredSubtitleLanguage = effectivePreferredSubLang
        )
    }

    val exoPlayer = remember(
        context,
        isTv,
        itemState.preferExtensionDecoders,
        fallbackDvToHevc,
        audioPassthroughMode,
        itemState.runtimeForceStereoPcm,
        hdmiAudioSummary,
        jellyfinSession?.accessToken,
        jellyfinSession?.deviceId
    ) {
        buildPlayerExoInstance(
            context = context,
            isTv = isTv,
            preferExtensionDecoders = itemState.preferExtensionDecoders,
            fallbackDvToHevc = fallbackDvToHevc,
            audioPassthroughMode = audioPassthroughMode,
            runtimeForceStereoPcm = itemState.runtimeForceStereoPcm,
            hdmiAudioSummary = hdmiAudioSummary,
            jellyfinSession = jellyfinSession,
            subtitleOffsetRef = sessionState.subtitleOffsetRef
        )
    }

    val effectiveProfile = if (!isExternal && !isOffline && !isSmb && directPlayOnly) StreamProfile.DIRECT else itemState.streamProfile
    val latestDirectPlayOnly by rememberUpdatedState(directPlayOnly)
    val latestEffectiveProfile by rememberUpdatedState(effectiveProfile)
    val latestJellyfinSession by rememberUpdatedState(jellyfinSession)
    val latestExoPlayer by rememberUpdatedState(exoPlayer)
    val latestAudioPassthroughMode by rememberUpdatedState(audioPassthroughMode)
    val latestFallbackDvToHevc by rememberUpdatedState(fallbackDvToHevc)
    val latestIsDolbyVisionItem by rememberUpdatedState(isDolbyVisionItem)
    val latestPlaybackPreferences by rememberUpdatedState(playbackPreferences)
    val latestIsUsingMpv by rememberUpdatedState(isUsingMpv)
    val latestIsSyncPlayActive by rememberUpdatedState(isSyncPlayActive)
    val hlsAudioKey = if (!isExternal && !isOffline && !isSmb && effectiveProfile.isHls) itemState.selectedServerAudioIndex else null
    val skipBackSeconds = playbackPreferences.skipBackSeconds.coerceIn(5, 60)
    val skipForwardSeconds = playbackPreferences.skipForwardSeconds.coerceIn(5, 60)

    val transport = remember(initialItem.id, isTv, skipBackSeconds, skipForwardSeconds, activity) {
        PlayerTransportCoordinator(
            context = context,
            activity = activity,
            mainActivity = mainActivity,
            audioManager = audioManager,
            maxMusicVol = maxMusicVol,
            scope = scope,
            initialItem = initialItem,
            isTv = isTv,
            skipBackSeconds = skipBackSeconds,
            skipForwardSeconds = skipForwardSeconds,
            sessionState = sessionState,
            itemState = itemState,
            getExoPlayer = { latestExoPlayer },
            getJellyfinSession = { latestJellyfinSession },
            getIsUsingMpv = { latestIsUsingMpv },
            getIsSyncPlayActive = { latestIsSyncPlayActive },
            onExternalProgress = onExternalPlaybackProgress,
            onBack = onBack
        )
    }

    val pickLocalSubtitleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val result = LocalSubtitleImporter.importFromUri(context, uri)
            withContext(Dispatchers.Main) {
                result.onSuccess { imported ->
                    itemState.pickedLocalSub = imported
                    itemState.selectedExternalSubIndex = null
                    if (latestIsUsingMpv) {
                        itemState.mpvController?.addAndSelectExternalSubtitle(imported.localPath, imported.displayName)
                    } else {
                        latestExoPlayer.trackSelectionParameters = latestExoPlayer.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .build()
                    }
                    sessionState.toastLabel = "Loaded subtitle: ${imported.displayName}"
                    itemState.drawerTab = null
                }.onFailure { err ->
                    sessionState.toastLabel = "Could not load subtitle: ${err.message ?: "unsupported file"}"
                }
            }
        }
    }

    val externalPlayerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        transport.onExternalPlayerReturned(ExternalPlayerLauncher.extractReturnedPositionMs(result.data))
    }

    val resizeModes = listOf(
        AspectRatioFrameLayout.RESIZE_MODE_FIT to "Fit",
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Zoom",
        AspectRatioFrameLayout.RESIZE_MODE_FILL to "Fill"
    )
    val currentResizeMode = resizeModes[sessionState.resizeModeIndex].first
    val currentResizeLabel = resizeModes[sessionState.resizeModeIndex].second

    PlayerHydrationEffect(
        initialItem = initialItem,
        isExternal = isExternal,
        isOffline = isOffline,
        isSmb = isSmb,
        jellyfinSession = jellyfinSession,
        smbDb = smbDb,
        effectivePreferredAudioLang = effectivePreferredAudioLang,
        itemState = itemState
    )

    PlayerWindowAndEngineLifecycleEffects(
        context = context,
        activity = activity,
        mainActivity = mainActivity,
        lifecycleOwner = lifecycleOwner,
        scope = scope,
        smbDb = smbDb,
        exoPlayer = exoPlayer,
        initialItem = initialItem,
        jellyfinSession = jellyfinSession,
        isTv = isTv,
        isInPipMode = isInPipMode,
        isExternal = isExternal,
        isOffline = isOffline,
        isSmb = isSmb,
        isUsingMpv = isUsingMpv,
        enableMpvToneMapping = enableMpvToneMapping,
        displaySupportsDv = displaySupportsDv,
        displayHdrCaps = displayHdrCaps,
        hdmiAudioSummary = hdmiAudioSummary,
        effectiveProfile = effectiveProfile,
        effectivePreferredAudioLang = effectivePreferredAudioLang,
        effectivePreferredSubLang = effectivePreferredSubLang,
        effectivePlaybackPreferences = effectivePlaybackPreferences,
        sessionState = sessionState,
        itemState = itemState,
        transport = transport,
        getLatestDirectPlayOnly = { latestDirectPlayOnly },
        getLatestEffectiveProfile = { latestEffectiveProfile },
        getLatestAudioPassthroughMode = { latestAudioPassthroughMode },
        getLatestFallbackDvToHevc = { latestFallbackDvToHevc },
        getLatestIsDolbyVisionItem = { latestIsDolbyVisionItem },
        getLatestPlaybackPreferences = { latestPlaybackPreferences },
        getLatestJellyfinSession = { latestJellyfinSession },
        getLatestIsUsingMpv = { latestIsUsingMpv },
        onUpdatePreferences = onUpdatePreferences
    )

    PlayerMpvLoaderEffect(
        context = context,
        isUsingMpv = isUsingMpv,
        initialItem = initialItem,
        jellyfinSession = jellyfinSession,
        isExternal = isExternal,
        isOffline = isOffline,
        isSmb = isSmb,
        effectiveProfile = effectiveProfile,
        hlsAudioKey = hlsAudioKey,
        initialStartPosMs = initialStartPosMs,
        effectivePlaybackPreferences = effectivePlaybackPreferences,
        sessionState = sessionState,
        itemState = itemState
    )

    PlayerExoLoaderEffect(
        context = context,
        exoPlayer = exoPlayer,
        isUsingMpv = isUsingMpv,
        initialItem = initialItem,
        jellyfinSession = jellyfinSession,
        isExternal = isExternal,
        isOffline = isOffline,
        isSmb = isSmb,
        effectiveProfile = effectiveProfile,
        hlsAudioKey = hlsAudioKey,
        initialStartPosMs = initialStartPosMs,
        sessionState = sessionState,
        itemState = itemState
    )

    PlayerMpvSyncAndTimersEffects(
        context = context,
        activity = activity,
        mainActivity = mainActivity,
        scope = scope,
        smbDb = smbDb,
        exoPlayer = exoPlayer,
        initialItem = initialItem,
        isTv = isTv,
        isExternal = isExternal,
        isOffline = isOffline,
        isSmb = isSmb,
        isUsingMpv = isUsingMpv,
        directPlayOnly = directPlayOnly,
        effectiveProfile = effectiveProfile,
        playbackPreferences = playbackPreferences,
        effectivePlaybackPreferences = effectivePlaybackPreferences,
        sessionState = sessionState,
        itemState = itemState,
        transport = transport,
        isInPipMode = isInPipMode
    )

    PlayerProgressAndScrobbleEffects(
        context = context,
        exoPlayer = exoPlayer,
        audioManager = audioManager,
        maxMusicVol = maxMusicVol,
        mainActivity = mainActivity,
        smbDb = smbDb,
        scrobbleSessionManager = scrobbleSessionManager,
        isUsingMpv = isUsingMpv,
        isExternal = isExternal,
        isOffline = isOffline,
        isSmb = isSmb,
        isTv = isTv,
        initialItem = initialItem,
        jellyfinSession = jellyfinSession,
        effectiveProfile = effectiveProfile,
        latestPlaybackPreferencesProvider = { latestPlaybackPreferences },
        sessionState = sessionState,
        itemState = itemState,
        transport = transport
    )

    PlayerSyncPlayEffects(
        isSyncPlayActive = isSyncPlayActive,
        syncPlayState = syncPlayState,
        jellyfinSession = jellyfinSession,
        initialItem = initialItem,
        sessionState = sessionState,
        itemState = itemState,
        transport = transport
    )

    PlayerTrackDisambiguationEffects(
        initialItemId = initialItem.id,
        isUsingMpv = isUsingMpv,
        exoPlayer = exoPlayer,
        itemState = itemState,
        rememberedSeriesTrack = rememberedSeriesTrack,
        effectivePreferredAudioLang = effectivePreferredAudioLang,
        effectivePreferredSubLang = effectivePreferredSubLang
    )

    PlayerEpisodesLoaderEffect(
        drawerOpen = itemState.drawerTab == PlayerDrawerTab.EPISODES,
        isEpisodeSession = isEpisodeSession,
        seriesIdentityKey = seriesIdentityKey,
        initialItem = initialItem,
        isOffline = isOffline,
        isSmb = isSmb,
        smbDb = smbDb,
        smbShares = smbShares,
        jellyfinSession = jellyfinSession,
        itemState = itemState,
        seriesState = seriesState
    )

    val displayedPos = if (itemState.isScrubbing) itemState.scrubPositionMs else itemState.positionMs
    val remainingMs = (itemState.durationMs - displayedPos).coerceAtLeast(0L)
    val chapters = itemState.jfItem?.chapters.orEmpty()
    val activeScrubChapter = remember(chapters, displayedPos) {
        chapters.lastOrNull { displayedPos >= it.startSeconds * 1000L }?.name?.takeIf { it.isNotBlank() }
    }
    val previewJfItem = itemState.jfItem ?: initialItem.jellyfinItem
    val scrubPreviewProvider = remember(
        initialItem.id,
        jellyfinSession?.serverUrl,
        previewJfItem?.id,
        previewJfItem?.trickplay,
        itemState.activeMediaSourceId,
        initialItem.localFilePath
    ) {
        ScrubPreviewProvider(
            jellyfinSession = if (!isExternal && !isOffline && !isSmb) jellyfinSession else null,
            jellyfinItem = if (!isExternal && !isOffline && !isSmb) previewJfItem else null,
            mediaSourceId = itemState.activeMediaSourceId,
            localFilePath = if (isOffline) initialItem.localFilePath else null
        )
    }
    val skipSegments = remember(itemState.serverSegments, chapters, itemState.durationMs) {
        SegmentResolver.resolve(itemState.serverSegments, chapters, itemState.durationMs)
    }
    val activeSkipSegment = remember(skipSegments, displayedPos) {
        skipSegments.firstOrNull { displayedPos in it.startMs..(it.endMs - 1_000L) }
    }
    val activeSkipKey = activeSkipSegment?.let { "${it.type.name}:${it.startMs}" }
    val showUpNext = !isInPipMode && !itemState.sleepEndedPlayback && nextEpisode != null && onPlayNext != null &&
        !itemState.upNextDismissed && (
            itemState.isPlaybackEnded ||
                (itemState.durationMs > 60_000L && remainingMs in 1L..15_000L) ||
                activeSkipSegment?.type == SkipSegmentType.OUTRO
            )
    val isUpNextVisible = showUpNext && !sessionState.isLocked && itemState.drawerTab == null && !isInPipMode && itemState.playerError == null
    val isSkipPillVisible = activeSkipSegment != null && activeSkipKey != itemState.dismissedSkipSegmentKey &&
        !showUpNext && !sessionState.isLocked && itemState.drawerTab == null && !isInPipMode && itemState.playerError == null
    val hasActiveSub = itemState.selectedExternalSubIndex != null ||
        itemState.pickedLocalSub != null ||
        itemState.embeddedSubtitleTracks.any { it.selected }
    val qualityBadgeText = remember(
        itemState.telemetry.resolutionTag,
        itemState.telemetry.hdrTag,
        isExternal,
        isOffline,
        isSmb,
        effectiveProfile,
        directPlayOnly,
        activeEngine
    ) {
        val res = itemState.telemetry.resolutionTag.ifBlank { if (isExternal || isSmb || isOffline) "HD" else "AUTO" }
        val hdrShort = when {
            itemState.telemetry.hdrTag.startsWith("Dolby Vision", ignoreCase = true) -> "DV"
            itemState.telemetry.hdrTag.isBlank() -> null
            else -> itemState.telemetry.hdrTag.substringBefore(" (")
        }
        val left = listOfNotNull(res, hdrShort).joinToString(" ")
        val mode = when {
            activeEngine == ActivePlayerEngine.MPV -> "MPV"
            isExternal -> "LOCAL / URL"
            isOffline -> "OFFLINE"
            isSmb -> "DIRECT"
            directPlayOnly -> "DIRECT ONLY"
            else -> effectiveProfile.shortLabel
        }
        "$left  |  $mode"
    }
    val activeCinemaBadge = remember(
        itemState.telemetry.hdrTag,
        itemState.telemetry.videoCodec,
        itemState.telemetry.audioCodec,
        initialItem.hdrLabel,
        initialItem.audioLabel,
        initialItem.smbRelativePath,
        initialItem.localFilePath,
        isUsingMpv,
        itemState.mpvState.telemetry.isToneMapped
    ) {
        CinemaFormatBadgeResolver.resolve(
            hdrTag = itemState.telemetry.hdrTag.ifBlank { initialItem.hdrLabel },
            videoCodec = itemState.telemetry.videoCodec,
            audioCodec = itemState.telemetry.audioCodec,
            audioHint = initialItem.audioLabel,
            fileNameOrPath = initialItem.smbRelativePath ?: initialItem.localFilePath ?: initialItem.name,
            isToneMapped = isUsingMpv && itemState.mpvState.telemetry.isToneMapped
        )
    }

    PlayerOverlayAndFocusEffects(
        activity = activity,
        mainActivity = mainActivity,
        initialItem = initialItem,
        nextEpisode = nextEpisode,
        isTv = isTv,
        isEpisodeSession = isEpisodeSession,
        playbackPreferences = playbackPreferences,
        activeSkipSegment = activeSkipSegment,
        isSkipPillVisible = isSkipPillVisible,
        activeSkipKey = activeSkipKey,
        showUpNext = showUpNext,
        isUpNextVisible = isUpNextVisible,
        activeCinemaBadge = activeCinemaBadge,
        scrubPreviewProvider = scrubPreviewProvider,
        focusRefs = focusRefs,
        sessionState = sessionState,
        itemState = itemState,
        transport = transport,
        onPlayNext = onPlayNext,
        onPlaybackCompleted = onPlaybackCompleted
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRefs.root)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                handlePlayerPreviewKeyEvent(
                    keyEvent = keyEvent,
                    isTv = isTv,
                    isSkipPillVisible = isSkipPillVisible,
                    activeSkipKey = activeSkipKey,
                    isUpNextVisible = isUpNextVisible,
                    skipBackSeconds = skipBackSeconds,
                    skipForwardSeconds = skipForwardSeconds,
                    nextEpisode = nextEpisode,
                    sessionState = sessionState,
                    itemState = itemState,
                    transport = transport,
                    onPlayNext = onPlayNext
                )
            }
    ) {
        PlayerViewportAndTouchLayer(
            isUsingMpv = isUsingMpv,
            exoPlayer = exoPlayer,
            currentResizeMode = currentResizeMode,
            playbackPreferences = playbackPreferences,
            isInPipMode = isInPipMode,
            isTv = isTv,
            skipBackSeconds = skipBackSeconds,
            skipForwardSeconds = skipForwardSeconds,
            resizeModes = resizeModes,
            sessionState = sessionState,
            itemState = itemState,
            transport = transport
        )

        PlayerOverlaysLayer(
            isTv = isTv,
            isInPipMode = isInPipMode,
            isSmb = isSmb,
            isOffline = isOffline,
            isExternal = isExternal,
            isTailscaleStream = !isOffline && !isSmb && !isExternal &&
                com.notjustfin.android.data.TailscaleConnectionHelper.isTailscaleUrl(jellyfinSession?.serverUrl),
            jellyfinSession = jellyfinSession,
            initialItem = initialItem,
            nextEpisode = nextEpisode,
            resizeModes = resizeModes,
            currentResizeLabel = currentResizeLabel,
            skipBackSeconds = skipBackSeconds,
            skipForwardSeconds = skipForwardSeconds,
            displayedPos = displayedPos,
            remainingMs = remainingMs,
            hasVisualScrubPreview = scrubPreviewProvider.hasVisualPreview,
            activeScrubChapter = activeScrubChapter,
            effectiveProfile = effectiveProfile,
            qualityBadgeText = qualityBadgeText,
            hasActiveSub = hasActiveSub,
            directPlayOnly = directPlayOnly,
            isUsingMpv = isUsingMpv,
            playbackPreferences = playbackPreferences,
            isCastAvailable = isCastAvailable,
            isCastConnected = isCastConnected,
            canUseSyncPlay = canUseSyncPlay,
            syncPlayState = syncPlayState,
            activeSkipSegment = activeSkipSegment,
            isSkipPillVisible = isSkipPillVisible,
            isUpNextVisible = isUpNextVisible,
            isEpisodeSession = isEpisodeSession,
            chapters = chapters,
            mainActivity = mainActivity,
            focusRefs = focusRefs,
            sessionState = sessionState,
            itemState = itemState,
            transport = transport,
            externalPlayerLauncher = externalPlayerLauncher,
            onUpdatePreferences = onUpdatePreferences,
            onPlayNext = onPlayNext,
            onCastCurrentPlayback = onCastCurrentPlayback,
            onOpenSyncPlayDialog = onOpenSyncPlayDialog
        )

        PlayerDrawerLayer(
            activity = activity,
            exoPlayer = exoPlayer,
            jellyfinSession = jellyfinSession,
            initialItem = initialItem,
            isTv = isTv,
            isInPipMode = isInPipMode,
            isExternal = isExternal,
            isOffline = isOffline,
            isSmb = isSmb,
            isUsingMpv = isUsingMpv,
            directPlayOnly = directPlayOnly,
            effectiveProfile = effectiveProfile,
            playbackPreferences = playbackPreferences,
            displaySupportsDv = displaySupportsDv,
            displayHdrCaps = displayHdrCaps,
            hdmiAudioSummary = hdmiAudioSummary,
            activeEngine = activeEngine,
            activeEngineReason = activeEngineReason,
            resizeModes = resizeModes,
            chapters = chapters,
            hasActiveSub = hasActiveSub,
            activeSeriesTrackKey = activeSeriesTrackKey,
            pickLocalSubtitleLauncher = pickLocalSubtitleLauncher,
            externalPlayerLauncher = externalPlayerLauncher,
            sessionState = sessionState,
            itemState = itemState,
            seriesState = seriesState,
            transport = transport,
            onUpdatePreferences = onUpdatePreferences,
            onPlayNext = onPlayNext,
            onSaveSeriesTrackMemory = onSaveSeriesTrackMemory
        )
    }
}
