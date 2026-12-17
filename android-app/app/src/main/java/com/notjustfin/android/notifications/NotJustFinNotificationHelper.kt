package com.notjustfin.android.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.notjustfin.android.MainActivity
import com.notjustfin.android.R
import kotlin.math.abs

/**
 * Central Android Notification Channel registry and Android 13–15 permission/intent helper.
 * Registering all channels on startup ensures Android Settings → App Info → Notifications
 * always shows granular notification controls for Downloads, Media Playback, and Chromecast.
 */
object NotJustFinNotificationHelper {

    const val CHANNEL_DOWNLOADS_PROGRESS = "notjustfin_downloads_progress"
    const val CHANNEL_DOWNLOADS_ALERTS = "notjustfin_downloads_alerts"
    const val CHANNEL_MEDIA_PLAYBACK = "notjustfin_playback"
    const val CHANNEL_CAST_RELAY = "notjustfin_cast_proxy"

    const val EXTRA_OPEN_DOWNLOADS = "com.notjustfin.android.extra.OPEN_DOWNLOADS"
    const val EXTRA_OPEN_CAST_REMOTE = "com.notjustfin.android.extra.OPEN_CAST_REMOTE"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.applicationContext.getSystemService(NotificationManager::class.java) ?: return

        val channels = listOf(
            NotificationChannel(
                CHANNEL_DOWNLOADS_PROGRESS,
                "Offline Download Progress",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows live download progress for movies and episodes saved offline."
                setShowBadge(false)
            },
            NotificationChannel(
                CHANNEL_DOWNLOADS_ALERTS,
                "Offline Download Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts when an offline movie or episode finishes downloading or fails."
                setShowBadge(true)
            },
            NotificationChannel(
                CHANNEL_MEDIA_PLAYBACK,
                "Media Playback Controls",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Lock-screen and notification controls for active video playback."
                setShowBadge(false)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            },
            NotificationChannel(
                CHANNEL_CAST_RELAY,
                "Chromecast & Local Streaming",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps local Wi-Fi streaming active when casting SMB or offline videos."
                setShowBadge(false)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
        )

        channels.forEach { channel ->
            if (nm.getNotificationChannel(channel.id) == null) {
                nm.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun buildOpenAppPendingIntent(
        context: Context,
        requestCode: Int,
        openDownloads: Boolean = false,
        openCastRemote: Boolean = false
    ): PendingIntent {
        val intent = Intent(context.applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (openDownloads) putExtra(EXTRA_OPEN_DOWNLOADS, true)
            if (openCastRemote) putExtra(EXTRA_OPEN_CAST_REMOTE, true)
        }
        return PendingIntent.getActivity(
            context.applicationContext,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun postDownloadResultNotification(
        context: Context,
        itemId: String,
        title: String,
        subtitle: String?,
        success: Boolean,
        detailText: String
    ) {
        val appCtx = context.applicationContext
        ensureChannels(appCtx)
        if (!hasNotificationPermission(appCtx)) return

        val notifId = 5100 + (abs(itemId.hashCode()) % 4000)
        val contentTitle = if (success) "Download Complete" else "Download Failed"
        val body = buildString {
            append(title)
            if (!subtitle.isNullOrBlank()) {
                append(" · ")
                append(subtitle)
            }
            if (detailText.isNotBlank()) {
                append(" — ")
                append(detailText)
            }
        }

        val notification = NotificationCompat.Builder(appCtx, CHANNEL_DOWNLOADS_ALERTS)
            .setSmallIcon(
                if (success) android.R.drawable.stat_sys_download_done
                else android.R.drawable.stat_notify_error
            )
            .setContentTitle(contentTitle)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(
                buildOpenAppPendingIntent(
                    context = appCtx,
                    requestCode = notifId,
                    openDownloads = true
                )
            )
            .build()

        runCatching {
            NotificationManagerCompat.from(appCtx).notify(notifId, notification)
        }
    }
}
