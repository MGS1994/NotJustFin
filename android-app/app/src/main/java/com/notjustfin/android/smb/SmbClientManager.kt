package com.notjustfin.android.smb

import android.content.Context
import androidx.media3.common.MimeTypes
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.msfscc.fileinformation.FileStandardInformation
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2CreateOptions
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.security.bc.BCSecurityProvider
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import com.hierynomus.smbj.share.File as SmbFile
import com.notjustfin.android.data.SmbShareConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.EnumSet
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class SmbRemoteEntry(
    val name: String,
    val relativePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long
) {
    val extension: String
        get() = name.substringAfterLast('.', "").lowercase()

    val isVideo: Boolean
        get() = !isDirectory && extension in VIDEO_EXTENSIONS

    val isSubtitle: Boolean
        get() = !isDirectory && extension in SUBTITLE_EXTENSIONS

    val isImage: Boolean
        get() = !isDirectory && extension in IMAGE_EXTENSIONS

    val isNfo: Boolean
        get() = !isDirectory && extension == "nfo"

    companion object {
        val VIDEO_EXTENSIONS = setOf(
            "mkv", "mp4", "m4v", "avi", "mov", "wmv", "ts", "m2ts", "webm", "flv", "mpg", "mpeg", "3gp"
        )
        val SUBTITLE_EXTENSIONS = setOf("srt", "ass", "ssa", "vtt")
        val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")
    }
}

data class CachedSmbSubtitle(
    val localFile: File,
    val label: String,
    val language: String,
    val mimeType: String
)

data class SmbBackupCandidate(
    val share: SmbShareConfig,
    val relativePath: String,
    val fileName: String,
    val sizeBytes: Long
)

object SmbClientManager {

    data class PooledSmbShare(
        val client: SMBClient,
        val connection: Connection,
        val session: Session,
        val diskShare: DiskShare,
        val maxReadSize: Int
    ) {
        fun isHealthy(): Boolean = runCatching {
            connection.isConnected && diskShare.isConnected
        }.getOrDefault(false)

        fun closeQuietly() {
            runCatching { diskShare.close() }
            runCatching { session.close() }
            runCatching { connection.close() }
            runCatching { client.close() }
        }
    }

    data class OpenedPooledSmbFile(
        val file: SmbFile,
        val fileSize: Long,
        val maxReadSize: Int
    )

    private val shareLocks = ConcurrentHashMap<String, Any>()
    private val sharePool = ConcurrentHashMap<String, PooledSmbShare>()

    private fun sharePoolKey(share: SmbShareConfig): String =
        "${share.host.trim().lowercase()}:${share.port}/${share.shareName.trim().lowercase()}|${share.username.trim()}|${share.domain.trim()}|${share.isGuest}"

    fun acquirePooledShare(share: SmbShareConfig): PooledSmbShare {
        val key = sharePoolKey(share)
        val lock = shareLocks.computeIfAbsent(key) { Any() }
        synchronized(lock) {
            val existing = sharePool[key]
            if (existing != null && existing.isHealthy()) {
                return existing
            }
            existing?.closeQuietly()
            sharePool.remove(key)

            val smbClient = createClient()
            try {
                val conn = smbClient.connect(share.host.trim(), share.port)
                val negotiatedMax = runCatching { conn.negotiatedProtocol.maxReadSize }
                    .getOrDefault(256 * 1024)
                    .coerceIn(64 * 1024, 256 * 1024)
                val sess = conn.authenticate(buildAuth(share))
                val ds = sess.connectShare(share.shareName.trim()) as? DiskShare
                    ?: throw IOException("SMB share '${share.shareName}' is not accessible as a disk share.")
                val pooled = PooledSmbShare(smbClient, conn, sess, ds, negotiatedMax)
                sharePool[key] = pooled
                return pooled
            } catch (e: Exception) {
                runCatching { smbClient.close() }
                throw e
            }
        }
    }

    fun invalidatePooledShare(share: SmbShareConfig) {
        val key = sharePoolKey(share)
        val lock = shareLocks.computeIfAbsent(key) { Any() }
        synchronized(lock) {
            sharePool.remove(key)?.closeQuietly()
        }
    }

