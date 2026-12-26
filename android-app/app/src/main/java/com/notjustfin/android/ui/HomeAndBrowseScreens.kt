package com.notjustfin.android.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notjustfin.android.cast.CastUiState
import com.notjustfin.android.data.LibraryFilterEngine
import com.notjustfin.android.data.LibraryQuickFilter
import com.notjustfin.android.data.UnifiedMediaItem
import com.notjustfin.android.smb.SmbScrapeProgress
import com.notjustfin.android.tv.LocalIsTv
import com.notjustfin.android.ui.theme.CarbonElevated
import com.notjustfin.android.ui.theme.CarbonSurface
import com.notjustfin.android.ui.theme.CinemaAmber
import com.notjustfin.android.ui.theme.ElectricCyan
import com.notjustfin.android.ui.theme.ExpressiveIndigo
import com.notjustfin.android.ui.theme.ExpressiveIndigoContainer
import com.notjustfin.android.ui.theme.ExpressiveIndigoGlow
import com.notjustfin.android.ui.theme.FocusHaloWhite
import com.notjustfin.android.ui.theme.GlassSurface
import com.notjustfin.android.ui.theme.HairlineBorder
import com.notjustfin.android.ui.theme.ObsidianBg
import com.notjustfin.android.ui.theme.TextMuted
import com.notjustfin.android.ui.theme.TextPrimary
import com.notjustfin.android.ui.theme.TextSecondary
import com.notjustfin.android.ui.theme.WatchBadgeOnSkyBlue
import com.notjustfin.android.ui.theme.WatchBadgeSkyBlue
import com.notjustfin.android.viewmodel.NavTab
import com.notjustfin.android.viewmodel.SourceFilter
import kotlinx.coroutines.delay

@Composable
internal fun ErrorEmptyState(
    message: String,
    onRetry: () -> Unit,
    onSwitchServer: () -> Unit,
    downloadBadgeCount: Int = 0,
    onOpenDownloads: (() -> Unit)? = null,
    contentFocusRequester: FocusRequester? = null,
    railFocusRequester: FocusRequester? = null
) {
    val retryFocus = contentFocusRequester ?: remember { FocusRequester() }
    val downloadsFocus = remember { FocusRequester() }
    val sourcesFocus = remember { FocusRequester() }
    val showDownloadsShortcut = downloadBadgeCount > 0 && onOpenDownloads != null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = CarbonSurface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, HairlineBorder)
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Server Unreachable", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Spacer(Modifier.height(8.dp))
                Text(message, color = TextSecondary, fontSize = 13.sp)
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ExpressiveFocusButton(
                        text = "Retry",
                        icon = Icons.Default.Refresh,
                        primary = true,
                        onClick = onRetry,
                        modifier = Modifier
                            .focusRequester(retryFocus)
                            .focusProperties {
                                right = if (showDownloadsShortcut) downloadsFocus else sourcesFocus
                                if (railFocusRequester != null) left = railFocusRequester
                            }
                    )
                    if (showDownloadsShortcut) {
                        ExpressiveFocusButton(
                            text = "Downloads ($downloadBadgeCount)",
                            icon = Icons.Default.Download,
                            primary = false,
                            onClick = onOpenDownloads!!,
                            modifier = Modifier
                                .focusRequester(downloadsFocus)
                                .focusProperties {
                                    left = retryFocus
                                    right = sourcesFocus
                                }
                        )
                    }
                    ExpressiveFocusButton(
                        text = "Sources",
                        icon = Icons.Default.AccountCircle,
                        primary = false,
                        onClick = onSwitchServer,
                        modifier = Modifier
                            .focusRequester(sourcesFocus)
                            .focusProperties {
                                left = if (showDownloadsShortcut) downloadsFocus else retryFocus
                            }
                    )
                }
            }
        }
    }
}

