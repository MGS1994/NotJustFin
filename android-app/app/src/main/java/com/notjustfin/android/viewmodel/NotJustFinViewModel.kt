package com.notjustfin.android.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notjustfin.android.BuildConfig
import com.notjustfin.android.data.AppReleaseInfo
import com.notjustfin.android.data.AppSourceMode
import com.notjustfin.android.data.AppUpdater
import com.notjustfin.android.data.DeviceCodePrompt
import com.notjustfin.android.data.DevicePollOutcome
import com.notjustfin.android.data.ExternalMediaUriHelper
import com.notjustfin.android.data.InstallLaunchStatus
import com.notjustfin.android.data.JellyfinClient
import com.notjustfin.android.data.JellyfinItem
import com.notjustfin.android.data.MediaOrigin
import com.notjustfin.android.data.NetworkConnectivityHelper
import com.notjustfin.android.data.OfflineDownloadManager
import com.notjustfin.android.data.PersonInfo
import com.notjustfin.android.data.PlaybackPreferences
import com.notjustfin.android.data.PlaybackProgressPayload
import com.notjustfin.android.data.BackupJellyfinServer
import com.notjustfin.android.data.NotJustFinBackupCodec
import com.notjustfin.android.data.NotJustFinBackupImportSummary
import com.notjustfin.android.data.ScrobbleManager
import com.notjustfin.android.data.ScrobbleServiceSession
import com.notjustfin.android.data.SeriesTrackPreference
import com.notjustfin.android.data.ServerSession
import com.notjustfin.android.data.SessionManager
import com.notjustfin.android.data.SimilarMediaScorer
import com.notjustfin.android.data.SmbBackupMergePlanner
import com.notjustfin.android.data.SmbPruneDiff
import com.notjustfin.android.data.SmbShareConfig
import com.notjustfin.android.data.SyncPlayManager
import com.notjustfin.android.data.SyncPlayRemoteEvent
import com.notjustfin.android.data.SyncPlayUiState
import com.notjustfin.android.data.UnifiedMediaItem
import com.notjustfin.android.data.UnifiedMediaMapper
import com.notjustfin.android.data.UpdateDownloadProgress
import com.notjustfin.android.data.WatchSyncCodec
import com.notjustfin.android.data.WatchSyncEntry
import com.notjustfin.android.player.PlaybackPersistenceCoordinator
import com.notjustfin.android.smb.IndexedSmbFolder
import com.notjustfin.android.smb.OfflineDownloadRecord
import com.notjustfin.android.smb.SmbCatalogDatabase
import com.notjustfin.android.smb.SmbClientManager
import com.notjustfin.android.smb.SmbLibraryScraper
import com.notjustfin.android.smb.SmbScrapeProgress
import com.notjustfin.android.tv.TvWatchNextManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class NavTab(val id: String, val label: String) {
    Home("home", "Home"),
    Movies("movies", "Movies"),
    Series("series", "Series"),
    Folders("folders", "Folders"),
    MyList("mylist", "My List"),
    Search("search", "Search")
}

enum class SourceFilter(val label: String) {
    ALL("All"),
    JELLYFIN("Jellyfin"),
    SMB("SMB")
}

data class ActivePlayback(
    val item: UnifiedMediaItem,
    val nextEpisode: UnifiedMediaItem? = null,
    val startFromBeginning: Boolean = false,
    val startPositionMsOverride: Long? = null
)

data class ScrobblePairingUiState(
    val service: String = "", // "trakt" or "simkl"
    val prompt: DeviceCodePrompt? = null,
    val isRequestingCode: Boolean = false,
    val isPolling: Boolean = false,
    val error: String? = null
)

data class NotJustFinUiState(
    val isInitializing: Boolean = true,
    val sourceMode: AppSourceMode? = null,
    val savedSessions: List<ServerSession> = emptyList(),
    val session: ServerSession? = null,
    val addingNewAccount: Boolean = false,
    val playbackPreferences: PlaybackPreferences = PlaybackPreferences(),
    val smbShares: List<SmbShareConfig> = emptyList(),
    val indexedFolders: List<IndexedSmbFolder> = emptyList(),
    val smbSetupDismissed: Boolean = false,
    val jellyfinSetupSkipped: Boolean = false,
    val activeTab: NavTab = NavTab.Home,
    val sourceFilter: SourceFilter = SourceFilter.ALL,
    val resumeItems: List<UnifiedMediaItem> = emptyList(),
    val nextUpItems: List<UnifiedMediaItem> = emptyList(),
    val libraryItems: List<UnifiedMediaItem> = emptyList(),
    val collections: List<UnifiedMediaItem> = emptyList(),
    val selectedCollection: UnifiedMediaItem? = null,
    val showDownloadsScreen: Boolean = false,
    val selectedItem: UnifiedMediaItem? = null,
    val activePlayback: ActivePlayback? = null,
    val loading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isOfflineNetwork: Boolean = false,
    val loadError: String? = null,
    val externalLaunchError: String? = null,
    val searchQuery: String = "",
    val scrapeProgress: SmbScrapeProgress = SmbScrapeProgress(),
    val traktSession: ScrobbleServiceSession = ScrobbleServiceSession(),
    val simklSession: ScrobbleServiceSession = ScrobbleServiceSession(),
    val scrobblePairing: ScrobblePairingUiState? = null,
    val availableUpdate: AppReleaseInfo? = null,
    val showUpdateDialog: Boolean = false,
    val checkingUpdate: Boolean = false,
    val updateStatusNote: String? = null,
    val updateProgress: UpdateDownloadProgress = UpdateDownloadProgress(),
    val installLaunchStatus: InstallLaunchStatus? = null
)

private data class InitialSessionSnapshot(
    val sourceMode: AppSourceMode?,
    val savedSessions: List<ServerSession>,
    val session: ServerSession?,
    val playbackPreferences: PlaybackPreferences,
    val smbShares: List<SmbShareConfig>,
    val indexedFolders: List<IndexedSmbFolder>,
    val traktSession: ScrobbleServiceSession,
    val simklSession: ScrobbleServiceSession
)

class NotJustFinViewModel(application: Application) : AndroidViewModel(application) {

    val sessionManager = SessionManager(application)
    val smbDb: SmbCatalogDatabase = SmbCatalogDatabase.getInstance(application)
    val offlineDownloads: StateFlow<Map<String, OfflineDownloadRecord>> = OfflineDownloadManager.downloads
    val syncPlayState: StateFlow<SyncPlayUiState> = SyncPlayManager.state

    private val _uiState = MutableStateFlow(NotJustFinUiState())
    val uiState: StateFlow<NotJustFinUiState> = _uiState.asStateFlow()

    @Volatile
    private var itemLookupById: Map<String, UnifiedMediaItem> = emptyMap()

    private var refreshJob: Job? = null
    private var scrapeJob: Job? = null
    private var playbackJob: Job? = null
    private var pairingJob: Job? = null
    private var hasAutoBackfilled = false

