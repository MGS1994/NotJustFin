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
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.filled.FastForward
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
    onOpenSyncPlay: (() -> Unit)? = null,
    isTailscaleStream: Boolean = false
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
                        if (isTailscaleStream) {
                            Surface(
                                color = ElectricCyan.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.48f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .background(ElectricCyan, CircleShape)
                                    )
                                    Text(
                                        text = "Tailscale",
                                        color = ElectricCyan.copy(alpha = 0.92f),
                                        fontSize = if (isTv) 11.sp else 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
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
internal fun BoxScope.LongPressSpeedBoostPill(
    visible: Boolean
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
            .padding(top = 20.dp)
    ) {
        Surface(
            color = ObsidianBg.copy(alpha = 0.78f),
            shape = RoundedCornerShape(999.dp),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.75f))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.FastForward,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "2x",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
internal fun BoxScope.StatsForNerdsOverlay(
    visible: Boolean,
    decodeModeLabel: String,
    telemetry: LiveMediaTelemetry,
    droppedFrames: Long,
    bufferAheadSec: Float,
    isTailscaleStream: Boolean
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
            .align(Alignment.TopStart)
            .statusBarsPadding()
            .padding(start = 16.dp, top = 64.dp)
    ) {
        Surface(
            color = ObsidianBg.copy(alpha = 0.76f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                val resLine = listOf(
                    telemetry.resolutionTag.ifBlank { null },
                    telemetry.dimensionsText.ifBlank { null },
                    telemetry.frameRate.ifBlank { null }
                ).filterNotNull().joinToString(" · ").ifBlank { "Detecting…" }
                val rows = buildList {
                    add("Decode" to decodeModeLabel)
                    add("Video" to resLine)
                    add("Range" to telemetry.hdrTag.ifBlank { "SDR" })
                    add("Bitrate" to telemetry.videoBitrate.ifBlank { "—" })
                    add("Buffer" to String.format("%.1fs ahead", bufferAheadSec))
                    add("Dropped" to droppedFrames.toString())
                    if (isTailscaleStream) add("Route" to "Tailscale")
                }
                rows.forEach { (label, value) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = label.padEnd(8),
                            color = ElectricCyan.copy(alpha = 0.85f),
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = value,
                            color = Color.White.copy(alpha = 0.92f),
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}


