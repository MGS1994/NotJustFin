package com.notjustfin.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.notjustfin.android.data.JellyfinClient
import com.notjustfin.android.data.RemoteSubtitleInfo
import com.notjustfin.android.data.ServerSession
import com.notjustfin.android.ui.theme.CarbonElevated
import com.notjustfin.android.ui.theme.CinemaAmber
import com.notjustfin.android.ui.theme.ElectricCyan
import com.notjustfin.android.ui.theme.HairlineBorder
import com.notjustfin.android.ui.theme.TextPrimary
import com.notjustfin.android.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val REMOTE_SUB_LANGUAGES = listOf(
    "English" to "eng",
    "Hindi" to "hin",
    "Spanish" to "spa",
    "French" to "fra",
    "German" to "deu",
    "Japanese" to "jpn",
    "Korean" to "kor",
    "Arabic" to "ara",
    "Portuguese" to "por"
)

/**
 * In-app remote subtitle search powered by Jellyfin's
 * `GET /Items/{id}/RemoteSearch/Subtitles/{language}` and
 * `POST /Items/{id}/RemoteSearch/Subtitles/{subtitleId}`.
 */
@Composable
internal fun RemoteSubtitleSearchSection(
    session: ServerSession,
    jellyfinItemId: String,
    onShowToast: (String) -> Unit,
    onSubtitleDownloaded: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    var selectedLang by remember { mutableStateOf("eng") }
    var isSearching by remember { mutableStateOf(false) }
    var downloadingId by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<RemoteSubtitleInfo>>(emptyList()) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
    ) {
        DrawerSectionHeader("Search Online Subtitles (Jellyfin)")

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            REMOTE_SUB_LANGUAGES.forEach { (label, code) ->
                DrawerChipButton(
                    label = label,
                    selected = selectedLang == code,
                    onClick = { selectedLang = code }
                )
            }
        }

        Surface(
            color = ElectricCyan.copy(alpha = 0.16f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .bouncyClickable(focusShape = RoundedCornerShape(10.dp)) {
                    if (isSearching) return@bouncyClickable
                    isSearching = true
                    statusMessage = null
                    results = emptyList()
                    scope.launch {
                        val outcome = withContext(Dispatchers.IO) {
                            runCatching {
                                val service = JellyfinClient.createService(session.serverUrl)
                                val auth = JellyfinClient.authHeader(session.deviceId, session.accessToken)
                                service.searchRemoteSubtitles(auth, jellyfinItemId, selectedLang)
                            }
                        }
                        isSearching = false
                        outcome.onSuccess { list ->
                            results = list.take(12)
                            if (list.isEmpty()) {
                                statusMessage = "No subtitles found. Make sure OpenSubtitles plugin is enabled on Jellyfin."
                            }
                        }.onFailure { err ->
                            statusMessage = err.message ?: "Subtitle search failed."
                        }
                    }
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.padding(vertical = 9.dp, horizontal = 12.dp)
            ) {
                if (isSearching) {
                    CircularProgressIndicator(
                        color = ElectricCyan,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp)
                    )
                } else {
                    Text(
                        text = "Search ${REMOTE_SUB_LANGUAGES.firstOrNull { it.second == selectedLang }?.first ?: selectedLang}",
                        color = ElectricCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        statusMessage?.let { msg ->
            Text(
                text = msg,
                color = TextSecondary,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }

        results.forEach { sub ->
            val subId = sub.id?.takeIf { it.isNotBlank() } ?: return@forEach
            val isDownloadingThis = downloadingId == subId
            val meta = listOfNotNull(
                sub.providerName?.takeIf { it.isNotBlank() },
                sub.format?.uppercase()?.takeIf { it.isNotBlank() },
                sub.downloadCount?.takeIf { it > 0 }?.let { "$it dl" },
                if (sub.isHearingImpaired == true) "SDH" else null,
                if (sub.isHashMatch == true) "Exact match" else null
            ).joinToString(" · ")

            Surface(
                color = CarbonElevated.copy(alpha = 0.72f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    1.dp,
                    if (sub.isHashMatch == true) CinemaAmber.copy(alpha = 0.55f) else HairlineBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .bouncyClickable(focusShape = RoundedCornerShape(10.dp)) {
                        if (downloadingId != null) return@bouncyClickable
                        downloadingId = subId
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                runCatching {
                                    val service = JellyfinClient.createService(session.serverUrl)
                                    val auth = JellyfinClient.authHeader(session.deviceId, session.accessToken)
                                    service.downloadRemoteSubtitle(auth, jellyfinItemId, subId)
                                }
                            }
                            downloadingId = null
                            res.onSuccess {
                                onShowToast("Subtitle downloaded to Jellyfin")
                                statusMessage = "Downloaded! Reopen subtitles or restart playback to load it."
                                onSubtitleDownloaded()
                            }.onFailure { err ->
                                onShowToast("Download failed: ${err.message ?: "error"}")
                            }
                        }
                    }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = sub.name?.takeIf { it.isNotBlank() } ?: "Subtitle ($selectedLang)",
                            color = TextPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (meta.isNotBlank()) {
                            Text(
                                text = meta,
                                color = if (sub.isHashMatch == true) CinemaAmber else TextSecondary,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                    if (isDownloadingThis) {
                        CircularProgressIndicator(
                            color = ElectricCyan,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(
                            text = "Get",
                            color = ElectricCyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
