package com.notjustfin.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notjustfin.android.data.JellyfinClient
import com.notjustfin.android.data.OfflineDownloadManager
import com.notjustfin.android.data.PlaybackPreferences
import com.notjustfin.android.data.ServerSession
import com.notjustfin.android.data.UnifiedMediaItem
import com.notjustfin.android.data.UnifiedMediaMapper
import com.notjustfin.android.player.LanguageCatalog
import com.notjustfin.android.smb.OfflineDownloadRecord
import com.notjustfin.android.tv.LocalIsTv
import com.notjustfin.android.ui.theme.CarbonElevated
import com.notjustfin.android.ui.theme.CarbonSurface
import com.notjustfin.android.ui.theme.CinemaAmber
import com.notjustfin.android.ui.theme.HairlineBorder
import com.notjustfin.android.ui.theme.ObsidianBg
import com.notjustfin.android.ui.theme.TextMuted
import com.notjustfin.android.ui.theme.TextPrimary
import com.notjustfin.android.ui.theme.TextSecondary
import kotlin.math.abs

enum class LibrarySortOption(val label: String) {
    NEWEST("Newest"),
    TITLE_AZ("A–Z"),
    YEAR_DESC("Year"),
    RATING_DESC("Top Rated")
}

@Composable
fun CollectionShelfCard(
    collection: UnifiedMediaItem,
    modifier: Modifier = Modifier,
    onFocused: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val isTv = LocalIsTv.current
    val cardShape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .bouncyClickable(
                focusShape = cardShape,
                focusScale = 1.045f,
                onFocused = onFocused,
                onClick = onClick
            )
            .clip(cardShape)
            .then(if (isTv) Modifier.padding(4.dp) else Modifier)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, HairlineBorder, RoundedCornerShape(16.dp))
        ) {
            CinemaArtwork(
                url = collection.backdropUrl.ifBlank { collection.posterUrl },
                contentDescription = collection.name,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                        )
                    )
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(9.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(ObsidianBg.copy(alpha = 0.84f))
                    .border(0.75.dp, CinemaAmber.copy(alpha = 0.55f), RoundedCornerShape(7.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CollectionsBookmark,
                    contentDescription = null,
                    tint = CinemaAmber,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = collection.childCount?.let { "$it Titles" } ?: "Box Set",
                    color = CinemaAmber,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = collection.name,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
fun CollectionDetailScreen(
    jellyfinSession: ServerSession?,
    collection: UnifiedMediaItem,
    onBack: () -> Unit,
    onSelectItem: (UnifiedMediaItem) -> Unit
) {
    val isTv = LocalIsTv.current
    val horizontalPad = if (isTv) 36.dp else 20.dp
    var items by remember(collection.id) { mutableStateOf<List<UnifiedMediaItem>>(emptyList()) }
    var loading by remember(collection.id) { mutableStateOf(true) }
    var errorMsg by remember(collection.id) { mutableStateOf<String?>(null) }

    val backFocus = remember { FocusRequester() }
    val firstItemFocus = remember { FocusRequester() }

    LaunchedEffect(isTv, items.isNotEmpty()) {
        if (isTv && items.isNotEmpty()) {
            delay(90)
            runCatching { firstItemFocus.requestFocus() }
        }
    }

    LaunchedEffect(collection.id, jellyfinSession) {
        loading = true
        errorMsg = null
        val sess = jellyfinSession
        val jfId = collection.jellyfinItem?.id
        if (sess == null || jfId.isNullOrBlank()) {
            loading = false
            errorMsg = "Jellyfin session unavailable."
            return@LaunchedEffect
        }
        runCatching {
            val service = JellyfinClient.createService(sess.serverUrl)
            val auth = JellyfinClient.authHeader(sess.deviceId, sess.accessToken)
            service.getCollectionItems(auth, sess.userId, jfId).items
                .map { UnifiedMediaMapper.fromJellyfin(sess, it) }
        }.onSuccess { fetched ->
            items = fetched
        }.onFailure { err ->
            errorMsg = err.message ?: "Failed to load collection items."
        }
        loading = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Backdrop Hero Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isTv) 220.dp else 240.dp)
            ) {
                CinemaArtwork(
                    url = collection.backdropUrl.ifBlank { collection.posterUrl },
                    contentDescription = collection.name,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to ObsidianBg.copy(alpha = 0.52f),
                                    0.45f to ObsidianBg.copy(alpha = 0.25f),
                                    1.0f to ObsidianBg
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = horizontalPad, vertical = 14.dp)
                ) {
                    Text(
                        text = "COLLECTION",
                        color = CinemaAmber,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = collection.name,
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = buildString {
                        val count = if (items.isNotEmpty()) items.size else (collection.childCount ?: 0)
                        if (count > 0) append("$count Titles")
                        if (!collection.overview.isNullOrBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append(collection.overview)
                        }
                    }
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            color = TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            when {
                loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = CinemaAmber, strokeWidth = 3.dp)
                    }
                }

                errorMsg != null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(errorMsg!!, color = TextSecondary, fontSize = 14.sp)
                    }
                }

                items.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("This collection has no items yet.", color = TextSecondary, fontSize = 14.sp)
                    }
                }

                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = if (isTv) 146.dp else 112.dp),
                        contentPadding = PaddingValues(
                            start = horizontalPad,
                            end = horizontalPad,
                            top = 10.dp,
                            bottom = 36.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(if (isTv) 18.dp else 12.dp),
                        verticalArrangement = Arrangement.spacedBy(if (isTv) 22.dp else 18.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                    ) {
                        itemsIndexed(items, key = { _, it -> it.id }) { idx, mediaItem ->
                            ModernPosterCard(
                                item = mediaItem,
                                modifier = Modifier
                                    .then(if (idx == 0) Modifier.focusRequester(firstItemFocus) else Modifier)
                                    .focusProperties {
                                        if (idx == 0) up = backFocus
                                    },
                                onClick = { onSelectItem(mediaItem) }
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
                .focusRequester(backFocus)
                .focusProperties {
                    if (items.isNotEmpty()) down = firstItemFocus
                }
        )
    }
}

@Composable
fun DownloadsScreen(
    downloads: Map<String, OfflineDownloadRecord>,
    onBack: () -> Unit,
    onPlayOffline: (OfflineDownloadRecord) -> Unit,
    onDeleteOrCancel: (String) -> Unit,
    storageCapBytes: Long = 0L,
    keepNextEpisodes: Int = 0,
    onUpdateStorageCap: (Long) -> Unit = {},
    onUpdateKeepNext: (Int) -> Unit = {},
    onPauseDownload: (String) -> Unit = {},
    onResumeDownload: (String) -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val allList = remember(downloads) { downloads.values.sortedByDescending { it.createdMs } }
    val activeList = remember(allList) {
        allList.filter {
            it.status == OfflineDownloadRecord.STATUS_DOWNLOADING ||
                it.status == OfflineDownloadRecord.STATUS_QUEUED ||
                it.status == OfflineDownloadRecord.STATUS_PAUSED ||
                it.status == OfflineDownloadRecord.STATUS_WAITING_WIFI ||
                it.status == OfflineDownloadRecord.STATUS_FAILED
        }
    }
    val completedList = remember(allList) {
        allList.filter { it.status == OfflineDownloadRecord.STATUS_COMPLETED }
    }
    val usedBytes = remember(downloads) { OfflineDownloadManager.totalUsedBytes() }
    val freeBytes = remember(downloads) { OfflineDownloadManager.deviceFreeBytes(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                onClick = onBack
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Offline Downloads",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${completedList.size} ready · ${OfflineDownloadManager.formatBytes(usedBytes)} stored locally",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }
            Surface(
                color = CarbonSurface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, HairlineBorder)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Storage, contentDescription = null, tint = CinemaAmber, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = OfflineDownloadManager.formatBytes(usedBytes),
                        color = TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Storage & Smart Downloads Card
        Surface(
            color = CarbonSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (storageCapBytes > 0L) {
                            "Used ${OfflineDownloadManager.formatBytes(usedBytes)} / ${OfflineDownloadManager.formatBytes(storageCapBytes)}"
                        } else {
                            "Used ${OfflineDownloadManager.formatBytes(usedBytes)} · Unlimited Cap"
                        },
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${OfflineDownloadManager.formatBytes(freeBytes)} free",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
                val barFrac = when {
                    storageCapBytes > 0L -> (usedBytes.toFloat() / storageCapBytes.toFloat()).coerceIn(0f, 1f)
                    usedBytes + freeBytes > 0L -> (usedBytes.toFloat() / (usedBytes + freeBytes).toFloat()).coerceIn(0f, 1f)
                    else -> 0f
                }
                LinearProgressIndicator(
                    progress = { barFrac },
                    color = if (storageCapBytes > 0L && barFrac > 0.9f) Color(0xFFF59E0B) else CinemaAmber,
                    trackColor = CarbonElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Cap", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
                    listOf(
                        "Off" to 0L,
                        "5 GB" to 5L * 1024L * 1024L * 1024L,
                        "10 GB" to 10L * 1024L * 1024L * 1024L,
                        "25 GB" to 25L * 1024L * 1024L * 1024L
                    ).forEach { (label, bytes) ->
                        val selected = storageCapBytes == bytes
                        Surface(
                            color = if (selected) CinemaAmber.copy(alpha = 0.22f) else CarbonElevated,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, if (selected) CinemaAmber else HairlineBorder),
                            modifier = Modifier
                                .weight(1f)
                                .bouncyClickable(focusShape = RoundedCornerShape(999.dp)) { onUpdateStorageCap(bytes) }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 5.dp)) {
                                Text(
                                    text = label,
                                    color = if (selected) CinemaAmber else TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Next", color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
                    listOf("Off" to 0, "1 ep" to 1, "2 ep" to 2, "3 ep" to 3).forEach { (label, count) ->
                        val selected = keepNextEpisodes == count
                        Surface(
                            color = if (selected) CinemaAmber.copy(alpha = 0.22f) else CarbonElevated,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, if (selected) CinemaAmber else HairlineBorder),
                            modifier = Modifier
                                .weight(1f)
                                .bouncyClickable(focusShape = RoundedCornerShape(999.dp)) { onUpdateKeepNext(count) }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 5.dp)) {
                                Text(
                                    text = label,
                                    color = if (selected) CinemaAmber else TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
                Text(
                    text = "Storage cap auto-prunes only completed, already-watched downloads (oldest first).",
                    color = TextMuted,
                    fontSize = 10.sp
                )
            }
        }

        if (allList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(CarbonSurface)
                            .border(1.dp, HairlineBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            tint = CinemaAmber,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "No Offline Videos Yet",
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Open any movie or episode from Jellyfin or your SMB shares and tap Download to watch without Wi-Fi.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (activeList.isNotEmpty()) {
                    item {
                        Text(
                            text = "IN PROGRESS",
                            color = TextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    items(activeList, key = { "act-${it.itemId}" }) { rec ->
                        val isFailed = rec.status == OfflineDownloadRecord.STATUS_FAILED
                        val isPaused = rec.status == OfflineDownloadRecord.STATUS_PAUSED
                        val isQueued = rec.status == OfflineDownloadRecord.STATUS_QUEUED
                        val isWaitingWifi = rec.status == OfflineDownloadRecord.STATUS_WAITING_WIFI
                        val canResumeInSession = OfflineDownloadManager.canResumeInSession(rec.itemId)
                        Surface(
                            color = CarbonSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, if (isFailed) Color(0xFFF87171).copy(alpha = 0.45f) else HairlineBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(12.dp)
                            ) {
                                CinemaArtwork(
                                    url = rec.backdropUrl.ifBlank { rec.posterUrl },
                                    contentDescription = rec.title,
                                    modifier = Modifier
                                        .width(92.dp)
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rec.title,
                                        color = TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val epMeta = listOfNotNull(
                                        rec.seriesName,
                                        if (rec.seasonNumber != null && rec.episodeNumber != null) {
                                            "S${rec.seasonNumber} E${rec.episodeNumber}"
                                        } else null
                                    ).joinToString(" · ")
                                    if (epMeta.isNotBlank()) {
                                        Text(epMeta, color = TextSecondary, fontSize = 11.sp, maxLines = 1)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    if (isFailed) {
                                        Text(
                                            text = rec.errorMessage ?: "Download failed",
                                            color = Color(0xFFFCA5A5),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            progress = { rec.progressFraction },
                                            color = if (isPaused || isWaitingWifi) TextSecondary else CinemaAmber,
                                            trackColor = CarbonElevated,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        val pct = (rec.progressFraction * 100f).toInt()
                                        val statusPrefix = when {
                                            isPaused -> "Paused · "
                                            isQueued -> "Queued · "
                                            isWaitingWifi -> "Waiting for Wi-Fi · "
                                            else -> ""
                                        }
                                        Text(
                                            text = if (rec.totalBytes > 0L) {
                                                "${statusPrefix}$pct% · ${OfflineDownloadManager.formatBytes(rec.downloadedBytes)} / ${OfflineDownloadManager.formatBytes(rec.totalBytes)}"
                                            } else {
                                                "${statusPrefix}${OfflineDownloadManager.formatBytes(rec.downloadedBytes)} downloaded..."
                                            },
                                            color = TextSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                if (!isPaused && !isFailed && !isWaitingWifi) {
                                    Surface(
                                        color = CarbonElevated,
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .bouncyClickable(focusShape = CircleShape) { onPauseDownload(rec.itemId) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Pause,
                                                contentDescription = "Pause",
                                                tint = CinemaAmber,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(6.dp))
                                } else if (canResumeInSession) {
                                    Surface(
                                        color = CinemaAmber.copy(alpha = 0.22f),
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .bouncyClickable(focusShape = CircleShape) { onResumeDownload(rec.itemId) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = "Resume",
                                                tint = CinemaAmber,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(6.dp))
                                }
                                Surface(
                                    color = CarbonElevated,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .bouncyClickable(focusShape = CircleShape) { onDeleteOrCancel(rec.itemId) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Cancel",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (completedList.isNotEmpty()) {
                    item {
                        Text(
                            text = "READY TO WATCH OFFLINE",
                            color = TextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                        )
                    }
                    items(completedList, key = { "done-${it.itemId}" }) { rec ->
                        Surface(
                            color = CarbonSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .bouncyClickable(scaleDown = 0.98f) { onPlayOffline(rec) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(108.dp)
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(10.dp))
                                ) {
                                    CinemaArtwork(
                                        url = rec.backdropUrl.ifBlank { rec.posterUrl },
                                        contentDescription = rec.title,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(CinemaAmber.copy(alpha = 0.92f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = ObsidianBg, modifier = Modifier.size(18.dp))
                                    }
                                    if (rec.durationMs > 0L && rec.positionMs > 10_000L) {
                                        val frac = (rec.positionMs.toFloat() / rec.durationMs.toFloat()).coerceIn(0f, 1f)
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .fillMaxWidth()
                                                .height(3.dp)
                                                .background(Color.White.copy(alpha = 0.25f))
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(frac)
                                                    .height(3.dp)
                                                    .background(CinemaAmber)
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rec.title,
                                        color = TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = listOfNotNull(
                                        rec.seriesName,
                                        if (rec.seasonNumber != null && rec.episodeNumber != null) {
                                            "S${rec.seasonNumber} E${rec.episodeNumber}"
                                        } else rec.year?.toString(),
                                        rec.resolutionLabel,
                                        OfflineDownloadManager.formatBytes(rec.totalBytes.coerceAtLeast(rec.downloadedBytes))
                                    ).joinToString(" · ")
                                    Text(
                                        text = sub,
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 3.dp)
                                    )
                                    val subCount = rec.allSubtitlePaths().size
                                    val subBadge = when {
                                        subCount > 1 -> "$subCount offline subtitles"
                                        subCount == 1 -> "Includes offline subtitles"
                                        else -> null
                                    }
                                    if (subBadge != null || rec.isWatched) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.padding(top = 2.dp)
                                        ) {
                                            if (subBadge != null) {
                                                Text(
                                                    text = subBadge,
                                                    color = CinemaAmber,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                            if (rec.isWatched) {
                                                Text(
                                                    text = "Watched",
                                                    color = TextMuted,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    color = CarbonElevated,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .bouncyClickable(focusShape = CircleShape) { onDeleteOrCancel(rec.itemId) }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Delete download",
                                            tint = Color(0xFFF87171),
                                            modifier = Modifier.size(18.dp)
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

@Composable
fun DownloadActionButton(
    record: OfflineDownloadRecord?,
    onStartDownload: () -> Unit,
    onCancelOrDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val status = record?.status
    val isDownloading = status == OfflineDownloadRecord.STATUS_DOWNLOADING || status == OfflineDownloadRecord.STATUS_QUEUED
    val isCompleted = status == OfflineDownloadRecord.STATUS_COMPLETED
    val isFailed = status == OfflineDownloadRecord.STATUS_FAILED

    Surface(
        color = CarbonSurface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            when {
                isCompleted -> CinemaAmber.copy(alpha = 0.55f)
                isFailed -> Color(0xFFF87171).copy(alpha = 0.5f)
                else -> HairlineBorder
            }
        ),
        modifier = modifier.bouncyClickable {
            when {
                isDownloading || isCompleted -> onCancelOrDelete()
                else -> onStartDownload()
            }
        }
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 11.dp, horizontal = 12.dp)
        ) {
            when {
                isDownloading -> {
                    CircularProgressIndicator(
                        progress = { (record?.progressFraction ?: 0f).coerceIn(0.05f, 1f) },
                        color = CinemaAmber,
                        trackColor = CarbonElevated,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    val pct = ((record?.progressFraction ?: 0f) * 100f).toInt()
                    val dlBytes = record?.downloadedBytes ?: 0L
                    val progressLabel = when {
                        pct > 0 -> "Downloading $pct% (${OfflineDownloadManager.formatBytes(dlBytes)}) · Cancel"
                        dlBytes > 0L -> "Downloading ${OfflineDownloadManager.formatBytes(dlBytes)} · Cancel"
                        else -> "Connecting..."
                    }
                    Text(
                        text = progressLabel,
                        color = CinemaAmber,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                isCompleted -> {
                    Icon(Icons.Default.DownloadDone, contentDescription = null, tint = CinemaAmber, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Downloaded (${OfflineDownloadManager.formatBytes(record?.totalBytes ?: 0L)}) · Remove",
                        color = CinemaAmber,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                isFailed -> {
                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = Color(0xFFF87171), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Download Failed · Tap to Retry", color = Color(0xFFFCA5A5), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }

                else -> {
                    Icon(Icons.Default.Download, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Download for Offline", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun EpisodeDownloadIconButton(
    record: OfflineDownloadRecord?,
    onStartDownload: () -> Unit,
    onCancelOrDelete: () -> Unit
) {
    val status = record?.status
    val isDownloading = status == OfflineDownloadRecord.STATUS_DOWNLOADING || status == OfflineDownloadRecord.STATUS_QUEUED
    val isCompleted = status == OfflineDownloadRecord.STATUS_COMPLETED

    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(CarbonSurface)
            .border(1.dp, if (isCompleted) CinemaAmber.copy(alpha = 0.5f) else HairlineBorder, CircleShape)
            .bouncyClickable(focusShape = CircleShape) {
                if (isDownloading || isCompleted) onCancelOrDelete() else onStartDownload()
            },
        contentAlignment = Alignment.Center
    ) {
        when {
            isDownloading -> {
                CircularProgressIndicator(
                    progress = { (record?.progressFraction ?: 0f).coerceIn(0.08f, 1f) },
                    color = CinemaAmber,
                    trackColor = CarbonElevated,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
            }

            isCompleted -> {
                Icon(Icons.Default.CheckCircle, contentDescription = "Downloaded", tint = CinemaAmber, modifier = Modifier.size(18.dp))
            }

            else -> {
                Icon(Icons.Default.Download, contentDescription = "Download episode", tint = TextSecondary, modifier = Modifier.size(17.dp))
            }
        }
    }
}

@Composable
fun PlaybackPreferencesDialog(
    prefs: PlaybackPreferences,
    onUpdate: (PlaybackPreferences) -> Unit,
    onDismiss: () -> Unit
) {
    val isTv = LocalIsTv.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = "Playback Preferences",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PrefToggleRow(
                    title = "Direct Play Only (No Transcoding)",
                    subtitle = "Stream original Jellyfin files directly with native & FFmpeg decoders",
                    checked = prefs.directPlayOnly,
                    onCheckedChange = { onUpdate(prefs.copy(directPlayOnly = it)) }
                )

                PrefSectionTitle("Default Audio Language")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(LanguageCatalog.audioOptions) { (code, label) ->
                        PrefChoiceChip(label, prefs.preferredAudioLanguage == code) {
                            onUpdate(prefs.copy(preferredAudioLanguage = code))
                        }
                    }
                }

                PrefSectionTitle("Default Subtitle Language")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(LanguageCatalog.subtitleOptions) { (code, label) ->
                        PrefChoiceChip(label, prefs.preferredSubtitleLanguage == code) {
                            onUpdate(prefs.copy(preferredSubtitleLanguage = code))
                        }
                    }
                }

                PrefToggleRow(
                    title = "Auto-Play Next Episode",
                    subtitle = "Show 10s countdown and start next episode automatically",
                    checked = prefs.autoPlayNextEpisode,
                    onCheckedChange = { onUpdate(prefs.copy(autoPlayNextEpisode = it)) }
                )

                PrefToggleRow(
                    title = "Auto-Skip Intro",
                    subtitle = "Automatically jump past TV opening sequences",
                    checked = prefs.autoSkipIntro,
                    onCheckedChange = { onUpdate(prefs.copy(autoSkipIntro = it)) }
                )

                if (isTv) {
                    PrefToggleRow(
                        title = "TV Auto Frame-Rate Matching",
                        subtitle = "Match display refresh rate (24Hz / 60Hz) to native video fps",
                        checked = prefs.tvAutoFrameRate,
                        onCheckedChange = { onUpdate(prefs.copy(tvAutoFrameRate = it)) }
                    )
                    PrefToggleRow(
                        title = "OLED Ambient Pause Dim",
                        subtitle = "Softly dim paused TV playback after 20s with clock & finish time",
                        checked = prefs.tvAmbientPauseDimEnabled,
                        onCheckedChange = { onUpdate(prefs.copy(tvAmbientPauseDimEnabled = it)) }
                    )
                }

                PrefToggleRow(
                    title = "Night Mode (Dynamic Volume Compression)",
                    subtitle = "Soften sudden loud peaks while keeping dialogue clear at night",
                    checked = prefs.nightModeAudioEnabled,
                    onCheckedChange = { onUpdate(prefs.copy(nightModeAudioEnabled = it)) }
                )

                PrefToggleRow(
                    title = "Gentle 30s Sleep Timer Fade-Out",
                    subtitle = "Gradually lower volume during the final 30 seconds before pausing",
                    checked = prefs.sleepTimerFadeEnabled,
                    onCheckedChange = { onUpdate(prefs.copy(sleepTimerFadeEnabled = it)) }
                )

                PrefSectionTitle("Rewind / Forward Skip Intervals")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(5, 10, 15, 30).forEach { sec ->
                        PrefChoiceChip("-${sec}s", prefs.skipBackSeconds == sec, Modifier.weight(1f)) {
                            onUpdate(prefs.copy(skipBackSeconds = sec))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(10, 15, 30, 45).forEach { sec ->
                        PrefChoiceChip("+${sec}s", prefs.skipForwardSeconds == sec, Modifier.weight(1f)) {
                            onUpdate(prefs.copy(skipForwardSeconds = sec))
                        }
                    }
                }

                PrefSectionTitle("Dialogue Audio Boost")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(0 to "Off", 3 to "+3dB", 6 to "+6dB", 9 to "+9dB", 12 to "+12dB").forEach { (db, lbl) ->
                        PrefChoiceChip(lbl, prefs.audioBoostDb == db, Modifier.weight(1f)) {
                            onUpdate(prefs.copy(audioBoostDb = db))
                        }
                    }
                }

                PrefSectionTitle("HDMI Audio Output")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("Auto" to "auto", "Force HDMI" to "force", "PCM Only" to "pcm").forEach { (lbl, mode) ->
                        PrefChoiceChip(lbl, prefs.audioPassthroughMode.equals(mode, ignoreCase = true), Modifier.weight(1f)) {
                            onUpdate(prefs.copy(audioPassthroughMode = mode))
                        }
                    }
                }

                PrefSectionTitle("Playback Engine")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("Smart Auto" to "auto", "ExoPlayer" to "exoplayer", "Built-in MPV" to "mpv").forEach { (lbl, mode) ->
                        PrefChoiceChip(lbl, prefs.playerEngineMode.equals(mode, ignoreCase = true), Modifier.weight(1f)) {
                            onUpdate(prefs.copy(playerEngineMode = mode))
                        }
                    }
                }

                PrefSectionTitle("Dolby Vision Fallback (Profile 7/8)")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("Auto" to "auto", "Force HDR10" to "hdr10", "Native DV" to "off").forEach { (lbl, mode) ->
                        PrefChoiceChip(lbl, prefs.dolbyVisionFallbackMode.equals(mode, ignoreCase = true), Modifier.weight(1f)) {
                            onUpdate(prefs.copy(dolbyVisionFallbackMode = mode))
                        }
                    }
                }

                PrefSectionTitle("Default Subtitle Size & Style")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("Small" to 0.8f, "Normal" to 1.0f, "Large" to 1.25f, "XL" to 1.5f).forEach { (lbl, scale) ->
                        PrefChoiceChip(lbl, abs(prefs.subtitleSizeScale - scale) < 0.05f, Modifier.weight(1f)) {
                            onUpdate(prefs.copy(subtitleSizeScale = scale))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("White" to "white", "Amber" to "amber", "Yellow" to "yellow", "Cyan" to "cyan").forEach { (lbl, key) ->
                        PrefChoiceChip(lbl, prefs.subtitleColorKey == key, Modifier.weight(1f)) {
                            onUpdate(prefs.copy(subtitleColorKey = key))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("No Bg" to "none", "Frosted" to "frosted", "Solid" to "solid").forEach { (lbl, key) ->
                        PrefChoiceChip(lbl, prefs.subtitleBgStyle == key, Modifier.weight(1f)) {
                            onUpdate(prefs.copy(subtitleBgStyle = key))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("Bold" to "bold_sans", "Sans" to "sans", "Serif" to "serif", "Mono" to "mono").forEach { (lbl, key) ->
                        PrefChoiceChip(lbl, prefs.subtitleFontKey == key, Modifier.weight(1f)) {
                            onUpdate(prefs.copy(subtitleFontKey = key))
                        }
                    }
                }

                if (!isTv) {
                    PrefSectionTitle("Offline Downloads")
                    PrefToggleRow(
                        title = "Wi-Fi Only Downloads",
                        subtitle = "Block offline downloads on mobile cellular data",
                        checked = prefs.downloadWifiOnly,
                        onCheckedChange = { onUpdate(prefs.copy(downloadWifiOnly = it)) }
                    )
                    PrefToggleRow(
                        title = "Auto-Delete Watched Downloads",
                        subtitle = "Automatically free storage once an offline movie or episode finishes",
                        checked = prefs.autoDeleteWatchedDownloads,
                        onCheckedChange = { onUpdate(prefs.copy(autoDeleteWatchedDownloads = it)) }
                    )
                }

                PrefToggleRow(
                    title = "Preserve Embedded ASS/SSA Styles",
                    subtitle = "Keep original colors and font styling on styled anime subtitles",
                    checked = prefs.preserveEmbeddedAssStyles,
                    onCheckedChange = { onUpdate(prefs.copy(preserveEmbeddedAssStyles = it)) }
                )

                PrefSectionTitle("SMB Library")
                PrefToggleRow(
                    title = "Auto-Index SMB Folders on Launch",
                    subtitle = "Automatically scan and scrape indexed SMB folders for new media whenever the app starts",
                    checked = prefs.autoIndexSmbOnLaunch,
                    onCheckedChange = { onUpdate(prefs.copy(autoIndexSmbOnLaunch = it)) }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = CinemaAmber, contentColor = ObsidianBg),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Done", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = { onUpdate(PlaybackPreferences()) }) {
                Text("Reset Defaults", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun PrefSectionTitle(title: String) {
    Text(
        text = title.uppercase(),
        color = TextMuted,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.7.sp
    )
}

@Composable
private fun PrefChoiceChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) CinemaAmber else CarbonElevated)
            .border(1.dp, if (selected) CinemaAmber else HairlineBorder, RoundedCornerShape(10.dp))
            .bouncyClickable(
                scaleDown = 0.95f,
                focusShape = RoundedCornerShape(10.dp),
                focusScale = 1.04f,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) ObsidianBg else TextPrimary,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun PrefToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CarbonElevated.copy(alpha = 0.65f))
            .bouncyClickable(
                scaleDown = 0.98f,
                focusShape = RoundedCornerShape(12.dp),
                focusScale = 1.02f
            ) { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = TextSecondary, fontSize = 11.sp, lineHeight = 14.sp)
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBg,
                checkedTrackColor = CinemaAmber,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = CarbonSurface
            )
        )
    }
}
