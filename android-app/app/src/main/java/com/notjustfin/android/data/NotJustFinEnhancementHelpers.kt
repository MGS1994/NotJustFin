package com.notjustfin.android.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.OpenableColumns
import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import com.notjustfin.android.smb.IndexedSmbFolder
import com.notjustfin.android.smb.SmbMediaRecord
import java.io.File
import java.io.FileOutputStream

/**
 * Per-series remembered audio and subtitle language selection.
 * Values follow the same language keys as [PlaybackPreferences] (e.g. "eng", "jpn", "off").
 */
data class SeriesTrackPreference(
    val audioLanguage: String? = null,
    val audioTitleHint: String? = null,
    val subtitleLanguage: String? = null,
    val subtitleTitleHint: String? = null,
    val updatedMs: Long = System.currentTimeMillis()
)

data class TrackMatchCandidate(
    val index: Int,
    val language: String? = null,
    val title: String? = null
)

object SeriesTrackMemoryResolver {

    private fun canonicalLanguage(raw: String?): String? {
        val norm = raw?.trim()?.lowercase()?.substringBefore('-')?.substringBefore('_')
        if (norm.isNullOrBlank() || norm == "auto" || norm == "off" || norm == "und") return null
        return when (norm) {
            "eng", "en" -> "en"
            "jpn", "ja" -> "ja"
            "hin", "hi" -> "hi"
            "spa", "es" -> "es"
            "fra", "fre", "fr" -> "fr"
            "deu", "ger", "de" -> "de"
            "kor", "ko" -> "ko"
            "ita", "it" -> "it"
            "por", "pt" -> "pt"
            "rus", "ru" -> "ru"
            "zho", "chi", "zh" -> "zh"
            "ara", "ar" -> "ar"
            else -> norm
        }
    }

    fun languagesMatch(a: String?, b: String?): Boolean {
        val ca = canonicalLanguage(a) ?: return false
        val cb = canonicalLanguage(b) ?: return false
        return ca == cb
    }

    private fun normalizeTitle(raw: String?): String? =
        raw?.trim()?.lowercase()?.replace(Regex("\\s+"), " ")?.takeIf { it.isNotBlank() }

    /**
     * Disambiguates between multiple tracks sharing the same language (e.g. "Signs & Songs" vs "Full Subtitles")
     * or unlabeled (`und`) tracks by matching saved title hints before falling back to language alone.
     */
    fun findBestMatchingTrack(
        candidates: List<TrackMatchCandidate>,
        preferredLanguage: String?,
        titleHint: String?
    ): TrackMatchCandidate? {
        if (candidates.isEmpty()) return null
        val prefLang = preferredLanguage?.trim()?.lowercase()
        if (prefLang == "off") return null

        val normHint = normalizeTitle(titleHint)
        val hasUsableLang = canonicalLanguage(prefLang) != null

        // 1. Exact/fuzzy title match within matching language
        if (hasUsableLang && normHint != null) {
            candidates.firstOrNull {
                languagesMatch(it.language, prefLang) && normalizeTitle(it.title) == normHint
            }?.let { return it }

            candidates.firstOrNull {
                val candTitle = normalizeTitle(it.title) ?: return@firstOrNull false
                languagesMatch(it.language, prefLang) && (candTitle.contains(normHint) || normHint.contains(candTitle))
            }?.let { return it }
        }

        // 2. Title hint fallback across `und` or mixed-tag tracks
        if (normHint != null) {
            candidates.firstOrNull { normalizeTitle(it.title) == normHint }?.let { return it }
            candidates.firstOrNull {
                val candTitle = normalizeTitle(it.title) ?: return@firstOrNull false
                candTitle.contains(normHint) || normHint.contains(candTitle)
            }?.let { return it }
        }

        // 3. Language-only fallback
        if (hasUsableLang) {
            return candidates.firstOrNull { languagesMatch(it.language, prefLang) }
        }
        return null
    }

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
data class BackupJellyfinServer(
    val serverUrl: String = "",
    val serverName: String = "Jellyfin",
    val username: String = "",
    val userId: String = "",
    val accessToken: String = "",
    val deviceId: String = ""
)

data class NotJustFinBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val app: String = "NotJustFin",
    val exportedAtMs: Long = System.currentTimeMillis(),
    val includesSmbPasswords: Boolean = false,
    val playbackPreferences: PlaybackPreferences = PlaybackPreferences(),
    val seriesTrackPreferences: Map<String, SeriesTrackPreference> = emptyMap(),
    val smbShares: List<SmbShareConfig> = emptyList(),
    val indexedFolders: List<IndexedSmbFolder> = emptyList(),
    val smbMediaRecords: List<SmbMediaRecord> = emptyList(),
    val jellyfinServers: List<BackupJellyfinServer> = emptyList()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

data class NotJustFinBackupImportSummary(
    val sharesRestored: Int,
    val foldersRestored: Int,
    val mediaRecordsRestored: Int,
    val seriesTrackPrefsRestored: Int,
    val jellyfinServersRestored: Int = 0
)

object NotJustFinBackupCodec {

    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun encode(
        playbackPreferences: PlaybackPreferences,
        seriesTrackPreferences: Map<String, SeriesTrackPreference>,
        smbShares: List<SmbShareConfig>,
        indexedFolders: List<IndexedSmbFolder>,
        smbMediaRecords: List<SmbMediaRecord>,
        includeSmbPasswords: Boolean,
        jellyfinServers: List<BackupJellyfinServer> = emptyList()
    ): String {
        val sanitizedShares = if (includeSmbPasswords) {
            smbShares
        } else {
            smbShares.map { it.copy(password = "") }
        }
        val sanitizedJellyfin = if (includeSmbPasswords) {
            jellyfinServers
        } else {
            jellyfinServers.map { it.copy(accessToken = "") }
        }
        val payload = NotJustFinBackupPayload(
            schemaVersion = NotJustFinBackupPayload.CURRENT_SCHEMA_VERSION,
            exportedAtMs = System.currentTimeMillis(),
            includesSmbPasswords = includeSmbPasswords,
            playbackPreferences = playbackPreferences,
            seriesTrackPreferences = seriesTrackPreferences,
            smbShares = sanitizedShares,
            indexedFolders = indexedFolders,
            smbMediaRecords = smbMediaRecords,
            jellyfinServers = sanitizedJellyfin
        )
        return gson.toJson(payload)
    }

