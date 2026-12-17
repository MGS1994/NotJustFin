package com.notjustfin.android.notifications

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.notjustfin.android.data.OfflineDownloadManager
import com.notjustfin.android.smb.OfflineDownloadRecord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground `dataSync` service that keeps offline movie/episode downloads alive in the background
 * and publishes a clean live progress notification with a one-tap Cancel action.
 */
class DownloadForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null
    private var foregroundStarted = false
    private var lastNotificationUpdateMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        NotJustFinNotificationHelper.ensureChannels(this)

        when (intent?.action) {
            ACTION_CANCEL_ITEM -> {
                val targetId = intent.getStringExtra(EXTRA_ITEM_ID)
                if (!targetId.isNullOrBlank()) {
                    OfflineDownloadManager.cancelOrDeleteDownload(this, targetId)
                } else {
                    val activeIds = OfflineDownloadManager.downloads.value.values
                        .filter {
                            it.status == OfflineDownloadRecord.STATUS_DOWNLOADING ||
                                it.status == OfflineDownloadRecord.STATUS_QUEUED
                        }
                        .map { it.itemId }
                    activeIds.forEach { OfflineDownloadManager.cancelOrDeleteDownload(this, it) }
                }
            }
        }

        val active = currentActiveDownloads()
        if (active.isEmpty()) {
            stopForegroundAndSelf()
            return START_NOT_STICKY
        }

        val initialNotif = buildProgressNotification(active)
        if (!foregroundStarted) {
            promoteToForeground(initialNotif)
            foregroundStarted = true
        } else {
            notifySafely(initialNotif)
        }

        if (observerJob == null) {
            observerJob = serviceScope.launch {
                OfflineDownloadManager.downloads.collectLatest { map ->
                    val currentActive = map.values.filter {
                        it.status == OfflineDownloadRecord.STATUS_DOWNLOADING ||
                            it.status == OfflineDownloadRecord.STATUS_QUEUED
                    }
                    if (currentActive.isEmpty()) {
                        stopForegroundAndSelf()
                        return@collectLatest
                    }
                    val now = System.currentTimeMillis()
                    if (now - lastNotificationUpdateMs >= 450L) {
                        lastNotificationUpdateMs = now
                        notifySafely(buildProgressNotification(currentActive))
                    }
                }
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        observerJob?.cancel()
        observerJob = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun currentActiveDownloads(): List<OfflineDownloadRecord> {
        return OfflineDownloadManager.downloads.value.values.filter {
            it.status == OfflineDownloadRecord.STATUS_DOWNLOADING ||
                it.status == OfflineDownloadRecord.STATUS_QUEUED
        }
    }

    private fun promoteToForeground(notification: Notification) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }
    }

    private fun notifySafely(notification: Notification) {
        if (!NotJustFinNotificationHelper.hasNotificationPermission(this)) return
        runCatching {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification)
        }
    }

    private fun stopForegroundAndSelf() {
        foregroundStarted = false
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
    }

    private fun buildProgressNotification(active: List<OfflineDownloadRecord>): Notification {
        val openIntent = NotJustFinNotificationHelper.buildOpenAppPendingIntent(
            context = this,
            requestCode = 4901,
            openDownloads = true
        )

        val builder = NotificationCompat.Builder(this, NotJustFinNotificationHelper.CHANNEL_DOWNLOADS_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openIntent)

        if (active.size == 1) {
            val item = active.first()
            val label = if (!item.seriesName.isNullOrBlank() && item.seasonNumber != null && item.episodeNumber != null) {
                "${item.seriesName} · S${item.seasonNumber}E${item.episodeNumber}"
            } else {
                item.title
            }
            val pct = if (item.totalBytes > 0L) {
                ((item.downloadedBytes.toDouble() / item.totalBytes.toDouble()) * 100.0)
                    .toInt()
                    .coerceIn(0, 100)
            } else {
                -1
            }
            val statusLine = if (pct >= 0) {
                "$pct% · ${OfflineDownloadManager.formatBytes(item.downloadedBytes)} / ${OfflineDownloadManager.formatBytes(item.totalBytes)}"
            } else if (item.downloadedBytes > 0L) {
                "Downloading · ${OfflineDownloadManager.formatBytes(item.downloadedBytes)}"
            } else {
                "Preparing download..."
            }

            val cancelIntent = Intent(this, DownloadForegroundService::class.java).apply {
                action = ACTION_CANCEL_ITEM
                putExtra(EXTRA_ITEM_ID, item.itemId)
            }
            val cancelPending = PendingIntent.getService(
                this,
                4902,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            builder
                .setContentTitle(label)
                .setContentText(statusLine)
                .setProgress(100, pct.coerceAtLeast(0), pct < 0)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelPending)
        } else {
            val totalKnown = active.sumOf { it.totalBytes.coerceAtLeast(0L) }
            val downloaded = active.sumOf { it.downloadedBytes.coerceAtLeast(0L) }
            val pct = if (totalKnown > 0L) {
                ((downloaded.toDouble() / totalKnown.toDouble()) * 100.0).toInt().coerceIn(0, 100)
            } else {
                -1
            }
            val subtitle = if (pct >= 0) {
                "$pct% · ${OfflineDownloadManager.formatBytes(downloaded)} / ${OfflineDownloadManager.formatBytes(totalKnown)}"
            } else {
                "${OfflineDownloadManager.formatBytes(downloaded)} downloaded"
            }

            val cancelAllIntent = Intent(this, DownloadForegroundService::class.java).apply {
                action = ACTION_CANCEL_ITEM
            }
            val cancelAllPending = PendingIntent.getService(
                this,
                4903,
                cancelAllIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            builder
                .setContentTitle("Downloading ${active.size} videos")
                .setContentText(subtitle)
                .setProgress(100, pct.coerceAtLeast(0), pct < 0)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel All", cancelAllPending)
        }

        return builder.build()
    }

    companion object {
        private const val NOTIFICATION_ID = 4900
        private const val ACTION_CANCEL_ITEM = "com.notjustfin.android.action.CANCEL_OFFLINE_DOWNLOAD"
        private const val EXTRA_ITEM_ID = "extra_item_id"

        fun sync(context: Context) {
            val appCtx = context.applicationContext
            val hasActive = OfflineDownloadManager.downloads.value.values.any {
                it.status == OfflineDownloadRecord.STATUS_DOWNLOADING ||
                    it.status == OfflineDownloadRecord.STATUS_QUEUED
            }
            val intent = Intent(appCtx, DownloadForegroundService::class.java)
            if (hasActive) {
                runCatching { ContextCompat.startForegroundService(appCtx, intent) }
            } else {
                runCatching { appCtx.stopService(intent) }
            }
        }
    }
}
