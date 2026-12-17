package com.notjustfin.android.smb

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.hierynomus.smbj.share.File as SmbFile
import com.notjustfin.android.data.SmbShareConfig
import java.io.IOException
import kotlin.math.min

/**
 * Resilient seekable Media3 DataSource streaming raw MKV/MP4/AVI/TS media over SMB2/SMB3
 * backed by SmbClientManager's pooled authenticated share sessions with negotiated chunk
 * read-ahead buffering and automatic transparent reconnect on transient Wi-Fi/NAS hiccups.
 */
@UnstableApi
class SmbDataSource(
    private val share: SmbShareConfig,
    private val relativePath: String
) : BaseDataSource(/* isNetwork = */ true) {

    private var uri: Uri? = null
    private var smbFile: SmbFile? = null

    // -1L indicates unknown length (stream until SMB EOF) so 0-length metadata quirks never abort playback
    private var fileSize: Long = C.LENGTH_UNSET.toLong()
    private var currentPosition: Long = 0L
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private var opened: Boolean = false

    // 256 KB read-ahead buffer: high throughput for 4K remuxes while respecting SMB2/SMB3 router/NAS packet limits
    private val readBuffer = ByteArray(256 * 1024)
    private var maxChunkBytes: Int = readBuffer.size
    private var bufferStartOffset: Long = -1L
    private var bufferValidLength: Int = 0

    private fun openHandle(forceReconnect: Boolean = false) {
        closeHandlesOnly()
        if (forceReconnect) {
            SmbClientManager.invalidatePooledShare(share)
        }
        val openedFile = SmbClientManager.openPooledFile(share, relativePath)
        smbFile = openedFile.file
        maxChunkBytes = openedFile.maxReadSize.coerceIn(64 * 1024, readBuffer.size)
        fileSize = if (openedFile.fileSize > 0L) openedFile.fileSize else C.LENGTH_UNSET.toLong()
    }

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)

        try {
            if (smbFile == null) {
                openHandle()
            }
            val knownSize = fileSize
            if (knownSize != C.LENGTH_UNSET.toLong() && dataSpec.position > knownSize) {
                throw IOException("Requested SMB seek offset ${dataSpec.position} exceeds file size $knownSize")
            }

            currentPosition = dataSpec.position.coerceAtLeast(0L)
            bytesRemaining = when {
                knownSize == C.LENGTH_UNSET.toLong() -> dataSpec.length
                dataSpec.length != C.LENGTH_UNSET.toLong() ->
                    min(dataSpec.length, (knownSize - currentPosition).coerceAtLeast(0L))
                else -> (knownSize - currentPosition).coerceAtLeast(0L)
            }

            bufferStartOffset = -1L
            bufferValidLength = 0
            opened = true
            transferStarted(dataSpec)
            return bytesRemaining
        } catch (e: Exception) {
            close()
            if (e is IOException) throw e
            throw IOException("Unable to open SMB media: ${e.message}", e)
        }
    }

    override fun read(target: ByteArray, offset: Int, length: Int): Int {
        if (length <= 0) return 0
        if (offset < 0 || offset + length > target.size) {
            throw IOException("Invalid SMB target read range (offset=$offset, length=$length, size=${target.size})")
        }
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val toRead = if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            min(length.toLong(), bytesRemaining).toInt()
        } else {
            length
        }
        if (toRead <= 0) return C.RESULT_END_OF_INPUT

        // Serve directly from read-ahead buffer if currentPosition lies inside cached window
        if (bufferStartOffset >= 0L &&
            currentPosition >= bufferStartOffset &&
            currentPosition < bufferStartOffset + bufferValidLength
        ) {
            val bufIdx = (currentPosition - bufferStartOffset).toInt()
            val avail = bufferValidLength - bufIdx
            val copyLen = min(toRead, avail)
            System.arraycopy(readBuffer, bufIdx, target, offset, copyLen)
            currentPosition += copyLen
            if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
                bytesRemaining -= copyLen
            }
            bytesTransferred(copyLen)
            return copyLen
        }

        // Refill read-ahead buffer at currentPosition with automatic reconnect on transient SMB errors
        val remainingInFile = if (fileSize != C.LENGTH_UNSET.toLong()) {
            (fileSize - currentPosition).coerceAtLeast(0L)
        } else {
            maxChunkBytes.toLong()
        }
        val chunkMax = min(maxChunkBytes.toLong(), remainingInFile).toInt()
        if (chunkMax <= 0) return C.RESULT_END_OF_INPUT

        var filled = -1
        var lastError: Exception? = null
        for (attempt in 0..2) {
            try {
                val file = smbFile ?: run {
                    openHandle()
                    smbFile!!
                }
                filled = file.read(readBuffer, currentPosition, 0, chunkMax)
                lastError = null
                break
            } catch (e: Exception) {
                lastError = e
                if (attempt < 2) {
                    runCatching { Thread.sleep(200L * (attempt + 1)) }
                    runCatching { openHandle(forceReconnect = true) }
                }
            }
        }

        if (lastError != null) {
            throw IOException("SMB read error at offset $currentPosition: ${lastError.message}", lastError)
        }
        if (filled <= 0) return C.RESULT_END_OF_INPUT

        val safeFilled = filled.coerceAtMost(readBuffer.size)
        bufferStartOffset = currentPosition
        bufferValidLength = safeFilled

        val copyLen = min(toRead, safeFilled)
        System.arraycopy(readBuffer, 0, target, offset, copyLen)
        currentPosition += copyLen
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining -= copyLen
        }
        bytesTransferred(copyLen)
        return copyLen
    }

    override fun getUri(): Uri? = uri

    private fun closeHandlesOnly() {
        runCatching { smbFile?.close() }
        smbFile = null
        bufferStartOffset = -1L
        bufferValidLength = 0
    }

    override fun close() {
        uri = null
        closeHandlesOnly()
        if (opened) {
            opened = false
            transferEnded()
        }
    }
}

@UnstableApi
class SmbDataSourceFactory(
    private val share: SmbShareConfig,
    private val relativePath: String
) : DataSource.Factory {
    override fun createDataSource(): DataSource = SmbDataSource(share, relativePath)
}
