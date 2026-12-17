package com.notjustfin.android.cast

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.notjustfin.android.data.SmbShareConfig
import com.notjustfin.android.notifications.NotJustFinNotificationHelper
import com.notjustfin.android.smb.SmbClientManager
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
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
 * Foreground-service-hosted local Wi-Fi HTTP/1.1 Range + CORS media relay server so Chromecast
 * devices on the same LAN can stream authenticated SMB2/SMB3 shares and phone-stored Offline
 * downloads (with on-the-fly `.srt` → `WEBVTT` subtitle serving).
 */
class CastLanMediaService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        NotJustFinNotificationHelper.ensureChannels(this)
        if (intent?.action == ACTION_STOP_RELAY) {
            CastLanMediaServer.stopServer()
            NotJustFinCastManager.disconnect(stopCasting = true)
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val title = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() } ?: "Local Media Stream"
        val device = intent?.getStringExtra(EXTRA_DEVICE)?.takeIf { it.isNotBlank() } ?: "Chromecast"
        val notification = buildNotification(title, device)

        runCatching {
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
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        CastLanMediaServer.stopServer()
        super.onDestroy()
    }

    private fun buildNotification(title: String, deviceName: String): Notification {
        val openIntent = NotJustFinNotificationHelper.buildOpenAppPendingIntent(
            context = this,
            requestCode = 4701,
            openCastRemote = true
        )
        val stopIntent = Intent(this, CastLanMediaService::class.java).apply {
            action = ACTION_STOP_RELAY
        }
        val stopPending = PendingIntent.getService(
            this,
            4702,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, NotJustFinNotificationHelper.CHANNEL_CAST_RELAY)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle("Casting to $deviceName")
            .setContentText(title)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop Casting", stopPending)
            .build()
    }

    companion object {
        private const val NOTIFICATION_ID = 4700
        private const val ACTION_STOP_RELAY = "com.notjustfin.android.action.STOP_CAST_LAN_RELAY"
        private const val EXTRA_TITLE = "extra_cast_title"
        private const val EXTRA_DEVICE = "extra_cast_device"

        data class RegisteredCastEndpoint(
            val mediaUrl: String,
            val mimeType: String,
            val subtitleVttUrl: String?
        )

        fun registerLocalFile(
            context: Context,
            videoFile: File,
            subtitleFile: File?,
            displayTitle: String,
            deviceName: String
        ): RegisteredCastEndpoint {
            val appCtx = context.applicationContext
            val lanIp = resolveLocalWifiIpv4(appCtx)
                ?: throw IOException("Connect your phone to the same Wi-Fi network as your Chromecast to cast local videos.")
            val result = CastLanMediaServer.registerLocalFile(
                lanIp = lanIp,
                videoFile = videoFile,
                subtitleFile = subtitleFile,
                onIdleShutdown = { stop(appCtx) }
            )
            startForegroundRelay(appCtx, displayTitle, deviceName)
            return result
        }

        fun registerSmbFile(
            context: Context,
            share: SmbShareConfig,
            relativePath: String,
            subtitleFile: File?,
            displayTitle: String,
            deviceName: String
        ): RegisteredCastEndpoint {
            val appCtx = context.applicationContext
            val lanIp = resolveLocalWifiIpv4(appCtx)
                ?: throw IOException("Connect your phone to the same Wi-Fi network as your Chromecast to cast SMB videos.")
            val result = CastLanMediaServer.registerSmbFile(
                lanIp = lanIp,
                share = share,
                relativePath = relativePath,
                subtitleFile = subtitleFile,
                onIdleShutdown = { stop(appCtx) }
            )
            startForegroundRelay(appCtx, displayTitle, deviceName)
            return result
        }

        private fun startForegroundRelay(context: Context, title: String, deviceName: String) {
            val intent = Intent(context, CastLanMediaService::class.java).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_DEVICE, deviceName)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            CastLanMediaServer.stopServer()
            val intent = Intent(context.applicationContext, CastLanMediaService::class.java)
            runCatching { context.applicationContext.stopService(intent) }
        }

        fun resolveLocalWifiIpv4(context: Context): String? {
            runCatching {
                val cm = context.getSystemService(ConnectivityManager::class.java)
                if (cm != null) {
                    val active = cm.activeNetwork
                    val caps = active?.let { cm.getNetworkCapabilities(it) }
                    if (caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
                    ) {
                        val lp = cm.getLinkProperties(active)
                        val addr = lp?.linkAddresses
                            ?.mapNotNull { it.address as? Inet4Address }
                            ?.firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                        if (addr != null) return addr.hostAddress
                    }
                }
            }

            // Fallback: scan local wlan/eth interfaces
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                val preferred = interfaces.sortedBy { iface ->
                    val name = iface.name.lowercase(Locale.US)
                    when {
                        name.startsWith("wlan") || name.startsWith("wifi") -> 0
                        name.startsWith("eth") -> 1
                        else -> 2
                    }
                }
                for (iface in preferred) {
                    if (!iface.isUp || iface.isLoopback) continue
                    val name = iface.name.lowercase(Locale.US)
                    if (name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("tun") || name.startsWith("pdp")) {
                        continue
                    }
                    val addr = iface.inetAddresses.toList()
                        .filterIsInstance<Inet4Address>()
                        .firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress && it.isSiteLocalAddress }
                    if (addr != null) return@runCatching addr.hostAddress
                }
                null
            }.getOrNull()
        }
    }
}

