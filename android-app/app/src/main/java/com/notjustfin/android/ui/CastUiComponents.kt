package com.notjustfin.android.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ClosedCaptionOff
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notjustfin.android.cast.CastConnectionState
import com.notjustfin.android.cast.CastUiState
import com.notjustfin.android.cast.NotJustFinCastManager
import com.notjustfin.android.ui.theme.CarbonElevated
import com.notjustfin.android.ui.theme.CarbonSurface
import com.notjustfin.android.ui.theme.CinemaAmber
import com.notjustfin.android.ui.theme.ElectricCyan
import com.notjustfin.android.ui.theme.ExpressiveIndigoContainer
import com.notjustfin.android.ui.theme.GlassSurface
import com.notjustfin.android.ui.theme.HairlineBorder
import com.notjustfin.android.ui.theme.ObsidianBg
import com.notjustfin.android.ui.theme.TextMuted
import com.notjustfin.android.ui.theme.TextPrimary
import com.notjustfin.android.ui.theme.TextSecondary

@Composable
internal fun CastHeaderIconButton(
    castState: CastUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!castState.isCastAvailable) return
    val isConnected = castState.connectionState == CastConnectionState.CONNECTED
    val isConnecting = castState.connectionState == CastConnectionState.CONNECTING
    GlassIconButton(
        icon = if (isConnected) Icons.Default.CastConnected else Icons.Default.Cast,
        contentDescription = if (isConnected) {
            "Connected to ${castState.connectedDeviceName ?: "Chromecast"}"
        } else {
            "Cast to Chromecast"
        },
        tint = when {
            isConnected -> ElectricCyan
            isConnecting -> CinemaAmber
            else -> TextPrimary
        },
        onClick = onClick,
        modifier = modifier
    )
}

