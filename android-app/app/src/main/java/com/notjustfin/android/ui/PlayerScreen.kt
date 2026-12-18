package com.notjustfin.android.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Looper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.text.TextRenderer
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.notjustfin.android.MainActivity
import com.notjustfin.android.data.JellyfinClient
import com.notjustfin.android.data.LocalSubtitleImporter
import com.notjustfin.android.data.MediaOrigin
import com.notjustfin.android.data.MediaSegmentInfo
import com.notjustfin.android.data.OfflineDownloadManager
import com.notjustfin.android.data.PickedSubtitleFile
import com.notjustfin.android.data.PlaybackPreferences
import com.notjustfin.android.data.PlaybackProgressPayload
import com.notjustfin.android.data.ScrobbleManager
import com.notjustfin.android.data.SeriesTrackMemoryResolver
import com.notjustfin.android.data.SeriesTrackPreference
import com.notjustfin.android.data.ServerSession
import com.notjustfin.android.data.SessionManager
import com.notjustfin.android.data.SmbShareConfig
import com.notjustfin.android.data.SyncPlayManager
import com.notjustfin.android.data.SyncPlayRemoteEvent
import com.notjustfin.android.data.SyncPlayUiState
import com.notjustfin.android.data.TrackMatchCandidate
import com.notjustfin.android.data.UnifiedMediaItem
import com.notjustfin.android.data.UnifiedMediaMapper
import com.notjustfin.android.player.ActivePlayerEngine
import com.notjustfin.android.player.AudioBoostController
import com.notjustfin.android.player.CinemaFormatBadge
import com.notjustfin.android.player.CinemaFormatBadgeResolver
import com.notjustfin.android.player.DisplayDynamicRangeCaps
import com.notjustfin.android.player.DisplayHdrCapabilitiesHelper
import com.notjustfin.android.player.DolbyVisionFallbackCodecSelector
import com.notjustfin.android.player.ExternalPlayerLauncher
import com.notjustfin.android.player.HdmiAudioCapabilitiesHelper
import com.notjustfin.android.player.LanguageCatalog
import com.notjustfin.android.player.MpvPlaybackState
import com.notjustfin.android.player.MpvPlayerController
import com.notjustfin.android.player.OffsetTextRenderer
import com.notjustfin.android.player.PlaybackPersistenceCoordinator
import com.notjustfin.android.player.PlayerEngineRouter
import com.notjustfin.android.player.ScrubPreviewFrame
import com.notjustfin.android.player.ScrubPreviewProvider
import com.notjustfin.android.player.SegmentResolver
import com.notjustfin.android.player.SkipSegmentType
import com.notjustfin.android.player.SmbProxyForegroundService
import com.notjustfin.android.player.SubtitleStyleHelper
import com.notjustfin.android.player.TvFrameRateMatcher
import com.notjustfin.android.smb.CachedSmbSubtitle
import com.notjustfin.android.smb.OpenMetadataClient
import com.notjustfin.android.smb.SmbCatalogDatabase
import com.notjustfin.android.smb.SmbClientManager
import com.notjustfin.android.notifications.PlaybackNotificationController
import com.notjustfin.android.smb.OfflineDownloadRecord
import com.notjustfin.android.smb.SmbDataSourceFactory
import com.notjustfin.android.smb.SmbMediaRecord
import com.notjustfin.android.tv.LocalIsTv
import com.notjustfin.android.ui.theme.CinemaAmber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.ArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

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
    val rootFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }
    val timelineFocusRequester = remember { FocusRequester() }
    val settingsFocusRequester = remember { FocusRequester() }
    val speedFocusRequester = remember { FocusRequester() }
    val sleepFocusRequester = remember { FocusRequester() }
    val streamFocusRequester = remember { FocusRequester() }
    val subtitlesFocusRequester = remember { FocusRequester() }
    val episodesFocusRequester = remember { FocusRequester() }
    val infoFocusRequester = remember { FocusRequester() }
    val skipPillFocusRequester = remember { FocusRequester() }
    val upNextPlayFocusRequester = remember { FocusRequester() }
    val upNextCancelFocusRequester = remember { FocusRequester() }

    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val scope = rememberCoroutineScope()
    val scrobbleSessionManager = remember(context) { SessionManager(context.applicationContext) }

    val isExternal = initialItem.origin == MediaOrigin.EXTERNAL && !initialItem.externalUri.isNullOrBlank()
    val isOffline = !isExternal && (initialItem.origin == MediaOrigin.OFFLINE || !initialItem.localFilePath.isNullOrBlank())
    val isSmb = !isExternal && !isOffline && initialItem.origin == MediaOrigin.SMB
    val canUseSyncPlay = !isExternal && !isOffline && !isSmb && jellyfinSession != null
    val isSyncPlayActive = canUseSyncPlay && syncPlayState.isInGroup

    var jfItem by remember(initialItem.id) { mutableStateOf(initialItem.jellyfinItem) }
    var resolvedLogoUrl by remember(initialItem.id) { mutableStateOf(initialItem.logoUrl) }
    var logoLoadFailed by remember(initialItem.id) { mutableStateOf(false) }

    val directPlayOnly = playbackPreferences.directPlayOnly
    val displayHdrCaps = remember(activity) { DisplayDynamicRangeCaps.detect(activity) }
    val displaySupportsDv = displayHdrCaps.supportsDolbyVision
    val hdmiAudioSummary = remember(context) { HdmiAudioCapabilitiesHelper.detectCapabilities(context) }
    var detectedDvProfile5 by remember(initialItem.id) {
        mutableStateOf(DisplayHdrCapabilitiesHelper.itemHasDolbyVisionProfile5(initialItem.jellyfinItem))
    }
    val detectedDvProfile7 = remember(initialItem.id, jfItem?.id) {
        DisplayHdrCapabilitiesHelper.itemHasDolbyVisionProfile7(jfItem ?: initialItem.jellyfinItem)
    }
    var runtimeForceDvToHevc by remember(initialItem.id) { mutableStateOf(false) }
    var runtimeForceStereoPcm by remember(initialItem.id) { mutableStateOf(false) }
    var mpvHlsRecoveryTried by remember(initialItem.id) { mutableStateOf(false) }
    var activeCompressedPassthrough by remember(initialItem.id) { mutableStateOf(false) }
    val fallbackDvToHevc = runtimeForceDvToHevc || DisplayHdrCapabilitiesHelper.shouldFallbackDvToHevc(
        mode = playbackPreferences.dolbyVisionFallbackMode,
        displaySupportsDv = displaySupportsDv,
        isProfile5 = detectedDvProfile5,
        isProfile7 = detectedDvProfile7
    )
    val audioPassthroughMode = playbackPreferences.audioPassthroughMode
    val isDolbyVisionItem = remember(initialItem.id, initialItem.hdrLabel, jfItem?.id) {
        PlayerEngineRouter.detectHdrFormat(
            hdrHint = initialItem.hdrLabel,
            fileNameOrPath = PlayerEngineRouter.extractVideoCodecHint(jfItem ?: initialItem.jellyfinItem)
        ) == "Dolby Vision" || initialItem.hdrLabel.equals("Dolby Vision", ignoreCase = true)
    }

    // Smart Auto dual-engine coordinator (Media3 ExoPlayer + Embedded libmpv)
    var mpvFallbackTriggered by remember(initialItem.id) { mutableStateOf(false) }
    var mpvFallbackReason by remember(initialItem.id) { mutableStateOf("") }
    var mpvController by remember(initialItem.id) { mutableStateOf<MpvPlayerController?>(null) }
    var mpvState by remember(initialItem.id) { mutableStateOf(MpvPlaybackState()) }
    val latestMpvController = remember { AtomicReference<MpvPlayerController?>(null) }
    val activeInAppSmbProxyUrlRef = remember(initialItem.id) { AtomicReference<String?>(null) }

    val initialRouting = remember(
        initialItem.id,
        playbackPreferences.playerEngineMode,
        playbackPreferences.preserveEmbeddedAssStyles,
        displayHdrCaps,
        detectedDvProfile5,
        jfItem?.id
    ) {
        val mediaPathHint = initialItem.externalUri
            ?: initialItem.smbRelativePath
            ?: initialItem.localFilePath
            ?: (jfItem ?: initialItem.jellyfinItem)?.primaryMediaSource?.container
                ?.takeIf { it.isNotBlank() }
                ?.let { "stream.$it" }
            ?: initialItem.name
        val hasStyledAss = PlayerEngineRouter.itemHasStyledAssSubtitles(jfItem ?: initialItem.jellyfinItem) ||
            PlayerEngineRouter.isStyledSubtitleExtension(initialItem.localSubtitlePath)
        PlayerEngineRouter.decideInitialEngine(
            enginePreference = playbackPreferences.playerEngineMode,
            isSmb = isSmb,
            isOffline = isOffline,
            fileNameOrPath = mediaPathHint,
            videoCodecHint = PlayerEngineRouter.extractVideoCodecHint(jfItem ?: initialItem.jellyfinItem),
            hdrHint = initialItem.hdrLabel,
            isDolbyVisionProfile5 = detectedDvProfile5,
            preserveEmbeddedAssStyles = playbackPreferences.preserveEmbeddedAssStyles,
            hasStyledAssSubtitles = hasStyledAss,
            displayCaps = displayHdrCaps
        )
    }

    val activeEngine = if (mpvFallbackTriggered && !playbackPreferences.playerEngineMode.equals("exoplayer", ignoreCase = true)) {
        ActivePlayerEngine.MPV
    } else {
        initialRouting.engine
    }
    val activeEngineReason = if (mpvFallbackTriggered && activeEngine == ActivePlayerEngine.MPV) {
        mpvFallbackReason.ifBlank { "Automatic fallback to Built-in MPV" }
    } else {
        initialRouting.reason
    }
    val isUsingMpv = activeEngine == ActivePlayerEngine.MPV
    val enableMpvToneMapping = initialRouting.enableGpuToneMapping || !displayHdrCaps.supportsAnyHdr

    var streamProfile by remember(initialItem.id) { mutableStateOf(StreamProfile.DIRECT) }
    var preferExtensionDecoders by remember(initialItem.id) { mutableStateOf(false) }
    var directEndpointStage by remember(initialItem.id) { mutableIntStateOf(0) }
    var activeDirectEndpointLabel by remember(initialItem.id) { mutableStateOf("Static Stream") }
    var playerErrorDetail by remember(initialItem.id) { mutableStateOf<String?>(null) }
    var activePlaySessionId by remember(initialItem.id) { mutableStateOf<String?>(null) }
    var activeMediaSourceId by remember(initialItem.id) {
        mutableStateOf(initialItem.jellyfinItem?.primaryMediaSource?.id?.takeIf { it.isNotBlank() } ?: initialItem.jellyfinItem?.id)
    }
    var retryCounter by remember(initialItem.id) { mutableIntStateOf(0) }
    var autoRetryCount by remember(initialItem.id) { mutableIntStateOf(0) }
    var selectedServerAudioIndex by remember(initialItem.id) {
        mutableStateOf(
            initialItem.jellyfinItem?.audioStreams?.firstOrNull { it.isDefault }?.index
                ?: initialItem.jellyfinItem?.audioStreams?.firstOrNull()?.index
        )
    }
    var selectedExternalSubIndex by remember(initialItem.id) { mutableStateOf<Int?>(null) }
    var pickedLocalSub by remember(initialItem.id) { mutableStateOf<PickedSubtitleFile?>(null) }
    var smbExternalSubs by remember(initialItem.id) { mutableStateOf<List<CachedSmbSubtitle>>(emptyList()) }
    var disableSmbExternalSubs by remember(initialItem.id) { mutableStateOf(false) }

    val activeSeriesTrackKey = remember(initialItem.id, jfItem?.seriesId) {
        SeriesTrackMemoryResolver.seriesKeyFor(initialItem, jfItem)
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
    val effectivePlaybackPreferences = remember(
        playbackPreferences,
        effectivePreferredAudioLang,
        effectivePreferredSubLang
    ) {
        playbackPreferences.copy(
            preferredAudioLanguage = effectivePreferredAudioLang,
            preferredSubtitleLanguage = effectivePreferredSubLang
        )
    }

    LaunchedEffect(directPlayOnly) {
        if (directPlayOnly && streamProfile.isHls) {
            directEndpointStage = 0
            streamProfile = StreamProfile.DIRECT
        }
    }

    // Subtitle & A/V sync offsets, Skip segments, Up Next countdown, Audio Boost & TV Hz
    var subtitleOffsetMs by remember(initialItem.id) { mutableLongStateOf(0L) }
    val subtitleOffsetRef = remember { AtomicLong(0L) }
    LaunchedEffect(subtitleOffsetMs) { subtitleOffsetRef.set(subtitleOffsetMs) }
    var audioOffsetMs by remember(initialItem.id) { mutableLongStateOf(0L) }

    var serverSegments by remember(initialItem.id) { mutableStateOf<List<MediaSegmentInfo>>(emptyList()) }
    var autoSkippedIntro by remember(initialItem.id) { mutableStateOf(false) }
    var isPlaybackEnded by remember(initialItem.id) { mutableStateOf(false) }
    var upNextDismissed by remember(initialItem.id) { mutableStateOf(false) }
    var upNextCountdownSec by remember(initialItem.id) { mutableIntStateOf(10) }
    var matchedDisplayHz by remember(initialItem.id) { mutableStateOf<Float?>(null) }
    val audioBoostController = remember { AudioBoostController() }

    // Live ExoPlayer tracks & telemetry (scoped per episode so previous episode tracks never leak)
    var embeddedAudioTracks by remember(initialItem.id) { mutableStateOf<List<EmbeddedTrackOption>>(emptyList()) }
    var embeddedSubtitleTracks by remember(initialItem.id) { mutableStateOf<List<EmbeddedTrackOption>>(emptyList()) }
    var appliedAudioDisambiguation by remember(initialItem.id, isUsingMpv) { mutableStateOf(false) }
    var appliedSubDisambiguation by remember(initialItem.id, isUsingMpv) { mutableStateOf(false) }
    var telemetry by remember(initialItem.id) {
        mutableStateOf(
            LiveMediaTelemetry(
                resolutionTag = initialItem.resolutionLabel.orEmpty(),
                hdrTag = initialItem.hdrLabel.orEmpty(),
                videoCodec = when {
                    isExternal -> "Local File / Stream"
                    isOffline -> "Offline Local · FFmpeg"
                    isSmb -> "SMB Direct · FFmpeg"
                    else -> "Hardware + FFmpeg"
                },
                audioCodec = initialItem.audioLabel.orEmpty()
            )
        )
    }
    var videoWidth by remember { mutableIntStateOf(16) }
    var videoHeight by remember { mutableIntStateOf(9) }

    // Session-persistent preferences kept across consecutive episodes
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var resizeModeIndex by remember { mutableIntStateOf(0) }
    var isLandscape by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var showHud by remember { mutableStateOf(true) }
    var hudInteractionTick by remember { mutableIntStateOf(0) }
    var drawerTab by remember(initialItem.id) { mutableStateOf<PlayerDrawerTab?>(null) }
    var trackSubTab by remember { mutableIntStateOf(0) }

    // In-player Episodes Drawer state (cached across consecutive episodes of the same series)
    val activeSeriesId = (jfItem ?: initialItem.jellyfinItem)?.seriesId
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
    val seriesIdentityKey = remember(
        isOffline,
        isSmb,
        activeSeriesId,
        initialItem.smbSeriesKey,
        initialItem.seriesName,
        initialItem.id
    ) {
        when {
            isOffline -> "offline:${initialItem.seriesName?.trim()?.lowercase().orEmpty()}"
            isSmb -> "smb:${initialItem.smbSeriesKey ?: initialItem.seriesName?.trim()?.lowercase().orEmpty()}"
            !activeSeriesId.isNullOrBlank() -> "jf:$activeSeriesId"
            else -> "item:${initialItem.id}"
        }
    }
    var episodeSeasons by remember(seriesIdentityKey) {
        mutableStateOf<List<Pair<String, String>>>(emptyList())
    }
    var selectedEpisodeSeasonKey by remember(seriesIdentityKey) {
        mutableStateOf<String?>(null)
    }
    var episodesBySeasonMap by remember(seriesIdentityKey) {
        mutableStateOf<Map<String, List<UnifiedMediaItem>>>(emptyMap())
    }
    var isLoadingEpisodes by remember(seriesIdentityKey) { mutableStateOf(false) }
    var episodesError by remember(seriesIdentityKey) { mutableStateOf<String?>(null) }
    var episodesReloadTick by remember(seriesIdentityKey) { mutableIntStateOf(0) }
    var lastHandledReloadTick by remember(seriesIdentityKey) { mutableIntStateOf(0) }
    var lastSyncedEpisodeIdForDrawer by remember(seriesIdentityKey) { mutableStateOf<String?>(null) }
    var pausedByEpisodesDrawer by remember(initialItem.id) { mutableStateOf(false) }
    var previousDrawerTab by remember(initialItem.id) { mutableStateOf<PlayerDrawerTab?>(null) }
    var showElapsedTime by remember { mutableStateOf(false) }
    var toastLabel by remember { mutableStateOf<String?>(null) }
    var lastLoadedItemId by remember { mutableStateOf<String?>(null) }

    val skipBackSeconds = playbackPreferences.skipBackSeconds.coerceIn(5, 60)
    val skipForwardSeconds = playbackPreferences.skipForwardSeconds.coerceIn(5, 60)

    // Sleep timer state
    var sleepOption by remember { mutableStateOf(SleepTimerOption.OFF) }
    var sleepEndMs by remember { mutableLongStateOf(0L) }
    var sleepRemainingMin by remember { mutableIntStateOf(0) }

    // Playback state (per-episode values keyed on initialItem.id)
    val initialStartPosMs = remember(initialItem.id, startFromBeginning, startPositionMsOverride) {
        when {
            startPositionMsOverride != null && startPositionMsOverride >= 0L -> startPositionMsOverride
            !startFromBeginning && !initialItem.isPlayed && initialItem.playbackPositionSeconds > 10 ->
                initialItem.playbackPositionSeconds * 1000L
            else -> 0L
        }
    }
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var positionMs by remember(initialItem.id) { mutableLongStateOf(initialStartPosMs) }
    var bufferedMs by remember(initialItem.id) { mutableLongStateOf(0L) }
    var durationMs by remember(initialItem.id) { mutableLongStateOf(initialItem.runtimeSeconds * 1000L) }
    var isScrubbing by remember(initialItem.id) { mutableStateOf(false) }
    var scrubPositionMs by remember(initialItem.id) { mutableLongStateOf(0L) }
    var scrubOriginMs by remember(initialItem.id) { mutableLongStateOf(0L) }
    var scrubStreakCount by remember(initialItem.id) { mutableIntStateOf(0) }
    var scrubLastDir by remember(initialItem.id) { mutableIntStateOf(0) }
    var scrubLastEventMs by remember(initialItem.id) { mutableLongStateOf(0L) }
    var scrubStepLabel by remember(initialItem.id) { mutableStateOf("") }
    var scrubCommitJob by remember { mutableStateOf<Job?>(null) }
    var lastOpenedDrawerTab by remember(initialItem.id) { mutableStateOf<PlayerDrawerTab?>(null) }
    var pendingFocusTimeline by remember(initialItem.id) { mutableStateOf(false) }
    var dismissedSkipSegmentKey by remember(initialItem.id) { mutableStateOf<String?>(null) }
    var skipPillFocused by remember(initialItem.id) { mutableStateOf(false) }
    var upNextFocused by remember(initialItem.id) { mutableStateOf(false) }
    var sleepEndedPlayback by remember(initialItem.id) { mutableStateOf(false) }
    var completionExitTriggered by remember(initialItem.id) { mutableStateOf(false) }
    var playerError by remember(initialItem.id) { mutableStateOf<String?>(null) }

    // Per-episode atomic snapshots so DisposableEffect(initialItem.id) flushes THIS episode's exact metadata on switch
    val latestPositionRef = remember(initialItem.id) { AtomicLong(initialStartPosMs) }
    val latestDurationRef = remember(initialItem.id) { AtomicLong(initialItem.runtimeSeconds * 1000L) }
    val itemJfRef = remember(initialItem.id) { AtomicReference(initialItem.jellyfinItem) }
    val itemMediaSourceIdRef = remember(initialItem.id) {
        AtomicReference(initialItem.jellyfinItem?.primaryMediaSource?.id?.takeIf { it.isNotBlank() } ?: initialItem.jellyfinItem?.id)
    }
    val itemPlaySessionIdRef = remember(initialItem.id) { AtomicReference<String?>(null) }
    val itemWasTranscodingRef = remember(initialItem.id) { AtomicBoolean(false) }

    // Volume & Brightness state
    val maxMusicVol = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }
    var volumeFraction by remember {
        mutableFloatStateOf(
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxMusicVol.toFloat()
        )
    }
    var brightnessLevel by remember { mutableFloatStateOf(0.65f) }
    var showVolumePill by remember { mutableStateOf(false) }
    var showBrightnessPill by remember { mutableStateOf(false) }
    var pillHideTick by remember { mutableIntStateOf(0) }

    var seekBadgeText by remember { mutableStateOf<String?>(null) }
    var seekBadgeOnLeft by remember { mutableStateOf(false) }

    val resizeModes = listOf(
        AspectRatioFrameLayout.RESIZE_MODE_FIT to "Fit",
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "Zoom",
        AspectRatioFrameLayout.RESIZE_MODE_FILL to "Fill"
    )
    val currentResizeMode = resizeModes[resizeModeIndex].first
    val currentResizeLabel = resizeModes[resizeModeIndex].second

    fun applyVolumeFraction(nextFraction: Float) {
        val clamped = nextFraction.coerceIn(0f, 1f)
        volumeFraction = clamped
        val targetVol = (clamped * maxMusicVol).toInt().coerceIn(0, maxMusicVol)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
        showVolumePill = true
        showBrightnessPill = false
        pillHideTick++
        hudInteractionTick++
    }

    fun applyBrightnessFraction(nextFraction: Float) {
        val clamped = nextFraction.coerceIn(0.05f, 1f)
        brightnessLevel = clamped
        activity?.window?.let { win ->
            val lp = win.attributes
            lp.screenBrightness = clamped
            win.attributes = lp
        }
        showBrightnessPill = true
        showVolumePill = false
        pillHideTick++
        hudInteractionTick++
    }

    fun cancelTvTimelineScrub() {
        scrubCommitJob?.cancel()
        scrubCommitJob = null
        isScrubbing = false
        scrubPositionMs = positionMs
        scrubStreakCount = 0
        scrubLastDir = 0
        scrubStepLabel = ""
        hudInteractionTick++
    }

    // Cancel any pending scrub debounce if item changes or player leaves composition
    DisposableEffect(initialItem.id) {
        onDispose {
            scrubCommitJob?.cancel()
            scrubCommitJob = null
        }
    }

    // Track PiP availability on MainActivity
    DisposableEffect(mainActivity) {
        mainActivity?.isPlayerActiveForPip = true
        onDispose { mainActivity?.isPlayerActiveForPip = false }
    }

    LaunchedEffect(isInPipMode) {
        if (isInPipMode) {
            showHud = false
            drawerTab = null
            showVolumePill = false
            showBrightnessPill = false
        }
    }

    // Hydrate Jellyfin streams/logo/media segments OR ensure SMB record exists & lazily fetch missing transparent title logo
    LaunchedEffect(initialItem.id) {
        if (!isExternal && !isOffline && !isSmb && jellyfinSession != null && initialItem.jellyfinItem != null) {
            val auth = JellyfinClient.authHeader(jellyfinSession.deviceId, jellyfinSession.accessToken)
            val service = JellyfinClient.createService(jellyfinSession.serverUrl)
            runCatching {
                val full = service.getItemDetail(auth, jellyfinSession.userId, initialItem.jellyfinItem.id)
                jfItem = full
                if (!detectedDvProfile5 && DisplayHdrCapabilitiesHelper.itemHasDolbyVisionProfile5(full)) {
                    detectedDvProfile5 = true
                }
                if (resolvedLogoUrl.isBlank()) {
                    resolvedLogoUrl = JellyfinClient.logoUrl(jellyfinSession, full)
                    logoLoadFailed = false
                }
                if (selectedServerAudioIndex == null) {
                    val prefAudio = effectivePreferredAudioLang
                    val prefAudioIso2 = LanguageCatalog.toIso2(prefAudio)
                    selectedServerAudioIndex = full.audioStreams.firstOrNull {
                        prefAudio != "auto" && (
                            it.language.equals(prefAudio, ignoreCase = true) ||
                                (prefAudioIso2 != null && it.language.equals(prefAudioIso2, ignoreCase = true))
                            )
                    }?.index
                        ?: full.audioStreams.firstOrNull { it.isDefault }?.index
                        ?: full.audioStreams.firstOrNull()?.index
                }
                if (full.runtimeSeconds > 0) {
                    durationMs = full.runtimeSeconds * 1000L
                    latestDurationRef.set(durationMs)
                }
            }
            runCatching {
                val segResp = service.getMediaSegments(auth, initialItem.jellyfinItem.id)
                serverSegments = segResp.items
            }
        } else if (isSmb && initialItem.smbShare != null && initialItem.smbRelativePath != null) {
            val existing = smbDb.getMediaById(initialItem.id)
            if (existing == null) {
                val fileName = initialItem.smbRelativePath.substringAfterLast('\\').substringAfterLast('/')
                smbDb.upsertMediaItem(
                    SmbMediaRecord(
                        id = initialItem.id,
                        shareId = initialItem.smbShare.id,
                        relativePath = initialItem.smbRelativePath,
                        fileName = fileName,
                        title = initialItem.name,
                        mediaType = initialItem.type,
                        seriesKey = initialItem.smbSeriesKey,
                        seriesTitle = initialItem.seriesName,
                        seasonNumber = initialItem.seasonNumber,
                        episodeNumber = initialItem.episodeNumber,
                        posterUrl = initialItem.posterUrl.ifBlank { null },
                        backdropUrl = initialItem.backdropUrl.ifBlank { null },
                        logoUrl = initialItem.logoUrl.ifBlank { null }
                    )
                )
            } else if (resolvedLogoUrl.isBlank() && !existing.logoUrl.isNullOrBlank()) {
                resolvedLogoUrl = existing.logoUrl
            }

            if (resolvedLogoUrl.isBlank()) {
                val isEp = initialItem.type == "Episode" || !initialItem.seriesName.isNullOrBlank()
                val queryTitle = initialItem.seriesName ?: initialItem.name
                val meta = if (isEp) {
                    OpenMetadataClient.resolveSeries(queryTitle, initialItem.productionYear)
                } else {
                    OpenMetadataClient.resolveMovie(queryTitle, initialItem.productionYear)
                }
                val fetchedLogo = meta?.logoUrl
                if (!fetchedLogo.isNullOrBlank()) {
                    resolvedLogoUrl = fetchedLogo
                    logoLoadFailed = false
                    if (!initialItem.smbSeriesKey.isNullOrBlank()) {
                        smbDb.updateSeriesLogoUrl(initialItem.smbSeriesKey, fetchedLogo)
                    } else {
                        smbDb.updateLogoUrl(initialItem.id, fetchedLogo)
                    }
                }
            }
        }
    }

    var exitRequested by remember { mutableStateOf(false) }

    // Immersive landscape fullscreen + keep screen awake (skip orientation/brightness overrides on TV)
    DisposableEffect(activity, isLandscape, isInPipMode, isTv, exitRequested) {
        val win = activity?.window
        if (activity != null && win != null && !isInPipMode && !exitRequested) {
            if (!isTv) {
                activity.requestedOrientation = if (isLandscape) {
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
        onDispose {
            restoreNonPlayerWindow(activity, isTv)
        }
    }

    // Build All-Codec Media3 ExoPlayer sharing JellyfinClient's single OkHttp connection pool
    val exoPlayer = remember(
        context,
        isTv,
        preferExtensionDecoders,
        fallbackDvToHevc,
        audioPassthroughMode,
        runtimeForceStereoPcm,
        hdmiAudioSummary,
        jellyfinSession?.accessToken,
        jellyfinSession?.deviceId
    ) {
        val effectiveExtensionMode = when {
            runtimeForceStereoPcm && preferExtensionDecoders ->
                DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            audioPassthroughMode.equals("force", ignoreCase = true) ->
                DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            preferExtensionDecoders ->
                DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            else ->
                DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
        }
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return HdmiAudioCapabilitiesHelper.buildAudioSink(
                    context = context,
                    mode = audioPassthroughMode,
                    enableFloatOutput = enableFloatOutput,
                    enableAudioTrackPlaybackParams = enableAudioTrackPlaybackParams,
                    forceStereoPcm = runtimeForceStereoPcm,
                    hdmiCaps = hdmiAudioSummary
                )
            }

            override fun buildTextRenderers(
                context: Context,
                output: TextOutput,
                outputLooper: Looper,
                extensionRendererMode: Int,
                out: ArrayList<Renderer>
            ) {
                val startIdx = out.size
                super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, out)
                for (i in startIdx until out.size) {
                    (out[i] as? TextRenderer)?.experimentalSetLegacyDecodingEnabled(true)
                    out[i] = OffsetTextRenderer(out[i]) { subtitleOffsetRef.get() }
                }
            }
        }
            .setMediaCodecSelector(DolbyVisionFallbackCodecSelector(fallbackDvToHevc))
            .setExtensionRendererMode(effectiveExtensionMode)
            .setEnableDecoderFallback(true)
            .setAllowedVideoJoiningTimeMs(5_000L)

        val streamingOkHttp = JellyfinClient.newHttpClientBuilder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .apply {
                if (jellyfinSession != null) {
                    val targetHost = runCatching { Uri.parse(jellyfinSession.serverUrl).host }.getOrNull()
                    val headers = JellyfinClient.httpHeaders(jellyfinSession)
                    addInterceptor { chain ->
                        val req = chain.request()
                        val shouldAttachAuth = targetHost.isNullOrBlank() ||
                            req.url.host.equals(targetHost, ignoreCase = true)
                        val nextReq = if (shouldAttachAuth) {
                            req.newBuilder().apply {
                                headers.forEach { (k, v) -> header(k, v) }
                            }.build()
                        } else {
                            req
                        }
                        chain.proceed(nextReq)
                    }
                }
            }
            .build()

        val okHttpFactory = OkHttpDataSource.Factory(streamingOkHttp)
            .setUserAgent("NotJustFin-Android")
        @Suppress("DEPRECATION")
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .experimentalSetTextTrackTranscodingEnabled(false)
        @Suppress("DEPRECATION")
        val mediaSourceFactory = DefaultMediaSourceFactory(
            DefaultDataSource.Factory(context, okHttpFactory),
            extractorsFactory
        ).experimentalParseSubtitlesDuringExtraction(false)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ if (isTv) 15_000 else 20_000,
                /* maxBufferMs = */ if (isTv) 35_000 else 60_000,
                /* bufferForPlaybackMs = */ 2_000,
                /* bufferForPlaybackAfterRebufferMs = */ 4_000
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(true)
            .build().apply {
                playWhenReady = true
            }
    }

    // Apply default + per-series remembered audio & subtitle language preferences for each item
    LaunchedEffect(exoPlayer, initialItem.id, effectivePreferredAudioLang, effectivePreferredSubLang) {
        val prefAudioIso = LanguageCatalog.toIso2(effectivePreferredAudioLang)
        val prefSubIso = LanguageCatalog.toIso2(effectivePreferredSubLang)
        val builder = exoPlayer.trackSelectionParameters.buildUpon()
        if (prefAudioIso != null) {
            builder.setPreferredAudioLanguage(prefAudioIso)
        }
        if (selectedExternalSubIndex == null && pickedLocalSub == null) {
            if (effectivePreferredSubLang == "off") {
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            } else if (prefSubIso != null) {
                builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                builder.setPreferredTextLanguage(prefSubIso)
            }
        }
        exoPlayer.trackSelectionParameters = builder.build()
    }

    val pickLocalSubtitleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val result = LocalSubtitleImporter.importFromUri(context, uri)
            withContext(Dispatchers.Main) {
                result.onSuccess { imported ->
                    pickedLocalSub = imported
                    selectedExternalSubIndex = null
                    if (isUsingMpv) {
                        mpvController?.addAndSelectExternalSubtitle(imported.localPath, imported.displayName)
                    } else {
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .build()
                    }
                    toastLabel = "Loaded subtitle: ${imported.displayName}"
                    drawerTab = null
                }.onFailure { err ->
                    toastLabel = "Could not load subtitle: ${err.message ?: "unsupported file"}"
                }
            }
        }
    }

    LaunchedEffect(exoPlayer, playbackPreferences.audioBoostDb, isPlaying, activeCompressedPassthrough) {
        val effectiveBoostDb = if (activeCompressedPassthrough) 0 else playbackPreferences.audioBoostDb
        audioBoostController.applyBoost(exoPlayer.audioSessionId, effectiveBoostDb)
    }

    DisposableEffect(lifecycleOwner, exoPlayer, isInPipMode, isUsingMpv) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !isInPipMode) {
                if (isUsingMpv) {
                    latestMpvController.get()?.pause()
                } else {
                    exoPlayer.pause()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val effectiveProfile = if (!isExternal && !isOffline && !isSmb && directPlayOnly) StreamProfile.DIRECT else streamProfile
    val latestDirectPlayOnly by rememberUpdatedState(directPlayOnly)
    val latestEffectiveProfile by rememberUpdatedState(effectiveProfile)
    val latestJfItem by rememberUpdatedState(jfItem ?: initialItem.jellyfinItem)
    val latestSelectedExternalSubIndex by rememberUpdatedState(selectedExternalSubIndex)
    val latestDisableSmbExternalSubs by rememberUpdatedState(disableSmbExternalSubs)
    val latestSmbExternalSubs by rememberUpdatedState(smbExternalSubs)
    val latestPlaySessionId by rememberUpdatedState(activePlaySessionId)
    val latestMediaSourceId by rememberUpdatedState(activeMediaSourceId)
    val latestJellyfinSession by rememberUpdatedState(jellyfinSession)
    val latestExoPlayer by rememberUpdatedState(exoPlayer)
    val latestAudioPassthroughMode by rememberUpdatedState(audioPassthroughMode)
    val latestFallbackDvToHevc by rememberUpdatedState(fallbackDvToHevc)
    val latestDetectedDvProfile5 by rememberUpdatedState(detectedDvProfile5)
    val latestIsDolbyVisionItem by rememberUpdatedState(isDolbyVisionItem)
    val latestRuntimeForceDvToHevc by rememberUpdatedState(runtimeForceDvToHevc)
    val latestRuntimeForceStereoPcm by rememberUpdatedState(runtimeForceStereoPcm)
    val latestPreferExtensionDecoders by rememberUpdatedState(preferExtensionDecoders)
    val latestPlaybackPreferences by rememberUpdatedState(playbackPreferences)
    val latestIsUsingMpv by rememberUpdatedState(isUsingMpv)
    val latestMpvFallbackTriggered by rememberUpdatedState(mpvFallbackTriggered)
    val latestIsSyncPlayActive by rememberUpdatedState(isSyncPlayActive)
    val hlsAudioKey = if (!isExternal && !isOffline && !isSmb && effectiveProfile.isHls) selectedServerAudioIndex else null

    // Unified active-engine transport helpers
    fun currentActivePositionMs(): Long {
        return if (latestIsUsingMpv) {
            latestMpvController.get()?.currentPositionMs()?.coerceAtLeast(0L) ?: positionMs
        } else {
            runCatching { latestExoPlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(positionMs)
        }
    }

    fun currentActiveDurationMs(): Long {
        return if (latestIsUsingMpv) {
            latestMpvController.get()?.currentDurationMs()?.coerceAtLeast(0L) ?: durationMs
        } else {
            runCatching { latestExoPlayer.duration.coerceAtLeast(0L) }.getOrDefault(durationMs)
        }
    }

    fun isActivePlaying(): Boolean {
        return if (latestIsUsingMpv) {
            latestMpvController.get()?.isCurrentlyPlaying() ?: isPlaying
        } else {
            runCatching { latestExoPlayer.isPlaying }.getOrDefault(isPlaying)
        }
    }

    fun playActivePlayer(emitSyncPlay: Boolean = true) {
        if (latestIsUsingMpv) {
            latestMpvController.get()?.play()
        } else {
            latestExoPlayer.play()
        }
        if (emitSyncPlay && latestIsSyncPlayActive) {
            SyncPlayManager.sendUnpause(latestJellyfinSession)
        }
    }

    fun pauseActivePlayer(emitSyncPlay: Boolean = true) {
        if (latestIsUsingMpv) {
            latestMpvController.get()?.pause()
        } else {
            latestExoPlayer.pause()
        }
        if (emitSyncPlay && latestIsSyncPlayActive) {
            SyncPlayManager.sendPause(latestJellyfinSession)
        }
    }

    fun toggleActivePlayPause() {
        val wasPlaying = isActivePlaying()
        if (wasPlaying) {
            pauseActivePlayer(emitSyncPlay = true)
        } else {
            playActivePlayer(emitSyncPlay = true)
        }
    }

    fun seekActivePlayer(targetMs: Long, emitSyncPlay: Boolean = true) {
        val clamped = targetMs.coerceAtLeast(0L)
        if (latestIsUsingMpv) {
            latestMpvController.get()?.seekTo(clamped)
        } else {
            latestExoPlayer.seekTo(clamped)
        }
        if (emitSyncPlay && latestIsSyncPlayActive) {
            SyncPlayManager.sendSeek(latestJellyfinSession, clamped)
        }
    }

    fun switchToBuiltInMpv(reason: String, showToast: Boolean = true) {
        val capturedPos = maxOf(
            runCatching { latestExoPlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L),
            latestPositionRef.get(),
            positionMs
        )
        if (capturedPos > 0L) {
            latestPositionRef.set(capturedPos)
            positionMs = capturedPos
        }
        runCatching {
            latestExoPlayer.playWhenReady = false
            latestExoPlayer.stop()
            latestExoPlayer.clearMediaItems()
        }
        activeCompressedPassthrough = false
        playerError = null
        playerErrorDetail = null
        autoRetryCount = 0
        isBuffering = true
        mpvFallbackReason = reason
        mpvFallbackTriggered = true
        if (showToast) {
            toastLabel = "Built-in MPV · $reason"
        }
    }

    val externalPlayerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val returnedMs = ExternalPlayerLauncher.extractReturnedPositionMs(result.data)
        if (returnedMs != null && returnedMs > 0L) {
            seekActivePlayer(returnedMs)
            positionMs = returnedMs
            latestPositionRef.set(returnedMs)
            onExternalPlaybackProgress(initialItem, returnedMs)
            toastLabel = "Synced position from external player"
        }
    }

    fun launchInExternalPlayer() {
        val livePos = maxOf(
            currentActivePositionMs(),
            latestPositionRef.get(),
            positionMs
        ).coerceAtLeast(0L)
        // Pause active engine so Android Audio Focus is abandoned cleanly
        if (isUsingMpv) {
            latestMpvController.get()?.pause()
        } else {
            exoPlayer.playWhenReady = false
            exoPlayer.pause()
        }
        latestPositionRef.set(livePos)
        drawerTab = null
        scope.launch {
            val itemForExternal = initialItem.copy(jellyfinItem = jfItem ?: initialItem.jellyfinItem)
            val resolved = ExternalPlayerLauncher.resolveSpec(
                context = context,
                jellyfinSession = jellyfinSession,
                item = itemForExternal,
                overridePositionMs = livePos
            )
            resolved.onSuccess { spec ->
                val baseIntent = ExternalPlayerLauncher.buildIntent(spec)
                if (!ExternalPlayerLauncher.hasCompatiblePlayer(context, baseIntent)) {
                    toastLabel = "No external video player installed (install VLC, mpv, or Kodi)"
                    return@onSuccess
                }
                val launched = runCatching {
                    externalPlayerLauncher.launch(ExternalPlayerLauncher.buildChooserIntent(spec))
                    true
                }.getOrDefault(false)
                toastLabel = if (launched) {
                    "Opening in external player..."
                } else {
                    "Could not open external player"
                }
            }.onFailure { err ->
                toastLabel = err.message ?: "Unable to prepare external playback"
            }
        }
    }

    // Keep THIS episode's own atomic snapshots synced without leaking into other episodes during transitions
    LaunchedEffect(initialItem.id, jfItem, activeMediaSourceId, activePlaySessionId, effectiveProfile) {
        itemJfRef.set(jfItem ?: initialItem.jellyfinItem)
        itemMediaSourceIdRef.set(activeMediaSourceId)
        itemPlaySessionIdRef.set(activePlaySessionId)
        itemWasTranscodingRef.set(effectiveProfile.isHls)
    }

    // Embedded Built-in MPV Controller lifecycle (created only while MPV engine is active)
    val mpvStereoDownmix = runtimeForceStereoPcm ||
        HdmiAudioCapabilitiesHelper.shouldUseStereoPcm(audioPassthroughMode, hdmiAudioSummary, runtimeForceStereoPcm)
    DisposableEffect(isUsingMpv, initialItem.id, enableMpvToneMapping, isTv, mpvStereoDownmix) {
        if (!isUsingMpv) {
            latestMpvController.set(null)
            mpvController = null
            onDispose { }
        } else {
            // Release ExoPlayer audio focus & hardware decoder slot before initializing libmpv
            runCatching {
                exoPlayer.playWhenReady = false
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
            }
            activeCompressedPassthrough = false
            val controller = MpvPlayerController(
                context = context,
                displayCaps = displayHdrCaps,
                forceToneMapping = enableMpvToneMapping,
                isTv = isTv,
                forceStereoDownmix = mpvStereoDownmix,
                onStateChanged = { nextState -> mpvState = nextState }
            )
            controller.initialize()
            mpvController = controller
            latestMpvController.set(controller)
            onDispose {
                val capPos = controller.currentPositionMs()
                val capDur = controller.currentDurationMs()
                if (capPos > 0L) latestPositionRef.set(capPos)
                if (capDur > 0L) latestDurationRef.set(capDur)
                controller.release()
                SmbProxyForegroundService.unregisterInAppStream(activeInAppSmbProxyUrlRef.getAndSet(null))
                if (latestMpvController.get() === controller) {
                    latestMpvController.set(null)
                }
                if (mpvController === controller) {
                    mpvController = null
                }
            }
        }
    }

    // Load media into Built-in MPV when MPV engine is active
    LaunchedEffect(
        mpvController,
        isUsingMpv,
        initialItem.id,
        effectiveProfile,
        hlsAudioKey,
        disableSmbExternalSubs,
        retryCounter
    ) {
        val ctrl = mpvController
        if (!isUsingMpv || ctrl == null) return@LaunchedEffect

        val isEpisodeSwitch = lastLoadedItemId != initialItem.id
        lastLoadedItemId = initialItem.id
        playerError = null
        playerErrorDetail = null
        isBuffering = true
        isPlaybackEnded = false

        val resumeTarget = if (isEpisodeSwitch) {
            initialStartPosMs
        } else {
            maxOf(
                ctrl.currentPositionMs().coerceAtLeast(0L),
                latestPositionRef.get().coerceAtLeast(0L),
                positionMs.coerceAtLeast(0L)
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
                        isBuffering = false
                        playerError = "Could not read local video file descriptor for Built-in MPV."
                        return@LaunchedEffect
                    }
                }
                val extSubs = buildList {
                    pickedLocalSub?.takeIf { File(it.localPath).exists() }?.let { picked ->
                        add(picked.localPath to picked.displayName)
                    }
                }
                ctrl.loadMedia(
                    url = mpvUrl,
                    startPositionMs = resumeTarget,
                    externalSubtitles = extSubs,
                    preferences = effectivePlaybackPreferences,
                    speed = playbackSpeed,
                    resizeModeIndex = resizeModeIndex,
                    subtitleDelayMs = subtitleOffsetMs,
                    audioDelayMs = audioOffsetMs
                )
            }

            isOffline -> {
                val localPath = initialItem.localFilePath
                val videoFile = localPath?.let { File(it) }
                if (videoFile == null || !videoFile.exists()) {
                    isBuffering = false
                    playerError = "Downloaded video file could not be found on this device."
                    return@LaunchedEffect
                }
                val extSubs = buildList {
                    val subPath = initialItem.localSubtitlePath
                    if (!subPath.isNullOrBlank() && File(subPath).exists()) {
                        add(subPath to "Downloaded Subtitle")
                    }
                    pickedLocalSub?.takeIf { File(it.localPath).exists() }?.let { picked ->
                        add(picked.localPath to picked.displayName)
                    }
                }
                ctrl.loadMedia(
                    url = videoFile.absolutePath,
                    startPositionMs = resumeTarget,
                    externalSubtitles = extSubs,
                    preferences = effectivePlaybackPreferences,
                    speed = playbackSpeed,
                    resizeModeIndex = resizeModeIndex,
                    subtitleDelayMs = subtitleOffsetMs,
                    audioDelayMs = audioOffsetMs
                )
            }

            isSmb -> {
                val share = initialItem.smbShare
                val relPath = initialItem.smbRelativePath
                if (share == null || relPath.isNullOrBlank()) {
                    isBuffering = false
                    playerError = "SMB share credentials or file path are missing for this video."
                    return@LaunchedEffect
                }
                val cachedSubs = if (disableSmbExternalSubs) {
                    emptyList()
                } else {
                    withContext(Dispatchers.IO) {
                        SmbClientManager.findAndCacheSiblingSubtitles(context, share, relPath)
                            .filter { it.localFile.exists() && it.localFile.length() > 0L }
                    }
                }
                smbExternalSubs = cachedSubs
                val proxyUrl = runCatching {
                    withContext(Dispatchers.IO) {
                        SmbProxyForegroundService.registerInAppStream(share, relPath)
                    }
                }.getOrElse { err ->
                    isBuffering = false
                    playerError = "Could not open SMB stream in Built-in MPV (${err.message ?: "connection error"})."
                    return@LaunchedEffect
                }
                activeInAppSmbProxyUrlRef.set(proxyUrl)
                val smbSubsForMpv = buildList {
                    cachedSubs.forEach { add(it.localFile.absolutePath to it.label) }
                    pickedLocalSub?.takeIf { File(it.localPath).exists() }?.let { picked ->
                        add(picked.localPath to picked.displayName)
                    }
                }
                ctrl.loadMedia(
                    url = proxyUrl,
                    startPositionMs = resumeTarget,
                    externalSubtitles = smbSubsForMpv,
                    preferences = effectivePlaybackPreferences,
                    speed = playbackSpeed,
                    resizeModeIndex = resizeModeIndex,
                    subtitleDelayMs = subtitleOffsetMs,
                    audioDelayMs = audioOffsetMs
                )
            }

            else -> {
                val sess = jellyfinSession
                val currentJf = jfItem ?: initialItem.jellyfinItem
                if (sess == null || currentJf == null) {
                    isBuffering = false
                    playerError = "Jellyfin session unavailable."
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
                            audioStreamIndex = selectedServerAudioIndex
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
                        isBuffering = false
                        playerError = "No playable Jellyfin stream URL available."
                        return@LaunchedEffect
                    }
                    activeDirectEndpointLabel = chosen.first
                    resolvedUrl = chosen.second
                }

                activePlaySessionId = resolvedSessionId
                activeMediaSourceId = resolvedSourceId
                val extSubs = buildList {
                    val subIdx = selectedExternalSubIndex
                    if (subIdx != null) {
                        val subTrack = currentJf.subtitleStreams.firstOrNull { it.index == subIdx }
                        val subUrl = JellyfinClient.subtitleVttUrl(sess, currentJf, subIdx)
                        add(subUrl to (subTrack?.displayTitle ?: "Subtitles"))
                    }
                    pickedLocalSub?.takeIf { File(it.localPath).exists() }?.let { picked ->
                        add(picked.localPath to picked.displayName)
                    }
                }
                ctrl.loadMedia(
                    url = resolvedUrl,
                    headers = JellyfinClient.httpHeaders(sess),
                    startPositionMs = resumeTarget,
                    externalSubtitles = extSubs,
                    preferences = effectivePlaybackPreferences,
                    speed = playbackSpeed,
                    resizeModeIndex = resizeModeIndex,
                    subtitleDelayMs = subtitleOffsetMs,
                    audioDelayMs = audioOffsetMs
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

    // Sync live MPV playback state, tracks, telemetry, and TV frame-rate matching into shared PlayerScreen UI
    LaunchedEffect(isUsingMpv, mpvState) {
        if (!isUsingMpv) return@LaunchedEffect
        isBuffering = mpvState.isBuffering
        isPlaying = mpvState.isPlaying
        mainActivity?.isPlayerActiveForPip = mpvState.isPlaying
        if (!isScrubbing && mpvState.positionMs > 0L) {
            positionMs = mpvState.positionMs
        }
        if (mpvState.positionMs > 0L) latestPositionRef.set(mpvState.positionMs)
        if (mpvState.bufferedMs > 0L) bufferedMs = mpvState.bufferedMs
        if (mpvState.durationMs > 0L) {
            durationMs = mpvState.durationMs
            latestDurationRef.set(mpvState.durationMs)
        }
        if (mpvState.isEnded && !isPlaybackEnded) {
            if (sleepOption.endOfVideo) {
                sleepEndedPlayback = true
                mpvController?.pause()
                sleepOption = SleepTimerOption.OFF
            }
            isPlaybackEnded = true
            if (isTv) {
                PlaybackPersistenceCoordinator.removeWatchNextAsync(context, initialItem.id)
            }
        }
        if (!mpvState.errorMessage.isNullOrBlank()) {
            if (!isExternal && !isOffline && !isSmb &&
                !directPlayOnly && !effectiveProfile.isHls && !mpvHlsRecoveryTried
            ) {
                mpvHlsRecoveryTried = true
                mpvFallbackTriggered = false
                mpvFallbackReason = ""
                streamProfile = StreamProfile.HLS_1080
                playerError = null
                playerErrorDetail = null
                toastLabel = "Direct play unsupported on TV — switching to Jellyfin HLS"
            } else {
                playerError = mpvState.errorMessage
                playerErrorDetail = mpvState.errorDetail?.takeIf { it.isNotBlank() } ?: "Engine: Built-in MPV"
            }
        }

        val mt = mpvState.telemetry
        if (mt.width > 0 && mt.height > 0) {
            videoWidth = mt.width
            videoHeight = mt.height
            mainActivity?.activeVideoWidth = mt.width
            mainActivity?.activeVideoHeight = mt.height
        }
        if (isTv && playbackPreferences.tvAutoFrameRate && matchedDisplayHz == null && mt.frameRate > 15f) {
            val appliedHz = TvFrameRateMatcher.matchFrameRate(activity, mt.frameRate)
            if (appliedHz != null) {
                matchedDisplayHz = appliedHz
                toastLabel = String.format("Display matched: %.2f Hz", appliedHz)
            }
        }
        val finalRes = if (mt.width > 0 && mt.height > 0) {
            resolutionLabelFor(mt.width, mt.height)
        } else {
            initialItem.resolutionLabel.orEmpty()
        }
        val finalHdr = mt.hdrTag.ifBlank { initialItem.hdrLabel.orEmpty() }
        val finalAudio = mt.audioCodec.ifBlank { initialItem.audioLabel.orEmpty() }
        telemetry = LiveMediaTelemetry(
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
        embeddedAudioTracks = mpvState.audioTracks.map { t ->
            EmbeddedTrackOption(
                group = null,
                trackIndex = t.id,
                label = t.label,
                selected = t.selected,
                mpvTrackId = t.id,
                language = t.language,
                trackTitle = t.rawTitle
            )
        }
        embeddedSubtitleTracks = mpvState.subtitleTracks.map { t ->
            EmbeddedTrackOption(
                group = null,
                trackIndex = t.id,
                label = t.label,
                selected = t.selected,
                mpvTrackId = t.id,
                language = t.language,
                trackTitle = t.rawTitle
            )
        }
        if (isSmb && (finalRes.isNotBlank() || finalHdr.isNotBlank() || finalAudio.isNotBlank())) {
            scope.launch(Dispatchers.IO) {
                smbDb.updateTechSpecs(
                    itemId = initialItem.id,
                    resolution = finalRes.takeIf { it.isNotBlank() },
                    hdrFormat = finalHdr.takeIf { it.isNotBlank() },
                    audioFormat = finalAudio.takeIf { it.isNotBlank() }
                )
            }
        }
    }

    LaunchedEffect(mpvController, playbackSpeed) {
        mpvController?.setSpeed(playbackSpeed)
    }

    LaunchedEffect(mpvController, subtitleOffsetMs) {
        mpvController?.setSubtitleDelayMs(subtitleOffsetMs)
    }

    LaunchedEffect(mpvController, audioOffsetMs) {
        mpvController?.setAudioDelayMs(audioOffsetMs)
    }

    LaunchedEffect(mpvController, resizeModeIndex) {
        mpvController?.setResizeMode(resizeModeIndex)
    }

    LaunchedEffect(mpvController, effectivePlaybackPreferences) {
        mpvController?.applyPreferences(effectivePlaybackPreferences)
    }

    // Load Offline Local File, SMB2/SMB3 stream, OR Jellyfin Direct / Server-Negotiated HLS stream (ExoPlayer)
    LaunchedEffect(
        exoPlayer,
        isUsingMpv,
        initialItem.id,
        effectiveProfile,
        hlsAudioKey,
        selectedExternalSubIndex,
        pickedLocalSub,
        disableSmbExternalSubs,
        preferExtensionDecoders,
        directEndpointStage,
        retryCounter
    ) {
        if (isUsingMpv) return@LaunchedEffect
        activeInAppSmbProxyUrlRef.getAndSet(null)?.let { oldProxyUrl ->
            SmbProxyForegroundService.unregisterInAppStream(oldProxyUrl)
        }

        val isEpisodeSwitch = lastLoadedItemId != initialItem.id
        lastLoadedItemId = initialItem.id
        if (isEpisodeSwitch) {
            exoPlayer.stop()
            exoPlayer.clearMediaItems()
        }
        exoPlayer.playWhenReady = true

        playerError = null
        playerErrorDetail = null
        isBuffering = true
        isPlaybackEnded = false

        val resumeTarget = if (isEpisodeSwitch) {
            initialStartPosMs
        } else {
            maxOf(
                exoPlayer.currentPosition.coerceAtLeast(0L),
                latestPositionRef.get().coerceAtLeast(0L),
                positionMs.coerceAtLeast(0L)
            )
        }

        if (isExternal) {
            val extUri = initialItem.externalUri.orEmpty()
            val mediaBuilder = MediaItem.Builder().setUri(Uri.parse(extUri))
            pickedLocalSub?.let { picked ->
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
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .build()
                }
            }
            exoPlayer.setMediaItem(mediaBuilder.build())
            exoPlayer.prepare()
            if (resumeTarget > 2000L) exoPlayer.seekTo(resumeTarget)
            exoPlayer.setPlaybackSpeed(playbackSpeed)
        } else if (isOffline) {
            val localPath = initialItem.localFilePath
            val videoFile = localPath?.let { File(it) }
            if (videoFile == null || !videoFile.exists()) {
                isBuffering = false
                playerError = "Downloaded video file could not be found on this device."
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
                            .setSelectionFlags(if (pickedLocalSub == null) C.SELECTION_FLAG_DEFAULT else 0)
                            .build()
                    )
                }
            }
            pickedLocalSub?.let { picked ->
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
            }
            exoPlayer.setMediaItem(mediaBuilder.build())
            exoPlayer.prepare()
            if (resumeTarget > 2000L) exoPlayer.seekTo(resumeTarget)
            exoPlayer.setPlaybackSpeed(playbackSpeed)
        } else if (isSmb) {
            val share = initialItem.smbShare
            val relPath = initialItem.smbRelativePath
            if (share == null || relPath.isNullOrBlank()) {
                isBuffering = false
                playerError = "SMB share credentials or file path are missing for this video."
                return@LaunchedEffect
            }

            val cachedSubs = if (disableSmbExternalSubs) {
                emptyList()
            } else {
                SmbClientManager.findAndCacheSiblingSubtitles(context, share, relPath)
                    .filter { it.localFile.exists() && it.localFile.length() > 0L }
            }
            smbExternalSubs = cachedSubs

            val virtualUri = buildSmbVirtualUri(share.host, relPath)
            @Suppress("DEPRECATION")
            val smbExtractorsFactory = DefaultExtractorsFactory()
                .setConstantBitrateSeekingEnabled(true)
                .experimentalSetTextTrackTranscodingEnabled(false)

            val pickedSubForSmb = pickedLocalSub?.let { picked ->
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
                @Suppress("DEPRECATION")
                DefaultMediaSourceFactory(
                    DataSource.Factory { SmbAndLocalFileDataSource(share, relPath) },
                    smbExtractorsFactory
                )
                    .experimentalParseSubtitlesDuringExtraction(false)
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
            exoPlayer.setPlaybackSpeed(playbackSpeed)
        } else {
            val sess = jellyfinSession
            val currentJf = jfItem ?: initialItem.jellyfinItem
            if (sess == null || currentJf == null) {
                isBuffering = false
                playerError = "Jellyfin session unavailable."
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
                        audioStreamIndex = selectedServerAudioIndex
                    )
                }
                resolvedUrl = negotiated.url
                resolvedSessionId = negotiated.playSessionId
                resolvedSourceId = negotiated.mediaSourceId
            } else {
                resolvedSessionId = null
                resolvedSourceId = currentJf.primaryMediaSource?.id?.takeIf { it.isNotBlank() } ?: currentJf.id
                val candidates = JellyfinClient.directStreamUrls(sess, currentJf)
                val stageIdx = directEndpointStage.coerceIn(0, (candidates.size - 1).coerceAtLeast(0))
                val chosen = candidates.getOrNull(stageIdx)
                if (chosen == null) {
                    isBuffering = false
                    playerError = "No playable Jellyfin stream URL available."
                    return@LaunchedEffect
                }
                val (stageLabel, stageUrl) = chosen
                activeDirectEndpointLabel = stageLabel
                resolvedUrl = stageUrl
            }

            activePlaySessionId = resolvedSessionId
            activeMediaSourceId = resolvedSourceId

            val mediaBuilder = MediaItem.Builder().setUri(Uri.parse(resolvedUrl))
            if (effectiveProfile.isHls) {
                mediaBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
            }
            val jfSubConfigs = mutableListOf<MediaItem.SubtitleConfiguration>()
            val subIndex = selectedExternalSubIndex
            if (subIndex != null) {
                val subTrack = currentJf.subtitleStreams.firstOrNull { it.index == subIndex }
                val subUrl = JellyfinClient.subtitleVttUrl(sess, currentJf, subIndex)
                jfSubConfigs.add(
                    MediaItem.SubtitleConfiguration.Builder(Uri.parse(subUrl))
                        .setMimeType(MimeTypes.TEXT_VTT)
                        .setLanguage(subTrack?.language ?: "en")
                        .setLabel(subTrack?.displayTitle ?: "Subtitles")
                        .setSelectionFlags(if (pickedLocalSub == null) C.SELECTION_FLAG_DEFAULT else 0)
                        .build()
                )
            }
            pickedLocalSub?.let { picked ->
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
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .build()
            }

            exoPlayer.setMediaItem(mediaBuilder.build())
            exoPlayer.prepare()
            if (resumeTarget > 2000L) exoPlayer.seekTo(resumeTarget)
            exoPlayer.setPlaybackSpeed(playbackSpeed)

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

    LaunchedEffect(exoPlayer, playbackSpeed, activeCompressedPassthrough) {
        val effectiveRate = if (activeCompressedPassthrough) 1f else playbackSpeed
        exoPlayer.setPlaybackSpeed(effectiveRate)
    }

    LaunchedEffect(showHud, isPlaying, drawerTab, hudInteractionTick, isScrubbing) {
        if (showHud && isPlaying && drawerTab == null && !isScrubbing) {
            delay(if (isTv) 5500L else 3800L)
            showHud = false
        }
    }

    LaunchedEffect(seekBadgeText) {
        if (seekBadgeText != null) {
            delay(850)
            seekBadgeText = null
        }
    }

    LaunchedEffect(toastLabel) {
        if (toastLabel != null) {
            delay(1400)
            toastLabel = null
        }
    }

    LaunchedEffect(pillHideTick) {
        if (showVolumePill || showBrightnessPill) {
            delay(1500)
            showVolumePill = false
            showBrightnessPill = false
        }
    }

    LaunchedEffect(sleepOption, sleepEndMs) {
        if (sleepOption == SleepTimerOption.OFF || sleepOption.endOfVideo) {
            sleepRemainingMin = 0
            return@LaunchedEffect
        }
        while (sleepEndMs > 0L) {
            val leftMs = sleepEndMs - System.currentTimeMillis()
            if (leftMs <= 0L) {
                pauseActivePlayer()
                sleepOption = SleepTimerOption.OFF
                sleepEndMs = 0L
                sleepRemainingMin = 0
                toastLabel = "Sleep timer paused playback"
                break
            }
            sleepRemainingMin = ((leftMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
            delay(5_000)
        }
    }

    // Live 400ms scrubber updater + 10s Jellyfin OR local SMB watch progress saving (both ExoPlayer & MPV)
    LaunchedEffect(exoPlayer, isUsingMpv, initialItem.id) {
        var ticks = 0
        while (true) {
            delay(400)
            val livePos = currentActivePositionMs()
            val liveDur = currentActiveDurationMs()
            val livePlaying = isActivePlaying()
            if (!isUsingMpv) {
                if (!isScrubbing) {
                    positionMs = livePos
                }
                if (livePos > 0L) latestPositionRef.set(livePos)
                bufferedMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
                if (liveDur > 0L) {
                    durationMs = liveDur
                    latestDurationRef.set(liveDur)
                }
                isPlaying = livePlaying
                mainActivity?.isPlayerActiveForPip = livePlaying
            }
            volumeFraction = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxMusicVol.toFloat()

            ticks++
            if (!isExternal && ticks >= 25 && livePos > 0L) {
                ticks = 0
                val curDur = liveDur.coerceAtLeast(durationMs)
                if (isOffline) {
                    OfflineDownloadManager.updateOfflinePosition(context, initialItem.id, livePos, curDur)
                } else if (isSmb) {
                    launch(Dispatchers.IO) {
                        smbDb.updatePlaybackProgress(initialItem.id, livePos, curDur)
                    }
                } else if (jellyfinSession != null && jfItem != null) {
                    val currentJf = jfItem!!
                    runCatching {
                        val service = JellyfinClient.createService(jellyfinSession.serverUrl)
                        service.reportPlaybackProgress(
                            JellyfinClient.authHeader(jellyfinSession.deviceId, jellyfinSession.accessToken),
                            PlaybackProgressPayload(
                                itemId = currentJf.id,
                                mediaSourceId = activeMediaSourceId ?: currentJf.primaryMediaSource?.id?.takeIf { it.isNotBlank() } ?: currentJf.id,
                                positionTicks = livePos * 10_000L,
                                isPaused = !livePlaying,
                                playMethod = if (effectiveProfile.isHls) "Transcode" else "DirectStream",
                                playSessionId = activePlaySessionId
                            )
                        )
                    }
                }
            }
        }
    }

    // Trakt & Simkl live playback scrobbling (start / pause transitions; stop dispatched in PersistenceCoordinator)
    var hasSentStartScrobble by remember(initialItem.id) { mutableStateOf(false) }
    var prevScrobblePlaying by remember(initialItem.id) { mutableStateOf(false) }
    LaunchedEffect(initialItem.id, isPlaying, isBuffering) {
        if (isExternal) return@LaunchedEffect
        if (isPlaying && !isBuffering) {
            if (!hasSentStartScrobble || !prevScrobblePlaying) {
                hasSentStartScrobble = true
                prevScrobblePlaying = true
                ScrobbleManager.scrobblePlaybackEvent(
                    sessionManager = scrobbleSessionManager,
                    prefs = latestPlaybackPreferences,
                    item = initialItem,
                    action = "start",
                    positionMs = currentActivePositionMs(),
                    durationMs = currentActiveDurationMs()
                )
            }
        } else if (!isPlaying && hasSentStartScrobble && prevScrobblePlaying && !exitRequested && !isPlaybackEnded) {
            prevScrobblePlaying = false
            ScrobbleManager.scrobblePlaybackEvent(
                sessionManager = scrobbleSessionManager,
                prefs = latestPlaybackPreferences,
                item = initialItem,
                action = "pause",
                positionMs = currentActivePositionMs(),
                durationMs = currentActiveDurationMs()
            )
        }
    }

    // Jellyfin SyncPlay incoming command synchronization + buffering state feedback
    LaunchedEffect(isSyncPlayActive, initialItem.id) {
        if (!isSyncPlayActive) return@LaunchedEffect
        SyncPlayManager.remoteEvents.collect { evt ->
            if (evt is SyncPlayRemoteEvent.PlaybackCommand) {
                SyncPlayManager.markIncomingCommandApplied()
                when {
                    evt.command.equals("Pause", ignoreCase = true) ||
                        evt.command.equals("Stop", ignoreCase = true) -> {
                        pauseActivePlayer(emitSyncPlay = false)
                        if (evt.positionMs > 0L && SyncPlayManager.shouldSeekForDrift(currentActivePositionMs(), evt.positionMs)) {
                            seekActivePlayer(evt.positionMs, emitSyncPlay = false)
                            positionMs = evt.positionMs
                            latestPositionRef.set(evt.positionMs)
                        }
                        toastLabel = "SyncPlay · Paused"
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
                        if (SyncPlayManager.shouldSeekForDrift(currentActivePositionMs(), target)) {
                            seekActivePlayer(target, emitSyncPlay = false)
                            positionMs = target
                            latestPositionRef.set(target)
                        }
                        playActivePlayer(emitSyncPlay = false)
                        toastLabel = "SyncPlay · Playing"
                    }
                    evt.command.equals("Seek", ignoreCase = true) -> {
                        seekActivePlayer(evt.positionMs, emitSyncPlay = false)
                        positionMs = evt.positionMs
                        latestPositionRef.set(evt.positionMs)
                        toastLabel = "SyncPlay · Seeked"
                    }
                }
            }
        }
    }

    LaunchedEffect(isSyncPlayActive, isBuffering, initialItem.id) {
        if (!isSyncPlayActive) return@LaunchedEffect
        val playlistId = initialItem.jellyfinItem?.id ?: initialItem.id.removePrefix("jf:")
        SyncPlayManager.reportBufferingState(
            session = jellyfinSession,
            isBuffering = isBuffering,
            positionMs = currentActivePositionMs(),
            isPlaying = isActivePlaying(),
            playlistItemId = playlistId
        )
    }

    // Effect A (keyed on exoPlayer): owns ExoPlayer + AudioBoost teardown ONLY.
    // Captures live position & duration BEFORE release() so mid-playback rebuilds (e.g., toggling DV
    // fallback or HDMI passthrough) resume seamlessly at the exact second.
    DisposableEffect(exoPlayer) {
        onDispose {
            val capturedPos = runCatching { exoPlayer.currentPosition }.getOrDefault(0L)
            val capturedDur = runCatching { exoPlayer.duration }.getOrDefault(0L)
            if (capturedPos > 0L) latestPositionRef.set(capturedPos)
            if (capturedDur > 0L) latestDurationRef.set(capturedDur)
            audioBoostController.release()
            exoPlayer.release()
        }
    }

    // Effect B (keyed on exoPlayer + initialItem.id): attaches listener bound to THIS episode's state & refs.
    DisposableEffect(exoPlayer, initialItem.id) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    playerError = null
                    autoRetryCount = 0
                    isPlaybackEnded = false
                    if (exoPlayer.duration > 0L) {
                        durationMs = exoPlayer.duration
                        latestDurationRef.set(exoPlayer.duration)
                    }
                } else if (playbackState == Player.STATE_ENDED) {
                    val finalDur = maxOf(
                        exoPlayer.duration.coerceAtLeast(0L),
                        durationMs,
                        latestDurationRef.get()
                    )
                    if (finalDur > 0L) {
                        durationMs = finalDur
                        latestDurationRef.set(finalDur)
                        positionMs = finalDur
                        latestPositionRef.set(finalDur)
                    }
                    if (sleepOption.endOfVideo) {
                        sleepEndedPlayback = true
                        exoPlayer.pause()
                        sleepOption = SleepTimerOption.OFF
                    }
                    isPlaybackEnded = true
                    if (isTv) {
                        PlaybackPersistenceCoordinator.removeWatchNextAsync(context, initialItem.id)
                    }
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width
                    videoHeight = videoSize.height
                    mainActivity?.activeVideoWidth = videoSize.width
                    mainActivity?.activeVideoHeight = videoSize.height
                    val tag = resolutionLabelFor(videoSize.width, videoSize.height)
                    telemetry = telemetry.copy(
                        resolutionTag = tag.ifBlank { telemetry.resolutionTag },
                        dimensionsText = "${videoSize.width} × ${videoSize.height}"
                    )
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val audioList = mutableListOf<EmbeddedTrackOption>()
                val subList = mutableListOf<EmbeddedTrackOption>()
                var vCodec = telemetry.videoCodec
                var vRes = telemetry.resolutionTag
                var vDims = telemetry.dimensionsText
                var vHdr = telemetry.hdrTag
                var vFps = telemetry.frameRate
                var vBitrate = telemetry.videoBitrate
                var aCodec = ""
                var aChannels = ""
                var activeSubLabel = "Off"
                var hasAnyAudioGroup = false
                var hasAnySupportedAudio = false

                for (group in tracks.groups) {
                    when (group.type) {
                        C.TRACK_TYPE_VIDEO -> {
                            for (i in 0 until group.length) {
                                if (group.isTrackSelected(i)) {
                                    val fmt = group.getTrackFormat(i)
                                    val rawMime = fmt.sampleMimeType?.substringAfter("/")?.uppercase() ?: "VIDEO"
                                    val rawCodecs = fmt.codecs?.lowercase().orEmpty()
                                    vCodec = when {
                                        fmt.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION || rawCodecs.startsWith("dvhe") || rawCodecs.startsWith("dvh1") -> "Dolby Vision (HEVC)"
                                        rawMime.contains("HEVC") || rawMime.contains("H265") -> "HEVC (H.265)"
                                        rawMime.contains("AVC") || rawMime.contains("H264") -> "AVC (H.264)"
                                        rawMime.contains("AV01") -> "AV1"
                                        rawMime.contains("VP9") -> "VP9"
                                        else -> rawMime
                                    }
                                    val detectedHdr = when {
                                        fmt.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION || rawCodecs.startsWith("dvhe") || rawCodecs.startsWith("dvh1") -> "Dolby Vision"
                                        fmt.colorInfo?.colorTransfer == C.COLOR_TRANSFER_ST2084 -> "HDR10"
                                        fmt.colorInfo?.colorTransfer == C.COLOR_TRANSFER_HLG -> "HLG"
                                        else -> ""
                                    }
                                    if (detectedHdr.isNotBlank()) vHdr = detectedHdr
                                    if (fmt.width > 0 && fmt.height > 0) {
                                        vDims = "${fmt.width} × ${fmt.height}"
                                        vRes = resolutionLabelFor(fmt.width, fmt.height)
                                    }
                                    if (fmt.frameRate > 0f) {
                                        vFps = String.format("%.2f fps", fmt.frameRate)
                                        if (isTv && playbackPreferences.tvAutoFrameRate && matchedDisplayHz == null && fmt.frameRate > 15f) {
                                            val detectedFps = fmt.frameRate
                                            scope.launch(Dispatchers.Main) {
                                                val appliedHz = TvFrameRateMatcher.matchFrameRate(activity, detectedFps)
                                                if (appliedHz != null) {
                                                    matchedDisplayHz = appliedHz
                                                    toastLabel = String.format("Display matched: %.2f Hz", appliedHz)
                                                }
                                            }
                                        }
                                    }
                                    if (DisplayHdrCapabilitiesHelper.isDolbyVisionProfile5(fmt.codecs) &&
                                        !latestDetectedDvProfile5
                                    ) {
                                        detectedDvProfile5 = true
                                        if (!displaySupportsDv &&
                                            latestPlaybackPreferences.playerEngineMode.equals("auto", ignoreCase = true) &&
                                            !latestMpvFallbackTriggered
                                        ) {
                                            switchToBuiltInMpv("Dolby Vision Profile 5 GPU tone-mapping")
                                            return
                                        } else if (latestFallbackDvToHevc) {
                                            toastLabel = "Dolby Vision Profile 5 detected — using native decoder"
                                        }
                                    }
                                    if ((isSmb || isOffline) &&
                                        detectedHdr.isNotBlank() &&
                                        !displayHdrCaps.supportsAnyHdr &&
                                        latestPlaybackPreferences.playerEngineMode.equals("auto", ignoreCase = true) &&
                                        !latestMpvFallbackTriggered
                                    ) {
                                        switchToBuiltInMpv("On-device HDR→SDR GPU tone-mapping")
                                        return
                                    }
                                    if (fmt.bitrate > 0) {
                                        vBitrate = String.format("%.1f Mbps", fmt.bitrate / 1_000_000f)
                                    }
                                }
                            }
                        }

                        C.TRACK_TYPE_AUDIO -> {
                            hasAnyAudioGroup = true
                            for (i in 0 until group.length) {
                                val supported = group.isTrackSupported(i)
                                if (supported) hasAnySupportedAudio = true
                                val fmt = group.getTrackFormat(i)
                                val lang = fmt.language?.uppercase() ?: "Original"
                                val codec = formatAudioCodecLabel(fmt.sampleMimeType, fmt.codecs)
                                val ch = when (fmt.channelCount) {
                                    8 -> "7.1"
                                    6 -> "5.1"
                                    2 -> "Stereo"
                                    1 -> "Mono"
                                    else -> ""
                                }
                                val title = listOf(fmt.label ?: lang, codec, ch)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · ")
                                if (group.isTrackSelected(i)) {
                                    aCodec = codec
                                    aChannels = ch
                                    activeCompressedPassthrough =
                                        !latestAudioPassthroughMode.equals("pcm", ignoreCase = true) &&
                                        HdmiAudioCapabilitiesHelper.isCompressedBitstreamMime(fmt.sampleMimeType) &&
                                        !preferExtensionDecoders
                                }
                                if (supported) {
                                    audioList.add(
                                        EmbeddedTrackOption(
                                            group = group,
                                            trackIndex = i,
                                            label = title,
                                            selected = group.isTrackSelected(i),
                                            language = fmt.language,
                                            trackTitle = fmt.label?.trim()?.takeIf { it.isNotBlank() }
                                        )
                                    )
                                }
                            }
                        }

                        C.TRACK_TYPE_TEXT -> {
                            for (i in 0 until group.length) {
                                if (group.isTrackSupported(i)) {
                                    val fmt = group.getTrackFormat(i)
                                    val label = fmt.label ?: fmt.language?.uppercase() ?: "Subtitle ${subList.size + 1}"
                                    val selected = group.isTrackSelected(i)
                                    if (selected) activeSubLabel = label
                                    subList.add(
                                        EmbeddedTrackOption(
                                            group = group,
                                            trackIndex = i,
                                            label = label,
                                            selected = selected,
                                            language = fmt.language,
                                            trackTitle = fmt.label?.trim()?.takeIf { it.isNotBlank() }
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                embeddedAudioTracks = audioList
                embeddedSubtitleTracks = subList
                val finalRes = vRes.ifBlank { initialItem.resolutionLabel.orEmpty() }
                val finalHdr = vHdr.ifBlank { initialItem.hdrLabel.orEmpty() }
                val finalAudioBadge = when {
                    aCodec.equals("Dolby Atmos", true) || aCodec.equals("DTS:X", true) || aCodec.equals("DTS-HD MA", true) -> aCodec
                    aCodec.isNotBlank() && (aChannels == "5.1" || aChannels == "7.1") -> "$aCodec $aChannels"
                    aCodec.isNotBlank() -> aCodec
                    else -> initialItem.audioLabel.orEmpty()
                }
                telemetry = LiveMediaTelemetry(
                    resolutionTag = finalRes,
                    dimensionsText = vDims,
                    hdrTag = finalHdr,
                    videoCodec = vCodec,
                    frameRate = vFps,
                    videoBitrate = vBitrate,
                    audioCodec = aCodec.ifBlank { initialItem.audioLabel.orEmpty() },
                    audioChannels = aChannels,
                    activeSubtitle = activeSubLabel
                )

                if (isSmb && (finalRes.isNotBlank() || finalHdr.isNotBlank() || finalAudioBadge.isNotBlank())) {
                    scope.launch(Dispatchers.IO) {
                        smbDb.updateTechSpecs(
                            itemId = initialItem.id,
                            resolution = finalRes.takeIf { it.isNotBlank() },
                            hdrFormat = finalHdr.takeIf { it.isNotBlank() },
                            audioFormat = finalAudioBadge.takeIf { it.isNotBlank() }
                        )
                    }
                }

                if (hasAnyAudioGroup && !hasAnySupportedAudio) {
                    if (!latestRuntimeForceStereoPcm || !latestPreferExtensionDecoders) {
                        val posSnap = runCatching { exoPlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
                        if (posSnap > 0L) latestPositionRef.set(posSnap)
                        runtimeForceStereoPcm = true
                        preferExtensionDecoders = true
                        toastLabel = "Switched to Stereo PCM + FFmpeg audio"
                    } else if (!isExternal && !isOffline && !isSmb && !latestDirectPlayOnly && streamProfile == StreamProfile.DIRECT) {
                        streamProfile = StreamProfile.HLS_1080
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val diag = extractErrorDiagnostic(error)
                val curDirectPlayOnly = latestDirectPlayOnly
                val curEffectiveProfile = latestEffectiveProfile
                val curJf = latestJfItem
                val posSnap = maxOf(
                    runCatching { exoPlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L),
                    latestPositionRef.get(),
                    positionMs
                )
                if (posSnap > 0L) {
                    latestPositionRef.set(posSnap)
                }

                if (isSmb && !latestDisableSmbExternalSubs && latestSmbExternalSubs.isNotEmpty()) {
                    disableSmbExternalSubs = true
                    autoRetryCount = 0
                    toastLabel = "External SMB subtitle failed — retrying video..."
                    return
                }

                if (!isExternal && !isOffline && !isSmb && latestSelectedExternalSubIndex != null) {
                    selectedExternalSubIndex = null
                    toastLabel = "Subtitle stream failed — retrying video"
                    return
                }

                val isAudioSinkInitFailure = error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
                    generateSequence<Throwable>(error) { it.cause }.any { it is AudioSink.InitializationException }

                if (isAudioSinkInitFailure && latestAudioPassthroughMode.equals("force", ignoreCase = true)) {
                    activeCompressedPassthrough = false
                    autoRetryCount = 0
                    runtimeForceStereoPcm = true
                    onUpdatePreferences(latestPlaybackPreferences.copy(audioPassthroughMode = "pcm"))
                    toastLabel = "HDMI passthrough unsupported by device — switched to PCM"
                    return
                }

                val recoveryAction = PlayerEngineRouter.nextExoRecoveryAction(
                    enginePreference = latestPlaybackPreferences.playerEngineMode,
                    errorCode = error.errorCode,
                    cause = error,
                    isDolbyVisionStream = latestIsDolbyVisionItem ||
                        curJf?.hdrLabel.equals("Dolby Vision", ignoreCase = true),
                    isDolbyVisionProfile5 = latestDetectedDvProfile5,
                    alreadyForcedDvToHevc = latestRuntimeForceDvToHevc || latestFallbackDvToHevc,
                    alreadyForcedStereoPcm = latestRuntimeForceStereoPcm,
                    alreadyPreferExtensionDecoders = latestPreferExtensionDecoders,
                    alreadyTriedMpv = latestMpvFallbackTriggered
                )
                when (recoveryAction) {
                    PlayerEngineRouter.ExoRecoveryAction.RETRY_DV_TO_HEVC -> {
                        runtimeForceDvToHevc = true
                        autoRetryCount = 0
                        toastLabel = "Dolby Vision → HEVC HDR10 fallback"
                        return
                    }
                    PlayerEngineRouter.ExoRecoveryAction.RETRY_STEREO_PCM_AND_FFMPEG -> {
                        activeCompressedPassthrough = false
                        runtimeForceStereoPcm = true
                        preferExtensionDecoders = true
                        autoRetryCount = 0
                        toastLabel = "Switched to Stereo PCM + FFmpeg audio"
                        return
                    }
                    PlayerEngineRouter.ExoRecoveryAction.FALLBACK_MPV -> {
                        switchToBuiltInMpv("Universal codec fallback")
                        return
                    }
                    PlayerEngineRouter.ExoRecoveryAction.NONE -> Unit
                }

                if (!isExternal && !isOffline && !isSmb && (streamProfile == StreamProfile.DIRECT || curDirectPlayOnly)) {
                    val candidates = if (jellyfinSession != null && curJf != null) {
                        JellyfinClient.directStreamUrls(jellyfinSession, curJf)
                    } else {
                        emptyList()
                    }
                    if (directEndpointStage + 1 < candidates.size) {
                        val nextStage = directEndpointStage + 1
                        val nextLabel = candidates[nextStage].first
                        directEndpointStage = nextStage
                        autoRetryCount = 0
                        toastLabel = "Trying $nextLabel (${nextStage + 1}/${candidates.size})..."
                        return
                    }
                    if (!curDirectPlayOnly && streamProfile == StreamProfile.DIRECT) {
                        streamProfile = StreamProfile.HLS_1080
                        toastLabel = "Switching to Jellyfin HLS transcode..."
                        return
                    }
                    if (curDirectPlayOnly && !preferExtensionDecoders) {
                        preferExtensionDecoders = true
                        directEndpointStage = 0
                        toastLabel = "Switched to FFmpeg mode (Direct Play)"
                        return
                    }
                }

                if (!isOffline && autoRetryCount < 2) {
                    autoRetryCount++
                    toastLabel = "Reconnecting stream (${autoRetryCount}/2)..."
                    scope.launch {
                        delay(800L * autoRetryCount)
                        retryCounter++
                    }
                    return
                }

                isBuffering = false
                playerErrorDetail = if (!isExternal && !isOffline && !isSmb && !curEffectiveProfile.isHls) {
                    "Endpoint: $activeDirectEndpointLabel · ${diag.detail}"
                } else {
                    diag.detail
                }
                playerError = when {
                    isExternal -> "External file or stream error (${diag.summary}). Tap Built-in MPV or Retry."
                    isOffline -> "Offline file playback error (${diag.summary}). Tap FFmpeg Mode or re-download."
                    isSmb -> "SMB stream error (${diag.summary}). Check Wi-Fi or tap Retry / FFmpeg Mode below."
                    curDirectPlayOnly -> "Direct Play interrupted (${diag.summary}). Try Retry or External Player below."
                    curEffectiveProfile.isHls -> "Jellyfin transcoding failed (${diag.summary}). Tap Direct Play, FFmpeg Mode, or External Player below."
                    else -> "Playback interrupted (${diag.summary}). Tap Retry, FFmpeg Mode, or External Player below."
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            val posSnapshot = runCatching { exoPlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
            if (posSnapshot > 0L) latestPositionRef.set(posSnapshot)
            val durSnapshot = runCatching { exoPlayer.duration.coerceAtLeast(0L) }.getOrDefault(0L)
            if (durSnapshot > 0L) latestDurationRef.set(durSnapshot)
            exoPlayer.removeListener(listener)
        }
    }

    // Effect C (keyed on initialItem.id): genuine player exit OR episode transition.
    // Reads THIS episode's own AtomicReference snapshots so switching E8 -> E9 flushes E8's exact stop/watched state.
    DisposableEffect(initialItem.id) {
        onDispose {
            val livePos = if (latestIsUsingMpv) {
                latestMpvController.get()?.currentPositionMs() ?: 0L
            } else {
                runCatching { latestExoPlayer.currentPosition }.getOrDefault(0L)
            }
            val liveDur = if (latestIsUsingMpv) {
                latestMpvController.get()?.currentDurationMs() ?: 0L
            } else {
                runCatching { latestExoPlayer.duration }.getOrDefault(0L)
            }
            val finalPos = maxOf(livePos, latestPositionRef.get()).coerceAtLeast(0L)
            val finalDur = maxOf(liveDur, latestDurationRef.get()).coerceAtLeast(0L)
            val currentJf = itemJfRef.get()
            PlaybackPersistenceCoordinator.persistExit(
                context = context,
                itemId = initialItem.id,
                isOffline = isOffline,
                isSmb = isSmb,
                isExternal = isExternal,
                isTv = isTv,
                positionMs = finalPos,
                durationMs = finalDur,
                jellyfinSession = latestJellyfinSession,
                jellyfinItemId = currentJf?.id,
                mediaSourceId = itemMediaSourceIdRef.get()
                    ?: currentJf?.primaryMediaSource?.id?.takeIf { it.isNotBlank() }
                    ?: currentJf?.id,
                playSessionId = itemPlaySessionIdRef.get(),
                wasTranscoding = itemWasTranscodingRef.get(),
                scrobbleItem = initialItem,
                playbackPreferences = latestPlaybackPreferences
            )
            SmbProxyForegroundService.unregisterInAppStream(activeInAppSmbProxyUrlRef.getAndSet(null))
        }
    }

    // Post-load title-aware track disambiguation (distinguishes Signs & Songs vs Full Subtitles or `und` tracks)
    LaunchedEffect(initialItem.id, isUsingMpv, embeddedAudioTracks, rememberedSeriesTrack) {
        if (appliedAudioDisambiguation || embeddedAudioTracks.isEmpty()) return@LaunchedEffect
        val audioHint = rememberedSeriesTrack?.audioTitleHint?.takeIf { it.isNotBlank() }
        val prefAudio = effectivePreferredAudioLang
        if (audioHint != null || (rememberedSeriesTrack?.audioLanguage != null && prefAudio != "auto")) {
            val candidates = embeddedAudioTracks.mapIndexed { idx, opt ->
                TrackMatchCandidate(
                    index = idx,
                    language = opt.language,
                    title = opt.trackTitle ?: opt.label
                )
            }
            val match = SeriesTrackMemoryResolver.findBestMatchingTrack(
                candidates = candidates,
                preferredLanguage = prefAudio,
                titleHint = audioHint
            )
            appliedAudioDisambiguation = true
            val target = match?.let { embeddedAudioTracks.getOrNull(it.index) }
            if (target != null && !target.selected) {
                if (isUsingMpv) {
                    target.mpvTrackId?.let { mpvController?.selectAudioTrack(it) }
                } else {
                    target.group?.let { grp ->
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                            .buildUpon()
                            .setOverrideForType(TrackSelectionOverride(grp.mediaTrackGroup, target.trackIndex))
                            .build()
                    }
                }
            }
        }
    }

    LaunchedEffect(
        initialItem.id,
        isUsingMpv,
        embeddedSubtitleTracks,
        rememberedSeriesTrack,
        pickedLocalSub,
        selectedExternalSubIndex
    ) {
        if (appliedSubDisambiguation || pickedLocalSub != null || selectedExternalSubIndex != null) {
            return@LaunchedEffect
        }
        val prefSub = effectivePreferredSubLang
        val subHint = rememberedSeriesTrack?.subtitleTitleHint?.takeIf { it.isNotBlank() }
        if (prefSub == "off") {
            if (embeddedSubtitleTracks.any { it.selected }) {
                appliedSubDisambiguation = true
                if (isUsingMpv) {
                    mpvController?.disableSubtitles()
                } else {
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .build()
                }
            }
        } else if (embeddedSubtitleTracks.isNotEmpty() && (subHint != null || rememberedSeriesTrack?.subtitleLanguage != null)) {
            val candidates = embeddedSubtitleTracks.mapIndexed { idx, opt ->
                TrackMatchCandidate(
                    index = idx,
                    language = opt.language,
                    title = opt.trackTitle ?: opt.label
                )
            }
            val match = SeriesTrackMemoryResolver.findBestMatchingTrack(
                candidates = candidates,
                preferredLanguage = prefSub,
                titleHint = subHint
            )
            appliedSubDisambiguation = true
            val target = match?.let { embeddedSubtitleTracks.getOrNull(it.index) }
            if (target != null && !target.selected) {
                if (isUsingMpv) {
                    target.mpvTrackId?.let { mpvController?.selectSubtitleTrack(it) }
                } else {
                    target.group?.let { grp ->
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .setOverrideForType(TrackSelectionOverride(grp.mediaTrackGroup, target.trackIndex))
                            .build()
                    }
                }
            }
        }
    }

    val displayedPos = if (isScrubbing) scrubPositionMs else positionMs
    val remainingMs = (durationMs - displayedPos).coerceAtLeast(0L)
    val chapters = jfItem?.chapters.orEmpty()
    val activeScrubChapter = remember(chapters, displayedPos) {
        chapters.lastOrNull { displayedPos >= it.startSeconds * 1000L }?.name?.takeIf { it.isNotBlank() }
    }
    val previewJfItem = jfItem ?: initialItem.jellyfinItem
    val scrubPreviewProvider = remember(
        initialItem.id,
        jellyfinSession?.serverUrl,
        previewJfItem?.id,
        previewJfItem?.trickplay,
        activeMediaSourceId,
        initialItem.localFilePath
    ) {
        ScrubPreviewProvider(
            jellyfinSession = if (!isExternal && !isOffline && !isSmb) jellyfinSession else null,
            jellyfinItem = if (!isExternal && !isOffline && !isSmb) previewJfItem else null,
            mediaSourceId = activeMediaSourceId,
            localFilePath = if (isOffline) initialItem.localFilePath else null
        )
    }
    var scrubPreviewFrame by remember(initialItem.id) { mutableStateOf<ScrubPreviewFrame?>(null) }

    DisposableEffect(scrubPreviewProvider) {
        onDispose { scrubPreviewProvider.release() }
    }

    LaunchedEffect(scrubPreviewProvider, isScrubbing, scrubPositionMs) {
        if (!isScrubbing || !scrubPreviewProvider.hasVisualPreview) return@LaunchedEffect
        val cached = scrubPreviewProvider.getCachedFrame(scrubPositionMs)
        if (cached != null) {
            scrubPreviewFrame = cached
            return@LaunchedEffect
        }
        if (scrubPreviewProvider.isOfflineSource) {
            delay(70L)
        }
        val loaded = scrubPreviewProvider.loadFrame(scrubPositionMs)
        if (loaded != null) {
            scrubPreviewFrame = loaded
        }
    }

    val skipSegments = remember(serverSegments, chapters, durationMs) {
        SegmentResolver.resolve(serverSegments, chapters, durationMs)
    }
    val activeSkipSegment = remember(skipSegments, displayedPos) {
        skipSegments.firstOrNull { seg -> displayedPos in seg.startMs..(seg.endMs - 1_000L) }
    }
    val activeSkipKey = activeSkipSegment?.let { "${it.type.name}:${it.startMs}" }

    LaunchedEffect(activeSkipSegment, playbackPreferences.autoSkipIntro, autoSkippedIntro) {
        val seg = activeSkipSegment
        if (seg != null && seg.type == SkipSegmentType.INTRO && playbackPreferences.autoSkipIntro && !autoSkippedIntro) {
            autoSkippedIntro = true
            seekActivePlayer(seg.endMs)
            positionMs = seg.endMs
            latestPositionRef.set(seg.endMs)
            toastLabel = "Skipped Intro"
        }
    }

    val showUpNext = !isInPipMode && !sleepEndedPlayback && nextEpisode != null && onPlayNext != null && !upNextDismissed && (
        isPlaybackEnded ||
            (durationMs > 60_000L && remainingMs in 1L..15_000L) ||
            activeSkipSegment?.type == SkipSegmentType.OUTRO
        )

    val playbackNotifRef = remember { AtomicReference<PlaybackNotificationController?>(null) }

    fun exitPlayerSafely() {
        if (exitRequested) return
        exitRequested = true
        mainActivity?.isPlayerActiveForPip = false
        playbackNotifRef.getAndSet(null)?.release()
        // Snapshot live position/duration and stop/detach native surfaces BEFORE popping route or rotating
        val capPos = currentActivePositionMs()
        val capDur = currentActiveDurationMs()
        if (capPos > 0L) latestPositionRef.set(capPos)
        if (capDur > 0L) latestDurationRef.set(capDur)
        if (latestIsUsingMpv) {
            latestMpvController.get()?.prepareForExit()
        } else {
            runCatching {
                latestExoPlayer.playWhenReady = false
                latestExoPlayer.pause()
            }
        }
        restoreNonPlayerWindow(activity, isTv)
        onBack()
    }

    // Auto-close player immediately on movie or final-episode completion (or when Up Next is dismissed / sleep ends)
    LaunchedEffect(initialItem.id, isPlaybackEnded, nextEpisode, upNextDismissed, sleepEndedPlayback) {
        val shouldAutoClose = isPlaybackEnded &&
            (nextEpisode == null || onPlayNext == null || upNextDismissed || sleepEndedPlayback)
        if (shouldAutoClose && !completionExitTriggered) {
            completionExitTriggered = true
            exitRequested = true
            mainActivity?.isPlayerActiveForPip = false
            if (latestIsUsingMpv) {
                latestMpvController.get()?.prepareForExit()
            }
            restoreNonPlayerWindow(activity, isTv)
            onPlaybackCompleted(initialItem)
        }
    }
    val isUpNextVisible = showUpNext && !isLocked && drawerTab == null && !isInPipMode && playerError == null
    val isSkipPillVisible = activeSkipSegment != null &&
        activeSkipKey != dismissedSkipSegmentKey &&
        !showUpNext &&
        !isLocked &&
        drawerTab == null &&
        !isInPipMode &&
        playerError == null

    fun handlePlayerBack() {
        when {
            drawerTab != null -> drawerTab = null
            isScrubbing -> cancelTvTimelineScrub()
            isTv && isSkipPillVisible && skipPillFocused && !showHud -> {
                dismissedSkipSegmentKey = activeSkipKey
                skipPillFocused = false
            }
            isTv && isUpNextVisible && upNextFocused -> {
                upNextDismissed = true
                upNextFocused = false
            }
            isLocked -> {
                showHud = true
                hudInteractionTick++
            }
            isTv && showHud -> showHud = false
            else -> exitPlayerSafely()
        }
    }

    BackHandler { handlePlayerBack() }

    // Unified TV focus handoff across Root, Skip Intro/Credits, Up Next, Timeline, and HUD
    LaunchedEffect(isTv, showHud, drawerTab, playerError, isSkipPillVisible, isUpNextVisible, isScrubbing) {
        if (!isTv || drawerTab != null || playerError != null) return@LaunchedEffect
        if (!isSkipPillVisible) skipPillFocused = false
        if (!isUpNextVisible) upNextFocused = false
        if (isScrubbing) return@LaunchedEffect

        withFrameNanos { }
        delay(50)
        val target = when {
            isUpNextVisible && !showHud -> upNextPlayFocusRequester
            isSkipPillVisible && !showHud -> skipPillFocusRequester
            showHud -> when {
                pendingFocusTimeline -> {
                    pendingFocusTimeline = false
                    timelineFocusRequester
                }
                lastOpenedDrawerTab != null -> {
                    val restoreTab = lastOpenedDrawerTab
                    lastOpenedDrawerTab = null
                    when (restoreTab) {
                        PlayerDrawerTab.SETTINGS -> settingsFocusRequester
                        PlayerDrawerTab.SPEED -> speedFocusRequester
                        PlayerDrawerTab.SLEEP -> sleepFocusRequester
                        PlayerDrawerTab.TRACKS -> subtitlesFocusRequester
                        PlayerDrawerTab.EPISODES -> if (isEpisodeSession) episodesFocusRequester else infoFocusRequester
                        PlayerDrawerTab.INFO -> infoFocusRequester
                        null -> playPauseFocusRequester
                    }
                }
                isUpNextVisible -> upNextPlayFocusRequester
                else -> playPauseFocusRequester
            }
            else -> {
                pendingFocusTimeline = false
                rootFocusRequester
            }
        }
        runCatching { target.requestFocus() }
    }

    // Auto-pause playback while browsing the Episodes drawer, and smartly resume on dismiss
    // only if playback was active beforehand (preserving manual pause).
    LaunchedEffect(drawerTab, initialItem.id) {
        val prev = previousDrawerTab
        if (drawerTab == PlayerDrawerTab.EPISODES && prev != PlayerDrawerTab.EPISODES) {
            val wasPlaying = isActivePlaying() || isPlaying
            if (wasPlaying) {
                pausedByEpisodesDrawer = true
                pauseActivePlayer()
            } else {
                pausedByEpisodesDrawer = false
            }
        } else if (prev == PlayerDrawerTab.EPISODES && drawerTab != PlayerDrawerTab.EPISODES) {
            if (pausedByEpisodesDrawer) {
                pausedByEpisodesDrawer = false
                if (!exitRequested && playerError == null && !sleepEndedPlayback) {
                    playActivePlayer()
                }
            }
        }
        previousDrawerTab = drawerTab
    }

    // Lazy-load series seasons & episodes when the Episodes drawer is opened (Jellyfin, SMB, Offline)
    LaunchedEffect(
        drawerTab == PlayerDrawerTab.EPISODES,
        isEpisodeSession,
        seriesIdentityKey,
        initialItem.id,
        selectedEpisodeSeasonKey,
        episodesReloadTick
    ) {
        if (drawerTab != PlayerDrawerTab.EPISODES || !isEpisodeSession) return@LaunchedEffect

        val episodeChangedSinceSync = lastSyncedEpisodeIdForDrawer != initialItem.id
        if (episodeChangedSinceSync) {
            lastSyncedEpisodeIdForDrawer = initialItem.id
        }

        if (isOffline) {
            isLoadingEpisodes = true
            episodesError = null
            try {
                val targetSeries = initialItem.seriesName?.trim().orEmpty()
                val completed = OfflineDownloadManager.downloads.value.values
                    .filter { rec ->
                        rec.status == OfflineDownloadRecord.STATUS_COMPLETED &&
                            rec.mediaType.equals("Episode", ignoreCase = true) &&
                            (targetSeries.isNotBlank() && rec.seriesName.equals(targetSeries, ignoreCase = true) ||
                                rec.itemId == initialItem.id)
                    }
                    .map { OfflineDownloadManager.toPlayableMediaItem(it) }
                    .let { list ->
                        if (list.any { it.id == initialItem.id }) list else list + initialItem
                    }
                val grouped = completed.groupBy { it.seasonNumber ?: 1 }
                val sortedSeasonNums = grouped.keys.sortedWith(compareBy { if (it <= 0) Int.MAX_VALUE else it })
                val seasons = sortedSeasonNums.map { sNum ->
                    "S$sNum" to (if (sNum <= 0) "Specials" else "Season $sNum")
                }
                val mapped = sortedSeasonNums.associate { sNum ->
                    val eps = grouped[sNum].orEmpty().sortedWith(
                        compareBy<UnifiedMediaItem>({ it.episodeNumber ?: Int.MAX_VALUE }, { it.name.lowercase() })
                    )
                    "S$sNum" to eps
                }
                episodeSeasons = seasons
                episodesBySeasonMap = mapped
                val curSeasonKey = "S${initialItem.seasonNumber ?: 1}"
                if (episodeChangedSinceSync || selectedEpisodeSeasonKey == null || selectedEpisodeSeasonKey !in mapped.keys) {
                    selectedEpisodeSeasonKey = if (curSeasonKey in mapped.keys) curSeasonKey else seasons.firstOrNull()?.first
                }
            } catch (t: Throwable) {
                episodesError = t.message ?: "Unable to load downloaded episodes"
            } finally {
                isLoadingEpisodes = false
            }
            return@LaunchedEffect
        }

        if (isSmb) {
            isLoadingEpisodes = true
            episodesError = null
            try {
                val sharesById = smbShares.associateBy { it.id }
                val smbEps = withContext(Dispatchers.IO) {
                    val targetSeriesKey = initialItem.smbSeriesKey?.takeIf { it.isNotBlank() }
                    val targetSeriesTitle = initialItem.seriesName?.trim()?.takeIf { it.isNotBlank() }
                    smbDb.getAllMediaItems()
                        .filter { rec ->
                            rec.mediaType.equals("Episode", ignoreCase = true) && when {
                                targetSeriesKey != null -> rec.seriesKey == targetSeriesKey
                                targetSeriesTitle != null -> rec.seriesTitle.equals(targetSeriesTitle, ignoreCase = true)
                                else -> rec.id == initialItem.id
                            }
                        }
                        .map { rec ->
                            UnifiedMediaMapper.fromSmbRecord(rec, sharesById[rec.shareId] ?: initialItem.smbShare)
                        }
                }
                val allEps = if (smbEps.any { it.id == initialItem.id }) smbEps else smbEps + initialItem
                val grouped = allEps.groupBy { it.seasonNumber ?: 1 }
                val sortedSeasonNums = grouped.keys.sortedWith(compareBy { if (it <= 0) Int.MAX_VALUE else it })
                val seasons = sortedSeasonNums.map { sNum ->
                    "S$sNum" to (if (sNum <= 0) "Specials" else "Season $sNum")
                }
                val mapped = sortedSeasonNums.associate { sNum ->
                    val eps = grouped[sNum].orEmpty().sortedWith(
                        compareBy<UnifiedMediaItem>({ it.episodeNumber ?: Int.MAX_VALUE }, { it.name.lowercase() })
                    )
                    "S$sNum" to eps
                }
                episodeSeasons = seasons
                episodesBySeasonMap = mapped
                val curSeasonKey = "S${initialItem.seasonNumber ?: 1}"
                if (episodeChangedSinceSync || selectedEpisodeSeasonKey == null || selectedEpisodeSeasonKey !in mapped.keys) {
                    selectedEpisodeSeasonKey = if (curSeasonKey in mapped.keys) curSeasonKey else seasons.firstOrNull()?.first
                }
            } catch (t: Throwable) {
                episodesError = t.message ?: "Unable to load SMB episodes"
            } finally {
                isLoadingEpisodes = false
            }
            return@LaunchedEffect
        }

        val session = jellyfinSession
        if (session == null) {
            episodesError = "Not connected to Jellyfin"
            return@LaunchedEffect
        }

        val forceRefresh = episodesReloadTick != lastHandledReloadTick
        if (forceRefresh) {
            lastHandledReloadTick = episodesReloadTick
        }
        val currentTargetKey = selectedEpisodeSeasonKey
        if (!episodeChangedSinceSync &&
            !forceRefresh &&
            episodeSeasons.isNotEmpty() &&
            currentTargetKey != null &&
            episodesBySeasonMap.containsKey(currentTargetKey)
        ) {
            return@LaunchedEffect
        }

        isLoadingEpisodes = true
        episodesError = null
        try {
            val api = JellyfinClient.createService(session.serverUrl)
            val auth = JellyfinClient.authHeader(session.deviceId, session.accessToken)
            var currentJf = jfItem ?: initialItem.jellyfinItem
            var resolvedSeriesId = currentJf?.seriesId?.takeIf { it.isNotBlank() }
                ?: initialItem.seriesId?.takeIf { it.isNotBlank() }
            var resolvedSeasonId = currentJf?.seasonId?.takeIf { it.isNotBlank() }

            if (resolvedSeriesId == null) {
                val hydrated = withContext(Dispatchers.IO) {
                    api.getItemDetail(auth, session.userId, initialItem.id)
                }
                currentJf = hydrated
                if (jfItem == null) jfItem = hydrated
                resolvedSeriesId = hydrated.seriesId?.takeIf { it.isNotBlank() }
                resolvedSeasonId = hydrated.seasonId?.takeIf { it.isNotBlank() }
            }

            val finalSeriesId = resolvedSeriesId?.takeIf { it.isNotBlank() }
            if (finalSeriesId == null) {
                episodesError = "Series information unavailable"
                return@LaunchedEffect
            }

            var seasonsList = episodeSeasons
            var matchedSeasonIdByNumber: String? = null
            if (seasonsList.isEmpty() || forceRefresh) {
                val seasonsResp = withContext(Dispatchers.IO) {
                    api.getSeriesSeasons(auth, finalSeriesId, session.userId)
                }
                val rawSeasons = seasonsResp.items
                matchedSeasonIdByNumber = rawSeasons.firstOrNull { s ->
                    initialItem.seasonNumber != null && s.episodeNumber == initialItem.seasonNumber
                }?.id
                seasonsList = if (rawSeasons.isNotEmpty()) {
                    rawSeasons.map { season ->
                        val label = season.name.takeIf { it.isNotBlank() && it != "Untitled" }
                            ?: season.episodeNumber?.let { if (it <= 0) "Specials" else "Season $it" }
                            ?: "Season"
                        season.id to label
                    }
                } else {
                    listOf("__ALL__" to "All Episodes")
                }
                episodeSeasons = seasonsList
            }

            val desiredSeasonKey = when {
                !episodeChangedSinceSync && selectedEpisodeSeasonKey != null &&
                    seasonsList.any { it.first == selectedEpisodeSeasonKey } -> selectedEpisodeSeasonKey
                resolvedSeasonId != null && seasonsList.any { it.first == resolvedSeasonId } -> resolvedSeasonId
                matchedSeasonIdByNumber != null && seasonsList.any { it.first == matchedSeasonIdByNumber } -> matchedSeasonIdByNumber
                else -> {
                    val fromCache = episodesBySeasonMap.entries.firstOrNull { (_, eps) ->
                        eps.any { it.id == initialItem.id }
                    }?.key
                    fromCache ?: seasonsList.firstOrNull()?.first
                }
            }

            if (desiredSeasonKey != selectedEpisodeSeasonKey) {
                selectedEpisodeSeasonKey = desiredSeasonKey
            }

            if (desiredSeasonKey != null && (forceRefresh || !episodesBySeasonMap.containsKey(desiredSeasonKey))) {
                val epResp = withContext(Dispatchers.IO) {
                    api.getSeriesEpisodes(
                        authHeader = auth,
                        seriesId = finalSeriesId,
                        userId = session.userId,
                        seasonId = desiredSeasonKey.takeUnless { it == "__ALL__" }
                    )
                }
                val mappedEps = epResp.items
                    .map { UnifiedMediaMapper.fromJellyfin(session, it) }
                    .sortedWith(
                        compareBy<UnifiedMediaItem>(
                            { it.seasonNumber ?: 0 },
                            { it.episodeNumber ?: Int.MAX_VALUE },
                            { it.name.lowercase() }
                        )
                    )
                episodesBySeasonMap = episodesBySeasonMap + (desiredSeasonKey to mappedEps)
            }
        } catch (t: Throwable) {
            episodesError = t.message ?: "Unable to load episodes"
        } finally {
            isLoadingEpisodes = false
        }
    }

    LaunchedEffect(showUpNext, playbackPreferences.autoPlayNextEpisode, initialItem.id) {
        if (showUpNext && playbackPreferences.autoPlayNextEpisode) {
            upNextCountdownSec = 10
            while (upNextCountdownSec > 0) {
                delay(1_000L)
                upNextCountdownSec--
            }
            nextEpisode?.let { onPlayNext?.invoke(it) }
        } else {
            upNextCountdownSec = 10
        }
    }

    val hasActiveSub = selectedExternalSubIndex != null || pickedLocalSub != null || embeddedSubtitleTracks.any { it.selected }
    val qualityBadgeText = remember(telemetry.resolutionTag, telemetry.hdrTag, isExternal, isOffline, isSmb, effectiveProfile, directPlayOnly, activeEngine) {
        val res = telemetry.resolutionTag.ifBlank { if (isExternal || isSmb || isOffline) "HD" else "AUTO" }
        val hdrShort = when {
            telemetry.hdrTag.startsWith("Dolby Vision", ignoreCase = true) -> "DV"
            telemetry.hdrTag.isBlank() -> null
            else -> telemetry.hdrTag.substringBefore(" (")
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

    // Top-Right Cinema Format Badge (HDR / Dolby Vision + Atmos / TrueHD / DTS) shown briefly (~3.5s) on playback start
    val activeCinemaBadge = remember(
        telemetry.hdrTag,
        telemetry.videoCodec,
        telemetry.audioCodec,
        initialItem.hdrLabel,
        initialItem.audioLabel,
        initialItem.smbRelativePath,
        initialItem.localFilePath,
        isUsingMpv,
        mpvState.telemetry.isToneMapped
    ) {
        val fileHint = initialItem.smbRelativePath ?: initialItem.localFilePath ?: initialItem.name
        CinemaFormatBadgeResolver.resolve(
            hdrTag = telemetry.hdrTag.ifBlank { initialItem.hdrLabel },
            videoCodec = telemetry.videoCodec,
            audioCodec = telemetry.audioCodec,
            audioHint = initialItem.audioLabel,
            fileNameOrPath = fileHint,
            isToneMapped = isUsingMpv && mpvState.telemetry.isToneMapped
        )
    }
    var visibleCinemaBadge by remember(initialItem.id) { mutableStateOf<CinemaFormatBadge?>(null) }
    var lastShownBadgeKey by remember(initialItem.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(initialItem.id, activeCinemaBadge.badgeKey, isBuffering, isPlaying) {
        if (isBuffering || activeCinemaBadge.isEmpty) return@LaunchedEffect
        if (activeCinemaBadge.badgeKey == lastShownBadgeKey) return@LaunchedEffect
        // Brief settle delay so video & audio tracks coalesce into a single combined badge
        delay(320L)
        lastShownBadgeKey = activeCinemaBadge.badgeKey
        visibleCinemaBadge = activeCinemaBadge
        delay(3500L)
        visibleCinemaBadge = null
    }

    fun seekByDelta(deltaMs: Long) {
        val target = (currentActivePositionMs() + deltaMs)
            .coerceIn(0L, durationMs.coerceAtLeast(1L))
        seekActivePlayer(target)
        positionMs = target
        latestPositionRef.set(target)
        seekBadgeOnLeft = deltaMs < 0L
        seekBadgeText = if (deltaMs < 0L) "-${skipBackSeconds}s" else "+${skipForwardSeconds}s"
        hudInteractionTick++
    }

    // Unified MediaStyle lock-screen & notification-shade playback controls for BOTH ExoPlayer & Built-in MPV
    DisposableEffect(initialItem.id, isTv) {
        if (isTv) {
            onDispose {}
        } else {
            val controller = PlaybackNotificationController(
                context = context,
                isTv = false,
                onTogglePlayPause = { toggleActivePlayPause() },
                onRewind10s = { seekByDelta(-10_000L) },
                onForward30s = { seekByDelta(30_000L) },
                onSeekTo = { pos ->
                    seekActivePlayer(pos)
                    positionMs = pos
                    latestPositionRef.set(pos)
                },
                onClosePlayer = { exitPlayerSafely() }
            )
            playbackNotifRef.set(controller)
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
                durationMs = durationMs.coerceAtLeast(initialItem.runtimeSeconds * 1000L)
            )
            onDispose {
                if (playbackNotifRef.compareAndSet(controller, null)) {
                    controller.release()
                } else {
                    controller.release()
                }
            }
        }
    }

    LaunchedEffect(initialItem.id, isPlaying, isBuffering, positionMs, durationMs, playbackSpeed, exitRequested) {
        if (!isTv && !exitRequested) {
            playbackNotifRef.get()?.updatePlaybackState(
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                positionMs = positionMs,
                durationMs = durationMs,
                speed = playbackSpeed
            )
        }
    }

    fun commitTvTimelineScrub() {
        scrubCommitJob?.cancel()
        scrubCommitJob = null
        if (!isScrubbing) return
        val target = scrubPositionMs.coerceIn(0L, durationMs.coerceAtLeast(1L))
        seekActivePlayer(target)
        positionMs = target
        latestPositionRef.set(target)
        isScrubbing = false
        scrubStreakCount = 0
        scrubLastDir = 0
        scrubStepLabel = ""
        hudInteractionTick++
    }

    fun stepTvTimelineScrub(direction: Int) {
        val safeDur = durationMs.coerceAtLeast(1L)
        val now = System.currentTimeMillis()
        if (!isScrubbing) {
            val base = currentActivePositionMs().coerceAtLeast(0L)
            scrubOriginMs = base
            scrubPositionMs = base
            isScrubbing = true
            scrubStreakCount = 1
            scrubLastDir = direction
        } else if (direction == scrubLastDir && (now - scrubLastEventMs) <= 650L) {
            scrubStreakCount++
        } else {
            scrubStreakCount = 1
            scrubLastDir = direction
        }
        scrubLastEventMs = now

        val (stepMs, stepLabel) = when {
            scrubStreakCount <= 3 -> 10_000L to "10s"
            scrubStreakCount <= 7 -> 30_000L to "30s"
            scrubStreakCount <= 12 -> 60_000L to "1m"
            scrubStreakCount <= 18 -> 120_000L to "2m"
            else -> 300_000L to "5m"
        }
        scrubStepLabel = stepLabel
        scrubPositionMs = (scrubPositionMs + direction * stepMs).coerceIn(0L, safeDur)
        hudInteractionTick++

        scrubCommitJob?.cancel()
        scrubCommitJob = scope.launch {
            delay(450L)
            commitTvTimelineScrub()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (keyEvent.key) {
                    Key.MediaPlayPause, Key.Spacebar -> {
                        toggleActivePlayPause()
                        showHud = true
                        hudInteractionTick++
                        true
                    }
                    Key.MediaPlay -> {
                        playActivePlayer()
                        showHud = true
                        hudInteractionTick++
                        true
                    }
                    Key.MediaPause -> {
                        pauseActivePlayer()
                        showHud = true
                        hudInteractionTick++
                        true
                    }
                    Key.MediaRewind -> {
                        if (isTv && drawerTab == null && playerError == null) {
                            if (!showHud) {
                                pendingFocusTimeline = true
                                showHud = true
                            }
                            stepTvTimelineScrub(-1)
                        } else {
                            seekByDelta(-skipBackSeconds * 1000L)
                        }
                        true
                    }
                    Key.MediaFastForward -> {
                        if (isTv && drawerTab == null && playerError == null) {
                            if (!showHud) {
                                pendingFocusTimeline = true
                                showHud = true
                            }
                            stepTvTimelineScrub(1)
                        } else {
                            seekByDelta(skipForwardSeconds * 1000L)
                        }
                        true
                    }
                    Key.MediaNext -> {
                        val next = nextEpisode
                        if (next != null && onPlayNext != null) {
                            onPlayNext(next)
                            true
                        } else false
                    }
                    Key.Menu, Key.Info -> {
                        if (drawerTab == null) {
                            showHud = true
                            hudInteractionTick++
                            true
                        } else false
                    }
                    Key.DirectionCenter, Key.Enter -> {
                        if (isTv && (skipPillFocused || upNextFocused)) {
                            false
                        } else if (isTv && isScrubbing && pendingFocusTimeline) {
                            commitTvTimelineScrub()
                            true
                        } else if (!showHud && drawerTab == null && playerError == null) {
                            toggleActivePlayPause()
                            showHud = true
                            hudInteractionTick++
                            true
                        } else false
                    }
                    Key.DirectionLeft -> {
                        if (isTv && upNextFocused) {
                            false
                        } else if (isTv && isScrubbing && pendingFocusTimeline) {
                            stepTvTimelineScrub(-1)
                            true
                        } else if (!showHud && drawerTab == null && playerError == null) {
                            if (isTv) {
                                pendingFocusTimeline = true
                                showHud = true
                                stepTvTimelineScrub(-1)
                            } else {
                                seekByDelta(-skipBackSeconds * 1000L)
                            }
                            true
                        } else {
                            hudInteractionTick++
                            false
                        }
                    }
                    Key.DirectionRight -> {
                        if (isTv && upNextFocused) {
                            false
                        } else if (isTv && isScrubbing && pendingFocusTimeline) {
                            stepTvTimelineScrub(1)
                            true
                        } else if (!showHud && drawerTab == null && playerError == null) {
                            if (isTv) {
                                pendingFocusTimeline = true
                                showHud = true
                                stepTvTimelineScrub(1)
                            } else {
                                seekByDelta(skipForwardSeconds * 1000L)
                            }
                            true
                        } else {
                            hudInteractionTick++
                            false
                        }
                    }
                    Key.DirectionUp, Key.DirectionDown -> {
                        if (!showHud && drawerTab == null && playerError == null) {
                            showHud = true
                            hudInteractionTick++
                            true
                        } else {
                            hudInteractionTick++
                            false
                        }
                    }
                    Key.Escape -> {
                        handlePlayerBack()
                        true
                    }
                    else -> false
                }
            }
    ) {
        // Video Surface — switches seamlessly between Media3 PlayerView and Built-in libmpv OpenGL ES SurfaceView
        val activeMpv = mpvController
        if (isUsingMpv && activeMpv != null) {
            AndroidView(
                factory = { ctx -> activeMpv.createSurfaceView(ctx) },
                onRelease = { sv -> activeMpv.detachSurfaceView(sv) },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        resizeMode = currentResizeMode
                        SubtitleStyleHelper.applyStyle(subtitleView, playbackPreferences)
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) {
                        view.player = exoPlayer
                    }
                    view.resizeMode = currentResizeMode
                    SubtitleStyleHelper.applyStyle(view.subtitleView, playbackPreferences)
                },
                onRelease = { view ->
                    view.player = null
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Fullscreen Touch Gesture Layer (phones & tablets only)
        if (!isInPipMode && !isTv) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(isLocked, drawerTab, skipBackSeconds, skipForwardSeconds) {
                        detectTapGestures(
                            onTap = {
                                if (drawerTab != null) {
                                    drawerTab = null
                                } else {
                                    showHud = !showHud
                                    hudInteractionTick++
                                }
                            },
                            onDoubleTap = { offset ->
                                if (!isLocked && drawerTab == null) {
                                    val isLeft = offset.x < size.width / 2f
                                    val deltaMs = if (isLeft) -skipBackSeconds * 1000L else skipForwardSeconds * 1000L
                                    seekByDelta(deltaMs)
                                }
                            }
                        )
                    }
                    .pointerInput(isLocked, drawerTab) {
                        var dragStartX = 0f
                        detectVerticalDragGestures(
                            onDragStart = { offset -> dragStartX = offset.x },
                            onVerticalDrag = { _, dragAmount ->
                                if (isLocked || drawerTab != null) return@detectVerticalDragGestures
                                val delta = -dragAmount / (size.height * 0.62f)
                                if (dragStartX < size.width / 2f) {
                                    applyBrightnessFraction(brightnessLevel + delta)
                                } else {
                                    applyVolumeFraction(volumeFraction + delta)
                                }
                            }
                        )
                    }
                    .pointerInput(isLocked, drawerTab) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var cumulativeZoom = 1f
                            var handledPinch = false
                            do {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount >= 2 && !isLocked && drawerTab == null) {
                                    val zoomChange = event.calculateZoom()
                                    if (zoomChange != 1f) {
                                        cumulativeZoom *= zoomChange
                                        event.changes.forEach { if (it.pressed) it.consume() }
                                        if (!handledPinch) {
                                            if (cumulativeZoom > 1.18f) {
                                                handledPinch = true
                                                if (resizeModeIndex != 1) {
                                                    resizeModeIndex = 1
                                                    toastLabel = "Aspect: ${resizeModes[1].second}"
                                                }
                                            } else if (cumulativeZoom < 0.85f) {
                                                handledPinch = true
                                                if (resizeModeIndex != 0) {
                                                    resizeModeIndex = 0
                                                    toastLabel = "Aspect: ${resizeModes[0].second}"
                                                }
                                            }
                                        }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
            )
        }

        if (isBuffering && playerError == null && !isInPipMode) {
            CircularProgressIndicator(
                color = CinemaAmber,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .size(44.dp)
                    .align(Alignment.Center)
            )
        }

        PlayerFloatingFeedback(
            isTv = isTv,
            isInPipMode = isInPipMode,
            isLocked = isLocked,
            hasDrawerOpen = drawerTab != null,
            hasPlayerError = playerError != null,
            seekBadgeText = seekBadgeText,
            seekBadgeOnLeft = seekBadgeOnLeft,
            toastLabel = toastLabel,
            showBrightnessPill = showBrightnessPill,
            brightnessLevel = brightnessLevel,
            onApplyBrightness = ::applyBrightnessFraction,
            showVolumePill = showVolumePill,
            volumeFraction = volumeFraction,
            onApplyVolume = ::applyVolumeFraction
        )

        PlayerCinemaFormatBadge(
            badge = visibleCinemaBadge,
            visible = visibleCinemaBadge != null && !isInPipMode && !isLocked && drawerTab == null && playerError == null,
            showHud = showHud && playerError == null && !isInPipMode && !(isTv && drawerTab != null),
            isTv = isTv
        )

        PlayerCinemaHud(
            visible = showHud && playerError == null && !isInPipMode && !(isTv && drawerTab != null),
            isTv = isTv,
            isSmb = isSmb,
            isLocked = isLocked,
            isPlaying = isPlaying,
            initialItem = initialItem,
            resolvedLogoUrl = resolvedLogoUrl,
            logoLoadFailed = logoLoadFailed,
            onLogoError = { logoLoadFailed = true },
            currentResizeLabel = currentResizeLabel,
            skipBackSeconds = skipBackSeconds,
            skipForwardSeconds = skipForwardSeconds,
            displayedPos = displayedPos,
            bufferedMs = bufferedMs,
            durationMs = durationMs,
            remainingMs = remainingMs,
            showElapsedTime = showElapsedTime,
            isScrubbing = isScrubbing,
            scrubDeltaMs = if (isScrubbing) scrubPositionMs - scrubOriginMs else 0L,
            scrubStepLabel = scrubStepLabel,
            scrubPreviewFrame = scrubPreviewFrame,
            hasVisualScrubPreview = scrubPreviewProvider.hasVisualPreview,
            scrubChapterTitle = activeScrubChapter,
            streamProfile = streamProfile,
            playbackSpeed = playbackSpeed,
            sleepOption = sleepOption,
            sleepRemainingMin = sleepRemainingMin,
            qualityBadgeText = qualityBadgeText,
            hasActiveSub = hasActiveSub,
            playPauseFocusRequester = playPauseFocusRequester,
            timelineFocusRequester = timelineFocusRequester,
            settingsFocusRequester = settingsFocusRequester,
            speedFocusRequester = speedFocusRequester,
            sleepFocusRequester = sleepFocusRequester,
            streamFocusRequester = streamFocusRequester,
            subtitlesFocusRequester = subtitlesFocusRequester,
            showEpisodesButton = isEpisodeSession,
            episodesFocusRequester = if (isTv && isEpisodeSession) episodesFocusRequester else null,
            infoFocusRequester = infoFocusRequester,
            skipPillFocusRequester = skipPillFocusRequester,
            isSkipPillVisible = isSkipPillVisible,
            onHudFocusActivity = { hudInteractionTick++ },
            onTvScrubStep = ::stepTvTimelineScrub,
            onTvScrubCommit = ::commitTvTimelineScrub,
            onBack = ::exitPlayerSafely,
            onUnlock = {
                isLocked = false
                hudInteractionTick++
            },
            onLock = {
                isLocked = true
                hudInteractionTick++
            },
            onToggleOrientation = {
                isLandscape = !isLandscape
                hudInteractionTick++
            },
            onEnterPip = { mainActivity?.enterPlayerPipMode(videoWidth, videoHeight) },
            onCycleResize = {
                resizeModeIndex = (resizeModeIndex + 1) % resizeModes.size
                toastLabel = "Aspect: ${resizeModes[resizeModeIndex].second}"
                hudInteractionTick++
            },
            onSeekByDelta = ::seekByDelta,
            onTogglePlayPause = {
                toggleActivePlayPause()
                hudInteractionTick++
            },
            onScrub = { nextMs ->
                if (!isScrubbing) {
                    scrubOriginMs = positionMs
                }
                isScrubbing = true
                scrubPositionMs = nextMs
                hudInteractionTick++
            },
            onScrubEnd = { finalMs ->
                seekActivePlayer(finalMs)
                positionMs = finalMs
                latestPositionRef.set(finalMs)
                isScrubbing = false
                hudInteractionTick++
            },
            onToggleElapsedTime = {
                showElapsedTime = !showElapsedTime
                hudInteractionTick++
            },
            onOpenDrawer = { tab ->
                if (isScrubbing) commitTvTimelineScrub()
                lastOpenedDrawerTab = tab
                drawerTab = tab
            },
            isCastAvailable = isCastAvailable,
            isCastConnected = isCastConnected,
            onOpenCast = {
                val handoffPos = currentActivePositionMs().coerceAtLeast(0L)
                exitPlayerSafely()
                onCastCurrentPlayback(initialItem, handoffPos)
            },
            syncPlayGroupName = syncPlayState.activeGroup?.groupName,
            syncPlayParticipantCount = syncPlayState.activeGroup?.participants?.size ?: 0,
            onOpenSyncPlay = if (canUseSyncPlay) onOpenSyncPlayDialog else null
        )

        PlayerSkipSegmentPill(
            segment = activeSkipSegment,
            visible = isSkipPillVisible,
            showHud = showHud,
            isTv = isTv,
            skipFocusRequester = skipPillFocusRequester,
            downFocusRequester = timelineFocusRequester,
            leftFocusRequester = playPauseFocusRequester,
            onFocusChanged = { focused ->
                skipPillFocused = focused
                if (focused && showHud) hudInteractionTick++
            },
            onSkip = { seg ->
                seekActivePlayer(seg.endMs)
                positionMs = seg.endMs
                latestPositionRef.set(seg.endMs)
                skipPillFocused = false
                toastLabel = seg.type.buttonLabel
                hudInteractionTick++
            }
        )

        PlayerUpNextCard(
            nextEpisode = nextEpisode,
            visible = isUpNextVisible,
            showHud = showHud,
            autoPlayEnabled = playbackPreferences.autoPlayNextEpisode,
            countdownSec = upNextCountdownSec,
            isTv = isTv,
            playNowFocusRequester = upNextPlayFocusRequester,
            cancelFocusRequester = upNextCancelFocusRequester,
            onFocusChanged = { focused ->
                upNextFocused = focused
                if (focused && showHud) hudInteractionTick++
            },
            onPlayNow = { next ->
                upNextFocused = false
                onPlayNext?.invoke(next)
            },
            onCancel = {
                upNextFocused = false
                upNextDismissed = true
            }
        )

        if (playerError != null && !isInPipMode) {
            PlayerErrorOverlay(
                errorMessage = playerError!!,
                errorDetail = playerErrorDetail,
                isOffline = isOffline,
                isSmb = isSmb,
                isHls = effectiveProfile.isHls,
                directPlayOnly = directPlayOnly,
                preferExtensionDecoders = preferExtensionDecoders,
                isUsingMpvEngine = isUsingMpv,
                canOpenExternalPlayer = true,
                onRetry = {
                    autoRetryCount = 0
                    directEndpointStage = 0
                    playerError = null
                    playerErrorDetail = null
                    retryCounter++
                },
                onSwitchToMpv = {
                    switchToBuiltInMpv("Manual recovery")
                },
                onSwitchDirectPlay = {
                    autoRetryCount = 0
                    directEndpointStage = 0
                    playerError = null
                    playerErrorDetail = null
                    streamProfile = StreamProfile.DIRECT
                },
                onEnableFfmpegMode = {
                    autoRetryCount = 0
                    directEndpointStage = 0
                    playerError = null
                    playerErrorDetail = null
                    if (isUsingMpv) {
                        mpvFallbackTriggered = false
                        if (playbackPreferences.playerEngineMode.equals("mpv", ignoreCase = true)) {
                            onUpdatePreferences(playbackPreferences.copy(playerEngineMode = "auto"))
                        }
                    }
                    preferExtensionDecoders = true
                    retryCounter++
                },
                onSwitchHls720 = {
                    autoRetryCount = 0
                    streamProfile = StreamProfile.HLS_720
                    playerError = null
                    playerErrorDetail = null
                },
                onOpenExternalPlayer = ::launchInExternalPlayer,
                onClose = ::exitPlayerSafely
            )
        }

        PlayerSettingsDrawer(
            visible = drawerTab != null && !isInPipMode,
            drawerTab = drawerTab,
            trackSubTab = trackSubTab,
            onSelectTrackSubTab = { trackSubTab = it },
            telemetry = telemetry,
            isTv = isTv,
            isOffline = isOffline || isExternal,
            isSmb = isSmb,
            directPlayOnly = directPlayOnly,
            effectiveProfile = effectiveProfile,
            streamProfile = streamProfile,
            preferExtensionDecoders = preferExtensionDecoders,
            activeDirectEndpointLabel = activeDirectEndpointLabel,
            embeddedAudioTracks = embeddedAudioTracks,
            embeddedSubtitleTracks = embeddedSubtitleTracks,
            jfItem = jfItem,
            selectedServerAudioIndex = selectedServerAudioIndex,
            selectedExternalSubIndex = selectedExternalSubIndex,
            hasActiveSub = hasActiveSub,
            subtitleOffsetMs = subtitleOffsetMs,
            playbackPreferences = playbackPreferences,
            matchedDisplayHz = matchedDisplayHz,
            displaySupportsDv = displaySupportsDv,
            displayHdrCaps = displayHdrCaps,
            detectedDvProfile5 = detectedDvProfile5,
            hdmiAudioSummary = hdmiAudioSummary,
            activeCompressedPassthrough = activeCompressedPassthrough,
            activeEngine = activeEngine,
            activeEngineReason = activeEngineReason,
            onSelectEngineMode = { modeKey ->
                val curPos = currentActivePositionMs()
                if (curPos > 0L) {
                    latestPositionRef.set(curPos)
                    positionMs = curPos
                }
                mpvFallbackTriggered = false
                mpvFallbackReason = ""
                onUpdatePreferences(playbackPreferences.copy(playerEngineMode = modeKey))
                toastLabel = when (modeKey.lowercase()) {
                    "mpv" -> "Playback Engine: Built-in MPV"
                    "exoplayer" -> "Playback Engine: ExoPlayer"
                    else -> "Playback Engine: Smart Auto"
                }
                drawerTab = null
            },
            resizeLabels = resizeModes.map { it.second },
            resizeModeIndex = resizeModeIndex,
            chapters = chapters,
            playbackSpeed = playbackSpeed,
            sleepOption = sleepOption,
            initialItem = initialItem,
            episodeSeasons = episodeSeasons,
            selectedEpisodeSeasonKey = selectedEpisodeSeasonKey,
            seasonEpisodes = selectedEpisodeSeasonKey?.let { episodesBySeasonMap[it] }.orEmpty(),
            isLoadingEpisodes = isLoadingEpisodes,
            episodesError = episodesError,
            onSelectEpisodeSeason = { seasonKey ->
                selectedEpisodeSeasonKey = seasonKey
            },
            onRetryLoadEpisodes = {
                episodesError = null
                episodesReloadTick++
            },
            onSelectEpisode = { chosen ->
                if (chosen.id == initialItem.id) {
                    drawerTab = null
                } else {
                    val curPos = currentActivePositionMs().coerceAtLeast(0L)
                    val curDur = currentActiveDurationMs().coerceAtLeast(durationMs)
                    if (curPos > 0L) {
                        latestPositionRef.set(curPos)
                        positionMs = curPos
                    }
                    if (curDur > 0L) {
                        latestDurationRef.set(curDur)
                    }
                    pausedByEpisodesDrawer = false
                    drawerTab = null
                    hudInteractionTick++
                    onPlayNext?.invoke(chosen)
                }
            },
            onDismiss = { drawerTab = null },
            pickedLocalSubName = pickedLocalSub?.displayName,
            onPickLocalSubtitle = if (!isTv) {
                {
                    try {
                        pickLocalSubtitleLauncher.launch(arrayOf("*/*"))
                    } catch (_: ActivityNotFoundException) {
                        toastLabel = "No file manager or document picker is available on this device"
                    }
                }
            } else null,
            audioOffsetMs = audioOffsetMs,
            onUpdateAudioOffset = { next ->
                audioOffsetMs = next
                if (isUsingMpv) {
                    toastLabel = if (next == 0L) "A/V Sync Reset" else String.format("Audio Sync %+d ms", next)
                }
            },
            onSelectEmbeddedAudio = { opt ->
                appliedAudioDisambiguation = true
                if (isUsingMpv) {
                    opt.mpvTrackId?.let { mpvController?.selectAudioTrack(it) }
                } else {
                    opt.group?.let { grp ->
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                            .buildUpon()
                            .setOverrideForType(TrackSelectionOverride(grp.mediaTrackGroup, opt.trackIndex))
                            .build()
                    }
                }
                val chosenLang = opt.language?.trim()?.takeIf { it.isNotBlank() } ?: "und"
                val chosenTitle = opt.trackTitle?.trim()?.takeIf { it.isNotBlank() }
                    ?: opt.label.trim().takeIf { it.isNotBlank() }
                if (activeSeriesTrackKey != null) {
                    onSaveSeriesTrackMemory(activeSeriesTrackKey, chosenLang, chosenTitle, null, null)
                }
                drawerTab = null
            },
            onSelectServerAudio = { trackIndex ->
                appliedAudioDisambiguation = true
                selectedServerAudioIndex = trackIndex
                if (!streamProfile.isHls) streamProfile = StreamProfile.HLS_1080
                val audioTrack = jfItem?.audioStreams?.firstOrNull { it.index == trackIndex }
                val chosenLang = audioTrack?.language?.trim()?.takeIf { it.isNotBlank() }
                val chosenTitle = audioTrack?.displayTitle?.trim()?.takeIf { it.isNotBlank() }
                if (activeSeriesTrackKey != null && (chosenLang != null || chosenTitle != null)) {
                    onSaveSeriesTrackMemory(activeSeriesTrackKey, chosenLang, chosenTitle, null, null)
                }
                drawerTab = null
            },
            onDisableSubtitles = {
                appliedSubDisambiguation = true
                selectedExternalSubIndex = null
                pickedLocalSub = null
                if (isUsingMpv) {
                    mpvController?.disableSubtitles()
                } else {
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .build()
                }
                if (activeSeriesTrackKey != null) {
                    onSaveSeriesTrackMemory(activeSeriesTrackKey, null, null, "off", null)
                }
                drawerTab = null
            },
            onSelectEmbeddedSubtitle = { opt ->
                appliedSubDisambiguation = true
                selectedExternalSubIndex = null
                pickedLocalSub = null
                if (isUsingMpv) {
                    opt.mpvTrackId?.let { mpvController?.selectSubtitleTrack(it) }
                } else {
                    opt.group?.let { grp ->
                        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .setOverrideForType(TrackSelectionOverride(grp.mediaTrackGroup, opt.trackIndex))
                            .build()
                    }
                }
                val chosenLang = opt.language?.trim()?.takeIf { it.isNotBlank() } ?: "und"
                val chosenTitle = opt.trackTitle?.trim()?.takeIf { it.isNotBlank() }
                    ?: opt.label.trim().takeIf { it.isNotBlank() }
                if (activeSeriesTrackKey != null) {
                    onSaveSeriesTrackMemory(activeSeriesTrackKey, null, null, chosenLang, chosenTitle)
                }
                drawerTab = null
            },
            onSelectExternalSubtitle = { trackIndex ->
                appliedSubDisambiguation = true
                pickedLocalSub = null
                if (isUsingMpv && !isOffline && !isSmb && jellyfinSession != null) {
                    val currentJf = jfItem ?: initialItem.jellyfinItem
                    if (currentJf != null) {
                        val subTrack = currentJf.subtitleStreams.firstOrNull { it.index == trackIndex }
                        val subUrl = JellyfinClient.subtitleVttUrl(jellyfinSession, currentJf, trackIndex)
                        mpvController?.addAndSelectExternalSubtitle(subUrl, subTrack?.displayTitle ?: "Subtitles")
                    }
                }
                selectedExternalSubIndex = trackIndex
                val subTrack = (jfItem ?: initialItem.jellyfinItem)?.subtitleStreams?.firstOrNull { it.index == trackIndex }
                val chosenLang = subTrack?.language?.trim()?.takeIf { it.isNotBlank() }
                val chosenTitle = subTrack?.displayTitle?.trim()?.takeIf { it.isNotBlank() }
                if (activeSeriesTrackKey != null && (chosenLang != null || chosenTitle != null)) {
                    onSaveSeriesTrackMemory(activeSeriesTrackKey, null, null, chosenLang, chosenTitle)
                }
                drawerTab = null
            },
            onUpdateSubtitleOffset = { subtitleOffsetMs = it },
            onUpdatePreferences = onUpdatePreferences,
            onToggleTvAutoFrameRate = { next ->
                onUpdatePreferences(playbackPreferences.copy(tvAutoFrameRate = next))
                if (!next) {
                    TvFrameRateMatcher.restoreDefaultMode(activity)
                    matchedDisplayHz = null
                }
                toastLabel = if (next) "TV Frame-Rate Matching On" else "TV Frame-Rate Matching Off"
            },
            onSetPreferExtensionDecoders = { prefer ->
                preferExtensionDecoders = prefer
                drawerTab = null
            },
            onToggleDirectPlayOnly = { next ->
                onUpdatePreferences(playbackPreferences.copy(directPlayOnly = next))
                if (next) {
                    streamProfile = StreamProfile.DIRECT
                    directEndpointStage = 0
                    toastLabel = "Direct Play Only enabled — no server transcoding"
                } else {
                    toastLabel = "Server HLS transcoding allowed"
                }
            },
            onSelectStreamProfile = { profile ->
                directEndpointStage = 0
                streamProfile = profile
                drawerTab = null
            },
            onOpenExternalPlayer = ::launchInExternalPlayer,
            onSelectResizeMode = { idx ->
                resizeModeIndex = idx
                drawerTab = null
            },
            onSeekChapter = { target ->
                seekActivePlayer(target)
                positionMs = target
                latestPositionRef.set(target)
                drawerTab = null
            },
            onSelectPlaybackSpeed = { rate ->
                playbackSpeed = rate
                drawerTab = null
            },
            onSelectSleepOption = { option ->
                sleepOption = option
                sleepEndMs = if (option.minutes > 0) {
                    System.currentTimeMillis() + option.minutes * 60_000L
                } else {
                    0L
                }
                toastLabel = if (option == SleepTimerOption.OFF) {
                    "Sleep timer off"
                } else {
                    "Sleep timer: ${option.label}"
                }
                drawerTab = null
            },
            onShowToast = { toastLabel = it }
        )
    }
}