internal object CastLanMediaServer {

    private sealed interface MediaBacking {
        data class Local(val file: File) : MediaBacking
        data class Smb(val share: SmbShareConfig, val relativePath: String) : MediaBacking
    }

    private data class CastTarget(
        val tokenBytes: ByteArray,
        val backing: MediaBacking,
        val mimeType: String,
        val subtitleVttBytes: ByteArray?
    )

    private const val IDLE_TIMEOUT_MS = 20L * 60L * 1000L
    private const val CHUNK_SIZE = 256 * 1024

    private val lock = Any()
    private val random = SecureRandom()
    private val activeTargetRef = AtomicReference<CastTarget?>(null)
    private val lastActivityMs = AtomicLong(System.currentTimeMillis())
    private val activeRequests = AtomicInteger(0)

    @Volatile
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var boundIp: String? = null
    @Volatile
    private var acceptExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "NotJustFin-CastLan-Accept").apply { isDaemon = true }
    }
    @Volatile
    private var workerExecutor = Executors.newCachedThreadPool { r ->
        Thread(r, "NotJustFin-CastLan-Worker").apply { isDaemon = true }
    }
    @Volatile
    private var watchdog: ScheduledExecutorService? = null
    @Volatile
    private var idleShutdownCallback: (() -> Unit)? = null

    fun registerLocalFile(
        lanIp: String,
        videoFile: File,
        subtitleFile: File?,
        onIdleShutdown: () -> Unit
    ): CastLanMediaService.Companion.RegisteredCastEndpoint {
        if (!videoFile.exists() || !videoFile.canRead()) {
            throw IOException("Downloaded video file is missing.")
        }
        return registerTarget(
            lanIp = lanIp,
            backing = MediaBacking.Local(videoFile),
            fileName = videoFile.name,
            subtitleFile = subtitleFile,
            onIdleShutdown = onIdleShutdown
        )
    }

    fun registerSmbFile(
        lanIp: String,
        share: SmbShareConfig,
        relativePath: String,
        subtitleFile: File?,
        onIdleShutdown: () -> Unit
    ): CastLanMediaService.Companion.RegisteredCastEndpoint {
        val safePath = SmbClientManager.sanitizeRelativePath(relativePath)
        if (safePath.isBlank()) throw IOException("SMB file path is empty.")
        val fileName = safePath.substringAfterLast('\\').ifBlank { "video.mkv" }
        return registerTarget(
            lanIp = lanIp,
            backing = MediaBacking.Smb(share, safePath),
            fileName = fileName,
            subtitleFile = subtitleFile,
            onIdleShutdown = onIdleShutdown
        )
    }

    private fun registerTarget(
        lanIp: String,
        backing: MediaBacking,
        fileName: String,
        subtitleFile: File?,
        onIdleShutdown: () -> Unit
    ): CastLanMediaService.Companion.RegisteredCastEndpoint {
        val tokenHex = generateTokenHex()
        val ext = fileName.substringAfterLast('.', "mp4")
            .lowercase(Locale.US)
            .filter { it in 'a'..'z' || it in '0'..'9' }
            .take(8)
            .ifBlank { "mp4" }
        val mime = guessCastMimeType(ext)
        val vttBytes = subtitleFile?.let { loadSubtitleAsWebVtt(it) }

        val port = synchronized(lock) {
            idleShutdownCallback = onIdleShutdown
            activeTargetRef.set(
                CastTarget(
                    tokenBytes = tokenHex.toByteArray(Charsets.UTF_8),
                    backing = backing,
                    mimeType = mime,
                    subtitleVttBytes = vttBytes
                )
            )
            lastActivityMs.set(System.currentTimeMillis())
            ensureServerRunningLocked(lanIp)
        }

        val mediaUrl = "http://$lanIp:$port/$tokenHex/media.$ext"
        val subUrl = if (vttBytes != null) "http://$lanIp:$port/$tokenHex/subtitle.vtt" else null
        return CastLanMediaService.Companion.RegisteredCastEndpoint(
            mediaUrl = mediaUrl,
            mimeType = mime,
            subtitleVttUrl = subUrl
        )
    }

    fun stopServer() {
        synchronized(lock) {
            activeTargetRef.set(null)
            runCatching { serverSocket?.close() }
            serverSocket = null
            boundIp = null
            runCatching { watchdog?.shutdownNow() }
            watchdog = null
        }
    }

    private fun ensureServerRunningLocked(lanIp: String): Int {
        val current = serverSocket
        if (current != null && !current.isClosed && boundIp == lanIp) {
            return current.localPort
        }
        runCatching { current?.close() }

        val bindAddress = InetAddress.getByName(lanIp)
        val socket = ServerSocket(0, 24, bindAddress)
        serverSocket = socket
        boundIp = lanIp

        if (acceptExecutor.isShutdown) {
            acceptExecutor = Executors.newSingleThreadExecutor { r ->
                Thread(r, "NotJustFin-CastLan-Accept").apply { isDaemon = true }
            }
        }
        if (workerExecutor.isShutdown) {
            workerExecutor = Executors.newCachedThreadPool { r ->
                Thread(r, "NotJustFin-CastLan-Worker").apply { isDaemon = true }
            }
        }

        acceptExecutor.execute {
            while (!socket.isClosed) {
                try {
                    val client = socket.accept()
                    workerExecutor.execute { handleClient(client) }
                } catch (_: SocketException) {
                    break
                } catch (_: Throwable) {
                    if (socket.isClosed) break
                }
            }
        }

        runCatching { watchdog?.shutdownNow() }
        val wd = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "NotJustFin-CastLan-Watchdog").apply { isDaemon = true }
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
                    headers[line.substring(0, colon).trim().lowercase(Locale.US)] =
                        line.substring(colon + 1).trim()
                }
            }

            if (method == "OPTIONS") {
                val response = buildString {
                    append("HTTP/1.1 204 No Content\r\n")
                    appendCorsHeaders(this)
                    append("Content-Length: 0\r\n")
                    append("Connection: close\r\n\r\n")
                }
                output.write(response.toByteArray(Charsets.US_ASCII))
                output.flush()
                return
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

            val resource = segments[1].lowercase(Locale.US)
            if (resource == "subtitle.vtt") {
                val vtt = target.subtitleVttBytes
                if (vtt == null) {
                    writeStatusOnly(output, "404 Not Found")
                    return
                }
                val header = buildString {
                    append("HTTP/1.1 200 OK\r\n")
                    appendCorsHeaders(this)
                    append("Content-Type: text/vtt; charset=utf-8\r\n")
                    append("Content-Length: ${vtt.size}\r\n")
                    append("Connection: close\r\n\r\n")
                }
                output.write(header.toByteArray(Charsets.US_ASCII))
                if (method == "GET") {
                    output.write(vtt)
                }
                output.flush()
                return
            }

            when (val backing = target.backing) {
                is MediaBacking.Local -> serveLocalFile(backing.file, target.mimeType, method, headers["range"], output)
                is MediaBacking.Smb -> serveSmbFile(backing, target.mimeType, method, headers["range"], output)
            }
        } catch (_: Throwable) {
            // Ignore abrupt Chromecast socket closes on seek/stop
        } finally {
            lastActivityMs.set(System.currentTimeMillis())
            activeRequests.decrementAndGet()
            runCatching { socket.close() }
        }
    }

    private fun serveLocalFile(
        file: File,
        mimeType: String,
        method: String,
        rangeHeader: String?,
        output: BufferedOutputStream
    ) {
        if (!file.exists()) {
            writeStatusOnly(output, "404 Not Found")
            return
        }
        val fileSize = file.length()
        val parsedRange = parseByteRange(rangeHeader, fileSize)
        if (rangeHeader != null && parsedRange == null) {
            val headerStr = buildString {
                append("HTTP/1.1 416 Range Not Satisfiable\r\n")
                appendCorsHeaders(this)
                append("Content-Range: bytes */$fileSize\r\n")
                append("Connection: close\r\n\r\n")
            }
            output.write(headerStr.toByteArray(Charsets.US_ASCII))
            output.flush()
            return
        }

        val start = parsedRange?.first ?: 0L
        val end = parsedRange?.second ?: (fileSize - 1L).coerceAtLeast(0L)
        val contentLength = if (fileSize <= 0L) 0L else (end - start + 1L).coerceAtLeast(0L)
        val isPartial = parsedRange != null

        val headerStr = buildString {
            append(if (isPartial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
            appendCorsHeaders(this)
            append("Content-Type: $mimeType\r\n")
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
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(start)
                val buffer = ByteArray(CHUNK_SIZE)
                var remaining = contentLength
                while (remaining > 0L) {
                    val toRead = min(remaining, buffer.size.toLong()).toInt()
                    val read = raf.read(buffer, 0, toRead)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    remaining -= read
                    lastActivityMs.set(System.currentTimeMillis())
                }
                output.flush()
            }
        }
    }

    private fun serveSmbFile(
        backing: MediaBacking.Smb,
        mimeType: String,
        method: String,
        rangeHeader: String?,
        output: BufferedOutputStream
    ) {
        val opened = try {
            openSmbWithRetry(backing.share, backing.relativePath)
        } catch (_: Throwable) {
            writeStatusOnly(output, "503 Service Unavailable")
            return
        }
        try {
            val fileSize = opened.fileSize
            val parsedRange = parseByteRange(rangeHeader, fileSize)
            if (rangeHeader != null && parsedRange == null) {
                val headerStr = buildString {
                    append("HTTP/1.1 416 Range Not Satisfiable\r\n")
                    appendCorsHeaders(this)
                    append("Content-Range: bytes */$fileSize\r\n")
                    append("Connection: close\r\n\r\n")
                }
                output.write(headerStr.toByteArray(Charsets.US_ASCII))
                output.flush()
                return
            }

            val start = parsedRange?.first ?: 0L
            val end = parsedRange?.second ?: (fileSize - 1L).coerceAtLeast(0L)
            val contentLength = if (fileSize <= 0L) 0L else (end - start + 1L).coerceAtLeast(0L)
            val isPartial = parsedRange != null

            val headerStr = buildString {
                append(if (isPartial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
                appendCorsHeaders(this)
                append("Content-Type: $mimeType\r\n")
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
                var currentFile = opened.file
                val chunkSize = opened.maxReadSize.coerceIn(64 * 1024, CHUNK_SIZE)
                val buffer = ByteArray(chunkSize)
                var offset = start
                var remaining = contentLength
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
                                    runCatching { Thread.sleep(150L * (attempt + 1)) }
                                    currentFile = openSmbWithRetry(backing.share, backing.relativePath).file
                                }
                            }
                        }
                        if (readErr != null) throw readErr
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        offset += read
                        remaining -= read
                        lastActivityMs.set(System.currentTimeMillis())
                    }
                    output.flush()
                } finally {
                    if (currentFile !== opened.file) {
                        runCatching { currentFile.close() }
                    }
                }
            }
        } finally {
            runCatching { opened.file.close() }
        }
    }

    private fun openSmbWithRetry(
        share: SmbShareConfig,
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
        throw lastErr ?: IOException("Unable to open SMB stream for Chromecast.")
    }

    private fun loadSubtitleAsWebVtt(file: File): ByteArray? {
        return runCatching {
            if (!file.exists() || !file.canRead() || file.length() > 4 * 1024 * 1024L) return null
            val raw = file.readText(Charsets.UTF_8).removePrefix("\uFEFF")
            if (file.extension.equals("vtt", ignoreCase = true) || raw.trimStart().startsWith("WEBVTT")) {
                raw.toByteArray(Charsets.UTF_8)
            } else if (file.extension.equals("srt", ignoreCase = true)) {
                val normalized = raw
                    .replace("\r\n", "\n")
                    .replace("\r", "\n")
                    .replace(Regex("(\\d{2}:\\d{2}:\\d{2}),(\\d{3})"), "$1.$2")
                "WEBVTT\n\n$normalized".toByteArray(Charsets.UTF_8)
            } else {
                null
            }
        }.getOrNull()
    }

    private fun appendCorsHeaders(sb: StringBuilder) {
        sb.append("Access-Control-Allow-Origin: *\r\n")
        sb.append("Access-Control-Allow-Methods: GET, HEAD, OPTIONS\r\n")
        sb.append("Access-Control-Allow-Headers: Range, Content-Type, Accept\r\n")
        sb.append("Access-Control-Expose-Headers: Content-Length, Content-Range, Accept-Ranges\r\n")
    }

    private fun parseByteRange(rangeHeader: String?, fileSize: Long): Pair<Long, Long>? {
        if (rangeHeader.isNullOrBlank() || fileSize <= 0L) return null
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
            (fileSize - suffix).coerceAtLeast(0L) to (fileSize - 1L)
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
        val response = buildString {
            append("HTTP/1.1 $status\r\n")
            appendCorsHeaders(this)
            append("Content-Length: 0\r\n")
            append("Connection: close\r\n\r\n")
        }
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

    private fun guessCastMimeType(ext: String): String {
        return when (ext.lowercase(Locale.US)) {
            "mp4", "m4v" -> "video/mp4"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "mov" -> "video/mp4"
            "ts", "m2ts" -> "video/mp2t"
            else -> "video/mp4"
        }
    }
}