    /**
     * Opens a dedicated per-request SMB file handle over a pooled authenticated share session.
     * Transparently reconnects once if a stale/timed-out NAS session fails.
     * Callers MUST close only the returned [OpenedPooledSmbFile.file] handle, never the shared DiskShare.
     */
    fun openPooledFile(share: SmbShareConfig, relativePath: String): OpenedPooledSmbFile {
        val safePath = sanitizeRelativePath(relativePath)
        if (safePath.isBlank()) {
            throw IOException("SMB file path is empty.")
        }
        var lastError: Exception? = null
        for (attempt in 0..1) {
            try {
                val pooled = acquirePooledShare(share)
                val file = pooled.diskShare.openFile(
                    safePath,
                    EnumSet.of(AccessMask.GENERIC_READ),
                    null,
                    EnumSet.of(
                        SMB2ShareAccess.FILE_SHARE_READ,
                        SMB2ShareAccess.FILE_SHARE_WRITE,
                        SMB2ShareAccess.FILE_SHARE_DELETE
                    ),
                    SMB2CreateDisposition.FILE_OPEN,
                    null
                )
                val stdLen = runCatching {
                    file.getFileInformation(FileStandardInformation::class.java).endOfFile
                }.getOrDefault(0L)
                val resolvedLen = if (stdLen > 0L) {
                    stdLen
                } else {
                    runCatching { file.fileInformation.standardInformation.endOfFile }.getOrDefault(0L)
                }
                return OpenedPooledSmbFile(
                    file = file,
                    fileSize = if (resolvedLen > 0L) resolvedLen else -1L,
                    maxReadSize = pooled.maxReadSize
                )
            } catch (e: Exception) {
                lastError = e
                invalidatePooledShare(share)
            }
        }
        throw IOException("Unable to open pooled SMB file '$safePath': ${lastError?.message}", lastError)
    }

    fun createClient(): SMBClient {
        val config = SmbConfig.builder()
            .withSecurityProvider(BCSecurityProvider())
            .withMultiProtocolNegotiate(true)
            .withDfsEnabled(true)
            .withReadBufferSize(256 * 1024)
            .withTimeout(15, TimeUnit.SECONDS)
            .withSoTimeout(25, TimeUnit.SECONDS)
            .build()
        return SMBClient(config)
    }

    fun buildAuth(share: SmbShareConfig): AuthenticationContext {
        return when {
            share.isGuest -> AuthenticationContext.guest()
            share.username.isBlank() -> AuthenticationContext.anonymous()
            else -> AuthenticationContext(
                share.username.trim(),
                share.password.toCharArray(),
                share.domain.trim().ifBlank { null }
            )
        }
    }

    /**
     * Normalizes an SMB share-relative path and strips directory traversal attempts.
     */
    fun sanitizeRelativePath(raw: String): String {
        val cleaned = raw
            .replace('\\', '/')
            .split('/')
            .filter { it.isNotBlank() && it != "." && it != ".." }
            .joinToString("\\")
        return cleaned
    }

    /**
     * Returns clean individual path segments suitable for constructing hierarchical smb:// URIs
     * so Media3 extractors always inspect the real filename and container extension.
     */
    fun buildPathSegments(relativePath: String): List<String> {
        return sanitizeRelativePath(relativePath)
            .split('\\')
            .filter { it.isNotBlank() }
    }

    /**
     * Normalizes UTF-16LE/BE or BOM-prefixed subtitle payloads into clean UTF-8 bytes
     * so Media3 subtitle parsers never choke on encoding BOMs or wide characters.
     */
    fun normalizeSubtitleBytes(bytes: ByteArray): ByteArray {
        if (bytes.isEmpty()) return bytes
        val text = when {
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
                String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
                String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
                String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            else -> String(bytes, Charsets.UTF_8)
        }
        return text.toByteArray(Charsets.UTF_8)
    }

