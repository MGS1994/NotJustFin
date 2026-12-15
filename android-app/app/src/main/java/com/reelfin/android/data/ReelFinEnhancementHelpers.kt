package com.reelfin.android.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.OpenableColumns
import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import com.reelfin.android.smb.IndexedSmbFolder
import com.reelfin.android.smb.SmbMediaRecord
import java.io.File
import java.io.FileOutputStream

/**
 * Per-series remembered audio and subtitle language selection.
 * Values follow the same language keys as [PlaybackPreferences] (e.g. "eng", "jpn", "off").
 */
data class SeriesTrackPreference(
    val audioLanguage: String? = null,
    val subtitleLanguage: String? = null,
    val updatedMs: Long = System.currentTimeMillis()
)

object SeriesTrackMemoryResolver {

    fun seriesKeyFor(item: UnifiedMediaItem, hydratedJfItem: JellyfinItem? = null): String? {
        val isEpisode = item.type.equals("Episode", ignoreCase = true) ||
            !item.smbSeriesKey.isNullOrBlank() ||
            !item.seriesId.isNullOrBlank() ||
            !(hydratedJfItem ?: item.jellyfinItem)?.seriesId.isNullOrBlank()
        if (!isEpisode) return null

        val jfSeriesId = (hydratedJfItem ?: item.jellyfinItem)?.seriesId?.takeIf { it.isNotBlank() }
            ?: item.seriesId?.takeIf { it.isNotBlank() }
        if (!jfSeriesId.isNullOrBlank()) return "jf:$jfSeriesId"

        val smbKey = item.smbSeriesKey?.takeIf { it.isNotBlank() }
        if (!smbKey.isNullOrBlank()) return "smb:$smbKey"

        val nameKey = item.seriesName?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
        return nameKey?.let { "name:$it" }
    }

    fun effectiveAudioLanguage(
        globalPreferred: String,
        seriesPref: SeriesTrackPreference?
    ): String {
        val override = seriesPref?.audioLanguage?.trim()?.takeIf { it.isNotBlank() }
        return override ?: globalPreferred
    }

    fun effectiveSubtitleLanguage(
        globalPreferred: String,
        seriesPref: SeriesTrackPreference?
    ): String {
        val override = seriesPref?.subtitleLanguage?.trim()?.takeIf { it.isNotBlank() }
        return override ?: globalPreferred
    }
}

/**
 * Smart quick-filter pills for Movies & Series browse screens.
 */
enum class LibraryQuickFilter(val label: String) {
    ALL("All"),
    UHD_HDR("4K / HDR"),
    UNWATCHED("Unwatched"),
    DOWNLOADED("Downloaded")
}

object LibraryFilterEngine {

    fun isUhdOrHdr(item: UnifiedMediaItem): Boolean {
        val res = item.resolutionLabel.orEmpty()
        val hdr = item.hdrLabel.orEmpty()
        if (res.contains("4K", ignoreCase = true) || res.contains("2160", ignoreCase = true)) return true
        if (hdr.isNotBlank() && !hdr.equals("SDR", ignoreCase = true)) return true
        if (item.smbEpisodes.any { ep ->
                ep.resolutionLabel.orEmpty().contains("4K", ignoreCase = true) ||
                    ep.resolutionLabel.orEmpty().contains("2160", ignoreCase = true) ||
                    (!ep.hdrLabel.isNullOrBlank() && !ep.hdrLabel.equals("SDR", ignoreCase = true))
            }
        ) return true
        return false
    }

    fun matchesQuickFilter(
        item: UnifiedMediaItem,
        filter: LibraryQuickFilter,
        downloadedIds: Set<String>
    ): Boolean = when (filter) {
        LibraryQuickFilter.ALL -> true
        LibraryQuickFilter.UHD_HDR -> isUhdOrHdr(item)
        LibraryQuickFilter.UNWATCHED -> !item.isPlayed && (item.unplayedItemCount == null || item.unplayedItemCount > 0)
        LibraryQuickFilter.DOWNLOADED -> {
            item.origin == MediaOrigin.OFFLINE ||
                !item.localFilePath.isNullOrBlank() ||
                item.id in downloadedIds ||
                item.smbEpisodes.any { it.id in downloadedIds }
        }
    }

    fun filterItems(
        items: List<UnifiedMediaItem>,
        filter: LibraryQuickFilter,
        downloadedIds: Set<String>
    ): List<UnifiedMediaItem> {
        if (filter == LibraryQuickFilter.ALL) return items
        return items.filter { matchesQuickFilter(it, filter, downloadedIds) }
    }
}

/**
 * Local similarity scorer for SMB Movies & Series ("More Like This").
 */
object SimilarMediaScorer {

