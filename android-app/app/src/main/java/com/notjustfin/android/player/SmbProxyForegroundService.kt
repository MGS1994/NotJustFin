package com.notjustfin.android.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.notjustfin.android.R
import com.notjustfin.android.data.SmbShareConfig
import com.notjustfin.android.smb.SmbClientManager
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.min

/**
 * Foreground-Service-hosted loopback HTTP/1.1 Range proxy (`127.0.0.1`) that lets external Android
 * video players (VLC, mpv-android, Kodi, Nova, MX Player) stream and seek authenticated SMB2/SMB3
 * media files with zero credential prompts.
 *
 * Security & lifecycle guards:
 * - Binds strictly to InetAddress.getLoopbackAddress() (127.0.0.1) on an OS-assigned ephemeral port.
 * - Requires a cryptographically random 128-bit per-session URL token verified in constant time.
 * - Opens a dedicated per-request SMB file handle over SmbClientManager's pooled authenticated share
 *   so parallel probe + playback HTTP Range connections never corrupt file offsets.
 * - Runs as a `mediaPlayback` Foreground Service (with a "Stop Proxy" action) and shuts itself down
 *   automatically after 15 minutes of inactivity.
 */
class SmbProxyForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_PROXY) {
            SmbLoopbackProxyEngine.stopServer()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val title = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: "SMB Media Stream"
        ensureNotificationChannel()
        val notification = buildNotification(title)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        SmbLoopbackProxyEngine.stopServer()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "External SMB Stream Proxy",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Streams local SMB videos to external players like VLC, mpv, or Kodi."
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(title: String): Notification {
        val stopIntent = Intent(this, SmbProxyForegroundService::class.java).apply {
            action = ACTION_STOP_PROXY
        }
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val stopPending = PendingIntent.getService(this, 101, stopIntent, pendingFlags)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("Streaming to External Player")
            .setContentText(title)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "Stop Proxy", stopPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "notjustfin_smb_proxy"
        private const val NOTIFICATION_ID = 4207
        private const val ACTION_STOP_PROXY = "com.notjustfin.android.action.STOP_SMB_PROXY"
        private const val EXTRA_TITLE = "extra_title"

        fun startAndRegister(
            context: Context,
            share: SmbShareConfig,
            relativePath: String,
            displayTitle: String
        ): String {
            val appCtx = context.applicationContext
            val url = SmbLoopbackProxyEngine.registerTarget(
                share = share,
                relativePath = relativePath,
                isExternalSession = true,
                onIdleShutdown = { stopProxy(appCtx) }
            )
            val svcIntent = Intent(appCtx, SmbProxyForegroundService::class.java).apply {
                putExtra(EXTRA_TITLE, displayTitle)
            }
            runCatching {
                ContextCompat.startForegroundService(appCtx, svcIntent)
            }
            return url
        }

        /**
         * Registers an authenticated SMB file on the loopback HTTP/1.1 Range server for NotJustFin's
         * embedded libmpv player without showing an external-player notification.
         * Uses a clean ASCII filename segment (`stream.<ext>`) to avoid URL/special-character
         * parsing quirks in native FFmpeg/libmpv HTTP clients.
         */
        fun registerInAppStream(
            share: SmbShareConfig,
            relativePath: String
        ): String {
            return SmbLoopbackProxyEngine.registerTarget(
                share = share,
                relativePath = relativePath,
                useCleanAsciiSegment = true,
                isExternalSession = false,
                onIdleShutdown = { SmbLoopbackProxyEngine.stopServer() }
            )
        }

        /**
         * Unregisters and stops an in-app SMB loopback proxy stream when PlayerScreen exits or
         * switches media, without interrupting an active external-player foreground session or
         * a newer stream registered with a different token.
         */
        fun unregisterInAppStream(registeredUrl: String? = null) {
            SmbLoopbackProxyEngine.unregisterInAppTarget(registeredUrl)
        }

        fun lastProxyError(): String? = SmbLoopbackProxyEngine.lastErrorSummary()

        fun stopProxy(context: Context) {
            SmbLoopbackProxyEngine.stopServer()
            val stopIntent = Intent(context.applicationContext, SmbProxyForegroundService::class.java).apply {
                action = ACTION_STOP_PROXY
            }
            runCatching { context.applicationContext.stopService(stopIntent) }
        }
    }
}

internal object SmbLoopbackProxyEngine {

    private data class ActiveTarget(
        val tokenBytes: ByteArray,
        val share: SmbShareConfig,
        val relativePath: String,
        val fileName: String,
        val mimeType: String,
        val isExternalSession: Boolean
    )

    private const val IDLE_TIMEOUT_MS = 15L * 60L * 1000L
    private const val CHUNK_SIZE = 256 * 1024

