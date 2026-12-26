package com.notjustfin.android

import android.Manifest
import android.app.PictureInPictureParams
import android.app.SearchManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.notjustfin.android.data.ExternalMediaUriHelper
import com.notjustfin.android.data.JellyfinClient
import com.notjustfin.android.notifications.NotJustFinNotificationHelper
import com.notjustfin.android.tv.LocalIsTv
import com.notjustfin.android.tv.isAndroidTvDevice
import com.notjustfin.android.ui.NotJustFinApp
import com.notjustfin.android.ui.theme.NotJustFinTheme
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : ComponentActivity() {

    companion object {
        private val coilInitialized = AtomicBoolean(false)
    }

    var isInPipMode by mutableStateOf(false)
        private set

    var pendingDeepLinkItemId by mutableStateOf<String?>(null)
        private set

    var pendingDeepLinkDetailId by mutableStateOf<String?>(null)
        private set

    var pendingSearchQuery by mutableStateOf<String?>(null)
        private set

    var pendingExternalUri by mutableStateOf<String?>(null)
        private set

    var pendingExternalTitle by mutableStateOf<String?>(null)
        private set

    var pendingExternalError by mutableStateOf<String?>(null)
        private set

    var pendingOpenDownloads by mutableStateOf(false)
        private set

    var pendingOpenCastRemote by mutableStateOf(false)
        private set

    var isPlayerActiveForPip: Boolean = false
    var activeVideoWidth: Int = 16
    var activeVideoHeight: Int = 9
    private var isTvDevice: Boolean = false

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Permission result handled gracefully by NotJustFinNotificationHelper checks */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.notjustfin.android.data.CrashLogStore.install(applicationContext)
        isTvDevice = isAndroidTvDevice(applicationContext)
        NotJustFinNotificationHelper.ensureChannels(applicationContext)
        extractIncomingIntentExtras(intent)

        // True edge-to-edge transparent dark system bars for modern immersive hero artwork
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        // Initialize Coil once per process, sharing HTTP/2 sockets with JellyfinClient and tuning RAM for TV sticks
        if (coilInitialized.compareAndSet(false, true)) {
            val appCtx = applicationContext
            val memPercent = if (isTvDevice) 0.16 else 0.25
            val diskBytes = if (isTvDevice) 100L * 1024L * 1024L else 150L * 1024L * 1024L
            val imageLoader = ImageLoader.Builder(appCtx)
                .okHttpClient { JellyfinClient.sharedOkHttpClient }
                .allowRgb565(true)
                .memoryCache {
                    MemoryCache.Builder(appCtx)
                        .maxSizePercent(memPercent)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(appCtx.cacheDir.resolve("notjustfin_image_cache"))
                        .maxSizeBytes(diskBytes)
                        .build()
                }
                .crossfade(true)
                .respectCacheHeaders(false)
                .build()
            Coil.setImageLoader(imageLoader)
        }

        setContent {
            NotJustFinTheme {
                CompositionLocalProvider(LocalIsTv provides isTvDevice) {
                    NotJustFinApp(
                        deepLinkPlayItemId = pendingDeepLinkItemId,
                        onConsumeDeepLink = { pendingDeepLinkItemId = null },
                        deepLinkDetailItemId = pendingDeepLinkDetailId,
                        onConsumeDetailDeepLink = { pendingDeepLinkDetailId = null },
                        incomingSearchQuery = pendingSearchQuery,
                        onConsumeIncomingSearchQuery = { pendingSearchQuery = null },
                        externalMediaUri = pendingExternalUri,
                        externalMediaTitle = pendingExternalTitle,
                        externalMediaError = pendingExternalError,
                        onConsumeExternalMedia = {
                            pendingExternalUri = null
                            pendingExternalTitle = null
                            pendingExternalError = null
                        },
                        openDownloadsRequested = pendingOpenDownloads,
                        onConsumeOpenDownloads = { pendingOpenDownloads = false },
                        openCastRemoteRequested = pendingOpenCastRemote,
                        onConsumeOpenCastRemote = { pendingOpenCastRemote = false },
                        onRequestNotificationPermission = ::requestNotificationPermissionIfNeeded
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingIntentExtras(intent)
    }

    fun requestNotificationPermissionIfNeeded() {
        if (isTvDevice) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotJustFinNotificationHelper.hasNotificationPermission(this)
        ) {
            runCatching {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun extractIncomingIntentExtras(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(NotJustFinNotificationHelper.EXTRA_OPEN_DOWNLOADS, false)) {
            pendingOpenDownloads = true
        }
        if (intent.getBooleanExtra(NotJustFinNotificationHelper.EXTRA_OPEN_CAST_REMOTE, false)) {
            pendingOpenCastRemote = true
        }

        if (intent.action == Intent.ACTION_SEARCH) {
            val query = intent.getStringExtra(SearchManager.QUERY)?.trim()
            if (!query.isNullOrBlank()) {
                pendingSearchQuery = query
            }
        }

        val data = intent.data ?: return
        val rawUri = data.toString()
        when {
            data.scheme.equals("notjustfin", ignoreCase = true) &&
                data.host.equals("play", ignoreCase = true) -> {
                val id = data.getQueryParameter("id")?.takeIf { it.isNotBlank() }
                if (id != null) pendingDeepLinkItemId = id
            }
            data.scheme.equals("notjustfin", ignoreCase = true) &&
                data.host.equals("detail", ignoreCase = true) -> {
                val id = data.getQueryParameter("id")?.takeIf { it.isNotBlank() }
                if (id != null) pendingDeepLinkDetailId = id
            }
            data.scheme.equals("notjustfin", ignoreCase = true) &&
                data.host.equals("stream", ignoreCase = true) -> {
                val targetUrl = data.getQueryParameter("url")?.trim().orEmpty()
                if (targetUrl.isNotBlank()) {
                    queueExternalMediaUri(targetUrl, data.getQueryParameter("title"), null)
                }
            }
            intent.action == Intent.ACTION_VIEW -> {
                val cursorName = resolveContentDisplayName(data)
                queueExternalMediaUri(rawUri, cursorName, intent.getStringExtra(Intent.EXTRA_TITLE))
            }
        }
    }

    private fun queueExternalMediaUri(rawUri: String, cursorName: String?, titleExtra: String?) {
        if (ExternalMediaUriHelper.isMagnetUri(rawUri)) {
            pendingExternalError = "Magnet torrent links require an external torrent streamer; NotJustFin plays local files and HTTP/HTTPS/RTSP streams directly."
            return
        }
        if (!ExternalMediaUriHelper.isSupportedExternalMediaUri(rawUri)) {
            pendingExternalError = "Unsupported media link scheme: ${ExternalMediaUriHelper.schemeOf(rawUri).ifBlank { "unknown" }}"
            return
        }
        pendingExternalUri = rawUri
        pendingExternalTitle = ExternalMediaUriHelper.extractDisplayName(
            rawUri = rawUri,
            cursorDisplayName = cursorName ?: titleExtra
        )
        pendingExternalError = null
    }

    private fun resolveContentDisplayName(uri: Uri): String? {
        if (!uri.scheme.equals("content", ignoreCase = true)) return null
        return runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (col >= 0) cursor.getString(col)?.takeIf { it.isNotBlank() } else null
                } else null
            }
        }.getOrNull()
    }

    fun enterPlayerPipMode(videoWidth: Int = activeVideoWidth, videoHeight: Int = activeVideoHeight) {
        if (isTvDevice || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val safeW = if (videoWidth > 0) videoWidth else 16
            val safeH = if (videoHeight > 0) videoHeight else 9
            // Android PiP requires aspect ratio strictly between 1:2.39 and 2.39:1
            val rawRatio = safeW.toFloat() / safeH.toFloat()
            val clampedRatio = rawRatio.coerceIn(0.45f, 2.35f)
            val rational = Rational((clampedRatio * 1000).toInt(), 1000)

            val builder = PictureInPictureParams.Builder()
                .setAspectRatio(rational)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                builder.setAutoEnterEnabled(false)
            }
            enterPictureInPictureMode(builder.build())
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!isTvDevice && isPlayerActiveForPip && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            enterPlayerPipMode()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipMode = isInPictureInPictureMode
    }
}