    fun findSimilar(
        target: UnifiedMediaItem,
        candidates: List<UnifiedMediaItem>,
        limit: Int = 12
    ): List<UnifiedMediaItem> {
        val targetGenres = target.genres.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val targetCast = target.cast.map { it.name.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        val targetYear = target.productionYear

        return candidates
            .asSequence()
            .filter { it.id != target.id && it.type.equals(target.type, ignoreCase = true) }
            .map { candidate ->
                var score = 0
                val candGenres = candidate.genres.map { it.trim().lowercase() }.toSet()
                val genreOverlap = targetGenres.intersect(candGenres).size
                score += genreOverlap * 12

                val candCast = candidate.cast.map { it.name.trim().lowercase() }.toSet()
                val castOverlap = targetCast.intersect(candCast).size
                score += castOverlap * 18

                val candYear = candidate.productionYear
                if (targetYear != null && candYear != null) {
                    val diff = kotlin.math.abs(targetYear - candYear)
                    score += when {
                        diff <= 2 -> 6
                        diff <= 6 -> 3
                        diff <= 12 -> 1
                        else -> 0
                    }
                }
                if ((candidate.communityRating ?: 0f) >= 7.0f) {
                    score += 2
                }
                candidate to score
            }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<UnifiedMediaItem, Int>> { it.second }.thenByDescending { it.first.communityRating ?: 0f })
            .take(limit)
            .map { it.first }
            .toList()
    }
}

/**
 * Pure diff helper for pruning stale/deleted SMB files from an indexed folder prefix.
 */
object SmbPruneDiff {

    fun normalizePath(raw: String): String =
        raw.trim().replace('/', '\\').trim('\\').lowercase()

    fun isUnderFolder(relativePath: String, folderPath: String): Boolean {
        val normFile = normalizePath(relativePath)
        val normFolder = normalizePath(folderPath)
        if (normFolder.isBlank()) return true
        return normFile == normFolder || normFile.startsWith("$normFolder\\")
    }

    fun findStaleRecordIds(
        existingRecords: List<SmbMediaRecord>,
        shareId: String,
        folderPath: String,
        discoveredRelativePaths: Set<String>
    ): List<String> {
        val normalizedDiscovered = discoveredRelativePaths.map { normalizePath(it) }.toSet()
        return existingRecords
            .filter { rec ->
                rec.shareId == shareId &&
                    isUnderFolder(rec.relativePath, folderPath) &&
                    normalizePath(rec.relativePath) !in normalizedDiscovered
            }
            .map { it.id }
    }
}

/**
 * Portable JSON backup envelope for migrating SMB shares, folders, watch history,
 * per-series track memory, and playback preferences across devices with zero cloud servers.
 */
data class ReelFinBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val app: String = "ReelFin",
    val exportedAtMs: Long = System.currentTimeMillis(),
    val includesSmbPasswords: Boolean = false,
    val playbackPreferences: PlaybackPreferences = PlaybackPreferences(),
    val seriesTrackPreferences: Map<String, SeriesTrackPreference> = emptyMap(),
    val smbShares: List<SmbShareConfig> = emptyList(),
    val indexedFolders: List<IndexedSmbFolder> = emptyList(),
    val smbMediaRecords: List<SmbMediaRecord> = emptyList()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

data class ReelFinBackupImportSummary(
    val sharesRestored: Int,
    val foldersRestored: Int,
    val mediaRecordsRestored: Int,
    val seriesTrackPrefsRestored: Int
)

object ReelFinBackupCodec {

    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun encode(
        playbackPreferences: PlaybackPreferences,
        seriesTrackPreferences: Map<String, SeriesTrackPreference>,
        smbShares: List<SmbShareConfig>,
        indexedFolders: List<IndexedSmbFolder>,
        smbMediaRecords: List<SmbMediaRecord>,
        includeSmbPasswords: Boolean
    ): String {
        val sanitizedShares = if (includeSmbPasswords) {
            smbShares
        } else {
            smbShares.map { it.copy(password = "") }
        }
        val payload = ReelFinBackupPayload(
            schemaVersion = ReelFinBackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAtMs = System.currentTimeMillis(),
            includesSmbPasswords = includeSmbPasswords,
            playbackPreferences = playbackPreferences,
            seriesTrackPreferences = seriesTrackPreferences,
            smbShares = sanitizedShares,
            indexedFolders = indexedFolders,
            smbMediaRecords = smbMediaRecords
        )
        return gson.toJson(payload)
    }