@Composable
internal fun OfflineStatusBanner(
    message: String,
    downloadBadgeCount: Int,
    onRetry: () -> Unit,
    onOpenDownloads: () -> Unit,
    horizontalPad: androidx.compose.ui.unit.Dp,
    title: String = "Showing cached library"
) {
    Surface(
        color = CarbonElevated.copy(alpha = 0.94f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad, vertical = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.CloudOff,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = TextPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = message,
                    color = TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (downloadBadgeCount > 0) {
                Surface(
                    color = ExpressiveIndigoContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.bouncyClickable(onClick = onOpenDownloads)
                ) {
                    Text(
                        text = "Downloads",
                        color = ElectricCyan,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            Surface(
                color = ElectricCyan,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.bouncyClickable(onClick = onRetry)
            ) {
                Text(
                    text = "Retry",
                    color = ObsidianBg,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreen(
    hasBothSources: Boolean,
    hasSmb: Boolean,
    sourceFilter: SourceFilter,
    onSourceFilterChange: (SourceFilter) -> Unit,
    scrapeProgress: SmbScrapeProgress,
    resumeItems: List<UnifiedMediaItem>,
    nextUpItems: List<UnifiedMediaItem>,
    libraryItems: List<UnifiedMediaItem>,
    collections: List<UnifiedMediaItem>,
    downloadBadgeCount: Int,
    isRefreshing: Boolean = false,
    isOfflineNetwork: Boolean = false,
    loadError: String? = null,
    onSelect: (UnifiedMediaItem) -> Unit,
    onSelectCollection: (UnifiedMediaItem) -> Unit,
    onPlay: (UnifiedMediaItem) -> Unit,
    onMarkContinueWatchingPlayed: (UnifiedMediaItem) -> Unit = {},
    onRemoveFromContinueWatching: (UnifiedMediaItem) -> Unit = {},
    onOpenParentSeries: (UnifiedMediaItem) -> Unit = {},
    onOpenFolders: () -> Unit,
    onOpenDownloads: () -> Unit,
    onRefresh: () -> Unit,
    onOpenAccount: () -> Unit,
    castState: CastUiState = CastUiState(),
    onOpenCastPicker: () -> Unit = {},
    railFocusRequester: FocusRequester? = null,
    contentFocusRequester: FocusRequester? = null
) {
    val isTv = LocalIsTv.current
    val horizontalPad = if (isTv) 40.dp else 20.dp
    val posterWidth = if (isTv) 132.dp else 132.dp
    var continueWatchingActionItem by remember { mutableStateOf<UnifiedMediaItem?>(null) }
    val featured = remember(libraryItems) { libraryItems.take(5) }
    val recentlyAdded = remember(libraryItems) {
        libraryItems.sortedByDescending { it.dateAddedMs }.take(15)
    }
    val movies = remember(libraryItems) { libraryItems.filter { it.type == "Movie" } }
    val series = remember(libraryItems) { libraryItems.filter { it.type == "Series" } }
    val favorites = remember(libraryItems) { libraryItems.filter { it.isFavorite } }

    continueWatchingActionItem?.let { actionItem ->
        ContinueWatchingActionsDialog(
            item = actionItem,
            onPlay = {
                continueWatchingActionItem = null
                onPlay(actionItem)
            },
            onMarkWatched = {
                continueWatchingActionItem = null
                onMarkContinueWatchingPlayed(actionItem)
            },
            onRemoveFromContinueWatching = {
                continueWatchingActionItem = null
                onRemoveFromContinueWatching(actionItem)
            },
            onOpenSeries = if (actionItem.type.equals("Episode", ignoreCase = true)) {
                {
                    continueWatchingActionItem = null
                    onOpenParentSeries(actionItem)
                }
            } else null,
            onDismiss = { continueWatchingActionItem = null }
        )
    }

    // Empty SMB prompt (both TV and Mobile)
    if (libraryItems.isEmpty() && resumeItems.isEmpty() && hasSmb) {
        val foldersBtnFocus = contentFocusRequester ?: remember { FocusRequester() }
        LaunchedEffect(isTv) {
            if (isTv) {
                delay(90)
                runCatching { foldersBtnFocus.requestFocus() }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = if (isTv) 44.dp else 32.dp, vertical = if (isTv) 28.dp else 0.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Your SMB Library is Ready", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Open Folders to connect a NAS/PC share and tap \"Index & Scrape This Folder\" to populate Movies and TV Shows automatically.",
                color = TextSecondary,
                fontSize = 14.sp
            )
            Spacer(Modifier.height(22.dp))
            ExpressiveFocusButton(
                text = "Open SMB Folders",
                icon = Icons.Default.Folder,
                primary = true,
                onClick = onOpenFolders,
                modifier = Modifier
                    .focusRequester(foldersBtnFocus)
                    .focusProperties {
                        if (railFocusRequester != null) left = railFocusRequester
                    }
            )
        }
        return
    }

    if (isTv) {
        // Android TV / Google TV Cinema Spotlight Home:
        // Full-bleed crossfading backdrop at top that reacts live to whichever card is focused below.
        var focusedItem by remember { mutableStateOf<UnifiedMediaItem?>(null) }
        var focusedShelfLabel by remember { mutableStateOf<String?>(null) }

        val defaultSpotlight = resumeItems.firstOrNull()
            ?: nextUpItems.firstOrNull()
            ?: featured.firstOrNull()
            ?: libraryItems.firstOrNull()
        val spotlight = focusedItem ?: defaultSpotlight

        val firstShelfKey = when {
            resumeItems.isNotEmpty() -> "resume"
            nextUpItems.isNotEmpty() -> "nextup"
            recentlyAdded.isNotEmpty() -> "recent"
            collections.isNotEmpty() -> "collections"
            movies.isNotEmpty() -> "movies"
            series.isNotEmpty() -> "series"
            favorites.isNotEmpty() && hasSmb -> "favorites"
            else -> null
        }

        val fallbackContentFocus = contentFocusRequester ?: remember { FocusRequester() }
        LaunchedEffect(firstShelfKey) {
            delay(90)
            runCatching { fallbackContentFocus.requestFocus() }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
        ) {
            // Layer 1: Full-bleed crossfading cinema backdrop cleanly blending into solid ObsidianBg
            if (spotlight != null) {
                Crossfade(
                    targetState = spotlight.backdropUrl.ifBlank { spotlight.posterUrl },
                    animationSpec = tween(360),
                    label = "tvHomeSpotlightBackdrop",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                ) { artworkUrl ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        CinemaArtwork(
                            url = artworkUrl,
                            contentDescription = spotlight.name,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Left-to-right cinema scrim so metadata pops sharply while artwork breathes on right
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colorStops = arrayOf(
                                            0.0f to ObsidianBg.copy(alpha = 0.96f),
                                            0.42f to ObsidianBg.copy(alpha = 0.78f),
                                            0.72f to ObsidianBg.copy(alpha = 0.28f),
                                            1.0f to Color.Transparent
                                        )
                                    )
                                )
                        )
                        // Bottom-to-top scrim ending solidly before lower shelf rows
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to ObsidianBg.copy(alpha = 0.25f),
                                            0.45f to Color.Transparent,
                                            0.78f to ObsidianBg.copy(alpha = 0.88f),
                                            1.0f to ObsidianBg
                                        )
                                    )
                                )
                        )
                    }
                }
            }

            // Layer 2: Compact Spotlight Stage + Clipped Scrollable Horizontal Media Shelves
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Spotlight Details Stage (sized so full poster shelves + metadata fit cleanly on 1080p TVs)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(198.dp)
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.Transparent,
                                    0.80f to Color.Transparent,
                                    1.0f to ObsidianBg.copy(alpha = 0.85f)
                                )
                            )
                        )
                        .padding(start = horizontalPad, end = 44.dp, top = 28.dp, bottom = 6.dp),
                    contentAlignment = Alignment.BottomStart
                ) {
                    if (spotlight != null) {
                        Column(modifier = Modifier.fillMaxWidth(0.58f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val eyebrow = focusedShelfLabel ?: when {
                                    resumeItems.any { it.id == spotlight.id } -> "CONTINUE WATCHING"
                                    nextUpItems.any { it.id == spotlight.id } -> "NEXT UP"
                                    spotlight.type == "Series" -> "SERIES"
                                    else -> "FEATURED"
                                }
                                Surface(
                                    color = ExpressiveIndigoContainer,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, ExpressiveIndigo.copy(alpha = 0.55f))
                                ) {
                                    Text(
                                        text = eyebrow,
                                        color = ElectricCyan,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.7.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                listOfNotNull(
                                    spotlight.resolutionLabel,
                                    spotlight.hdrLabel,
                                    spotlight.audioLabel,
                                    spotlight.origin.label
                                ).take(3).forEach { badge ->
                                    Surface(
                                        color = CarbonSurface.copy(alpha = 0.82f),
                                        shape = RoundedCornerShape(7.dp),
                                        border = BorderStroke(1.dp, HairlineBorder)
                                    ) {
                                        Text(
                                            text = badge,
                                            color = TextPrimary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(6.dp))

                            Text(
                                text = spotlight.seriesName?.takeIf { spotlight.type == "Episode" } ?: spotlight.name,
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            val metaLine = listOfNotNull(
                                if (spotlight.type == "Episode" && spotlight.seasonNumber != null && spotlight.episodeNumber != null) {
                                    "S${spotlight.seasonNumber} E${spotlight.episodeNumber} · ${spotlight.name}"
                                } else null,
                                spotlight.productionYear?.toString(),
                                spotlight.officialRating,
                                spotlight.communityRating?.let { "${String.format("%.1f", it)} / 10" },
                                spotlight.genres.take(3).joinToString(", ").ifBlank { null }
                            ).joinToString(" · ")

                            if (metaLine.isNotBlank()) {
                                Text(
                                    text = metaLine,
                                    color = ElectricCyan.copy(alpha = 0.9f),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 3.dp)
                                )
                            }

                            if (!spotlight.overview.isNullOrBlank()) {
                                Text(
                                    text = spotlight.overview,
                                    color = TextPrimary.copy(alpha = 0.82f),
                                    fontSize = 12.5.sp,
                                    lineHeight = 16.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Bottom Scrollable Shelves (clipped with soft top-edge fade so scrolled upper captions never bleed into hero)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clipToBounds()
                ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 6.dp, bottom = 36.dp)
                    ) {
                    if (hasBothSources) {
                        item {
                            SourceFilterBar(
                                sourceFilter = sourceFilter,
                                onSourceFilterChange = onSourceFilterChange,
                                horizontalPad = horizontalPad,
                                railFocusRequester = railFocusRequester
                            )
                        }
                    }

                    if (isOfflineNetwork || !loadError.isNullOrBlank()) {
                        item {
                            OfflineStatusBanner(
                                title = if (isOfflineNetwork) "Offline Mode" else "Showing cached library",
                                message = if (isOfflineNetwork) {
                                    if (downloadBadgeCount > 0) {
                                        "No network connection · $downloadBadgeCount offline download(s) ready"
                                    } else {
                                        "No network connection detected — check Wi-Fi or LAN"
                                    }
                                } else {
                                    loadError.orEmpty()
                                },
                                downloadBadgeCount = downloadBadgeCount,
                                onRetry = onRefresh,
                                onOpenDownloads = onOpenDownloads,
                                horizontalPad = horizontalPad
                            )
                        }
                    }

                    if (scrapeProgress.isRunning) {
                        item {
                            HomeScrapeBanner(scrapeProgress, horizontalPad)
                        }
                    }

                    if (resumeItems.isNotEmpty()) {
                        item {
                            SectionTitle("Continue Watching", topPad = if (hasBothSources) 10.dp else 4.dp)
                            LandscapeRow(
                                items = resumeItems,
                                onClick = onPlay,
                                onQuickActions = { continueWatchingActionItem = it },
                                onFocusedItem = {
                                    focusedItem = it
                                    focusedShelfLabel = "CONTINUE WATCHING"
                                },
                                firstItemFocusRequester = if (firstShelfKey == "resume") fallbackContentFocus else null,
                                leftRailFocusRequester = railFocusRequester
                            )
                        }
                    }

                    if (nextUpItems.isNotEmpty()) {
                        item {
                            SectionTitle("Next Up", topPad = if (firstShelfKey == "nextup") 4.dp else 14.dp)
                            LandscapeRow(
                                items = nextUpItems,
                                onClick = onPlay,
                                onFocusedItem = {
                                    focusedItem = it
                                    focusedShelfLabel = "NEXT UP"
                                },
                                firstItemFocusRequester = if (firstShelfKey == "nextup") fallbackContentFocus else null,
                                leftRailFocusRequester = railFocusRequester
                            )
                        }
                    }

                    if (recentlyAdded.isNotEmpty()) {
                        item {
                            SectionTitle("Recently Added", topPad = if (firstShelfKey == "recent") 4.dp else 14.dp)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                itemsIndexed(recentlyAdded, key = { _, it -> "recent-${it.id}" }) { idx, item ->
                                    ModernPosterCard(
                                        item = item,
                                        modifier = Modifier
                                            .width(posterWidth)
                                            .then(
                                                if (idx == 0 && firstShelfKey == "recent") {
                                                    Modifier.focusRequester(fallbackContentFocus)
                                                } else Modifier
                                            )
                                            .then(
                                                if (idx == 0 && railFocusRequester != null) {
                                                    Modifier.focusProperties { left = railFocusRequester }
                                                } else Modifier
                                            ),
                                        onFocused = {
                                            focusedItem = item
                                            focusedShelfLabel = "RECENTLY ADDED"
                                        },
                                        onLongClick = { continueWatchingActionItem = item },
                                        onClick = { onSelect(item) }
                                    )
                                }
                            }
                        }
                    }

                    if (collections.isNotEmpty()) {
                        item {
                            SectionTitle("Collections & Box Sets", topPad = if (firstShelfKey == "collections") 4.dp else 14.dp)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                itemsIndexed(collections, key = { _, it -> "col-${it.id}" }) { idx, col ->
                                    CollectionShelfCard(
                                        collection = col,
                                        modifier = Modifier
                                            .width(248.dp)
                                            .then(
                                                if (idx == 0 && firstShelfKey == "collections") {
                                                    Modifier.focusRequester(fallbackContentFocus)
                                                } else Modifier
                                            )
                                            .then(
                                                if (idx == 0 && railFocusRequester != null) {
                                                    Modifier.focusProperties { left = railFocusRequester }
                                                } else Modifier
                                            ),
                                        onFocused = {
                                            focusedItem = col
                                            focusedShelfLabel = "COLLECTION"
                                        },
                                        onClick = { onSelectCollection(col) }
                                    )
                                }
                            }
                        }
                    }

                    if (movies.isNotEmpty()) {
                        item {
                            SectionTitle("Movies", topPad = if (firstShelfKey == "movies") 4.dp else 14.dp)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                itemsIndexed(movies, key = { _, it -> "mov-${it.id}" }) { idx, item ->
                                    ModernPosterCard(
                                        item = item,
                                        modifier = Modifier
                                            .width(posterWidth)
                                            .then(
                                                if (idx == 0 && firstShelfKey == "movies") {
                                                    Modifier.focusRequester(fallbackContentFocus)
                                                } else Modifier
                                            )
                                            .then(
                                                if (idx == 0 && railFocusRequester != null) {
                                                    Modifier.focusProperties { left = railFocusRequester }
                                                } else Modifier
                                            ),
                                        onFocused = {
                                            focusedItem = item
                                            focusedShelfLabel = "MOVIES"
                                        },
                                        onLongClick = { continueWatchingActionItem = item },
                                        onClick = { onSelect(item) }
                                    )
                                }
                            }
                        }
                    }

                    if (series.isNotEmpty()) {
                        item {
                            SectionTitle("Series", topPad = if (firstShelfKey == "series") 4.dp else 14.dp)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                itemsIndexed(series, key = { _, it -> "ser-${it.id}" }) { idx, item ->
                                    ModernPosterCard(
                                        item = item,
                                        modifier = Modifier
                                            .width(posterWidth)
                                            .then(
                                                if (idx == 0 && firstShelfKey == "series") {
                                                    Modifier.focusRequester(fallbackContentFocus)
                                                } else Modifier
                                            )
                                            .then(
                                                if (idx == 0 && railFocusRequester != null) {
                                                    Modifier.focusProperties { left = railFocusRequester }
                                                } else Modifier
                                            ),
                                        onFocused = {
                                            focusedItem = item
                                            focusedShelfLabel = "SERIES"
                                        },
                                        onLongClick = { continueWatchingActionItem = item },
                                        onClick = { onSelect(item) }
                                    )
                                }
                            }
                        }
                    }

                    if (favorites.isNotEmpty() && hasSmb) {
                        item {
                            SectionTitle("My List", topPad = if (firstShelfKey == "favorites") 4.dp else 14.dp)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                itemsIndexed(favorites, key = { _, it -> "fav-${it.id}" }) { idx, item ->
                                    ModernPosterCard(
                                        item = item,
                                        modifier = Modifier
                                            .width(posterWidth)
                                            .then(
                                                if (idx == 0 && firstShelfKey == "favorites") {
                                                    Modifier.focusRequester(fallbackContentFocus)
                                                } else Modifier
                                            )
                                            .then(
                                                if (idx == 0 && railFocusRequester != null) {
                                                    Modifier.focusProperties { left = railFocusRequester }
                                                } else Modifier
                                            ),
                                        onFocused = {
                                            focusedItem = item
                                            focusedShelfLabel = "MY LIST"
                                        },
                                        onLongClick = { continueWatchingActionItem = item },
                                        onClick = { onSelect(item) }
                                    )
                                }
                            }
                        }
                    }

                    if (firstShelfKey == null) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = horizontalPad, vertical = 40.dp)
                                    .focusRequester(fallbackContentFocus)
                                    .focusProperties {
                                        if (railFocusRequester != null) left = railFocusRequester
                                    }
                                    .focusable(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Your cinema library is ready. Add or scan a media folder to begin.",
                                    color = TextSecondary,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(ObsidianBg, ObsidianBg.copy(alpha = 0.6f), Color.Transparent)
                                )
                            )
                    )
                }
            }
        }
        return
    }

    // Mobile & Tablet Touch Home Layout
    val listState = rememberLazyListState()
    val isHeaderSolid by remember(featured.size) {
        derivedStateOf {
            featured.isEmpty() ||
                listState.firstVisibleItemIndex > 0 ||
                listState.firstVisibleItemScrollOffset > 140
        }
    }
    val headerBg by animateColorAsState(
        targetValue = if (isHeaderSolid) ObsidianBg.copy(alpha = 0.94f) else Color.Transparent,
        animationSpec = tween(180),
        label = "homeHeaderBg"
    )

    val pullState = rememberPullToRefreshState()

    Box(modifier = Modifier.fillMaxSize()) {
        // Strictly mobile/tablet (!isTv) pull-to-refresh container
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            state = pullState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = isRefreshing,
                    containerColor = CarbonElevated,
                    color = ElectricCyan,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 56.dp)
                )
            },
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 112.dp)
            ) {
                if (featured.isNotEmpty()) {
                    item {
                        HeroCarousel(
                            items = featured,
                            onSelect = onSelect,
                            onPlay = onPlay
                        )
                    }
                } else {
                    item { Spacer(Modifier.statusBarsPadding().height(72.dp)) }
                }

                if (isOfflineNetwork || !loadError.isNullOrBlank()) {
                    item {
                        OfflineStatusBanner(
                            title = if (isOfflineNetwork) "Offline Mode" else "Showing cached library",
                            message = if (isOfflineNetwork) {
                                if (downloadBadgeCount > 0) {
                                    "No network connection · $downloadBadgeCount offline download(s) ready"
                                } else {
                                    "No network connection detected — tap Retry when back online"
                                }
                            } else {
                                loadError.orEmpty()
                            },
                            downloadBadgeCount = downloadBadgeCount,
                            onRetry = onRefresh,
                            onOpenDownloads = onOpenDownloads,
                            horizontalPad = horizontalPad
                        )
                    }
                }

                if (hasBothSources) {
                    item {
                        SourceFilterBar(
                            sourceFilter = sourceFilter,
                            onSourceFilterChange = onSourceFilterChange,
                            horizontalPad = horizontalPad,
                            railFocusRequester = null
                        )
                    }
                }

                if (scrapeProgress.isRunning) {
                    item { HomeScrapeBanner(scrapeProgress, horizontalPad) }
                }

            if (resumeItems.isNotEmpty()) {
                item {
                    SectionTitle("Continue Watching")
                    LandscapeRow(
                        items = resumeItems,
                        onClick = onPlay,
                        onQuickActions = { continueWatchingActionItem = it }
                    )
                }
            }

            if (nextUpItems.isNotEmpty()) {
                item {
                    SectionTitle("Next Up")
                    LandscapeRow(items = nextUpItems, onClick = onPlay)
                }
            }

            if (recentlyAdded.isNotEmpty()) {
                item {
                    SectionTitle("Recently Added")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontalPad),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        itemsIndexed(recentlyAdded, key = { _, it -> "recent-${it.id}" }) { _, item ->
                            ModernPosterCard(
                                item = item,
                                modifier = Modifier.width(posterWidth),
                                onLongClick = { continueWatchingActionItem = item },
                                onClick = { onSelect(item) }
                            )
                        }
                    }
                }
            }

            if (collections.isNotEmpty()) {
                item {
                    SectionTitle("Collections & Box Sets")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontalPad),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        itemsIndexed(collections, key = { _, it -> "col-${it.id}" }) { _, col ->
                            CollectionShelfCard(
                                collection = col,
                                modifier = Modifier.width(236.dp),
                                onClick = { onSelectCollection(col) }
                            )
                        }
                    }
                }
            }

            if (movies.isNotEmpty()) {
                item {
                    SectionTitle("Movies")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontalPad),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        itemsIndexed(movies, key = { _, it -> it.id }) { _, item ->
                            ModernPosterCard(
                                item = item,
                                modifier = Modifier.width(posterWidth),
                                onLongClick = { continueWatchingActionItem = item },
                                onClick = { onSelect(item) }
                            )
                        }
                    }
                }
            }

            if (series.isNotEmpty()) {
                item {
                    SectionTitle("Series")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontalPad),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        itemsIndexed(series, key = { _, it -> it.id }) { _, item ->
                            ModernPosterCard(
                                item = item,
                                modifier = Modifier.width(posterWidth),
                                onLongClick = { continueWatchingActionItem = item },
                                onClick = { onSelect(item) }
                            )
                        }
                    }
                }
            }

            if (favorites.isNotEmpty() && hasSmb) {
                item {
                    SectionTitle("My List")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontalPad),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        itemsIndexed(favorites, key = { _, it -> "fav-${it.id}" }) { _, item ->
                            ModernPosterCard(
                                item = item,
                                modifier = Modifier.width(posterWidth),
                                onLongClick = { continueWatchingActionItem = item },
                                onClick = { onSelect(item) }
                            )
                        }
                    }
                }
            }
        }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(headerBg)
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "NotJustFin",
                    color = TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CastHeaderIconButton(
                        castState = castState,
                        onClick = onOpenCastPicker
                    )
                    Box {
                        GlassIconButton(
                            icon = Icons.Default.Download,
                            contentDescription = "Offline downloads",
                            tint = if (downloadBadgeCount > 0) ElectricCyan else TextPrimary,
                            onClick = onOpenDownloads
                        )
                        if (downloadBadgeCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(ElectricCyan),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = downloadBadgeCount.coerceAtMost(9).toString(),
                                    color = ObsidianBg,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                    GlassIconButton(
                        icon = Icons.Default.Refresh,
                        contentDescription = "Refresh",
                        onClick = onRefresh
                    )
                    GlassIconButton(
                        icon = Icons.Default.AccountCircle,
                        contentDescription = "Sources and account",
                        tint = ElectricCyan,
                        onClick = onOpenAccount
                    )
                }
            }
            if (isHeaderSolid) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(HairlineBorder)
                )
            }
        }
    }
}

