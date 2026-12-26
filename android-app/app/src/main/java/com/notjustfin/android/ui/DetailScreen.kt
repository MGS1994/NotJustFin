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
internal fun DetailScreen(
    jellyfinSession: ServerSession?,
    smbDb: SmbCatalogDatabase,
    initialItem: UnifiedMediaItem,
    offlineDownloads: Map<String, OfflineDownloadRecord>,
    onStartDownload: (UnifiedMediaItem) -> Unit,
    onStartSeasonDownload: ((List<UnifiedMediaItem>) -> String)? = null,
    onCancelOrDeleteDownload: (String) -> Unit,
    onBack: () -> Unit,
    onPlay: (UnifiedMediaItem, UnifiedMediaItem?, Boolean) -> Unit,
    onExternalPlaybackProgress: (UnifiedMediaItem, Long) -> Unit = { _, _ -> },
    onLoadSimilarItems: (suspend (UnifiedMediaItem) -> List<UnifiedMediaItem>)? = null,
    onLoadCastFilmography: (suspend (PersonInfo) -> List<UnifiedMediaItem>)? = null,
    onSelectItem: (UnifiedMediaItem) -> Unit = {},
    castState: CastUiState = CastUiState(),
    onOpenCastPicker: () -> Unit = {},
    onCastItem: (UnifiedMediaItem) -> Unit = {},
    canUseSyncPlay: Boolean = false,
    syncPlayGroupName: String? = null,
    onWatchTogether: ((UnifiedMediaItem) -> Unit)? = null,
    onMetadataUpdated: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isTv = LocalIsTv.current
    val isSmb = initialItem.origin == MediaOrigin.SMB

    var item by remember(initialItem.id) { mutableStateOf(initialItem) }
    var isFavorite by remember(initialItem.id) { mutableStateOf(initialItem.isFavorite) }
    var isPlayed by remember(initialItem.id) { mutableStateOf(initialItem.isPlayed) }
    var seasons by remember(initialItem.id) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var selectedSeasonKey by remember(initialItem.id) { mutableStateOf<String?>(null) }
    var episodes by remember(initialItem.id) { mutableStateOf<List<UnifiedMediaItem>>(initialItem.smbEpisodes) }
    var isLoadingEpisodes by remember(initialItem.id) {
        mutableStateOf(!isSmb && initialItem.type == "Series")
    }
    var episodesError by remember(initialItem.id) { mutableStateOf<String?>(null) }
    var episodesReloadTick by remember(initialItem.id) { mutableIntStateOf(0) }
    var lastSyncedInitialItem by remember(initialItem.id) { mutableStateOf(initialItem) }
    var showFixMatch by remember { mutableStateOf(false) }
    var similarItems by remember(initialItem.id) { mutableStateOf<List<UnifiedMediaItem>>(emptyList()) }
    var selectedCastPerson by remember(initialItem.id) { mutableStateOf<PersonInfo?>(null) }
    var castFilmography by remember(selectedCastPerson?.name, selectedCastPerson?.id) {
        mutableStateOf<List<UnifiedMediaItem>>(emptyList())
    }
    var isLoadingFilmography by remember(selectedCastPerson?.name, selectedCastPerson?.id) {
        mutableStateOf(false)
    }

    LaunchedEffect(initialItem.id) {
        if (onLoadSimilarItems != null) {
            similarItems = runCatching { onLoadSimilarItems(initialItem) }.getOrDefault(emptyList())
        }
    }

    LaunchedEffect(selectedCastPerson) {
        val person = selectedCastPerson ?: return@LaunchedEffect
        if (onLoadCastFilmography != null) {
            isLoadingFilmography = true
            castFilmography = runCatching { onLoadCastFilmography(person) }.getOrDefault(emptyList())
            isLoadingFilmography = false
        }
    }

    LaunchedEffect(initialItem) {
        if (initialItem != lastSyncedInitialItem) {
            lastSyncedInitialItem = initialItem
            item = initialItem
            isFavorite = initialItem.isFavorite
            isPlayed = initialItem.isPlayed
            if (isSmb && initialItem.type == "Series") {
                val seasonNums = initialItem.smbEpisodes.map { it.seasonNumber ?: 1 }.distinct().sorted()
                seasons = seasonNums.map { num ->
                    num.toString() to if (num == 0) "Specials" else "Season $num"
                }
                val activeSeason = selectedSeasonKey?.takeIf { key ->
                    seasonNums.any { it.toString() == key }
                } ?: (seasonNums.firstOrNull { it > 0 } ?: seasonNums.firstOrNull())?.toString()
                selectedSeasonKey = activeSeason
                episodes = initialItem.smbEpisodes.filter { (it.seasonNumber ?: 1).toString() == activeSeason }
            } else if (!isSmb && initialItem.type == "Series") {
                episodesReloadTick++
            }
        }
    }

    fun inheritTechSpecsFrom(eps: List<UnifiedMediaItem>) {
        val epSpec = eps.firstOrNull {
            !it.resolutionLabel.isNullOrBlank() || !it.hdrLabel.isNullOrBlank() || !it.audioLabel.isNullOrBlank()
        } ?: return
        if (item.resolutionLabel.isNullOrBlank() || item.hdrLabel.isNullOrBlank() || item.audioLabel.isNullOrBlank()) {
            item = item.copy(
                resolutionLabel = item.resolutionLabel ?: epSpec.resolutionLabel,
                hdrLabel = item.hdrLabel ?: epSpec.hdrLabel,
                audioLabel = item.audioLabel ?: epSpec.audioLabel
            )
        }
    }

    fun toggleFavorite() {
        val nextFav = !isFavorite
        isFavorite = nextFav
        item = item.copy(isFavorite = nextFav)
        scope.launch(Dispatchers.IO) {
            if (isSmb) {
                if (item.type == "Series" && item.smbSeriesKey != null) {
                    smbDb.setSeriesFavorite(item.smbSeriesKey!!, nextFav)
                } else {
                    smbDb.setFavorite(item.id, nextFav)
                }
            } else if (jellyfinSession != null && item.jellyfinItem != null) {
                runCatching {
                    val service = JellyfinClient.createService(jellyfinSession.serverUrl)
                    val auth = JellyfinClient.authHeader(jellyfinSession.deviceId, jellyfinSession.accessToken)
                    if (nextFav) service.addFavorite(auth, jellyfinSession.userId, item.jellyfinItem!!.id)
                    else service.removeFavorite(auth, jellyfinSession.userId, item.jellyfinItem!!.id)
                }
            }
            withContext(Dispatchers.Main) { onMetadataUpdated() }
        }
    }

    fun toggleWatched() {
        val nextPlayed = !isPlayed
        isPlayed = nextPlayed
        if (item.type == "Series") {
            episodes = episodes.map { it.copy(isPlayed = nextPlayed) }
            val updatedSmbEps = item.smbEpisodes.map { it.copy(isPlayed = nextPlayed) }
            val updatedUnplayed = if (nextPlayed) {
                0
            } else {
                updatedSmbEps.size.takeIf { it > 0 }
                    ?: episodes.size.takeIf { it > 0 }
                    ?: item.unplayedItemCount
            }
            item = item.copy(
                isPlayed = nextPlayed,
                unplayedItemCount = updatedUnplayed,
                smbEpisodes = updatedSmbEps
            )
        } else {
            item = item.copy(isPlayed = nextPlayed)
        }
        scope.launch(Dispatchers.IO) {
            if (isSmb) {
                if (item.type == "Series") {
                    item.smbEpisodes.forEach { ep -> smbDb.setWatched(ep.id, nextPlayed) }
                } else {
                    smbDb.setWatched(item.id, nextPlayed)
                }
            } else if (jellyfinSession != null && item.jellyfinItem != null) {
                runCatching {
                    val service = JellyfinClient.createService(jellyfinSession.serverUrl)
                    val auth = JellyfinClient.authHeader(jellyfinSession.deviceId, jellyfinSession.accessToken)
                    if (nextPlayed) service.markPlayed(auth, jellyfinSession.userId, item.jellyfinItem!!.id)
                    else service.markUnplayed(auth, jellyfinSession.userId, item.jellyfinItem!!.id)
                }
            }
            withContext(Dispatchers.Main) { onMetadataUpdated() }
        }
    }

    fun selectSeason(seasonKey: String) {
        selectedSeasonKey = seasonKey
        if (isSmb) {
            episodes = item.smbEpisodes.filter { (it.seasonNumber ?: 1).toString() == seasonKey }
        } else if (jellyfinSession != null && item.jellyfinItem != null) {
            scope.launch {
                isLoadingEpisodes = true
                episodesError = null
                runCatching {
                    val service = JellyfinClient.createService(jellyfinSession.serverUrl)
                    val fetched = service.getSeriesEpisodes(
                        JellyfinClient.authHeader(jellyfinSession.deviceId, jellyfinSession.accessToken),
                        item.jellyfinItem!!.id,
                        jellyfinSession.userId,
                        seasonKey
                    ).items.map { UnifiedMediaMapper.fromJellyfin(jellyfinSession, it) }
                    episodes = fetched
                    inheritTechSpecsFrom(fetched)
                }.onFailure { err ->
                    episodesError = err.message?.takeIf { it.isNotBlank() }
                        ?: "Could not load season episodes."
                }
                isLoadingEpisodes = false
            }
        }
    }

    LaunchedEffect(initialItem.id, episodesReloadTick) {
        if (!isSmb && jellyfinSession != null && initialItem.jellyfinItem != null) {
            val service = JellyfinClient.createService(jellyfinSession.serverUrl)
            val auth = JellyfinClient.authHeader(jellyfinSession.deviceId, jellyfinSession.accessToken)
            if (episodesReloadTick == 0) {
                runCatching {
                    val full = service.getItemDetail(auth, jellyfinSession.userId, initialItem.jellyfinItem.id)
                    val mapped = UnifiedMediaMapper.fromJellyfin(jellyfinSession, full)
                    item = mapped
                    isFavorite = mapped.isFavorite
                    isPlayed = mapped.isPlayed
                }
            }
            if (initialItem.type == "Series") {
                isLoadingEpisodes = true
                episodesError = null
                runCatching {
                    val fetchedSeasons = runCatching {
                        service.getSeriesSeasons(auth, initialItem.jellyfinItem.id, jellyfinSession.userId).items
                    }.getOrDefault(emptyList())
                    seasons = fetchedSeasons.map { it.id to it.name }

                    val defaultSeason = fetchedSeasons.firstOrNull { it.episodeNumber == 1 }
                        ?: fetchedSeasons.firstOrNull {
                            val num = it.episodeNumber
                            (num != null && num > 0) && !it.name.equals("Specials", ignoreCase = true)
                        }
                        ?: fetchedSeasons.firstOrNull()

                    val targetSeasonId = selectedSeasonKey?.takeIf { key ->
                        fetchedSeasons.any { it.id == key }
                    } ?: defaultSeason?.id
                    selectedSeasonKey = targetSeasonId

                    var fetchedEps = service.getSeriesEpisodes(
                        auth,
                        initialItem.jellyfinItem.id,
                        jellyfinSession.userId,
                        targetSeasonId
                    ).items.map { UnifiedMediaMapper.fromJellyfin(jellyfinSession, it) }

                    if (fetchedEps.isEmpty() && targetSeasonId != null) {
                        val allSeriesEps = service.getSeriesEpisodes(
                            auth,
                            initialItem.jellyfinItem.id,
                            jellyfinSession.userId,
                            null
                        ).items.map { UnifiedMediaMapper.fromJellyfin(jellyfinSession, it) }
                        if (allSeriesEps.isNotEmpty()) {
                            fetchedEps = allSeriesEps
                        }
                    }

                    episodes = fetchedEps
                    inheritTechSpecsFrom(fetchedEps)
                }.onFailure { err ->
                    episodesError = err.message?.takeIf { it.isNotBlank() } ?: "Could not load episodes from Jellyfin."
                }
                isLoadingEpisodes = false
            }
        } else if (isSmb && initialItem.type == "Series") {
            val seasonNums = initialItem.smbEpisodes.map { it.seasonNumber ?: 1 }.distinct().sorted()
            seasons = seasonNums.map { num ->
                num.toString() to if (num == 0) "Specials" else "Season $num"
            }
            val defaultSeason = (seasonNums.firstOrNull { it > 0 } ?: seasonNums.firstOrNull())?.toString()
            selectedSeasonKey = defaultSeason
            episodes = initialItem.smbEpisodes.filter { (it.seasonNumber ?: 1).toString() == defaultSeason }
            isLoadingEpisodes = false
        }
    }

    val primaryEpisode = if (item.type == "Series") {
        episodes.firstOrNull { !it.isPlayed } ?: episodes.firstOrNull()
    } else null
    val primaryTarget = primaryEpisode ?: item
    val primaryNext = if (item.type == "Series" && primaryEpisode != null) {
        val idx = episodes.indexOfFirst { it.id == primaryEpisode.id }
        if (idx >= 0 && idx + 1 < episodes.size) episodes[idx + 1] else null
    } else null

    val playButtonLabel = when {
        item.type == "Series" && isLoadingEpisodes && episodes.isEmpty() -> "Loading Episodes..."
        item.type == "Series" && episodesError != null && episodes.isEmpty() -> "Retry Episodes"
        item.type == "Series" && primaryEpisode != null -> {
            val prefix = if (!primaryEpisode.isPlayed && primaryEpisode.playbackPositionSeconds > 15) "Resume" else "Play"
            "$prefix S${primaryEpisode.seasonNumber ?: 1} E${primaryEpisode.episodeNumber ?: 1}"
        }
        item.type == "Series" -> "Play S1 E1"
        !isPlayed && item.playbackPositionSeconds > 15 -> "Resume"
        else -> "Play Now"
    }

    val canStartOver = when {
        item.type == "Series" && isLoadingEpisodes && episodes.isEmpty() -> false
        item.type == "Series" && episodesError != null && episodes.isEmpty() -> false
        item.type == "Series" && primaryEpisode != null ->
            !primaryEpisode.isPlayed && primaryEpisode.playbackPositionSeconds > 15
        item.type == "Series" -> false
        else -> !isPlayed && item.playbackPositionSeconds > 15
    }

    fun triggerPrimaryPlay() {
        when {
            item.type == "Series" && isLoadingEpisodes && episodes.isEmpty() -> Unit
            item.type == "Series" && episodesError != null && episodes.isEmpty() -> {
                episodesReloadTick++
            }
            else -> onPlay(primaryTarget, primaryNext, false)
        }
    }

    fun triggerStartOver() {
        onPlay(primaryTarget, primaryNext, true)
    }

    var externalStatusNote by remember(initialItem.id) { mutableStateOf<String?>(null) }
    var lastExternalTarget by remember(initialItem.id) { mutableStateOf<UnifiedMediaItem?>(null) }
    LaunchedEffect(externalStatusNote) {
        if (externalStatusNote != null) {
            delay(3_200L)
            externalStatusNote = null
        }
    }

    val externalPlayerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val returnedMs = ExternalPlayerLauncher.extractReturnedPositionMs(result.data)
        val launchedItem = lastExternalTarget
        if (returnedMs != null && returnedMs > 0L && launchedItem != null) {
            onExternalPlaybackProgress(launchedItem, returnedMs)
            externalStatusNote = "Synced position from external player"
        }
    }

    val canOpenExternal = !(item.type == "Series" && (isLoadingEpisodes || episodes.isEmpty()))

    fun triggerExternalPlayer() {
        if (!canOpenExternal) return
        val target = primaryTarget
        lastExternalTarget = target
        externalStatusNote = "Preparing external stream..."
        scope.launch {
            val resolved = ExternalPlayerLauncher.resolveSpec(
                context = context,
                jellyfinSession = jellyfinSession,
                item = target
            )
            resolved.onSuccess { spec ->
                val baseIntent = ExternalPlayerLauncher.buildIntent(spec)
                if (!ExternalPlayerLauncher.hasCompatiblePlayer(context, baseIntent)) {
                    externalStatusNote = "No external video player installed (install VLC, mpv, or Kodi)"
                    return@onSuccess
                }
                val launched = runCatching {
                    externalPlayerLauncher.launch(ExternalPlayerLauncher.buildChooserIntent(spec))
                    true
                }.getOrDefault(false)
                externalStatusNote = if (launched) {
                    "Opening in external player..."
                } else {
                    "Could not launch external player"
                }
            }.onFailure { err ->
                externalStatusNote = err.message ?: "Unable to prepare external stream"
            }
        }
    }

    val meta = listOfNotNull(
        item.productionYear?.toString(),
        item.officialRating,
        if (item.runtimeSeconds > 0 && item.type != "Series") "${item.runtimeSeconds / 60}m" else null,
        item.communityRating?.let { "★ ${String.format("%.1f", it)}" },
        item.genres.take(3).joinToString(", ").ifBlank { null }
    ).joinToString(" · ")

    val techBadges = listOfNotNull(
        item.resolutionLabel?.let { it to it.equals("4K", ignoreCase = true) },
        item.hdrLabel?.let { it to true },
        item.audioLabel?.let {
            it to (it.contains("Dolby", ignoreCase = true) || it.contains("DTS", ignoreCase = true) || it.contains("TrueHD", ignoreCase = true))
        },
        item.origin.label to false
    )

    val cast = item.cast.take(10)

    if (isTv) {
        DetailTvLayout(
            item = item,
            initialItemId = initialItem.id,
            isSmb = isSmb,
            isFavorite = isFavorite,
            isPlayed = isPlayed,
            seasons = seasons,
            selectedSeasonKey = selectedSeasonKey,
            episodes = episodes,
            isLoadingEpisodes = isLoadingEpisodes,
            episodesError = episodesError,
            cast = cast,
            similarItems = similarItems,
            meta = meta,
            techBadges = techBadges,
            playButtonLabel = playButtonLabel,
            canStartOver = canStartOver,
            canOpenExternal = canOpenExternal,
            canUseSyncPlay = canUseSyncPlay,
            syncPlayGroupName = syncPlayGroupName,
            externalStatusNote = externalStatusNote,
            onTriggerPrimaryPlay = ::triggerPrimaryPlay,
            onTriggerStartOver = ::triggerStartOver,
            onToggleFavorite = ::toggleFavorite,
            onToggleWatched = ::toggleWatched,
            onWatchTogether = onWatchTogether,
            onTriggerExternalPlayer = ::triggerExternalPlayer,
            onShowFixMatch = { showFixMatch = true },
            onBack = onBack,
            onSelectSeason = ::selectSeason,
            onRetryEpisodes = { episodesReloadTick++ },
            onPlay = onPlay,
            onSelectCastPerson = { selectedCastPerson = it },
            onSelectItem = onSelectItem
        )
    } else {
        DetailMobileLayout(
            item = item,
            isSmb = isSmb,
            isFavorite = isFavorite,
            isPlayed = isPlayed,
            seasons = seasons,
            selectedSeasonKey = selectedSeasonKey,
            episodes = episodes,
            isLoadingEpisodes = isLoadingEpisodes,
            episodesError = episodesError,
            cast = cast,
            similarItems = similarItems,
            meta = meta,
            techBadges = techBadges,
            playButtonLabel = playButtonLabel,
            canStartOver = canStartOver,
            canOpenExternal = canOpenExternal,
            canUseSyncPlay = canUseSyncPlay,
            syncPlayGroupName = syncPlayGroupName,
            externalStatusNote = externalStatusNote,
            offlineDownloads = offlineDownloads,
            castState = castState,
            onTriggerPrimaryPlay = ::triggerPrimaryPlay,
            onTriggerStartOver = ::triggerStartOver,
            onToggleFavorite = ::toggleFavorite,
            onToggleWatched = ::toggleWatched,
            onOpenCastPicker = onOpenCastPicker,
            onCastItem = onCastItem,
            onWatchTogether = onWatchTogether,
            onTriggerExternalPlayer = ::triggerExternalPlayer,
            onStartDownload = onStartDownload,
            onCancelOrDeleteDownload = onCancelOrDeleteDownload,
            onStartSeasonDownload = onStartSeasonDownload,
            onSetExternalStatusNote = { externalStatusNote = it },
            onShowFixMatch = { showFixMatch = true },
            onBack = onBack,
            onSelectSeason = ::selectSeason,
            onRetryEpisodes = { episodesReloadTick++ },
            onPlay = onPlay,
            onSelectCastPerson = { selectedCastPerson = it },
            onSelectItem = onSelectItem
        )
    }

    if (showFixMatch && isSmb) {
        FixMatchDialog(
            initialQuery = item.name,
            isTv = item.type == "Series",
            onDismiss = { showFixMatch = false },
            onSelectCandidate = { candidate ->
                showFixMatch = false
                scope.launch {
                    SmbLibraryScraper.applyManualMatch(
                        candidate = candidate,
                        isTv = item.type == "Series",
                        targetRecord = item.smbRecord,
                        targetSeriesKey = item.smbSeriesKey,
                        db = smbDb
                    )
                    onMetadataUpdated()
                }
            }
        )
    }

    selectedCastPerson?.let { person ->
        DetailCastFilmographyDialog(
            person = person,
            isLoadingFilmography = isLoadingFilmography,
            castFilmography = castFilmography,
            onDismiss = { selectedCastPerson = null },
            onSelectItem = { media ->
                selectedCastPerson = null
                onSelectItem(media)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailTvLayout(
    item: UnifiedMediaItem,
    initialItemId: String,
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
    onTriggerPrimaryPlay: () -> Unit,
    onTriggerStartOver: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleWatched: () -> Unit,
    onWatchTogether: ((UnifiedMediaItem) -> Unit)?,
    onTriggerExternalPlayer: () -> Unit,
    onShowFixMatch: () -> Unit,
    onBack: () -> Unit,
    onSelectSeason: (String) -> Unit,
    onRetryEpisodes: () -> Unit,
    onPlay: (UnifiedMediaItem, UnifiedMediaItem?, Boolean) -> Unit,
    onSelectCastPerson: (PersonInfo) -> Unit,
    onSelectItem: (UnifiedMediaItem) -> Unit
) {
    val horizontalPad = 42.dp
    val listState = rememberLazyListState()
    var focusedEpisode by remember(initialItemId) { mutableStateOf<UnifiedMediaItem?>(null) }

    val playFocus = remember { FocusRequester() }
    val firstSeasonFocus = remember { FocusRequester() }
    val firstEpisodeFocus = remember { FocusRequester() }
    val retryEpisodesFocus = remember { FocusRequester() }
    val firstCastFocus = remember { FocusRequester() }

    LaunchedEffect(initialItemId) {
        runCatching { listState.scrollToItem(0) }
        delay(90)
        runCatching { playFocus.requestFocus() }
    }

    val heroBackdropUrl = focusedEpisode?.backdropUrl?.takeIf { it.isNotBlank() }
        ?: item.backdropUrl.ifBlank { item.posterUrl }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Crossfade(
            targetState = heroBackdropUrl,
            animationSpec = tween(360),
            label = "tvDetailBackdrop",
            modifier = Modifier.fillMaxSize()
        ) { bgUrl ->
            Box(modifier = Modifier.fillMaxSize()) {
                CinemaArtwork(
                    url = bgUrl,
                    contentDescription = item.name,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0.0f to ObsidianBg.copy(alpha = 0.96f),
                                    0.48f to ObsidianBg.copy(alpha = 0.82f),
                                    0.78f to ObsidianBg.copy(alpha = 0.34f),
                                    1.0f to ObsidianBg.copy(alpha = 0.16f)
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to ObsidianBg.copy(alpha = 0.35f),
                                    0.38f to ObsidianBg.copy(alpha = 0.45f),
                                    0.68f to ObsidianBg.copy(alpha = 0.90f),
                                    1.0f to ObsidianBg
                                )
                            )
                        )
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 34.dp, bottom = 52.dp)
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPad)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = ExpressiveIndigoContainer,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, ExpressiveIndigo.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = if (item.type == "Series") "TV SERIES" else "MOVIE",
                                color = ElectricCyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.7.sp,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                        techBadges.forEach { (label, highlighted) ->
                            Surface(
                                color = if (highlighted) ExpressiveIndigoContainer else CarbonSurface.copy(alpha = 0.82f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (highlighted) ElectricCyan.copy(alpha = 0.55f) else HairlineBorder
                                )
                            ) {
                                Text(
                                    text = label,
                                    color = if (highlighted) ElectricCyan else TextPrimary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.headlineLarge,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(0.82f)
                    )

                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            color = ElectricCyan.copy(alpha = 0.9f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    if (!item.overview.isNullOrBlank()) {
                        Text(
                            text = item.overview!!,
                            color = TextPrimary.copy(alpha = 0.85f),
                            fontSize = 13.5.sp,
                            lineHeight = 18.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth(0.76f)
                                .padding(top = 6.dp)
                        )
                    }
                }
            }

            item {
                Spacer(Modifier.height(14.dp))

                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPad),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ExpressiveFocusButton(
                        text = playButtonLabel,
                        icon = Icons.Default.PlayArrow,
                        primary = true,
                        onFocused = { focusedEpisode = null },
                        onClick = onTriggerPrimaryPlay,
                        modifier = Modifier.focusRequester(playFocus)
                    )

                    if (canStartOver) {
                        ExpressiveFocusButton(
                            text = "Start Over",
                            icon = Icons.Default.Replay,
                            primary = false,
                            onFocused = { focusedEpisode = null },
                            onClick = onTriggerStartOver
                        )
                    }

                    ExpressiveFocusButton(
                        text = if (isFavorite) "In My List" else "My List",
                        icon = if (isFavorite) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        primary = false,
                        onFocused = { focusedEpisode = null },
                        onClick = onToggleFavorite
                    )

                    val watchTogetherTarget = if (item.type == "Series") {
                        episodes.firstOrNull { !it.isPlayed } ?: episodes.firstOrNull()
                    } else {
                        item
                    }
                    val showWatchTogether = canUseSyncPlay &&
                        item.origin == MediaOrigin.JELLYFIN &&
                        onWatchTogether != null &&
                        watchTogetherTarget != null

                    ExpressiveFocusButton(
                        text = if (isPlayed) "Unwatched" else "Watched",
                        icon = if (isPlayed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        primary = false,
                        onFocused = { focusedEpisode = null },
                        onClick = onToggleWatched
                    )

                    if (showWatchTogether) {
                        ExpressiveFocusButton(
                            text = if (!syncPlayGroupName.isNullOrBlank()) "Watch Together · $syncPlayGroupName" else "Watch Together",
                            icon = Icons.Default.Groups,
                            primary = false,
                            onFocused = { focusedEpisode = null },
                            onClick = { watchTogetherTarget?.let { onWatchTogether?.invoke(it) } }
                        )
                    }

                    ExpressiveFocusButton(
                        text = "External",
                        icon = Icons.AutoMirrored.Filled.OpenInNew,
                        enabled = canOpenExternal,
                        primary = false,
                        onFocused = { focusedEpisode = null },
                        onClick = onTriggerExternalPlayer
                    )

                    if (isSmb) {
                        ExpressiveFocusButton(
                            text = "Fix Match",
                            icon = Icons.Default.AutoFixHigh,
                            primary = false,
                            onFocused = { focusedEpisode = null },
                            onClick = onShowFixMatch
                        )
                    }

                    ExpressiveFocusButton(
                        text = "Back",
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        primary = false,
                        onFocused = { focusedEpisode = null },
                        onClick = onBack
                    )
                }
            }

            if (item.type == "Series" && seasons.size > 1) {
                item {
                    Spacer(Modifier.height(18.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(seasons, key = { _, pair -> pair.first.ifBlank { pair.second } }) { idx, (seasonKey, seasonLabel) ->
                            val isSelected = seasonKey == selectedSeasonKey
                            val tabShape = RoundedCornerShape(14.dp)
                            Box(
                                modifier = Modifier
                                    .then(if (idx == 0) Modifier.focusRequester(firstSeasonFocus) else Modifier)
                                    .focusProperties {
                                        up = playFocus
                                        down = when {
                                            episodes.isNotEmpty() -> firstEpisodeFocus
                                            episodesError != null -> retryEpisodesFocus
                                            cast.isNotEmpty() -> firstCastFocus
                                            else -> FocusRequester.Default
                                        }
                                    }
                                    .bouncyClickable(
                                        scaleDown = 0.95f,
                                        focusShape = tabShape,
                                        focusScale = 1.05f,
                                        onFocused = { focusedEpisode = null }
                                    ) { onSelectSeason(seasonKey) }
                                    .clip(tabShape)
                                    .background(if (isSelected) ExpressiveIndigoContainer else CarbonSurface.copy(alpha = 0.85f))
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) ElectricCyan.copy(alpha = 0.75f) else HairlineBorder,
                                        shape = tabShape
                                    )
                                    .padding(horizontal = 18.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = seasonLabel,
                                    color = if (isSelected) ElectricCyan else TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            if (item.type == "Series") {
                item {
                    val activeSeasonName = seasons.firstOrNull { it.first == selectedSeasonKey }?.second
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(
                            start = horizontalPad,
                            end = horizontalPad,
                            top = if (seasons.size > 1) 14.dp else 22.dp,
                            bottom = 10.dp
                        )
                    ) {
                        Text(
                            text = activeSeasonName?.let { "$it · Episodes" } ?: "Episodes",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        if (episodes.isNotEmpty()) {
                            Surface(
                                color = ExpressiveIndigoContainer,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "${episodes.size}",
                                    color = ElectricCyan,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                if (isLoadingEpisodes) {
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            userScrollEnabled = false
                        ) {
                            items(4) {
                                Surface(
                                    color = CarbonSurface.copy(alpha = 0.92f),
                                    shape = RoundedCornerShape(18.dp),
                                    border = BorderStroke(1.dp, HairlineBorder),
                                    modifier = Modifier.width(292.dp)
                                ) {
                                    Column {
                                        ShimmerBox(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(16f / 9f),
                                            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
                                        )
                                        Column(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            ShimmerBox(
                                                modifier = Modifier
                                                    .fillMaxWidth(0.72f)
                                                    .height(14.dp),
                                                shape = RoundedCornerShape(6.dp)
                                            )
                                            ShimmerBox(
                                                modifier = Modifier
                                                    .fillMaxWidth(0.45f)
                                                    .height(11.dp),
                                                shape = RoundedCornerShape(6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (episodesError != null) {
                    item {
                        Surface(
                            color = CarbonSurface.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = horizontalPad, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Could not load episodes", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    Text(episodesError, color = TextSecondary, fontSize = 12.sp, maxLines = 2)
                                }
                                Spacer(Modifier.width(16.dp))
                                ExpressiveFocusButton(
                                    text = "Retry",
                                    icon = Icons.Default.Refresh,
                                    primary = true,
                                    onClick = onRetryEpisodes,
                                    modifier = Modifier
                                        .focusRequester(retryEpisodesFocus)
                                        .focusProperties {
                                            up = if (seasons.size > 1) firstSeasonFocus else playFocus
                                        }
                                )
                            }
                        }
                    }
                } else if (episodes.isEmpty()) {
                    item {
                        Text(
                            text = "No episodes found for this season.",
                            color = TextSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(horizontal = horizontalPad, vertical = 12.dp)
                        )
                    }
                } else {
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            itemsIndexed(episodes, key = { idx, ep -> "${ep.id}-$idx" }) { idx, ep ->
                                val nextEp = if (idx + 1 < episodes.size) episodes[idx + 1] else null
                                val runtimeMin = if (ep.runtimeSeconds >= 60L) "${ep.runtimeSeconds / 60L}m" else null
                                val epCardShape = RoundedCornerShape(18.dp)

                                Surface(
                                    color = CarbonSurface.copy(alpha = 0.92f),
                                    shape = epCardShape,
                                    border = BorderStroke(1.dp, HairlineBorder),
                                    modifier = Modifier
                                        .width(292.dp)
                                        .then(if (idx == 0) Modifier.focusRequester(firstEpisodeFocus) else Modifier)
                                        .focusProperties {
                                            up = if (seasons.size > 1) firstSeasonFocus else playFocus
                                            if (cast.isNotEmpty()) down = firstCastFocus
                                        }
                                        .bouncyClickable(
                                            scaleDown = 0.97f,
                                            focusShape = epCardShape,
                                            focusScale = 1.045f,
                                            onFocused = { focusedEpisode = ep }
                                        ) { onPlay(ep, nextEp, false) }
                                ) {
                                    Column {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(16f / 9f)
                                                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                                        ) {
                                            CinemaArtwork(
                                                url = ep.backdropUrl.ifBlank { ep.posterUrl.ifBlank { item.backdropUrl } },
                                                contentDescription = ep.name,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.verticalGradient(
                                                            colors = listOf(Color.Transparent, ObsidianBg.copy(alpha = 0.72f))
                                                        )
                                                    )
                                            )
                                            Surface(
                                                color = ObsidianBg.copy(alpha = 0.85f),
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(10.dp)
                                            ) {
                                                Text(
                                                    text = "E${ep.episodeNumber ?: (idx + 1)}",
                                                    color = ElectricCyan,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                            if (ep.isPlayed) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(10.dp)
                                                        .size(24.dp)
                                                        .clip(CircleShape)
                                                        .background(ObsidianBg.copy(alpha = 0.85f))
                                                        .border(1.dp, ElectricCyan, CircleShape),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(Icons.Default.Check, contentDescription = "Watched", tint = ElectricCyan, modifier = Modifier.size(14.dp))
                                                }
                                            }
                                            if (runtimeMin != null) {
                                                Surface(
                                                    color = ObsidianBg.copy(alpha = 0.82f),
                                                    shape = RoundedCornerShape(7.dp),
                                                    modifier = Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .padding(10.dp)
                                                ) {
                                                    Text(
                                                        text = runtimeMin,
                                                        color = TextPrimary,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                            val pct = (ep.playedPercentage / 100.0).toFloat().coerceIn(0f, 1f)
                                            if (pct > 0.02f && pct < 0.96f) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomCenter)
                                                        .fillMaxWidth()
                                                        .height(4.dp)
                                                        .background(Color.White.copy(alpha = 0.22f))
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth(pct)
                                                            .height(4.dp)
                                                            .background(ElectricCyan)
                                                    )
                                                }
                                            }
                                        }

                                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                                            Text(
                                                text = ep.name,
                                                color = TextPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val epSpec = listOfNotNull(ep.resolutionLabel, ep.hdrLabel, ep.audioLabel).joinToString(" · ")
                                            if (epSpec.isNotBlank()) {
                                                Text(
                                                    text = epSpec,
                                                    color = ElectricCyan.copy(alpha = 0.85f),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(top = 3.dp)
                                                )
                                            }
                                            if (!ep.overview.isNullOrBlank()) {
                                                Text(
                                                    text = ep.overview!!,
                                                    color = TextSecondary,
                                                    fontSize = 12.sp,
                                                    lineHeight = 16.sp,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(top = 5.dp)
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

            if (cast.isNotEmpty()) {
                item {
                    Text(
                        text = "Cast & Crew",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        modifier = Modifier.padding(start = horizontalPad, end = horizontalPad, top = 20.dp, bottom = 10.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(cast) { idx, person ->
                            val castShape = RoundedCornerShape(14.dp)
                            Surface(
                                color = CarbonSurface.copy(alpha = 0.9f),
                                shape = castShape,
                                border = BorderStroke(1.dp, HairlineBorder),
                                modifier = Modifier
                                    .then(if (idx == 0) Modifier.focusRequester(firstCastFocus) else Modifier)
                                    .focusProperties {
                                        up = when {
                                            item.type == "Series" && episodes.isNotEmpty() -> firstEpisodeFocus
                                            item.type == "Series" && seasons.size > 1 -> firstSeasonFocus
                                            else -> playFocus
                                        }
                                    }
                                    .bouncyClickable(
                                        scaleDown = 0.98f,
                                        focusShape = castShape,
                                        focusScale = 1.04f
                                    ) { onSelectCastPerson(person) }
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)) {
                                    Text(person.name, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text(person.role ?: person.type ?: "Cast", color = TextSecondary, fontSize = 11.5.sp)
                                }
                            }
                        }
                    }
                }
            }

            if (similarItems.isNotEmpty()) {
                item {
                    Text(
                        text = "More Like This",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        modifier = Modifier.padding(start = horizontalPad, end = horizontalPad, top = 22.dp, bottom = 10.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(similarItems, key = { "sim-tv-${it.id}" }) { sim ->
                            ModernPosterCard(
                                item = sim,
                                modifier = Modifier.width(142.dp),
                                onClick = { onSelectItem(sim) }
                            )
                        }
                    }
                }
            }
        }

        externalStatusNote?.let { note ->
            Surface(
                color = CarbonElevated.copy(alpha = 0.94f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = note,
                    color = TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun DetailMobileLayout(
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
    onSelectItem: (UnifiedMediaItem) -> Unit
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
                        if (episodes.isNotEmpty() && onStartSeasonDownload != null) {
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
                                            "Download Season ($remainingToDownload)"
                                        } else {
                                            "Season Downloaded"
                                        },
                                        color = if (remainingToDownload > 0) CinemaAmber else ElectricCyan,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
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
                            Spacer(Modifier.width(8.dp))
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
private fun DetailCastFilmographyDialog(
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
private fun DetailCompactActionItem(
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