    @Suppress("USELESS_ELVIS")
    fun decode(json: String): ReelFinBackupPayload {
        val trimmed = json.trim()
        require(trimmed.isNotEmpty()) { "Empty backup file" }
        val element = runCatching { JsonParser.parseString(trimmed) }
            .getOrElse { throw IllegalArgumentException("Invalid JSON backup file", it) }
        require(element != null && element.isJsonObject) {
            "File is not a valid JSON object"
        }
        val rootObj = element.asJsonObject
        val rawApp = rootObj.get("app")
            ?.takeIf { it.isJsonPrimitive }
            ?.let { runCatching { it.asString }.getOrNull() }
        val rawVersion = rootObj.get("schemaVersion")
            ?.takeIf { it.isJsonPrimitive }
            ?.let { runCatching { it.asInt }.getOrNull() }
            ?: 0
        require(rawApp.equals("ReelFin", ignoreCase = true) && rawVersion >= 1) {
            "File is not a recognized ReelFin backup"
        }

        val parsed = gson.fromJson(rootObj, ReelFinBackupPayload::class.java)
            ?: throw IllegalArgumentException("Empty or invalid backup file")
        val rawPrefs: PlaybackPreferences = (parsed.playbackPreferences as PlaybackPreferences?) ?: PlaybackPreferences()
        val safePrefs = rawPrefs.copy(
            preferredAudioLanguage = (rawPrefs.preferredAudioLanguage as String?).orEmpty().ifBlank { "auto" },
            preferredSubtitleLanguage = (rawPrefs.preferredSubtitleLanguage as String?).orEmpty().ifBlank { "off" },
            subtitleColorKey = (rawPrefs.subtitleColorKey as String?).orEmpty().ifBlank { "white" },
            subtitleBgStyle = (rawPrefs.subtitleBgStyle as String?).orEmpty().ifBlank { "frosted" },
            subtitleFontKey = (rawPrefs.subtitleFontKey as String?).orEmpty().ifBlank { "bold_sans" },
            dolbyVisionFallbackMode = (rawPrefs.dolbyVisionFallbackMode as String?).orEmpty().ifBlank { "auto" },
            audioPassthroughMode = (rawPrefs.audioPassthroughMode as String?).orEmpty().ifBlank { "auto" },
            playerEngineMode = (rawPrefs.playerEngineMode as String?).orEmpty().ifBlank { "auto" }
        )
        return parsed.copy(
            app = rawApp ?: "ReelFin",
            schemaVersion = rawVersion,
            playbackPreferences = safePrefs,
            seriesTrackPreferences = (parsed.seriesTrackPreferences as Map<String, SeriesTrackPreference>?) ?: emptyMap(),
            smbShares = (parsed.smbShares as List<SmbShareConfig>?) ?: emptyList(),
            indexedFolders = (parsed.indexedFolders as List<IndexedSmbFolder>?) ?: emptyList(),
            smbMediaRecords = (parsed.smbMediaRecords as List<SmbMediaRecord>?) ?: emptyList()
        )
    }
}

/**
 * Lightweight Android connectivity inspector for Wi-Fi-only downloads and graceful Offline Mode.
 */
object NetworkConnectivityHelper {

    fun isNetworkAvailable(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        }.getOrDefault(true)
    }

    fun isWifiOrEthernetConnected(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }.getOrDefault(true)
    }
}

/**
 * Copies a user-picked local subtitle document (SAF URI) into app cache so both
 * Media3 ExoPlayer and embedded libmpv can load it reliably without URI permission expiration.
 */
data class PickedSubtitleFile(
    val localPath: String,
    val displayName: String,
    val mimeType: String
)

object LocalSubtitleImporter {

    private val SUPPORTED_EXTENSIONS = setOf("srt", "ass", "ssa", "vtt")

    fun mimeTypeForExtension(ext: String): String = when (ext.lowercase()) {
        "vtt" -> "text/vtt"
        "ass", "ssa" -> "text/x-ssa"
        else -> "application/x-subrip"
    }

    fun importFromUri(context: Context, uri: Uri): Result<PickedSubtitleFile> = runCatching {
        val resolver = context.contentResolver
        var fileName = "subtitle.srt"
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (col >= 0) {
                    val queried = cursor.getString(col)
                    if (!queried.isNullOrBlank()) fileName = queried
                }
            }
        }

        val ext = fileName.substringAfterLast('.', "").lowercase()
        val finalExt = if (ext in SUPPORTED_EXTENSIONS) ext else "srt"
        val cleanBase = fileName.substringBeforeLast('.')
            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
            .take(48)
            .ifBlank { "local_subtitle" }

        val dir = File(context.cacheDir, "picked_subs").apply { mkdirs() }
        val outFile = File(dir, "${cleanBase}_${System.currentTimeMillis()}.$finalExt")

        resolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output ->
                val buf = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > 20L * 1024L * 1024L) {
                        throw IllegalArgumentException("Subtitle file is too large (max 20 MB)")
                    }
                    output.write(buf, 0, n)
                }
            }
        } ?: throw IllegalStateException("Could not open selected subtitle file")

        PickedSubtitleFile(
            localPath = outFile.absolutePath,
            displayName = fileName,
            mimeType = mimeTypeForExtension(finalExt)
        )
    }
}
