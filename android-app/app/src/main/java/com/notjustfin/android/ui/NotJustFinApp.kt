package com.notjustfin.android.ui

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import com.notjustfin.android.cast.CastConnectionState
import com.notjustfin.android.cast.NotJustFinCastManager
import com.notjustfin.android.data.AppSourceMode
import com.notjustfin.android.data.MediaOrigin
import com.notjustfin.android.data.OfflineDownloadManager
import com.notjustfin.android.data.ServerSession
import com.notjustfin.android.data.UnifiedMediaItem
import com.notjustfin.android.smb.OfflineDownloadRecord
import com.notjustfin.android.tv.LocalIsTv
import com.notjustfin.android.ui.theme.CinemaAmber
import com.notjustfin.android.ui.theme.ObsidianBg
import com.notjustfin.android.viewmodel.ActivePlayback
import com.notjustfin.android.viewmodel.NavTab
import com.notjustfin.android.viewmodel.NotJustFinViewModel
import com.notjustfin.android.viewmodel.SourceFilter

private sealed interface AppRoute {
    data object Onboarding : AppRoute
    data class ConnectJellyfin(val mode: AppSourceMode) : AppRoute
    data class SmbSetup(val mode: AppSourceMode) : AppRoute
    data class Main(val mode: AppSourceMode, val session: ServerSession?) : AppRoute
    data class CollectionDetail(val session: ServerSession?, val collection: UnifiedMediaItem) : AppRoute
    data object Downloads : AppRoute
    data class Detail(val mode: AppSourceMode, val session: ServerSession?, val item: UnifiedMediaItem) : AppRoute
    data class Player(val session: ServerSession?, val playback: ActivePlayback) : AppRoute
}

