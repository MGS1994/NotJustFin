package com.notjustfin.android.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notjustfin.android.data.JellyfinClient
import com.notjustfin.android.data.MediaOrigin
import com.notjustfin.android.data.PersonInfo
import com.notjustfin.android.data.ServerSession
import com.notjustfin.android.data.UnifiedMediaItem
import com.notjustfin.android.data.UnifiedMediaMapper
import com.notjustfin.android.player.ExternalPlayerLauncher
import com.notjustfin.android.smb.OfflineDownloadRecord
import com.notjustfin.android.smb.SmbCatalogDatabase
import com.notjustfin.android.smb.SmbLibraryScraper
import com.notjustfin.android.tv.LocalIsTv
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import com.notjustfin.android.cast.CastConnectionState
import com.notjustfin.android.cast.CastUiState
import com.notjustfin.android.ui.theme.CarbonElevated
import com.notjustfin.android.ui.theme.CarbonSurface
import com.notjustfin.android.ui.theme.CinemaAmber
import com.notjustfin.android.ui.theme.ElectricCyan
import com.notjustfin.android.ui.theme.ExpressiveIndigo
import com.notjustfin.android.ui.theme.ExpressiveIndigoContainer
import com.notjustfin.android.ui.theme.HairlineBorder
import com.notjustfin.android.ui.theme.ObsidianBg
import com.notjustfin.android.ui.theme.TextPrimary
import com.notjustfin.android.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun DetailMobileLayout(
    item: UnifiedMediaItem,
    isSmb: Boolean,
    isFavorite: Boolean,
    isPlayed: Boolean,
    seasons: List<Pair<String, String>>,
    selectedSeasonKey: String?,
    episodes: List<UnifiedMediaItem>,
    isLoadingEpisodes: Boolean,
    episodesError: String?,
    cast: List<PersonInfo>,
    similarItems: List<UnifiedMediaItem>,
    meta: String,
    techBadges: List<Pair<String, Boolean>>,
    playButtonLabel: String,
    canStartOver: Boolean,
    canOpenExternal: Boolean,
    canUseSyncPlay: Boolean,
    syncPlayGroupName: String?,
    externalStatusNote: String?,
    offlineDownloads: Map<String, OfflineDownloadRecord>,
    castState: CastUiState,
    onTriggerPrimaryPlay: () -> Unit,
    onTriggerStartOver: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleWatched: () -> Unit,
    onOpenCastPicker: () -> Unit,
    onCastItem: (UnifiedMediaItem) -> Unit,
    onWatchTogether: ((UnifiedMediaItem) -> Unit)?,
    onTriggerExternalPlayer: () -> Unit,
    onStartDownload: (UnifiedMediaItem) -> Unit,
    onCancelOrDeleteDownload: (String) -> Unit,
    onStartSeasonDownload: ((List<UnifiedMediaItem>) -> String)?,
    onSetExternalStatusNote: (String) -> Unit,
    onShowFixMatch: () -> Unit,
    onBack: () -> Unit,
    onSelectSeason: (String) -> Unit,
    onRetryEpisodes: () -> Unit,
    onPlay: (UnifiedMediaItem, UnifiedMediaItem?, Boolean) -> Unit,
    onSelectCastPerson: (PersonInfo) -> Unit,
    onSelectItem: (UnifiedMediaItem) -> Unit,
    onToggleEpisodeWatched: (UnifiedMediaItem) -> Unit = {},
    onMarkSeasonWatched: () -> Unit = {},
    onOpenTrailer: () -> Unit = {}
) {
    val horizontalPad = 20.dp
    var synopsisExpanded by remember(item.id) { mutableStateOf(false) }
    var showMoreMenu by remember(item.id) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 44.dp)
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(310.dp)
                ) {
                    CinemaArtwork(
                        url = item.backdropUrl.ifBlank { item.posterUrl },
                        contentDescription = item.name,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.0f to ObsidianBg.copy(alpha = 0.72f),
                                        0.28f to Color.Transparent,
                                        0.62f to ObsidianBg.copy(alpha = 0.35f),
                                        1.0f to ObsidianBg
                                    )
                                )
                            )
                    )
                }

                Column(
                    modifier = Modifier
                        .padding(horizontal = horizontalPad)
                        .navigationBarsPadding()
                ) {
                    val hasClearLogo = item.logoUrl.isNotBlank()
                    if (hasClearLogo) {
                        var logoFailed by remember(item.logoUrl) { mutableStateOf(false) }
                        if (!logoFailed) {
                            AsyncImage(
                                model = item.logoUrl,
                                contentDescription = item.name,
                                contentScale = ContentScale.Fit,
                                alignment = Alignment.CenterStart,
                                onError = { logoFailed = true },
                                modifier = Modifier
                                    .fillMaxWidth(0.76f)
                                    .heightIn(min = 38.dp, max = 78.dp)
                                    .padding(bottom = 4.dp)
                            )
                        } else {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.headlineLarge,
                                color = TextPrimary
                            )
                        }
                    } else {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.headlineLarge,
                            color = TextPrimary
                        )
                    }

                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            color = TextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }

                    if (techBadges.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            techBadges.forEach { (label, highlighted) ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (highlighted) ExpressiveIndigoContainer.copy(alpha = 0.8f) else CarbonSurface.copy(alpha = 0.72f))
                                        .border(
                                            1.dp,
                                            if (highlighted) ElectricCyan.copy(alpha = 0.48f) else HairlineBorder.copy(alpha = 0.6f),
                                            RoundedCornerShape(6.dp)
                                        )
                                        .padding(horizontal = 8.dp, vertical = 3.5.dp)
                                ) {
                                    Text(
                                        text = label,
                                        color = if (highlighted) ElectricCyan else TextSecondary,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.3.sp
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    val playEnabled = !(item.type == "Series" && isLoadingEpisodes && episodes.isEmpty())
                    ExpressiveFocusButton(
                        text = playButtonLabel,
                        icon = if (!playEnabled) null else Icons.Default.PlayArrow,
                        enabled = playEnabled,
                        primary = true,
                        onClick = onTriggerPrimaryPlay,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (canStartOver && item.playedPercentage > 0.0) {
                        val resumeFrac = (item.playedPercentage / 100.0).toFloat().coerceIn(0.03f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(CarbonElevated)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(resumeFrac)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(ElectricCyan)
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Compact icon-action bar (replaces stacked button wall; Cast stays in top-right header)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Top
                    ) {
                        DetailCompactActionItem(
                            icon = if (isFavorite) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            label = if (isFavorite) "Saved" else "My List",
                            active = isFavorite,
                            onClick = onToggleFavorite,
                            modifier = Modifier.weight(1f)
                        )
                        DetailCompactActionItem(
                            icon = if (isPlayed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            label = if (isPlayed) "Unwatch" else "Watched",
                            active = isPlayed,
                            onClick = onToggleWatched,
                            modifier = Modifier.weight(1f)
                        )
                        DetailCompactActionItem(
                            icon = Icons.Default.PlayArrow,
                            label = "Trailer",
                            active = false,
                            onClick = onOpenTrailer,
                            modifier = Modifier.weight(1f)
                        )
                        if (item.type != "Series") {
                            val dlRecord = offlineDownloads[item.id]
                            val dlDone = dlRecord?.status == OfflineDownloadRecord.STATUS_COMPLETED
                            val dlActive = dlRecord?.status == OfflineDownloadRecord.STATUS_DOWNLOADING ||
                                dlRecord?.status == OfflineDownloadRecord.STATUS_QUEUED
                            DetailCompactActionItem(
                                icon = if (dlDone) Icons.Default.Check else Icons.Default.Download,
                                label = when {
                                    dlDone -> "Offline"
                                    dlActive -> "${((dlRecord?.progressFraction ?: 0f) * 100f).toInt()}%"
                                    else -> "Download"
                                },
                                active = dlDone || dlActive,
                                onClick = {
                                    if (dlDone || dlActive) onCancelOrDeleteDownload(item.id) else onStartDownload(item)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (canUseSyncPlay && item.origin == MediaOrigin.JELLYFIN && onWatchTogether != null) {
                            val syncTarget = if (item.type == "Series") {
                                episodes.firstOrNull { !it.isPlayed } ?: episodes.firstOrNull()
                            } else {
                                item
                            }
                            DetailCompactActionItem(
                                icon = Icons.Default.Groups,
                                label = "SyncPlay",
                                active = !syncPlayGroupName.isNullOrBlank(),
                                enabled = syncTarget != null,
                                onClick = { syncTarget?.let { onWatchTogether.invoke(it) } },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        val hasMoreActions = canStartOver || canOpenExternal || isSmb
                        if (hasMoreActions) {
                            Box(
                                contentAlignment = Alignment.TopCenter,
                                modifier = Modifier.weight(1f)
                            ) {
                                DetailCompactActionItem(
                                    icon = Icons.Default.MoreVert,
                                    label = "More",
                                    active = false,
                                    onClick = { showMoreMenu = true },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                DropdownMenu(
                                    expanded = showMoreMenu,
                                    onDismissRequest = { showMoreMenu = false },
                                    modifier = Modifier.background(CarbonElevated)
                                ) {
                                    if (canStartOver) {
                                        DropdownMenuItem(
                                            text = { Text("Start Over", color = TextPrimary) },
                                            leadingIcon = {
                                                Icon(Icons.Default.Replay, contentDescription = null, tint = TextSecondary)
                                            },
                                            onClick = {
                                                showMoreMenu = false
                                                onTriggerStartOver()
                                            }
                                        )
                                    }
                                    if (canOpenExternal) {
                                        DropdownMenuItem(
                                            text = { Text("Open in External Player", color = TextPrimary) },
                                            leadingIcon = {
                                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = TextSecondary)
                                            },
                                            onClick = {
                                                showMoreMenu = false
                                                onTriggerExternalPlayer()
                                            }
                                        )
                                    }
                                    if (isSmb) {
                                        DropdownMenuItem(
                                            text = { Text("Fix Match", color = TextPrimary) },
                                            leadingIcon = {
                                                Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = TextSecondary)
                                            },
                                            onClick = {
                                                showMoreMenu = false
                                                onShowFixMatch()
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!item.overview.isNullOrBlank()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 14.dp)
                                .bouncyClickable(focusShape = RoundedCornerShape(8.dp)) {
                                    synopsisExpanded = !synopsisExpanded
                                }
                        ) {
                            Text(
                                text = item.overview!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary.copy(alpha = 0.86f),
                                maxLines = if (synopsisExpanded) Int.MAX_VALUE else 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (item.overview!!.length > 130) {
                                Text(
                                    text = if (synopsisExpanded) "Show less" else "More",
                                    color = ElectricCyan,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(top = 3.dp)
                                )
                            }
                        }
                    }

                    if (cast.isNotEmpty()) {
                        Text(
                            text = "Cast & Crew",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            modifier = Modifier.padding(top = 22.dp, bottom = 10.dp)
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(cast) { person ->
                                val castShape = RoundedCornerShape(12.dp)
                                Surface(
                                    color = CarbonSurface,
                                    shape = castShape,
                                    border = BorderStroke(1.dp, HairlineBorder),
                                    modifier = Modifier.bouncyClickable(focusShape = castShape) {
                                        onSelectCastPerson(person)
                                    }
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                                        Text(person.name, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Text(person.role ?: person.type ?: "Cast", color = TextSecondary, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (seasons.size > 1) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(seasons, key = { it.first.ifBlank { it.second } }) { (seasonKey, seasonLabel) ->
                            val isSelected = seasonKey == selectedSeasonKey
                            val chipShape = RoundedCornerShape(12.dp)
                            Box(
                                modifier = Modifier
                                    .bouncyClickable(
                                        scaleDown = 0.95f,
                                        focusShape = chipShape,
                                        focusScale = 1.05f
                                    ) { onSelectSeason(seasonKey) }
                                    .clip(chipShape)
                                    .background(if (isSelected) ExpressiveIndigoContainer else CarbonSurface)
                                    .border(
                                        1.dp,
                                        if (isSelected) ElectricCyan else HairlineBorder,
                                        chipShape
                                    )
                                    .padding(horizontal = 16.dp, vertical = 9.dp)
                            ) {
                                Text(
                                    text = seasonLabel,
                                    color = if (isSelected) ElectricCyan else TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            if (item.type == "Series") {
                item {
                    val remainingToDownload = episodes.count { ep ->
                        val rec = offlineDownloads[ep.id]
                        rec == null || rec.status == OfflineDownloadRecord.STATUS_FAILED
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = horizontalPad, end = horizontalPad, top = 22.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Episodes",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        if (episodes.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val seasonHasUnwatched = episodes.any { !it.isPlayed }
                                val markShape = RoundedCornerShape(10.dp)
                                Surface(
                                    color = if (seasonHasUnwatched) CarbonSurface else ElectricCyan.copy(alpha = 0.14f),
                                    shape = markShape,
                                    border = BorderStroke(
                                        1.dp,
                                        if (seasonHasUnwatched) HairlineBorder else ElectricCyan.copy(alpha = 0.55f)
                                    ),
                                    modifier = Modifier.bouncyClickable(focusShape = markShape) {
                                        onMarkSeasonWatched()
                                    }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (seasonHasUnwatched) Icons.Default.Visibility else Icons.Default.Check,
                                            contentDescription = null,
                                            tint = if (seasonHasUnwatched) TextSecondary else ElectricCyan,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = if (seasonHasUnwatched) "Mark All" else "All Seen",
                                            color = if (seasonHasUnwatched) TextPrimary else ElectricCyan,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                if (onStartSeasonDownload != null) {
                                    val dlShape = RoundedCornerShape(10.dp)
                                    Surface(
                                        color = if (remainingToDownload > 0) CinemaAmber.copy(alpha = 0.16f) else CarbonSurface,
                                        shape = dlShape,
                                        border = BorderStroke(
                                            1.dp,
                                            if (remainingToDownload > 0) CinemaAmber.copy(alpha = 0.55f) else HairlineBorder
                                        ),
                                        modifier = Modifier.bouncyClickable(focusShape = dlShape) {
                                            onSetExternalStatusNote(onStartSeasonDownload(episodes))
                                        }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (remainingToDownload > 0) Icons.Default.Download else Icons.Default.Check,
                                                contentDescription = null,
                                                tint = if (remainingToDownload > 0) CinemaAmber else ElectricCyan,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = if (remainingToDownload > 0) {
                                                    "Download ($remainingToDownload)"
                                                } else {
                                                    "Downloaded"
                                                },
                                                color = if (remainingToDownload > 0) CinemaAmber else ElectricCyan,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (isLoadingEpisodes) {
                    items(4) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = horizontalPad, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ShimmerBox(
                                modifier = Modifier
                                    .width(136.dp)
                                    .aspectRatio(16f / 9f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ShimmerBox(
                                    modifier = Modifier
                                        .fillMaxWidth(0.75f)
                                        .height(14.dp),
                                    shape = RoundedCornerShape(6.dp)
                                )
                                ShimmerBox(
                                    modifier = Modifier
                                        .fillMaxWidth(0.42f)
                                        .height(11.dp),
                                    shape = RoundedCornerShape(6.dp)
                                )
                                ShimmerBox(
                                    modifier = Modifier
                                        .fillMaxWidth(0.9f)
                                        .height(10.dp),
                                    shape = RoundedCornerShape(6.dp)
                                )
                            }
                        }
                    }
                } else if (episodesError != null) {
                    item {
                        Surface(
                            color = CarbonSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Could not load episodes", color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Text(episodesError, color = TextSecondary, fontSize = 12.sp, maxLines = 2)
                                }
                                Spacer(Modifier.width(12.dp))
                                ExpressiveFocusButton(
                                    text = "Retry",
                                    primary = true,
                                    onClick = onRetryEpisodes
                                )
                            }
                        }
                    }
                } else if (episodes.isEmpty()) {
                    item {
                        Text(
                            text = "No episodes found for this season.",
                            color = TextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                        )
                    }
                } else {
                    items(episodes.indices.toList(), key = { idx -> "${episodes[idx].id}-$idx" }) { idx ->
                        val ep = episodes[idx]
                        val nextEp = if (idx + 1 < episodes.size) episodes[idx + 1] else null
                        val runtimeMin = if (ep.runtimeSeconds >= 60L) "${ep.runtimeSeconds / 60L}m" else null
                        val epBadges = listOfNotNull(
                            ep.resolutionLabel?.let { it to it.equals("4K", ignoreCase = true) },
                            ep.hdrLabel?.let { (if (it == "Dolby Vision") "DV" else it) to true },
                            ep.audioLabel?.let {
                                it to (it.contains("Dolby", ignoreCase = true) || it.contains("DTS", ignoreCase = true) || it.contains("TrueHD", ignoreCase = true))
                            }
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = horizontalPad, vertical = 4.dp)
                                .bouncyClickable(
                                    scaleDown = 0.98f,
                                    focusShape = RoundedCornerShape(14.dp),
                                    focusScale = 1.015f
                                ) { onPlay(ep, nextEp, false) }
                                .clip(RoundedCornerShape(14.dp))
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(136.dp)
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
                            ) {
                                CinemaArtwork(
                                    url = ep.backdropUrl.ifBlank { ep.posterUrl },
                                    contentDescription = ep.name,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (ep.isPlayed) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(ObsidianBg.copy(alpha = 0.82f))
                                            .border(1.dp, ElectricCyan.copy(alpha = 0.6f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = "Watched", tint = ElectricCyan, modifier = Modifier.size(12.dp))
                                    }
                                }
                                val pct = (ep.playedPercentage / 100.0).toFloat().coerceIn(0f, 1f)
                                if (pct > 0.02f && pct < 0.96f) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .background(Color.White.copy(alpha = 0.2f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(pct)
                                                .height(3.dp)
                                                .background(ElectricCyan)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${ep.episodeNumber ?: ""}. ${ep.name}".trimStart('.', ' '),
                                    color = TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (runtimeMin != null || epBadges.isNotEmpty()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier
                                            .padding(top = 4.dp)
                                            .horizontalScroll(rememberScrollState())
                                    ) {
                                        if (runtimeMin != null) {
                                            Text(runtimeMin, color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                        }
                                        epBadges.forEach { (badgeText, highlighted) ->
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(if (highlighted) ExpressiveIndigoContainer else CarbonElevated)
                                                    .border(
                                                        0.75.dp,
                                                        if (highlighted) ElectricCyan.copy(alpha = 0.5f) else HairlineBorder,
                                                        RoundedCornerShape(5.dp)
                                                    )
                                                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
                                            ) {
                                                Text(
                                                    text = badgeText,
                                                    color = if (highlighted) ElectricCyan else TextSecondary,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                                if (!ep.overview.isNullOrBlank()) {
                                    Text(
                                        text = ep.overview!!,
                                        color = TextSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 3.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            IconButton(
                                onClick = { onToggleEpisodeWatched(ep) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (ep.isPlayed) Icons.Default.Check else Icons.Default.Visibility,
                                    contentDescription = if (ep.isPlayed) "Mark episode unwatched" else "Mark episode watched",
                                    tint = if (ep.isPlayed) ElectricCyan else TextSecondary.copy(alpha = 0.85f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            EpisodeDownloadIconButton(
                                record = offlineDownloads[ep.id],
                                onStartDownload = { onStartDownload(ep) },
                                onCancelOrDelete = { onCancelOrDeleteDownload(ep.id) }
                            )
                        }
                    }
                }
            }

            if (similarItems.isNotEmpty()) {
                item {
                    SectionTitle("More Like This", topPad = 24.dp)
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(similarItems, key = { "sim-mob-${it.id}" }) { sim ->
                            ModernPosterCard(
                                item = sim,
                                modifier = Modifier.width(126.dp),
                                onClick = { onSelectItem(sim) }
                            )
                        }
                    }
                }
            }
        }

        GlassIconButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            onClick = onBack,
            modifier = Modifier
                .statusBarsPadding()
                .padding(16.dp)
                .align(Alignment.TopStart)
        )

        CastHeaderIconButton(
            castState = castState,
            onClick = onOpenCastPicker,
            modifier = Modifier
                .statusBarsPadding()
                .padding(16.dp)
                .align(Alignment.TopEnd)
        )

        externalStatusNote?.let { note ->
            Surface(
                color = CarbonElevated.copy(alpha = 0.94f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 20.dp)
            ) {
                Text(
                    text = note,
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
internal fun DetailCastFilmographyDialog(
    person: PersonInfo,
    isLoadingFilmography: Boolean,
    castFilmography: List<UnifiedMediaItem>,
    onDismiss: () -> Unit,
    onSelectItem: (UnifiedMediaItem) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        shape = RoundedCornerShape(22.dp),
        title = {
            Column {
                Text(
                    text = person.name,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                val roleText = person.role ?: person.type
                if (!roleText.isNullOrBlank()) {
                    Text(
                        text = roleText,
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 380.dp)
            ) {
                when {
                    isLoadingFilmography -> {
                        CircularProgressIndicator(
                            color = CinemaAmber,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier
                                .size(28.dp)
                                .align(Alignment.Center)
                        )
                    }
                    castFilmography.isEmpty() -> {
                        Text(
                            text = "No other titles found in your library for ${person.name}.",
                            color = TextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                    else -> {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(castFilmography, key = { "film-${it.id}" }) { media ->
                                val rowShape = RoundedCornerShape(12.dp)
                                Surface(
                                    color = CarbonElevated,
                                    shape = rowShape,
                                    border = BorderStroke(1.dp, HairlineBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .bouncyClickable(focusShape = rowShape) {
                                            onSelectItem(media)
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(8.dp)
                                    ) {
                                        CinemaArtwork(
                                            url = media.posterUrl.ifBlank { media.backdropUrl },
                                            contentDescription = media.name,
                                            modifier = Modifier
                                                .width(46.dp)
                                                .aspectRatio(2f / 3f)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = media.name,
                                                color = TextPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val meta = listOfNotNull(
                                                media.productionYear?.toString(),
                                                media.type,
                                                media.origin.label
                                            ).joinToString(" · ")
                                            Text(
                                                text = meta,
                                                color = TextSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = CinemaAmber, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
internal fun DetailCompactActionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentColor = when {
        !enabled -> TextSecondary.copy(alpha = 0.45f)
        active -> ElectricCyan
        else -> TextPrimary.copy(alpha = 0.9f)
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .then(
                if (enabled) {
                    Modifier.bouncyClickable(focusShape = RoundedCornerShape(10.dp), onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(vertical = 8.dp, horizontal = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(21.dp)
        )
        Text(
            text = label,
            color = if (active) ElectricCyan else if (enabled) TextSecondary else TextSecondary.copy(alpha = 0.45f),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