    @Suppress("USELESS_ELVIS")
    fun decode(json: String): NotJustFinBackupPayload {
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
        require(rawApp.equals("NotJustFin", ignoreCase = true) && rawVersion >= 1) {
            "File is not a recognized NotJustFin backup"
        }

        val parsed = gson.fromJson(rootObj, NotJustFinBackupPayload::class.java)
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
        val safeJellyfin = ((parsed.jellyfinServers as List<BackupJellyfinServer>?) ?: emptyList())
            .filter { (it.serverUrl as String?).orEmpty().isNotBlank() }
            .map {
                it.copy(
                    serverUrl = (it.serverUrl as String?).orEmpty().trim(),
                    serverName = (it.serverName as String?).orEmpty().ifBlank { "Jellyfin" },
                    username = (it.username as String?).orEmpty().trim(),
                    userId = (it.userId as String?).orEmpty().trim(),
                    accessToken = (it.accessToken as String?).orEmpty(),
                    deviceId = (it.deviceId as String?).orEmpty().trim()
                )
            }
        return parsed.copy(
            app = rawApp ?: "NotJustFin",
            schemaVersion = rawVersion,
            playbackPreferences = safePrefs,
            seriesTrackPreferences = (parsed.seriesTrackPreferences as Map<String, SeriesTrackPreference>?) ?: emptyMap(),
            smbShares = (parsed.smbShares as List<SmbShareConfig>?) ?: emptyList(),
            indexedFolders = (parsed.indexedFolders as List<IndexedSmbFolder>?) ?: emptyList(),
            smbMediaRecords = (parsed.smbMediaRecords as List<SmbMediaRecord>?) ?: emptyList(),
            jellyfinServers = safeJellyfin
        )
    }
}

data class SmbBackupMergeResult(
    val mergedShares: List<SmbShareConfig>,
    val remappedFolders: List<IndexedSmbFolder>,
    val remappedMediaRecords: List<SmbMediaRecord>,
    val shareIdRemap: Map<String, String>
)

/**
 * Pure-JVM planner that preserves existing local share IDs when restoring a backup onto another
 * device whose share for the same (host + shareName) already has a different UUID, remapping
 * incoming indexed folders and media records so nothing is orphaned.
 */
object SmbBackupMergePlanner {

    private fun sanitizeRelativePathForId(rawPath: String): String =
        rawPath.trim()
            .replace('\\', '/')
            .split('/')
            .filter { it.isNotBlank() && it != "." && it != ".." }
            .joinToString("\\")