@Composable
private fun SourceFilterBar(
    sourceFilter: SourceFilter,
    onSourceFilterChange: (SourceFilter) -> Unit,
    horizontalPad: androidx.compose.ui.unit.Dp,
    railFocusRequester: FocusRequester?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad, vertical = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(CarbonSurface)
            .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        SourceFilter.entries.forEachIndexed { idx, sf ->
            val active = sourceFilter == sf
            val shape = RoundedCornerShape(10.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (idx == 0 && railFocusRequester != null) {
                            Modifier.focusProperties { left = railFocusRequester }
                        } else Modifier
                    )
                    .bouncyClickable(
                        scaleDown = 0.96f,
                        focusShape = shape,
                        focusScale = 1.02f
                    ) { onSourceFilterChange(sf) }
                    .clip(shape)
                    .background(if (active) ExpressiveIndigoContainer else Color.Transparent)
                    .border(
                        width = if (active) 1.dp else 0.dp,
                        color = if (active) ElectricCyan.copy(alpha = 0.65f) else Color.Transparent,
                        shape = shape
                    )
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = sf.label,
                    color = if (active) ElectricCyan else TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun HomeScrapeBanner(
    scrapeProgress: SmbScrapeProgress,
    horizontalPad: androidx.compose.ui.unit.Dp
) {
    Surface(
        color = ExpressiveIndigoContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad, vertical = 6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            CircularProgressIndicator(color = ElectricCyan, strokeWidth = 2.dp, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Scraping SMB ${scrapeProgress.scannedCount}/${scrapeProgress.totalCount} · ${scrapeProgress.currentLabel}",
                color = TextPrimary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun HeroCarousel(
    items: List<UnifiedMediaItem>,
    onSelect: (UnifiedMediaItem) -> Unit,
    onPlay: (UnifiedMediaItem) -> Unit
) {
    val pagerState = rememberPagerState(pageCount = { items.size })

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(470.dp)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = items[page]
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { onSelect(item) }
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
                                    0.0f to ObsidianBg.copy(alpha = 0.58f),
                                    0.28f to Color.Transparent,
                                    0.64f to ObsidianBg.copy(alpha = 0.76f),
                                    1.0f to ObsidianBg
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 20.dp, end = 20.dp, bottom = 32.dp)
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.headlineLarge,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = listOfNotNull(
                        item.productionYear?.toString(),
                        item.officialRating,
                        item.resolutionLabel,
                        item.origin.label,
                        item.genres.take(2).joinToString(", ").ifBlank { null }
                    ).joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            color = TextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ExpressiveFocusButton(
                            text = "Play",
                            icon = Icons.Default.PlayArrow,
                            primary = true,
                            onClick = { onPlay(item) }
                        )
                        ExpressiveFocusButton(
                            text = "Details",
                            icon = Icons.Default.Info,
                            primary = false,
                            onClick = { onSelect(item) }
                        )
                    }
                }
            }
        }

        if (items.size > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                repeat(items.size) { idx ->
                    val active = pagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .height(4.dp)
                            .width(if (active) 22.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (active) ElectricCyan else Color.White.copy(alpha = 0.28f))
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrowseScreen(
    tab: NavTab,
    libraryItems: List<UnifiedMediaItem>,
    searchQuery: String,
    downloadBadgeCount: Int,
    downloadedIds: Set<String> = emptySet(),
    isRefreshing: Boolean = false,
    isOfflineNetwork: Boolean = false,
    loadError: String? = null,
    onRefresh: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onSelect: (UnifiedMediaItem) -> Unit,
    onQuickPlay: ((UnifiedMediaItem) -> Unit)? = null,
    onQuickToggleWatched: ((UnifiedMediaItem) -> Unit)? = null,
    onOpenDownloads: () -> Unit,
    onOpenAccount: () -> Unit,
    castState: CastUiState = CastUiState(),
    onOpenCastPicker: () -> Unit = {},
    railFocusRequester: FocusRequester? = null,
    contentFocusRequester: FocusRequester? = null
) {
    val isTv = LocalIsTv.current
    val horizontalPad = if (isTv) 40.dp else 20.dp
    var selectedGenre by remember(tab) { mutableStateOf("All") }
    var sortOption by remember(tab) { mutableStateOf(LibrarySortOption.NEWEST) }
    var sortMenuExpanded by remember(tab) { mutableStateOf(false) }
    var genreMenuExpanded by remember(tab) { mutableStateOf(false) }
    var quickFilter by remember(tab) { mutableStateOf(LibraryQuickFilter.ALL) }
    var useTwoColumnGrid by remember(tab) { mutableStateOf(false) }
    var quickMenuItem by remember(tab) { mutableStateOf<UnifiedMediaItem?>(null) }

    val baseItems = remember(tab, libraryItems) {
        when (tab) {
            NavTab.Movies -> libraryItems.filter { it.type == "Movie" }
            NavTab.Series -> libraryItems.filter { it.type == "Series" }
            NavTab.MyList -> libraryItems.filter { it.isFavorite }
            else -> libraryItems
        }
    }

    val genres = remember(baseItems) {
        listOf("All") + baseItems.flatMap { it.genres }.distinct().sorted().take(18)
    }

    val filtered = remember(baseItems, selectedGenre, searchQuery, sortOption, quickFilter, downloadedIds, tab) {
        val matched = baseItems.filter { item ->
            val genreOk = selectedGenre == "All" || item.genres.contains(selectedGenre)
            val queryOk = searchQuery.isBlank() ||
                item.name.contains(searchQuery, ignoreCase = true) ||
                item.genres.any { it.contains(searchQuery, ignoreCase = true) }
            val quickOk = LibraryFilterEngine.matchesQuickFilter(item, quickFilter, downloadedIds)
            genreOk && queryOk && quickOk
        }
        if (tab == NavTab.Movies || tab == NavTab.Series) {
            when (sortOption) {
                LibrarySortOption.NEWEST -> matched.sortedByDescending { it.dateAddedMs }
                LibrarySortOption.TITLE_AZ -> matched.sortedBy { it.name.lowercase() }
                LibrarySortOption.YEAR_DESC -> matched.sortedByDescending { it.productionYear ?: 0 }
                LibrarySortOption.RATING_DESC -> matched.sortedByDescending { it.communityRating ?: 0f }
            }
        } else {
            matched
        }
    }

    val hasActiveFilter = selectedGenre != "All" || quickFilter != LibraryQuickFilter.ALL || searchQuery.isNotBlank()
    val hasSortRow = tab == NavTab.Movies || tab == NavTab.Series
    val hasGenreFilter = genres.size > 2
    val hasGenreRow = !hasSortRow && hasGenreFilter
    val hasSearchField = tab == NavTab.Search

    val entryFocus = contentFocusRequester ?: remember { FocusRequester() }
    val searchFieldFocus = if (hasSearchField) entryFocus else remember { FocusRequester() }
    val firstGridFocus = if (!hasSearchField && filtered.isNotEmpty()) entryFocus else remember { FocusRequester() }
    val firstSortFocus = if (!hasSearchField && filtered.isEmpty() && hasSortRow) entryFocus else remember { FocusRequester() }
    val emptyFallbackFocus = if (!hasSearchField && !hasSortRow && filtered.isEmpty()) entryFocus else remember { FocusRequester() }
    val firstQuickFilterFocus = remember { FocusRequester() }
    val firstGenreFocus = remember { FocusRequester() }

    LaunchedEffect(isTv, tab) {
        if (isTv) {
            delay(90)
            runCatching { entryFocus.requestFocus() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = horizontalPad,
                    end = horizontalPad,
                    top = if (isTv) 28.dp else 10.dp,
                    bottom = if (isTv) 12.dp else 10.dp
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                if (baseItems.isNotEmpty()) {
                    val countText = if (hasActiveFilter) "${filtered.size} / ${baseItems.size}" else "${filtered.size}"
                    Surface(
                        color = if (hasActiveFilter) ExpressiveIndigoContainer else CarbonSurface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (hasActiveFilter) ElectricCyan.copy(alpha = 0.45f) else HairlineBorder.copy(alpha = 0.6f)
                        )
                    ) {
                        Text(
                            text = countText,
                            color = if (hasActiveFilter) ElectricCyan else TextSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            if (!isTv) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasSortRow) {
                        GlassIconButton(
                            icon = Icons.Default.GridView,
                            contentDescription = if (useTwoColumnGrid) "Switch to 3 columns" else "Switch to 2 columns",
                            tint = if (useTwoColumnGrid) ElectricCyan else TextPrimary,
                            onClick = { useTwoColumnGrid = !useTwoColumnGrid }
                        )
                    }
                    CastHeaderIconButton(
                        castState = castState,
                        onClick = onOpenCastPicker
                    )
                    GlassIconButton(
                        icon = Icons.Default.Download,
                        contentDescription = "Offline downloads",
                        tint = if (downloadBadgeCount > 0) ElectricCyan else TextPrimary,
                        onClick = onOpenDownloads
                    )
                    GlassIconButton(
                        icon = Icons.Default.AccountCircle,
                        contentDescription = "Sources and account",
                        tint = ElectricCyan,
                        onClick = onOpenAccount
                    )
                }
            }
        }

        if (hasSearchField) {
            val focusManager = LocalFocusManager.current
            val keyboardController = LocalSoftwareKeyboardController.current
            var searchFocused by remember { mutableStateOf(false) }

            TextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Search movies, series, genres...", color = TextMuted) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = ElectricCyan) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear", tint = TextSecondary)
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Search,
                    autoCorrectEnabled = false
                ),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        keyboardController?.hide()
                        if (filtered.isNotEmpty()) runCatching { firstGridFocus.requestFocus() }
                        else focusManager.moveFocus(FocusDirection.Down)
                    },
                    onDone = {
                        keyboardController?.hide()
                        if (filtered.isNotEmpty()) runCatching { firstGridFocus.requestFocus() }
                        else focusManager.moveFocus(FocusDirection.Down)
                    }
                ),
                shape = RoundedCornerShape(16.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = CarbonElevated,
                    unfocusedContainerColor = CarbonSurface,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = ElectricCyan
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad)
                    .focusRequester(searchFieldFocus)
                    .focusProperties {
                        if (railFocusRequester != null) left = railFocusRequester
                        if (hasGenreRow) down = firstGenreFocus
                        else if (filtered.isNotEmpty()) down = firstGridFocus
                    }
                    .onFocusChanged { searchFocused = it.isFocused }
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (keyEvent.key) {
                            Key.Enter, Key.NumPadEnter, Key.DirectionDown -> {
                                keyboardController?.hide()
                                val target = if (hasGenreRow) firstGenreFocus else if (filtered.isNotEmpty()) firstGridFocus else null
                                if (target != null) runCatching { target.requestFocus() }
                                else focusManager.moveFocus(FocusDirection.Down)
                                true
                            }
                            else -> false
                        }
                    }
                    .border(
                        width = when {
                            searchFocused && isTv -> 3.dp
                            searchFocused -> 2.dp
                            else -> 1.dp
                        },
                        color = when {
                            searchFocused && isTv -> FocusHaloWhite
                            searchFocused -> ElectricCyan
                            else -> HairlineBorder
                        },
                        shape = RoundedCornerShape(16.dp)
                    )
            )
            Spacer(Modifier.height(12.dp))
        }

        if (hasSortRow) {
            val isDefaultSort = sortOption == LibrarySortOption.NEWEST
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = horizontalPad, end = horizontalPad, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box {
                    val sortShape = RoundedCornerShape(12.dp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .focusRequester(firstSortFocus)
                            .focusProperties {
                                if (railFocusRequester != null) left = railFocusRequester
                                right = firstQuickFilterFocus
                                if (filtered.isNotEmpty()) down = firstGridFocus
                            }
                            .bouncyClickable(
                                scaleDown = 0.95f,
                                focusShape = sortShape,
                                focusScale = 1.04f
                            ) { sortMenuExpanded = true }
                            .clip(sortShape)
                            .background(if (!isDefaultSort) ExpressiveIndigoContainer else CarbonSurface)
                            .border(
                                width = if (!isDefaultSort) 1.5.dp else 1.dp,
                                color = if (!isDefaultSort) ElectricCyan.copy(alpha = 0.72f) else HairlineBorder.copy(alpha = 0.65f),
                                shape = sortShape
                            )
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapVert,
                            contentDescription = "Sort order",
                            tint = if (!isDefaultSort) ElectricCyan else TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = sortOption.label,
                            color = if (!isDefaultSort) ElectricCyan else TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = if (!isDefaultSort) FontWeight.Bold else FontWeight.Medium
                        )
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = null,
                            tint = if (!isDefaultSort) ElectricCyan else TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                        containerColor = CarbonElevated
                    ) {
                        LibrarySortOption.entries.forEach { opt ->
                            val selected = sortOption == opt
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = opt.label,
                                        color = if (selected) ElectricCyan else TextPrimary,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                trailingIcon = if (selected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = ElectricCyan,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                onClick = {
                                    sortOption = opt
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(18.dp)
                        .background(HairlineBorder.copy(alpha = 0.7f))
                )

                val quickOptions = if (isTv) {
                    listOf(LibraryQuickFilter.UHD_HDR, LibraryQuickFilter.UNWATCHED)
                } else {
                    LibraryQuickFilter.entries.filter { it != LibraryQuickFilter.ALL }
                }

                Box(modifier = Modifier.weight(1f)) {
                    LazyRow(
                        contentPadding = PaddingValues(end = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(quickOptions) { idx, qf ->
                            val active = quickFilter == qf
                            val chipShape = RoundedCornerShape(12.dp)
                            Box(
                                modifier = Modifier
                                    .then(if (idx == 0) Modifier.focusRequester(firstQuickFilterFocus) else Modifier)
                                    .focusProperties {
                                        if (idx == 0) left = firstSortFocus
                                        if (filtered.isNotEmpty()) down = firstGridFocus
                                    }
                                    .bouncyClickable(
                                        scaleDown = 0.95f,
                                        focusShape = chipShape,
                                        focusScale = 1.04f
                                    ) {
                                        // Tap active chip again to clear back to ALL
                                        quickFilter = if (active) LibraryQuickFilter.ALL else qf
                                    }
                                    .clip(chipShape)
                                    .background(if (active) ExpressiveIndigoContainer else CarbonSurface)
                                    .border(
                                        width = if (active) 1.5.dp else 1.dp,
                                        color = if (active) ElectricCyan.copy(alpha = 0.75f) else HairlineBorder.copy(alpha = 0.65f),
                                        shape = chipShape
                                    )
                                    .padding(horizontal = 11.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = qf.label,
                                    color = if (active) ElectricCyan else TextSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }

                        if (hasGenreFilter) {
                            item {
                                val genreActive = selectedGenre != "All"
                                val chipShape = RoundedCornerShape(12.dp)
                                Box {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier
                                            .bouncyClickable(
                                                scaleDown = 0.95f,
                                                focusShape = chipShape,
                                                focusScale = 1.04f
                                            ) { genreMenuExpanded = true }
                                            .clip(chipShape)
                                            .background(if (genreActive) ExpressiveIndigoContainer else CarbonSurface)
                                            .border(
                                                width = if (genreActive) 1.5.dp else 1.dp,
                                                color = if (genreActive) ElectricCyan.copy(alpha = 0.75f) else HairlineBorder.copy(alpha = 0.65f),
                                                shape = chipShape
                                            )
                                            .padding(start = 11.dp, end = 6.dp, top = 7.dp, bottom = 7.dp)
                                    ) {
                                        Text(
                                            text = if (genreActive) selectedGenre else "Genres",
                                            color = if (genreActive) ElectricCyan else TextSecondary,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (genreActive) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                        Icon(
                                            imageVector = Icons.Default.ArrowDropDown,
                                            contentDescription = "Choose genre",
                                            tint = if (genreActive) ElectricCyan else TextSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = genreMenuExpanded,
                                        onDismissRequest = { genreMenuExpanded = false },
                                        containerColor = CarbonElevated
                                    ) {
                                        genres.forEach { genre ->
                                            val selected = selectedGenre == genre
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = if (genre == "All") "All Genres" else genre,
                                                        color = if (selected) ElectricCyan else TextPrimary,
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                    )
                                                },
                                                trailingIcon = if (selected) {
                                                    {
                                                        Icon(
                                                            imageVector = Icons.Default.Check,
                                                            contentDescription = null,
                                                            tint = ElectricCyan,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                } else null,
                                                onClick = {
                                                    selectedGenre = genre
                                                    genreMenuExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    // Soft right-edge fade so horizontally scrolling chips never look abruptly chopped
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(24.dp)
                            .height(34.dp)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, ObsidianBg)
                                )
                            )
                    )
                }
            }
        }

        if (hasGenreRow) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                itemsIndexed(genres) { idx, genre ->
                    val active = selectedGenre == genre
                    val chipShape = RoundedCornerShape(12.dp)
                    Box(
                        modifier = Modifier
                            .then(if (idx == 0) Modifier.focusRequester(firstGenreFocus) else Modifier)
                            .focusProperties {
                                if (idx == 0 && railFocusRequester != null) left = railFocusRequester
                                if (hasSortRow) up = firstSortFocus
                                else if (hasSearchField) up = searchFieldFocus
                                if (filtered.isNotEmpty()) down = firstGridFocus
                            }
                            .bouncyClickable(
                                scaleDown = 0.95f,
                                focusShape = chipShape,
                                focusScale = 1.05f
                            ) { selectedGenre = genre }
                            .clip(chipShape)
                            .background(if (active) ExpressiveIndigoContainer else CarbonSurface)
                            .border(
                                width = if (active) 1.5.dp else 1.dp,
                                color = if (active) ElectricCyan.copy(alpha = 0.7f) else HairlineBorder,
                                shape = chipShape
                            )
                            .padding(horizontal = 13.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = genre,
                            color = if (active) ElectricCyan else TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        if (isOfflineNetwork || !loadError.isNullOrBlank()) {
            OfflineStatusBanner(
                title = if (isOfflineNetwork) "Offline Mode" else "Showing cached library",
                message = if (isOfflineNetwork) {
                    "No network connection — open Downloads for offline playback"
                } else {
                    loadError.orEmpty()
                },
                downloadBadgeCount = downloadBadgeCount,
                onRetry = onRefresh,
                onOpenDownloads = onOpenDownloads,
                horizontalPad = horizontalPad
            )
        }

        val browseBody: @Composable () -> Unit = {
            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 100.dp)
                        .focusRequester(emptyFallbackFocus)
                        .focusProperties {
                            if (railFocusRequester != null) left = railFocusRequester
                            if (hasGenreRow) up = firstGenreFocus
                            else if (hasSortRow) up = firstSortFocus
                            else if (hasSearchField) up = searchFieldFocus
                        }
                        .focusable(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (tab == NavTab.MyList) "No favorites saved yet." else "No matching titles.",
                        color = TextSecondary,
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = if (!isTv && useTwoColumnGrid) {
                        GridCells.Fixed(2)
                    } else {
                        GridCells.Adaptive(minSize = if (isTv) 136.dp else 112.dp)
                    },
                    contentPadding = PaddingValues(
                        start = horizontalPad,
                        end = horizontalPad,
                        top = 6.dp,
                        bottom = if (isTv) 34.dp else 112.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(if (isTv) 18.dp else if (useTwoColumnGrid) 14.dp else 12.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isTv) 20.dp else 18.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(filtered, key = { _, it -> it.id }) { idx, item ->
                        ModernPosterCard(
                            item = item,
                            modifier = Modifier
                                .then(if (idx == 0) Modifier.focusRequester(firstGridFocus) else Modifier)
                                .then(
                                    if (idx == 0 || (isTv && idx < 5)) {
                                        Modifier.focusProperties {
                                            if (idx == 0 && railFocusRequester != null) {
                                                left = railFocusRequester
                                            }
                                            if (isTv && idx < 5) {
                                                up = when {
                                                    hasGenreRow -> firstGenreFocus
                                                    hasSortRow -> firstSortFocus
                                                    hasSearchField -> searchFieldFocus
                                                    else -> FocusRequester.Default
                                                }
                                            }
                                        }
                                    } else Modifier
                                ),
                            onLongClick = { quickMenuItem = item },
                            onClick = { onSelect(item) }
                        )
                    }
                }
            }
        }

        if (!isTv) {
            val browsePullState = rememberPullToRefreshState()
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                state = browsePullState,
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = browsePullState,
                        isRefreshing = isRefreshing,
                        containerColor = CarbonElevated,
                        color = ElectricCyan,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                browseBody()
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                browseBody()
            }
        }
    }

    quickMenuItem?.let { menuItem ->
        AlertDialog(
            onDismissRequest = { quickMenuItem = null },
            containerColor = CarbonSurface,
            title = {
                Text(
                    text = menuItem.name,
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onQuickPlay != null) {
                        ContinueWatchingActionRow(
                            label = if (menuItem.playedPercentage > 0.0) "Resume" else "Play",
                            accent = ElectricCyan,
                            onClick = {
                                quickMenuItem = null
                                onQuickPlay(menuItem)
                            }
                        )
                    }
                    if (onQuickToggleWatched != null) {
                        ContinueWatchingActionRow(
                            label = if (menuItem.isPlayed) "Mark as Unwatched" else "Mark as Watched",
                            accent = TextPrimary,
                            onClick = {
                                quickMenuItem = null
                                onQuickToggleWatched(menuItem)
                            }
                        )
                    }
                    ContinueWatchingActionRow(
                        label = "Open Details & Options",
                        accent = TextPrimary,
                        onClick = {
                            quickMenuItem = null
                            onSelect(menuItem)
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { quickMenuItem = null }) {
                    Text("Close", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
internal fun LandscapeRow(
    items: List<UnifiedMediaItem>,
    onClick: (UnifiedMediaItem) -> Unit,
    onQuickActions: ((UnifiedMediaItem) -> Unit)? = null,
    onFocusedItem: ((UnifiedMediaItem) -> Unit)? = null,
    firstItemFocusRequester: FocusRequester? = null,
    leftRailFocusRequester: FocusRequester? = null
) {
    val isTv = LocalIsTv.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = if (isTv) 40.dp else 20.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(if (isTv) 16.dp else 14.dp)
    ) {
        itemsIndexed(items, key = { _, it -> it.id }) { idx, item ->
            val cardShape = RoundedCornerShape(16.dp)
            Column(
                modifier = Modifier
                    .width(if (isTv) 242.dp else 244.dp)
                    .then(
                        if (idx == 0 && firstItemFocusRequester != null) {
                            Modifier.focusRequester(firstItemFocusRequester)
                        } else Modifier
                    )
                    .then(
                        if (idx == 0 && leftRailFocusRequester != null) {
                            Modifier.focusProperties { left = leftRailFocusRequester }
                        } else Modifier
                    )
                    .then(
                        if (isTv && onQuickActions != null) {
                            Modifier.onPreviewKeyEvent { keyEvent ->
                                if (keyEvent.type == KeyEventType.KeyDown &&
                                    (keyEvent.key == Key.Menu || keyEvent.key == Key.Info)
                                ) {
                                    onQuickActions(item)
                                    true
                                } else {
                                    false
                                }
                            }
                        } else Modifier
                    )
                    .bouncyClickable(
                        focusShape = cardShape,
                        focusScale = 1.04f,
                        onFocused = { onFocusedItem?.invoke(item) }
                    ) { onClick(item) }
                    .clip(cardShape)
                    .then(if (isTv) Modifier.padding(4.dp) else Modifier)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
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
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))
                                )
                            )
                    )
                    if (!isTv && onQuickActions != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.6f))
                                .clickable { onQuickActions(item) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More options",
                                tint = TextPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(ElectricCyan),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = ObsidianBg, modifier = Modifier.size(20.dp))
                    }

                    val pct = (item.playedPercentage / 100.0).toFloat().coerceIn(0f, 1f)
                    if (pct > 0.02f && pct < 0.96f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(3.5.dp)
                                .background(Color.White.copy(alpha = 0.2f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(pct)
                                    .height(3.5.dp)
                                    .background(ElectricCyan)
                            )
                        }
                    }
                }
                Text(
                    text = item.name,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp)
                )
                val sub = listOfNotNull(
                    item.seriesName,
                    if (item.seasonNumber != null && item.episodeNumber != null) {
                        "S${item.seasonNumber} E${item.episodeNumber}"
                    } else item.resolutionLabel,
                    item.origin.label
                ).joinToString(" · ")
                if (sub.isNotBlank()) {
                    Text(
                        text = sub,
                        color = TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ContinueWatchingActionsDialog(
    item: UnifiedMediaItem,
    onPlay: () -> Unit,
    onMarkWatched: () -> Unit,
    onRemoveFromContinueWatching: () -> Unit,
    onOpenSeries: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        shape = RoundedCornerShape(20.dp),
        title = {
            Column {
                Text(
                    text = item.name,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = listOfNotNull(
                    item.seriesName,
                    if (item.seasonNumber != null && item.episodeNumber != null) {
                        "S${item.seasonNumber} E${item.episodeNumber}"
                    } else null
                ).joinToString(" · ")
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ContinueWatchingActionRow("Resume Playback", CinemaAmber, onPlay)
                if (onOpenSeries != null) {
                    ContinueWatchingActionRow("Go to Series", ElectricCyan, onOpenSeries)
                }
                ContinueWatchingActionRow("Mark as Watched", TextPrimary, onMarkWatched)
                ContinueWatchingActionRow("Remove from Continue Watching", Color(0xFFF87171), onRemoveFromContinueWatching)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun ContinueWatchingActionRow(
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        color = CarbonElevated,
        shape = shape,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .bouncyClickable(focusShape = shape, onClick = onClick)
    ) {
        Text(
            text = label,
            color = accent,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        )
    }
}

@Composable
internal fun SectionTitle(
    title: String,
    topPad: androidx.compose.ui.unit.Dp = 24.dp
) {
    val isTv = LocalIsTv.current
    val horizontalPad = if (isTv) 40.dp else 20.dp
    Text(
        text = title,
        style = if (isTv) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = TextPrimary,
        modifier = Modifier.padding(
            start = horizontalPad,
            end = horizontalPad,
            top = topPad,
            bottom = if (isTv) 6.dp else 10.dp
        )
    )
}

@Composable
internal fun ModernPosterCard(
    item: UnifiedMediaItem,
    modifier: Modifier = Modifier,
    onFocused: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val isTv = LocalIsTv.current
    val cardShape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .bouncyClickable(
                focusShape = cardShape,
                focusScale = 1.05f,
                onFocused = onFocused,
                onLongClick = onLongClick,
                onClick = onClick
            )
            .clip(cardShape)
            .then(if (isTv) Modifier.padding(4.dp) else Modifier)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(14.dp))
                .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
        ) {
            CinemaArtwork(
                url = item.posterUrl.ifBlank { item.backdropUrl },
                contentDescription = item.name,
                modifier = Modifier.fillMaxSize()
            )
            if (!item.resolutionLabel.isNullOrBlank() || !item.hdrLabel.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(7.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!item.resolutionLabel.isNullOrBlank()) {
                        val is4k = item.resolutionLabel.equals("4K", ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(ObsidianBg.copy(alpha = 0.72f))
                                .border(
                                    0.75.dp,
                                    if (is4k) ElectricCyan.copy(alpha = 0.68f) else Color.White.copy(alpha = 0.2f),
                                    RoundedCornerShape(6.dp)
                                )
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = item.resolutionLabel,
                                color = if (is4k) ElectricCyan else Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                    if (!item.hdrLabel.isNullOrBlank()) {
                        val shortHdr = when (item.hdrLabel) {
                            "Dolby Vision" -> "DV"
                            else -> item.hdrLabel
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(ObsidianBg.copy(alpha = 0.72f))
                                .border(0.75.dp, ElectricCyan.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = shortHdr,
                                color = ElectricCyan,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            val remainingEpisodes = if (item.type == "Series") {
                item.unplayedItemCount?.coerceAtLeast(0)
            } else {
                null
            }
            val showWatchedCheck = item.isPlayed || (item.type == "Series" && remainingEpisodes == 0)
            val showEpisodeCountPill = item.type == "Series" && !showWatchedCheck && (remainingEpisodes ?: 0) > 0

            if (showWatchedCheck) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .size(if (isTv) 26.dp else 23.dp)
                        .clip(CircleShape)
                        .background(ObsidianBg.copy(alpha = 0.74f))
                        .border(1.dp, WatchBadgeSkyBlue.copy(alpha = 0.85f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Watched",
                        tint = WatchBadgeSkyBlue,
                        modifier = Modifier.size(if (isTv) 15.dp else 14.dp)
                    )
                }
            } else if (showEpisodeCountPill) {
                val badgeShape = RoundedCornerShape(6.dp)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .clip(badgeShape)
                        .background(ObsidianBg.copy(alpha = 0.74f))
                        .border(0.75.dp, WatchBadgeSkyBlue.copy(alpha = 0.58f), badgeShape)
                        .padding(horizontal = if (isTv) 7.dp else 6.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$remainingEpisodes left",
                        color = WatchBadgeSkyBlue,
                        fontSize = if (isTv) 10.sp else 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            if (!showWatchedCheck && item.playedPercentage > 0.0) {
                val frac = (item.playedPercentage / 100.0).toFloat().coerceIn(0.04f, 1f)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(ObsidianBg.copy(alpha = 0.55f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(frac)
                            .height(3.dp)
                            .background(ElectricCyan)
                    )
                }
            }
        }
        Text(
            text = item.name,
            color = TextPrimary,
            fontSize = 12.5.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 7.dp, start = 2.dp, end = 2.dp)
        )
        Text(
            text = listOfNotNull(
                item.productionYear?.toString(),
                item.communityRating?.let { "★ ${String.format("%.1f", it)}" }
            ).joinToString(" · "),
            color = TextSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 1.dp, start = 2.dp, end = 2.dp, bottom = 2.dp)
        )
    }
}