    private val lock = Any()
    private val random = SecureRandom()
    private val activeTargetRef = AtomicReference<ActiveTarget?>(null)
    private val lastErrorRef = AtomicReference<String?>(null)
    private val lastActivityMs = AtomicLong(System.currentTimeMillis())
    private val activeRequests = AtomicInteger(0)

    @Volatile
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var acceptExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "NotJustFin-SmbProxy-Accept").apply { isDaemon = true }
    }
    @Volatile
    private var workerExecutor = Executors.newCachedThreadPool { r ->
        Thread(r, "NotJustFin-SmbProxy-Worker").apply { isDaemon = true }
    }
    @Volatile
    private var watchdog: ScheduledExecutorService? = null
    @Volatile
    private var idleShutdownCallback: (() -> Unit)? = null

    fun lastErrorSummary(): String? = lastErrorRef.get()

    internal fun buildCleanAsciiStreamSegment(fileName: String): String {
        val rawExt = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        val safeExt = rawExt.filter { it in 'a'..'z' || it in '0'..'9' }.take(8).ifBlank { "mkv" }
        return "stream.$safeExt"
    }

    fun registerTarget(
        share: SmbShareConfig,
        relativePath: String,
        useCleanAsciiSegment: Boolean = false,
        isExternalSession: Boolean = false,
        onIdleShutdown: () -> Unit
    ): String {
        val safePath = SmbClientManager.sanitizeRelativePath(relativePath)
        if (safePath.isBlank()) throw IOException("SMB media path is empty.")

        val tokenHex = generateTokenHex()
        val fileName = safePath.substringAfterLast('\\').ifBlank { "video.mkv" }
        val mime = guessVideoMimeType(fileName)

        val port = synchronized(lock) {
            idleShutdownCallback = onIdleShutdown
            lastErrorRef.set(null)
            activeTargetRef.set(
                ActiveTarget(
                    tokenBytes = tokenHex.toByteArray(Charsets.UTF_8),
                    share = share,
                    relativePath = safePath,
                    fileName = fileName,
                    mimeType = mime,
                    isExternalSession = isExternalSession
                )
            )
            lastActivityMs.set(System.currentTimeMillis())
            ensureServerRunningLocked()
        }

        val pathSegment = if (useCleanAsciiSegment) {
            buildCleanAsciiStreamSegment(fileName)
        } else {
            Uri.encode(fileName)
        }
        return "http://127.0.0.1:$port/$tokenHex/$pathSegment"
    }

    fun unregisterInAppTarget(registeredUrl: String? = null) {
        synchronized(lock) {
            val current = activeTargetRef.get() ?: return
            if (current.isExternalSession) return
            if (!registeredUrl.isNullOrBlank()) {
                val parsedPath = runCatching { Uri.parse(registeredUrl).encodedPath }.getOrNull().orEmpty()
                val tokenSegment = parsedPath.trimStart('/').substringBefore('/').takeIf { it.isNotBlank() }
                if (tokenSegment != null) {
                    val supplied = tokenSegment.toByteArray(Charsets.UTF_8)
                    if (!MessageDigest.isEqual(supplied, current.tokenBytes)) {
                        return
                    }
                }
            }
            stopServer()
        }
    }

    fun stopServer() {
        synchronized(lock) {
            activeTargetRef.set(null)
            runCatching { serverSocket?.close() }
            serverSocket = null
            runCatching { watchdog?.shutdownNow() }
            watchdog = null
        }
    }

    private fun ensureServerRunningLocked(): Int {
        val current = serverSocket
        if (current != null && !current.isClosed) {
            return current.localPort
        }
        val ipv4Loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
        val socket = ServerSocket(0, 16, ipv4Loopback)
        serverSocket = socket

        if (acceptExecutor.isShutdown) {
            acceptExecutor = Executors.newSingleThreadExecutor { r ->
                Thread(r, "NotJustFin-SmbProxy-Accept").apply { isDaemon = true }
            }
        }
        if (workerExecutor.isShutdown) {
            workerExecutor = Executors.newCachedThreadPool { r ->
                Thread(r, "NotJustFin-SmbProxy-Worker").apply { isDaemon = true }
            }
        }

        acceptExecutor.execute {
            while (!socket.isClosed) {
                try {
                    val client = socket.accept()
                    workerExecutor.execute { handleClient(client) }
                } catch (_: SocketException) {
                    break
                } catch (e: Exception) {
                    if (socket.isClosed) break
                    android.util.Log.w("NotJustFinSmbProxy", "Accept loop error: ${e.message}")
                }
            }
        }

        runCatching { watchdog?.shutdownNow() }
        val wd = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "NotJustFin-SmbProxy-Watchdog").apply { isDaemon = true }
        }
        watchdog = wd
        wd.scheduleAtFixedRate({
            val idleMs = System.currentTimeMillis() - lastActivityMs.get()
            if (activeRequests.get() <= 0 && idleMs >= IDLE_TIMEOUT_MS) {
                stopServer()
                runCatching { idleShutdownCallback?.invoke() }
            }
        }, 60L, 60L, TimeUnit.SECONDS)

        return socket.localPort
    }

    private fun handleClient(socket: Socket) {
        activeRequests.incrementAndGet()
        lastActivityMs.set(System.currentTimeMillis())
        try {
            socket.soTimeout = 45_000
            socket.tcpNoDelay = true
            val input = BufferedInputStream(socket.getInputStream())
            val output = BufferedOutputStream(socket.getOutputStream(), 64 * 1024)

            val requestLine = readHttpLine(input) ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) {
                writeStatusOnly(output, "400 Bad Request")
                return
            }
            val method = parts[0].uppercase(Locale.US)
            val rawPath = parts[1].substringBefore('?')

            val headers = HashMap<String, String>()
            while (true) {
                val line = readHttpLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val key = line.substring(0, colon).trim().lowercase(Locale.US)
                    val value = line.substring(colon + 1).trim()
                    headers[key] = value
                }
            }

            if (method != "GET" && method != "HEAD") {
                writeStatusOnly(output, "405 Method Not Allowed")
                return
            }

            val target = activeTargetRef.get()
            if (target == null) {
                writeStatusOnly(output, "404 Not Found")
                return
            }

            val segments = rawPath.trimStart('/').split('/')
            val suppliedToken = segments.firstOrNull().orEmpty().toByteArray(Charsets.UTF_8)
            if (segments.size < 2 || !MessageDigest.isEqual(suppliedToken, target.tokenBytes)) {
                writeStatusOnly(output, "403 Forbidden")
                return
            }

            val opened = try {
                openWithRetry(target.share, target.relativePath)
            } catch (err: Throwable) {
                val msg = "${err.javaClass.simpleName}: ${err.message ?: "SMB open failed"}".take(160)
                lastErrorRef.set("SMB proxy open failed ($msg)")
                writeStatusOnly(output, "503 Service Unavailable")
                return
            }

            try {
                val fileSize = opened.fileSize
                val rangeHeader = headers["range"]

                if (fileSize <= 0L) {
                    val headerStr = buildString {
                        append("HTTP/1.1 200 OK\r\n")
                        append("Content-Type: ${target.mimeType}\r\n")
                        append("Accept-Ranges: none\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    output.write(headerStr.toByteArray(Charsets.US_ASCII))
                    output.flush()
                    if (method == "GET") {
                        streamRange(target, opened, 0L, Long.MAX_VALUE, output)
                    }
                    return
                }

                val parsedRange = parseByteRange(rangeHeader, fileSize)
                if (rangeHeader != null && parsedRange == null) {
                    val headerStr = buildString {
                        append("HTTP/1.1 416 Range Not Satisfiable\r\n")
                        append("Content-Range: bytes */$fileSize\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    output.write(headerStr.toByteArray(Charsets.US_ASCII))
                    output.flush()
                    return
                }

                val start = parsedRange?.first ?: 0L
                val end = parsedRange?.second ?: (fileSize - 1L)
                val contentLength = (end - start + 1L).coerceAtLeast(0L)
                val isPartial = parsedRange != null

                val headerStr = buildString {
                    append(if (isPartial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
                    append("Content-Type: ${target.mimeType}\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Content-Length: $contentLength\r\n")
                    if (isPartial) {
                        append("Content-Range: bytes $start-$end/$fileSize\r\n")
                    }
                    append("Connection: close\r\n\r\n")
                }
                output.write(headerStr.toByteArray(Charsets.US_ASCII))
                output.flush()

                if (method == "GET" && contentLength > 0L) {
                    streamRange(target, opened, start, contentLength, output)
                }
            } finally {
                runCatching { opened.file.close() }
            }
        } catch (err: Throwable) {
            // Ignore expected client socket disconnects mid-seek; record unexpected non-socket failures
            if (err !is SocketException) {
                val msg = err.message.orEmpty()
                if (!msg.contains("Broken pipe", ignoreCase = true) &&
                    !msg.contains("Connection reset", ignoreCase = true) &&
                    !msg.contains("Socket closed", ignoreCase = true)
                ) {
                    lastErrorRef.set("SMB proxy stream error (${err.javaClass.simpleName}: $msg)".take(160))
                }
            }
        } finally {
            lastActivityMs.set(System.currentTimeMillis())
            activeRequests.decrementAndGet()
            runCatching { socket.close() }
        }
    }

    private fun openWithRetry(
        share: com.notjustfin.android.data.SmbShareConfig,
        relativePath: String
    ): SmbClientManager.OpenedPooledSmbFile {
        var lastErr: Throwable? = null
        for (attempt in 0..1) {
            try {
                if (attempt > 0) {
                    SmbClientManager.invalidatePooledShare(share)
                    runCatching { Thread.sleep(150L) }
                }
                return SmbClientManager.openPooledFile(share, relativePath)
            } catch (err: Throwable) {
                lastErr = err
            }
        }
        throw lastErr ?: IOException("Unable to open SMB stream.")
    }

    private fun streamRange(
        target: ActiveTarget,
        initialOpened: SmbClientManager.OpenedPooledSmbFile,
        startOffset: Long,
        totalBytes: Long,
        output: BufferedOutputStream
    ) {
        var currentFile = initialOpened.file
        val chunkSize = initialOpened.maxReadSize.coerceIn(64 * 1024, CHUNK_SIZE)
        val buffer = ByteArray(chunkSize)
        var offset = startOffset
        var remaining = totalBytes
        try {
            while (remaining > 0L) {
                val toRead = min(remaining, buffer.size.toLong()).toInt()
                var read = -1
                var readErr: Throwable? = null
                for (attempt in 0..2) {
                    try {
                        read = currentFile.read(buffer, offset, 0, toRead)
                        readErr = null
                        break
                    } catch (err: Throwable) {
                        readErr = err
                        if (attempt < 2) {
                            runCatching { currentFile.close() }
                            runCatching { Thread.sleep(180L * (attempt + 1)) }
                            val reopened = openWithRetry(target.share, target.relativePath)
                            currentFile = reopened.file
                        }
                    }
                }
                if (readErr != null) {
                    lastErrorRef.set("SMB proxy read error at $offset (${readErr.javaClass.simpleName}: ${readErr.message})".take(160))
                    throw readErr
                }
                if (read <= 0) break
                output.write(buffer, 0, read)
                lastErrorRef.set(null)
                offset += read
                if (remaining != Long.MAX_VALUE) {
                    remaining -= read
                }
                lastActivityMs.set(System.currentTimeMillis())
            }
            output.flush()
        } finally {
            if (currentFile !== initialOpened.file) {
                runCatching { currentFile.close() }
            }
        }
    }

    private fun parseByteRange(rangeHeader: String?, fileSize: Long): Pair<Long, Long>? {
        if (rangeHeader.isNullOrBlank()) return null
        val trimmed = rangeHeader.trim()
        if (!trimmed.startsWith("bytes=", ignoreCase = true)) return null
        val spec = trimmed.substring(6).substringBefore(',').trim()
        val dash = spec.indexOf('-')
        if (dash < 0) return null

        val startPart = spec.substring(0, dash).trim()
        val endPart = spec.substring(dash + 1).trim()

        return if (startPart.isEmpty()) {
            val suffix = endPart.toLongOrNull() ?: return null
            if (suffix <= 0L) return null
            val start = (fileSize - suffix).coerceAtLeast(0L)
            start to (fileSize - 1L)
        } else {
            val start = startPart.toLongOrNull() ?: return null
            if (start < 0L || start >= fileSize) return null
            val end = if (endPart.isEmpty()) {
                fileSize - 1L
            } else {
                (endPart.toLongOrNull() ?: return null).coerceAtMost(fileSize - 1L)
            }
            if (end < start) return null
            start to end
        }
    }

    private fun readHttpLine(input: BufferedInputStream): String? {
        val sb = StringBuilder(128)
        while (true) {
            val b = input.read()
            if (b == -1) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) break
            if (b != '\r'.code) {
                sb.append(b.toChar())
                if (sb.length > 4096) return null
            }
        }
        return sb.toString()
    }

    private fun writeStatusOnly(output: BufferedOutputStream, status: String) {
        val response = "HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        runCatching {
            output.write(response.toByteArray(Charsets.US_ASCII))
            output.flush()
        }
    }

    private fun generateTokenHex(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        val hex = StringBuilder(32)
        for (b in bytes) {
            hex.append(String.format(Locale.US, "%02x", b))
        }
        return hex.toString()
    }

    private fun guessVideoMimeType(fileName: String): String {
        return when (fileName.substringAfterLast('.', "").lowercase(Locale.US)) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "avi" -> "video/x-msvideo"
            "mov" -> "video/quicktime"
            "ts", "m2ts" -> "video/mp2t"
            "wmv" -> "video/x-ms-wmv"
            "flv" -> "video/x-flv"
            "mpg", "mpeg" -> "video/mpeg"
            else -> "video/*"
        }
    }
}
