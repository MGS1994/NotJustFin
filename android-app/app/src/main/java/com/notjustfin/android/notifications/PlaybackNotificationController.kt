package com.notjustfin.android.notifications

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Handler
import android.os.Looper
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.media.app.NotificationCompat.MediaStyle
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Engine-agnostic MediaSessionCompat + MediaStyle lock-screen & notification-shade playback
 * controller that works seamlessly across BOTH Media3 ExoPlayer and Built-in libmpv.
 *
 * Provides Play/Pause, -10s Rewind, +30s Forward, live seekbar progress, poster artwork,
 * and Bluetooth/headset hardware button controls without coupling to a single player engine.
 */
class PlaybackNotificationController(
    context: Context,
    private val isTv: Boolean,
    private val onTogglePlayPause: () -> Unit,
    private val onRewind10s: () -> Unit,
    private val onForward30s: () -> Unit,
    private val onSeekTo: (Long) -> Unit,
    private val onClosePlayer: () -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var mediaSession: MediaSessionCompat? = null
    private var receiverRegistered = false
    private var released = false

    private var currentTitle: String = ""
    private var currentSubtitle: String = ""
    private var currentArtworkUrl: String = ""
    private var currentArtworkBitmap: Bitmap? = null
    private var currentDurationMs: Long = 0L
    private var currentPositionMs: Long = 0L
    private var currentIsPlaying: Boolean = false
    private var currentSpeed: Float = 1f
    private var lastNotificationPostMs: Long = 0L

    private val actionReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (released) return
            when (intent?.action) {
                ACTION_TOGGLE_PLAY_PAUSE -> mainHandler.post { if (!released) onTogglePlayPause() }
                ACTION_REWIND_10 -> mainHandler.post { if (!released) onRewind10s() }
                ACTION_FORWARD_30 -> mainHandler.post { if (!released) onForward30s() }
                ACTION_CLOSE -> mainHandler.post { if (!released) onClosePlayer() }
            }
        }
    }

    init {
        if (!isTv) {
            NotJustFinNotificationHelper.ensureChannels(appContext)
            initSessionAndReceiver()
        }
    }

    private fun initSessionAndReceiver() {
        runCatching {
            val session = MediaSessionCompat(appContext, "NotJustFinPlaybackSession").apply {
                setCallback(
                    object : MediaSessionCompat.Callback() {
                        override fun onPlay() {
                            if (!released && !currentIsPlaying) onTogglePlayPause()
                        }

                        override fun onPause() {
                            if (!released && currentIsPlaying) onTogglePlayPause()
                        }

                        override fun onRewind() {
                            if (!released) onRewind10s()
                        }

                        override fun onFastForward() {
                            if (!released) onForward30s()
                        }

                        override fun onSkipToPrevious() {
                            if (!released) onRewind10s()
                        }

                        override fun onSkipToNext() {
                            if (!released) onForward30s()
                        }

                        override fun onSeekTo(pos: Long) {
                            if (!released && pos >= 0L) onSeekTo(pos)
                        }

                        override fun onStop() {
                            if (!released) onClosePlayer()
                        }
                    },
                    mainHandler
                )
                isActive = true
            }
            mediaSession = session

            val filter = IntentFilter().apply {
                addAction(ACTION_TOGGLE_PLAY_PAUSE)
                addAction(ACTION_REWIND_10)
                addAction(ACTION_FORWARD_30)
                addAction(ACTION_CLOSE)
            }
            ContextCompat.registerReceiver(
                appContext,
                actionReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }
    }

    fun updateMetadata(
        title: String,
        subtitle: String,
        artworkUrl: String?,
        durationMs: Long
    ) {
        if (isTv || released) return
        val normalizedUrl = artworkUrl.orEmpty().trim()
        val metadataChanged = title != currentTitle ||
            subtitle != currentSubtitle ||
            (durationMs > 0L && durationMs != currentDurationMs)

        currentTitle = title
        currentSubtitle = subtitle
        if (durationMs > 0L) currentDurationMs = durationMs

        if (normalizedUrl.isNotBlank() && normalizedUrl != currentArtworkUrl) {
            currentArtworkUrl = normalizedUrl
            loadArtworkAsync(normalizedUrl)
        }

        if (metadataChanged) {
            pushMediaMetadata()
            postNotification(force = true)
        }
    }

    fun updatePlaybackState(
        isPlaying: Boolean,
        isBuffering: Boolean,
        positionMs: Long,
        durationMs: Long,
        speed: Float = 1f
    ) {
        if (isTv || released) return
        val playStateChanged = isPlaying != currentIsPlaying
        val durationChanged = durationMs > 0L && durationMs != currentDurationMs

        currentIsPlaying = isPlaying
        currentPositionMs = positionMs.coerceAtLeast(0L)
        if (durationMs > 0L) currentDurationMs = durationMs
        currentSpeed = speed.coerceAtLeast(0.25f)

        val stateCode = when {
            isBuffering -> PlaybackStateCompat.STATE_BUFFERING
            isPlaying -> PlaybackStateCompat.STATE_PLAYING
            else -> PlaybackStateCompat.STATE_PAUSED
        }

        val actions = PlaybackStateCompat.ACTION_PLAY_PAUSE or
            PlaybackStateCompat.ACTION_PLAY or
            PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_REWIND or
            PlaybackStateCompat.ACTION_FAST_FORWARD or
            PlaybackStateCompat.ACTION_SEEK_TO or
            PlaybackStateCompat.ACTION_STOP

        val playbackState = PlaybackStateCompat.Builder()
            .setActions(actions)
            .setState(stateCode, currentPositionMs, if (isPlaying) currentSpeed else 0f)
            .build()

        runCatching { mediaSession?.setPlaybackState(playbackState) }
        if (durationChanged) {
            pushMediaMetadata()
        }

        val now = System.currentTimeMillis()
        if (playStateChanged || durationChanged || now - lastNotificationPostMs >= 4_000L) {
            postNotification(force = playStateChanged || durationChanged)
        }
    }

    private fun loadArtworkAsync(url: String) {
        scope.launch {
            val bitmap = runCatching {
                val request = ImageRequest.Builder(appContext)
                    .data(url)
                    .size(512)
                    .allowHardware(false)
                    .build()
                val result = Coil.imageLoader(appContext).execute(request)
                ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
            }.getOrNull()
            if (bitmap != null && !released && url == currentArtworkUrl) {
                mainHandler.post {
                    if (!released && url == currentArtworkUrl) {
                        currentArtworkBitmap = bitmap
                        pushMediaMetadata()
                        postNotification(force = true)
                    }
                }
            }
        }
    }

    private fun pushMediaMetadata() {
        val builder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, currentTitle.ifBlank { "NotJustFin" })
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, currentSubtitle.ifBlank { "NotJustFin Player" })
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, currentDurationMs.coerceAtLeast(0L))
        currentArtworkBitmap?.let { bmp ->
            builder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, bmp)
            builder.putBitmap(MediaMetadataCompat.METADATA_KEY_ART, bmp)
        }
        runCatching { mediaSession?.setMetadata(builder.build()) }
    }

    private fun postNotification(force: Boolean) {
        if (isTv || released) return
        if (!NotJustFinNotificationHelper.hasNotificationPermission(appContext)) return
        val session = mediaSession ?: return
        val now = System.currentTimeMillis()
        if (!force && now - lastNotificationPostMs < 1_500L) return
        lastNotificationPostMs = now

        val contentIntent = NotJustFinNotificationHelper.buildOpenAppPendingIntent(
            context = appContext,
            requestCode = 4801
        )
        val rewindIntent = actionPendingIntent(ACTION_REWIND_10, 4802)
        val playPauseIntent = actionPendingIntent(ACTION_TOGGLE_PLAY_PAUSE, 4803)
        val forwardIntent = actionPendingIntent(ACTION_FORWARD_30, 4804)
        val closeIntent = actionPendingIntent(ACTION_CLOSE, 4805)

        val playPauseIcon = if (currentIsPlaying) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }
        val playPauseLabel = if (currentIsPlaying) "Pause" else "Play"

        val notification = NotificationCompat.Builder(appContext, NotJustFinNotificationHelper.CHANNEL_MEDIA_PLAYBACK)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(currentTitle.ifBlank { "Playing Video" })
            .setContentText(currentSubtitle.ifBlank { "NotJustFin" })
            .setLargeIcon(currentArtworkBitmap)
            .setContentIntent(contentIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setOngoing(currentIsPlaying)
            .setShowWhen(false)
            .setDeleteIntent(closeIntent)
            .addAction(android.R.drawable.ic_media_rew, "Rewind 10s", rewindIntent)
            .addAction(playPauseIcon, playPauseLabel, playPauseIntent)
            .addAction(android.R.drawable.ic_media_ff, "Forward 30s", forwardIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Close", closeIntent)
            .setStyle(
                MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
            .build()

        runCatching {
            NotificationManagerCompat.from(appContext).notify(NOTIFICATION_ID, notification)
        }
    }

    private fun actionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(action).setPackage(appContext.packageName)
        return PendingIntent.getBroadcast(
            appContext,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun release() {
        if (released) return
        released = true
        mainHandler.removeCallbacksAndMessages(null)
        scope.cancel()
        runCatching {
            NotificationManagerCompat.from(appContext).cancel(NOTIFICATION_ID)
        }
        if (receiverRegistered) {
            receiverRegistered = false
            runCatching { appContext.unregisterReceiver(actionReceiver) }
        }
        runCatching {
            mediaSession?.isActive = false
            mediaSession?.release()
        }
        mediaSession = null
        currentArtworkBitmap = null
    }

    companion object {
        private const val NOTIFICATION_ID = 4800
        private const val ACTION_TOGGLE_PLAY_PAUSE = "com.notjustfin.android.playback.TOGGLE_PLAY_PAUSE"
        private const val ACTION_REWIND_10 = "com.notjustfin.android.playback.REWIND_10"
        private const val ACTION_FORWARD_30 = "com.notjustfin.android.playback.FORWARD_30"
        private const val ACTION_CLOSE = "com.notjustfin.android.playback.CLOSE"
    }
}
