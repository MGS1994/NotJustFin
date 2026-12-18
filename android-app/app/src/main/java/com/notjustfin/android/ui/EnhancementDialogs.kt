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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notjustfin.android.data.ExternalMediaUriHelper
import com.notjustfin.android.data.PlaybackPreferences
import com.notjustfin.android.data.ScrobbleManager
import com.notjustfin.android.data.ScrobbleServiceSession
import com.notjustfin.android.data.SyncPlayUiState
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
import com.notjustfin.android.viewmodel.ScrobblePairingUiState

@Composable
internal fun SyncPlayDialog(
    syncPlayState: SyncPlayUiState,
    defaultRoomName: String,
    onRefresh: () -> Unit,
    onCreateRoom: (String) -> Unit,
    onJoinRoom: (String) -> Unit,
    onLeaveRoom: () -> Unit,
    onDismiss: () -> Unit
) {
    var roomNameInput by remember { mutableStateOf(defaultRoomName) }

    LaunchedEffect(Unit) {
        onRefresh()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Groups,
                        contentDescription = null,
                        tint = CinemaAmber,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("SyncPlay Watch Together", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh rooms", tint = ElectricCyan)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val active = syncPlayState.activeGroup
                if (active != null) {
                    Surface(
                        color = ExpressiveIndigoContainer.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, CinemaAmber.copy(alpha = 0.65f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "ACTIVE ROOM · ${active.groupName}",
                                    color = CinemaAmber,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (syncPlayState.isConnectedSocket) {
                                        if (syncPlayState.lastPingMs > 0L) "LIVE · ${syncPlayState.lastPingMs}ms" else "LIVE"
                                    } else {
                                        "Connecting..."
                                    },
                                    color = if (syncPlayState.isConnectedSocket) ElectricCyan else TextMuted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (active.participants.isNotEmpty()) {
                                Text(
                                    text = "Watching: ${active.participants.joinToString(", ")}",
                                    color = TextPrimary,
                                    fontSize = 13.sp
                                )
                            }
                            if (!active.playingItemName.isNullOrBlank()) {
                                Text(
                                    text = "Now queued: ${active.playingItemName}",
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            OutlinedButton(
                                onClick = onLeaveRoom,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFFF87171).copy(alpha = 0.55f))
                            ) {
                                Text("Leave Room", color = Color(0xFFFCA5A5), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Create or join a Jellyfin SyncPlay room to synchronize play, pause, and seeks with friends.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = roomNameInput,
                        onValueChange = { roomNameInput = it },
                        singleLine = true,
                        label = { Text("Room name") },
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
                    Button(
                        onClick = { onCreateRoom(roomNameInput) },
                        enabled = !syncPlayState.isLoading,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Create Watch Party", fontWeight = FontWeight.Bold)
                    }
                }

                if (syncPlayState.isLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(color = CinemaAmber, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Text("Syncing rooms with Jellyfin...", color = TextSecondary, fontSize = 12.sp)
                    }
                }

                syncPlayState.statusMessage?.let { msg ->
                    Text(msg, color = ElectricCyan, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                syncPlayState.error?.let { err ->
                    Text(err, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                }

                val otherRooms = syncPlayState.availableGroups.filter { it.groupId != active?.groupId }
                if (otherRooms.isNotEmpty()) {
                    Text("Available Server Rooms", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    otherRooms.forEach { group ->
                        Surface(
                            color = CarbonElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HairlineBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = group.groupName,
                                        color = TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sub = buildString {
                                        append("${group.participants.size.coerceAtLeast(1)} viewer(s)")
                                        if (!group.playingItemName.isNullOrBlank()) {
                                            append(" · ${group.playingItemName}")
                                        }
                                    }
                                    Text(sub, color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = { onJoinRoom(group.groupId) },
                                    colors = ButtonDefaults.buttonColors(containerColor = CinemaAmber, contentColor = ObsidianBg),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Join", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                } else if (active == null && !syncPlayState.isLoading) {
                    Text("No active SyncPlay rooms on this Jellyfin server yet.", color = TextMuted, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = CinemaAmber, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
internal fun OpenFileOrUrlDialog(
    errorText: String?,
    onBrowseLocalFile: (() -> Unit)?,
    onLaunchUrl: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var urlInput by remember { mutableStateOf("") }
    val isMagnet = ExternalMediaUriHelper.isMagnetUri(urlInput)
    val canLaunch = ExternalMediaUriHelper.isSupportedExternalMediaUri(urlInput)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Link, contentDescription = null, tint = CinemaAmber, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text("Open File or Stream URL", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Play any local video file or direct HTTP, HTTPS, or RTSP stream URL in NotJustFin.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    singleLine = true,
                    placeholder = { Text("https://... or rtsp://...", color = TextMuted) },
                    label = { Text("Stream URL") },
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
                    listOf("https://", "http://", "rtsp://").forEach { prefix ->
                        Surface(
                            color = CarbonElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { urlInput = prefix }
                        ) {
                            Text(
                                text = prefix,
                                color = ElectricCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                if (isMagnet) {
                    Text(
                        text = "Magnet links require an external torrent streamer. Paste a direct HTTP/HTTPS/RTSP URL or pick a local video file.",
                        color = Color(0xFFFCA5A5),
                        fontSize = 12.sp
                    )
                } else if (!errorText.isNullOrBlank()) {
                    Text(errorText, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                }

                if (onBrowseLocalFile != null) {
                    OutlinedButton(
                        onClick = onBrowseLocalFile,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CinemaAmber.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = CinemaAmber, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Pick Local Video File", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onLaunchUrl(urlInput) },
                enabled = canLaunch,
                colors = ButtonDefaults.buttonColors(containerColor = CinemaAmber, contentColor = ObsidianBg),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Play", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}

@Composable
internal fun ScrobbleSettingsDialog(
    traktSession: ScrobbleServiceSession,
    simklSession: ScrobbleServiceSession,
    pairingState: ScrobblePairingUiState?,
    prefs: PlaybackPreferences,
    onUpdatePrefs: (PlaybackPreferences) -> Unit,
    onStartTraktPairing: (clientId: String, clientSecret: String) -> Unit,
    onStartSimklPairing: (clientId: String) -> Unit,
    onCancelPairing: () -> Unit,
    onDisconnectTrakt: () -> Unit,
    onDisconnectSimkl: () -> Unit,
    onDismiss: () -> Unit
) {
    var traktClientId by remember(traktSession.clientId) {
        mutableStateOf(ScrobbleManager.effectiveTraktClientId(traktSession))
    }
    var traktClientSecret by remember(traktSession.clientSecret) {
        mutableStateOf(ScrobbleManager.effectiveTraktClientSecret(traktSession))
    }
    var simklClientId by remember(simklSession.clientId) {
        mutableStateOf(ScrobbleManager.effectiveSimklClientId(simklSession))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CarbonSurface,
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Sync, contentDescription = null, tint = CinemaAmber, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text("Trakt & Simkl Scrobbling", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Optionally connect Trakt or Simkl via TV-friendly Device Code to sync SMB & Jellyfin watched history.",
                    color = TextSecondary,
                    fontSize = 12.sp
                )

                // Active Device Code / PIN prompt
                if (pairingState != null) {
                    Surface(
                        color = ExpressiveIndigoContainer.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (pairingState.service == "trakt") "TRAKT DEVICE PAIRING" else "SIMKL PIN PAIRING",
                                color = ElectricCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            val prompt = pairingState.prompt
                            if (pairingState.isRequestingCode) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CircularProgressIndicator(color = CinemaAmber, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                    Text("Requesting activation code...", color = TextPrimary, fontSize = 13.sp)
                                }
                            } else if (prompt != null) {
                                Text("1. Visit ${prompt.verificationUrl}", color = TextPrimary, fontSize = 13.sp)
                                Text("2. Enter this code:", color = TextSecondary, fontSize = 12.sp)
                                Surface(
                                    color = ObsidianBg,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, CinemaAmber.copy(alpha = 0.7f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = prompt.userCode,
                                            color = CinemaAmber,
                                            fontSize = 24.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 3.sp
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CircularProgressIndicator(color = ElectricCyan, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                    Text("Waiting for authorization...", color = TextSecondary, fontSize = 12.sp)
                                }
                            }
                            pairingState.error?.let { err ->
                                Text(err, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                            }
                            TextButton(onClick = onCancelPairing) {
                                Text("Cancel Pairing", color = TextSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }

                // Trakt Section
                Surface(
                    color = CarbonElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HairlineBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Trakt.tv", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            if (traktSession.isConnected) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF4ADE80), modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = traktSession.username.ifBlank { "Connected" },
                                        color = Color(0xFF4ADE80),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        if (traktSession.isConnected) {
                            OutlinedButton(
                                onClick = onDisconnectTrakt,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFFF87171).copy(alpha = 0.5f))
                            ) {
                                Text("Disconnect Trakt", color = Color(0xFFFCA5A5), fontSize = 12.sp)
                            }
                        } else {
                            OutlinedTextField(
                                value = traktClientId,
                                onValueChange = { traktClientId = it },
                                singleLine = true,
                                label = { Text("Trakt Client ID") },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ElectricCyan,
                                    unfocusedBorderColor = HairlineBorder,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = traktClientSecret,
                                onValueChange = { traktClientSecret = it },
                                singleLine = true,
                                label = { Text("Trakt Client Secret (optional)") },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ElectricCyan,
                                    unfocusedBorderColor = HairlineBorder,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = { onStartTraktPairing(traktClientId, traktClientSecret) },
                                colors = ButtonDefaults.buttonColors(containerColor = CinemaAmber, contentColor = ObsidianBg),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Sign In with Trakt Device Code", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }

                // Simkl Section
                Surface(
                    color = CarbonElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HairlineBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Simkl.com", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            if (simklSession.isConnected) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF4ADE80), modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = simklSession.username.ifBlank { "Connected" },
                                        color = Color(0xFF4ADE80),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        if (simklSession.isConnected) {
                            OutlinedButton(
                                onClick = onDisconnectSimkl,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFFF87171).copy(alpha = 0.5f))
                            ) {
                                Text("Disconnect Simkl", color = Color(0xFFFCA5A5), fontSize = 12.sp)
                            }
                        } else {
                            OutlinedTextField(
                                value = simklClientId,
                                onValueChange = { simklClientId = it },
                                singleLine = true,
                                label = { Text("Simkl Client ID") },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ElectricCyan,
                                    unfocusedBorderColor = HairlineBorder,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = { onStartSimklPairing(simklClientId) },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Sign In with Simkl PIN", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }

                // Library source toggles
                Surface(
                    color = CarbonElevated,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HairlineBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Scrobble Libraries", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("SMB & Offline Library", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text("Sync SMB movies/episodes watched status", color = TextMuted, fontSize = 11.sp)
                            }
                            Switch(
                                checked = prefs.scrobbleSmbEnabled,
                                onCheckedChange = { onUpdatePrefs(prefs.copy(scrobbleSmbEnabled = it)) },
                                colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = CinemaAmber)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Jellyfin Library", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text("Also scrobble Jellyfin playback to Trakt/Simkl", color = TextMuted, fontSize = 11.sp)
                            }
                            Switch(
                                checked = prefs.scrobbleJellyfinEnabled,
                                onCheckedChange = { onUpdatePrefs(prefs.copy(scrobbleJellyfinEnabled = it)) },
                                colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = CinemaAmber)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = CinemaAmber, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
