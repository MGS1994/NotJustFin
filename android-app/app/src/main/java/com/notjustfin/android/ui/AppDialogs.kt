package com.notjustfin.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notjustfin.android.BuildConfig
import com.notjustfin.android.data.AppReleaseInfo
import com.notjustfin.android.data.AppSourceMode
import com.notjustfin.android.data.BackupCrypto
import com.notjustfin.android.data.BackupPassphraseRequiredException
import com.notjustfin.android.data.InstallLaunchStatus
import com.notjustfin.android.data.OfflineDownloadManager
import com.notjustfin.android.data.PlaybackPreferences
import com.notjustfin.android.data.ServerSession
import com.notjustfin.android.data.SmbShareConfig
import com.notjustfin.android.data.UpdateDownloadProgress
import com.notjustfin.android.smb.OfflineDownloadRecord
import com.notjustfin.android.smb.SmbBackupCandidate
import com.notjustfin.android.smb.SmbClientManager
import com.notjustfin.android.smb.SmbRemoteEntry
import com.notjustfin.android.ui.theme.CarbonElevated
import com.notjustfin.android.ui.theme.CarbonSurface
import com.notjustfin.android.ui.theme.CinemaAmber
import com.notjustfin.android.ui.theme.ElectricCyan
import com.notjustfin.android.ui.theme.ExpressiveIndigoContainer
import com.notjustfin.android.ui.theme.HairlineBorder
import com.notjustfin.android.ui.theme.ObsidianBg
import com.notjustfin.android.ui.theme.TextMuted
import com.notjustfin.android.ui.theme.TextPrimary
import com.notjustfin.android.ui.theme.TextSecondary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun SourcesAndAccountDialog(
    isTv: Boolean,
    sourceMode: AppSourceMode?,
    savedSessions: List<ServerSession>,
    activeSession: ServerSession?,
    smbShareCount: Int,
    indexedFolderCount: Int,
    playbackPreferences: PlaybackPreferences,
    offlineDownloads: Map<String, OfflineDownloadRecord>,
    availableUpdate: AppReleaseInfo?,
    checkingUpdate: Boolean,
    updateStatusNote: String?,
    onSelectSourceMode: (AppSourceMode) -> Unit,
    onAddAccount: () -> Unit,
    onSwitchProfile: (String) -> Unit,
    onRemoveProfile: (String) -> Unit,
    onOpenPreferences: () -> Unit,
    onOpenDownloads: () -> Unit,
    onCheckOrOpenUpdate: () -> Unit,
    backupStatusMessage: String? = null,
    onExportBackup: ((includeSmbPasswords: Boolean, passphrase: String?) -> Unit)? = null,
    onExportBackupToSmb: ((includeSmbPasswords: Boolean, passphrase: String?) -> Unit)? = null,
    onImportBackup: (() -> Unit)? = null,
    onImportBackupFromSmb: (() -> Unit)? = null,
    watchSyncStatusMessage: String? = null,
    onToggleSmbWatchSync: ((Boolean) -> Unit)? = null,
    onSyncSmbWatchProgress: (() -> Unit)? = null,
    syncPlayGroupName: String? = null,
    scrobbleSummary: String = "Off (Optional)",
    onOpenFileOrUrl: (() -> Unit)? = null,
    onOpenSyncPlay: (() -> Unit)? = null,
    onOpenScrobbleSettings: (() -> Unit)? = null,
    onSaveTailscaleFailoverUrl: ((profileKey: String, url: String) -> Result<Unit>)? = null,
    onDismiss: () -> Unit
) {
    var includeSmbPasswords by remember { mutableStateOf(false) }
    var encryptBackup by remember { mutableStateOf(false) }
    var backupPassphrase by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Sources & Account", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Active Source Mode", color = TextSecondary, fontSize = 12.sp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CarbonElevated)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AppSourceMode.entries.forEach { m ->
                        val active = sourceMode == m
                        val tabShape = RoundedCornerShape(9.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .bouncyClickable(
                                    scaleDown = 0.96f,
                                    focusShape = tabShape,
                                    focusScale = 1.03f
                                ) { onSelectSourceMode(m) }
                                .clip(tabShape)
                                .background(if (active) ExpressiveIndigoContainer else Color.Transparent)
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when (m) {
                                    AppSourceMode.JELLYFIN -> "Jellyfin"
                                    AppSourceMode.SMB -> "SMB"
                                    AppSourceMode.BOTH -> "Both"
                                },
                                color = if (active) ElectricCyan else TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Jellyfin Servers & Profiles", color = TextSecondary, fontSize = 12.sp)
                    Surface(
                        color = CinemaAmber.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, CinemaAmber.copy(alpha = 0.45f)),
                        modifier = Modifier.bouncyClickable(focusShape = RoundedCornerShape(8.dp), onClick = onAddAccount)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = CinemaAmber, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Add Account", color = CinemaAmber, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (savedSessions.isEmpty()) {
                    Text("No Jellyfin account connected yet.", color = TextMuted, fontSize = 11.5.sp)
                } else {
                    savedSessions.forEach { profile ->
                        val isCurrent = activeSession?.profileKey == profile.profileKey
                        Surface(
                            color = if (isCurrent) CinemaAmber.copy(alpha = 0.14f) else CarbonElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isCurrent) CinemaAmber.copy(alpha = 0.55f) else HairlineBorder
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .bouncyClickable(focusShape = RoundedCornerShape(12.dp)) {
                                    if (!isCurrent) onSwitchProfile(profile.profileKey)
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "${profile.username} · ${profile.serverName}",
                                            color = if (isCurrent) CinemaAmber else TextPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (isCurrent && (profile.isConnectedViaTailscale || profile.hasFailover)) {
                                            val isTs = profile.isConnectedViaTailscale
                                            Surface(
                                                color = if (isTs) Color(0xFF0E3B43) else Color(0xFF143525),
                                                shape = RoundedCornerShape(6.dp),
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (isTs) Color(0xFF38BDF8).copy(alpha = 0.6f)
                                                    else Color(0xFF4ADE80).copy(alpha = 0.5f)
                                                )
                                            ) {
                                                Text(
                                                    text = if (isTs) "TAILSCALE" else profile.connectionRoute.label.uppercase(),
                                                    color = if (isTs) Color(0xFF7DD3FC) else Color(0xFF86EFAC),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 0.5.sp,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = if (isCurrent && profile.isConnectedViaTailscale) {
                                            "Connected over Tailscale · ${profile.serverUrl}"
                                        } else {
                                            profile.serverUrl
                                        },
                                        color = if (isCurrent && profile.isConnectedViaTailscale) Color(0xFF7DD3FC) else TextSecondary,
                                        fontSize = 10.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isCurrent) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = "Active",
                                        tint = CinemaAmber,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                }
                                IconButton(
                                    onClick = { onRemoveProfile(profile.profileKey) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Remove profile",
                                        tint = Color(0xFFF87171),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        if (isCurrent && onSaveTailscaleFailoverUrl != null) {
                            var tailscaleDraft by remember(profile.profileKey, profile.safeTailscaleServerUrl) {
                                mutableStateOf(profile.safeTailscaleServerUrl)
                            }
                            var tailscaleStatus by remember(profile.profileKey) { mutableStateOf<String?>(null) }
                            var tailscaleError by remember(profile.profileKey) { mutableStateOf<String?>(null) }

                            Column(
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 2.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Tailscale Failover URL (auto-switch off LAN)",
                                    color = TextMuted,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedTextField(
                                        value = tailscaleDraft,
                                        onValueChange = {
                                            tailscaleDraft = it
                                            tailscaleError = null
                                            tailscaleStatus = null
                                        },
                                        placeholder = {
                                            Text("http://100.x.y.z:8096", fontSize = 11.sp, color = TextMuted)
                                        },
                                        singleLine = true,
                                        textStyle = androidx.compose.ui.text.TextStyle(
                                            color = TextPrimary,
                                            fontSize = 11.5.sp
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    ExpressiveFocusButton(
                                        text = "Save",
                                        primary = false,
                                        onClick = {
                                            onSaveTailscaleFailoverUrl(profile.profileKey, tailscaleDraft)
                                                .onSuccess {
                                                    tailscaleError = null
                                                    tailscaleStatus = if (tailscaleDraft.isBlank()) {
                                                        "Tailscale failover cleared."
                                                    } else {
                                                        "Saved — automatic LAN ↔ Tailscale failover active."
                                                    }
                                                }
                                                .onFailure {
                                                    tailscaleStatus = null
                                                    tailscaleError = it.message ?: "Invalid URL."
                                                }
                                        }
                                    )
                                }
                                tailscaleStatus?.let { msg ->
                                    Text(msg, color = Color(0xFF7DD3FC), fontSize = 10.sp)
                                }
                                tailscaleError?.let { err ->
                                    Text(err, color = Color(0xFFF87171), fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }

                if (sourceMode == AppSourceMode.SMB || sourceMode == AppSourceMode.BOTH) {
                    Text(
                        text = "SMB Shares: $smbShareCount connected · $indexedFolderCount indexed folder(s)",
                        color = TextPrimary,
                        fontSize = 12.sp
                    )
                }

                Surface(
                    color = CarbonElevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .bouncyClickable(focusShape = RoundedCornerShape(12.dp), onClick = onOpenPreferences)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = CinemaAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Playback Preferences",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Languages · Subtitles · Skip -${playbackPreferences.skipBackSeconds}s/+${playbackPreferences.skipForwardSeconds}s · Boost",
                                color = TextSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (!isTv) {
                    val readyCount = offlineDownloads.values.count { it.status == OfflineDownloadRecord.STATUS_COMPLETED }
                    Surface(
                        color = CarbonElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .bouncyClickable(focusShape = RoundedCornerShape(12.dp), onClick = onOpenDownloads)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                tint = CinemaAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Offline Downloads",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "$readyCount ready · ${OfflineDownloadManager.formatBytes(OfflineDownloadManager.totalUsedBytes())}",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }

                if (onOpenFileOrUrl != null) {
                    Surface(
                        color = CarbonElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .bouncyClickable(focusShape = RoundedCornerShape(12.dp), onClick = onOpenFileOrUrl)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Link,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Open File / Stream URL",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Play local video files or HTTP / RTSP streams",
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (activeSession != null && onOpenSyncPlay != null) {
                    Surface(
                        color = CarbonElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (!syncPlayGroupName.isNullOrBlank()) CinemaAmber.copy(alpha = 0.55f) else HairlineBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .bouncyClickable(focusShape = RoundedCornerShape(12.dp), onClick = onOpenSyncPlay)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Groups,
                                contentDescription = null,
                                tint = if (!syncPlayGroupName.isNullOrBlank()) CinemaAmber else ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "SyncPlay Watch Together",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = syncPlayGroupName?.let { "Room active: $it" } ?: "Create or join a Jellyfin watch party",
                                    color = if (!syncPlayGroupName.isNullOrBlank()) CinemaAmber else TextSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (onOpenScrobbleSettings != null) {
                    Surface(
                        color = CarbonElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .bouncyClickable(focusShape = RoundedCornerShape(12.dp), onClick = onOpenScrobbleSettings)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = null,
                                tint = CinemaAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Trakt & Simkl Scrobbling",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = scrobbleSummary,
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (onExportBackup != null && onImportBackup != null) {
                    Surface(
                        color = CarbonElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.SettingsBackupRestore,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Backup & Restore (JSON)",
                                        color = TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = backupStatusMessage ?: "Jellyfin servers, SMB shares, watch history & preferences",
                                        color = if (backupStatusMessage != null) ElectricCyan else TextSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (smbShareCount > 0 || savedSessions.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Include SMB passwords & server tokens",
                                        color = TextSecondary,
                                        fontSize = 11.5.sp
                                    )
                                    Switch(
                                        checked = includeSmbPasswords,
                                        onCheckedChange = {
                                            includeSmbPasswords = it
                                            if (it) encryptBackup = true
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = ObsidianBg,
                                            checkedTrackColor = CinemaAmber
                                        )
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Encrypt export with passphrase (AES-256)",
                                    color = TextSecondary,
                                    fontSize = 11.5.sp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 10.dp)
                                )
                                Switch(
                                    checked = encryptBackup,
                                    onCheckedChange = { encryptBackup = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = ObsidianBg,
                                        checkedTrackColor = ElectricCyan
                                    )
                                )
                            }
                            if (encryptBackup) {
                                OutlinedTextField(
                                    value = backupPassphrase,
                                    onValueChange = { backupPassphrase = it },
                                    label = { Text("Backup passphrase", fontSize = 11.5.sp) },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = ElectricCyan,
                                        unfocusedBorderColor = HairlineBorder,
                                        focusedTextColor = TextPrimary,
                                        unfocusedTextColor = TextPrimary,
                                        focusedLabelColor = ElectricCyan,
                                        unfocusedLabelColor = TextSecondary
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            val resolvedPassphrase = if (encryptBackup) backupPassphrase.takeIf { it.isNotBlank() } else null
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = ExpressiveIndigoContainer,
                                    shape = RoundedCornerShape(9.dp),
                                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .bouncyClickable(focusShape = RoundedCornerShape(9.dp)) {
                                            onExportBackup(includeSmbPasswords, resolvedPassphrase)
                                        }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = "Export JSON",
                                            color = ElectricCyan,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Surface(
                                    color = CarbonSurface,
                                    shape = RoundedCornerShape(9.dp),
                                    border = BorderStroke(1.dp, HairlineBorder),
                                    modifier = Modifier
                                        .weight(1f)
                                        .bouncyClickable(focusShape = RoundedCornerShape(9.dp), onClick = onImportBackup)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = "Import JSON",
                                            color = TextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            if (onExportBackupToSmb != null && smbShareCount > 0) {
                                Surface(
                                    color = CarbonSurface,
                                    shape = RoundedCornerShape(9.dp),
                                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .bouncyClickable(focusShape = RoundedCornerShape(9.dp)) {
                                            onExportBackupToSmb(includeSmbPasswords, resolvedPassphrase)
                                        }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Storage,
                                            contentDescription = null,
                                            tint = ElectricCyan,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(7.dp))
                                        Text(
                                            text = "Export Backup to SMB Share",
                                            color = ElectricCyan,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            if (onImportBackupFromSmb != null) {
                                Surface(
                                    color = CarbonSurface,
                                    shape = RoundedCornerShape(9.dp),
                                    border = BorderStroke(1.dp, CinemaAmber.copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .bouncyClickable(focusShape = RoundedCornerShape(9.dp), onClick = onImportBackupFromSmb)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Storage,
                                            contentDescription = null,
                                            tint = CinemaAmber,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(7.dp))
                                        Text(
                                            text = "Import from SMB Share (TV-Friendly)",
                                            color = CinemaAmber,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            if (smbShareCount > 0 && onSyncSmbWatchProgress != null) {
                                Spacer(Modifier.height(2.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "SMB Watch-Progress Sync",
                                            color = TextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = watchSyncStatusMessage ?: "Sync resume & watched state via notjustfin-watch-sync.json",
                                            color = if (watchSyncStatusMessage != null) ElectricCyan else TextSecondary,
                                            fontSize = 10.5.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (onToggleSmbWatchSync != null) {
                                        Switch(
                                            checked = playbackPreferences.smbWatchSyncEnabled,
                                            onCheckedChange = onToggleSmbWatchSync,
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = ObsidianBg,
                                                checkedTrackColor = ElectricCyan
                                            )
                                        )
                                    }
                                }
                                Surface(
                                    color = ExpressiveIndigoContainer,
                                    shape = RoundedCornerShape(9.dp),
                                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .bouncyClickable(focusShape = RoundedCornerShape(9.dp), onClick = onSyncSmbWatchProgress)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Sync,
                                            contentDescription = null,
                                            tint = ElectricCyan,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Sync Watch Progress Now",
                                            color = ElectricCyan,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Surface(
                    color = CarbonElevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (availableUpdate != null) CinemaAmber.copy(alpha = 0.5f) else HairlineBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .bouncyClickable(
                            enabled = !checkingUpdate,
                            focusShape = RoundedCornerShape(12.dp),
                            focusScale = 1.02f,
                            onClick = onCheckOrOpenUpdate
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Default.SystemUpdate,
                                contentDescription = null,
                                tint = CinemaAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = when {
                                        checkingUpdate -> "Checking for updates..."
                                        availableUpdate != null -> "Update Ready (${availableUpdate.tagName})"
                                        else -> "Check for Updates"
                                    },
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = updateStatusNote ?: "Current: v${BuildConfig.VERSION_NAME}",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        if (checkingUpdate) {
                            CircularProgressIndicator(color = CinemaAmber, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                val crashCtx = androidx.compose.ui.platform.LocalContext.current
                var lastCrashLog by remember {
                    mutableStateOf(com.notjustfin.android.data.CrashLogStore.readLastCrash(crashCtx))
                }
                if (!lastCrashLog.isNullOrBlank()) {
                    Surface(
                        color = Color(0xFF3A1818).copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFFF87171).copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Text(
                                text = "Last Crash Log Saved",
                                color = Color(0xFFFCA5A5),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Copy and share this report if the app crashed recently (no data is sent automatically).",
                                color = TextSecondary,
                                fontSize = 10.5.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ExpressiveFocusButton(
                                    text = "Copy Log",
                                    primary = false,
                                    onClick = {
                                        val cm = crashCtx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                        cm?.setPrimaryClip(android.content.ClipData.newPlainText("NotJustFin Crash Log", lastCrashLog))
                                        android.widget.Toast.makeText(crashCtx, "Crash log copied to clipboard", android.widget.Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                ExpressiveFocusButton(
                                    text = "Clear",
                                    primary = false,
                                    onClick = {
                                        com.notjustfin.android.data.CrashLogStore.clearLastCrash(crashCtx)
                                        lastCrashLog = null
                                    }
                                )
                            }
                        }
                    }
                }

                Text("NotJustFin v${BuildConfig.VERSION_NAME} · Media3 + FFmpeg + SMB2/3", color = TextMuted, fontSize = 11.sp)
            }
        },
        confirmButton = {
            ExpressiveFocusButton(
                text = "Done",
                primary = true,
                onClick = onDismiss
            )
        }
    )
}

@Composable
internal fun AppUpdateDialog(
    release: AppReleaseInfo,
    updateProgress: UpdateDownloadProgress,
    installLaunchStatus: InstallLaunchStatus?,
    onPrimaryAction: () -> Unit,
    onBypassSignatureInstall: () -> Unit,
    onDismiss: () -> Unit
) {
    val sizeMb = if (release.apkSizeBytes > 0L) String.format("%.1f MB", release.apkSizeBytes / (1024f * 1024f)) else ""
    val isSigMismatch = installLaunchStatus == InstallLaunchStatus.SIGNATURE_MISMATCH
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = CinemaAmber, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text("Update Available · ${release.tagName}", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = listOfNotNull("Current: v${BuildConfig.VERSION_NAME}", sizeMb.takeIf { it.isNotBlank() }).joinToString(" · "),
                    color = CinemaAmber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = release.releaseNotes.take(420),
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                if (updateProgress.isDownloading) {
                    val dlMb = updateProgress.downloadedBytes / (1024f * 1024f)
                    val totMb = updateProgress.totalBytes.coerceAtLeast(1L) / (1024f * 1024f)
                    LinearProgressIndicator(
                        progress = { updateProgress.fraction.coerceIn(0f, 1f) },
                        color = CinemaAmber,
                        trackColor = CarbonElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    Text(
                        text = String.format("Downloading %.0f%% (%.1f / %.1f MB)...", updateProgress.fraction * 100f, dlMb, totMb),
                        color = TextPrimary,
                        fontSize = 12.sp
                    )
                }
                when (installLaunchStatus) {
                    InstallLaunchStatus.NEEDS_INSTALL_PERMISSION -> {
                        Text(
                            text = "Enable \"Allow from this source\" for NotJustFin in Android Settings, then return and tap Install Now.",
                            color = CinemaAmber,
                            fontSize = 12.sp
                        )
                    }
                    InstallLaunchStatus.SIGNATURE_MISMATCH -> {
                        Surface(
                            color = CinemaAmber.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CinemaAmber.copy(alpha = 0.45f))
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Text(
                                    text = "One-Time Reinstall Required",
                                    color = CinemaAmber,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "This release uses a new consistent signing key so future updates can install in-place. Tap Open Release Page to download the APK, uninstall this older NotJustFin build once, then install the new APK.",
                                    color = TextPrimary,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }
                    InstallLaunchStatus.INVALID_APK -> {
                        Text(
                            text = "The downloaded APK was incomplete or invalid. Tap Update Now to download it again.",
                            color = Color(0xFFFCA5A5),
                            fontSize = 12.sp
                        )
                    }
                    InstallLaunchStatus.FAILED -> {
                        Text(
                            text = "Could not open Android's package installer. Tap Install Now to retry or download from GitHub Releases.",
                            color = Color(0xFFFCA5A5),
                            fontSize = 12.sp
                        )
                    }
                    InstallLaunchStatus.LAUNCHED -> {
                        Text(
                            text = "Installer opened. Tap Update when prompted by Android to finish installing ${release.tagName}.",
                            color = CinemaAmber,
                            fontSize = 12.sp
                        )
                    }
                    null -> Unit
                }
                if (updateProgress.error != null) {
                    Text(
                        text = updateProgress.error,
                        color = Color(0xFFFCA5A5),
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {
            val label = when {
                updateProgress.isDownloading -> "Downloading..."
                isSigMismatch -> "Open Release Page"
                updateProgress.downloadedFile != null -> "Install Now"
                else -> "Update Now"
            }
            ExpressiveFocusButton(
                text = label,
                enabled = !updateProgress.isDownloading,
                primary = true,
                onClick = onPrimaryAction
            )
        },
        dismissButton = {
            if (!updateProgress.isDownloading) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (BuildConfig.DEBUG && isSigMismatch && updateProgress.downloadedFile?.exists() == true) {
                        ExpressiveFocusButton(
                            text = "Try Anyway",
                            primary = false,
                            onClick = onBypassSignatureInstall
                        )
                    }
                    ExpressiveFocusButton(
                        text = "Later",
                        primary = false,
                        onClick = onDismiss
                    )
                }
            }
        }
    )
}

@Composable
internal fun SmbBackupImportDialog(
    smbShares: List<SmbShareConfig>,
    onImportJson: suspend (rawJson: String, passphrase: String?) -> Result<String>,
    onOpenFolders: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var scanTick by remember { mutableIntStateOf(0) }
    var scanning by remember { mutableStateOf(false) }
    var detectedBackups by remember { mutableStateOf<List<SmbBackupCandidate>>(emptyList()) }

    var browsingShare by remember { mutableStateOf<SmbShareConfig?>(null) }
    var browsePath by remember { mutableStateOf("") }
    var browseEntries by remember { mutableStateOf<List<SmbRemoteEntry>>(emptyList()) }
    var loadingDir by remember { mutableStateOf(false) }

    var pendingEncryptedJson by remember { mutableStateOf<String?>(null) }
    var decryptPassphrase by remember { mutableStateOf("") }

    var importing by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(smbShares, scanTick) {
        if (smbShares.isEmpty()) {
            detectedBackups = emptyList()
            scanning = false
            return@LaunchedEffect
        }
        scanning = true
        errorText = null
        detectedBackups = runCatching {
            SmbClientManager.scanSharesForBackups(smbShares)
        }.getOrDefault(emptyList())
        scanning = false
    }

    LaunchedEffect(browsingShare?.id, browsePath) {
        val share = browsingShare ?: return@LaunchedEffect
        loadingDir = true
        errorText = null
        runCatching { SmbClientManager.listDirectory(share, browsePath) }
            .onSuccess { entries ->
                browseEntries = entries.filter { it.isDirectory || it.extension == "json" }
            }
            .onFailure { err ->
                if (err is CancellationException) throw err
                browseEntries = emptyList()
                errorText = err.message ?: "Unable to list SMB folder."
            }
        loadingDir = false
    }

    fun attemptDecode(rawJson: String, passphrase: String?) {
        scope.launch {
            importing = true
            errorText = null
            val importRes = onImportJson(rawJson, passphrase)
            importRes.onSuccess { summary ->
                pendingEncryptedJson = null
                decryptPassphrase = ""
                statusText = summary
            }.onFailure { err ->
                if (err is CancellationException) throw err
                statusText = null
                if (err is BackupPassphraseRequiredException) {
                    pendingEncryptedJson = rawJson
                    errorText = "This backup is encrypted. Enter your passphrase below to decrypt."
                } else {
                    errorText = "Import failed: ${err.message ?: "invalid backup file"}"
                }
            }
            importing = false
        }
    }

    fun triggerImport(share: SmbShareConfig, relativePath: String, fileName: String) {
        if (importing) return
        scope.launch {
            importing = true
            errorText = null
            statusText = "Reading $fileName from ${share.displayName}..."
            val textRes = SmbClientManager.readTextFile(share, relativePath)
            textRes.onSuccess { rawJson ->
                if (BackupCrypto.isEncryptedEnvelope(rawJson)) {
                    pendingEncryptedJson = rawJson
                    statusText = null
                    errorText = "Encrypted backup detected. Enter your passphrase to restore."
                    importing = false
                } else {
                    val importRes = onImportJson(rawJson, null)
                    importRes.onSuccess { summary ->
                        statusText = summary
                    }.onFailure { err ->
                        if (err is CancellationException) throw err
                        statusText = null
                        errorText = "Import failed: ${err.message ?: "invalid backup file"}"
                    }
                    importing = false
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                statusText = null
                errorText = err.message ?: "Failed to read backup file from SMB share."
                importing = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!importing) onDismiss() },
        containerColor = CarbonSurface,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = browsingShare?.let { "Browse: ${it.displayName}" } ?: "Restore Backup from SMB",
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (statusText != null) {
                    Surface(
                        color = ExpressiveIndigoContainer,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = statusText!!,
                            color = ElectricCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }
                if (errorText != null) {
                    Surface(
                        color = Color(0x29EF4444),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0x66F87171)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorText!!,
                            color = Color(0xFFFCA5A5),
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }

                if (pendingEncryptedJson != null) {
                    val encPayload = pendingEncryptedJson!!
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = CinemaAmber, modifier = Modifier.size(18.dp))
                        Text("Enter backup passphrase", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedTextField(
                        value = decryptPassphrase,
                        onValueChange = { decryptPassphrase = it },
                        label = { Text("Passphrase") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = HairlineBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedLabelColor = ElectricCyan,
                            unfocusedLabelColor = TextSecondary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExpressiveFocusButton(
                            text = if (importing) "Decrypting..." else "Decrypt & Restore",
                            primary = true,
                            enabled = !importing && decryptPassphrase.isNotBlank(),
                            onClick = { attemptDecode(encPayload, decryptPassphrase) }
                        )
                        ExpressiveFocusButton(
                            text = "Cancel",
                            primary = false,
                            enabled = !importing,
                            onClick = {
                                pendingEncryptedJson = null
                                decryptPassphrase = ""
                                errorText = null
                            }
                        )
                    }
                } else if (smbShares.isEmpty()) {
                    Text(
                        text = "No SMB shares connected yet. Connect a NAS or PC share in Folders, place notjustfin-backup.json inside it, and return here to restore with one click.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                } else if (browsingShare != null) {
                    val share = browsingShare!!
                    val pathLabel = "/${share.shareName}" + if (browsePath.isNotBlank()) "/${browsePath.replace('\\', '/')}" else ""
                    Text(
                        text = pathLabel,
                        color = TextSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        color = CarbonElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .bouncyClickable(enabled = !importing, focusShape = RoundedCornerShape(10.dp)) {
                                if (browsePath.isBlank()) {
                                    browsingShare = null
                                } else {
                                    browsePath = SmbClientManager.parentPath(browsePath)
                                }
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (browsePath.isBlank()) "Back to share list" else "Up one folder",
                                color = TextPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (loadingDir) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = ElectricCyan, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                    } else if (browseEntries.isEmpty()) {
                        Text(
                            text = "No subfolders or .json backup files in this folder.",
                            color = TextMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        browseEntries.forEach { entry ->
                            val isBackupMatch = !entry.isDirectory && entry.name.equals("notjustfin-backup.json", ignoreCase = true)
                            Surface(
                                color = if (isBackupMatch) ExpressiveIndigoContainer else CarbonElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (isBackupMatch) ElectricCyan.copy(alpha = 0.6f) else HairlineBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bouncyClickable(enabled = !importing, focusShape = RoundedCornerShape(10.dp)) {
                                        if (entry.isDirectory) {
                                            browsePath = entry.relativePath
                                        } else {
                                            triggerImport(share, entry.relativePath, entry.name)
                                        }
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (entry.isDirectory) Icons.Default.Folder else Icons.Default.Description,
                                        contentDescription = null,
                                        tint = if (isBackupMatch) ElectricCyan else if (entry.isDirectory) CinemaAmber else TextPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(9.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.name,
                                            color = if (isBackupMatch) ElectricCyan else TextPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val detail = if (entry.isDirectory) "Folder" else "${(entry.sizeBytes / 1024L).coerceAtLeast(1L)} KB · Tap to restore"
                                        Text(text = detail, color = TextSecondary, fontSize = 10.5.sp)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = "AUTO-DETECTED BACKUPS",
                        color = TextMuted,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp
                    )
                    if (scanning) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 8.dp)
                        ) {
                            CircularProgressIndicator(color = ElectricCyan, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Scanning connected share roots for notjustfin-backup.json...", color = TextSecondary, fontSize = 12.sp)
                        }
                    } else if (detectedBackups.isEmpty()) {
                        Text(
                            text = "No notjustfin-backup.json found at the root of your connected shares. Browse a share below to select it from a subfolder.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    } else {
                        detectedBackups.forEach { candidate ->
                            Surface(
                                color = ExpressiveIndigoContainer,
                                shape = RoundedCornerShape(11.dp),
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bouncyClickable(enabled = !importing, focusShape = RoundedCornerShape(11.dp)) {
                                        triggerImport(candidate.share, candidate.relativePath, candidate.fileName)
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Description,
                                        contentDescription = null,
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(9.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = candidate.fileName,
                                            color = ElectricCyan,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${candidate.share.displayName} (/${candidate.share.shareName}) · ${(candidate.sizeBytes / 1024L).coerceAtLeast(1L)} KB",
                                            color = TextSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "BROWSE CONNECTED SHARES",
                        color = TextMuted,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp
                    )
                    smbShares.forEach { share ->
                        Surface(
                            color = CarbonElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .bouncyClickable(enabled = !importing, focusShape = RoundedCornerShape(10.dp)) {
                                    browsePath = ""
                                    browsingShare = share
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Storage,
                                    contentDescription = null,
                                    tint = CinemaAmber,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(9.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = share.displayName,
                                        color = TextPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${share.host}/${share.shareName}",
                                        color = TextSecondary,
                                        fontSize = 10.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (smbShares.isEmpty()) {
                ExpressiveFocusButton(
                    text = "Open Folders",
                    primary = true,
                    onClick = onOpenFolders
                )
            } else if (browsingShare == null) {
                ExpressiveFocusButton(
                    text = if (scanning) "Scanning..." else "Rescan",
                    icon = Icons.Default.Refresh,
                    enabled = !scanning && !importing,
                    primary = true,
                    onClick = { scanTick++ }
                )
            }
        },
        dismissButton = {
            ExpressiveFocusButton(
                text = "Close",
                enabled = !importing,
                primary = false,
                onClick = onDismiss
            )
        }
    )
}

@Composable
internal fun SmbBackupExportDialog(
    smbShares: List<SmbShareConfig>,
    includeSmbPasswords: Boolean,
    initialPassphrase: String?,
    onExportToShare: suspend (share: SmbShareConfig, folderPath: String, includePasswords: Boolean, passphrase: String?) -> Result<String>,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var selectedShare by remember { mutableStateOf(smbShares.firstOrNull()) }
    var subfolderPath by remember { mutableStateOf("") }
    var encrypt by remember { mutableStateOf(!initialPassphrase.isNullOrBlank() || includeSmbPasswords) }
    var passphrase by remember { mutableStateOf(initialPassphrase.orEmpty()) }
    var includeCreds by remember { mutableStateOf(includeSmbPasswords) }
    var exporting by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!exporting) onDismiss() },
        containerColor = CarbonSurface,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Export Backup to SMB Share", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (statusText != null) {
                    Text(statusText!!, color = ElectricCyan, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                if (errorText != null) {
                    Text(errorText!!, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                }
                Text("TARGET SHARE", color = TextMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp)
                smbShares.forEach { share ->
                    val isSelected = selectedShare?.id == share.id
                    Surface(
                        color = if (isSelected) ExpressiveIndigoContainer else CarbonElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (isSelected) ElectricCyan else HairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .bouncyClickable(enabled = !exporting, focusShape = RoundedCornerShape(10.dp)) {
                                selectedShare = share
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            Icon(Icons.Default.Storage, contentDescription = null, tint = if (isSelected) ElectricCyan else CinemaAmber, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(share.displayName, color = TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                Text("${share.host}/${share.shareName}", color = TextSecondary, fontSize = 10.5.sp)
                            }
                            if (isSelected) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = subfolderPath,
                    onValueChange = { subfolderPath = it },
                    label = { Text("Subfolder (optional, blank = share root)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = HairlineBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedLabelColor = ElectricCyan,
                        unfocusedLabelColor = TextSecondary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Include passwords & server tokens", color = TextSecondary, fontSize = 12.sp)
                    Switch(
                        checked = includeCreds,
                        onCheckedChange = {
                            includeCreds = it
                            if (it) encrypt = true
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = CinemaAmber)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Encrypt with passphrase (AES-256)", color = TextSecondary, fontSize = 12.sp)
                    Switch(
                        checked = encrypt,
                        onCheckedChange = { encrypt = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = ElectricCyan)
                    )
                }
                if (encrypt) {
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text("Passphrase") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = HairlineBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedLabelColor = ElectricCyan,
                            unfocusedLabelColor = TextSecondary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            ExpressiveFocusButton(
                text = if (exporting) "Saving..." else "Save Backup",
                primary = true,
                enabled = !exporting && selectedShare != null && (!encrypt || passphrase.isNotBlank()),
                onClick = {
                    val share = selectedShare ?: return@ExpressiveFocusButton
                    scope.launch {
                        exporting = true
                        errorText = null
                        val res = onExportToShare(
                            share,
                            subfolderPath.trim(),
                            includeCreds,
                            if (encrypt) passphrase else null
                        )
                        res.onSuccess { msg -> statusText = msg }
                            .onFailure { err ->
                                if (err is CancellationException) throw err
                                errorText = err.message ?: "Failed to save backup to SMB share."
                            }
                        exporting = false
                    }
                }
            )
        },
        dismissButton = {
            ExpressiveFocusButton(text = "Close", primary = false, enabled = !exporting, onClick = onDismiss)
        }
    )
}

@Composable
internal fun BackupPassphraseDialog(
    title: String = "Unlock Encrypted Backup",
    errorText: String? = null,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = CinemaAmber, modifier = Modifier.size(20.dp))
                Text(title, color = TextPrimary, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Enter the passphrase used when this backup was exported.",
                    color = TextSecondary,
                    fontSize = 12.5.sp
                )
                if (errorText != null) {
                    Text(errorText, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                }
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("Passphrase") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = HairlineBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedLabelColor = ElectricCyan,
                        unfocusedLabelColor = TextSecondary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            ExpressiveFocusButton(
                text = "Decrypt & Restore",
                primary = true,
                enabled = passphrase.isNotBlank(),
                onClick = { onSubmit(passphrase) }
            )
        },
        dismissButton = {
            ExpressiveFocusButton(text = "Cancel", primary = false, onClick = onDismiss)
        }
    )
}
