package com.notjustfin.android.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.result.ActivityResult
import androidx.annotation.OptIn
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.notjustfin.android.MainActivity
import com.notjustfin.android.data.AbLoopController
import com.notjustfin.android.data.AbLoopState
import com.notjustfin.android.data.ChapterInfo
import com.notjustfin.android.data.JellyfinClient
import com.notjustfin.android.data.PlaybackPreferences
import com.notjustfin.android.data.ServerSession
import com.notjustfin.android.data.SyncPlayUiState
import com.notjustfin.android.data.TailscaleConnectionHelper
import com.notjustfin.android.data.UnifiedMediaItem
import com.notjustfin.android.player.ActivePlayerEngine
import com.notjustfin.android.player.DisplayDynamicRangeCaps
import com.notjustfin.android.player.HdmiAudioCapabilitySummary
import com.notjustfin.android.player.SkipSegment
import com.notjustfin.android.player.SubtitleStyleHelper
import com.notjustfin.android.player.TvFrameRateMatcher
import com.notjustfin.android.ui.theme.CinemaAmber

internal fun handlePlayerPreviewKeyEvent(
    keyEvent: KeyEvent,
    isTv: Boolean,
    isSkipPillVisible: Boolean,
    activeSkipKey: String?,
    isUpNextVisible: Boolean,
    skipBackSeconds: Int,
    skipForwardSeconds: Int,
    nextEpisode: UnifiedMediaItem?,
    sessionState: PlayerSessionState,
    itemState: PlayerItemState,
    transport: PlayerTransportCoordinator,
    onPlayNext: ((UnifiedMediaItem) -> Unit)?
): Boolean {
    if (keyEvent.type != KeyEventType.KeyDown) return false
    if (sessionState.ambientPauseVisible) {
        sessionState.ambientPauseVisible = false
        sessionState.showHud = true
        sessionState.hudInteractionTick++
        return true
    }
    val drawerOpen = itemState.drawerTab != null
    val hasError = itemState.playerError != null
    return when (keyEvent.key) {
        Key.MediaPlayPause, Key.Spacebar -> {
            transport.toggleActivePlayPause()
            sessionState.showHud = true
            sessionState.hudInteractionTick++
            true
        }
        Key.MediaPlay -> {
            transport.playActivePlayer()
            sessionState.showHud = true
            sessionState.hudInteractionTick++
            true
        }
        Key.MediaPause -> {
            transport.pauseActivePlayer()
            sessionState.showHud = true
            sessionState.hudInteractionTick++
            true
        }
        Key.MediaRewind -> {
            if (isTv && !drawerOpen && !hasError) {
                if (!sessionState.showHud) {
                    itemState.pendingFocusTimeline = true
                    sessionState.showHud = true
                }
                transport.stepTvTimelineScrub(-1)
            } else {
                transport.seekByDelta(-skipBackSeconds * 1000L)
            }
            true
        }
        Key.MediaFastForward -> {
            if (isTv && !drawerOpen && !hasError) {
                if (!sessionState.showHud) {
                    itemState.pendingFocusTimeline = true
                    sessionState.showHud = true
                }
                transport.stepTvTimelineScrub(1)
            } else {
                transport.seekByDelta(skipForwardSeconds * 1000L)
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
            if (!drawerOpen) {
                sessionState.showHud = true
                sessionState.hudInteractionTick++
                true
            } else false
        }
        Key.DirectionCenter, Key.Enter -> {
            if (isTv && (itemState.skipPillFocused || itemState.upNextFocused)) {
                false
            } else if (isTv && itemState.isScrubbing && itemState.pendingFocusTimeline) {
                transport.commitTvTimelineScrub()
                true
            } else if (!sessionState.showHud && !drawerOpen && !hasError) {
                transport.toggleActivePlayPause()
                sessionState.showHud = true
                sessionState.hudInteractionTick++
                true
            } else false
        }
        Key.DirectionLeft -> {
            if (isTv && itemState.upNextFocused) {
                false
            } else if (isTv && itemState.isScrubbing && itemState.pendingFocusTimeline) {
                transport.stepTvTimelineScrub(-1)
                true
            } else if (!sessionState.showHud && !drawerOpen && !hasError) {
                if (isTv) {
                    itemState.pendingFocusTimeline = true
                    sessionState.showHud = true
                    transport.stepTvTimelineScrub(-1)
                } else {
                    transport.seekByDelta(-skipBackSeconds * 1000L)
                }
                true
            } else {
                sessionState.hudInteractionTick++
                false
            }
        }
        Key.DirectionRight -> {
            if (isTv && itemState.upNextFocused) {
                false
            } else if (isTv && itemState.isScrubbing && itemState.pendingFocusTimeline) {
                transport.stepTvTimelineScrub(1)
                true
            } else if (!sessionState.showHud && !drawerOpen && !hasError) {
                if (isTv) {
                    itemState.pendingFocusTimeline = true
                    sessionState.showHud = true
                    transport.stepTvTimelineScrub(1)
                } else {
                    transport.seekByDelta(skipForwardSeconds * 1000L)
                }
                true
            } else {
                sessionState.hudInteractionTick++
                false
            }
        }
        Key.DirectionUp, Key.DirectionDown -> {
            if (!sessionState.showHud && !drawerOpen && !hasError) {
                sessionState.showHud = true
                sessionState.hudInteractionTick++
                true
            } else {
                sessionState.hudInteractionTick++
                false
            }
        }
        Key.Escape -> {
            transport.handlePlayerBack(
                isSkipPillVisible = isSkipPillVisible,
                activeSkipKey = activeSkipKey,
                isUpNextVisible = isUpNextVisible
            )
            true
        }
        else -> false
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun BoxScope.PlayerViewportAndTouchLayer(
    isUsingMpv: Boolean,
    exoPlayer: ExoPlayer,
    currentResizeMode: Int,
    playbackPreferences: PlaybackPreferences,
    isInPipMode: Boolean,
    isTv: Boolean,
    skipBackSeconds: Int,
    skipForwardSeconds: Int,
    resizeModes: List<Pair<Int, String>>,
    sessionState: PlayerSessionState,
    itemState: PlayerItemState,
    transport: PlayerTransportCoordinator
) {
    val mpvController = itemState.mpvController
    if (isUsingMpv && mpvController != null) {
        AndroidView(
            factory = { ctx -> mpvController.createSurfaceView(ctx) },
            onRelease = { sv -> mpvController.detachSurfaceView(sv) },
            modifier = Modifier.fillMaxSize()
        )
    } else {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    resizeMode = currentResizeMode
                    subtitleView?.visibility = android.view.View.VISIBLE
                    SubtitleStyleHelper.applyStyle(subtitleView, playbackPreferences)
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
                view.resizeMode = currentResizeMode
                view.subtitleView?.visibility = android.view.View.VISIBLE
                SubtitleStyleHelper.applyStyle(view.subtitleView, playbackPreferences)
            },
            onRelease = { view ->
                view.player = null
            },
            modifier = Modifier.fillMaxSize()
        )
    }

    val isLocked = sessionState.isLocked
    val hasDrawerOpen = itemState.drawerTab != null
    val resizeModeIndex = sessionState.resizeModeIndex
    val showHud = sessionState.showHud
    val brightnessLevel = sessionState.brightnessLevel
    val volumeFraction = sessionState.volumeFraction

    if (!isInPipMode && !isTv) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isLocked, hasDrawerOpen, skipBackSeconds, skipForwardSeconds, showHud) {
                    detectTapGestures(
                        onTap = {
                            if (hasDrawerOpen) {
                                itemState.drawerTab = null
                            } else {
                                sessionState.showHud = !sessionState.showHud
                                sessionState.hudInteractionTick++
                            }
                        },
                        onDoubleTap = { offset ->
                            if (!isLocked && !hasDrawerOpen) {
                                val isLeft = offset.x < size.width / 2f
                                val deltaMs = if (isLeft) -skipBackSeconds * 1000L else skipForwardSeconds * 1000L
                                transport.seekByDelta(deltaMs)
                            }
                        }
                    )
                }
                .pointerInput(isLocked, hasDrawerOpen, sessionState.isPlaying) {
                    if (isLocked || hasDrawerOpen) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val touchSlop = viewConfiguration.touchSlop
                        val triggered = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.size != 1) return@withTimeoutOrNull false
                                val change = pressed.first()
                                if ((change.position - down.position).getDistance() > touchSlop) {
                                    return@withTimeoutOrNull false
                                }
                            }
                            @Suppress("UNREACHABLE_CODE")
                            false
                        }
                        // withTimeoutOrNull returns null when timeout elapses without up/move/pinch
                        if (triggered == null && sessionState.isPlaying && !itemState.activeCompressedPassthrough) {
                            sessionState.isLongPressBoostActive = true
                            try {
                                waitForUpOrCancellation()
                            } finally {
                                sessionState.isLongPressBoostActive = false
                            }
                        }
                    }
                }
                .pointerInput(isLocked, hasDrawerOpen, brightnessLevel, volumeFraction) {
                    var dragStartX = 0f
                    detectVerticalDragGestures(
                        onDragStart = { offset -> dragStartX = offset.x },
                        onVerticalDrag = { _, dragAmount ->
                            if (isLocked || hasDrawerOpen) return@detectVerticalDragGestures
                            val delta = -dragAmount / (size.height * 0.62f)
                            if (dragStartX < size.width / 2f) {
                                transport.applyBrightnessFraction(sessionState.brightnessLevel + delta)
                            } else {
                                transport.applyVolumeFraction(sessionState.volumeFraction + delta)
                            }
                        }
                    )
                }
                .pointerInput(isLocked, hasDrawerOpen, resizeModeIndex) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var cumulativeZoom = 1f
                        var handledPinch = false
                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2 && !isLocked && !hasDrawerOpen) {
                                val zoomChange = event.calculateZoom()
                                if (zoomChange != 1f) {
                                    cumulativeZoom *= zoomChange
                                    event.changes.forEach { if (it.pressed) it.consume() }
                                    if (!handledPinch) {
                                        if (cumulativeZoom > 1.18f) {
                                            handledPinch = true
                                            if (sessionState.resizeModeIndex != 1) {
                                                sessionState.resizeModeIndex = 1
                                                sessionState.toastLabel = "Aspect: ${resizeModes[1].second}"
                                            }
                                        } else if (cumulativeZoom < 0.85f) {
                                            handledPinch = true
                                            if (sessionState.resizeModeIndex != 0) {
                                                sessionState.resizeModeIndex = 0
                                                sessionState.toastLabel = "Aspect: ${resizeModes[0].second}"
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

    if (sessionState.isBuffering && itemState.playerError == null && !isInPipMode) {
        CircularProgressIndicator(
            color = CinemaAmber,
            strokeWidth = 3.dp,
            modifier = Modifier
                .size(44.dp)
                .align(Alignment.Center)
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun BoxScope.PlayerOverlaysLayer(
    isTv: Boolean,
    isInPipMode: Boolean,
    isSmb: Boolean,
    isOffline: Boolean,
    isExternal: Boolean,
    initialItem: UnifiedMediaItem,
    nextEpisode: UnifiedMediaItem?,
    resizeModes: List<Pair<Int, String>>,
    currentResizeLabel: String,
    skipBackSeconds: Int,
    skipForwardSeconds: Int,
    displayedPos: Long,
    remainingMs: Long,
    hasVisualScrubPreview: Boolean,
    activeScrubChapter: String?,
    effectiveProfile: StreamProfile,
    qualityBadgeText: String,
    hasActiveSub: Boolean,
    directPlayOnly: Boolean,
    isUsingMpv: Boolean,
    playbackPreferences: PlaybackPreferences,
    isCastAvailable: Boolean,
    isCastConnected: Boolean,
    canUseSyncPlay: Boolean,
    syncPlayState: SyncPlayUiState,
    activeSkipSegment: SkipSegment?,
    isSkipPillVisible: Boolean,
    isUpNextVisible: Boolean,
    isEpisodeSession: Boolean,
    chapters: List<ChapterInfo> = emptyList(),
    mainActivity: MainActivity?,
    focusRefs: PlayerFocusRefs,
    sessionState: PlayerSessionState,
    itemState: PlayerItemState,
    transport: PlayerTransportCoordinator,
    externalPlayerLauncher: ManagedActivityResultLauncher<Intent, ActivityResult>,
    onUpdatePreferences: (PlaybackPreferences) -> Unit,
    onPlayNext: ((UnifiedMediaItem) -> Unit)?,
    onCastCurrentPlayback: (UnifiedMediaItem, Long) -> Unit,
    onOpenSyncPlayDialog: (() -> Unit)?,
    isTailscaleStream: Boolean = false,
    jellyfinSession: ServerSession? = null
) {
    PlayerFloatingFeedback(
        isTv = isTv,
        isInPipMode = isInPipMode,
        isLocked = sessionState.isLocked,
        hasDrawerOpen = itemState.drawerTab != null,
        hasPlayerError = itemState.playerError != null,
        seekBadgeText = sessionState.seekBadgeText,
        seekBadgeOnLeft = sessionState.seekBadgeOnLeft,
        toastLabel = sessionState.toastLabel,
        showBrightnessPill = sessionState.showBrightnessPill,
        brightnessLevel = sessionState.brightnessLevel,
        onApplyBrightness = { transport.applyBrightnessFraction(it) },
        showVolumePill = sessionState.showVolumePill,
        volumeFraction = sessionState.volumeFraction,
        onApplyVolume = { transport.applyVolumeFraction(it) }
    )

    PlayerCinemaFormatBadge(
        badge = itemState.visibleCinemaBadge,
        visible = itemState.visibleCinemaBadge != null &&
            !isInPipMode &&
            !sessionState.isLocked &&
            itemState.drawerTab == null &&
            itemState.playerError == null,
        showHud = sessionState.showHud && itemState.playerError == null && !isInPipMode && !(isTv && itemState.drawerTab != null),
        isTv = isTv
    )

    PlayerCinemaHud(
        visible = sessionState.showHud && itemState.playerError == null && !isInPipMode && !(isTv && itemState.drawerTab != null),
        isTv = isTv,
        isSmb = isSmb,
        isLocked = sessionState.isLocked,
        isPlaying = sessionState.isPlaying,
        initialItem = initialItem,
        resolvedLogoUrl = itemState.resolvedLogoUrl,
        logoLoadFailed = itemState.logoLoadFailed,
        onLogoError = { itemState.logoLoadFailed = true },
        currentResizeLabel = currentResizeLabel,
        skipBackSeconds = skipBackSeconds,
        skipForwardSeconds = skipForwardSeconds,
        displayedPos = displayedPos,
        bufferedMs = itemState.bufferedMs,
        durationMs = itemState.durationMs,
        remainingMs = remainingMs,
        showElapsedTime = sessionState.showElapsedTime,
        isScrubbing = itemState.isScrubbing,
        scrubDeltaMs = if (itemState.isScrubbing) itemState.scrubPositionMs - itemState.scrubOriginMs else 0L,
        scrubStepLabel = itemState.scrubStepLabel,
        scrubPreviewFrame = itemState.scrubPreviewFrame,
        hasVisualScrubPreview = hasVisualScrubPreview,
        scrubChapterTitle = activeScrubChapter,
        streamProfile = itemState.streamProfile,
        playbackSpeed = sessionState.playbackSpeed,
        sleepOption = sessionState.sleepOption,
        sleepRemainingMin = sessionState.sleepRemainingMin,
        qualityBadgeText = qualityBadgeText,
        hasActiveSub = hasActiveSub,
        chapters = chapters,
        abLoopState = itemState.abLoopState,
        playPauseFocusRequester = focusRefs.playPause,
        timelineFocusRequester = focusRefs.timeline,
        settingsFocusRequester = focusRefs.settings,
        speedFocusRequester = focusRefs.speed,
        sleepFocusRequester = focusRefs.sleep,
        streamFocusRequester = focusRefs.stream,
        subtitlesFocusRequester = focusRefs.subtitles,
        showEpisodesButton = isEpisodeSession,
        episodesFocusRequester = if (isTv && isEpisodeSession) focusRefs.episodes else null,
        infoFocusRequester = focusRefs.info,
        skipPillFocusRequester = focusRefs.skipPill,
        isSkipPillVisible = isSkipPillVisible,
        onHudFocusActivity = { sessionState.hudInteractionTick++ },
        onTvScrubStep = { transport.stepTvTimelineScrub(it) },
        onTvScrubCommit = { transport.commitTvTimelineScrub() },
        onBack = { transport.exitPlayerSafely() },
        onUnlock = {
            sessionState.isLocked = false
            sessionState.hudInteractionTick++
        },
        onLock = {
            sessionState.isLocked = true
            sessionState.hudInteractionTick++
        },
        onToggleOrientation = {
            sessionState.isLandscape = !sessionState.isLandscape
            sessionState.hudInteractionTick++
        },
        onEnterPip = { mainActivity?.enterPlayerPipMode(sessionState.videoWidth, sessionState.videoHeight) },
        onCycleResize = {
            sessionState.resizeModeIndex = (sessionState.resizeModeIndex + 1) % resizeModes.size
            sessionState.toastLabel = "Aspect: ${resizeModes[sessionState.resizeModeIndex].second}"
            sessionState.hudInteractionTick++
        },
        onSeekByDelta = { transport.seekByDelta(it) },
        onTogglePlayPause = {
            transport.toggleActivePlayPause()
            sessionState.hudInteractionTick++
        },
        onScrub = { nextMs ->
            if (!itemState.isScrubbing) itemState.scrubOriginMs = itemState.positionMs
            itemState.isScrubbing = true
            itemState.scrubPositionMs = nextMs
            sessionState.hudInteractionTick++
        },
        onScrubEnd = { finalMs ->
            transport.seekActivePlayer(finalMs)
            itemState.positionMs = finalMs
            itemState.latestPositionRef.set(finalMs)
            itemState.isScrubbing = false
            sessionState.hudInteractionTick++
        },
        onToggleElapsedTime = {
            sessionState.showElapsedTime = !sessionState.showElapsedTime
            sessionState.hudInteractionTick++
        },
        onOpenDrawer = { tab ->
            if (itemState.isScrubbing) transport.commitTvTimelineScrub()
            itemState.lastOpenedDrawerTab = tab
            itemState.drawerTab = tab
        },
        isCastAvailable = isCastAvailable,
        isCastConnected = isCastConnected,
        onOpenCast = {
            val handoffPos = transport.currentActivePositionMs().coerceAtLeast(0L)
            transport.exitPlayerSafely()
            onCastCurrentPlayback(initialItem, handoffPos)
        },
        syncPlayGroupName = syncPlayState.activeGroup?.groupName,
        syncPlayParticipantCount = syncPlayState.activeGroup?.participants?.size ?: 0,
        onOpenSyncPlay = if (canUseSyncPlay) onOpenSyncPlayDialog else null,
        isTailscaleStream = isTailscaleStream
    )

    val decodeModeLabel = when {
        isUsingMpv -> "MPV libplacebo"
        itemState.preferExtensionDecoders -> "FFmpeg"
        else -> "HW"
    }

    LongPressSpeedBoostPill(
        visible = sessionState.isLongPressBoostActive && !isInPipMode
    )

    StatsForNerdsOverlay(
        visible = sessionState.showStatsForNerds && !isInPipMode && itemState.playerError == null,
        decodeModeLabel = decodeModeLabel,
        telemetry = itemState.telemetry,
        droppedFrames = sessionState.liveDroppedFrames,
        bufferAheadSec = sessionState.liveBufferAheadSec,
        isTailscaleStream = isTailscaleStream
    )

    PlayerSkipSegmentPill(
        segment = activeSkipSegment,
        visible = isSkipPillVisible,
        showHud = sessionState.showHud,
        isTv = isTv,
        skipFocusRequester = focusRefs.skipPill,
        downFocusRequester = focusRefs.timeline,
        leftFocusRequester = focusRefs.playPause,
        onFocusChanged = { focused ->
            itemState.skipPillFocused = focused
            if (focused && sessionState.showHud) sessionState.hudInteractionTick++
        },
        onSkip = { seg ->
            transport.seekActivePlayer(seg.endMs)
            itemState.positionMs = seg.endMs
            itemState.latestPositionRef.set(seg.endMs)
            itemState.skipPillFocused = false
            sessionState.toastLabel = seg.type.buttonLabel
            sessionState.hudInteractionTick++
        }
    )

    PlayerUpNextCard(
        nextEpisode = nextEpisode,
        visible = isUpNextVisible,
        showHud = sessionState.showHud,
        autoPlayEnabled = playbackPreferences.autoPlayNextEpisode,
        countdownSec = itemState.upNextCountdownSec,
        isTv = isTv,
        playNowFocusRequester = focusRefs.upNextPlay,
        cancelFocusRequester = focusRefs.upNextCancel,
        onFocusChanged = { focused ->
            itemState.upNextFocused = focused
            if (focused && sessionState.showHud) sessionState.hudInteractionTick++
        },
        onPlayNow = { next ->
            itemState.upNextFocused = false
            onPlayNext?.invoke(next)
        },
        onCancel = {
            itemState.upNextFocused = false
            itemState.upNextDismissed = true
        }
    )

    PlayerAmbientPauseOverlay(
        visible = sessionState.ambientPauseVisible && isTv && !isInPipMode && itemState.drawerTab == null && itemState.playerError == null,
        title = initialItem.seriesName?.takeIf { it.isNotBlank() } ?: initialItem.name,
        subtitle = if (!initialItem.seriesName.isNullOrBlank()) {
            listOfNotNull(
                if (initialItem.seasonNumber != null && initialItem.episodeNumber != null) {
                    "S${initialItem.seasonNumber} E${initialItem.episodeNumber}"
                } else null,
                initialItem.name
            ).joinToString(" · ").takeIf { it.isNotBlank() }
        } else null,
        remainingMs = remainingMs,
        playbackSpeed = sessionState.playbackSpeed,
        shiftTick = sessionState.ambientShiftTick,
        onDismiss = {
            sessionState.ambientPauseVisible = false
            sessionState.showHud = true
            sessionState.hudInteractionTick++
        }
    )

    if (itemState.playerError != null && !isInPipMode) {
        PlayerErrorOverlay(
            errorMessage = itemState.playerError!!,
            errorDetail = itemState.playerErrorDetail,
            isOffline = isOffline,
            isSmb = isSmb,
            isHls = effectiveProfile.isHls,
            directPlayOnly = directPlayOnly,
            preferExtensionDecoders = itemState.preferExtensionDecoders,
            isUsingMpvEngine = isUsingMpv,
            canOpenExternalPlayer = true,
            onRetry = {
                itemState.autoRetryCount = 0
                itemState.directEndpointStage = 0
                itemState.playerError = null
                itemState.playerErrorDetail = null
                itemState.retryCounter++
            },
            onSwitchToMpv = { transport.switchToBuiltInMpv("Manual recovery") },
            onSwitchDirectPlay = {
                itemState.autoRetryCount = 0
                itemState.directEndpointStage = 0
                itemState.playerError = null
                itemState.playerErrorDetail = null
                itemState.streamProfile = StreamProfile.DIRECT
            },
            onEnableFfmpegMode = {
                itemState.autoRetryCount = 0
                itemState.directEndpointStage = 0
                itemState.playerError = null
                itemState.playerErrorDetail = null
                if (isUsingMpv) {
                    itemState.mpvFallbackTriggered = false
                    if (playbackPreferences.playerEngineMode.equals("mpv", ignoreCase = true)) {
                        onUpdatePreferences(playbackPreferences.copy(playerEngineMode = "auto"))
                    }
                }
                itemState.preferExtensionDecoders = true
                itemState.retryCounter++
            },
            onSwitchHls720 = {
                itemState.autoRetryCount = 0
                itemState.streamProfile = StreamProfile.HLS_720
                itemState.playerError = null
                itemState.playerErrorDetail = null
            },
            onOpenExternalPlayer = { transport.launchInExternalPlayer(externalPlayerLauncher) },
            onClose = { transport.exitPlayerSafely() }
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun PlayerDrawerLayer(
    activity: Activity?,
    exoPlayer: ExoPlayer,
    jellyfinSession: ServerSession?,
    initialItem: UnifiedMediaItem,
    isTv: Boolean,
    isInPipMode: Boolean,
    isExternal: Boolean,
    isOffline: Boolean,
    isSmb: Boolean,
    isUsingMpv: Boolean,
    directPlayOnly: Boolean,
    effectiveProfile: StreamProfile,
    playbackPreferences: PlaybackPreferences,
    displaySupportsDv: Boolean,
    displayHdrCaps: DisplayDynamicRangeCaps,
    hdmiAudioSummary: HdmiAudioCapabilitySummary,
    activeEngine: ActivePlayerEngine,
    activeEngineReason: String,
    resizeModes: List<Pair<Int, String>>,
    chapters: List<ChapterInfo>,
    hasActiveSub: Boolean,
    activeSeriesTrackKey: String?,
    pickLocalSubtitleLauncher: ManagedActivityResultLauncher<Array<String>, android.net.Uri?>,
    externalPlayerLauncher: ManagedActivityResultLauncher<Intent, ActivityResult>,
    sessionState: PlayerSessionState,
    itemState: PlayerItemState,
    seriesState: PlayerSeriesDrawerState,
    transport: PlayerTransportCoordinator,
    onUpdatePreferences: (PlaybackPreferences) -> Unit,
    onPlayNext: ((UnifiedMediaItem) -> Unit)?,
    onSaveSeriesTrackMemory: (String, String?, String?, String?, String?) -> Unit
) {
    PlayerSettingsDrawer(
        visible = itemState.drawerTab != null && !isInPipMode,
        drawerTab = itemState.drawerTab,
        trackSubTab = sessionState.trackSubTab,
        onSelectTrackSubTab = { sessionState.trackSubTab = it },
        telemetry = itemState.telemetry,
        isTv = isTv,
        isOffline = isOffline || isExternal,
        isSmb = isSmb,
        directPlayOnly = directPlayOnly,
        effectiveProfile = effectiveProfile,
        streamProfile = itemState.streamProfile,
        preferExtensionDecoders = itemState.preferExtensionDecoders,
        activeDirectEndpointLabel = itemState.activeDirectEndpointLabel,
        embeddedAudioTracks = itemState.embeddedAudioTracks,
        embeddedSubtitleTracks = itemState.embeddedSubtitleTracks,
        jfItem = itemState.jfItem,
        selectedServerAudioIndex = itemState.selectedServerAudioIndex,
        selectedExternalSubIndex = itemState.selectedExternalSubIndex,
        hasActiveSub = hasActiveSub,
        subtitleOffsetMs = itemState.subtitleOffsetMs,
        playbackPreferences = playbackPreferences,
        matchedDisplayHz = itemState.matchedDisplayHz,
        displaySupportsDv = displaySupportsDv,
        displayHdrCaps = displayHdrCaps,
        detectedDvProfile5 = itemState.detectedDvProfile5,
        hdmiAudioSummary = hdmiAudioSummary,
        activeCompressedPassthrough = itemState.activeCompressedPassthrough,
        activeEngine = activeEngine,
        activeEngineReason = activeEngineReason,
        onSelectEngineMode = { modeKey ->
            val curPos = transport.currentActivePositionMs()
            if (curPos > 0L) {
                itemState.latestPositionRef.set(curPos)
                itemState.positionMs = curPos
            }
            itemState.mpvFallbackTriggered = false
            itemState.mpvFallbackReason = ""
            onUpdatePreferences(playbackPreferences.copy(playerEngineMode = modeKey))
            sessionState.toastLabel = when (modeKey.lowercase()) {
                "mpv" -> "Playback Engine: Built-in MPV"
                "exoplayer" -> "Playback Engine: ExoPlayer"
                else -> "Playback Engine: Smart Auto"
            }
            itemState.drawerTab = null
        },
        resizeLabels = resizeModes.map { it.second },
        resizeModeIndex = sessionState.resizeModeIndex,
        chapters = chapters,
        playbackSpeed = sessionState.playbackSpeed,
        sleepOption = sessionState.sleepOption,
        initialItem = initialItem,
        episodeSeasons = seriesState.episodeSeasons,
        selectedEpisodeSeasonKey = seriesState.selectedEpisodeSeasonKey,
        seasonEpisodes = seriesState.selectedEpisodeSeasonKey?.let { seriesState.episodesBySeasonMap[it] }.orEmpty(),
        isLoadingEpisodes = seriesState.isLoadingEpisodes,
        episodesError = seriesState.episodesError,
        onSelectEpisodeSeason = { seriesState.selectedEpisodeSeasonKey = it },
        onRetryLoadEpisodes = {
            seriesState.episodesError = null
            seriesState.episodesReloadTick++
        },
        onSelectEpisode = { chosen ->
            if (chosen.id == initialItem.id) {
                itemState.drawerTab = null
            } else {
                val curPos = transport.currentActivePositionMs().coerceAtLeast(0L)
                val curDur = transport.currentActiveDurationMs().coerceAtLeast(itemState.durationMs)
                if (curPos > 0L) {
                    itemState.latestPositionRef.set(curPos)
                    itemState.positionMs = curPos
                }
                if (curDur > 0L) itemState.latestDurationRef.set(curDur)
                itemState.pausedByEpisodesDrawer = false
                itemState.drawerTab = null
                sessionState.hudInteractionTick++
                onPlayNext?.invoke(chosen)
            }
        },
        onDismiss = { itemState.drawerTab = null },
        pickedLocalSubName = itemState.pickedLocalSub?.displayName,
        onPickLocalSubtitle = if (!isTv) {
            {
                try {
                    pickLocalSubtitleLauncher.launch(arrayOf("*/*"))
                } catch (_: ActivityNotFoundException) {
                    sessionState.toastLabel = "No file manager or document picker is available on this device"
                }
            }
        } else null,
        audioOffsetMs = itemState.audioOffsetMs,
        onUpdateAudioOffset = { next ->
            itemState.audioOffsetMs = next
            if (isUsingMpv) {
                sessionState.toastLabel = if (next == 0L) "A/V Sync Reset" else String.format("Audio Sync %+d ms", next)
            }
        },
        isUsingMpv = isUsingMpv,
        secondarySubTrackId = itemState.secondarySubTrackId,
        onSelectSecondarySubtitle = { trackId ->
            itemState.secondarySubTrackId = trackId
            itemState.mpvController?.setSecondarySubtitleTrack(trackId)
            sessionState.toastLabel = if (trackId == null) "Secondary subtitle off" else "Dual subtitle enabled"
        },
        onSwitchToMpvForDualSubs = {
            transport.switchToBuiltInMpv("Dual Subtitles")
            itemState.drawerTab = null
        },
        abLoopState = itemState.abLoopState,
        onSetAbLoopA = {
            val pos = transport.currentActivePositionMs().coerceAtLeast(0L)
            itemState.abLoopState = AbLoopController.setPointA(itemState.abLoopState, pos)
            sessionState.toastLabel = "Loop A set at ${formatDurationMs(pos)}"
        },
        onSetAbLoopB = {
            val pos = transport.currentActivePositionMs().coerceAtLeast(0L)
            val updated = AbLoopController.setPointB(itemState.abLoopState, pos)
            itemState.abLoopState = updated
            if (updated.isActive) {
                sessionState.toastLabel = "Looping ${formatDurationMs(updated.startMs ?: 0L)} ↔ ${formatDurationMs(updated.endMs ?: 0L)}"
            } else {
                sessionState.toastLabel = "Loop B set — set A to start looping"
            }
        },
        onClearAbLoop = {
            itemState.abLoopState = AbLoopState()
            sessionState.toastLabel = "A-B loop cleared"
        },
        showStatsForNerds = sessionState.showStatsForNerds,
        onToggleStatsForNerds = { enabled ->
            sessionState.showStatsForNerds = enabled
        },
        jellyfinSession = jellyfinSession,
        onSelectEmbeddedAudio = { opt ->
            itemState.appliedAudioDisambiguation = true
            if (isUsingMpv) {
                opt.mpvTrackId?.let { itemState.mpvController?.selectAudioTrack(it) }
            } else {
                opt.group?.let { grp ->
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setOverrideForType(TrackSelectionOverride(grp.mediaTrackGroup, opt.trackIndex))
                        .build()
                }
            }
            val chosenLang = opt.language?.trim()?.takeIf { it.isNotBlank() } ?: "und"
            val chosenTitle = opt.trackTitle?.trim()?.takeIf { it.isNotBlank() } ?: opt.label.trim().takeIf { it.isNotBlank() }
            if (activeSeriesTrackKey != null) {
                onSaveSeriesTrackMemory(activeSeriesTrackKey, chosenLang, chosenTitle, null, null)
            }
            itemState.drawerTab = null
        },
        onSelectServerAudio = { trackIndex ->
            itemState.appliedAudioDisambiguation = true
            itemState.selectedServerAudioIndex = trackIndex
            if (!itemState.streamProfile.isHls) itemState.streamProfile = StreamProfile.HLS_1080
            val audioTrack = itemState.jfItem?.audioStreams?.firstOrNull { it.index == trackIndex }
            val chosenLang = audioTrack?.language?.trim()?.takeIf { it.isNotBlank() }
            val chosenTitle = audioTrack?.displayTitle?.trim()?.takeIf { it.isNotBlank() }
            if (activeSeriesTrackKey != null && (chosenLang != null || chosenTitle != null)) {
                onSaveSeriesTrackMemory(activeSeriesTrackKey, chosenLang, chosenTitle, null, null)
            }
            itemState.drawerTab = null
        },
        onDisableSubtitles = {
            itemState.appliedSubDisambiguation = true
            itemState.selectedExternalSubIndex = null
            itemState.pickedLocalSub = null
            if (isUsingMpv) {
                itemState.mpvController?.disableSubtitles()
            } else {
                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                    .buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
            }
            if (activeSeriesTrackKey != null) {
                onSaveSeriesTrackMemory(activeSeriesTrackKey, null, null, "off", null)
            }
            sessionState.toastLabel = "Subtitles off"
            itemState.drawerTab = null
        },
        onSelectEmbeddedSubtitle = { opt ->
            itemState.appliedSubDisambiguation = true
            itemState.selectedExternalSubIndex = null
            itemState.pickedLocalSub = null
            if (isUsingMpv) {
                opt.mpvTrackId?.let { itemState.mpvController?.selectSubtitleTrack(it) }
            } else {
                opt.group?.let { grp ->
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                        .setIgnoredTextSelectionFlags(0)
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setOverrideForType(TrackSelectionOverride(grp.mediaTrackGroup, opt.trackIndex))
                        .build()
                }
            }
            val chosenLang = opt.language?.trim()?.takeIf { it.isNotBlank() } ?: "und"
            val chosenTitle = opt.trackTitle?.trim()?.takeIf { it.isNotBlank() } ?: opt.label.trim().takeIf { it.isNotBlank() }
            if (activeSeriesTrackKey != null) {
                onSaveSeriesTrackMemory(activeSeriesTrackKey, null, null, chosenLang, chosenTitle)
            }
            sessionState.toastLabel = "Subtitles: ${opt.label}"
            itemState.drawerTab = null
        },
        onSelectExternalSubtitle = { trackIndex ->
            itemState.appliedSubDisambiguation = true
            itemState.pickedLocalSub = null
            val currentJf = itemState.jfItem ?: initialItem.jellyfinItem
            val subTrack = currentJf?.subtitleStreams?.firstOrNull { it.index == trackIndex }
            val subLabel = subTrack?.displayTitle ?: subTrack?.language?.uppercase() ?: "Subtitles"
            if (isUsingMpv && !isOffline && !isSmb && jellyfinSession != null && currentJf != null) {
                val subUrl = JellyfinClient.subtitleVttUrl(jellyfinSession, currentJf, trackIndex)
                itemState.mpvController?.addAndSelectExternalSubtitle(subUrl, subLabel)
            } else if (!isUsingMpv) {
                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                    .buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    .setIgnoredTextSelectionFlags(0)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .build()
            }
            itemState.selectedExternalSubIndex = trackIndex
            val chosenLang = subTrack?.language?.trim()?.takeIf { it.isNotBlank() }
            val chosenTitle = subTrack?.displayTitle?.trim()?.takeIf { it.isNotBlank() }
            if (activeSeriesTrackKey != null && (chosenLang != null || chosenTitle != null)) {
                onSaveSeriesTrackMemory(activeSeriesTrackKey, null, null, chosenLang, chosenTitle)
            }
            sessionState.toastLabel = "Subtitles: $subLabel"
            itemState.drawerTab = null
        },
        onUpdateSubtitleOffset = { itemState.subtitleOffsetMs = it },
        onUpdatePreferences = onUpdatePreferences,
        onToggleTvAutoFrameRate = { next ->
            onUpdatePreferences(playbackPreferences.copy(tvAutoFrameRate = next))
            if (!next) {
                TvFrameRateMatcher.restoreDefaultMode(activity)
                itemState.matchedDisplayHz = null
            }
            sessionState.toastLabel = if (next) "TV Frame-Rate Matching On" else "TV Frame-Rate Matching Off"
        },
        onSetPreferExtensionDecoders = { prefer ->
            itemState.preferExtensionDecoders = prefer
            itemState.drawerTab = null
        },
        onToggleDirectPlayOnly = { next ->
            onUpdatePreferences(playbackPreferences.copy(directPlayOnly = next))
            if (next) {
                itemState.streamProfile = StreamProfile.DIRECT
                itemState.directEndpointStage = 0
                sessionState.toastLabel = "Direct Play Only enabled — no server transcoding"
            } else {
                sessionState.toastLabel = "Server HLS transcoding allowed"
            }
        },
        onSelectStreamProfile = { profile ->
            itemState.directEndpointStage = 0
            itemState.streamProfile = profile
            itemState.drawerTab = null
        },
        onOpenExternalPlayer = { transport.launchInExternalPlayer(externalPlayerLauncher) },
        onSelectResizeMode = { idx ->
            sessionState.resizeModeIndex = idx
            itemState.drawerTab = null
        },
        onSeekChapter = { target ->
            transport.seekActivePlayer(target)
            itemState.positionMs = target
            itemState.latestPositionRef.set(target)
            itemState.drawerTab = null
        },
        onSelectPlaybackSpeed = { rate ->
            sessionState.playbackSpeed = rate
            itemState.drawerTab = null
        },
        onSelectSleepOption = { option ->
            sessionState.sleepOption = option
            sessionState.sleepEndMs = if (option.minutes > 0) System.currentTimeMillis() + option.minutes * 60_000L else 0L
            sessionState.toastLabel = if (option == SleepTimerOption.OFF) "Sleep timer off" else "Sleep timer: ${option.label}"
            itemState.drawerTab = null
        },
        onShowToast = { sessionState.toastLabel = it }
    )
}
