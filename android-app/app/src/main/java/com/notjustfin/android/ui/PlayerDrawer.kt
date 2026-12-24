@file:OptIn(ExperimentalComposeUiApi::class)

package com.notjustfin.android.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notjustfin.android.data.AbLoopState
import com.notjustfin.android.data.ChapterInfo
import com.notjustfin.android.data.JellyfinItem
import com.notjustfin.android.data.PlaybackPreferences
import com.notjustfin.android.data.UnifiedMediaItem
import com.notjustfin.android.player.ActivePlayerEngine
import com.notjustfin.android.player.DisplayDynamicRangeCaps
import com.notjustfin.android.player.HdmiAudioCapabilitySummary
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

@Composable
internal fun PlayerSettingsDrawer(
    visible: Boolean,
    drawerTab: PlayerDrawerTab?,
    trackSubTab: Int,
    onSelectTrackSubTab: (Int) -> Unit,
    telemetry: LiveMediaTelemetry,
    isTv: Boolean,
    isOffline: Boolean,
    isSmb: Boolean,
    directPlayOnly: Boolean,
    effectiveProfile: StreamProfile,
    streamProfile: StreamProfile,
    preferExtensionDecoders: Boolean,
    activeDirectEndpointLabel: String,
    embeddedAudioTracks: List<EmbeddedTrackOption>,
    embeddedSubtitleTracks: List<EmbeddedTrackOption>,
    jfItem: JellyfinItem?,
    selectedServerAudioIndex: Int?,
    selectedExternalSubIndex: Int?,
    hasActiveSub: Boolean,
    subtitleOffsetMs: Long,
    playbackPreferences: PlaybackPreferences,
    matchedDisplayHz: Float?,
    displaySupportsDv: Boolean = false,
    displayHdrCaps: DisplayDynamicRangeCaps = DisplayDynamicRangeCaps(),
    detectedDvProfile5: Boolean = false,
    hdmiAudioSummary: HdmiAudioCapabilitySummary = HdmiAudioCapabilitySummary(emptyList(), false),
    activeCompressedPassthrough: Boolean = false,
    activeEngine: ActivePlayerEngine = ActivePlayerEngine.EXOPLAYER,
    activeEngineReason: String = "",
    onSelectEngineMode: (String) -> Unit = {},
    resizeLabels: List<String>,
    resizeModeIndex: Int,
    chapters: List<ChapterInfo>,
    playbackSpeed: Float,
    sleepOption: SleepTimerOption,
    initialItem: UnifiedMediaItem,
    onDismiss: () -> Unit,
    onSelectEmbeddedAudio: (EmbeddedTrackOption) -> Unit,
    onSelectServerAudio: (Int) -> Unit,
    onDisableSubtitles: () -> Unit,
    onSelectEmbeddedSubtitle: (EmbeddedTrackOption) -> Unit,
    onSelectExternalSubtitle: (Int) -> Unit,
    onUpdateSubtitleOffset: (Long) -> Unit,
    onUpdatePreferences: (PlaybackPreferences) -> Unit,
    onToggleTvAutoFrameRate: (Boolean) -> Unit,
    onSetPreferExtensionDecoders: (Boolean) -> Unit,
    onToggleDirectPlayOnly: (Boolean) -> Unit,
    onSelectStreamProfile: (StreamProfile) -> Unit,
    onOpenExternalPlayer: () -> Unit,
    onSelectResizeMode: (Int) -> Unit,
    onSeekChapter: (Long) -> Unit,
    onSelectPlaybackSpeed: (Float) -> Unit,
    onSelectSleepOption: (SleepTimerOption) -> Unit,
    onShowToast: (String) -> Unit,
    episodeSeasons: List<Pair<String, String>> = emptyList(),
    selectedEpisodeSeasonKey: String? = null,
    seasonEpisodes: List<UnifiedMediaItem> = emptyList(),
    isLoadingEpisodes: Boolean = false,
    episodesError: String? = null,
    onSelectEpisodeSeason: (String) -> Unit = {},
    onRetryLoadEpisodes: () -> Unit = {},
    onSelectEpisode: (UnifiedMediaItem) -> Unit = {},
    pickedLocalSubName: String? = null,
    onPickLocalSubtitle: (() -> Unit)? = null,
    audioOffsetMs: Long = 0L,
    onUpdateAudioOffset: (Long) -> Unit = {},
    isUsingMpv: Boolean = false,
    secondarySubTrackId: Int? = null,
    onSelectSecondarySubtitle: (Int?) -> Unit = {},
    onSwitchToMpvForDualSubs: () -> Unit = {},
    abLoopState: AbLoopState = AbLoopState(),
    onSetAbLoopA: () -> Unit = {},
    onSetAbLoopB: () -> Unit = {},
    onClearAbLoop: () -> Unit = {}
) {
    val closeFocusRequester = remember { FocusRequester() }
    val tabFocusRequesters = remember { List(3) { FocusRequester() } }
    val currentEpisodeFocusRequester = remember { FocusRequester() }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInHorizontally { it / 2 },
        exit = fadeOut() + slideOutHorizontally { it / 2 },
        modifier = Modifier.fillMaxSize()
    ) {
        // Anchor TV focus onto an always-composed header control after AnimatedVisibility lays out
        LaunchedEffect(visible, drawerTab) {
            if (visible && isTv) {
                withFrameNanos { }
                delay(45)
                val target = if (drawerTab == PlayerDrawerTab.TRACKS) {
                    tabFocusRequesters[trackSubTab.coerceIn(0, 2)]
                } else {
                    closeFocusRequester
                }
                runCatching { target.requestFocus() }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (isTv) 0.56f else 0.48f))
                .pointerInput(Unit) {
                    detectTapGestures { onDismiss() }
                }
        ) {
            Surface(
                color = GlassSurface,
                border = BorderStroke(1.dp, HairlineBorder),
                shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(
                        when {
                            drawerTab == PlayerDrawerTab.EPISODES && isTv -> 440.dp
                            drawerTab == PlayerDrawerTab.EPISODES -> 372.dp
                            isTv -> 400.dp
                            else -> 348.dp
                        }
                    )
                    .pointerInput(Unit) {
                        detectTapGestures { /* consume touch inside drawer */ }
                    }
            ) {
                val activeTab = drawerTab ?: PlayerDrawerTab.TRACKS
                val currentResizeLabel = resizeLabels.getOrElse(resizeModeIndex) { "Fit" }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (isTv) 22.dp else 18.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeTab.label,
                                color = TextPrimary,
                                fontSize = if (isTv) 20.sp else 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (activeTab == PlayerDrawerTab.EPISODES) {
                                    listOfNotNull(
                                        initialItem.seriesName?.takeIf { it.isNotBlank() },
                                        if (seasonEpisodes.isNotEmpty()) "${seasonEpisodes.size} episodes" else null
                                    ).joinToString(" · ").ifBlank { "Series Episodes" }
                                } else {
                                    listOfNotNull(
                                        telemetry.resolutionTag.takeIf { it.isNotBlank() },
                                        telemetry.videoCodec.takeIf { it.isNotBlank() },
                                        telemetry.audioCodec.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ")
                                },
                                color = TextSecondary,
                                fontSize = if (isTv) 12.sp else 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        if (isTv) {
                            TvPlayerPillButton(
                                icon = Icons.Default.Close,
                                label = "Close",
                                modifier = Modifier
                                    .focusRequester(closeFocusRequester)
                                    .focusProperties {
                                        up = FocusRequester.Cancel
                                        left = FocusRequester.Cancel
                                        right = FocusRequester.Cancel
                                        if (activeTab == PlayerDrawerTab.TRACKS) {
                                            down = tabFocusRequesters[trackSubTab.coerceIn(0, 2)]
                                        }
                                    },
                                onClick = onDismiss
                            )
                        } else if (activeTab == PlayerDrawerTab.EPISODES) {
                            MinimalHudIconButton(
                                icon = Icons.Default.Close,
                                contentDescription = "Close episodes",
                                iconSize = 20.dp,
                                hitSize = 36.dp,
                                onClick = onDismiss
                            )
                        }
                    }

                    if (activeTab == PlayerDrawerTab.TRACKS) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CarbonSurface)
                                .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("Audio", "Subtitles", "Style & Sync").forEachIndexed { idx, label ->
                                val selected = trackSubTab == idx
                                val tabInteraction = remember { MutableInteractionSource() }
                                val tabFocused by tabInteraction.collectIsFocusedAsState()
                                val tabBg by animateColorAsState(
                                    targetValue = when {
                                        tabFocused && isTv -> FocusHaloWhite
                                        selected -> CinemaAmber
                                        else -> Color.Transparent
                                    },
                                    label = "drawerSubTabBg"
                                )
                                val tabFg by animateColorAsState(
                                    targetValue = when {
                                        tabFocused && isTv -> ObsidianBg
                                        selected -> ObsidianBg
                                        else -> TextSecondary
                                    },
                                    label = "drawerSubTabFg"
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(
                                            if (isTv) {
                                                Modifier
                                                    .focusRequester(tabFocusRequesters[idx])
                                                    .focusProperties {
                                                        up = closeFocusRequester
                                                        left = if (idx > 0) tabFocusRequesters[idx - 1] else FocusRequester.Cancel
                                                        right = if (idx < 2) tabFocusRequesters[idx + 1] else FocusRequester.Cancel
                                                    }
                                            } else Modifier
                                        )
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(tabBg)
                                        .border(
                                            width = if (tabFocused && isTv) 2.dp else 0.dp,
                                            color = if (tabFocused && isTv && selected) CinemaAmber else if (tabFocused && isTv) FocusHaloWhite else Color.Transparent,
                                            shape = RoundedCornerShape(9.dp)
                                        )
                                        .clickable(
                                            interactionSource = tabInteraction,
                                            indication = null
                                        ) { onSelectTrackSubTab(idx) }
                                        .padding(vertical = if (isTv) 10.dp else 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        color = tabFg,
                                        fontSize = if (isTv) 12.sp else 11.sp,
                                        fontWeight = if (selected || (tabFocused && isTv)) FontWeight.Bold else FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    if (activeTab != PlayerDrawerTab.EPISODES) {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            when (activeTab) {
                            PlayerDrawerTab.TRACKS -> {
                                if (trackSubTab == 0) {
                                    if ((isOffline || isSmb || !effectiveProfile.isHls) && embeddedAudioTracks.isNotEmpty()) {
                                        items(embeddedAudioTracks) { opt ->
                                            DrawerOptionRow(
                                                label = opt.label,
                                                selected = opt.selected,
                                                onClick = { onSelectEmbeddedAudio(opt) }
                                            )
                                        }
                                    } else if (!isOffline && !isSmb && !directPlayOnly && !jfItem?.audioStreams.isNullOrEmpty()) {
                                        items(jfItem?.audioStreams.orEmpty(), key = { "srv-aud-${it.index}" }) { track ->
                                            val title = track.displayTitle
                                                ?: "${track.language?.uppercase() ?: "Audio"} · ${track.codec?.uppercase() ?: ""}"
                                            DrawerOptionRow(
                                                label = title,
                                                selected = selectedServerAudioIndex == track.index,
                                                onClick = { onSelectServerAudio(track.index) }
                                            )
                                        }
                                    } else {
                                        item {
                                            Text(
                                                text = if (directPlayOnly && !isOffline && !isSmb) {
                                                    "Direct Play Only active — using embedded audio track."
                                                } else {
                                                    "Default audio track active."
                                                },
                                                color = TextSecondary,
                                                fontSize = 13.sp,
                                                modifier = Modifier.padding(vertical = 8.dp)
                                            )
                                        }
                                    }
                                } else if (trackSubTab == 1) {
                                    item {
                                        DrawerOptionRow(
                                            label = "Off",
                                            selected = !hasActiveSub,
                                            onClick = onDisableSubtitles
                                        )
                                    }
                                    if (embeddedSubtitleTracks.isNotEmpty()) {
                                        items(embeddedSubtitleTracks) { opt ->
                                            DrawerOptionRow(
                                                label = opt.label,
                                                selected = opt.selected && selectedExternalSubIndex == null,
                                                onClick = { onSelectEmbeddedSubtitle(opt) }
                                            )
                                        }
                                    }
                                    if (!isOffline && !isSmb) {
                                        val serverSubsToShow = jfItem?.subtitleStreams.orEmpty().let { streams ->
                                            if (embeddedSubtitleTracks.isNotEmpty()) {
                                                streams.filter { it.isExternal }
                                            } else {
                                                streams
                                            }
                                        }
                                        if (serverSubsToShow.isNotEmpty() && embeddedSubtitleTracks.isNotEmpty()) {
                                            item { DrawerSectionHeader("External Server Subtitles") }
                                        }
                                        items(serverSubsToShow, key = { "ext-sub-${it.index}" }) { track ->
                                            DrawerOptionRow(
                                                label = track.displayTitle ?: track.language?.uppercase() ?: "Subtitle ${track.index}",
                                                selected = selectedExternalSubIndex == track.index,
                                                onClick = { onSelectExternalSubtitle(track.index) }
                                            )
                                        }
                                    }
                                    if (!isTv && onPickLocalSubtitle != null) {
                                        item { DrawerSectionHeader("Local Subtitle File") }
                                        item {
                                            DrawerOptionRow(
                                                label = if (!pickedLocalSubName.isNullOrBlank()) {
                                                    "Local File: $pickedLocalSubName (Tap to change)"
                                                } else {
                                                    "Load Local Subtitle (.srt / .ass / .vtt)"
                                                },
                                                selected = !pickedLocalSubName.isNullOrBlank() && hasActiveSub && selectedExternalSubIndex == null,
                                                onClick = onPickLocalSubtitle
                                            )
                                        }
                                    }
                                    item { DrawerSectionHeader("Dual Subtitles (Secondary)") }
                                    if (isUsingMpv && embeddedSubtitleTracks.isNotEmpty()) {
                                        item {
                                            DrawerOptionRow(
                                                label = "Secondary Subtitle: Off",
                                                selected = secondarySubTrackId == null,
                                                onClick = { onSelectSecondarySubtitle(null) }
                                            )
                                        }
                                        items(embeddedSubtitleTracks, key = { "sec-sub-${it.mpvTrackId ?: it.trackIndex}" }) { opt ->
                                            val tid = opt.mpvTrackId
                                            if (tid != null) {
                                                DrawerOptionRow(
                                                    label = "Top · ${opt.label}",
                                                    selected = secondarySubTrackId == tid,
                                                    onClick = { onSelectSecondarySubtitle(tid) }
                                                )
                                            }
                                        }
                                    } else if (isUsingMpv) {
                                        item {
                                            Text(
                                                text = "No secondary embedded subtitle tracks found for this video.",
                                                color = TextSecondary,
                                                fontSize = 11.sp,
                                                lineHeight = 15.sp,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }
                                    } else {
                                        item {
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = "Dual simultaneous subtitles (top + bottom) run on Built-in MPV.",
                                                    color = TextSecondary,
                                                    fontSize = 11.sp,
                                                    lineHeight = 15.sp,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                                )
                                                DrawerChipButton(
                                                    label = "Switch to Built-in MPV",
                                                    selected = false,
                                                    modifier = Modifier.fillMaxWidth(),
                                                    onClick = onSwitchToMpvForDualSubs
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    item { DrawerSectionHeader("Subtitle Sync Delay") }
                                    item {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(CarbonElevated.copy(alpha = 0.65f))
                                                .padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            DrawerMiniPill("-250ms") {
                                                onUpdateSubtitleOffset((subtitleOffsetMs - 250L).coerceIn(-10_000L, 10_000L))
                                            }
                                            Text(
                                                text = String.format("%+.2fs", subtitleOffsetMs / 1000.0),
                                                color = if (subtitleOffsetMs != 0L) CinemaAmber else TextPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            DrawerMiniPill("+250ms") {
                                                onUpdateSubtitleOffset((subtitleOffsetMs + 250L).coerceIn(-10_000L, 10_000L))
                                            }
                                            DrawerMiniPill("Reset", highlight = subtitleOffsetMs != 0L) {
                                                onUpdateSubtitleOffset(0L)
                                            }
                                        }
                                    }
                                    item { DrawerSectionHeader("Text Size") }
                                    item {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                            listOf("Small" to 0.8f, "Normal" to 1.0f, "Large" to 1.25f, "XL" to 1.5f).forEach { (lbl, scale) ->
                                                val active = kotlin.math.abs(playbackPreferences.subtitleSizeScale - scale) < 0.05f
                                                DrawerChipButton(lbl, active, Modifier.weight(1f)) {
                                                    onUpdatePreferences(playbackPreferences.copy(subtitleSizeScale = scale))
                                                }
                                            }
                                        }
                                    }
                                    item { DrawerSectionHeader("Subtitle Font") }
                                    item {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                            listOf(
                                                "Bold" to "bold_sans",
                                                "Sans" to "sans",
                                                "Serif" to "serif",
                                                "Mono" to "mono"
                                            ).forEach { (lbl, key) ->
                                                DrawerChipButton(lbl, playbackPreferences.subtitleFontKey == key, Modifier.weight(1f)) {
                                                    onUpdatePreferences(playbackPreferences.copy(subtitleFontKey = key))
                                                }
                                            }
                                        }
                                    }
                                    item { DrawerSectionHeader("Text Color") }
                                    item {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                            listOf("White" to "white", "Amber" to "amber", "Yellow" to "yellow", "Cyan" to "cyan").forEach { (lbl, key) ->
                                                DrawerChipButton(lbl, playbackPreferences.subtitleColorKey == key, Modifier.weight(1f)) {
                                                    onUpdatePreferences(playbackPreferences.copy(subtitleColorKey = key))
                                                }
                                            }
                                        }
                                    }
                                    item { DrawerSectionHeader("Background") }
                                    item {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                            listOf("None" to "none", "Frosted" to "frosted", "Solid" to "solid").forEach { (lbl, key) ->
                                                DrawerChipButton(lbl, playbackPreferences.subtitleBgStyle == key, Modifier.weight(1f)) {
                                                    onUpdatePreferences(playbackPreferences.copy(subtitleBgStyle = key))
                                                }
                                            }
                                        }
                                    }
                                    item { DrawerSectionHeader("Vertical Position") }
                                    item {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                            listOf("Low" to 0.06f, "Default" to 0.11f, "High" to 0.18f).forEach { (lbl, pad) ->
                                                val active = kotlin.math.abs(playbackPreferences.subtitleBottomPadding - pad) < 0.02f
                                                DrawerChipButton(lbl, active, Modifier.weight(1f)) {
                                                    onUpdatePreferences(playbackPreferences.copy(subtitleBottomPadding = pad))
                                                }
                                            }
                                        }
                                    }
                                    item { DrawerSectionHeader("Styled Subtitles (ASS / SSA)") }
                                    item {
                                        DrawerOptionRow(
                                            label = "Preserve Embedded ASS/SSA Styles",
                                            selected = playbackPreferences.preserveEmbeddedAssStyles,
                                            onClick = {
                                                val next = !playbackPreferences.preserveEmbeddedAssStyles
                                                onUpdatePreferences(playbackPreferences.copy(preserveEmbeddedAssStyles = next))
                                                onShowToast(
                                                    if (next) "Embedded ASS/SSA styles enabled"
                                                    else "Custom NotJustFin subtitle style applied"
                                                )
                                            }
                                        )
                                    }
                                }
                            }

                            PlayerDrawerTab.SETTINGS -> {
                                item { DrawerSectionHeader("Playback Engine") }
                                item {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                        listOf(
                                            "auto" to "Smart Auto",
                                            "exoplayer" to "ExoPlayer",
                                            "mpv" to "Built-in MPV"
                                        ).forEach { (modeKey, lbl) ->
                                            DrawerChipButton(
                                                label = lbl,
                                                selected = playbackPreferences.playerEngineMode.equals(modeKey, ignoreCase = true),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                onSelectEngineMode(modeKey)
                                            }
                                        }
                                    }
                                }
                                item {
                                    val engineDesc = buildString {
                                        append("Active: ${activeEngine.displayName}")
                                        if (activeEngineReason.isNotBlank()) {
                                            append(" · $activeEngineReason")
                                        }
                                    }
                                    Text(
                                        text = engineDesc,
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }

                                item { DrawerSectionHeader("Dialogue Audio Boost") }
                                item {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                        listOf(0 to "Off", 3 to "+3dB", 6 to "+6dB", 9 to "+9dB", 12 to "+12dB").forEach { (db, lbl) ->
                                            DrawerChipButton(lbl, playbackPreferences.audioBoostDb == db, Modifier.weight(1f)) {
                                                onUpdatePreferences(playbackPreferences.copy(audioBoostDb = db))
                                                onShowToast(if (db == 0) "Audio Boost Off" else "Audio Boost +${db} dB")
                                            }
                                        }
                                    }
                                }
                                if (activeCompressedPassthrough) {
                                    item {
                                        Text(
                                            text = "Dialogue Boost, Night Mode & Speed (1.0x) are bypassed while HDMI bitstream passthrough is active.",
                                            color = TextSecondary,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                item {
                                    DrawerOptionRow(
                                        label = "Night Mode (Dynamic Volume Compression)",
                                        selected = playbackPreferences.nightModeAudioEnabled,
                                        onClick = {
                                            val next = !playbackPreferences.nightModeAudioEnabled
                                            onUpdatePreferences(playbackPreferences.copy(nightModeAudioEnabled = next))
                                            onShowToast(if (next) "Night Mode On — loud peaks softened" else "Night Mode Off")
                                        }
                                    )
                                }

                                item { DrawerSectionHeader("Audio / Video Sync") }
                                item {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(CarbonElevated.copy(alpha = 0.65f))
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        DrawerMiniPill("-50ms") {
                                            onUpdateAudioOffset((audioOffsetMs - 50L).coerceIn(-2_000L, 2_000L))
                                        }
                                        Text(
                                            text = if (audioOffsetMs == 0L) "0 ms" else String.format("%+d ms", audioOffsetMs),
                                            color = if (audioOffsetMs != 0L) CinemaAmber else TextPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        DrawerMiniPill("+50ms") {
                                            onUpdateAudioOffset((audioOffsetMs + 50L).coerceIn(-2_000L, 2_000L))
                                        }
                                        DrawerMiniPill("Reset", highlight = audioOffsetMs != 0L) {
                                            onUpdateAudioOffset(0L)
                                        }
                                    }
                                }
                                if (activeEngine != ActivePlayerEngine.MPV) {
                                    item {
                                        Text(
                                            text = "Live A/V sync offset requires Built-in MPV. Switch Playback Engine above to apply.",
                                            color = TextSecondary,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                item { DrawerSectionHeader("A-B Dialogue Loop") }
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                            DrawerChipButton(
                                                label = abLoopState.startMs?.let { "A · ${formatDurationMs(it)}" } ?: "Set A",
                                                selected = abLoopState.startMs != null,
                                                modifier = Modifier.weight(1f),
                                                onClick = onSetAbLoopA
                                            )
                                            DrawerChipButton(
                                                label = abLoopState.endMs?.let { "B · ${formatDurationMs(it)}" } ?: "Set B",
                                                selected = abLoopState.endMs != null,
                                                modifier = Modifier.weight(1f),
                                                onClick = onSetAbLoopB
                                            )
                                            DrawerChipButton(
                                                label = "Clear",
                                                selected = false,
                                                modifier = Modifier.weight(0.75f),
                                                onClick = onClearAbLoop
                                            )
                                        }
                                        if (abLoopState.isActive) {
                                            Text(
                                                text = "Looping ${formatDurationMs(abLoopState.startMs ?: 0L)} ↔ ${formatDurationMs(abLoopState.endMs ?: 0L)}",
                                                color = CinemaAmber,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 4.dp)
                                            )
                                        }
                                    }
                                }

                                item { DrawerSectionHeader("HDMI Audio Output") }
                                item {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                        listOf(
                                            "auto" to "Auto",
                                            "force" to "Force HDMI",
                                            "pcm" to "PCM Only"
                                        ).forEach { (modeKey, lbl) ->
                                            DrawerChipButton(
                                                label = lbl,
                                                selected = playbackPreferences.audioPassthroughMode.equals(modeKey, ignoreCase = true),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                onUpdatePreferences(playbackPreferences.copy(audioPassthroughMode = modeKey))
                                                onShowToast(
                                                    when (modeKey) {
                                                        "force" -> "Audio Output: Force HDMI Passthrough"
                                                        "pcm" -> "Audio Output: PCM Only"
                                                        else -> "Audio Output: Auto HDMI"
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                                item {
                                    Text(
                                        text = "HDMI Ready: ${hdmiAudioSummary.summaryLine()}",
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }

                                item { DrawerSectionHeader("Dolby Vision Fallback") }
                                item {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                        listOf(
                                            "auto" to "Auto",
                                            "hdr10" to "Force HDR10",
                                            "off" to "Native DV"
                                        ).forEach { (modeKey, lbl) ->
                                            DrawerChipButton(
                                                label = lbl,
                                                selected = playbackPreferences.dolbyVisionFallbackMode.equals(modeKey, ignoreCase = true),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                onUpdatePreferences(playbackPreferences.copy(dolbyVisionFallbackMode = modeKey))
                                                onShowToast(
                                                    when (modeKey) {
                                                        "hdr10" -> "Dolby Vision: Force HDR10 (Profile 7/8)"
                                                        "off" -> "Dolby Vision: Native Decoder"
                                                        else -> "Dolby Vision: Auto Fallback"
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                                item {
                                    val dvNote = when {
                                        detectedDvProfile5 -> "Profile 5 detected — native decoder kept to prevent color shift."
                                        displaySupportsDv -> "Display supports Dolby Vision (Profile 7/8 can still force HDR10)."
                                        else -> "Display lacks Dolby Vision — Auto decodes Profile 7/8 as HDR10."
                                    }
                                    Text(
                                        text = dvNote,
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }

                                if (isTv) {
                                    item { DrawerSectionHeader("TV Display Sync") }
                                    item {
                                        DrawerOptionRow(
                                            label = "Auto Frame-Rate Matching (24Hz / 60Hz)",
                                            selected = playbackPreferences.tvAutoFrameRate,
                                            onClick = { onToggleTvAutoFrameRate(!playbackPreferences.tvAutoFrameRate) }
                                        )
                                    }
                                }

                                item { DrawerSectionHeader("Decoder Compatibility") }
                                item {
                                    DrawerOptionRow(
                                        label = "Hardware + FFmpeg Fallback (Auto)",
                                        selected = !preferExtensionDecoders,
                                        onClick = { onSetPreferExtensionDecoders(false) }
                                    )
                                }
                                item {
                                    DrawerOptionRow(
                                        label = "Prefer FFmpeg Software Decoders",
                                        selected = preferExtensionDecoders,
                                        onClick = { onSetPreferExtensionDecoders(true) }
                                    )
                                }

                                if (!isOffline && !isSmb) {
                                    item { DrawerSectionHeader("Direct Play & Stream Quality") }
                                    item {
                                        DrawerOptionRow(
                                            label = "Direct Play Only (No Transcoding)",
                                            selected = directPlayOnly,
                                            onClick = { onToggleDirectPlayOnly(!directPlayOnly) }
                                        )
                                    }
                                    if (directPlayOnly) {
                                        item {
                                            Text(
                                                text = "Original video plays directly via hardware or built-in FFmpeg decoders. Turn off Direct Play Only above to use HLS transcoding.",
                                                color = TextSecondary,
                                                fontSize = 11.sp,
                                                lineHeight = 15.sp,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }
                                    } else {
                                        items(StreamProfile.entries) { profile ->
                                            DrawerOptionRow(
                                                label = profile.label,
                                                selected = streamProfile == profile,
                                                onClick = { onSelectStreamProfile(profile) }
                                            )
                                        }
                                    }
                                }

                                item { DrawerSectionHeader("External Player") }
                                item {
                                    DrawerOptionRow(
                                        label = "Open in External Player (VLC / mpv / Kodi)",
                                        selected = false,
                                        onClick = onOpenExternalPlayer
                                    )
                                }

                                item { DrawerSectionHeader("Video Aspect Ratio") }
                                items(resizeLabels.indices.toList()) { idx ->
                                    DrawerOptionRow(
                                        label = resizeLabels[idx],
                                        selected = resizeModeIndex == idx,
                                        onClick = { onSelectResizeMode(idx) }
                                    )
                                }

                                if (chapters.isNotEmpty()) {
                                    item { DrawerSectionHeader("Chapters") }
                                    items(chapters) { ch ->
                                        DrawerChapterRow(
                                            title = ch.name ?: "Chapter",
                                            timeLabel = formatDurationMs(ch.startSeconds * 1000L),
                                            onClick = { onSeekChapter(ch.startSeconds * 1000L) }
                                        )
                                    }
                                }
                            }

                            PlayerDrawerTab.SPEED -> {
                                items(listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)) { rate ->
                                    DrawerOptionRow(
                                        label = if (rate == 1.0f) "Normal (1.0x)" else "${rate}x",
                                        selected = playbackSpeed == rate,
                                        onClick = { onSelectPlaybackSpeed(rate) }
                                    )
                                }
                            }

                            PlayerDrawerTab.SLEEP -> {
                                items(SleepTimerOption.entries) { option ->
                                    DrawerOptionRow(
                                        label = option.label,
                                        selected = sleepOption == option,
                                        onClick = { onSelectSleepOption(option) }
                                    )
                                }
                                item { DrawerSectionHeader("Comfort & Screen Care") }
                                item {
                                    DrawerOptionRow(
                                        label = "Gentle 30s Volume Fade-Out",
                                        selected = playbackPreferences.sleepTimerFadeEnabled,
                                        onClick = {
                                            val next = !playbackPreferences.sleepTimerFadeEnabled
                                            onUpdatePreferences(playbackPreferences.copy(sleepTimerFadeEnabled = next))
                                            onShowToast(if (next) "Sleep fade-out enabled" else "Sleep fade-out off")
                                        }
                                    )
                                }
                                if (isTv) {
                                    item {
                                        DrawerOptionRow(
                                            label = "OLED Ambient Pause Dim (20s idle)",
                                            selected = playbackPreferences.tvAmbientPauseDimEnabled,
                                            onClick = {
                                                val next = !playbackPreferences.tvAmbientPauseDimEnabled
                                                onUpdatePreferences(playbackPreferences.copy(tvAmbientPauseDimEnabled = next))
                                                onShowToast(if (next) "Ambient pause dim on" else "Ambient pause dim off")
                                            }
                                        )
                                    }
                                }
                            }

                            PlayerDrawerTab.INFO -> {
                                val infoRows = listOfNotNull(
                                    "Title" to (initialItem.seriesName?.let { "$it · ${initialItem.name}" } ?: initialItem.name),
                                    "Source" to when {
                                        isOffline -> "Offline Local Storage"
                                        isSmb -> "SMB2/SMB3 (${initialItem.smbShare?.displayName ?: "Share"})"
                                        directPlayOnly -> "Jellyfin (Direct Play Only · $activeDirectEndpointLabel)"
                                        !effectiveProfile.isHls -> "Jellyfin (Direct · $activeDirectEndpointLabel)"
                                        else -> "Jellyfin (${effectiveProfile.shortLabel})"
                                    },
                                    "Playback Engine" to buildString {
                                        append(activeEngine.displayName)
                                        if (activeEngineReason.isNotBlank()) append(" ($activeEngineReason)")
                                    },
                                    "Display HDR" to displayHdrCaps.summaryLine(),
                                    "Resolution" to listOf(telemetry.resolutionTag, telemetry.dimensionsText)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · ")
                                        .ifBlank { "Detecting..." },
                                    "Dynamic Range" to telemetry.hdrTag.ifBlank { "SDR" },
                                    "Video Codec" to telemetry.videoCodec,
                                    "Decoder Mode" to when {
                                        activeEngine == ActivePlayerEngine.MPV -> "Built-in libmpv (MediaCodec + FFmpeg + libplacebo)"
                                        preferExtensionDecoders -> "FFmpeg Software Priority"
                                        else -> "Hardware + FFmpeg Fallback"
                                    },
                                    telemetry.frameRate.takeIf { it.isNotBlank() }?.let { "Frame Rate" to it },
                                    matchedDisplayHz?.let { "TV Refresh Rate" to String.format("%.2f Hz", it) },
                                    telemetry.videoBitrate.takeIf { it.isNotBlank() }?.let { "Video Bitrate" to it },
                                    "Audio" to listOf(telemetry.audioCodec, telemetry.audioChannels)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · ")
                                        .ifBlank { "Hardware / FFmpeg" },
                                    "HDMI Audio Ready" to hdmiAudioSummary.summaryLine(),
                                    "Audio Output Mode" to when (playbackPreferences.audioPassthroughMode.lowercase()) {
                                        "force" -> "Force HDMI Passthrough"
                                        "pcm" -> "PCM Only"
                                        else -> "Auto HDMI"
                                    },
                                    "Dolby Vision Mode" to when (playbackPreferences.dolbyVisionFallbackMode.lowercase()) {
                                        "hdr10" -> "Force HDR10 (Profile 7/8)"
                                        "off" -> "Native DV"
                                        else -> if (displaySupportsDv) "Auto (Native DV)" else "Auto (HDR10 Fallback)"
                                    },
                                    if (playbackPreferences.audioBoostDb > 0) {
                                        "Audio Boost" to if (activeCompressedPassthrough) "Bypassed (Passthrough)" else "+${playbackPreferences.audioBoostDb} dB"
                                    } else null,
                                    "Subtitle" to telemetry.activeSubtitle,
                                    if (subtitleOffsetMs != 0L) "Subtitle Delay" to String.format("%+.2fs", subtitleOffsetMs / 1000.0) else null,
                                    "Aspect Mode" to currentResizeLabel,
                                    initialItem.smbRelativePath?.takeIf { it.isNotBlank() }?.let { "File Path" to it.replace('\\', '/') }
                                )

                                items(infoRows) { (k, v) ->
                                    MediaInfoRow(label = k, value = v)
                                }
                            }

                            PlayerDrawerTab.EPISODES -> Unit
                        }
                    }
                    } else {
                        val episodesListState = rememberLazyListState()
                        val activeIndex = remember(seasonEpisodes, initialItem.id) {
                            seasonEpisodes.indexOfFirst { it.id == initialItem.id }
                        }

                        LaunchedEffect(selectedEpisodeSeasonKey, seasonEpisodes.size, initialItem.id, visible) {
                            if (visible && activeIndex >= 0) {
                                runCatching {
                                    episodesListState.scrollToItem((activeIndex - 1).coerceAtLeast(0))
                                }
                                if (isTv) {
                                    delay(70)
                                    runCatching { currentEpisodeFocusRequester.requestFocus() }
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                                if (episodeSeasons.size > 1) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        items(episodeSeasons, key = { it.first }) { (seasonKey, label) ->
                                            DrawerMiniPill(
                                                label = label,
                                                highlight = seasonKey == selectedEpisodeSeasonKey,
                                                onClick = { onSelectEpisodeSeason(seasonKey) }
                                            )
                                        }
                                    }
                                }

                                when {
                                    isLoadingEpisodes && seasonEpisodes.isEmpty() -> {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                CircularProgressIndicator(
                                                    color = CinemaAmber,
                                                    strokeWidth = 2.5.dp,
                                                    modifier = Modifier.size(28.dp)
                                                )
                                                Text(
                                                    text = "Loading episodes...",
                                                    color = TextSecondary,
                                                    fontSize = 13.sp
                                                )
                                            }
                                        }
                                    }

                                    episodesError != null && seasonEpisodes.isEmpty() -> {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                                modifier = Modifier.padding(horizontal = 16.dp)
                                            ) {
                                                Text(
                                                    text = episodesError,
                                                    color = TextSecondary,
                                                    fontSize = 13.sp
                                                )
                                                DrawerMiniPill(
                                                    label = "Retry",
                                                    highlight = true,
                                                    onClick = onRetryLoadEpisodes
                                                )
                                            }
                                        }
                                    }

                                    seasonEpisodes.isEmpty() -> {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "No other episodes available for this season.",
                                                color = TextSecondary,
                                                fontSize = 13.sp
                                            )
                                        }
                                    }

                                    else -> {
                                        LazyColumn(
                                            state = episodesListState,
                                            verticalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f)
                                        ) {
                                            itemsIndexed(
                                                seasonEpisodes,
                                                key = { _, ep -> ep.id }
                                            ) { idx, ep ->
                                                val isCurrent = ep.id == initialItem.id
                                                DrawerEpisodeCard(
                                                    episode = ep,
                                                    isCurrent = isCurrent,
                                                    modifier = if (isCurrent || (activeIndex < 0 && idx == 0)) {
                                                        Modifier.focusRequester(currentEpisodeFocusRequester)
                                                    } else {
                                                        Modifier
                                                    },
                                                    onClick = {
                                                        if (isCurrent) {
                                                            onDismiss()
                                                        } else {
                                                            onSelectEpisode(ep)
                                                        }
                                                    }
                                                )
                                            }
                                    }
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
private fun DrawerEpisodeCard(
    episode: UnifiedMediaItem,
    isCurrent: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isTv = LocalIsTv.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.97f
            focused && isTv -> 1.02f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "drawerEpisodeScale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            focused && isTv -> FocusHaloWhite
            isCurrent -> CinemaAmber.copy(alpha = 0.16f)
            else -> CarbonElevated.copy(alpha = 0.65f)
        },
        label = "drawerEpisodeBg"
    )
    val titleColor = if (focused && isTv) ObsidianBg else TextPrimary
    val metaColor = if (focused && isTv) ObsidianBg.copy(alpha = 0.72f) else TextSecondary

    val progressFraction = when {
        episode.playedPercentage > 1.0 && episode.playedPercentage < 95.0 ->
            (episode.playedPercentage / 100.0).toFloat().coerceIn(0f, 1f)
        episode.runtimeSeconds > 0L && episode.playbackPositionSeconds > 15L && !episode.isPlayed ->
            (episode.playbackPositionSeconds.toFloat() / episode.runtimeSeconds.toFloat()).coerceIn(0f, 1f)
        else -> 0f
    }

    val epTag = when {
        episode.seasonNumber != null && episode.episodeNumber != null ->
            "S${episode.seasonNumber} E${episode.episodeNumber}"
        episode.episodeNumber != null ->
            "Episode ${episode.episodeNumber}"
        else -> null
    }
    val runtimeMin = (episode.runtimeSeconds / 60L).takeIf { it > 0L }?.let { "${it}m" }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (isTv) {
                    Modifier.focusProperties {
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                    }
                } else Modifier
            )
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(
                width = when {
                    focused && isTv -> 2.dp
                    isCurrent -> 1.25.dp
                    else -> 1.dp
                },
                color = when {
                    focused && isTv -> FocusHaloWhite
                    isCurrent -> CinemaAmber.copy(alpha = 0.75f)
                    else -> HairlineBorder
                },
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier
                .width(if (isTv) 124.dp else 108.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(9.dp))
                .background(CarbonSurface)
        ) {
            val thumbUrl = episode.backdropUrl.ifBlank { episode.posterUrl }
            CinemaArtwork(
                url = thumbUrl,
                contentDescription = episode.name,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.58f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = if (isCurrent) CinemaAmber else Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (episode.isPlayed) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(ElectricCyan),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Watched",
                        tint = ObsidianBg,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
            if (progressFraction > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.Black.copy(alpha = 0.6f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressFraction)
                            .height(3.dp)
                            .background(if (isCurrent) CinemaAmber else ElectricCyan)
                    )
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!epTag.isNullOrBlank()) {
                    Text(
                        text = epTag,
                        color = if (focused && isTv) ObsidianBg else if (isCurrent) CinemaAmber else ElectricCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (isCurrent) {
                    Surface(
                        color = if (focused && isTv) ObsidianBg.copy(alpha = 0.16f) else CinemaAmber.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(5.dp)
                    ) {
                        Text(
                            text = "NOW PLAYING",
                            color = if (focused && isTv) ObsidianBg else CinemaAmber,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.4.sp,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                        )
                    }
                }
                if (!runtimeMin.isNullOrBlank()) {
                    Text(
                        text = "· $runtimeMin",
                        color = metaColor,
                        fontSize = 11.sp
                    )
                }
            }

            Text(
                text = episode.name,
                color = titleColor,
                fontSize = if (isTv) 13.5.sp else 13.sp,
                fontWeight = if (isCurrent || (focused && isTv)) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (!episode.overview.isNullOrBlank()) {
                Text(
                    text = episode.overview,
                    color = metaColor,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 14.sp
                )
            }
        }
    }
}

@Composable
internal fun DrawerSectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        color = TextMuted,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
    )
}

@Composable
internal fun MediaInfoRow(label: String, value: String) {
    val isTv = LocalIsTv.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isTv) {
                    Modifier
                        .focusProperties {
                            left = FocusRequester.Cancel
                            right = FocusRequester.Cancel
                        }
                        .focusable(interactionSource = interactionSource)
                } else Modifier
            )
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (focused && isTv) FocusHaloWhite else CarbonElevated.copy(alpha = 0.55f)
            )
            .border(
                width = if (focused && isTv) 2.dp else 0.dp,
                color = if (focused && isTv) FocusHaloWhite else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 14.dp, vertical = if (isTv) 11.dp else 10.dp)
    ) {
        Text(
            text = label,
            color = if (focused && isTv) ObsidianBg.copy(alpha = 0.72f) else TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            color = if (focused && isTv) ObsidianBg else TextPrimary,
            fontSize = 13.sp,
            fontWeight = if (focused && isTv) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun DrawerChapterRow(
    title: String,
    timeLabel: String,
    onClick: () -> Unit
) {
    val isTv = LocalIsTv.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.97f
            focused && isTv -> 1.025f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "chapterRowScale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (focused && isTv) FocusHaloWhite else CarbonElevated.copy(alpha = 0.65f),
        label = "chapterRowBg"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (isTv) {
                    Modifier.focusProperties {
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                    }
                } else Modifier
            )
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(
                width = if (focused && isTv) 2.dp else 0.dp,
                color = if (focused && isTv) FocusHaloWhite else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = if (isTv) 13.dp else 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = if (focused && isTv) ObsidianBg else TextPrimary,
            fontSize = 13.sp,
            fontWeight = if (focused && isTv) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = timeLabel,
            color = if (focused && isTv) ObsidianBg else CinemaAmber,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
internal fun DrawerOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val isTv = LocalIsTv.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.97f
            focused && isTv -> 1.025f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "drawerRowScale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            focused && isTv -> FocusHaloWhite
            selected -> CinemaAmber.copy(alpha = 0.18f)
            else -> CarbonElevated.copy(alpha = 0.55f)
        },
        label = "drawerRowBg"
    )
    val fgColor by animateColorAsState(
        targetValue = when {
            focused && isTv -> ObsidianBg
            selected -> CinemaAmber
            else -> TextPrimary
        },
        label = "drawerRowFg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            focused && isTv && selected -> CinemaAmber
            focused && isTv -> FocusHaloWhite
            selected -> CinemaAmber.copy(alpha = 0.50f)
            else -> Color.Transparent
        },
        label = "drawerRowBorder"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (isTv) {
                    Modifier.focusProperties {
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                    }
                } else Modifier
            )
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(
                width = if (focused && isTv) 2.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = if (isTv) 14.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = fgColor,
            fontSize = if (isTv) 14.sp else 13.sp,
            fontWeight = if (selected || (focused && isTv)) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Default.Check,
                contentDescription = "Selected",
                tint = fgColor,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
internal fun DrawerMiniPill(
    label: String,
    highlight: Boolean = false,
    onClick: () -> Unit
) {
    val isTv = LocalIsTv.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.94f
            focused && isTv -> 1.07f
            else -> 1f
        },
        label = "drawerMiniScale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            focused && isTv -> FocusHaloWhite
            highlight -> CinemaAmber.copy(alpha = 0.22f)
            else -> CarbonSurface
        },
        label = "drawerMiniBg"
    )
    val fgColor by animateColorAsState(
        targetValue = when {
            focused && isTv -> ObsidianBg
            highlight -> CinemaAmber
            else -> TextPrimary
        },
        label = "drawerMiniFg"
    )

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            width = if (focused && isTv) 2.dp else 1.dp,
            color = when {
                focused && isTv -> FocusHaloWhite
                highlight -> CinemaAmber.copy(alpha = 0.6f)
                else -> HairlineBorder
            }
        ),
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        Text(
            text = label,
            color = fgColor,
            fontSize = if (isTv) 12.sp else 11.sp,
            fontWeight = if (focused && isTv) FontWeight.Bold else FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = if (isTv) 8.dp else 6.dp)
        )
    }
}

@Composable
internal fun DrawerChipButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isTv = LocalIsTv.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.95f
            focused && isTv -> 1.06f
            else -> 1f
        },
        label = "drawerChipScale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            focused && isTv -> FocusHaloWhite
            selected -> CinemaAmber
            else -> CarbonElevated.copy(alpha = 0.65f)
        },
        label = "drawerChipBg"
    )
    val fgColor by animateColorAsState(
        targetValue = when {
            focused && isTv -> ObsidianBg
            selected -> ObsidianBg
            else -> TextPrimary
        },
        label = "drawerChipFg"
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .border(
                width = if (focused && isTv) 2.dp else 1.dp,
                color = when {
                    focused && isTv && selected -> CinemaAmber
                    focused && isTv -> FocusHaloWhite
                    selected -> CinemaAmber
                    else -> HairlineBorder
                },
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(vertical = if (isTv) 10.dp else 8.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fgColor,
            fontSize = if (isTv) 12.sp else 11.sp,
            fontWeight = if (selected || (focused && isTv)) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