@Composable
internal fun CastMiniControllerBar(
    castState: CastUiState,
    onOpenRemote: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = castState.isCastAvailable &&
        (castState.connectionState == CastConnectionState.CONNECTED ||
            castState.connectionState == CastConnectionState.CONNECTING)

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
        modifier = modifier
    ) {
        val progress = if (castState.durationMs > 0L) {
            (castState.positionMs.toFloat() / castState.durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f

        Surface(
            color = CarbonElevated.copy(alpha = 0.96f),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
            shadowElevation = 14.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clickable(onClick = onOpenRemote)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Thin live progress bar along the top edge
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(Color.White.copy(alpha = 0.1f))
                ) {
                    if (progress > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .height(2.5.dp)
                                .background(ElectricCyan)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    val artUrl = castState.activeItem?.posterUrl?.ifBlank { castState.activeItem.backdropUrl }.orEmpty()
                    if (artUrl.isNotBlank()) {
                        CinemaArtwork(
                            url = artUrl,
                            contentDescription = castState.activeItem?.name ?: "Casting",
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ExpressiveIndigoContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CastConnected,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = castState.activeItem?.let { item ->
                                if (!item.seriesName.isNullOrBlank() && item.seasonNumber != null && item.episodeNumber != null) {
                                    "${item.seriesName} · S${item.seasonNumber}E${item.episodeNumber}"
                                } else item.name
                            } ?: (castState.connectedDeviceName ?: "Chromecast"),
                            color = TextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                castState.connectionState == CastConnectionState.CONNECTING ->
                                    "Connecting to ${castState.connectedDeviceName ?: "Chromecast"}..."
                                castState.castError != null ->
                                    "Tap for Cast status"
                                castState.isLoadingMedia || castState.isBuffering ->
                                    "Buffering on ${castState.connectedDeviceName ?: "TV"}..."
                                castState.activeItem != null ->
                                    "Casting to ${castState.connectedDeviceName ?: "Chromecast"}"
                                else ->
                                    "Connected · Select any movie or show to cast"
                            },
                            color = if (castState.castError != null) CinemaAmber else ElectricCyan,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (castState.activeItem != null) {
                        if (castState.isLoadingMedia || castState.isBuffering) {
                            CircularProgressIndicator(
                                color = ElectricCyan,
                                strokeWidth = 2.dp,
                                modifier = Modifier
                                    .padding(horizontal = 8.dp)
                                    .size(22.dp)
                            )
                        } else {
                            IconButton(
                                onClick = onTogglePlayPause,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    imageVector = if (castState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (castState.isPlaying) "Pause cast" else "Play cast",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onDisconnect,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Disconnect Chromecast",
                            tint = TextSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CastDevicePickerSheet(
    castState: CastUiState,
    pendingTitle: String?,
    onSelectDevice: (String) -> Unit,
    onOpenRemote: () -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit
) {
    DisposableEffect(Unit) {
        NotJustFinCastManager.startActiveDiscovery()
        onDispose {
            NotJustFinCastManager.stopActiveDiscovery()
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CarbonElevated,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Cast,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Cast to Device",
                            color = TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (!pendingTitle.isNullOrBlank()) {
                            Text(
                                text = "Ready to cast: $pendingTitle",
                                color = TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (castState.connectionState != CastConnectionState.CONNECTED) {
                    CircularProgressIndicator(
                        color = ElectricCyan,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (!castState.castError.isNullOrBlank()) {
                Surface(
                    color = CinemaAmber.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, CinemaAmber.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = castState.castError,
                        color = TextPrimary,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (castState.connectionState == CastConnectionState.CONNECTED) {
                Surface(
                    color = ExpressiveIndigoContainer,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CastConnected,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = castState.connectedDeviceName ?: "Chromecast",
                                    color = TextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = castState.activeItem?.name ?: "Connected & ready",
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = { NotJustFinCastManager.toggleMute() },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (castState.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "Mute TV",
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Slider(
                                value = if (castState.isMuted) 0f else castState.volume,
                                onValueChange = { NotJustFinCastManager.setVolume(it) },
                                colors = SliderDefaults.colors(
                                    thumbColor = ElectricCyan,
                                    activeTrackColor = ElectricCyan,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (castState.activeItem != null) {
                                ExpressiveFocusButton(
                                    text = "Open Remote",
                                    icon = Icons.Default.Tv,
                                    primary = true,
                                    onClick = {
                                        onDismiss()
                                        onOpenRemote()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            ExpressiveFocusButton(
                                text = "Disconnect",
                                icon = Icons.Default.Stop,
                                primary = false,
                                onClick = {
                                    onDisconnect()
                                    onDismiss()
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            if (castState.devices.isEmpty()) {
                Surface(
                    color = CarbonSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 22.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tv,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "Searching for Chromecast devices...",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Ensure your phone and Chromecast or Google TV are connected to the same Wi-Fi network.",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    castState.devices.forEach { device ->
                        Surface(
                            color = if (device.isSelected) ExpressiveIndigoContainer else CarbonSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(
                                1.dp,
                                if (device.isSelected) ElectricCyan.copy(alpha = 0.65f) else HairlineBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectDevice(device.routeId)
                                    onDismiss()
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
                            ) {
                                Icon(
                                    imageVector = if (device.isSelected) Icons.Default.CastConnected else Icons.Default.Tv,
                                    contentDescription = null,
                                    tint = if (device.isSelected) ElectricCyan else TextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = device.name,
                                        color = TextPrimary,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (device.isSelected) "Connected" else device.description,
                                        color = if (device.isSelected) ElectricCyan else TextSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                when {
                                    device.isConnecting -> CircularProgressIndicator(
                                        color = ElectricCyan,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    device.isSelected -> Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Connected",
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(20.dp)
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CastExpandedRemoteSheet(
    castState: CastUiState,
    onResumeOnPhone: () -> Unit,
    onStopCasting: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isDraggingSlider by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val durationMs = castState.durationMs.coerceAtLeast(0L)
    val displayPosMs = if (isDraggingSlider && durationMs > 0L) {
        (dragFraction * durationMs).toLong()
    } else {
        castState.positionMs.coerceAtLeast(0L)
    }
    val sliderFraction = if (durationMs > 0L) {
        (displayPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianBg,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Artwork Banner + Device Pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(CarbonSurface)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(20.dp))
            ) {
                val art = castState.activeItem?.backdropUrl?.ifBlank { castState.activeItem.posterUrl }.orEmpty()
                if (art.isNotBlank()) {
                    CinemaArtwork(
                        url = art,
                        contentDescription = castState.activeItem?.name ?: "Casting",
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    ObsidianBg.copy(alpha = 0.28f),
                                    ObsidianBg.copy(alpha = 0.88f)
                                )
                            )
                        )
                )
                Surface(
                    color = GlassSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CastConnected,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Casting to ${castState.connectedDeviceName ?: "Chromecast"}",
                            color = ElectricCyan,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(14.dp)
                ) {
                    val item = castState.activeItem
                    Text(
                        text = item?.seriesName?.takeIf { it.isNotBlank() } ?: item?.name ?: "Connected to TV",
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = item?.let {
                        if (!it.seriesName.isNullOrBlank()) {
                            listOfNotNull(
                                if (it.seasonNumber != null && it.episodeNumber != null) "S${it.seasonNumber} E${it.episodeNumber}" else null,
                                it.name
                            ).joinToString(" · ")
                        } else {
                            listOfNotNull(it.productionYear?.toString(), it.origin.label).joinToString(" · ")
                        }
                    }.orEmpty()
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            color = TextSecondary,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (!castState.castError.isNullOrBlank()) {
                Surface(
                    color = CinemaAmber.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, CinemaAmber.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = castState.castError,
                        color = TextPrimary,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Seek Timeline
            Column {
                Slider(
                    value = sliderFraction,
                    onValueChange = { frac ->
                        isDraggingSlider = true
                        dragFraction = frac
                    },
                    onValueChangeFinished = {
                        isDraggingSlider = false
                        if (durationMs > 0L) {
                            NotJustFinCastManager.seekTo((dragFraction * durationMs).toLong())
                        }
                    },
                    enabled = durationMs > 0L && castState.activeItem != null,
                    colors = SliderDefaults.colors(
                        thumbColor = ElectricCyan,
                        activeTrackColor = ElectricCyan,
                        inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = formatDurationMs(displayPosMs),
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    Text(
                        text = formatDurationMs(durationMs),
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            // Primary Transport Controls
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = { NotJustFinCastManager.seekRelative(-10_000L) },
                    enabled = castState.activeItem != null,
                    modifier = Modifier.size(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Replay10,
                        contentDescription = "Rewind 10 seconds",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Surface(
                    color = ElectricCyan,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(64.dp)
                        .clickable(enabled = castState.activeItem != null) {
                            NotJustFinCastManager.togglePlayPause()
                        }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        if (castState.isLoadingMedia || castState.isBuffering) {
                            CircularProgressIndicator(
                                color = ObsidianBg,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(28.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (castState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (castState.isPlaying) "Pause" else "Play",
                                tint = ObsidianBg,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }

                IconButton(
                    onClick = { NotJustFinCastManager.seekRelative(30_000L) },
                    enabled = castState.activeItem != null,
                    modifier = Modifier.size(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Forward30,
                        contentDescription = "Forward 30 seconds",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            // TV Volume Slider + Subtitle Toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = { NotJustFinCastManager.toggleMute() },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (castState.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Toggle TV Mute",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Slider(
                    value = if (castState.isMuted) 0f else castState.volume,
                    onValueChange = { NotJustFinCastManager.setVolume(it) },
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White.copy(alpha = 0.85f),
                        inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier.weight(1f)
                )
                if (castState.subtitlesAvailable) {
                    Surface(
                        color = if (castState.subtitlesEnabled) ExpressiveIndigoContainer else CarbonSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (castState.subtitlesEnabled) ElectricCyan.copy(alpha = 0.6f) else HairlineBorder
                        ),
                        modifier = Modifier.clickable { NotJustFinCastManager.toggleSubtitles() }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Icon(
                                imageVector = if (castState.subtitlesEnabled) Icons.Default.ClosedCaption else Icons.Default.ClosedCaptionOff,
                                contentDescription = "Toggle Cast Subtitles",
                                tint = if (castState.subtitlesEnabled) ElectricCyan else TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "CC",
                                color = if (castState.subtitlesEnabled) ElectricCyan else TextSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Bottom Action Row: Resume on Phone + Stop Casting
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (castState.activeItem != null) {
                    ExpressiveFocusButton(
                        text = "Resume on Phone",
                        icon = Icons.Default.PhoneAndroid,
                        primary = true,
                        onClick = {
                            onDismiss()
                            onResumeOnPhone()
                        },
                        modifier = Modifier.weight(1.2f)
                    )
                }
                ExpressiveFocusButton(
                    text = "Stop Casting",
                    icon = Icons.Default.Stop,
                    primary = false,
                    onClick = {
                        onStopCasting()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