    init {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                OfflineDownloadManager.initialize(application)
                InitialSessionSnapshot(
                    sourceMode = sessionManager.loadSourceMode(),
                    savedSessions = sessionManager.loadSavedSessions(),
                    session = sessionManager.loadSession(),
                    playbackPreferences = sessionManager.loadPlaybackPreferences(),
                    smbShares = sessionManager.loadSmbShares(),
                    indexedFolders = smbDb.getIndexedFolders(),
                    traktSession = sessionManager.loadTraktSession(),
                    simklSession = sessionManager.loadSimklSession()
                )
            }
            _uiState.update { state ->
                state.copy(
                    isInitializing = false,
                    sourceMode = state.sourceMode ?: loaded.sourceMode,
                    savedSessions = if (state.savedSessions.isEmpty()) loaded.savedSessions else state.savedSessions,
                    session = state.session ?: loaded.session,
                    playbackPreferences = loaded.playbackPreferences,
                    smbShares = if (state.smbShares.isEmpty()) loaded.smbShares else state.smbShares,
                    indexedFolders = if (state.indexedFolders.isEmpty()) loaded.indexedFolders else state.indexedFolders,
                    smbSetupDismissed = state.smbSetupDismissed || loaded.smbShares.isNotEmpty(),
                    traktSession = loaded.traktSession,
                    simklSession = loaded.simklSession
                )
            }
            val effectiveMode = _uiState.value.sourceMode
            maybeRunAutoBackfill(effectiveMode)
            refreshLibrary()
        }
        viewModelScope.launch {
            SyncPlayManager.remoteEvents.collect { evt ->
                if (evt is SyncPlayRemoteEvent.QueueItemChanged) {
                    handleSyncPlayQueueItem(evt.itemId, evt.startPositionMs)
                }
            }
        }
        viewModelScope.launch {
            val latest = AppUpdater.checkForUpdate()
            if (latest != null) {
                _uiState.update { it.copy(availableUpdate = latest, showUpdateDialog = true) }
            }
        }
    }

    private suspend inline fun <T> runSuspendCatching(crossinline block: suspend () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun maybeRunAutoBackfill(mode: AppSourceMode?) {
        val wantsSmb = mode == AppSourceMode.SMB || mode == AppSourceMode.BOTH
        if (wantsSmb && !hasAutoBackfilled) {
            hasAutoBackfilled = true
            viewModelScope.launch {
                runSuspendCatching {
                    val updated = SmbLibraryScraper.backfillMissingMetadata(
                        db = smbDb,
                        onProgress = { prog -> _uiState.update { it.copy(scrapeProgress = prog) } }
                    )
                    if (updated > 0) {
                        refreshLibrary()
                    }
                }.onFailure {
                    _uiState.update { it.copy(scrapeProgress = SmbScrapeProgress(isRunning = false)) }
                }
            }
        }
    }

    fun selectSourceMode(chosen: AppSourceMode) {
        sessionManager.saveSourceMode(chosen)
        _uiState.update { state ->
            state.copy(
                sourceMode = chosen,
                jellyfinSetupSkipped = false,
                smbSetupDismissed = state.smbShares.isNotEmpty(),
                activeTab = NavTab.Home,
                sourceFilter = SourceFilter.ALL
            )
        }
        maybeRunAutoBackfill(chosen)
        refreshLibrary()
    }

    fun switchSourceModeFromSettings(mode: AppSourceMode) {
        sessionManager.saveSourceMode(mode)
        _uiState.update { state ->
            state.copy(
                sourceMode = mode,
                jellyfinSetupSkipped = false,
                activeTab = if (mode == AppSourceMode.JELLYFIN && state.activeTab == NavTab.Folders) {
                    NavTab.Home
                } else {
                    state.activeTab
                },
                smbSetupDismissed = if ((mode == AppSourceMode.SMB || mode == AppSourceMode.BOTH) && state.smbShares.isEmpty()) {
                    false
                } else {
                    state.smbSetupDismissed
                }
            )
        }
        maybeRunAutoBackfill(mode)
        refreshLibrary()
    }

    fun clearSourceMode() {
        sessionManager.clearSourceMode()
        _uiState.update { it.copy(sourceMode = null, addingNewAccount = false) }
    }

    fun startAddNewAccount() {
        _uiState.update { state ->
            val nextMode = if (state.sourceMode == AppSourceMode.SMB) {
                sessionManager.saveSourceMode(AppSourceMode.BOTH)
                AppSourceMode.BOTH
            } else {
                state.sourceMode
            }
            state.copy(sourceMode = nextMode, addingNewAccount = true)
        }
    }

    fun cancelAddNewAccount() {
        _uiState.update { it.copy(addingNewAccount = false) }
    }

    fun skipJellyfinToSmb() {
        _uiState.update { it.copy(jellyfinSetupSkipped = true) }
    }

    fun onJellyfinConnected(saved: ServerSession) {
        sessionManager.saveSession(saved)
        val allSaved = sessionManager.loadSavedSessions()
        _uiState.update {
            it.copy(
                savedSessions = allSaved,
                session = saved,
                addingNewAccount = false,
                collections = emptyList(),
                libraryItems = emptyList(),
                resumeItems = emptyList(),
                nextUpItems = emptyList()
            )
        }
        refreshLibrary()
    }

    fun switchProfile(profileKey: String) {
        val switched = sessionManager.switchActiveSession(profileKey) ?: return
        _uiState.update {
            it.copy(
                session = switched,
                collections = emptyList(),
                libraryItems = emptyList(),
                resumeItems = emptyList(),
                nextUpItems = emptyList()
            )
        }
        refreshLibrary()
    }

    fun removeProfile(profileKey: String) {
        val nextActive = sessionManager.removeSavedSession(profileKey)
        val remaining = sessionManager.loadSavedSessions()
        _uiState.update {
            it.copy(
                savedSessions = remaining,
                session = nextActive,
                collections = emptyList(),
                libraryItems = emptyList(),
                resumeItems = emptyList(),
                nextUpItems = emptyList()
            )
        }
        refreshLibrary()
    }

    fun updatePlaybackPreferences(next: PlaybackPreferences) {
        sessionManager.savePlaybackPreferences(next)
        _uiState.update { it.copy(playbackPreferences = next) }
    }

    fun upsertSmbShare(share: SmbShareConfig) {
        val updated = sessionManager.upsertSmbShare(share)
        _uiState.update { it.copy(smbShares = updated) }
        refreshLibrary()
    }

    fun deleteSmbShare(share: SmbShareConfig) {
        viewModelScope.launch {
            val (updated, folders) = withContext(Dispatchers.IO) {
                val sharesAfter = sessionManager.removeSmbShare(share.id)
                smbDb.deleteByShare(share.id)
                sharesAfter to smbDb.getIndexedFolders()
            }
            _uiState.update { it.copy(smbShares = updated, indexedFolders = folders) }
            refreshLibrary()
        }
    }

    fun removeIndexedFolder(folderId: String) {
        viewModelScope.launch {
            val folders = withContext(Dispatchers.IO) {
                smbDb.removeIndexedFolder(folderId)
                smbDb.getIndexedFolders()
            }
            _uiState.update { it.copy(indexedFolders = folders) }
        }
    }

    fun finishSmbSetup() {
        _uiState.update { it.copy(smbSetupDismissed = true) }
        refreshLibrary()
    }

    fun triggerScrapeFolder(share: SmbShareConfig, folderPath: String, mediaKind: String) {
        val folder = IndexedSmbFolder(
            shareId = share.id,
            folderPath = folderPath,
            mediaKind = mediaKind
        )
        scrapeJob?.cancel()
        scrapeJob = viewModelScope.launch {
            runSuspendCatching {
                val initialFolders = withContext(Dispatchers.IO) {
                    smbDb.upsertIndexedFolder(folder)
                    smbDb.getIndexedFolders()
                }
                _uiState.update { it.copy(indexedFolders = initialFolders) }
                SmbLibraryScraper.scrapeIndexedFolder(
                    context = getApplication(),
                    share = share,
                    folder = folder,
                    db = smbDb,
                    onProgress = { prog -> _uiState.update { it.copy(scrapeProgress = prog) } }
                )
                val updatedFolders = withContext(Dispatchers.IO) { smbDb.getIndexedFolders() }
                _uiState.update { it.copy(indexedFolders = updatedFolders) }
                refreshLibrary()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        scrapeProgress = SmbScrapeProgress(isRunning = false),
                        loadError = err.message ?: "Unable to scrape SMB folder"
                    )
                }
            }
        }
    }

    fun triggerRescanAllSmb() {
        val currentShares = _uiState.value.smbShares.associateBy { it.id }
        scrapeJob?.cancel()
        scrapeJob = viewModelScope.launch {
            runSuspendCatching {
                val folders = withContext(Dispatchers.IO) { smbDb.getIndexedFolders() }
                if (folders.isNotEmpty()) {
                    for (folder in folders) {
                        val share = currentShares[folder.shareId] ?: continue
                        SmbLibraryScraper.scrapeIndexedFolder(
                            context = getApplication(),
                            share = share,
                            folder = folder,
                            db = smbDb,
                            onProgress = { prog -> _uiState.update { it.copy(scrapeProgress = prog) } }
                        )
                    }
                    val updatedFolders = withContext(Dispatchers.IO) { smbDb.getIndexedFolders() }
                    _uiState.update { it.copy(indexedFolders = updatedFolders) }
                } else {
                    SmbLibraryScraper.backfillMissingMetadata(
                        db = smbDb,
                        onProgress = { prog -> _uiState.update { it.copy(scrapeProgress = prog) } }
                    )
                }
                refreshLibrary()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        scrapeProgress = SmbScrapeProgress(isRunning = false),
                        loadError = err.message ?: "Unable to rescan SMB folders"
                    )
                }
            }
        }
    }

    fun refreshLibrary() {
        val snapshot = _uiState.value
        val mode = snapshot.sourceMode ?: return
        val activeSession = snapshot.session
        val shares = snapshot.smbShares
        val wantsJellyfin = (mode == AppSourceMode.JELLYFIN || mode == AppSourceMode.BOTH) && activeSession != null
        val wantsSmb = mode == AppSourceMode.SMB || mode == AppSourceMode.BOTH

        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val isOnline = NetworkConnectivityHelper.isNetworkAvailable(getApplication())
            val hadCachedData = _uiState.value.libraryItems.isNotEmpty() || _uiState.value.resumeItems.isNotEmpty()
            _uiState.update { state ->
                state.copy(
                    loading = !hadCachedData && wantsJellyfin && isOnline,
                    isRefreshing = hadCachedData && isOnline,
                    isOfflineNetwork = !isOnline,
                    loadError = null
                )
            }

            val combinedResume = mutableListOf<UnifiedMediaItem>()
            val combinedNextUp = mutableListOf<UnifiedMediaItem>()
            val combinedLibrary = mutableListOf<UnifiedMediaItem>()
            val combinedCollections = mutableListOf<UnifiedMediaItem>()
            var jellyfinFailed = false
            var errorText: String? = null

            if (wantsSmb) {
                val smbProjection = withContext(Dispatchers.IO) {
                    val records = smbDb.getAllMediaItems()
                    UnifiedMediaMapper.buildSmbLibrary(records, shares.associateBy { it.id })
                }
                combinedResume.addAll(smbProjection.resumeItems)
                combinedNextUp.addAll(smbProjection.nextUpItems)
                combinedLibrary.addAll(smbProjection.libraryItems)
            }

            if (wantsJellyfin && activeSession != null && !isOnline) {
                jellyfinFailed = true
            } else if (wantsJellyfin && activeSession != null) {
                runCatching {
                    val service = JellyfinClient.createService(activeSession.serverUrl)
                    val auth = JellyfinClient.authHeader(activeSession.deviceId, activeSession.accessToken)
                    coroutineScope {
                        val resumeDeferred = async(Dispatchers.IO) {
                            service.getResumeItems(auth, activeSession.userId).items
                                .map { UnifiedMediaMapper.fromJellyfin(activeSession, it) }
                        }
                        val nextUpDeferred = async(Dispatchers.IO) {
                            try {
                                service.getNextUpItems(auth, activeSession.userId).items
                                    .map { UnifiedMediaMapper.fromJellyfin(activeSession, it) }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                emptyList()
                            }
                        }
                        val libraryDeferred = async(Dispatchers.IO) {
                            service.getLibraryItems(auth, activeSession.userId).items
                                .map { UnifiedMediaMapper.fromJellyfin(activeSession, it) }
                        }
                        val collectionsDeferred = async(Dispatchers.IO) {
                            try {
                                service.getCollections(auth, activeSession.userId).items
                                    .map { UnifiedMediaMapper.fromJellyfin(activeSession, it) }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                emptyList()
                            }
                        }

                        combinedResume.addAll(0, resumeDeferred.await())
                        combinedNextUp.addAll(0, nextUpDeferred.await())
                        combinedLibrary.addAll(0, libraryDeferred.await())
                        combinedCollections.addAll(collectionsDeferred.await())
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    jellyfinFailed = true
                    if (!wantsSmb || combinedLibrary.isEmpty()) {
                        errorText = err.message ?: "Could not reach ${activeSession.serverName}"
                    }
                }
            }

            _uiState.update { state ->
                // Preserve previously cached Jellyfin shelves when a background refresh fails so UI never goes blank
                val keepCached = jellyfinFailed && !wantsSmb && state.libraryItems.isNotEmpty()
                val finalResume = if (keepCached) state.resumeItems else combinedResume
                val finalNextUp = if (keepCached) state.nextUpItems else combinedNextUp
                val finalLibrary = if (keepCached) state.libraryItems else combinedLibrary
                rebuildLookupIndex(finalResume, finalNextUp, finalLibrary)
                state.copy(
                    resumeItems = finalResume,
                    nextUpItems = finalNextUp,
                    libraryItems = finalLibrary,
                    collections = if (keepCached) state.collections else combinedCollections,
                    loading = false,
                    isRefreshing = false,
                    loadError = errorText
                )
            }
        }
    }

    private fun rebuildLookupIndex(
        resume: List<UnifiedMediaItem>,
        nextUp: List<UnifiedMediaItem>,
        library: List<UnifiedMediaItem>
    ) {
        val index = HashMap<String, UnifiedMediaItem>(library.size + resume.size + nextUp.size + 16)
        for (item in library) {
            index[item.id] = item
            for (ep in item.smbEpisodes) {
                index.putIfAbsent(ep.id, ep)
            }
        }
        for (item in nextUp) index.putIfAbsent(item.id, item)
        for (item in resume) index.putIfAbsent(item.id, item)
        itemLookupById = index
    }

    fun selectTab(tab: NavTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun setSourceFilter(filter: SourceFilter) {
        _uiState.update { it.copy(sourceFilter = filter) }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectItem(item: UnifiedMediaItem?) {
        _uiState.update { it.copy(selectedItem = item) }
        if (item == null) {
            refreshLibrary()
        }
    }

    fun selectCollection(collection: UnifiedMediaItem?) {
        _uiState.update { it.copy(selectedCollection = collection) }
    }

    fun setShowDownloads(show: Boolean) {
        _uiState.update { it.copy(showDownloadsScreen = show) }
    }

    fun startPlayback(
        target: UnifiedMediaItem,
        explicitNext: UnifiedMediaItem? = null,
        startFromBeginning: Boolean = false,
        startPositionMsOverride: Long? = null
    ) {
        val activeSession = _uiState.value.session
        val shares = _uiState.value.smbShares
        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            runSuspendCatching {
                if (target.origin == MediaOrigin.EXTERNAL || target.origin == MediaOrigin.OFFLINE || !target.localFilePath.isNullOrBlank()) {
                    _uiState.update {
                        it.copy(
                            activePlayback = ActivePlayback(
                                item = target,
                                nextEpisode = explicitNext,
                                startFromBeginning = startFromBeginning,
                                startPositionMsOverride = startPositionMsOverride
                            )
                        )
                    }
                    return@runSuspendCatching
                }

                val localCopy = if (target.type != "Series") {
                    OfflineDownloadManager.getCompletedDownload(target.id)
                } else null

                if (target.origin == MediaOrigin.SMB) {
                    if (target.type == "Series") {
                        val eps = target.smbEpisodes
                        val firstToPlay = eps.firstOrNull { !it.isPlayed } ?: eps.firstOrNull()
                        if (firstToPlay != null) {
                            val idx = eps.indexOfFirst { it.id == firstToPlay.id }
                            val nextEp = if (idx >= 0 && idx + 1 < eps.size) eps[idx + 1] else null
                            val epOffline = OfflineDownloadManager.getCompletedDownload(firstToPlay.id)
                            val playable = if (epOffline != null) {
                                firstToPlay.copy(
                                    origin = MediaOrigin.OFFLINE,
                                    localFilePath = epOffline.localVideoPath,
                                    localSubtitlePath = epOffline.localSubtitlePath
                                )
                            } else firstToPlay
                            _uiState.update { it.copy(activePlayback = ActivePlayback(playable, nextEp, startFromBeginning, startPositionMsOverride)) }
                        }
                    } else {
                        val nextEp = explicitNext ?: findNextSmbEpisode(target, smbDb, shares)
                        val playable = if (localCopy != null) {
                            target.copy(
                                origin = MediaOrigin.OFFLINE,
                                localFilePath = localCopy.localVideoPath,
                                localSubtitlePath = localCopy.localSubtitlePath
                            )
                        } else target
                        _uiState.update { it.copy(activePlayback = ActivePlayback(playable, nextEp, startFromBeginning, startPositionMsOverride)) }
                    }
                } else {
                    if (localCopy != null) {
                        val nextEp = explicitNext ?: if (activeSession != null && target.jellyfinItem != null) {
                            findNextJellyfinEpisode(activeSession, target.jellyfinItem)
                        } else null
                        _uiState.update {
                            it.copy(
                                activePlayback = ActivePlayback(
                                    target.copy(
                                        origin = MediaOrigin.OFFLINE,
                                        localFilePath = localCopy.localVideoPath,
                                        localSubtitlePath = localCopy.localSubtitlePath
                                    ),
                                    nextEp,
                                    startFromBeginning,
                                    startPositionMsOverride
                                )
                            )
                        }
                        return@runSuspendCatching
                    }
                    val sess = activeSession ?: return@runSuspendCatching
                    val jf = target.jellyfinItem ?: return@runSuspendCatching
                    if (jf.type == "Series") {
                        val service = JellyfinClient.createService(sess.serverUrl)
                        val auth = JellyfinClient.authHeader(sess.deviceId, sess.accessToken)
                        val allEps = service.getSeriesEpisodes(auth, jf.id, sess.userId).items
                        val regularEps = allEps.filter { (it.seasonNumber ?: 1) > 0 }
                        val pool = regularEps.ifEmpty { allEps }
                        val firstToPlay = pool.firstOrNull { it.userData?.played != true } ?: pool.firstOrNull()
                        if (firstToPlay != null) {
                            val idx = pool.indexOfFirst { it.id == firstToPlay.id }
                            val nextEp = if (idx >= 0 && idx + 1 < pool.size) {
                                UnifiedMediaMapper.fromJellyfin(sess, pool[idx + 1])
                            } else null
                            val mappedFirst = UnifiedMediaMapper.fromJellyfin(sess, firstToPlay)
                            val epOffline = OfflineDownloadManager.getCompletedDownload(mappedFirst.id)
                            val playable = if (epOffline != null) {
                                mappedFirst.copy(
                                    origin = MediaOrigin.OFFLINE,
                                    localFilePath = epOffline.localVideoPath,
                                    localSubtitlePath = epOffline.localSubtitlePath
                                )
                            } else mappedFirst
                            _uiState.update { it.copy(activePlayback = ActivePlayback(playable, nextEp, startFromBeginning, startPositionMsOverride)) }
                        }
                    } else {
                        val nextEp = explicitNext ?: findNextJellyfinEpisode(sess, jf)
                        _uiState.update { it.copy(activePlayback = ActivePlayback(target, nextEp, startFromBeginning, startPositionMsOverride)) }
                    }
                }
            }
        }
    }

    fun playNextEpisode(nextEp: UnifiedMediaItem) {
        val activeSession = _uiState.value.session
        val shares = _uiState.value.smbShares
        viewModelScope.launch {
            val following = if (nextEp.origin == MediaOrigin.SMB) {
                findNextSmbEpisode(nextEp, smbDb, shares)
            } else if (activeSession != null && nextEp.jellyfinItem != null) {
                findNextJellyfinEpisode(activeSession, nextEp.jellyfinItem)
            } else null
            val offlineNext = OfflineDownloadManager.getCompletedDownload(nextEp.id)
            val playableNext = if (offlineNext != null) {
                nextEp.copy(
                    origin = MediaOrigin.OFFLINE,
                    localFilePath = offlineNext.localVideoPath,
                    localSubtitlePath = offlineNext.localSubtitlePath
                )
            } else nextEp
            _uiState.update { it.copy(activePlayback = ActivePlayback(item = playableNext, nextEpisode = following)) }
        }
    }

    fun exitPlayback() {
        val currentState = _uiState.value
        val closingItem = currentState.activePlayback?.item
        val isExternalStream = closingItem?.origin == MediaOrigin.EXTERNAL
        val isRawFolderVideo = closingItem != null &&
            (isExternalStream || closingItem.id.startsWith("smbraw:") || closingItem.type.equals("Video", ignoreCase = true))

        val cachedDetail = if (
            closingItem != null &&
            !currentState.showDownloadsScreen &&
            currentState.selectedItem == null &&
            !isRawFolderVideo
        ) {
            resolveDetailTargetFromCache(currentState, closingItem)
                ?: if (closingItem.type == "Movie" || closingItem.type == "Series") closingItem else null
        } else {
            null
        }

        _uiState.update { state ->
            state.copy(
                activePlayback = null,
                selectedItem = state.selectedItem ?: cachedDetail
            )
        }

        // If an episode was started directly from Home/Continue Watching and its parent Series
        // wasn't in the in-memory library cache yet, resolve it asynchronously and open its Details screen.
        if (
            closingItem != null &&
            !currentState.showDownloadsScreen &&
            currentState.selectedItem == null &&
            cachedDetail == null &&
            !isRawFolderVideo &&
            closingItem.type == "Episode"
        ) {
            viewModelScope.launch {
                val resolvedDetail = resolveDetailTargetAsync(closingItem)
                if (resolvedDetail != null) {
                    _uiState.update { state ->
                        if (
                            state.activePlayback == null &&
                            state.selectedItem == null &&
                            !state.showDownloadsScreen
                        ) {
                            state.copy(selectedItem = resolvedDetail)
                        } else {
                            state
                        }
                    }
                }
            }
        }

        refreshLibrary()
    }

    fun completePlayback(finishedItem: UnifiedMediaItem) {
        val currentState = _uiState.value
        val cachedTarget = resolveDetailTargetFromCache(currentState, finishedItem)
        val optimisticTarget = cachedTarget?.let { applyOptimisticWatched(it, finishedItem) }
            ?: if (finishedItem.type != "Episode") {
                finishedItem.copy(
                    isPlayed = true,
                    playbackPositionSeconds = finishedItem.runtimeSeconds,
                    playedPercentage = 100.0
                )
            } else null

        // Subscribe BEFORE clearing activePlayback so fast local/SMB exit persistence emissions aren't missed
        val persistenceAwaitJob = viewModelScope.launch(Dispatchers.IO) {
            withTimeoutOrNull(2_500L) {
                PlaybackPersistenceCoordinator.persistedItemIds.first { it == finishedItem.id }
            }
        }

        _uiState.update { state ->
            state.copy(
                activePlayback = null,
                showDownloadsScreen = false,
                selectedItem = optimisticTarget ?: state.selectedItem
            )
        }

        val targetDetailId = optimisticTarget?.id
        viewModelScope.launch {
            var resolvedTarget = optimisticTarget
            if (resolvedTarget == null) {
                resolvedTarget = resolveDetailTargetAsync(finishedItem)
                    ?: finishedItem.copy(
                        isPlayed = true,
                        playbackPositionSeconds = finishedItem.runtimeSeconds,
                        playedPercentage = 100.0
                    )
                _uiState.update { state ->
                    if (state.activePlayback == null && state.selectedItem == null) {
                        state.copy(selectedItem = resolvedTarget)
                    } else state
                }
            }

            persistenceAwaitJob.join()
            if (currentState.playbackPreferences.autoDeleteWatchedDownloads &&
                OfflineDownloadManager.getCompletedDownload(finishedItem.id) != null
            ) {
                OfflineDownloadManager.cancelOrDeleteDownload(getApplication(), finishedItem.id)
            }
            val keepNext = currentState.playbackPreferences.offlineKeepNextEpisodes
            if (keepNext > 0 && finishedItem.type.equals("Episode", ignoreCase = true)) {
                runSuspendCatching {
                    val orderedEpisodes = when {
                        finishedItem.origin == MediaOrigin.SMB && finishedItem.smbSeriesKey != null -> {
                            val sharesById = currentState.smbShares.associateBy { it.id }
                            smbDb.getAllMediaItems()
                                .filter { it.seriesKey == finishedItem.smbSeriesKey }
                                .sortedWith(compareBy({ it.seasonNumber ?: 0 }, { it.episodeNumber ?: 0 }, { it.fileName }))
                                .map { UnifiedMediaMapper.fromSmbRecord(it, sharesById[it.shareId]) }
                        }
                        currentState.session != null && finishedItem.jellyfinItem?.seriesId != null -> {
                            val sess = currentState.session
                            val jfEp = finishedItem.jellyfinItem
                            val service = JellyfinClient.createService(sess.serverUrl)
                            val auth = JellyfinClient.authHeader(sess.deviceId, sess.accessToken)
                            service.getSeriesEpisodes(
                                authHeader = auth,
                                seriesId = jfEp.seriesId!!,
                                userId = sess.userId,
                                seasonId = null
                            ).items
                                .sortedWith(compareBy({ it.seasonNumber ?: 0 }, { it.episodeNumber ?: 0 }, { it.name }))
                                .map { UnifiedMediaMapper.fromJellyfin(sess, it) }
                        }
                        else -> emptyList()
                    }
                    if (orderedEpisodes.isNotEmpty()) {
                        OfflineDownloadManager.scheduleKeepNextEpisodes(
                            context = getApplication(),
                            currentItem = finishedItem,
                            orderedEpisodes = orderedEpisodes,
                            keepCount = keepNext,
                            capBytes = currentState.playbackPreferences.offlineStorageCapBytes,
                            wifiOnly = currentState.playbackPreferences.downloadWifiOnly,
                            jellyfinSession = currentState.session
                        )
                    }
                }
            }
            refreshLibrary()

            val detailToRefresh = resolvedTarget ?: return@launch
            val expectedId = targetDetailId ?: detailToRefresh.id
            val refreshedDetail = fetchFreshDetailItem(detailToRefresh)
            if (refreshedDetail != null) {
                _uiState.update { state ->
                    if (state.activePlayback == null && state.selectedItem?.id == expectedId) {
                        state.copy(selectedItem = refreshedDetail)
                    } else state
                }
            }
        }
    }

    fun reportExternalPlaybackProgress(item: UnifiedMediaItem, positionMs: Long) {
        if (positionMs <= 0L) return
        val session = _uiState.value.session
        val posSec = (positionMs / 1000L).coerceAtLeast(0L)
        val durSec = item.runtimeSeconds.coerceAtLeast(posSec)
        val durMs = (item.runtimeSeconds * 1000L).coerceAtLeast(positionMs)
        val completed = durSec > 60L && posSec.toDouble() / durSec.toDouble() >= 0.90
        viewModelScope.launch(Dispatchers.IO) {
            runSuspendCatching {
                when {
                    item.origin == MediaOrigin.OFFLINE || !item.localFilePath.isNullOrBlank() -> {
                        OfflineDownloadManager.updateOfflinePosition(getApplication(), item.id, positionMs, durMs)
                        if (item.id.startsWith("smb:")) {
                            smbDb.updatePlaybackProgress(item.id, positionMs, durMs, true)
                        }
                    }
                    item.origin == MediaOrigin.SMB || item.id.startsWith("smb:") -> {
                        smbDb.updatePlaybackProgress(item.id, positionMs, durMs, true)
                    }
                    session != null -> {
                        val jfId = item.jellyfinItem?.id ?: item.id.removePrefix("jf:")
                        val service = JellyfinClient.createService(session.serverUrl)
                        val auth = JellyfinClient.authHeader(session.deviceId, session.accessToken)
                        service.reportPlaybackStopped(
                            auth,
                            PlaybackProgressPayload(
                                itemId = jfId,
                                mediaSourceId = item.jellyfinItem?.primaryMediaSource?.id ?: jfId,
                                positionTicks = posSec * 10_000_000L,
                                isPaused = true
                            )
                        )
                        if (completed) {
                            service.markPlayed(auth, session.userId, jfId)
                        }
                    }
                }
            }
            withContext(Dispatchers.Main) {
                refreshLibrary()
            }
        }
    }

    private fun resolveDetailTargetFromCache(
        state: NotJustFinUiState,
        finishedItem: UnifiedMediaItem
    ): UnifiedMediaItem? {
        val existing = state.selectedItem
        if (existing != null && itemMatchesDetailTarget(existing, finishedItem)) {
            return existing
        }
        return if (finishedItem.type == "Episode") {
            val jfSeriesId = finishedItem.jellyfinItem?.seriesId
            val smbKey = finishedItem.smbSeriesKey
            state.libraryItems.firstOrNull { candidate ->
                candidate.type == "Series" && (
                    (jfSeriesId != null && (candidate.id == "jf:$jfSeriesId" || candidate.jellyfinItem?.id == jfSeriesId)) ||
                        (smbKey != null && candidate.smbSeriesKey == smbKey) ||
                        candidate.smbEpisodes.any { it.id == finishedItem.id } ||
                        (!finishedItem.seriesName.isNullOrBlank() && candidate.name.equals(finishedItem.seriesName, ignoreCase = true))
                    )
            }
        } else {
            state.libraryItems.firstOrNull { it.id == finishedItem.id }
        }
    }

    private fun itemMatchesDetailTarget(
        detailCandidate: UnifiedMediaItem,
        finishedItem: UnifiedMediaItem
    ): Boolean {
        if (detailCandidate.id == finishedItem.id) return true
        if (finishedItem.type != "Episode" || detailCandidate.type != "Series") return false
        val jfSeriesId = finishedItem.jellyfinItem?.seriesId
        if (jfSeriesId != null && (detailCandidate.id == "jf:$jfSeriesId" || detailCandidate.jellyfinItem?.id == jfSeriesId)) {
            return true
        }
        if (finishedItem.smbSeriesKey != null && detailCandidate.smbSeriesKey == finishedItem.smbSeriesKey) {
            return true
        }
        if (detailCandidate.smbEpisodes.any { it.id == finishedItem.id }) return true
        return !finishedItem.seriesName.isNullOrBlank() &&
            detailCandidate.name.equals(finishedItem.seriesName, ignoreCase = true)
    }

    private fun applyOptimisticWatched(
        detailItem: UnifiedMediaItem,
        finishedItem: UnifiedMediaItem
    ): UnifiedMediaItem {
        return if (detailItem.type == "Series") {
            if (detailItem.smbEpisodes.isNotEmpty()) {
                val updatedEps = detailItem.smbEpisodes.map { ep ->
                    if (ep.id == finishedItem.id) {
                        ep.copy(
                            isPlayed = true,
                            playbackPositionSeconds = ep.runtimeSeconds,
                            playedPercentage = 100.0
                        )
                    } else ep
                }
                val remainingUnplayed = updatedEps.count { !it.isPlayed }
                detailItem.copy(
                    smbEpisodes = updatedEps,
                    unplayedItemCount = remainingUnplayed,
                    isPlayed = remainingUnplayed == 0
                )
            } else {
                detailItem
            }
        } else {
            detailItem.copy(
                isPlayed = true,
                playbackPositionSeconds = detailItem.runtimeSeconds,
                playedPercentage = 100.0
            )
        }
    }

    private suspend fun resolveDetailTargetAsync(finishedItem: UnifiedMediaItem): UnifiedMediaItem? {
        val state = _uiState.value
        val jfSeriesId = finishedItem.jellyfinItem?.seriesId
        val sess = state.session
        if (sess != null && !jfSeriesId.isNullOrBlank()) {
            val fetched = runSuspendCatching {
                val service = JellyfinClient.createService(sess.serverUrl)
                val auth = JellyfinClient.authHeader(sess.deviceId, sess.accessToken)
                val full = service.getItemDetail(auth, sess.userId, jfSeriesId)
                UnifiedMediaMapper.fromJellyfin(sess, full)
            }.getOrNull()
            if (fetched != null) return fetched
        }

        if (finishedItem.smbSeriesKey != null || finishedItem.origin == MediaOrigin.SMB) {
            val shares = state.smbShares
            val found = withContext(Dispatchers.IO) {
                val records = smbDb.getAllMediaItems()
                val proj = UnifiedMediaMapper.buildSmbLibrary(records, shares.associateBy { it.id })
                proj.libraryItems.firstOrNull { candidate ->
                    itemMatchesDetailTarget(candidate, finishedItem)
                }
            }
            if (found != null) return found
        }
        return null
    }

    private suspend fun fetchFreshDetailItem(detailItem: UnifiedMediaItem): UnifiedMediaItem? {
        val state = _uiState.value
        if (detailItem.origin == MediaOrigin.SMB) {
            val shares = state.smbShares
            return withContext(Dispatchers.IO) {
                val records = smbDb.getAllMediaItems()
                val proj = UnifiedMediaMapper.buildSmbLibrary(records, shares.associateBy { it.id })
                proj.libraryItems.firstOrNull {
                    it.id == detailItem.id ||
                        (detailItem.smbSeriesKey != null && it.matchesSmbSeriesOrPath(detailItem))
                }
            }
        }
        val sess = state.session
        val jfId = detailItem.jellyfinItem?.id
        if (sess != null && !jfId.isNullOrBlank()) {
            return runSuspendCatching {
                val service = JellyfinClient.createService(sess.serverUrl)
                val auth = JellyfinClient.authHeader(sess.deviceId, sess.accessToken)
                val full = service.getItemDetail(auth, sess.userId, jfId)
                UnifiedMediaMapper.fromJellyfin(sess, full)
            }.getOrNull()
        }
        return null
    }

    fun onSmbMetadataUpdated(currentDetailItem: UnifiedMediaItem) {
        refreshLibrary()
        if (currentDetailItem.origin == MediaOrigin.SMB) {
            val shares = _uiState.value.smbShares
            viewModelScope.launch(Dispatchers.IO) {
                val records = smbDb.getAllMediaItems()
                val proj = UnifiedMediaMapper.buildSmbLibrary(records, shares.associateBy { it.id })
                val refreshed = proj.libraryItems.firstOrNull {
                    it.id == currentDetailItem.id ||
                        (currentDetailItem.smbSeriesKey != null && it.matchesSmbSeriesOrPath(currentDetailItem))
                }
                if (refreshed != null) {
                    _uiState.update { state ->
                        if (state.selectedItem?.id == currentDetailItem.id) {
                            state.copy(selectedItem = refreshed)
                        } else state
                    }
                }
            }
        }
    }

    fun syncTvWatchNext(isTv: Boolean) {
        if (!isTv) return
        val state = _uiState.value
        viewModelScope.launch(Dispatchers.IO) {
            TvWatchNextManager.syncWatchNext(getApplication(), state.resumeItems, state.nextUpItems)
        }
    }

    fun resolveDeepLink(targetId: String, onConsumed: () -> Unit) {
        val state = _uiState.value
        if (state.sourceMode == null) return

        val directMatch = itemLookupById[targetId]
        if (directMatch != null) {
            onConsumed()
            startPlayback(directMatch)
            return
        }

        if (!state.loading) {
            viewModelScope.launch {
                val resolved = resolveItemByIdFromStorageOrServer(targetId, state)
                if (resolved != null) {
                    onConsumed()
                    startPlayback(resolved)
                    return@launch
                }
                if (state.libraryItems.isNotEmpty() || state.loadError != null) {
                    onConsumed()
                }
            }
        }
    }

    fun resolveDetailDeepLink(targetId: String, onConsumed: () -> Unit) {
        val state = _uiState.value
        if (state.sourceMode == null) return

        val directMatch = itemLookupById[targetId]
        if (directMatch != null) {
            onConsumed()
            selectItem(directMatch)
            return
        }

        if (!state.loading) {
            viewModelScope.launch {
                val resolved = resolveItemByIdFromStorageOrServer(targetId, state)
                if (resolved != null) {
                    onConsumed()
                    selectItem(resolved)
                    return@launch
                }
                if (state.libraryItems.isNotEmpty() || state.loadError != null) {
                    onConsumed()
                }
            }
        }
    }

    fun applyVoiceSearchQuery(query: String, onConsumed: () -> Unit) {
        if (_uiState.value.sourceMode == null) return
        _uiState.update {
            it.copy(
                activePlayback = null,
                selectedItem = null,
                selectedCollection = null,
                showDownloadsScreen = false,
                activeTab = NavTab.Search,
                searchQuery = query.trim()
            )
        }
        onConsumed()
    }

    fun launchExternalMedia(rawUri: String, displayName: String? = null): Boolean {
        val trimmed = rawUri.trim()
        if (ExternalMediaUriHelper.isMagnetUri(trimmed)) {
            _uiState.update {
                it.copy(
                    externalLaunchError = "Magnet torrent links require an external torrent streamer; NotJustFin plays local files and HTTP/HTTPS/RTSP streams directly."
                )
            }
            return false
        }
        if (!ExternalMediaUriHelper.isSupportedExternalMediaUri(trimmed)) {
            _uiState.update {
                it.copy(
                    externalLaunchError = "Unsupported media link. Paste a local file, http://, https://, or rtsp:// URL."
                )
            }
            return false
        }
        val item = UnifiedMediaMapper.fromExternalUri(trimmed, displayName)
        _uiState.update {
            it.copy(
                externalLaunchError = null,
                activePlayback = ActivePlayback(
                    item = item,
                    startFromBeginning = true
                )
            )
        }
        return true
    }

    fun showExternalError(message: String) {
        _uiState.update { it.copy(externalLaunchError = message) }
    }

    fun dismissExternalError() {
        _uiState.update { it.copy(externalLaunchError = null) }
    }

    private suspend fun resolveItemByIdFromStorageOrServer(
        targetId: String,
        state: NotJustFinUiState
    ): UnifiedMediaItem? {
        if (targetId.startsWith("smbseries:")) {
            val shares = state.smbShares
            val found = withContext(Dispatchers.IO) {
                val records = smbDb.getAllMediaItems()
                val proj = UnifiedMediaMapper.buildSmbLibrary(records, shares.associateBy { it.id })
                proj.libraryItems.firstOrNull { it.id == targetId }
            }
            if (found != null) return found
        }
        val smbRecord = withContext(Dispatchers.IO) { smbDb.getMediaById(targetId) }
        if (smbRecord != null) {
            val share = state.smbShares.firstOrNull { it.id == smbRecord.shareId }
            if (share != null) return UnifiedMediaMapper.fromSmbRecord(smbRecord, share)
        }
        val sess = state.session
        if (sess != null && (targetId.startsWith("jf:") || !targetId.contains(':'))) {
            val jfId = targetId.removePrefix("jf:")
            val fetched = runSuspendCatching {
                val service = JellyfinClient.createService(sess.serverUrl)
                val auth = JellyfinClient.authHeader(sess.deviceId, sess.accessToken)
                val full = service.getItemDetail(auth, sess.userId, jfId)
                UnifiedMediaMapper.fromJellyfin(sess, full)
            }.getOrNull()
            if (fetched != null) return fetched
        }
        return null
    }

    // --- Jellyfin SyncPlay (Watch Together) ---

    fun refreshSyncPlayGroups() {
        val sess = _uiState.value.session ?: return
        viewModelScope.launch {
            SyncPlayManager.refreshGroups(sess)
        }
    }

    fun createSyncPlayRoom(groupName: String) {
        val sess = _uiState.value.session ?: return
        viewModelScope.launch {
            SyncPlayManager.createRoom(sess, groupName)
        }
    }

    fun joinSyncPlayRoom(groupId: String) {
        val sess = _uiState.value.session ?: return
        viewModelScope.launch {
            SyncPlayManager.joinRoom(sess, groupId)
        }
    }

    fun leaveSyncPlayRoom() {
        val sess = _uiState.value.session
        viewModelScope.launch {
            SyncPlayManager.leaveRoom(sess)
        }
    }

    fun startSyncPlayOnItem(item: UnifiedMediaItem, startPositionMs: Long = 0L) {
        val sess = _uiState.value.session ?: return
        val jfId = item.jellyfinItem?.id ?: item.id.removePrefix("jf:")
        viewModelScope.launch {
            if (SyncPlayManager.state.value.activeGroup == null) {
                SyncPlayManager.createRoom(sess, "${sess.username}'s Watch Party")
            }
            SyncPlayManager.startItemInRoom(sess, jfId, startPositionMs)
            val resolved = if (item.type.equals("Series", ignoreCase = true)) null else item
            if (resolved != null) {
                startPlayback(resolved, startPositionMsOverride = startPositionMs)
            } else {
                startPlayback(item, startPositionMsOverride = startPositionMs)
            }
        }
    }

    private suspend fun handleSyncPlayQueueItem(itemId: String, startPositionMs: Long) {
        val state = _uiState.value
        val sess = state.session ?: return
        val currentPlayingJfId = state.activePlayback?.item?.jellyfinItem?.id
            ?: state.activePlayback?.item?.id?.removePrefix("jf:")
        if (currentPlayingJfId == itemId) return

        val resolved = itemLookupById["jf:$itemId"] ?: runSuspendCatching {
            val service = JellyfinClient.createService(sess.serverUrl)
            val auth = JellyfinClient.authHeader(sess.deviceId, sess.accessToken)
            val detail = service.getItemDetail(auth, sess.userId, itemId)
            UnifiedMediaMapper.fromJellyfin(sess, detail)
        }.getOrNull() ?: return

        startPlayback(
            target = resolved,
            startFromBeginning = startPositionMs < 2000L,
            startPositionMsOverride = startPositionMs
        )
    }

    // --- Trakt & Simkl Device Code OAuth Pairing ---

    fun startTraktPairing(clientIdInput: String, clientSecretInput: String) {
        val cleanId = clientIdInput.trim().ifBlank { BuildConfig.TRAKT_CLIENT_ID.trim() }
        val cleanSecret = clientSecretInput.trim().ifBlank { BuildConfig.TRAKT_CLIENT_SECRET.trim() }
        pairingJob?.cancel()
        pairingJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    scrobblePairing = ScrobblePairingUiState(
                        service = "trakt",
                        isRequestingCode = true
                    )
                )
            }
            val codeResult = ScrobbleManager.requestTraktDeviceCode(cleanId)
            val prompt = codeResult.getOrElse { err ->
                _uiState.update {
                    it.copy(
                        scrobblePairing = ScrobblePairingUiState(
                            service = "trakt",
                            error = err.message ?: "Unable to reach Trakt."
                        )
                    )
                }
                return@launch
            }
            _uiState.update {
                it.copy(
                    scrobblePairing = ScrobblePairingUiState(
                        service = "trakt",
                        prompt = prompt,
                        isPolling = true
                    )
                )
            }
            var intervalSec = prompt.intervalSec.coerceAtLeast(2)
            val deadlineMs = System.currentTimeMillis() + prompt.expiresInSec * 1000L
            while (isActive && System.currentTimeMillis() < deadlineMs) {
                delay(intervalSec * 1000L)
                when (val outcome = ScrobbleManager.pollTraktDeviceToken(cleanId, cleanSecret, prompt.deviceCode)) {
                    DevicePollOutcome.Pending -> Unit
                    DevicePollOutcome.SlowDown -> intervalSec += 2
                    is DevicePollOutcome.Success -> {
                        withContext(Dispatchers.IO) {
                            sessionManager.saveTraktSession(outcome.session)
                        }
                        _uiState.update {
                            it.copy(
                                traktSession = outcome.session,
                                scrobblePairing = null
                            )
                        }
                        return@launch
                    }
                    is DevicePollOutcome.Failed -> {
                        _uiState.update {
                            it.copy(
                                scrobblePairing = ScrobblePairingUiState(
                                    service = "trakt",
                                    error = outcome.message
                                )
                            )
                        }
                        return@launch
                    }
                }
            }
            _uiState.update {
                it.copy(
                    scrobblePairing = ScrobblePairingUiState(
                        service = "trakt",
                        error = "Trakt pairing timed out. Try again."
                    )
                )
            }
        }
    }

    fun startSimklPairing(clientIdInput: String) {
        val cleanId = clientIdInput.trim().ifBlank { BuildConfig.SIMKL_CLIENT_ID.trim() }
        pairingJob?.cancel()
        pairingJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    scrobblePairing = ScrobblePairingUiState(
                        service = "simkl",
                        isRequestingCode = true
                    )
                )
            }
            val codeResult = ScrobbleManager.requestSimklPin(cleanId)
            val prompt = codeResult.getOrElse { err ->
                _uiState.update {
                    it.copy(
                        scrobblePairing = ScrobblePairingUiState(
                            service = "simkl",
                            error = err.message ?: "Unable to reach Simkl."
                        )
                    )
                }
                return@launch
            }
            _uiState.update {
                it.copy(
                    scrobblePairing = ScrobblePairingUiState(
                        service = "simkl",
                        prompt = prompt,
                        isPolling = true
                    )
                )
            }
            val intervalSec = prompt.intervalSec.coerceAtLeast(3)
            val deadlineMs = System.currentTimeMillis() + prompt.expiresInSec * 1000L
            while (isActive && System.currentTimeMillis() < deadlineMs) {
                delay(intervalSec * 1000L)
                when (val outcome = ScrobbleManager.pollSimklPinToken(cleanId, prompt.userCode)) {
                    DevicePollOutcome.Pending -> Unit
                    DevicePollOutcome.SlowDown -> delay(2000L)
                    is DevicePollOutcome.Success -> {
                        withContext(Dispatchers.IO) {
                            sessionManager.saveSimklSession(outcome.session)
                        }
                        _uiState.update {
                            it.copy(
                                simklSession = outcome.session,
                                scrobblePairing = null
                            )
                        }
                        return@launch
                    }
                    is DevicePollOutcome.Failed -> {
                        _uiState.update {
                            it.copy(
                                scrobblePairing = ScrobblePairingUiState(
                                    service = "simkl",
                                    error = outcome.message
                                )
                            )
                        }
                        return@launch
                    }
                }
            }
            _uiState.update {
                it.copy(
                    scrobblePairing = ScrobblePairingUiState(
                        service = "simkl",
                        error = "Simkl PIN expired. Try again."
                    )
                )
            }
        }
    }

    fun cancelScrobblePairing() {
        pairingJob?.cancel()
        pairingJob = null
        _uiState.update { it.copy(scrobblePairing = null) }
    }

    fun disconnectTrakt() {
        pairingJob?.cancel()
        sessionManager.clearTraktSession()
        _uiState.update { it.copy(traktSession = ScrobbleServiceSession(), scrobblePairing = null) }
    }

    fun disconnectSimkl() {
        pairingJob?.cancel()
        sessionManager.clearSimklSession()
        _uiState.update { it.copy(simklSession = ScrobbleServiceSession(), scrobblePairing = null) }
    }

    fun checkForUpdateManually(onFoundOpenDialog: () -> Unit = {}) {
        val current = _uiState.value
        if (current.checkingUpdate) return
        if (current.availableUpdate != null) {
            _uiState.update { it.copy(showUpdateDialog = true) }
            onFoundOpenDialog()
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(checkingUpdate = true, updateStatusNote = null) }
            val found = AppUpdater.checkForUpdate()
            if (found != null) {
                _uiState.update {
                    it.copy(
                        checkingUpdate = false,
                        availableUpdate = found,
                        showUpdateDialog = true
                    )
                }
                onFoundOpenDialog()
            } else {
                _uiState.update {
                    it.copy(
                        checkingUpdate = false,
                        updateStatusNote = "NotJustFin v${BuildConfig.VERSION_NAME} is up to date."
                    )
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        _uiState.update { state ->
            if (!state.updateProgress.isDownloading) state.copy(showUpdateDialog = false) else state
        }
    }

    fun downloadOrInstallUpdate(context: Context) {
        val state = _uiState.value
        val rel = state.availableUpdate ?: return
        if (state.installLaunchStatus == InstallLaunchStatus.SIGNATURE_MISMATCH) {
            AppUpdater.openReleasePage(context, rel)
            return
        }
        val readyFile = state.updateProgress.downloadedFile
        if (readyFile != null && readyFile.exists()) {
            val status = AppUpdater.launchApkInstaller(context, readyFile)
            if (status == InstallLaunchStatus.INVALID_APK) {
                runCatching { readyFile.delete() }
                _uiState.update {
                    it.copy(
                        installLaunchStatus = status,
                        updateProgress = UpdateDownloadProgress()
                    )
                }
            } else {
                _uiState.update { it.copy(installLaunchStatus = status) }
            }
        } else {
            _uiState.update { it.copy(installLaunchStatus = null) }
            viewModelScope.launch {
                val file = AppUpdater.downloadApk(context, rel) { prog ->
                    _uiState.update { it.copy(updateProgress = prog) }
                }
                if (file != null) {
                    val status = AppUpdater.launchApkInstaller(context, file)
                    if (status == InstallLaunchStatus.INVALID_APK) {
                        runCatching { file.delete() }
                        _uiState.update {
                            it.copy(
                                installLaunchStatus = status,
                                updateProgress = UpdateDownloadProgress()
                            )
                        }
                    } else {
                        _uiState.update { it.copy(installLaunchStatus = status) }
                    }
                }
            }
        }
    }

    fun bypassSignatureAndInstall(context: Context) {
        if (!BuildConfig.DEBUG) return
        val file = _uiState.value.updateProgress.downloadedFile ?: return
        if (!file.exists()) return
        val status = AppUpdater.launchApkInstaller(
            context = context,
            apkFile = file,
            bypassSignatureCheck = BuildConfig.DEBUG
        )
        _uiState.update { it.copy(installLaunchStatus = status) }
    }

    private fun UnifiedMediaItem.matchesSmbSeriesOrPath(other: UnifiedMediaItem): Boolean {
        return (smbRelativePath != null && smbRelativePath == other.smbRelativePath) ||
            (smbSeriesKey != null && other.smbEpisodes.any { ep -> smbEpisodes.any { it.id == ep.id } })
    }

    private suspend fun findNextJellyfinEpisode(session: ServerSession, episode: JellyfinItem): UnifiedMediaItem? {
        val seriesId = episode.seriesId ?: return null
        return runSuspendCatching {
            val service = JellyfinClient.createService(session.serverUrl)
            val auth = JellyfinClient.authHeader(session.deviceId, session.accessToken)
            val seasonEps = service.getSeriesEpisodes(
                authHeader = auth,
                seriesId = seriesId,
                userId = session.userId,
                seasonId = episode.seasonId
            ).items
            val idx = seasonEps.indexOfFirst { it.id == episode.id }
            if (idx >= 0 && idx + 1 < seasonEps.size) {
                return@runSuspendCatching UnifiedMediaMapper.fromJellyfin(session, seasonEps[idx + 1])
            }
            // Season finale rollover: fetch all episodes across seasons and advance to the next season's E1.
            val currentSeason = episode.seasonNumber ?: 0
            val allEps = service.getSeriesEpisodes(
                authHeader = auth,
                seriesId = seriesId,
                userId = session.userId,
                seasonId = null
            ).items
                .filter { ep ->
                    if (currentSeason >= 1) (ep.seasonNumber ?: 0) >= 1 else true
                }
                .sortedWith(compareBy({ it.seasonNumber ?: 0 }, { it.episodeNumber ?: 0 }, { it.name }))
            val allIdx = allEps.indexOfFirst { it.id == episode.id }
            if (allIdx >= 0 && allIdx + 1 < allEps.size) {
                UnifiedMediaMapper.fromJellyfin(session, allEps[allIdx + 1])
            } else {
                null
            }
        }.getOrNull()
    }

    private suspend fun findNextSmbEpisode(
        episode: UnifiedMediaItem,
        smbDb: SmbCatalogDatabase,
        shares: List<SmbShareConfig>
    ): UnifiedMediaItem? {
        val key = episode.smbSeriesKey ?: return null
        return withContext(Dispatchers.IO) {
            val sharesById = shares.associateBy { it.id }
            val sorted = smbDb.getAllMediaItems()
                .filter { it.seriesKey == key }
                .sortedWith(compareBy({ it.seasonNumber ?: 0 }, { it.episodeNumber ?: 0 }, { it.fileName }))
            val idx = sorted.indexOfFirst { it.id == episode.id }
            if (idx >= 0 && idx + 1 < sorted.size) {
                val next = sorted[idx + 1]
                UnifiedMediaMapper.fromSmbRecord(next, sharesById[next.shareId])
            } else null
        }
    }

    // --- Continue Watching Quick Actions ---

    fun markContinueWatchingPlayed(item: UnifiedMediaItem) {
        val session = _uiState.value.session
        _uiState.update { state ->
            state.copy(resumeItems = state.resumeItems.filterNot { it.id == item.id })
        }
        viewModelScope.launch(Dispatchers.IO) {
            runSuspendCatching {
                when {
                    item.origin == MediaOrigin.SMB || item.id.startsWith("smb:") -> {
                        val durMs = (item.runtimeSeconds * 1000L).coerceAtLeast(60_000L)
                        smbDb.updatePlaybackProgress(item.id, durMs, durMs, true)
                    }
                    session != null -> {
                        val jfId = item.jellyfinItem?.id ?: item.id.removePrefix("jf:")
                        val service = JellyfinClient.createService(session.serverUrl)
                        val auth = JellyfinClient.authHeader(session.deviceId, session.accessToken)
                        service.markPlayed(auth, session.userId, jfId)
                    }
                }
                if (_uiState.value.playbackPreferences.autoDeleteWatchedDownloads &&
                    OfflineDownloadManager.getCompletedDownload(item.id) != null
                ) {
                    OfflineDownloadManager.cancelOrDeleteDownload(getApplication(), item.id)
                }
            }
            withContext(Dispatchers.Main) {
                refreshLibrary()
            }
        }
    }

    fun removeFromContinueWatching(item: UnifiedMediaItem) {
        val session = _uiState.value.session
        _uiState.update { state ->
            state.copy(resumeItems = state.resumeItems.filterNot { it.id == item.id })
        }
        viewModelScope.launch(Dispatchers.IO) {
            runSuspendCatching {
                when {
                    item.origin == MediaOrigin.OFFLINE || !item.localFilePath.isNullOrBlank() -> {
                        OfflineDownloadManager.updateOfflinePosition(
                            getApplication(),
                            item.id,
                            0L,
                            item.runtimeSeconds * 1000L
                        )
                        if (item.id.startsWith("smb:")) {
                            smbDb.clearPlaybackProgress(item.id)
                        }
                    }
                    item.origin == MediaOrigin.SMB || item.id.startsWith("smb:") -> {
                        smbDb.clearPlaybackProgress(item.id)
                    }
                    session != null -> {
                        val jfId = item.jellyfinItem?.id ?: item.id.removePrefix("jf:")
                        val service = JellyfinClient.createService(session.serverUrl)
                        val auth = JellyfinClient.authHeader(session.deviceId, session.accessToken)
                        service.reportPlaybackStopped(
                            auth,
                            PlaybackProgressPayload(
                                itemId = jfId,
                                mediaSourceId = item.jellyfinItem?.primaryMediaSource?.id ?: jfId,
                                positionTicks = 0L,
                                isPaused = true
                            )
                        )
                    }
                }
            }
            withContext(Dispatchers.Main) {
                refreshLibrary()
            }
        }
    }

    fun openParentSeries(episode: UnifiedMediaItem) {
        val cached = resolveDetailTargetFromCache(_uiState.value, episode)
        if (cached != null) {
            selectItem(cached)
            return
        }
        viewModelScope.launch {
            val resolved = resolveDetailTargetAsync(episode)
            if (resolved != null) {
                selectItem(resolved)
            } else {
                selectItem(episode)
            }
        }
    }

    // --- Discovery: More Like This & Cast Filmography ---

    suspend fun loadSimilarItems(item: UnifiedMediaItem): List<UnifiedMediaItem> = withContext(Dispatchers.IO) {
        val session = _uiState.value.session
        val results = LinkedHashMap<String, UnifiedMediaItem>()
        if (item.origin == MediaOrigin.JELLYFIN && session != null) {
            runSuspendCatching {
                val jfId = item.jellyfinItem?.id ?: item.id.removePrefix("jf:")
                val service = JellyfinClient.createService(session.serverUrl)
                val auth = JellyfinClient.authHeader(session.deviceId, session.accessToken)
                service.getSimilarItems(auth, jfId, session.userId, limit = 14).items
                    .map { UnifiedMediaMapper.fromJellyfin(session, it) }
                    .forEach { sim -> if (sim.id != item.id) results[sim.id] = sim }
            }
        }
        val localSimilar = SimilarMediaScorer.findSimilar(
            target = item,
            candidates = _uiState.value.libraryItems,
            limit = 14
        )
        for (sim in localSimilar) {
            results.putIfAbsent(sim.id, sim)
        }
        results.values.take(14)
    }

    suspend fun loadCastFilmography(person: PersonInfo): List<UnifiedMediaItem> = withContext(Dispatchers.IO) {
        val session = _uiState.value.session
        val results = LinkedHashMap<String, UnifiedMediaItem>()
        if (session != null) {
            runSuspendCatching {
                val service = JellyfinClient.createService(session.serverUrl)
                val auth = JellyfinClient.authHeader(session.deviceId, session.accessToken)
                val personId = person.id?.takeIf { it.isNotBlank() }
                service.getItemsByPerson(
                    authHeader = auth,
                    userId = session.userId,
                    personIds = personId,
                    person = if (personId == null) person.name else null,
                    limit = 30
                ).items
                    .map { UnifiedMediaMapper.fromJellyfin(session, it) }
                    .forEach { results[it.id] = it }
            }
        }
        val targetName = person.name.trim()
        if (targetName.isNotBlank()) {
            _uiState.value.libraryItems
                .filter { media ->
                    media.cast.any { c -> c.name.equals(targetName, ignoreCase = true) }
                }
                .forEach { results.putIfAbsent(it.id, it) }
        }
        results.values.sortedByDescending { it.productionYear ?: 0 }
    }

    // --- Per-Series Track Memory ---

    fun getSeriesTrackMemory(seriesKey: String): SeriesTrackPreference? =
        sessionManager.getSeriesTrackPreference(seriesKey)

    fun saveSeriesTrackMemory(
        seriesKey: String,
        audioLanguage: String? = null,
        audioTitleHint: String? = null,
        subtitleLanguage: String? = null,
        subtitleTitleHint: String? = null
    ) {
        sessionManager.updateSeriesTrackPreference(
            seriesKey = seriesKey,
            audioLanguage = audioLanguage,
            audioTitleHint = audioTitleHint,
            subtitleLanguage = subtitleLanguage,
            subtitleTitleHint = subtitleTitleHint
        )
    }

    // --- Local JSON Backup & Restore ---

    suspend fun exportBackupJson(
        includeSmbPasswords: Boolean,
        passphrase: String? = null
    ): String = withContext(Dispatchers.IO) {
        val jellyfinServers = sessionManager.loadSavedSessions().map { s ->
            BackupJellyfinServer(
                serverUrl = s.serverUrl,
                serverName = s.serverName,
                username = s.username,
                userId = s.userId,
                accessToken = if (includeSmbPasswords) s.accessToken else "",
                deviceId = if (includeSmbPasswords) s.deviceId else ""
            )
        }
        val cleanPass = passphrase?.takeIf { it.isNotBlank() }
        if (cleanPass != null) {
            NotJustFinBackupCodec.encodeEncrypted(
                playbackPreferences = _uiState.value.playbackPreferences,
                seriesTrackPreferences = sessionManager.loadSeriesTrackPreferences(),
                smbShares = sessionManager.loadSmbShares(),
                indexedFolders = smbDb.getIndexedFolders(),
                smbMediaRecords = smbDb.getAllMediaItems(),
                includeSmbPasswords = includeSmbPasswords,
                jellyfinServers = jellyfinServers,
                passphrase = cleanPass
            )
        } else {
            NotJustFinBackupCodec.encode(
                playbackPreferences = _uiState.value.playbackPreferences,
                seriesTrackPreferences = sessionManager.loadSeriesTrackPreferences(),
                smbShares = sessionManager.loadSmbShares(),
                indexedFolders = smbDb.getIndexedFolders(),
                smbMediaRecords = smbDb.getAllMediaItems(),
                includeSmbPasswords = includeSmbPasswords,
                jellyfinServers = jellyfinServers
            )
        }
    }

    suspend fun exportBackupToSmb(
        share: SmbShareConfig,
        folderRelativePath: String,
        includeSmbPasswords: Boolean,
        passphrase: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            val json = exportBackupJson(
                includeSmbPasswords = includeSmbPasswords,
                passphrase = passphrase
            )
            val cleanFolder = SmbClientManager.sanitizeRelativePath(folderRelativePath)
            val targetPath = if (cleanFolder.isBlank()) {
                "notjustfin-backup.json"
            } else {
                "$cleanFolder\\notjustfin-backup.json"
            }
            SmbClientManager.writeTextFile(share, targetPath, json).getOrThrow()
            val displayPath = "/${share.shareName}/" + targetPath.replace('\\', '/')
            if (!passphrase.isNullOrBlank()) {
                "Encrypted backup saved to $displayPath"
            } else {
                "Backup saved to $displayPath"
            }
        }
    }

    /**
     * Two-way timestamp last-write-wins sync for SMB watch progress, watched status, and favorites
     * via `notjustfin-watch-sync.json` stored on a connected SMB share.
     */
    suspend fun syncSmbWatchProgress(shareIdOverride: String? = null): Result<String> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            val prefs = _uiState.value.playbackPreferences
            val shares = sessionManager.loadSmbShares()
            val targetShareId = shareIdOverride?.takeIf { it.isNotBlank() } ?: prefs.smbWatchSyncShareId
            val targetShare = shares.firstOrNull { it.id == targetShareId }
                ?: shares.firstOrNull()
                ?: error("No connected SMB share available for watch-progress sync.")
            val syncPath = SmbClientManager.sanitizeRelativePath(prefs.smbWatchSyncRelativePath)
                .ifBlank { "notjustfin-watch-sync.json" }

            val sharesById = shares.associateBy { it.id }
            val localRecords = smbDb.getAllMediaItems()
            val localEntries = localRecords.mapNotNull { rec ->
                val share = sharesById[rec.shareId] ?: return@mapNotNull null
                WatchSyncEntry(
                    shareHost = share.host,
                    shareName = share.shareName,
                    relativePath = rec.relativePath,
                    positionMs = rec.positionMs,
                    durationMs = rec.durationMs,
                    watched = rec.watched,
                    favorite = rec.favorite,
                    updatedMs = rec.updatedMs
                )
            }

            val remoteJson = SmbClientManager.readTextFileOrNull(targetShare, syncPath).getOrThrow()
            val remoteEntries = if (remoteJson == null) {
                emptyList()
            } else {
                if (remoteJson.isBlank()) {
                    error("Remote watch-sync file '$syncPath' is empty. Sync aborted to prevent overwriting watch history.")
                }
                runCatching { WatchSyncCodec.decode(remoteJson).entries }.getOrElse { err ->
                    throw IllegalStateException(
                        "Remote watch-sync file '$syncPath' is corrupted or unreadable (${err.message ?: "parse error"}). Sync aborted to prevent overwriting watch history.",
                        err
                    )
                }
            }

            val mergeResult = WatchSyncCodec.merge(localEntries, remoteEntries)
            if (mergeResult.remoteWins.isNotEmpty()) {
                val localByKey = localRecords.mapNotNull { rec ->
                    val share = sharesById[rec.shareId] ?: return@mapNotNull null
                    val key = "${share.host.trim().lowercase()}|${share.shareName.trim().lowercase()}|${SmbPruneDiff.normalizePath(rec.relativePath)}"
                    key to rec
                }.toMap()
                for (win in mergeResult.remoteWins) {
                    val rec = localByKey[win.syncKey()] ?: continue
                    smbDb.upsertMediaItem(
                        rec.copy(
                            positionMs = win.positionMs,
                            durationMs = if (win.durationMs > 0L) win.durationMs else rec.durationMs,
                            watched = win.watched,
                            favorite = win.favorite,
                            updatedMs = win.updatedMs
                        )
                    )
                }
            }

            val encoded = WatchSyncCodec.encode(mergeResult.mergedEntries)
            SmbClientManager.writeTextFileAtomic(targetShare, syncPath, encoded).getOrThrow()

            if (mergeResult.localChangedCount > 0) {
                withContext(Dispatchers.Main) {
                    refreshLibrary()
                }
            }
            "Synced with ${targetShare.displayName}: ${mergeResult.localChangedCount} updated locally, ${mergeResult.remoteUpdatedCount} pushed."
        }
    }

    suspend fun importBackupJson(
        rawJson: String,
        passphrase: String? = null
    ): Result<NotJustFinBackupImportSummary> = withContext(Dispatchers.IO) {
        runSuspendCatching {
            val payload = NotJustFinBackupCodec.decode(rawJson, passphrase = passphrase)

            // Restore playback preferences & merge per-series track memory
            sessionManager.savePlaybackPreferences(payload.playbackPreferences)
            if (payload.seriesTrackPreferences.isNotEmpty()) {
                val mergedTracks = sessionManager.loadSeriesTrackPreferences().toMutableMap()
                mergedTracks.putAll(payload.seriesTrackPreferences)
                sessionManager.saveSeriesTrackPreferences(mergedTracks)
            }

            // Restore Jellyfin server sessions (when tokens are included) or prefill last server hints
            val defaultDeviceId = sessionManager.getOrCreateDeviceId()
            val fullJellyfinSessions = payload.jellyfinServers.mapNotNull { entry ->
                if (entry.serverUrl.isBlank() || entry.userId.isBlank() || entry.accessToken.isBlank()) {
                    null
                } else {
                    ServerSession(
                        serverUrl = entry.serverUrl,
                        serverName = entry.serverName.ifBlank { "Jellyfin" },
                        userId = entry.userId,
                        username = entry.username.ifBlank { "User" },
                        accessToken = entry.accessToken,
                        deviceId = entry.deviceId.ifBlank { defaultDeviceId }
                    )
                }
            }
            val updatedSessions = if (fullJellyfinSessions.isNotEmpty()) {
                sessionManager.saveRestoredSessions(fullJellyfinSessions)
            } else {
                sessionManager.loadSavedSessions()
            }
            payload.jellyfinServers.firstOrNull()?.let { hint ->
                if (hint.serverUrl.isNotBlank()) {
                    sessionManager.saveLastServerHints(hint.serverUrl, hint.username)
                }
            }

            // Merge SMB shares preserving local share IDs (when host+share match) and remapping folder/record IDs
            val existingShares = sessionManager.loadSmbShares()
            val mergeResult = SmbBackupMergePlanner.merge(
                existingShares = existingShares,
                incomingShares = payload.smbShares,
                incomingFolders = payload.indexedFolders,
                incomingRecords = payload.smbMediaRecords
            )
            if (payload.smbShares.isNotEmpty()) {
                sessionManager.saveSmbShares(mergeResult.mergedShares)
            }

            // Restore remapped indexed SMB folders and SMB media records (including watch progress/favorites)
            for (folder in mergeResult.remappedFolders) {
                smbDb.upsertIndexedFolder(folder)
            }
            for (record in mergeResult.remappedMediaRecords) {
                smbDb.upsertMediaItem(record)
            }

            val updatedFolders = smbDb.getIndexedFolders()
            val currentActiveSession = sessionManager.loadSession()
            withContext(Dispatchers.Main) {
                _uiState.update { state ->
                    state.copy(
                        playbackPreferences = payload.playbackPreferences,
                        savedSessions = updatedSessions,
                        session = state.session ?: currentActiveSession,
                        smbShares = mergeResult.mergedShares,
                        indexedFolders = updatedFolders,
                        smbSetupDismissed = state.smbSetupDismissed || mergeResult.mergedShares.isNotEmpty()
                    )
                }
                refreshLibrary()
            }

            NotJustFinBackupImportSummary(
                sharesRestored = payload.smbShares.size,
                foldersRestored = mergeResult.remappedFolders.size,
                mediaRecordsRestored = mergeResult.remappedMediaRecords.size,
                seriesTrackPrefsRestored = payload.seriesTrackPreferences.size,
                jellyfinServersRestored = payload.jellyfinServers.size
            )
        }
    }
}