    /**
     * Rejects empty, truncated, or binary-corrupt sidecar files before handing them to Media3.
     */
    fun isLikelyValidSubtitleText(bytes: ByteArray, extension: String): Boolean {
        if (bytes.size < 8) return false
        val normalized = normalizeSubtitleBytes(bytes)
        val previewLen = normalized.size.coerceAtMost(4096)
        var nulCount = 0
        for (i in 0 until previewLen) {
            if (normalized[i].toInt() == 0) nulCount++
        }
        if (nulCount > previewLen / 20) return false
        val text = String(normalized, Charsets.UTF_8)
        return when (extension.lowercase()) {
            "srt", "vtt" -> text.contains("-->")
            "ass", "ssa" -> text.contains("Dialogue:", ignoreCase = true) ||
                text.contains("[Events]", ignoreCase = true) ||
                text.contains("[Script Info]", ignoreCase = true)
            else -> text.isNotBlank()
        }
    }

    fun parentPath(relativePath: String): String {
        val normalized = sanitizeRelativePath(relativePath)
        val idx = normalized.lastIndexOf('\\')
        return if (idx > 0) normalized.substring(0, idx) else ""
    }

    fun joinPath(parent: String, child: String): String {
        val p = sanitizeRelativePath(parent)
        val c = sanitizeRelativePath(child)
        return when {
            p.isBlank() -> c
            c.isBlank() -> p
            else -> "$p\\$c"
        }
    }