    fun merge(
        existingShares: List<SmbShareConfig>,
        incomingShares: List<SmbShareConfig>,
        incomingFolders: List<IndexedSmbFolder>,
        incomingRecords: List<SmbMediaRecord>
    ): SmbBackupMergeResult {
        val mergedShares = existingShares.toMutableList()
        val shareIdRemap = mutableMapOf<String, String>()

        for (incoming in incomingShares) {
            val existingIdx = mergedShares.indexOfFirst {
                it.id == incoming.id || (
                    it.host.equals(incoming.host, ignoreCase = true) &&
                        it.shareName.equals(incoming.shareName, ignoreCase = true)
                    )
            }
            if (existingIdx >= 0) {
                val prev = mergedShares[existingIdx]
                val targetId = prev.id
                val keepPassword = incoming.password.ifBlank { prev.password }
                mergedShares[existingIdx] = incoming.copy(id = targetId, password = keepPassword)
                shareIdRemap[incoming.id] = targetId
            } else {
                mergedShares.add(incoming)
                shareIdRemap[incoming.id] = incoming.id
            }
        }

        val remappedFolders = incomingFolders.map { folder ->
            val mappedShareId = shareIdRemap[folder.shareId] ?: folder.shareId
            if (mappedShareId == folder.shareId) folder else folder.copy(shareId = mappedShareId)
        }

        val remappedRecords = incomingRecords.map { record ->
            val mappedShareId = shareIdRemap[record.shareId] ?: record.shareId
            if (mappedShareId == record.shareId) {
                record
            } else {
                val rebuiltId = "smb:$mappedShareId:${sanitizeRelativePathForId(record.relativePath)}"
                record.copy(id = rebuiltId, shareId = mappedShareId)
            }
        }

        return SmbBackupMergeResult(
            mergedShares = mergedShares,
            remappedFolders = remappedFolders,
            remappedMediaRecords = remappedRecords,
            shareIdRemap = shareIdRemap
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

    /**
     * Strict unmetered Wi-Fi / Ethernet check for Wi-Fi-only downloads.
     * Rejects metered Wi-Fi hotspots (`NET_CAPABILITY_NOT_METERED`) and fails closed (`false`)
     * if ConnectivityManager or active network capabilities cannot be verified.
     */
    fun isWifiOrEthernetConnected(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            val isWifiOrEth = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            isWifiOrEth && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        }.getOrDefault(false)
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

/**
 * Validator and display-name extractor for Play File / Stream URL launcher and ACTION_VIEW intents.
 * Supports local content/file URIs and HTTP/HTTPS/RTSP network streams; rejects magnet links with a clear error.
 */
object ExternalMediaUriHelper {

    private val SUPPORTED_SCHEMES = setOf("content", "file", "http", "https", "rtsp")

    fun schemeOf(rawUri: String?): String {
        val trimmed = rawUri?.trim().orEmpty()
        val idx = trimmed.indexOf("://")
        if (idx > 0) return trimmed.substring(0, idx).lowercase()
        val colonIdx = trimmed.indexOf(':')
        return if (colonIdx > 0) trimmed.substring(0, colonIdx).lowercase() else ""
    }

    fun isMagnetUri(rawUri: String?): Boolean =
        rawUri?.trim()?.startsWith("magnet:", ignoreCase = true) == true

    fun isRtspUri(rawUri: String?): Boolean =
        rawUri?.trim()?.startsWith("rtsp://", ignoreCase = true) == true

    fun isSupportedExternalMediaUri(rawUri: String?): Boolean {
        val trimmed = rawUri?.trim().orEmpty()
        if (trimmed.isBlank() || isMagnetUri(trimmed)) return false
        val scheme = schemeOf(trimmed)
        return scheme in SUPPORTED_SCHEMES
    }

    fun extractDisplayName(rawUri: String, cursorDisplayName: String? = null): String {
        val cleanCursor = cursorDisplayName?.trim()?.takeIf { it.isNotBlank() }
        if (cleanCursor != null) return cleanCursor

        val withoutQuery = rawUri.trim().substringBefore('?').substringBefore('#')
        val segment = withoutQuery.substringAfterLast('/').substringAfterLast('\\')
        val decoded = runCatching { java.net.URLDecoder.decode(segment, "UTF-8") }.getOrDefault(segment)
        return decoded.trim().takeIf { it.isNotBlank() && !it.endsWith(":") } ?: "External Video"
    }
}

