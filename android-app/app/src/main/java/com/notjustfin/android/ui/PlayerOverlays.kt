@file:OptIn(ExperimentalComposeUiApi::class)

package com.notjustfin.android.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.notjustfin.android.data.AbLoopState
import com.notjustfin.android.data.AmbientFinishTimeFormatter
import com.notjustfin.android.data.ChapterInfo
import com.notjustfin.android.data.UnifiedMediaItem
import com.notjustfin.android.player.CinemaFormatBadge
import com.notjustfin.android.player.CinemaVideoBadge
import com.notjustfin.android.player.ScrubPreviewFrame
import com.notjustfin.android.player.SkipSegment
import com.notjustfin.android.tv.LocalIsTv
import com.notjustfin.android.ui.theme.CarbonElevated
import com.notjustfin.android.ui.theme.CarbonSurface
import com.notjustfin.android.ui.theme.CinemaAmber
import com.notjustfin.android.ui.theme.ElectricCyan
import com.notjustfin.android.ui.theme.FocusHaloWhite
import com.notjustfin.android.ui.theme.GlassSurface
import com.notjustfin.android.ui.theme.HairlineBorder
import com.notjustfin.android.ui.theme.ObsidianBg
import com.notjustfin.android.ui.theme.TextMuted
import com.notjustfin.android.ui.theme.TextPrimary
import com.notjustfin.android.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun BoxScope.PlayerFloatingFeedback(
    isTv: Boolean,
    isInPipMode: Boolean,
    isLocked: Boolean,
    hasDrawerOpen: Boolean,
    hasPlayerError: Boolean,
    seekBadgeText: String?,
    seekBadgeOnLeft: Boolean,
    toastLabel: String?,
    showBrightnessPill: Boolean,
    brightnessLevel: Float,
    onApplyBrightness: (Float) -> Unit,
    showVolumePill: Boolean,
    volumeFraction: Float,
    onApplyVolume: (Float) -> Unit
) {
    // Double-Tap Seek Feedback Badge (-10s / +30s)
    AnimatedVisibility(
        visible = seekBadgeText != null && !isInPipMode,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .align(if (seekBadgeOnLeft) Alignment.CenterStart else Alignment.CenterEnd)
            .padding(horizontal = 64.dp)
    ) {
        Surface(
            color = GlassSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, HairlineBorder)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = if (seekBadgeOnLeft) Icons.Default.Replay10 else Icons.Default.Forward30,
                    contentDescription = null,
                    tint = CinemaAmber,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = seekBadgeText ?: "",
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    // Brief Floating Toast (Fit / Zoom / Fill / Sleep Timer / Mode switches)
    AnimatedVisibility(
        visible = toastLabel != null && !isInPipMode,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 24.dp)
    ) {
        Surface(
            color = GlassSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, HairlineBorder)
        ) {
            Text(
                text = toastLabel ?: "",
                color = TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }
    }

    // Left-Edge Vertical Brightness Pill (shown on mobile left swipe)
    AnimatedVisibility(
        visible = !isTv && showBrightnessPill && !isInPipMode && !isLocked && !hasDrawerOpen && !hasPlayerError,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .align(Alignment.CenterStart)
            .padding(start = 18.dp)
    ) {
        SideVerticalSliderPill(
            icon = Icons.Default.Brightness6,
            fraction = brightnessLevel,
            onDragFraction = onApplyBrightness
        )
    }

    // Right-Edge Vertical Volume Pill (shown on mobile right swipe; TV uses physical TV remote volume)
    AnimatedVisibility(
        visible = !isTv && showVolumePill && !isInPipMode && !isLocked && !hasDrawerOpen && !hasPlayerError,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .padding(end = 18.dp)
    ) {
        SideVerticalSliderPill(
            icon = if (volumeFraction <= 0.01f) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
            fraction = volumeFraction,
            onDragFraction = onApplyVolume
        )
    }
}

/**
 * Authentic OLED TV / Cinema-style top-right format badge displayed briefly (~3.5s) when HDR,
 * Dolby Vision, Atmos, TrueHD, or DTS playback begins, then fading out smoothly.
 */