    suspend fun testConnection(share: SmbShareConfig): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val client = createClient()
            try {
                val connection = client.connect(share.host.trim(), share.port)
                connection.use { conn ->
                    val session = conn.authenticate(buildAuth(share))
                    session.use { sess ->
                        val diskShare = sess.connectShare(share.shareName.trim()) as? DiskShare
                            ?: error("Share '${share.shareName}' is not a disk share.")
                        diskShare.use { ds ->
                            ds.list("")
                        }
                    }
                }
            } finally {
                runCatching { client.close() }
            }
            Unit
        }
    }

    suspend fun listDirectory(
        share: SmbShareConfig,
        relativePath: String = ""
    ): List<SmbRemoteEntry> = withContext(Dispatchers.IO) {
        val safePath = sanitizeRelativePath(relativePath)
        val client = createClient()
        try {
            val connection = client.connect(share.host.trim(), share.port)
            connection.use { conn ->
                val session = conn.authenticate(buildAuth(share))
                session.use { sess ->
                    val diskShare = sess.connectShare(share.shareName.trim()) as? DiskShare
                        ?: return@withContext emptyList()
                    diskShare.use { ds ->
                        listDirectoryOnShare(ds, safePath)
                    }
                }
            }
        } finally {
            runCatching { client.close() }
        }
    }

    fun listDirectoryOnShare(diskShare: DiskShare, safePath: String): List<SmbRemoteEntry> {
        val rawItems = runCatching { diskShare.list(safePath) }.getOrDefault(emptyList())
        return rawItems
            .filter { info ->
                val n = info.fileName
                n != "." && n != ".." && !n.startsWith("._") && !n.equals("@eaDir", ignoreCase = true)
            }
            .map { info ->
                val attrs = info.fileAttributes
                val isDir = (attrs and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value) != 0L
                val entryPath = joinPath(safePath, info.fileName)
                SmbRemoteEntry(
                    name = info.fileName,
                    relativePath = entryPath,
                    isDirectory = isDir,
                    sizeBytes = info.endOfFile
                )
            }
            .sortedWith(
                compareByDescending<SmbRemoteEntry> { it.isDirectory }
                    .thenBy { it.name.lowercase() }
            )
    }

    fun readSmallFileOnShare(
        diskShare: DiskShare,
        relativePath: String,
        maxBytes: Int = 6 * 1024 * 1024
    ): ByteArray? {
        val safePath = sanitizeRelativePath(relativePath)
        if (safePath.isBlank()) return null
        return runCatching {
            val smbFile = diskShare.openFile(
                safePath,
                EnumSet.of(AccessMask.GENERIC_READ),
                null,
                EnumSet.of(
                    SMB2ShareAccess.FILE_SHARE_READ,
                    SMB2ShareAccess.FILE_SHARE_WRITE,
                    SMB2ShareAccess.FILE_SHARE_DELETE
                ),
                SMB2CreateDisposition.FILE_OPEN,
                EnumSet.of(SMB2CreateOptions.FILE_SEQUENTIAL_ONLY)
            )
            smbFile.use { file ->
                val size = file.getFileInformation(FileStandardInformation::class.java).endOfFile
                if (size <= 0L || size > maxBytes.toLong()) return@runCatching null
                val out = ByteArray(size.toInt())
                var offset = 0
                while (offset < out.size) {
                    val read = file.read(out, offset.toLong(), offset, out.size - offset)
                    if (read <= 0) break
                    offset += read
                }
                if (offset == out.size) out else out.copyOf(offset)
            }
        }.getOrNull()
    }

    /**
     * Scans the video's SMB directory (and optional Subs/Subtitles subfolder) for matching
     * .srt, .ass, .ssa, and .vtt subtitle files and caches them locally for instant Media3 loading.
     */
    suspend fun findAndCacheSiblingSubtitles(
        context: Context,
        share: SmbShareConfig,
        videoRelativePath: String
    ): List<CachedSmbSubtitle> = withContext(Dispatchers.IO) {
        val safeVideoPath = sanitizeRelativePath(videoRelativePath)
        val videoName = safeVideoPath.substringAfterLast('\\')
        val videoStem = videoName.substringBeforeLast('.').lowercase()
        val folder = parentPath(safeVideoPath)
        val cacheDir = File(context.cacheDir, "smb_subs").apply { mkdirs() }

        val results = mutableListOf<CachedSmbSubtitle>()
        val client = createClient()
        try {
            val connection = client.connect(share.host.trim(), share.port)
            connection.use { conn ->
                val session = conn.authenticate(buildAuth(share))
                session.use { sess ->
                    val diskShare = sess.connectShare(share.shareName.trim()) as? DiskShare
                        ?: return@withContext emptyList()
                    diskShare.use { ds ->
                        val siblings = listDirectoryOnShare(ds, folder)
                        val candidateSubs = mutableListOf<SmbRemoteEntry>()

                        siblings.filter { it.isSubtitle }.forEach { entry ->
                            val subLower = entry.name.lowercase()
                            if (subLower.startsWith(videoStem)) {
                                candidateSubs.add(entry)
                            }
                        }

                        // Also check Subs / Subtitles subfolder if present
                        siblings.filter {
                            it.isDirectory && (it.name.equals("Subs", true) || it.name.equals("Subtitles", true))
                        }.forEach { subDir ->
                            listDirectoryOnShare(ds, subDir.relativePath)
                                .filter { it.isSubtitle }
                                .forEach { subEntry ->
                                    val subLower = subEntry.name.lowercase()
                                    if (subLower.startsWith(videoStem) || candidateSubs.isEmpty()) {
                                        candidateSubs.add(subEntry)
                                    }
                                }
                        }

                        candidateSubs.take(8).forEach { sub ->
                            val rawBytes = readSmallFileOnShare(ds, sub.relativePath, maxBytes = 4 * 1024 * 1024)
                                ?: return@forEach
                            if (!isLikelyValidSubtitleText(rawBytes, sub.extension)) return@forEach
                            val cleanBytes = normalizeSubtitleBytes(rawBytes)
                            val safeLocalName = "${share.id.take(8)}_${sub.relativePath.hashCode()}.${sub.extension}"
                            val localFile = File(cacheDir, safeLocalName)
                            localFile.writeBytes(cleanBytes)

                            val mime = when (sub.extension) {
                                "srt" -> MimeTypes.APPLICATION_SUBRIP
                                "ass", "ssa" -> MimeTypes.TEXT_SSA
                                "vtt" -> MimeTypes.TEXT_VTT
                                else -> MimeTypes.APPLICATION_SUBRIP
                            }
                            val suffix = sub.name.substringBeforeLast('.')
                                .removePrefix(videoName.substringBeforeLast('.'))
                                .trim('.', '_', '-', ' ')
                            val lang = suffix.takeIf { it.length in 2..3 }?.lowercase() ?: "und"
                            val label = if (suffix.isNotBlank()) {
                                "${suffix.uppercase()} (${sub.extension.uppercase()})"
                            } else {
                                "External ${sub.extension.uppercase()}"
                            }

                            results.add(
                                CachedSmbSubtitle(
                                    localFile = localFile,
                                    label = label,
                                    language = lang,
                                    mimeType = mime
                                )
                            )
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Non-fatal: continue playback without external SMB subtitles
        } finally {
            runCatching { client.close() }
        }
        results
    }

    /**
     * Scans connected SMB share roots for `notjustfin-backup.json` (case-insensitive)
     * so TV users can restore backups with one remote click.
     */
    suspend fun scanSharesForBackups(
        shares: List<SmbShareConfig>,
        targetFileName: String = "notjustfin-backup.json"
    ): List<SmbBackupCandidate> = withContext(Dispatchers.IO) {
        val candidates = mutableListOf<SmbBackupCandidate>()
        for (share in shares) {
            runCatching {
                val client = createClient()
                try {
                    val connection = client.connect(share.host.trim(), share.port)
                    connection.use { conn ->
                        val session = conn.authenticate(buildAuth(share))
                        session.use { sess ->
                            val diskShare = sess.connectShare(share.shareName.trim()) as? DiskShare
                                ?: return@runCatching
                            diskShare.use { ds ->
                                listDirectoryOnShare(ds, "")
                                    .filter { !it.isDirectory && it.name.equals(targetFileName, ignoreCase = true) }
                                    .forEach { entry ->
                                        candidates.add(
                                            SmbBackupCandidate(
                                                share = share,
                                                relativePath = entry.relativePath,
                                                fileName = entry.name,
                                                sizeBytes = entry.sizeBytes
                                            )
                                        )
                                    }
                            }
                        }
                    }
                } finally {
                    runCatching { client.close() }
                }
            }
        }
        candidates
    }

    /**
     * Safely reads a small UTF-8/BOM text file (such as `notjustfin-backup.json`) from an SMB share.
     */
    suspend fun readTextFile(
        share: SmbShareConfig,
        relativePath: String,
        maxBytes: Int = 8 * 1024 * 1024
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safePath = sanitizeRelativePath(relativePath)
            require(safePath.isNotBlank()) { "Backup file path is empty." }
            val client = createClient()
            try {
                val connection = client.connect(share.host.trim(), share.port)
                connection.use { conn ->
                    val session = conn.authenticate(buildAuth(share))
                    session.use { sess ->
                        val diskShare = sess.connectShare(share.shareName.trim()) as? DiskShare
                            ?: error("SMB share '${share.shareName}' is not accessible.")
                        diskShare.use { ds ->
                            val rawBytes = readSmallFileOnShare(ds, safePath, maxBytes = maxBytes)
                                ?: error("Could not read '$safePath' (file missing, empty, or exceeds ${maxBytes / (1024 * 1024)} MB).")
                            String(normalizeSubtitleBytes(rawBytes), Charsets.UTF_8)
                        }
                    }
                }
            } finally {
                runCatching { client.close() }
            }
        }
    }

    /**
     * Safely writes a bounded UTF-8 text file (such as `notjustfin-backup.json` or
     * `notjustfin-watch-sync.json`) to an SMB share using path traversal sanitization.
     */
    suspend fun writeTextFile(
        share: SmbShareConfig,
        relativePath: String,
        content: String,
        maxBytes: Int = 8 * 1024 * 1024
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val safePath = sanitizeRelativePath(relativePath)
            require(safePath.isNotBlank()) { "Target SMB file path is empty." }
            val bytes = content.toByteArray(Charsets.UTF_8)
            require(bytes.size <= maxBytes) { "File exceeds ${maxBytes / (1024 * 1024)} MB limit." }
            val client = createClient()
            try {
                val connection = client.connect(share.host.trim(), share.port)
                connection.use { conn ->
                    val session = conn.authenticate(buildAuth(share))
                    session.use { sess ->
                        val diskShare = sess.connectShare(share.shareName.trim()) as? DiskShare
                            ?: error("SMB share '${share.shareName}' is not accessible.")
                        diskShare.use { ds ->
                            val smbFile: SmbFile = ds.openFile(
                                safePath,
                                EnumSet.of(AccessMask.GENERIC_WRITE),
                                EnumSet.of(FileAttributes.FILE_ATTRIBUTE_NORMAL),
                                EnumSet.of(SMB2ShareAccess.FILE_SHARE_READ),
                                SMB2CreateDisposition.FILE_OVERWRITE_IF,
                                EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE)
                            )
                            smbFile.use { remoteFile ->
                                var offset = 0
                                val chunkSize = 64 * 1024
                                while (offset < bytes.size) {
                                    val len = minOf(chunkSize, bytes.size - offset)
                                    val written = remoteFile.write(bytes, offset.toLong(), offset, len)
                                    if (written <= 0L) {
                                        throw IOException("Failed to write SMB file '$safePath'.")
                                    }
                                    offset += written.toInt()
                                }
                            }
                        }
                    }
                }
            } finally {
                runCatching { client.close() }
            }
        }
    }

    /**
     * Reads a bounded UTF-8/BOM text file from an SMB share, returning `null` ONLY when the
     * target file genuinely does not exist on the share. Real connection, permission, or read
     * failures are surfaced via [Result.failure] so callers like watch-progress sync never
     * mistake an unreadable remote file for an empty history.
     */
    suspend fun readTextFileOrNull(
        share: SmbShareConfig,
        relativePath: String,
        maxBytes: Int = 8 * 1024 * 1024
    ): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val safePath = sanitizeRelativePath(relativePath)
            require(safePath.isNotBlank()) { "Target SMB file path is empty." }
            val client = createClient()
            try {
                val connection = client.connect(share.host.trim(), share.port)
                connection.use { conn ->
                    val session = conn.authenticate(buildAuth(share))
                    session.use { sess ->
                        val diskShare = sess.connectShare(share.shareName.trim()) as? DiskShare
                            ?: error("SMB share '${share.shareName}' is not accessible.")
                        diskShare.use { ds ->
                            if (!ds.fileExists(safePath)) return@runCatching null
                            val smbFile = ds.openFile(
                                safePath,
                                EnumSet.of(AccessMask.GENERIC_READ),
                                null,
                                EnumSet.of(
                                    SMB2ShareAccess.FILE_SHARE_READ,
                                    SMB2ShareAccess.FILE_SHARE_WRITE,
                                    SMB2ShareAccess.FILE_SHARE_DELETE
                                ),
                                SMB2CreateDisposition.FILE_OPEN,
                                EnumSet.of(SMB2CreateOptions.FILE_SEQUENTIAL_ONLY)
                            )
                            val rawBytes = smbFile.use { file ->
                                val size = file.getFileInformation(FileStandardInformation::class.java).endOfFile
                                if (size <= 0L) {
                                    error("Remote file '$safePath' is empty.")
                                }
                                if (size > maxBytes.toLong()) {
                                    error("Remote file '$safePath' exceeds ${maxBytes / (1024 * 1024)} MB limit.")
                                }
                                val out = ByteArray(size.toInt())
                                var offset = 0
                                while (offset < out.size) {
                                    val read = file.read(out, offset.toLong(), offset, out.size - offset)
                                    if (read <= 0) break
                                    offset += read
                                }
                                if (offset != out.size) {
                                    throw IOException("Incomplete read of '$safePath' ($offset/${out.size} bytes).")
                                }
                                out
                            }
                            String(normalizeSubtitleBytes(rawBytes), Charsets.UTF_8)
                        }
                    }
                }
            } finally {
                runCatching { client.close() }
            }
        }
    }

    /**
     * Atomically writes a bounded UTF-8 text file to an SMB share by writing to `<path>.tmp`
     * first and then renaming over `<path>`, preventing half-written/corrupt sync files.
     */
    suspend fun writeTextFileAtomic(
        share: SmbShareConfig,
        relativePath: String,
        content: String,
        maxBytes: Int = 8 * 1024 * 1024
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val safePath = sanitizeRelativePath(relativePath)
            require(safePath.isNotBlank()) { "Target SMB file path is empty." }
            val tempPath = "$safePath.tmp"
            val bytes = content.toByteArray(Charsets.UTF_8)
            require(bytes.size <= maxBytes) { "File exceeds ${maxBytes / (1024 * 1024)} MB limit." }
            val client = createClient()
            try {
                val connection = client.connect(share.host.trim(), share.port)
                connection.use { conn ->
                    val session = conn.authenticate(buildAuth(share))
                    session.use { sess ->
                        val diskShare = sess.connectShare(share.shareName.trim()) as? DiskShare
                            ?: error("SMB share '${share.shareName}' is not accessible.")
                        diskShare.use { ds ->
                            try {
                                val smbFile: SmbFile = ds.openFile(
                                    tempPath,
                                    EnumSet.of(AccessMask.GENERIC_WRITE, AccessMask.DELETE),
                                    EnumSet.of(FileAttributes.FILE_ATTRIBUTE_NORMAL),
                                    EnumSet.of(SMB2ShareAccess.FILE_SHARE_READ),
                                    SMB2CreateDisposition.FILE_OVERWRITE_IF,
                                    EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE)
                                )
                                smbFile.use { remoteFile ->
                                    var offset = 0
                                    val chunkSize = 64 * 1024
                                    while (offset < bytes.size) {
                                        val len = minOf(chunkSize, bytes.size - offset)
                                        val written = remoteFile.write(bytes, offset.toLong(), offset, len)
                                        if (written <= 0L) {
                                            throw IOException("Failed to write temporary SMB file '$tempPath'.")
                                        }
                                        offset += written.toInt()
                                    }
                                    remoteFile.flush()
                                    remoteFile.rename(safePath, true)
                                }
                            } catch (t: Throwable) {
                                runCatching {
                                    if (ds.fileExists(tempPath)) ds.rm(tempPath)
                                }
                                throw t
                            }
                        }
                    }
                }
            } finally {
                runCatching { client.close() }
            }
        }
    }

    /**
     * Copies `.ttf`, `.otf`, and `.ttc` anime/subtitle font files from a connected SMB folder
     * into app-private `filesDir/mpv_fonts` (bounded to 25 MB per font, filename sanitized).
     */
    suspend fun cacheFontsFromSmbFolder(
        context: Context,
        share: SmbShareConfig,
        relativePath: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val safeFolder = sanitizeRelativePath(relativePath)
            val allowedExt = setOf("ttf", "otf", "ttc")
            val maxFontBytes = 25 * 1024 * 1024
            val outDir = File(context.applicationContext.filesDir, "mpv_fonts").apply { mkdirs() }
            var copied = 0
            val client = createClient()
            try {
                val connection = client.connect(share.host.trim(), share.port)
                connection.use { conn ->
                    val session = conn.authenticate(buildAuth(share))
                    session.use { sess ->
                        val diskShare = sess.connectShare(share.shareName.trim()) as? DiskShare
                            ?: error("SMB share '${share.shareName}' is not accessible.")
                        diskShare.use { ds ->
                            val entries = listDirectoryOnShare(ds, safeFolder)
                                .filter { !it.isDirectory && it.extension in allowedExt && it.sizeBytes in 1L..maxFontBytes.toLong() }
                                .take(40)
                            for (entry in entries) {
                                val bytes = readSmallFileOnShare(ds, entry.relativePath, maxBytes = maxFontBytes)
                                    ?: continue
                                val safeName = entry.name
                                    .substringAfterLast('/')
                                    .substringAfterLast('\\')
                                    .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                                    .take(80)
                                if (safeName.isBlank()) continue
                                val target = File(outDir, safeName)
                                if (target.canonicalPath.startsWith(outDir.canonicalPath + File.separator)) {
                                    target.writeBytes(bytes)
                                    copied++
                                }
                            }
                        }
                    }
                }
            } finally {
                runCatching { client.close() }
            }
            copied
        }
    }
}
