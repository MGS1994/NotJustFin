package com.notjustfin.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notjustfin.android.data.AppSourceMode
import com.notjustfin.android.data.SmbShareConfig
import com.notjustfin.android.data.UnifiedMediaItem
import com.notjustfin.android.data.UnifiedMediaMapper
import com.notjustfin.android.smb.DiscoveredSmbHost
import com.notjustfin.android.smb.IndexedSmbFolder
import com.notjustfin.android.smb.MetadataSearchCandidate
import com.notjustfin.android.smb.OpenMetadataClient
import com.notjustfin.android.smb.SmbCatalogDatabase
import com.notjustfin.android.smb.SmbClientManager
import com.notjustfin.android.smb.SmbNetworkScanner
import com.notjustfin.android.smb.SmbRemoteEntry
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
import com.notjustfin.android.ui.theme.HairlineBorder
import com.notjustfin.android.ui.theme.ObsidianBg
import com.notjustfin.android.ui.theme.TextMuted
import com.notjustfin.android.ui.theme.TextPrimary
import com.notjustfin.android.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * First-launch 3-option mode picker: Jellyfin, SMB (Nova-style), or Both.
 * Uses the Expressive split-pane TV wizard with explicit Up/Down focus routing and live contextual tips.
 */
@Composable
fun SourceModeOnboardingScreen(
    onSelectMode: (AppSourceMode) -> Unit,
    onRestoreFromSmb: (() -> Unit)? = null
) {
    val isTv = LocalIsTv.current
    var focusedMode by remember { mutableStateOf(AppSourceMode.JELLYFIN) }

    val jfFocus = remember { FocusRequester() }
    val smbFocus = remember { FocusRequester() }
    val bothFocus = remember { FocusRequester() }
    val restoreFocus = remember { FocusRequester() }

    LaunchedEffect(isTv) {
        if (isTv) {
            delay(80)
            runCatching { jfFocus.requestFocus() }
        }
    }

    val (tipTitle, tipBody) = when (focusedMode) {
        AppSourceMode.JELLYFIN ->
            "JELLYFIN MEDIA SERVER" to "Pair effortlessly with Quick Connect from your phone, enjoy server watch-status sync, and Direct Play."
        AppSourceMode.SMB ->
            "SMB LOCAL NETWORK SHARES" to "Auto-discover Windows PCs and NAS drives on Wi-Fi with automatic movie & TV poster scraping."
        AppSourceMode.BOTH ->
            "UNIFIED CINEMA LIBRARY" to "Combine your Jellyfin libraries and local SMB shares into one seamless all-codec cinema player."
    }

    OnboardingWizardShell(
        currentStep = 1,
        title = "Welcome to NotJustFin",
        subtitle = "Choose how you want to stream your media. You can change or add sources anytime in settings.",
        tipTitle = tipTitle,
        tipBody = tipBody
    ) {
        Text(
            text = "SELECT YOUR MEDIA SOURCE",
            color = TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        SourceOptionCard(
            icon = Icons.Default.Dns,
            title = "Jellyfin Server",
            subtitle = "Stream from your self-hosted Jellyfin server with Quick Connect and watch sync.",
            recommended = false,
            modifier = Modifier
                .focusRequester(jfFocus)
                .focusProperties {
                    down = smbFocus
                },
            onFocused = { focusedMode = AppSourceMode.JELLYFIN },
            onClick = { onSelectMode(AppSourceMode.JELLYFIN) }
        )

        Spacer(Modifier.height(12.dp))

        SourceOptionCard(
            icon = Icons.Default.Storage,
            title = "SMB Network Shares",
            subtitle = "Browse NAS or PC folders and auto-scrape Movies & TV posters like Nova Video Player.",
            recommended = false,
            modifier = Modifier
                .focusRequester(smbFocus)
                .focusProperties {
                    up = jfFocus
                    down = bothFocus
                },
            onFocused = { focusedMode = AppSourceMode.SMB },
            onClick = { onSelectMode(AppSourceMode.SMB) }
        )

        Spacer(Modifier.height(12.dp))

        SourceOptionCard(
            icon = Icons.Default.Layers,
            title = "Both (Jellyfin + SMB)",
            subtitle = "Unify your Jellyfin libraries and local SMB shares in one all-codec cinema player.",
            recommended = true,
            modifier = Modifier
                .focusRequester(bothFocus)
                .focusProperties {
                    up = smbFocus
                    if (onRestoreFromSmb != null) down = restoreFocus
                },
            onFocused = { focusedMode = AppSourceMode.BOTH },
            onClick = { onSelectMode(AppSourceMode.BOTH) }
        )

        if (onRestoreFromSmb != null) {
            Spacer(Modifier.height(14.dp))
            val restoreShape = RoundedCornerShape(16.dp)
            Surface(
                color = CarbonElevated.copy(alpha = 0.6f),
                shape = restoreShape,
                border = BorderStroke(1.dp, CinemaAmber.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(restoreFocus)
                    .focusProperties { up = bothFocus }
                    .bouncyClickable(
                        scaleDown = 0.97f,
                        focusShape = restoreShape,
                        focusScale = 1.02f,
                        onClick = onRestoreFromSmb
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SettingsBackupRestore,
                        contentDescription = null,
                        tint = CinemaAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Restore Backup from SMB Share",
                        color = CinemaAmber,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    recommended: Boolean,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    val cardShape = RoundedCornerShape(20.dp)
    Surface(
        color = if (recommended) ExpressiveIndigoGlow.copy(alpha = 0.88f) else CarbonElevated.copy(alpha = 0.72f),
        shape = cardShape,
        border = BorderStroke(
            width = 1.dp,
            color = if (recommended) ExpressiveIndigo.copy(alpha = 0.65f) else HairlineBorder
        ),
        modifier = modifier
            .fillMaxWidth()
            .bouncyClickable(
                scaleDown = 0.97f,
                focusShape = cardShape,
                focusScale = 1.03f,
                onFocused = onFocused,
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (recommended) {
                            Brush.linearGradient(colors = listOf(ExpressiveIndigo, ElectricCyan))
                        } else {
                            Brush.linearGradient(colors = listOf(ExpressiveIndigoContainer, ExpressiveIndigoContainer))
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (recommended) ObsidianBg else ElectricCyan,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (recommended) {
                        Surface(
                            color = ExpressiveIndigoContainer,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "ALL-IN-ONE",
                                color = ElectricCyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = ElectricCyan.copy(alpha = 0.8f),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/**
 * Full Nova-style SMB Network Discovery, Share Manager, Folder Browser, and Folder Indexer.
 * Used both in the initial SMB setup wizard and as the live "Folders" tab in the main app.
 */
@Composable
fun SmbFoldersAndManagerScreen(
    shares: List<SmbShareConfig>,
    indexedFolders: List<IndexedSmbFolder>,
    scrapeProgress: SmbScrapeProgress,
    smbDb: SmbCatalogDatabase,
    isSetupFlow: Boolean,
    onAddOrUpdateShare: (SmbShareConfig) -> Unit,
    onDeleteShare: (SmbShareConfig) -> Unit,
    onIndexAndScrapeFolder: (SmbShareConfig, String, String) -> Unit,
    onRemoveIndexedFolder: (String) -> Unit,
    onRescanAll: () -> Unit,
    onPlayRawVideo: (UnifiedMediaItem) -> Unit,
    onFinishSetup: (() -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
    railFocusRequester: FocusRequester? = null,
    contentFocusRequester: FocusRequester? = null
) {
    val context = LocalContext.current
    val isTv = LocalIsTv.current
    val horizontalPad = if (isTv) 40.dp else 20.dp
    val scope = rememberCoroutineScope()

    var activeShare by remember { mutableStateOf<SmbShareConfig?>(null) }
    var currentPath by remember { mutableStateOf("") }
    var dirEntries by remember { mutableStateOf<List<SmbRemoteEntry>>(emptyList()) }
    var loadingDir by remember { mutableStateOf(false) }
    var dirError by remember { mutableStateOf<String?>(null) }

    var discoveredHosts by remember { mutableStateOf<List<DiscoveredSmbHost>>(emptyList()) }
    var scanningLan by remember { mutableStateOf(false) }
    var showAddShareDialog by remember { mutableStateOf(false) }
    var prefillHost by remember { mutableStateOf("") }
    var indexTargetPath by remember { mutableStateOf<String?>(null) }

    var setupTipTitle by remember { mutableStateOf("AUTO-DISCOVER YOUR NAS OR PC") }
    var setupTipBody by remember {
        mutableStateOf("Run a quick Wi-Fi scan to detect Samba shares on your network, or enter your host IP manually.")
    }

    val backFocus = remember { FocusRequester() }
    val scanFocus = remember { FocusRequester() }
    val addManualFocus = remember { FocusRequester() }
    val finishFocus = remember { FocusRequester() }
    val dirBackFocus = remember { FocusRequester() }
    val dirRefreshFocus = remember { FocusRequester() }
    val fallbackBrowseFocus = remember { FocusRequester() }
    val browseEntryFocus = contentFocusRequester ?: fallbackBrowseFocus
    var wasBrowsingShare by remember { mutableStateOf(false) }

    fun triggerLanScan() {
        if (scanningLan) return
        scanningLan = true
        discoveredHosts = emptyList()
        scope.launch {
            val found = SmbNetworkScanner.scanLanForSmbHosts(context) { host ->
                scope.launch {
                    if (discoveredHosts.none { it.ip == host.ip }) {
                        discoveredHosts = discoveredHosts + host
                    }
                }
            }
            discoveredHosts = found
            scanningLan = false
        }
    }

    // Back key navigates up folders when browsing an SMB share, or returns to source picker during setup
    BackHandler(enabled = activeShare != null || (isSetupFlow && onOpenSettings != null)) {
        if (activeShare != null) {
            if (currentPath.isBlank()) {
                activeShare = null
            } else {
                currentPath = SmbClientManager.parentPath(currentPath)
            }
        } else {
            onOpenSettings?.invoke()
        }
    }

    // Keep TV D-pad focus cleanly anchored when entering setup, entering an SMB share, or returning to shares
    LaunchedEffect(isTv, isSetupFlow, activeShare?.id, currentPath) {
        if (!isTv) return@LaunchedEffect
        val share = activeShare
        if (share != null) {
            wasBrowsingShare = true
            delay(80)
            runCatching { browseEntryFocus.requestFocus() }
        } else if (isSetupFlow) {
            wasBrowsingShare = false
            delay(80)
            runCatching { scanFocus.requestFocus() }
        } else if (wasBrowsingShare) {
            wasBrowsingShare = false
            delay(80)
            runCatching { browseEntryFocus.requestFocus() }
        }
    }

    // Load directory entries whenever user enters a share or subfolder
    LaunchedEffect(activeShare?.id, currentPath) {
        val sh = activeShare ?: return@LaunchedEffect
        loadingDir = true
        dirError = null
        runCatching {
            SmbClientManager.listDirectory(sh, currentPath)
        }.onSuccess { list ->
            dirEntries = list
        }.onFailure { err ->
            dirError = err.message ?: "Unable to read SMB directory."
            dirEntries = emptyList()
        }
        loadingDir = false
    }

    if (isSetupFlow && activeShare == null) {
        // Redesigned Split-Pane Expressive SMB Onboarding Wizard
        OnboardingWizardShell(
            currentStep = 2,
            title = "Connect SMB Shares",
            subtitle = "Link a NAS or PC folder on your Wi-Fi to browse and auto-scrape Movies & TV posters.",
            tipTitle = setupTipTitle,
            tipBody = setupTipBody,
            onBack = onOpenSettings,
            backLabel = "Sources",
            backFocusRequester = backFocus,
            backDownFocusRequester = scanFocus,
            backRightFocusRequester = scanFocus
        ) {
            Text(
                text = "DISCOVER OR ADD A SHARE",
                color = TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            if (isTv) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ExpressiveFocusButton(
                        text = if (scanningLan) "Scanning Wi-Fi..." else "Scan Local Network",
                        icon = Icons.Default.WifiFind,
                        enabled = !scanningLan,
                        primary = true,
                        onFocused = {
                            setupTipTitle = "SCAN LOCAL NETWORK"
                            setupTipBody = "Press OK to find Windows PCs, NAS boxes, and routers broadcasting SMB shares on your LAN."
                        },
                        onClick = ::triggerLanScan,
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(scanFocus)
                            .focusProperties {
                                if (onOpenSettings != null) {
                                    up = backFocus
                                    left = backFocus
                                }
                                right = addManualFocus
                                if (discoveredHosts.isEmpty() && shares.isEmpty() && onFinishSetup != null) {
                                    down = finishFocus
                                }
                            }
                    )
                    ExpressiveFocusButton(
                        text = "Add Share Manually",
                        icon = Icons.Default.Add,
                        primary = false,
                        onFocused = {
                            setupTipTitle = "MANUAL SMB SETUP"
                            setupTipBody = "Enter your server IP address, share name, and optional credentials directly."
                        },
                        onClick = {
                            prefillHost = ""
                            showAddShareDialog = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(addManualFocus)
                            .focusProperties {
                                if (onOpenSettings != null) {
                                    up = backFocus
                                }
                                left = scanFocus
                                if (discoveredHosts.isEmpty() && shares.isEmpty() && onFinishSetup != null) {
                                    down = finishFocus
                                }
                            }
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ExpressiveFocusButton(
                        text = if (scanningLan) "Scanning Wi-Fi..." else "Scan Local Network",
                        icon = Icons.Default.WifiFind,
                        enabled = !scanningLan,
                        primary = true,
                        onClick = ::triggerLanScan,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(scanFocus)
                            .focusProperties {
                                if (onOpenSettings != null) {
                                    up = backFocus
                                }
                                down = addManualFocus
                            }
                    )
                    ExpressiveFocusButton(
                        text = "Add Share Manually",
                        icon = Icons.Default.Add,
                        primary = false,
                        onClick = {
                            prefillHost = ""
                            showAddShareDialog = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(addManualFocus)
                            .focusProperties {
                                up = scanFocus
                                if (discoveredHosts.isEmpty() && shares.isEmpty() && onFinishSetup != null) {
                                    down = finishFocus
                                }
                            }
                    )
                }
            }

            if (scrapeProgress.isRunning) {
                Spacer(Modifier.height(14.dp))
                ScrapingStatusBanner(scrapeProgress)
            }

            if (discoveredHosts.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                Text(
                    text = "DISCOVERED DEVICES (${discoveredHosts.size})",
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    discoveredHosts.forEach { host ->
                        val rowShape = RoundedCornerShape(14.dp)
                        Surface(
                            color = CarbonElevated,
                            shape = rowShape,
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .bouncyClickable(
                                    scaleDown = 0.97f,
                                    focusShape = rowShape,
                                    focusScale = 1.02f,
                                    onFocused = {
                                        setupTipTitle = host.hostname.uppercase()
                                        setupTipBody = "Press OK to connect to ${host.ip} and choose your media share folder."
                                    }
                                ) {
                                    prefillHost = host.ip
                                    showAddShareDialog = true
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(host.hostname, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Text(host.ip, color = TextSecondary, fontSize = 12.sp)
                                }
                                Surface(
                                    color = ExpressiveIndigoContainer,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = "Connect",
                                        color = ElectricCyan,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = "CONNECTED SHARES (${shares.size})",
                color = TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            if (shares.isEmpty()) {
                Surface(
                    color = ObsidianBg.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
                    ) {
                        Text(
                            text = "No shares linked yet",
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Scan your Wi-Fi above, add a share manually, or skip to open NotJustFin right away.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    shares.forEach { share ->
                        val cardShape = RoundedCornerShape(16.dp)
                        Surface(
                            color = ExpressiveIndigoGlow.copy(alpha = 0.72f),
                            shape = cardShape,
                            border = BorderStroke(1.dp, ExpressiveIndigo.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .bouncyClickable(
                                    scaleDown = 0.98f,
                                    focusShape = cardShape,
                                    focusScale = 1.02f,
                                    onFocused = {
                                        setupTipTitle = share.displayName.uppercase()
                                        setupTipBody = "Press OK to browse folders inside this share and pick Movies or TV folders to auto-scrape."
                                    }
                                ) {
                                    activeShare = share
                                    currentPath = ""
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ExpressiveIndigoContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Storage, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(share.displayName, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "smb://${share.host}/${share.shareName}",
                                        color = TextSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Browse share",
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (onFinishSetup != null) {
                Spacer(Modifier.height(22.dp))
                ExpressiveFocusButton(
                    text = if (shares.isEmpty()) "Skip to Library" else "Open NotJustFin Library",
                    icon = Icons.Default.PlayArrow,
                    primary = shares.isNotEmpty(),
                    onFocused = {
                        setupTipTitle = if (shares.isEmpty()) "CONTINUE WITHOUT SMB" else "READY TO WATCH"
                        setupTipBody = if (shares.isEmpty()) {
                            "You can add SMB shares or connect Jellyfin anytime from the Folders or Sources menu."
                        } else {
                            "Enter your NotJustFin cinema library with your connected shares ready to browse and stream."
                        }
                    },
                    onClick = onFinishSetup,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(finishFocus)
                        .focusProperties {
                            if (onOpenSettings != null) {
                                left = backFocus
                            }
                            if (discoveredHosts.isEmpty() && shares.isEmpty()) {
                                up = if (isTv) scanFocus else addManualFocus
                            }
                        }
                )
            }
        }
    } else {
        // Active SMB Share Folder Browser OR Main-App Folders Tab
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
                .statusBarsPadding()
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = horizontalPad,
                        end = horizontalPad,
                        top = if (isTv) 28.dp else 12.dp,
                        bottom = if (isTv) 14.dp else 12.dp
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    if (activeShare != null) {
                        GlassIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Up folder",
                            onClick = {
                                if (currentPath.isBlank()) {
                                    activeShare = null
                                } else {
                                    currentPath = SmbClientManager.parentPath(currentPath)
                                }
                            },
                            modifier = Modifier
                                .focusRequester(dirBackFocus)
                                .focusProperties {
                                    if (railFocusRequester != null) left = railFocusRequester
                                    right = dirRefreshFocus
                                    down = browseEntryFocus
                                }
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Column {
                        Text(
                            text = activeShare?.displayName ?: "SMB Folders",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val shareHeader = activeShare
                        if (shareHeader != null) {
                            Text(
                                text = "/${shareHeader.shareName}" + if (currentPath.isNotBlank()) "/${currentPath.replace('\\', '/')}" else "",
                                color = TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (activeShare == null) {
                        GlassIconButton(
                            icon = Icons.Default.Add,
                            contentDescription = "Add SMB Share",
                            tint = ElectricCyan,
                            onClick = {
                                prefillHost = ""
                                showAddShareDialog = true
                            },
                            modifier = Modifier.focusProperties {
                                if (railFocusRequester != null) left = railFocusRequester
                            }
                        )
                    } else {
                        GlassIconButton(
                            icon = Icons.Default.Refresh,
                            contentDescription = "Refresh folder",
                            onClick = {
                                val sh = activeShare ?: return@GlassIconButton
                                scope.launch {
                                    loadingDir = true
                                    dirError = null
                                    runCatching { SmbClientManager.listDirectory(sh, currentPath) }
                                        .onSuccess { dirEntries = it }
                                        .onFailure { dirError = it.message }
                                    loadingDir = false
                                }
                            },
                            modifier = Modifier
                                .focusRequester(dirRefreshFocus)
                                .focusProperties {
                                    left = dirBackFocus
                                    down = browseEntryFocus
                                }
                        )
                    }
                }
            }

            if (scrapeProgress.isRunning) {
                Box(modifier = Modifier.padding(horizontal = horizontalPad, vertical = 6.dp)) {
                    ScrapingStatusBanner(scrapeProgress)
                }
            }

            val currentShare = activeShare
            if (currentShare != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPad, vertical = 6.dp)
                ) {
                    ExpressiveFocusButton(
                        text = "Index & Scrape This Folder",
                        icon = Icons.Default.Folder,
                        primary = true,
                        onClick = { indexTargetPath = currentPath },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(browseEntryFocus)
                            .focusProperties {
                                up = dirBackFocus
                                if (railFocusRequester != null) left = railFocusRequester
                            }
                    )
                }

                if (loadingDir) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ElectricCyan)
                    }
                } else if (dirError != null) {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(dirError!!, color = Color(0xFFFCA5A5), fontSize = 13.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = horizontalPad,
                            end = horizontalPad,
                            top = 8.dp,
                            bottom = if (isTv) 36.dp else 112.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val visibleEntries = dirEntries.filter { it.isDirectory || it.isVideo }
                        if (visibleEntries.isEmpty()) {
                            item {
                                Text(
                                    text = "No folders or video files found here.",
                                    color = TextSecondary,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(vertical = 24.dp)
                                )
                            }
                        }
                        items(visibleEntries, key = { it.relativePath }) { entry ->
                            val record = if (entry.isVideo) {
                                remember(entry.relativePath) {
                                    smbDb.getMediaById(SmbCatalogDatabase.makeItemId(currentShare.id, entry.relativePath))
                                }
                            } else null

                            Surface(
                                color = CarbonSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, HairlineBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusProperties {
                                        if (railFocusRequester != null) left = railFocusRequester
                                    }
                                    .bouncyClickable(
                                        scaleDown = 0.98f,
                                        focusShape = RoundedCornerShape(14.dp),
                                        focusScale = 1.02f
                                    ) {
                                        if (entry.isDirectory) {
                                            currentPath = entry.relativePath
                                        } else {
                                            val playable = UnifiedMediaMapper.fromRawSmbVideo(
                                                share = currentShare,
                                                relativePath = entry.relativePath,
                                                fileName = entry.name,
                                                existingRecord = record
                                            )
                                            onPlayRawVideo(playable)
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(ExpressiveIndigoContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (entry.isDirectory) Icons.Default.Folder else Icons.Default.Movie,
                                            contentDescription = null,
                                            tint = if (entry.isDirectory) ElectricCyan else TextPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = record?.title ?: entry.name,
                                            color = TextPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val meta = if (entry.isDirectory) {
                                            "Folder"
                                        } else {
                                            val mb = entry.sizeBytes / (1024L * 1024L)
                                            val sizeText = if (mb >= 1024) String.format("%.1f GB", mb / 1024f) else "$mb MB"
                                            listOfNotNull(
                                                entry.extension.uppercase(),
                                                sizeText,
                                                if (record?.watched == true) "Watched" else null
                                            ).joinToString(" · ")
                                        }
                                        Text(text = meta, color = TextSecondary, fontSize = 11.sp)
                                    }
                                    if (entry.isVideo) {
                                        Icon(
                                            imageVector = if (record?.watched == true) Icons.Default.Check else Icons.Default.PlayArrow,
                                            contentDescription = "Play",
                                            tint = ElectricCyan,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Live App "Folders" Tab: LAN Discovery + Saved Shares + Indexed Folders
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(
                        start = horizontalPad,
                        end = horizontalPad,
                        top = 6.dp,
                        bottom = if (isTv) 34.dp else 112.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Surface(
                            color = CarbonSurface,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Local Network Discovery", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                        Text(
                                            text = "Scan Wi-Fi for Windows PCs, NAS boxes, and Samba shares.",
                                            color = TextSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    ExpressiveFocusButton(
                                        text = if (scanningLan) "Scanning..." else "Scan LAN",
                                        icon = Icons.Default.WifiFind,
                                        enabled = !scanningLan,
                                        primary = true,
                                        onClick = ::triggerLanScan,
                                        modifier = Modifier
                                            .then(if (contentFocusRequester != null) Modifier.focusRequester(contentFocusRequester) else Modifier)
                                            .focusProperties {
                                                if (railFocusRequester != null) left = railFocusRequester
                                            }
                                    )
                                }

                                if (discoveredHosts.isNotEmpty()) {
                                    Spacer(Modifier.height(12.dp))
                                    discoveredHosts.forEach { host ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .bouncyClickable(
                                                    scaleDown = 0.97f,
                                                    focusShape = RoundedCornerShape(12.dp),
                                                    focusScale = 1.02f
                                                ) {
                                                    prefillHost = host.ip
                                                    showAddShareDialog = true
                                                }
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(CarbonElevated)
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(host.hostname, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                                Text(host.ip, color = TextSecondary, fontSize = 11.sp)
                                            }
                                            Text("Connect", color = ElectricCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Spacer(Modifier.height(6.dp))
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Saved SMB Shares", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            if (indexedFolders.isNotEmpty()) {
                                TextButton(onClick = onRescanAll, enabled = !scrapeProgress.isRunning) {
                                    Text("Rescan All", color = ElectricCyan, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    if (shares.isEmpty()) {
                        item {
                            Surface(
                                color = CarbonSurface,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, HairlineBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("No SMB shares added yet", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Scan your Wi-Fi above or add a share manually with your NAS/PC IP and share name.",
                                        color = TextSecondary,
                                        fontSize = 12.sp
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    ExpressiveFocusButton(
                                        text = "Add SMB Share Manually",
                                        icon = Icons.Default.Add,
                                        primary = true,
                                        onClick = {
                                            prefillHost = ""
                                            showAddShareDialog = true
                                        },
                                        modifier = Modifier.focusProperties {
                                            if (railFocusRequester != null) left = railFocusRequester
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        items(shares, key = { it.id }) { share ->
                            Surface(
                                color = CarbonSurface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, HairlineBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusProperties {
                                        if (railFocusRequester != null) left = railFocusRequester
                                    }
                                    .bouncyClickable(
                                        scaleDown = 0.98f,
                                        focusShape = RoundedCornerShape(16.dp),
                                        focusScale = 1.02f
                                    ) {
                                        activeShare = share
                                        currentPath = ""
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(ExpressiveIndigoContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Storage, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(21.dp))
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(share.displayName, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = "smb://${share.host}/${share.shareName}",
                                            color = TextSecondary,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = { onDeleteShare(share) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Remove share", tint = TextMuted, modifier = Modifier.size(19.dp))
                                    }
                                }
                            }
                        }
                    }

                    if (indexedFolders.isNotEmpty()) {
                        item {
                            Text(
                                text = "Indexed Library Folders",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                        items(indexedFolders, key = { it.id }) { folder ->
                            val ownerShare = shares.firstOrNull { it.id == folder.shareId }
                            Surface(
                                color = CarbonSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, HairlineBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${ownerShare?.displayName ?: "Share"} / ${folder.folderPath.ifBlank { "(Root)" }.replace('\\', '/')}",
                                            color = TextPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Scraper mode: ${folder.mediaKind}",
                                            color = TextSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                    IconButton(onClick = { onRemoveIndexedFolder(folder.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Unindex", tint = TextMuted, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Add Share Dialog
    if (showAddShareDialog) {
        AddSmbShareDialog(
            initialHost = prefillHost,
            onDismiss = { showAddShareDialog = false },
            onSaved = { share ->
                onAddOrUpdateShare(share)
                showAddShareDialog = false
                activeShare = share
                currentPath = ""
            }
        )
    }

    // Index Folder Mode Picker Dialog
    val modalTargetShare = activeShare
    val modalTargetPath = indexTargetPath
    if (modalTargetPath != null && modalTargetShare != null) {
        val firstOptionFocus = remember { FocusRequester() }
        LaunchedEffect(isTv, modalTargetShare.id, modalTargetPath) {
            if (isTv) {
                delay(60)
                runCatching { firstOptionFocus.requestFocus() }
            }
        }
        AlertDialog(
            onDismissRequest = { indexTargetPath = null },
            containerColor = CarbonSurface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Index & Scrape Folder", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Choose how NotJustFin should scrape files inside /${modalTargetPath.ifBlank { modalTargetShare.shareName }.replace('\\', '/')}:",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                    listOf(
                        "AUTO" to "Auto-Detect Movies & TV Shows",
                        "MOVIE" to "Movies Only",
                        "TV" to "TV Shows Only"
                    ).forEachIndexed { idx, (kind, label) ->
                        Surface(
                            color = CarbonElevated,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (idx == 0) Modifier.focusRequester(firstOptionFocus) else Modifier)
                                .bouncyClickable(
                                    scaleDown = 0.97f,
                                    focusShape = RoundedCornerShape(14.dp),
                                    focusScale = 1.02f
                                ) {
                                    onIndexAndScrapeFolder(modalTargetShare, modalTargetPath, kind)
                                    indexTargetPath = null
                                }
                        ) {
                            Text(
                                text = label,
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { indexTargetPath = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun ScrapingStatusBanner(scrapeProgress: SmbScrapeProgress) {
    Surface(
        color = ExpressiveIndigoContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            CircularProgressIndicator(
                color = ElectricCyan,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Scraping ${scrapeProgress.scannedCount}/${scrapeProgress.totalCount} · ${scrapeProgress.currentLabel}",
                color = TextPrimary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AddSmbShareDialog(
    initialHost: String,
    onDismiss: () -> Unit,
    onSaved: (SmbShareConfig) -> Unit
) {
    val isTv = LocalIsTv.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    var displayName by remember { mutableStateOf("") }
    var host by remember { mutableStateOf(initialHost) }
    var shareName by remember { mutableStateOf("") }
    var isGuest by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var domain by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val hostFocus = remember { FocusRequester() }
    val shareNameFocus = remember { FocusRequester() }
    val displayNameFocus = remember { FocusRequester() }
    val guestRowFocus = remember { FocusRequester() }
    val usernameFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    val domainFocus = remember { FocusRequester() }
    val connectBtnFocus = remember { FocusRequester() }
    val cancelBtnFocus = remember { FocusRequester() }

    LaunchedEffect(isTv) {
        if (isTv) {
            delay(80)
            val target = if (initialHost.isBlank()) hostFocus else shareNameFocus
            runCatching { target.requestFocus() }
        }
    }

    fun submitShare() {
        if (testing) return
        if (host.isBlank()) {
            errorMsg = "Enter the NAS or PC IP address / hostname first."
            runCatching { hostFocus.requestFocus() }
            return
        }
        if (shareName.isBlank()) {
            errorMsg = "Enter the SMB share folder name (e.g. Media or Movies)."
            runCatching { shareNameFocus.requestFocus() }
            return
        }
        keyboardController?.hide()
        scope.launch {
            testing = true
            errorMsg = null
            val candidate = SmbShareConfig(
                displayName = displayName.trim().ifBlank { "${host.trim()} / ${shareName.trim()}" },
                host = host.trim(),
                shareName = shareName.trim().trim('/', '\\'),
                username = username.trim(),
                password = password,
                domain = domain.trim(),
                isGuest = isGuest
            )
            val res = SmbClientManager.testConnection(candidate)
            testing = false
            res.onSuccess { onSaved(candidate) }
                .onFailure { err -> errorMsg = err.message ?: "Could not connect to SMB share." }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Add SMB Share", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding()
            ) {
                SmbDialogField(
                    value = host,
                    onValueChange = {
                        host = it
                        errorMsg = null
                    },
                    placeholder = "Host / IP (e.g. 192.168.1.10)",
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Next,
                    focusRequester = hostFocus,
                    nextFocusRequester = shareNameFocus
                )
                SmbDialogField(
                    value = shareName,
                    onValueChange = {
                        shareName = it
                        errorMsg = null
                    },
                    placeholder = "Share Name (e.g. Media or Movies)",
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Next,
                    focusRequester = shareNameFocus,
                    previousFocusRequester = hostFocus,
                    nextFocusRequester = displayNameFocus
                )
                SmbDialogField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    placeholder = "Display Name (optional)",
                    keyboardType = KeyboardType.Text,
                    imeAction = if (isGuest) ImeAction.Done else ImeAction.Next,
                    focusRequester = displayNameFocus,
                    previousFocusRequester = shareNameFocus,
                    nextFocusRequester = guestRowFocus,
                    hideKeyboardOnAdvance = isGuest,
                    onImeAction = if (isGuest) {
                        {
                            keyboardController?.hide()
                            submitShare()
                        }
                    } else null
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(guestRowFocus)
                        .focusProperties {
                            up = displayNameFocus
                            down = if (isGuest) connectBtnFocus else usernameFocus
                        }
                        .bouncyClickable(
                            scaleDown = 0.98f,
                            focusShape = RoundedCornerShape(12.dp),
                            focusScale = 1.02f
                        ) { isGuest = !isGuest }
                        .clip(RoundedCornerShape(12.dp))
                        .background(CarbonElevated.copy(alpha = 0.6f))
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Guest / Anonymous Login", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Switch(
                        checked = isGuest,
                        onCheckedChange = { isGuest = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ObsidianBg,
                            checkedTrackColor = ElectricCyan,
                            uncheckedTrackColor = CarbonSurface
                        )
                    )
                }

                if (!isGuest) {
                    SmbDialogField(
                        value = username,
                        onValueChange = { username = it },
                        placeholder = "Username",
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Next,
                        focusRequester = usernameFocus,
                        previousFocusRequester = guestRowFocus,
                        nextFocusRequester = passwordFocus
                    )
                    SmbDialogField(
                        value = password,
                        onValueChange = { password = it },
                        placeholder = "Password",
                        isPassword = true,
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next,
                        focusRequester = passwordFocus,
                        previousFocusRequester = usernameFocus,
                        nextFocusRequester = domainFocus
                    )
                    SmbDialogField(
                        value = domain,
                        onValueChange = { domain = it },
                        placeholder = "Workgroup / Domain (optional)",
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Done,
                        focusRequester = domainFocus,
                        previousFocusRequester = passwordFocus,
                        nextFocusRequester = connectBtnFocus,
                        hideKeyboardOnAdvance = true,
                        onImeAction = {
                            keyboardController?.hide()
                            submitShare()
                        }
                    )
                }

                if (errorMsg != null) {
                    Text(errorMsg!!, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            ExpressiveFocusButton(
                text = if (testing) "Testing..." else "Connect",
                enabled = !testing,
                primary = true,
                onClick = ::submitShare,
                modifier = Modifier
                    .focusRequester(connectBtnFocus)
                    .focusProperties {
                        up = if (isGuest) guestRowFocus else domainFocus
                        left = cancelBtnFocus
                    }
            )
        },
        dismissButton = {
            ExpressiveFocusButton(
                text = "Cancel",
                primary = false,
                onClick = onDismiss,
                modifier = Modifier
                    .focusRequester(cancelBtnFocus)
                    .focusProperties {
                        up = if (isGuest) guestRowFocus else domainFocus
                        right = connectBtnFocus
                    }
            )
        }
    )
}

/**
 * Zero-key Nova-style "Fix Match" manual re-scraper dialog for SMB movies & TV shows.
 */
@Composable
fun FixMatchDialog(
    initialQuery: String,
    isTv: Boolean,
    onDismiss: () -> Unit,
    onSelectCandidate: (MetadataSearchCandidate) -> Unit
) {
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    var query by remember { mutableStateOf(initialQuery) }
    var searching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<MetadataSearchCandidate>>(emptyList()) }

    fun runSearch() {
        keyboardController?.hide()
        scope.launch {
            searching = true
            results = OpenMetadataClient.searchCandidates(query, isTv)
            searching = false
        }
    }

    LaunchedEffect(Unit) {
        if (query.isNotBlank()) {
            searching = true
            results = OpenMetadataClient.searchCandidates(query, isTv)
            searching = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Fix Match", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        SmbDialogField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = "Search title...",
                            imeAction = ImeAction.Search,
                            hideKeyboardOnAdvance = true,
                            onImeAction = ::runSearch
                        )
                    }
                    GlassIconButton(
                        icon = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = ElectricCyan,
                        onClick = ::runSearch
                    )
                }
                if (searching) {
                    Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ElectricCyan, modifier = Modifier.size(24.dp))
                    }
                } else if (results.isEmpty()) {
                    Text(
                        text = "No matches found. Try shortening or editing the title above.",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.height(260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(results, key = { "${it.source}:${it.id}" }) { candidate ->
                            Surface(
                                color = CarbonElevated,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bouncyClickable(
                                        scaleDown = 0.98f,
                                        focusShape = RoundedCornerShape(14.dp),
                                        focusScale = 1.02f
                                    ) { onSelectCandidate(candidate) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CinemaArtwork(
                                        url = candidate.posterUrl ?: "",
                                        contentDescription = candidate.title,
                                        modifier = Modifier
                                            .width(42.dp)
                                            .height(62.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = listOfNotNull(candidate.title, candidate.year?.toString()).joinToString(" · "),
                                            color = TextPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!candidate.overview.isNullOrBlank()) {
                                            Text(
                                                text = candidate.overview,
                                                color = TextSecondary,
                                                fontSize = 11.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(top = 2.dp)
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
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun SmbDialogField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = if (isPassword) KeyboardType.Password else KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    focusRequester: FocusRequester? = null,
    nextFocusRequester: FocusRequester? = null,
    previousFocusRequester: FocusRequester? = null,
    hideKeyboardOnAdvance: Boolean = false,
    onImeAction: (() -> Unit)? = null
) {
    val isTv = LocalIsTv.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var isFocused by remember { mutableStateOf(false) }

    fun moveToNext() {
        if (hideKeyboardOnAdvance) keyboardController?.hide()
        if (nextFocusRequester != null) {
            runCatching { nextFocusRequester.requestFocus() }
                .onFailure { focusManager.moveFocus(FocusDirection.Down) }
        } else {
            focusManager.moveFocus(FocusDirection.Down)
        }
    }

    fun moveToPrevious() {
        if (previousFocusRequester != null) {
            runCatching { previousFocusRequester.requestFocus() }
                .onFailure { focusManager.moveFocus(FocusDirection.Up) }
        } else {
            focusManager.moveFocus(FocusDirection.Up)
        }
    }

    fun triggerAction() {
        if (onImeAction != null) {
            onImeAction()
        } else if (imeAction == ImeAction.Next) {
            moveToNext()
        } else {
            keyboardController?.hide()
            moveToNext()
        }
    }

    val fieldShape = RoundedCornerShape(14.dp)
    val borderWidth = when {
        isFocused && isTv -> 3.dp
        isFocused -> 2.dp
        else -> 1.dp
    }
    val borderColor = when {
        isFocused && isTv -> FocusHaloWhite
        isFocused -> ElectricCyan
        else -> HairlineBorder
    }

    val fieldModifier = Modifier
        .fillMaxWidth()
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .focusProperties {
            if (previousFocusRequester != null) up = previousFocusRequester
            if (nextFocusRequester != null) down = nextFocusRequester
        }
        .onFocusChanged { isFocused = it.isFocused }
        .onPreviewKeyEvent { keyEvent ->
            if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (keyEvent.key) {
                Key.Enter, Key.NumPadEnter -> {
                    triggerAction()
                    true
                }
                Key.Tab -> {
                    if (keyEvent.isShiftPressed) moveToPrevious() else moveToNext()
                    true
                }
                Key.DirectionDown -> {
                    moveToNext()
                    true
                }
                Key.DirectionUp -> {
                    moveToPrevious()
                    true
                }
                else -> false
            }
        }
        .border(
            width = borderWidth,
            color = borderColor,
            shape = fieldShape
        )

    TextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, color = TextMuted, fontSize = 13.sp) },
        singleLine = true,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            imeAction = imeAction,
            autoCorrectEnabled = false
        ),
        keyboardActions = KeyboardActions(
            onNext = { moveToNext() },
            onDone = { if (imeAction == ImeAction.Next) moveToNext() else triggerAction() },
            onGo = { triggerAction() },
            onSearch = { triggerAction() }
        ),
        shape = fieldShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = CarbonElevated,
            unfocusedContainerColor = ObsidianBg.copy(alpha = 0.72f),
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            cursorColor = ElectricCyan
        ),
        modifier = fieldModifier
    )
}