@Composable
internal fun BoxScope.PlayerCinemaFormatBadge(
    badge: CinemaFormatBadge?,
    visible: Boolean,
    showHud: Boolean,
    isTv: Boolean
) {
    val topPadding by animateDpAsState(
        targetValue = when {
            showHud && isTv -> 84.dp
            showHud -> 64.dp
            isTv -> 28.dp
            else -> 18.dp
        },
        label = "cinemaBadgeTopPad"
    )

    AnimatedVisibility(
        visible = visible && badge != null && !badge.isEmpty,
        enter = fadeIn(animationSpec = tween(durationMillis = 360)) +
            slideInVertically(animationSpec = tween(durationMillis = 360)) { -it / 3 },
        exit = fadeOut(animationSpec = tween(durationMillis = 520)) +
            slideOutVertically(animationSpec = tween(durationMillis = 520)) { -it / 4 },
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(
                top = topPadding,
                end = if (isTv) 34.dp else 20.dp
            )
    ) {
        if (badge != null && !badge.isEmpty) {
            val videoText = badge.videoDisplayText
            val audioText = badge.audio?.label
            val videoAccent = when (badge.video) {
                CinemaVideoBadge.DOLBY_VISION -> Color(0xFFFFD166)
                CinemaVideoBadge.HDR10_PLUS -> Color(0xFFF5A623)
                CinemaVideoBadge.HDR10 -> Color(0xFFFBBF24)
                CinemaVideoBadge.HLG -> Color(0xFF93C5FD)
                null -> TextPrimary
            }
            val audioAccent = Color(0xFF67E8F9)

            Surface(
                color = Color(0xD90A0C12),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (badge.video != null) videoAccent.copy(alpha = 0.45f) else audioAccent.copy(alpha = 0.40f)
                ),
                shadowElevation = 10.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(
                        horizontal = if (isTv) 16.dp else 12.dp,
                        vertical = if (isTv) 9.dp else 7.dp
                    )
                ) {
                    if (!videoText.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (isTv) 7.dp else 6.dp)
                                    .clip(CircleShape)
                                    .background(videoAccent)
                            )
                            Text(
                                text = videoText,
                                color = videoAccent,
                                fontSize = if (isTv) 13.sp else 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.1.sp,
                                maxLines = 1
                            )
                        }
                    }

                    if (!videoText.isNullOrBlank() && !audioText.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(if (isTv) 14.dp else 12.dp)
                                .background(Color.White.copy(alpha = 0.24f))
                        )
                    }

                    if (!audioText.isNullOrBlank()) {
                        Text(
                            text = audioText,
                            color = audioAccent,
                            fontSize = if (isTv) 12.sp else 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.9.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun BoxScope.PlayerSkipSegmentPill(
    segment: SkipSegment?,
    visible: Boolean,
    showHud: Boolean,
    onSkip: (SkipSegment) -> Unit,
    isTv: Boolean = false,
    skipFocusRequester: FocusRequester = remember { FocusRequester() },
    downFocusRequester: FocusRequester? = null,
    leftFocusRequester: FocusRequester? = null,
    onFocusChanged: (Boolean) -> Unit = {}
) {
    AnimatedVisibility(
        visible = visible && segment != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(
                end = if (isTv) 32.dp else 24.dp,
                bottom = if (showHud) (if (isTv) 152.dp else 122.dp) else 44.dp
            )
    ) {
        if (segment != null) {
            if (isTv) {
                TvPlayerPillButton(
                    icon = Icons.Default.SkipNext,
                    label = segment.type.buttonLabel,
                    active = true,
                    modifier = Modifier
                        .focusRequester(skipFocusRequester)
                        .onFocusChanged { onFocusChanged(it.isFocused) }
                        .focusProperties {
                            right = FocusRequester.Cancel
                            if (showHud && downFocusRequester != null) {
                                down = downFocusRequester
                            }
                            if (showHud && leftFocusRequester != null) {
                                left = leftFocusRequester
                            }
                        },
                    onClick = { onSkip(segment) }
                )
            } else {
                Surface(
                    color = GlassSurface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.2.dp, CinemaAmber.copy(alpha = 0.72f)),
                    modifier = Modifier.bouncyClickable(
                        scaleDown = 0.94f,
                        focusShape = RoundedCornerShape(14.dp),
                        focusScale = 1.06f
                    ) {
                        onSkip(segment)
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = segment.type.buttonLabel,
                            tint = CinemaAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = segment.type.buttonLabel,
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun BoxScope.PlayerUpNextCard(
    nextEpisode: UnifiedMediaItem?,
    visible: Boolean,
    showHud: Boolean,
    autoPlayEnabled: Boolean,
    countdownSec: Int,
    onPlayNow: (UnifiedMediaItem) -> Unit,
    onCancel: () -> Unit,
    isTv: Boolean = false,
    playNowFocusRequester: FocusRequester = remember { FocusRequester() },
    cancelFocusRequester: FocusRequester = remember { FocusRequester() },
    onFocusChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    AnimatedVisibility(
        visible = visible && nextEpisode != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(
                end = if (isTv) 32.dp else 24.dp,
                bottom = if (showHud) (if (isTv) 152.dp else 118.dp) else 36.dp
            )
    ) {
        if (nextEpisode != null) {
            Surface(
                color = GlassSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier
                    .widthIn(min = 280.dp, max = 380.dp)
                    .onFocusChanged { onFocusChanged(it.hasFocus) }
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val thumbUrl = nextEpisode.backdropUrl.ifBlank { nextEpisode.posterUrl }
                        if (thumbUrl.isNotBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(thumbUrl).crossfade(true).build(),
                                contentDescription = nextEpisode.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(86.dp)
                                    .height(50.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Spacer(Modifier.width(12.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            val epBadge = if (nextEpisode.seasonNumber != null && nextEpisode.episodeNumber != null) {
                                "UP NEXT · S${nextEpisode.seasonNumber} E${nextEpisode.episodeNumber}"
                            } else {
                                "UP NEXT"
                            }
                            Text(
                                text = epBadge,
                                color = CinemaAmber,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.7.sp
                            )
                            Text(
                                text = nextEpisode.name,
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (autoPlayEnabled) {
                                Text(
                                    text = "Playing in ${countdownSec}s",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }

                    if (autoPlayEnabled) {
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { ((10 - countdownSec) / 10f).coerceIn(0f, 1f) },
                            color = CinemaAmber,
                            trackColor = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isTv) {
                            TvPlayerPillButton(
                                icon = Icons.Default.PlayArrow,
                                label = "Play Now",
                                active = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(playNowFocusRequester)
                                    .focusProperties {
                                        left = FocusRequester.Cancel
                                        right = cancelFocusRequester
                                    },
                                onClick = { onPlayNow(nextEpisode) }
                            )
                            TvPlayerPillButton(
                                icon = Icons.Default.Close,
                                label = "Cancel",
                                modifier = Modifier
                                    .focusRequester(cancelFocusRequester)
                                    .focusProperties {
                                        left = playNowFocusRequester
                                        right = FocusRequester.Cancel
                                    },
                                onClick = onCancel
                            )
                        } else {
                            Button(
                                onClick = { onPlayNow(nextEpisode) },
                                colors = ButtonDefaults.buttonColors(containerColor = CinemaAmber, contentColor = ObsidianBg),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Play Now", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            Surface(
                                color = CarbonElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, HairlineBorder),
                                modifier = Modifier.bouncyClickable(
                                    scaleDown = 0.94f,
                                    focusShape = RoundedCornerShape(10.dp),
                                    focusScale = 1.04f,
                                    onClick = onCancel
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Cancel", tint = TextSecondary, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Cancel", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlayerCinemaHud(
    visible: Boolean,
    isTv: Boolean,
    isSmb: Boolean,
    isLocked: Boolean,
    isPlaying: Boolean,
    initialItem: UnifiedMediaItem,
    resolvedLogoUrl: String,
    logoLoadFailed: Boolean,
    onLogoError: () -> Unit,
    currentResizeLabel: String,
    skipBackSeconds: Int,
    skipForwardSeconds: Int,
    displayedPos: Long,
    bufferedMs: Long,
    durationMs: Long,
    remainingMs: Long,
    showElapsedTime: Boolean,
    isScrubbing: Boolean,
    scrubDeltaMs: Long,
    scrubStepLabel: String,
    scrubPreviewFrame: ScrubPreviewFrame? = null,
    hasVisualScrubPreview: Boolean = false,
    scrubChapterTitle: String? = null,
    streamProfile: StreamProfile,
    playbackSpeed: Float,
    sleepOption: SleepTimerOption,
    sleepRemainingMin: Int,
    qualityBadgeText: String,
    hasActiveSub: Boolean,
    chapters: List<ChapterInfo> = emptyList(),
    abLoopState: AbLoopState = AbLoopState(),
    playPauseFocusRequester: FocusRequester,
    timelineFocusRequester: FocusRequester,
    settingsFocusRequester: FocusRequester,
    speedFocusRequester: FocusRequester,
    sleepFocusRequester: FocusRequester,
    streamFocusRequester: FocusRequester,
    subtitlesFocusRequester: FocusRequester,
    infoFocusRequester: FocusRequester,
    skipPillFocusRequester: FocusRequester? = null,
    isSkipPillVisible: Boolean = false,
    onHudFocusActivity: () -> Unit,
    onTvScrubStep: (Int) -> Unit,
    onTvScrubCommit: () -> Unit,
    onBack: () -> Unit,
    onUnlock: () -> Unit,
    onLock: () -> Unit,
    onToggleOrientation: () -> Unit,
    onEnterPip: () -> Unit,
    onCycleResize: () -> Unit,
    onSeekByDelta: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onScrub: (Long) -> Unit,
    onScrubEnd: (Long) -> Unit,
    onToggleElapsedTime: () -> Unit,
    onOpenDrawer: (PlayerDrawerTab) -> Unit,
    showEpisodesButton: Boolean = false,
    episodesFocusRequester: FocusRequester? = null,
    isCastAvailable: Boolean = false,
    isCastConnected: Boolean = false,
    onOpenCast: () -> Unit = {},
    syncPlayGroupName: String? = null,
    syncPlayParticipantCount: Int = 0,
    onOpenSyncPlay: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val backFocusRequester = remember { FocusRequester() }
    val syncPlayFocusRequester = remember { FocusRequester() }
    val aspectFocusRequester = remember { FocusRequester() }
    val rewindFocusRequester = remember { FocusRequester() }
    val forwardFocusRequester = remember { FocusRequester() }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.fillMaxSize()
    ) {
        if (isLocked) {
            Box(modifier = Modifier.fillMaxSize()) {
                Surface(
                    color = GlassSurface,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(20.dp)
                        .bouncyClickable(onClick = onUnlock)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Icon(Icons.Default.LockOpen, contentDescription = "Unlock", tint = CinemaAmber, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Unlock Screen", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                // ROW 1 — TOP BAR: Back + Transparent Title Logo + Utility Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.84f), Color.Transparent)
                            )
                        )
                        .then(if (!isTv) Modifier.displayCutoutPadding() else Modifier)
                        .padding(
                            horizontal = if (isTv) 32.dp else 20.dp,
                            vertical = if (isTv) 20.dp else 14.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isTv) {
                            TvPlayerPillButton(
                                icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                label = "Back",
                                onFocused = onHudFocusActivity,
                                modifier = Modifier
                                    .focusRequester(backFocusRequester)
                                    .focusProperties {
                                        up = FocusRequester.Cancel
                                        left = FocusRequester.Cancel
                                        right = aspectFocusRequester
                                        down = playPauseFocusRequester
                                    },
                                onClick = onBack
                            )
                        } else {
                            MinimalHudIconButton(
                                icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Back",
                                iconSize = 30.dp,
                                onClick = onBack
                            )
                        }
                        Spacer(Modifier.width(if (isTv) 16.dp else 10.dp))

                        if (resolvedLogoUrl.isNotBlank() && !logoLoadFailed) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(resolvedLogoUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = initialItem.seriesName ?: initialItem.name,
                                    contentScale = ContentScale.Fit,
                                    onError = { onLogoError() },
                                    modifier = Modifier
                                        .heightIn(max = if (isTv) 52.dp else 48.dp)
                                        .widthIn(max = if (isTv) 210.dp else 175.dp)
                                )
                                if (initialItem.seasonNumber != null && initialItem.episodeNumber != null) {
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = "S${initialItem.seasonNumber} E${initialItem.episodeNumber}",
                                        color = TextSecondary,
                                        fontSize = if (isTv) 13.sp else 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        } else {
                            Column {
                                Text(
                                    text = if (!initialItem.seriesName.isNullOrBlank()) {
                                        initialItem.seriesName
                                    } else {
                                        initialItem.name
                                    },
                                    color = Color.White,
                                    fontSize = if (isTv) 18.sp else 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!initialItem.seriesName.isNullOrBlank() || (initialItem.seasonNumber != null && initialItem.episodeNumber != null)) {
                                    val subTitle = listOfNotNull(
                                        if (initialItem.seasonNumber != null && initialItem.episodeNumber != null) {
                                            "S${initialItem.seasonNumber} E${initialItem.episodeNumber}"
                                        } else null,
                                        if (!initialItem.seriesName.isNullOrBlank()) initialItem.name else null
                                    ).joinToString(" · ")
                                    if (subTitle.isNotBlank()) {
                                        Text(
                                            text = subTitle,
                                            color = TextSecondary,
                                            fontSize = if (isTv) 13.sp else 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (abLoopState.isActive) {
                            Surface(
                                color = ElectricCyan.copy(alpha = 0.20f),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.72f))
                            ) {
                                Text(
                                    text = "A↔B",
                                    color = ElectricCyan,
                                    fontSize = if (isTv) 12.sp else 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                        if (!isTv) {
                            if (onOpenSyncPlay != null) {
                                val syncActive = !syncPlayGroupName.isNullOrBlank()
                                Surface(
                                    color = if (syncActive) CinemaAmber.copy(alpha = 0.22f) else GlassSurface,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (syncActive) CinemaAmber.copy(alpha = 0.72f) else HairlineBorder
                                    ),
                                    modifier = Modifier.bouncyClickable(
                                        scaleDown = 0.92f,
                                        focusShape = RoundedCornerShape(999.dp),
                                        focusScale = 1.05f,
                                        onClick = onOpenSyncPlay
                                    )
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Groups,
                                            contentDescription = "SyncPlay Watch Together",
                                            tint = if (syncActive) CinemaAmber else Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        if (syncActive) {
                                            Text(
                                                text = if (syncPlayParticipantCount > 0) "${syncPlayParticipantCount}" else "Sync",
                                                color = CinemaAmber,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                            if (isCastAvailable) {
                                MinimalHudIconButton(
                                    icon = if (isCastConnected) Icons.Default.CastConnected else Icons.Default.Cast,
                                    contentDescription = if (isCastConnected) "Chromecast connected" else "Cast to Chromecast",
                                    tint = if (isCastConnected) ElectricCyan else Color.White,
                                    onClick = onOpenCast
                                )
                            }
                            MinimalHudIconButton(
                                icon = Icons.Default.Lock,
                                contentDescription = "Lock screen",
                                onClick = onLock
                            )
                            MinimalHudIconButton(
                                icon = Icons.Default.ScreenRotation,
                                contentDescription = "Rotate orientation",
                                onClick = onToggleOrientation
                            )
                            MinimalHudIconButton(
                                icon = Icons.Default.PictureInPictureAlt,
                                contentDescription = "Picture-in-Picture",
                                onClick = onEnterPip
                            )
                            MinimalHudIconButton(
                                icon = Icons.Default.Fullscreen,
                                contentDescription = "Aspect ratio $currentResizeLabel",
                                onClick = onCycleResize
                            )
                            Spacer(Modifier.width(2.dp))
                            Surface(
                                color = GlassSurface,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, HairlineBorder),
                                modifier = Modifier
                                    .size(40.dp)
                                    .bouncyClickable(
                                        scaleDown = 0.9f,
                                        focusShape = CircleShape,
                                        focusScale = 1.08f,
                                        onClick = onBack
                                    )
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close player",
                                        tint = Color.White,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        } else {
                            if (onOpenSyncPlay != null) {
                                val syncActive = !syncPlayGroupName.isNullOrBlank()
                                val syncLabel = if (syncActive) {
                                    "SyncPlay · ${syncPlayParticipantCount.coerceAtLeast(1)}"
                                } else {
                                    "SyncPlay"
                                }
                                TvPlayerPillButton(
                                    icon = Icons.Default.Groups,
                                    label = syncLabel,
                                    active = syncActive,
                                    onFocused = onHudFocusActivity,
                                    modifier = Modifier
                                        .focusRequester(syncPlayFocusRequester)
                                        .focusProperties {
                                            up = FocusRequester.Cancel
                                            left = backFocusRequester
                                            right = aspectFocusRequester
                                            down = playPauseFocusRequester
                                        },
                                    onClick = onOpenSyncPlay
                                )
                            }
                            TvPlayerPillButton(
                                icon = Icons.Default.Fullscreen,
                                label = "Aspect · $currentResizeLabel",
                                onFocused = onHudFocusActivity,
                                modifier = Modifier
                                    .focusRequester(aspectFocusRequester)
                                    .focusProperties {
                                        up = FocusRequester.Cancel
                                        left = if (onOpenSyncPlay != null) syncPlayFocusRequester else backFocusRequester
                                        right = FocusRequester.Cancel
                                        down = playPauseFocusRequester
                                    },
                                onClick = onCycleResize
                            )
                        }
                    }
                }

                // ROW 2 — CENTER TRANSPORT CONTROLS: -10s  |  Pause/Play  |  +30s
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isTv) 18.dp else 42.dp)
                ) {
                    if (isTv) {
                        TvPlayerTransportButton(
                            icon = Icons.Default.Replay10,
                            label = "-${skipBackSeconds}s",
                            isPrimary = false,
                            onFocused = onHudFocusActivity,
                            modifier = Modifier
                                .focusRequester(rewindFocusRequester)
                                .focusProperties {
                                    up = backFocusRequester
                                    left = FocusRequester.Cancel
                                    right = playPauseFocusRequester
                                    down = timelineFocusRequester
                                },
                            onClick = { onSeekByDelta(-skipBackSeconds * 1000L) }
                        )

                        TvPlayerTransportButton(
                            icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            label = if (isPlaying) "Pause" else "Play",
                            isPrimary = true,
                            onFocused = onHudFocusActivity,
                            modifier = Modifier
                                .focusRequester(playPauseFocusRequester)
                                .focusProperties {
                                    up = backFocusRequester
                                    left = rewindFocusRequester
                                    right = forwardFocusRequester
                                    down = timelineFocusRequester
                                },
                            onClick = onTogglePlayPause
                        )

                        TvPlayerTransportButton(
                            icon = Icons.Default.Forward30,
                            label = "+${skipForwardSeconds}s",
                            isPrimary = false,
                            onFocused = onHudFocusActivity,
                            modifier = Modifier
                                .focusRequester(forwardFocusRequester)
                                .focusProperties {
                                    up = aspectFocusRequester
                                    left = playPauseFocusRequester
                                    right = if (isSkipPillVisible && skipPillFocusRequester != null) {
                                        skipPillFocusRequester
                                    } else {
                                        FocusRequester.Cancel
                                    }
                                    down = timelineFocusRequester
                                },
                            onClick = { onSeekByDelta(skipForwardSeconds * 1000L) }
                        )
                    } else {
                        MinimalHudIconButton(
                            icon = Icons.Default.Replay10,
                            contentDescription = "Rewind $skipBackSeconds seconds",
                            iconSize = 36.dp,
                            hitSize = 56.dp,
                            onClick = { onSeekByDelta(-skipBackSeconds * 1000L) }
                        )

                        MinimalHudIconButton(
                            icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            iconSize = 54.dp,
                            hitSize = 72.dp,
                            modifier = Modifier.focusRequester(playPauseFocusRequester),
                            onClick = onTogglePlayPause
                        )

                        MinimalHudIconButton(
                            icon = Icons.Default.Forward30,
                            contentDescription = "Forward $skipForwardSeconds seconds",
                            iconSize = 36.dp,
                            hitSize = 56.dp,
                            onClick = { onSeekByDelta(skipForwardSeconds * 1000L) }
                        )
                    }
                }

                // ROW 3 & ROW 4 — BOTTOM TIMELINE SCRUBBER & ACTION BAR
                val density = LocalDensity.current
                var previewContainerWidthPx by remember { mutableFloatStateOf(1f) }
                var seekBarLeftPx by remember { mutableFloatStateOf(0f) }
                var seekBarWidthPx by remember { mutableFloatStateOf(1f) }
                var previewCardWidthPx by remember { mutableFloatStateOf(0f) }
                val safeHudDuration = durationMs.coerceAtLeast(1L)
                val hudProgressFrac = (displayedPos.toFloat() / safeHudDuration.toFloat()).coerceIn(0f, 1f)
                val fallbackCardWidthPx = with(density) {
                    (if (hasVisualScrubPreview) (if (isTv) 224.dp else 168.dp) else 130.dp).toPx()
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.90f))
                            )
                        )
                        .padding(
                            start = if (isTv) 32.dp else 24.dp,
                            end = if (isTv) 32.dp else 24.dp,
                            top = if (isTv) 20.dp else 16.dp,
                            bottom = if (isTv) 22.dp else 14.dp
                        )
                ) {
                    // Unclipped floating scrub preview card tracking directly above the moving thumb
                    AnimatedVisibility(
                        visible = isScrubbing,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    ) {
                        val effectiveCardW = if (previewCardWidthPx > 0f) previewCardWidthPx else fallbackCardWidthPx
                        val thumbCenterX = seekBarLeftPx + hudProgressFrac * seekBarWidthPx
                        val clampedOffsetX = (thumbCenterX - effectiveCardW / 2f)
                            .coerceIn(0f, (previewContainerWidthPx - effectiveCardW).coerceAtLeast(0f))
                            .roundToInt()
                        Box(modifier = Modifier.fillMaxWidth()) {
                            ScrubPreviewCard(
                                positionMs = displayedPos,
                                scrubDeltaMs = scrubDeltaMs,
                                scrubStepLabel = scrubStepLabel,
                                chapterTitle = scrubChapterTitle,
                                previewFrame = scrubPreviewFrame,
                                hasVisualPreview = hasVisualScrubPreview,
                                isTv = isTv,
                                modifier = Modifier
                                    .offset { IntOffset(clampedOffsetX, 0) }
                                    .onSizeChanged { previewCardWidthPx = it.width.toFloat() }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { previewContainerWidthPx = it.width.toFloat().coerceAtLeast(1f) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isTv) {
                            Text(
                                text = formatDurationMs(displayedPos),
                                color = if (isScrubbing) CinemaAmber else Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(end = 14.dp)
                            )
                        }
                        CinemaSeekBar(
                            positionMs = displayedPos,
                            bufferedMs = bufferedMs,
                            durationMs = durationMs,
                            isTv = isTv,
                            isScrubbing = isScrubbing,
                            chapters = chapters,
                            abLoopState = abLoopState,
                            onScrub = onScrub,
                            onScrubEnd = onScrubEnd,
                            onTvScrubStep = onTvScrubStep,
                            onTvScrubCommit = onTvScrubCommit,
                            onTogglePlayPause = onTogglePlayPause,
                            onFocused = onHudFocusActivity,
                            modifier = Modifier
                                .weight(1f)
                                .onGloballyPositioned { coords ->
                                    seekBarLeftPx = coords.positionInParent().x
                                    seekBarWidthPx = coords.size.width.toFloat().coerceAtLeast(1f)
                                }
                                .then(
                                    if (isTv) {
                                        Modifier
                                            .focusRequester(timelineFocusRequester)
                                            .focusProperties {
                                                up = playPauseFocusRequester
                                                down = settingsFocusRequester
                                            }
                                    } else Modifier
                                )
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = if (isTv) {
                                formatDurationMs(durationMs)
                            } else if (showElapsedTime) {
                                "${formatDurationMs(displayedPos)} / ${formatDurationMs(durationMs)}"
                            } else {
                                formatDurationMs(remainingMs)
                            },
                            color = Color.White,
                            fontSize = if (isTv) 13.sp else 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .then(if (!isTv) Modifier.clickable(onClick = onToggleElapsedTime) else Modifier)
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }

                    Spacer(Modifier.height(if (isTv) 14.dp else 10.dp))

                    if (isTv) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TvPlayerPillButton(
                                    icon = Icons.Default.Settings,
                                    label = "Settings",
                                    active = streamProfile != StreamProfile.DIRECT,
                                    onFocused = onHudFocusActivity,
                                    modifier = Modifier
                                        .focusRequester(settingsFocusRequester)
                                        .focusProperties {
                                            up = timelineFocusRequester
                                            down = FocusRequester.Cancel
                                            left = FocusRequester.Cancel
                                            right = speedFocusRequester
                                        },
                                    onClick = { onOpenDrawer(PlayerDrawerTab.SETTINGS) }
                                )

                                TvPlayerPillButton(
                                    icon = Icons.Default.Speed,
                                    label = if (playbackSpeed != 1f) "${playbackSpeed}x" else "Speed",
                                    active = playbackSpeed != 1f,
                                    onFocused = onHudFocusActivity,
                                    modifier = Modifier
                                        .focusRequester(speedFocusRequester)
                                        .focusProperties {
                                            up = timelineFocusRequester
                                            down = FocusRequester.Cancel
                                            left = settingsFocusRequester
                                            right = sleepFocusRequester
                                        },
                                    onClick = { onOpenDrawer(PlayerDrawerTab.SPEED) }
                                )

                                TvPlayerPillButton(
                                    icon = Icons.Default.Bedtime,
                                    label = when {
                                        sleepOption == SleepTimerOption.OFF -> "Sleep"
                                        sleepOption.endOfVideo -> "End of Video"
                                        else -> "${sleepRemainingMin}m"
                                    },
                                    active = sleepOption != SleepTimerOption.OFF,
                                    onFocused = onHudFocusActivity,
                                    modifier = Modifier
                                        .focusRequester(sleepFocusRequester)
                                        .focusProperties {
                                            up = timelineFocusRequester
                                            down = FocusRequester.Cancel
                                            left = speedFocusRequester
                                            right = streamFocusRequester
                                        },
                                    onClick = { onOpenDrawer(PlayerDrawerTab.SLEEP) }
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TvPlayerPillButton(
                                    icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    label = qualityBadgeText,
                                    active = false,
                                    onFocused = onHudFocusActivity,
                                    modifier = Modifier
                                        .focusRequester(streamFocusRequester)
                                        .focusProperties {
                                            up = timelineFocusRequester
                                            down = FocusRequester.Cancel
                                            left = sleepFocusRequester
                                            right = subtitlesFocusRequester
                                        },
                                    onClick = { onOpenDrawer(if (isSmb) PlayerDrawerTab.INFO else PlayerDrawerTab.SETTINGS) }
                                )

                                TvPlayerPillButton(
                                    icon = Icons.Default.Subtitles,
                                    label = "Audio & Subs",
                                    active = hasActiveSub,
                                    onFocused = onHudFocusActivity,
                                    modifier = Modifier
                                        .focusRequester(subtitlesFocusRequester)
                                        .focusProperties {
                                            up = timelineFocusRequester
                                            down = FocusRequester.Cancel
                                            left = streamFocusRequester
                                            right = if (showEpisodesButton && episodesFocusRequester != null) {
                                                episodesFocusRequester
                                            } else {
                                                infoFocusRequester
                                            }
                                        },
                                    onClick = { onOpenDrawer(PlayerDrawerTab.TRACKS) }
                                )

                                if (showEpisodesButton && episodesFocusRequester != null) {
                                    TvPlayerPillButton(
                                        icon = Icons.Default.VideoLibrary,
                                        label = "Episodes",
                                        active = false,
                                        onFocused = onHudFocusActivity,
                                        modifier = Modifier
                                            .focusRequester(episodesFocusRequester)
                                            .focusProperties {
                                                up = timelineFocusRequester
                                                down = FocusRequester.Cancel
                                                left = subtitlesFocusRequester
                                                right = infoFocusRequester
                                            },
                                        onClick = { onOpenDrawer(PlayerDrawerTab.EPISODES) }
                                    )
                                }

                                TvPlayerPillButton(
                                    icon = Icons.Default.Info,
                                    label = "Info",
                                    active = false,
                                    onFocused = onHudFocusActivity,
                                    modifier = Modifier
                                        .focusRequester(infoFocusRequester)
                                        .focusProperties {
                                            up = if (isSkipPillVisible && skipPillFocusRequester != null) {
                                                skipPillFocusRequester
                                            } else {
                                                timelineFocusRequester
                                            }
                                            down = FocusRequester.Cancel
                                            left = if (showEpisodesButton && episodesFocusRequester != null) {
                                                episodesFocusRequester
                                            } else {
                                                subtitlesFocusRequester
                                            }
                                            right = FocusRequester.Cancel
                                        },
                                    onClick = { onOpenDrawer(PlayerDrawerTab.INFO) }
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MinimalHudIconButton(
                                    icon = Icons.Default.Settings,
                                    contentDescription = "Playback settings and quality",
                                    tint = if (streamProfile != StreamProfile.DIRECT) CinemaAmber else Color.White,
                                    onClick = { onOpenDrawer(PlayerDrawerTab.SETTINGS) }
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .bouncyClickable(scaleDown = 0.9f) {
                                            onOpenDrawer(PlayerDrawerTab.SPEED)
                                        }
                                        .padding(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Speed,
                                        contentDescription = "Playback speed",
                                        tint = if (playbackSpeed != 1f) CinemaAmber else Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    if (playbackSpeed != 1f) {
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "${playbackSpeed}x",
                                            color = CinemaAmber,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .bouncyClickable(scaleDown = 0.9f) {
                                            onOpenDrawer(PlayerDrawerTab.SLEEP)
                                        }
                                        .padding(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Bedtime,
                                        contentDescription = "Sleep timer",
                                        tint = if (sleepOption != SleepTimerOption.OFF) CinemaAmber else Color.White,
                                        modifier = Modifier.size(21.dp)
                                    )
                                    if (sleepOption != SleepTimerOption.OFF) {
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (sleepOption.endOfVideo) "EoV" else "${sleepRemainingMin}m",
                                            color = CinemaAmber,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .bouncyClickable(scaleDown = 0.94f) {
                                            onOpenDrawer(if (isSmb) PlayerDrawerTab.INFO else PlayerDrawerTab.SETTINGS)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = qualityBadgeText,
                                        color = Color.White.copy(alpha = 0.92f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.6.sp
                                    )
                                    Spacer(Modifier.width(2.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "Stream info",
                                        tint = CinemaAmber,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                if (showEpisodesButton) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .bouncyClickable(scaleDown = 0.92f) {
                                                onOpenDrawer(PlayerDrawerTab.EPISODES)
                                            }
                                            .padding(horizontal = 6.dp, vertical = 5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.VideoLibrary,
                                            contentDescription = "Episodes list",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = "Episodes",
                                            color = Color.White,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                MinimalHudIconButton(
                                    icon = Icons.Default.Subtitles,
                                    contentDescription = "Audio and subtitles",
                                    tint = if (hasActiveSub) CinemaAmber else Color.White,
                                    onClick = { onOpenDrawer(PlayerDrawerTab.TRACKS) }
                                )

                                MinimalHudIconButton(
                                    icon = Icons.Default.Info,
                                    contentDescription = "Media info",
                                    onClick = { onOpenDrawer(PlayerDrawerTab.INFO) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlayerErrorOverlay(
    errorMessage: String,
    errorDetail: String?,
    isOffline: Boolean,
    isSmb: Boolean,
    isHls: Boolean,
    directPlayOnly: Boolean,
    preferExtensionDecoders: Boolean,
    isUsingMpvEngine: Boolean = false,
    canOpenExternalPlayer: Boolean,
    onRetry: () -> Unit,
    onSwitchToMpv: () -> Unit = {},
    onSwitchDirectPlay: () -> Unit,
    onEnableFfmpegMode: () -> Unit,
    onSwitchHls720: () -> Unit,
    onOpenExternalPlayer: () -> Unit,
    onClose: () -> Unit
) {
    val isTv = LocalIsTv.current
    val retryFocusRequester = remember { FocusRequester() }

    LaunchedEffect(isTv) {
        if (isTv) {
            withFrameNanos { }
            delay(40)
            runCatching { retryFocusRequester.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = CarbonSurface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 560.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Playback Interrupted", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.height(8.dp))
                Text(errorMessage, color = TextSecondary, fontSize = 13.sp)
                if (!errorDetail.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(ObsidianBg.copy(alpha = 0.78f))
                            .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = errorDetail,
                            color = TextMuted,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (isTv) {
                        TvPlayerPillButton(
                            icon = null,
                            label = "Retry",
                            active = true,
                            modifier = Modifier.focusRequester(retryFocusRequester),
                            onClick = onRetry
                        )
                        if (!isUsingMpvEngine) {
                            TvPlayerPillButton(icon = null, label = "Built-in MPV", onClick = onSwitchToMpv)
                        } else if (!isOffline && !isSmb && isHls) {
                            TvPlayerPillButton(icon = null, label = "Direct Play", onClick = onSwitchDirectPlay)
                        } else if (!preferExtensionDecoders) {
                            TvPlayerPillButton(icon = null, label = "FFmpeg Mode", onClick = onEnableFfmpegMode)
                        } else if (!isOffline && !isSmb && !directPlayOnly) {
                            TvPlayerPillButton(icon = null, label = "HLS 720p", onClick = onSwitchHls720)
                        }
                        TvPlayerPillButton(icon = null, label = "Close", onClick = onClose)
                    } else {
                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColors(containerColor = CinemaAmber, contentColor = ObsidianBg),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Retry", fontWeight = FontWeight.SemiBold)
                        }
                        if (!isUsingMpvEngine) {
                            TextButton(onClick = onSwitchToMpv) {
                                Text("Built-in MPV", color = CinemaAmber, fontWeight = FontWeight.SemiBold)
                            }
                        } else if (!isOffline && !isSmb && isHls) {
                            TextButton(onClick = onSwitchDirectPlay) {
                                Text("Direct Play", color = CinemaAmber, fontWeight = FontWeight.SemiBold)
                            }
                        } else if (!preferExtensionDecoders) {
                            TextButton(onClick = onEnableFfmpegMode) {
                                Text("FFmpeg Mode", color = CinemaAmber, fontWeight = FontWeight.SemiBold)
                            }
                        } else if (!isOffline && !isSmb && !directPlayOnly) {
                            TextButton(onClick = onSwitchHls720) {
                                Text("HLS 720p", color = CinemaAmber, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        TextButton(onClick = onClose) {
                            Text("Close", color = TextPrimary)
                        }
                    }
                }
                if (canOpenExternalPlayer) {
                    Spacer(Modifier.height(10.dp))
                    if (isTv) {
                        TvPlayerPillButton(
                            icon = null,
                            label = "Open in External Player (VLC / MX / Nova)",
                            onClick = onOpenExternalPlayer
                        )
                    } else {
                        TextButton(onClick = onOpenExternalPlayer) {
                            Text("Open in External Player (VLC / MX / Nova)", color = TextSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MinimalHudIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color = Color.White,
    iconSize: Dp = 23.dp,
    hitSize: Dp = 40.dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .size(hitSize)
            .clip(RoundedCornerShape(10.dp))
            .bouncyClickable(
                scaleDown = 0.88f,
                focusShape = RoundedCornerShape(10.dp),
                focusScale = 1.1f,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
internal fun SideVerticalSliderPill(
    icon: ImageVector,
    fraction: Float,
    onDragFraction: (Float) -> Unit
) {
    val clamped = fraction.coerceIn(0f, 1f)
    var trackHeightPx by remember { mutableFloatStateOf(1f) }

    Surface(
        color = Color(0xCC111319),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width(50.dp)
                .padding(vertical = 14.dp, horizontal = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .height(114.dp)
                    .onSizeChanged { trackHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val next = 1f - (offset.y / trackHeightPx)
                            onDragFraction(next)
                        }
                    }
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { change, _ ->
                            change.consume()
                            val next = 1f - (change.position.y / trackHeightPx)
                            onDragFraction(next)
                        }
                    },
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(clamped.coerceIn(0.02f, 1f))
                            .clip(RoundedCornerShape(3.dp))
                            .background(CinemaAmber)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "${(clamped * 100).toInt()}%",
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
internal fun TvPlayerPillButton(
    icon: ImageVector?,
    label: String,
    active: Boolean = false,
    onFocused: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()

    LaunchedEffect(focused) {
        if (focused) onFocused?.invoke()
    }

    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.94f
            focused -> 1.07f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "tvPillScale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            focused -> FocusHaloWhite
            active -> CinemaAmber.copy(alpha = 0.22f)
            else -> Color(0xB80E1320)
        },
        label = "tvPillBg"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            focused -> ObsidianBg
            active -> CinemaAmber
            else -> Color.White
        },
        label = "tvPillContent"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            focused -> FocusHaloWhite
            active -> CinemaAmber.copy(alpha = 0.65f)
            else -> Color.White.copy(alpha = 0.18f)
        },
        label = "tvPillBorder"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(999.dp))
            .background(bgColor)
            .border(if (focused) 2.dp else 1.dp, borderColor, RoundedCornerShape(999.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 15.dp, vertical = 10.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(19.dp)
            )
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text = label,
            color = contentColor,
            fontSize = 13.sp,
            fontWeight = if (focused || active) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
internal fun TvPlayerTransportButton(
    icon: ImageVector,
    label: String,
    isPrimary: Boolean,
    onFocused: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()

    LaunchedEffect(focused) {
        if (focused) onFocused?.invoke()
    }

    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.94f
            focused -> 1.07f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "tvTransportScale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            focused -> FocusHaloWhite
            isPrimary -> Color(0xCC111828)
            else -> Color(0xA60E1320)
        },
        label = "tvTransportBg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (focused) ObsidianBg else Color.White,
        label = "tvTransportFg"
    )
    val shape = RoundedCornerShape(if (isPrimary) 16.dp else 14.dp)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) FocusHaloWhite else Color.White.copy(alpha = 0.22f),
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(
                horizontal = if (isPrimary) 16.dp else 12.dp,
                vertical = if (isPrimary) 9.dp else 7.dp
            )
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fgColor,
            modifier = Modifier.size(if (isPrimary) 26.dp else 20.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = fgColor,
            fontSize = if (isPrimary) 11.sp else 10.sp,
            fontWeight = if (focused || isPrimary) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
internal fun ScrubPreviewCard(
    positionMs: Long,
    scrubDeltaMs: Long,
    scrubStepLabel: String,
    chapterTitle: String?,
    previewFrame: ScrubPreviewFrame?,
    hasVisualPreview: Boolean,
    isTv: Boolean,
    modifier: Modifier = Modifier
) {
    val deltaPart = if (scrubDeltaMs != 0L) {
        val sign = if (scrubDeltaMs > 0L) "+" else "-"
        val absSec = abs(scrubDeltaMs) / 1000L
        if (absSec >= 60L) {
            val m = absSec / 60L
            val s = absSec % 60L
            if (s == 0L) "${sign}${m}m" else "${sign}${m}m ${s}s"
        } else {
            "${sign}${absSec}s"
        }
    } else null

    val stepSuffix = if (isTv && scrubStepLabel.isNotBlank()) " · $scrubStepLabel" else ""
    val timeText = formatDurationMs(positionMs)

    if (hasVisualPreview) {
        val cardWidth = if (isTv) 224.dp else 168.dp
        Surface(
            color = ObsidianBg,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(
                width = if (isTv) 2.dp else 1.5.dp,
                color = if (isTv) FocusHaloWhite else CinemaAmber.copy(alpha = 0.85f)
            ),
            shadowElevation = 12.dp,
            modifier = modifier.width(cardWidth)
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(CarbonSurface),
                    contentAlignment = Alignment.Center
                ) {
                    if (previewFrame != null) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawImage(
                                image = previewFrame.bitmap,
                                srcOffset = previewFrame.srcOffset,
                                srcSize = previewFrame.srcSize,
                                dstOffset = IntOffset.Zero,
                                dstSize = IntSize(
                                    size.width.roundToInt().coerceAtLeast(1),
                                    size.height.roundToInt().coerceAtLeast(1)
                                ),
                                filterQuality = FilterQuality.Medium
                            )
                        }
                    } else {
                        CircularProgressIndicator(
                            color = CinemaAmber,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Bottom gradient + crisp timestamp / delta badge overlaid on thumbnail
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f))
                                )
                            )
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = timeText,
                                color = Color.White,
                                fontSize = if (isTv) 13.sp else 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (deltaPart != null || stepSuffix.isNotBlank()) {
                                Text(
                                    text = "${deltaPart.orEmpty()}$stepSuffix",
                                    color = CinemaAmber,
                                    fontSize = if (isTv) 11.sp else 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (!chapterTitle.isNullOrBlank()) {
                    Text(
                        text = chapterTitle,
                        color = TextPrimary,
                        fontSize = if (isTv) 11.sp else 10.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CarbonElevated)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    } else {
        // Compact fallback bubble (SMB shares or Jellyfin items without Trickplay enabled)
        Surface(
            color = if (isTv) FocusHaloWhite else GlassSurface,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(
                width = if (isTv) 1.5.dp else 1.2.dp,
                color = CinemaAmber
            ),
            shadowElevation = 10.dp,
            modifier = modifier.widthIn(max = if (isTv) 280.dp else 220.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = timeText,
                        color = if (isTv) ObsidianBg else Color.White,
                        fontSize = if (isTv) 13.sp else 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (deltaPart != null || stepSuffix.isNotBlank()) {
                        Text(
                            text = "(${deltaPart.orEmpty()}$stepSuffix)",
                            color = if (isTv) ObsidianBg.copy(alpha = 0.78f) else CinemaAmber,
                            fontSize = if (isTv) 11.sp else 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (!chapterTitle.isNullOrBlank()) {
                    Text(
                        text = chapterTitle,
                        color = if (isTv) ObsidianBg.copy(alpha = 0.85f) else TextSecondary,
                        fontSize = if (isTv) 11.sp else 10.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun CinemaSeekBar(
    positionMs: Long,
    bufferedMs: Long,
    durationMs: Long,
    onScrub: (Long) -> Unit,
    onScrubEnd: (Long) -> Unit,
    modifier: Modifier = Modifier,
    isTv: Boolean = false,
    isScrubbing: Boolean = false,
    chapters: List<ChapterInfo> = emptyList(),
    abLoopState: AbLoopState = AbLoopState(),
    onTvScrubStep: ((Int) -> Unit)? = null,
    onTvScrubCommit: (() -> Unit)? = null,
    onTogglePlayPause: (() -> Unit)? = null,
    onFocused: (() -> Unit)? = null
) {
    var barWidthPx by remember { mutableFloatStateOf(1f) }
    var lastDraggedMs by remember { mutableLongStateOf(positionMs) }
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    LaunchedEffect(focused) {
        if (focused && isTv) onFocused?.invoke()
    }

    val safeDuration = durationMs.coerceAtLeast(1L)
    val progressFrac = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val bufferFrac = (bufferedMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val isTvActive = isTv && (focused || isScrubbing)
    val trackHeight by animateDpAsState(
        targetValue = if (isTvActive) 10.dp else if (isTv) 6.dp else 4.dp,
        label = "seekTrackHeight"
    )

    Column(
        modifier = modifier
            .then(
                if (isTv) {
                    Modifier
                        .onPreviewKeyEvent { keyEvent ->
                            if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (keyEvent.key) {
                                Key.DirectionLeft -> {
                                    onTvScrubStep?.invoke(-1)
                                    true
                                }
                                Key.DirectionRight -> {
                                    onTvScrubStep?.invoke(1)
                                    true
                                }
                                Key.DirectionCenter, Key.Enter -> {
                                    if (isScrubbing) {
                                        onTvScrubCommit?.invoke()
                                    } else {
                                        onTogglePlayPause?.invoke()
                                    }
                                    true
                                }
                                else -> false
                            }
                        }
                        .focusable(interactionSource = interactionSource)
                } else Modifier
            )
    ) {
        // Idle TV timeline focus prompt (hidden while active ScrubPreviewCard is shown above)
        if (isTv && focused && !isScrubbing) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = FocusHaloWhite,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.5.dp, CinemaAmber)
                ) {
                    Text(
                        text = "◄  Scrub Timeline  ►",
                        color = ObsidianBg,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isTv) 34.dp else 28.dp)
                .then(
                    if (isTvActive) {
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(2.dp, FocusHaloWhite, RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp)
                    } else Modifier
                )
                .onSizeChanged { barWidthPx = it.width.toFloat().coerceAtLeast(1f) }
                .then(
                    if (!isTv) {
                        Modifier
                            .pointerInput(safeDuration) {
                                detectTapGestures { offset ->
                                    val frac = (offset.x / barWidthPx).coerceIn(0f, 1f)
                                    val target = (frac * safeDuration).toLong()
                                    onScrubEnd(target)
                                }
                            }
                            .pointerInput(safeDuration) {
                                detectHorizontalDragGestures(
                                    onDragStart = { offset ->
                                        val frac = (offset.x / barWidthPx).coerceIn(0f, 1f)
                                        lastDraggedMs = (frac * safeDuration).toLong()
                                        onScrub(lastDraggedMs)
                                    },
                                    onHorizontalDrag = { change, _ ->
                                        change.consume()
                                        val frac = (change.position.x / barWidthPx).coerceIn(0f, 1f)
                                        lastDraggedMs = (frac * safeDuration).toLong()
                                        onScrub(lastDraggedMs)
                                    },
                                    onDragEnd = { onScrubEnd(lastDraggedMs) },
                                    onDragCancel = { onScrubEnd(lastDraggedMs) }
                                )
                            }
                    } else Modifier
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = if (isTvActive) 0.30f else 0.22f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(bufferFrac)
                        .fillMaxHeight()
                        .background(Color.White.copy(alpha = 0.38f))
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFrac)
                        .fillMaxHeight()
                        .background(CinemaAmber)
                )
                if (durationMs > 0L && (chapters.isNotEmpty() || abLoopState.isActive)) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val safeDur = durationMs.coerceAtLeast(1L).toFloat()
                        if (abLoopState.isActive) {
                            val aMs = (abLoopState.startMs ?: 0L).coerceIn(0L, durationMs)
                            val bMs = (abLoopState.endMs ?: 0L).coerceIn(0L, durationMs)
                            val startX = (aMs.toFloat() / safeDur) * size.width
                            val endX = (bMs.toFloat() / safeDur) * size.width
                            if (endX > startX) {
                                drawRect(
                                    color = ElectricCyan.copy(alpha = 0.55f),
                                    topLeft = Offset(startX, 0f),
                                    size = Size(endX - startX, size.height)
                                )
                            }
                        }
                        val tickWidth = if (isTv) 3f else 2f
                        chapters.forEach { ch ->
                            val chMs = ch.startSeconds * 1000L
                            if (chMs in 1_000L until (durationMs - 1_000L)) {
                                val x = (chMs.toFloat() / safeDur) * size.width
                                drawRect(
                                    color = Color.White.copy(alpha = 0.72f),
                                    topLeft = Offset(x - tickWidth / 2f, 0f),
                                    size = Size(tickWidth, size.height)
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (progressFrac > 0.002f) {
                    Spacer(Modifier.weight(progressFrac))
                }
                if (isTvActive) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(FocusHaloWhite)
                            .border(3.dp, CinemaAmber, CircleShape)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White)
                    )
                }
                val rest = (1f - progressFrac).coerceAtLeast(0f)
                if (rest > 0.002f) {
                    Spacer(Modifier.weight(rest))
                }
            }
        }
    }
}

@Composable
internal fun BoxScope.PlayerAmbientPauseOverlay(
    visible: Boolean,
    title: String,
    subtitle: String?,
    remainingMs: Long,
    playbackSpeed: Float,
    shiftTick: Int,
    onDismiss: () -> Unit
) {
    val shiftPositions = listOf(
        Pair(40.dp, 40.dp),
        Pair(52.dp, 30.dp),
        Pair(34.dp, 54.dp),
        Pair(62.dp, 44.dp)
    )
    val (padStart, padBottom) = shiftPositions[kotlin.math.abs(shiftTick) % shiftPositions.size]
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = tween(700)),
        exit = fadeOut(animationSpec = tween(250)),
        modifier = Modifier.fillMaxSize()
    ) {
        val nowClock = remember(shiftTick) { AmbientFinishTimeFormatter.formatCurrentClock() }
        val adjRemainingMs = remember(remainingMs, playbackSpeed) {
            val safeRem = remainingMs.coerceAtLeast(0L)
            AmbientFinishTimeFormatter.remainingDurationMs(positionMs = 0L, durationMs = safeRem, playbackSpeed = playbackSpeed)
        }
        val finishClock = remember(shiftTick, remainingMs, playbackSpeed) {
            AmbientFinishTimeFormatter.formatFinishClock(
                positionMs = 0L,
                durationMs = remainingMs.coerceAtLeast(0L),
                playbackSpeed = playbackSpeed
            ).takeIf { it.isNotBlank() }
        }
        val remainingText = remember(adjRemainingMs) {
            if (adjRemainingMs > 0L) AmbientFinishTimeFormatter.formatRemainingLabel(adjRemainingMs) else null
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.66f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = padStart, bottom = padBottom, end = 48.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(ObsidianBg.copy(alpha = 0.72f))
                    .border(1.dp, HairlineBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "PAUSED  ·  $nowClock",
                    color = CinemaAmber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
                Text(
                    text = title,
                    color = TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = TextSecondary,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (finishClock != null && remainingText != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Ends at $finishClock  ·  $remainingText",
                        color = TextMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