@Composable
fun NotJustFinApp(
    deepLinkPlayItemId: String? = null,
    onConsumeDeepLink: () -> Unit = {},
    openDownloadsRequested: Boolean = false,
    onConsumeOpenDownloads: () -> Unit = {},
    openCastRemoteRequested: Boolean = false,
    onConsumeOpenCastRemote: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {},
    vm: NotJustFinViewModel = viewModel()
) {
    val context = LocalContext.current
    val isTv = LocalIsTv.current
    val state by vm.uiState.collectAsState()
    val offlineDownloads by vm.offlineDownloads.collectAsState()
    val castState by NotJustFinCastManager.state.collectAsState()

    var showSettingsDialog by remember { mutableStateOf(false) }
    var showPreferencesDialog by remember { mutableStateOf(false) }
    var showCastPicker by remember { mutableStateOf(false) }
    var showCastRemote by remember { mutableStateOf(false) }
    var pendingCastTitle by remember { mutableStateOf<String?>(null) }
    var notificationPromptedOnce by remember { mutableStateOf(false) }
    var pendingExportIncludePasswords by remember { mutableStateOf(false) }
    var backupStatusMessage by remember { mutableStateOf<String?>(null) }
    val appScope = rememberCoroutineScope()

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        appScope.launch {
            runCatching {
                val json = vm.exportBackupJson(includeSmbPasswords = pendingExportIncludePasswords)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not write to selected file")
                }
            }.onSuccess {
                backupStatusMessage = "Backup exported successfully."
            }.onFailure { err ->
                if (err is CancellationException) throw err
                backupStatusMessage = "Export failed: ${err.message ?: "unknown error"}"
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        appScope.launch {
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("Could not read selected file")
                }
                vm.importBackupJson(raw).getOrThrow()
            }.onSuccess { summary ->
                backupStatusMessage = "Restored ${summary.sharesRestored} share(s), ${summary.mediaRecordsRestored} item(s), ${summary.seriesTrackPrefsRestored} show track pref(s)."
            }.onFailure { err ->
                if (err is CancellationException) throw err
                backupStatusMessage = "Import failed: ${err.message ?: "invalid backup file"}"
            }
        }
    }

    // Initialize Google Cast SDK safely on mobile/tablets (automatically disabled on Android TV & non-GMS devices)
    LaunchedEffect(isTv) {
        NotJustFinCastManager.initialize(
            context = context,
            isTv = isTv,
            onProgressSync = { item, posMs, _ ->
                vm.reportExternalPlaybackProgress(item, posMs)
            }
        )
    }

    // Handle tapping a completed offline download notification
    LaunchedEffect(openDownloadsRequested) {
        if (openDownloadsRequested) {
            vm.setShowDownloads(true)
            onConsumeOpenDownloads()
        }
    }

    // Handle tapping an active Cast notification
    LaunchedEffect(openCastRemoteRequested, castState.connectionState) {
        if (openCastRemoteRequested) {
            if (castState.connectionState == CastConnectionState.CONNECTED) {
                showCastRemote = true
            } else if (castState.isCastAvailable) {
                showCastPicker = true
            }
            onConsumeOpenCastRemote()
        }
    }

    // Auto-open Expanded Cast Remote once a queued video starts loading on a newly connected Chromecast
    LaunchedEffect(castState.connectionState, castState.activeItem?.id, castState.isLoadingMedia) {
        if (castState.connectionState == CastConnectionState.CONNECTED &&
            castState.activeItem != null &&
            pendingCastTitle != null
        ) {
            pendingCastTitle = null
            showCastPicker = false
            showCastRemote = true
        }
    }

    // Keep Android TV & Google TV "Play Next" home screen row synced with Continue Watching & Next Up
    LaunchedEffect(isTv, state.resumeItems, state.nextUpItems) {
        vm.syncTvWatchNext(isTv)
    }

    // Resolve incoming Google TV Play Next deep links (notjustfin://play?id=...)
    LaunchedEffect(
        deepLinkPlayItemId,
        state.sourceMode,
        state.session,
        state.resumeItems,
        state.nextUpItems,
        state.libraryItems,
        state.loading
    ) {
        val targetId = deepLinkPlayItemId ?: return@LaunchedEffect
        vm.resolveDeepLink(targetId, onConsumeDeepLink)
    }

    if (state.isInitializing) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = CinemaAmber)
        }
        return
    }

    val activeMode = state.sourceMode
    val activeSession = state.session

    val currentRoute: AppRoute = when {
        activeMode == null -> AppRoute.Onboarding
        state.activePlayback != null -> AppRoute.Player(activeSession, state.activePlayback!!)
        state.addingNewAccount -> AppRoute.ConnectJellyfin(activeMode)
        state.showDownloadsScreen -> AppRoute.Downloads
        state.selectedItem != null -> AppRoute.Detail(activeMode, activeSession, state.selectedItem!!)
        state.selectedCollection != null -> AppRoute.CollectionDetail(activeSession, state.selectedCollection!!)
        (activeMode == AppSourceMode.JELLYFIN || (activeMode == AppSourceMode.BOTH && !state.jellyfinSetupSkipped)) && activeSession == null ->
            AppRoute.ConnectJellyfin(activeMode)
        (activeMode == AppSourceMode.SMB || activeMode == AppSourceMode.BOTH) && !state.smbSetupDismissed && state.smbShares.isEmpty() ->
            AppRoute.SmbSetup(activeMode)
        else -> AppRoute.Main(activeMode, activeSession)
    }

    val activity = remember(context) { context.findActivity() }
    val isInPlayerRoute = currentRoute is AppRoute.Player

    // Safety net: ensure non-player screens always have portrait (phones) / normal system bars restored
    LaunchedEffect(isInPlayerRoute, isTv, activity) {
        if (!isInPlayerRoute) {
            restoreNonPlayerWindow(activity, isTv)
        }
    }

    // Ask Android 13+ notification permission gracefully once the user reaches the main mobile library
    LaunchedEffect(currentRoute is AppRoute.Main, isTv) {
        if (!isTv && currentRoute is AppRoute.Main && !notificationPromptedOnce) {
            notificationPromptedOnce = true
            onRequestNotificationPermission()
        }
    }

    fun openCastPickerOrRemote() {
        onRequestNotificationPermission()
        if (castState.connectionState == CastConnectionState.CONNECTED && castState.activeItem != null) {
            showCastRemote = true
        } else {
            showCastPicker = true
        }
    }

    fun castMediaItem(item: UnifiedMediaItem, startPositionMs: Long = item.playbackPositionSeconds * 1000L) {
        onRequestNotificationPermission()
        val offlineRec = OfflineDownloadManager.getCompletedDownload(item.id)
        val castableItem = if (offlineRec != null) {
            OfflineDownloadManager.toPlayableMediaItem(offlineRec)
        } else {
            item
        }
        if (castState.connectionState == CastConnectionState.CONNECTED) {
            NotJustFinCastManager.castMediaItem(context, castableItem, activeSession, startPositionMs)
            showCastRemote = true
        } else {
            pendingCastTitle = castableItem.name
            NotJustFinCastManager.queuePendingItem(castableItem, activeSession, startPositionMs)
            showCastPicker = true
        }
    }

    val downloadBadgeCount = remember(offlineDownloads) {
        offlineDownloads.values.count {
            it.status == OfflineDownloadRecord.STATUS_DOWNLOADING ||
                it.status == OfflineDownloadRecord.STATUS_COMPLETED
        }
    }

    AnimatedContent(
        targetState = currentRoute,
        contentKey = { route ->
            when (route) {
                is AppRoute.Player -> "player"
                is AppRoute.Detail -> "detail:${route.item.id}"
                else -> route
            }
        },
        transitionSpec = {
            when {
                // Immediately unmount PlayerScreen on exit so native SurfaceView / MPV teardown
                // never overlaps with a 200ms fadeOut while orientation rotates back to portrait.
                initialState is AppRoute.Player ->
                    fadeIn(tween(140)) togetherWith ExitTransition.None
                targetState is AppRoute.Player ->
                    fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                targetState is AppRoute.Detail || targetState is AppRoute.CollectionDetail || targetState is AppRoute.Downloads ->
                    (fadeIn(tween(240)) + slideInVertically(tween(260)) { it / 10 }) togetherWith fadeOut(tween(180))
                initialState is AppRoute.Detail || initialState is AppRoute.CollectionDetail || initialState is AppRoute.Downloads ->
                    fadeIn(tween(200)) togetherWith (fadeOut(tween(220)) + slideOutVertically(tween(220)) { it / 12 })
                else -> fadeIn(tween(220)) togetherWith fadeOut(tween(180))
            }
        },
        label = "appRouteTransition"
    ) { route ->
        when (route) {
            AppRoute.Onboarding -> SourceModeOnboardingScreen(
                onSelectMode = vm::selectSourceMode
            )

            is AppRoute.ConnectJellyfin -> {
                BackHandler {
                    if (state.addingNewAccount) vm.cancelAddNewAccount() else vm.clearSourceMode()
                }
                ConnectServerScreen(
                    sessionManager = vm.sessionManager,
                    canSkipToSmb = !state.addingNewAccount && route.mode == AppSourceMode.BOTH,
                    onChangeMode = {
                        if (state.addingNewAccount) vm.cancelAddNewAccount() else vm.clearSourceMode()
                    },
                    onSkipToSmb = vm::skipJellyfinToSmb,
                    onConnected = vm::onJellyfinConnected
                )
            }

            is AppRoute.SmbSetup -> SmbFoldersAndManagerScreen(
                shares = state.smbShares,
                indexedFolders = state.indexedFolders,
                scrapeProgress = state.scrapeProgress,
                smbDb = vm.smbDb,
                isSetupFlow = true,
                onAddOrUpdateShare = vm::upsertSmbShare,
                onDeleteShare = vm::deleteSmbShare,
                onIndexAndScrapeFolder = vm::triggerScrapeFolder,
                onRemoveIndexedFolder = vm::removeIndexedFolder,
                onRescanAll = vm::triggerRescanAllSmb,
                onPlayRawVideo = { video -> vm.startPlayback(video) },
                onFinishSetup = vm::finishSmbSetup,
                onOpenSettings = vm::clearSourceMode
            )

            is AppRoute.Player -> PlayerScreen(
                jellyfinSession = route.session,
                smbDb = vm.smbDb,
                smbShares = state.smbShares,
                initialItem = route.playback.item,
                nextEpisode = route.playback.nextEpisode,
                startFromBeginning = route.playback.startFromBeginning,
                playbackPreferences = state.playbackPreferences,
                onUpdatePreferences = vm::updatePlaybackPreferences,
                onPlayNext = vm::playNextEpisode,
                onPlaybackCompleted = vm::completePlayback,
                onExternalPlaybackProgress = vm::reportExternalPlaybackProgress,
                isCastAvailable = !isTv && castState.isCastAvailable,
                isCastConnected = castState.connectionState == CastConnectionState.CONNECTED,
                onCastCurrentPlayback = { item, posMs -> castMediaItem(item, posMs) },
                onGetSeriesTrackMemory = vm::getSeriesTrackMemory,
                onSaveSeriesTrackMemory = vm::saveSeriesTrackMemory,
                onBack = vm::exitPlayback
            )

            is AppRoute.CollectionDetail -> {
                BackHandler { vm.selectCollection(null) }
                CollectionDetailScreen(
                    jellyfinSession = route.session,
                    collection = route.collection,
                    onBack = { vm.selectCollection(null) },
                    onSelectItem = vm::selectItem
                )
            }

            AppRoute.Downloads -> {
                BackHandler { vm.setShowDownloads(false) }
                Box(modifier = Modifier.fillMaxSize()) {
                    DownloadsScreen(
                        downloads = offlineDownloads,
                        onBack = { vm.setShowDownloads(false) },
                        onPlayOffline = { rec -> vm.startPlayback(OfflineDownloadManager.toPlayableMediaItem(rec)) },
                        onDeleteOrCancel = { id -> OfflineDownloadManager.cancelOrDeleteDownload(context, id) }
                    )
                    if (!isTv) {
                        CastMiniControllerBar(
                            castState = castState,
                            onOpenRemote = {
                                if (castState.activeItem != null) showCastRemote = true
                                else showCastPicker = true
                            },
                            onTogglePlayPause = { NotJustFinCastManager.togglePlayPause() },
                            onDisconnect = { NotJustFinCastManager.disconnect(stopCasting = true) },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(bottom = 14.dp)
                        )
                    }
                }
            }

            is AppRoute.Detail -> {
                BackHandler { vm.selectItem(null) }
                Box(modifier = Modifier.fillMaxSize()) {
                    DetailScreen(
                        jellyfinSession = route.session,
                        smbDb = vm.smbDb,
                        initialItem = route.item,
                        offlineDownloads = offlineDownloads,
                        onStartDownload = { target ->
                            onRequestNotificationPermission()
                            val blockedMsg = OfflineDownloadManager.startDownloadChecked(
                                context = context,
                                item = target,
                                jellyfinSession = route.session,
                                wifiOnly = state.playbackPreferences.downloadWifiOnly
                            )
                            if (blockedMsg != null) {
                                Toast.makeText(context, blockedMsg, Toast.LENGTH_LONG).show()
                            }
                        },
                        onStartSeasonDownload = { seasonEpisodes ->
                            onRequestNotificationPermission()
                            val (queued, err) = OfflineDownloadManager.startSeasonDownloads(
                                context = context,
                                episodes = seasonEpisodes,
                                jellyfinSession = route.session,
                                wifiOnly = state.playbackPreferences.downloadWifiOnly
                            )
                            err ?: "Downloading $queued episode(s) in background"
                        },
                        onCancelOrDeleteDownload = { id -> OfflineDownloadManager.cancelOrDeleteDownload(context, id) },
                        onBack = { vm.selectItem(null) },
                        onPlay = { itemToPlay, nextEp, fromStart -> vm.startPlayback(itemToPlay, nextEp, fromStart) },
                        onExternalPlaybackProgress = vm::reportExternalPlaybackProgress,
                        onLoadSimilarItems = vm::loadSimilarItems,
                        onLoadCastFilmography = vm::loadCastFilmography,
                        onSelectItem = vm::selectItem,
                        castState = castState,
                        onOpenCastPicker = ::openCastPickerOrRemote,
                        onCastItem = { target -> castMediaItem(target) },
                        onMetadataUpdated = { vm.onSmbMetadataUpdated(route.item) }
                    )
                    if (!isTv) {
                        CastMiniControllerBar(
                            castState = castState,
                            onOpenRemote = {
                                if (castState.activeItem != null) showCastRemote = true
                                else showCastPicker = true
                            },
                            onTogglePlayPause = { NotJustFinCastManager.togglePlayPause() },
                            onDisconnect = { NotJustFinCastManager.disconnect(stopCasting = true) },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(bottom = 14.dp)
                        )
                    }
                }
            }

            is AppRoute.Main -> {
                val mode = route.mode
                val hasSmb = mode == AppSourceMode.SMB || mode == AppSourceMode.BOTH
                val hasBoth = mode == AppSourceMode.BOTH
                val effectiveFilter = if (hasBoth) state.sourceFilter else SourceFilter.ALL

                val filteredResume = remember(state.resumeItems, effectiveFilter) {
                    state.resumeItems.filterByOrigin(effectiveFilter)
                }
                val filteredNextUp = remember(state.nextUpItems, effectiveFilter) {
                    state.nextUpItems.filterByOrigin(effectiveFilter)
                }
                val filteredLibrary = remember(state.libraryItems, effectiveFilter) {
                    state.libraryItems.filterByOrigin(effectiveFilter)
                }

                val dockDestinations = remember(hasSmb) {
                    if (hasSmb) {
                        listOf(
                            DockDestination(NavTab.Home.id, NavTab.Home.label, Icons.Default.Home),
                            DockDestination(NavTab.Movies.id, NavTab.Movies.label, Icons.Default.Movie),
                            DockDestination(NavTab.Series.id, NavTab.Series.label, Icons.Default.Tv),
                            DockDestination(NavTab.Folders.id, NavTab.Folders.label, Icons.Default.Folder),
                            DockDestination(NavTab.Search.id, NavTab.Search.label, Icons.Default.Search)
                        )
                    } else {
                        listOf(
                            DockDestination(NavTab.Home.id, NavTab.Home.label, Icons.Default.Home),
                            DockDestination(NavTab.Movies.id, NavTab.Movies.label, Icons.Default.Movie),
                            DockDestination(NavTab.Series.id, NavTab.Series.label, Icons.Default.Tv),
                            DockDestination(NavTab.MyList.id, NavTab.MyList.label, Icons.Default.Bookmark),
                            DockDestination(NavTab.Search.id, NavTab.Search.label, Icons.Default.Search)
                        )
                    }
                }

                val railFocusRequester = remember { FocusRequester() }
                val contentFocusRequester = remember { FocusRequester() }
                val navScope = rememberCoroutineScope()

                // On TV, pressing Back from secondary tabs opens the sidebar / returns to Home instead of abruptly exiting
                BackHandler(enabled = isTv && state.activeTab != NavTab.Home) {
                    vm.selectTab(NavTab.Home)
                }

                val mainContent: @Composable (Modifier) -> Unit = { contentModifier ->
                    Box(
                        modifier = contentModifier
                            .fillMaxSize()
                            .background(ObsidianBg)
                    ) {
                        if (state.loading && state.activeTab != NavTab.Folders) {
                            HomeSkeletonLoader()
                        } else if (state.loadError != null && filteredLibrary.isEmpty() && state.activeTab != NavTab.Folders) {
                            ErrorEmptyState(
                                message = state.loadError!!,
                                onRetry = vm::refreshLibrary,
                                onSwitchServer = { showSettingsDialog = true },
                                downloadBadgeCount = downloadBadgeCount,
                                onOpenDownloads = { vm.setShowDownloads(true) },
                                contentFocusRequester = contentFocusRequester,
                                railFocusRequester = if (isTv) railFocusRequester else null
                            )
                        } else {
                            AnimatedContent(
                                targetState = state.activeTab,
                                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                                label = "tabCrossfade"
                            ) { tab ->
                                when (tab) {
                                    NavTab.Home -> HomeScreen(
                                        hasBothSources = hasBoth,
                                        hasSmb = hasSmb,
                                        sourceFilter = state.sourceFilter,
                                        onSourceFilterChange = vm::setSourceFilter,
                                        scrapeProgress = state.scrapeProgress,
                                        resumeItems = filteredResume,
                                        nextUpItems = filteredNextUp,
                                        libraryItems = filteredLibrary,
                                        collections = if (effectiveFilter == SourceFilter.SMB) emptyList() else state.collections,
                                        downloadBadgeCount = downloadBadgeCount,
                                        isRefreshing = state.isRefreshing,
                                        isOfflineNetwork = state.isOfflineNetwork,
                                        loadError = state.loadError,
                                        onSelect = vm::selectItem,
                                        onSelectCollection = vm::selectCollection,
                                        onPlay = { vm.startPlayback(it) },
                                        onMarkContinueWatchingPlayed = vm::markContinueWatchingPlayed,
                                        onRemoveFromContinueWatching = vm::removeFromContinueWatching,
                                        onOpenParentSeries = vm::openParentSeries,
                                        onOpenFolders = { vm.selectTab(NavTab.Folders) },
                                        onOpenDownloads = { vm.setShowDownloads(true) },
                                        onRefresh = {
                                            vm.refreshLibrary()
                                            if (hasSmb && !state.scrapeProgress.isRunning) {
                                                vm.triggerRescanAllSmb()
                                            }
                                        },
                                        onOpenAccount = { showSettingsDialog = true },
                                        castState = castState,
                                        onOpenCastPicker = ::openCastPickerOrRemote,
                                        railFocusRequester = if (isTv) railFocusRequester else null,
                                        contentFocusRequester = if (isTv) contentFocusRequester else null
                                    )

                                    NavTab.Folders -> SmbFoldersAndManagerScreen(
                                        shares = state.smbShares,
                                        indexedFolders = state.indexedFolders,
                                        scrapeProgress = state.scrapeProgress,
                                        smbDb = vm.smbDb,
                                        isSetupFlow = false,
                                        onAddOrUpdateShare = vm::upsertSmbShare,
                                        onDeleteShare = vm::deleteSmbShare,
                                        onIndexAndScrapeFolder = vm::triggerScrapeFolder,
                                        onRemoveIndexedFolder = vm::removeIndexedFolder,
                                        onRescanAll = vm::triggerRescanAllSmb,
                                        onPlayRawVideo = { video -> vm.startPlayback(video) },
                                        railFocusRequester = if (isTv) railFocusRequester else null,
                                        contentFocusRequester = if (isTv) contentFocusRequester else null
                                    )

                                    else -> BrowseScreen(
                                        tab = tab,
                                        libraryItems = filteredLibrary,
                                        searchQuery = state.searchQuery,
                                        downloadBadgeCount = downloadBadgeCount,
                                        downloadedIds = offlineDownloads.values
                                            .filter { it.status == OfflineDownloadRecord.STATUS_COMPLETED }
                                            .mapTo(mutableSetOf()) { it.itemId },
                                        isRefreshing = state.isRefreshing,
                                        isOfflineNetwork = state.isOfflineNetwork,
                                        loadError = state.loadError,
                                        onRefresh = vm::refreshLibrary,
                                        onSearchQueryChange = vm::setSearchQuery,
                                        onSelect = vm::selectItem,
                                        onOpenDownloads = { vm.setShowDownloads(true) },
                                        onOpenAccount = { showSettingsDialog = true },
                                        castState = castState,
                                        onOpenCastPicker = ::openCastPickerOrRemote,
                                        railFocusRequester = if (isTv) railFocusRequester else null,
                                        contentFocusRequester = if (isTv) contentFocusRequester else null
                                    )
                                }
                            }
                        }

                        if (!isTv) {
                            CastMiniControllerBar(
                                castState = castState,
                                onOpenRemote = {
                                    if (castState.activeItem != null) showCastRemote = true
                                    else showCastPicker = true
                                },
                                onTogglePlayPause = { NotJustFinCastManager.togglePlayPause() },
                                onDisconnect = { NotJustFinCastManager.disconnect(stopCasting = true) },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(bottom = 86.dp)
                            )
                            FloatingGlassDock(
                                destinations = dockDestinations,
                                selectedId = state.activeTab.id,
                                onSelect = { id ->
                                    vm.selectTab(NavTab.entries.firstOrNull { it.id == id } ?: NavTab.Home)
                                },
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                    }
                }

                if (isTv) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ObsidianBg)
                    ) {
                        TvNavigationRail(
                            destinations = dockDestinations,
                            selectedId = state.activeTab.id,
                            onSelect = { id ->
                                val nextTab = NavTab.entries.firstOrNull { it.id == id } ?: NavTab.Home
                                vm.selectTab(nextTab)
                                navScope.launch {
                                    delay(120)
                                    runCatching { contentFocusRequester.requestFocus() }
                                }
                            },
                            onRefresh = {
                                vm.refreshLibrary()
                                if (hasSmb && !state.scrapeProgress.isRunning) {
                                    vm.triggerRescanAllSmb()
                                }
                            },
                            onOpenAccount = { showSettingsDialog = true },
                            activeRailFocusRequester = railFocusRequester,
                            contentFocusRequester = contentFocusRequester
                        )
                        mainContent(Modifier.weight(1f))
                    }
                } else {
                    mainContent(Modifier)
                }
            }
        }
    }

    if (showSettingsDialog) {
        SourcesAndAccountDialog(
            isTv = isTv,
            sourceMode = state.sourceMode,
            savedSessions = state.savedSessions,
            activeSession = activeSession,
            smbShareCount = state.smbShares.size,
            indexedFolderCount = state.indexedFolders.size,
            playbackPreferences = state.playbackPreferences,
            offlineDownloads = offlineDownloads,
            availableUpdate = state.availableUpdate,
            checkingUpdate = state.checkingUpdate,
            updateStatusNote = state.updateStatusNote,
            onSelectSourceMode = { m ->
                vm.switchSourceModeFromSettings(m)
                showSettingsDialog = false
            },
            onAddAccount = {
                showSettingsDialog = false
                vm.startAddNewAccount()
            },
            onSwitchProfile = { key ->
                vm.switchProfile(key)
                showSettingsDialog = false
            },
            onRemoveProfile = vm::removeProfile,
            onOpenPreferences = {
                showSettingsDialog = false
                showPreferencesDialog = true
            },
            onOpenDownloads = {
                showSettingsDialog = false
                vm.setShowDownloads(true)
            },
            onCheckOrOpenUpdate = {
                vm.checkForUpdateManually(onFoundOpenDialog = { showSettingsDialog = false })
            },
            backupStatusMessage = backupStatusMessage,
            onExportBackup = { includePasswords ->
                pendingExportIncludePasswords = includePasswords
                try {
                    exportBackupLauncher.launch("notjustfin-backup.json")
                } catch (_: ActivityNotFoundException) {
                    backupStatusMessage = "No file manager or document picker is available on this device."
                }
            },
            onImportBackup = {
                try {
                    importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                } catch (_: ActivityNotFoundException) {
                    backupStatusMessage = "No file manager or document picker is available on this device."
                }
            },
            onDismiss = {
                backupStatusMessage = null
                showSettingsDialog = false
            }
        )
    }

    if (showPreferencesDialog) {
        PlaybackPreferencesDialog(
            prefs = state.playbackPreferences,
            onUpdate = vm::updatePlaybackPreferences,
            onDismiss = { showPreferencesDialog = false }
        )
    }

    if (state.showUpdateDialog && state.availableUpdate != null) {
        AppUpdateDialog(
            release = state.availableUpdate!!,
            updateProgress = state.updateProgress,
            installLaunchStatus = state.installLaunchStatus,
            onPrimaryAction = { vm.downloadOrInstallUpdate(context) },
            onBypassSignatureInstall = { vm.bypassSignatureAndInstall(context) },
            onDismiss = vm::dismissUpdateDialog
        )
    }

    if (!isTv && showCastPicker && castState.isCastAvailable) {
        CastDevicePickerSheet(
            castState = castState,
            pendingTitle = pendingCastTitle,
            onSelectDevice = { routeId -> NotJustFinCastManager.selectDevice(routeId) },
            onOpenRemote = { showCastRemote = true },
            onDisconnect = {
                pendingCastTitle = null
                NotJustFinCastManager.disconnect(stopCasting = true)
            },
            onDismiss = { showCastPicker = false }
        )
    }

    if (!isTv && showCastRemote && castState.isCastAvailable) {
        CastExpandedRemoteSheet(
            castState = castState,
            onResumeOnPhone = {
                val activeCast = castState.activeItem
                val resumeMs = NotJustFinCastManager.currentPositionMs()
                NotJustFinCastManager.disconnect(stopCasting = true)
                if (activeCast != null) {
                    val resumeItem = activeCast.copy(
                        playbackPositionSeconds = (resumeMs / 1000L).coerceAtLeast(0L)
                    )
                    vm.startPlayback(resumeItem, startFromBeginning = false)
                }
            },
            onStopCasting = {
                pendingCastTitle = null
                NotJustFinCastManager.disconnect(stopCasting = true)
            },
            onDismiss = { showCastRemote = false }
        )
    }
}

private fun List<UnifiedMediaItem>.filterByOrigin(filter: SourceFilter): List<UnifiedMediaItem> {
    return when (filter) {
        SourceFilter.ALL -> this
        SourceFilter.JELLYFIN -> filter { it.origin == MediaOrigin.JELLYFIN }
        SourceFilter.SMB -> filter { it.origin == MediaOrigin.SMB }
    }
}
