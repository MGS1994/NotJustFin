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
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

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

class BackupPassphraseRequiredException(
    message: String = "This backup is encrypted. Enter your passphrase to restore it."
) : IllegalArgumentException(message)

/**
 * Pure-JVM authenticated encryption helper for portable NotJustFin backups.
 * Uses PBKDF2WithHmacSHA256 (120,000 iterations) + random 16-byte salt + AES-256-GCM (random 12-byte IV).
 */
object BackupCrypto {
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val CIPHER_ALGORITHM = "AES/GCM/NoPadding"
    private const val DEFAULT_ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val MIN_ITERATIONS = 50_000
    private const val MAX_ITERATIONS = 1_000_000

    private val secureRandom = SecureRandom()
    private val gson = GsonBuilder().setPrettyPrinting().create()

    data class EncryptedBackupEnvelope(
        val app: String = "NotJustFin",
        val encrypted: Boolean = true,
        val schemaVersion: Int = 1,
        val kdf: String = KDF_ALGORITHM,
        val iterations: Int = DEFAULT_ITERATIONS,
        val salt: String = "",
        val iv: String = "",
        val ciphertext: String = ""
    )

    private fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val chars = passphrase.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_LENGTH_BITS)
        try {
            val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
            val keyBytes = factory.generateSecret(spec).encoded
            try {
                return SecretKeySpec(keyBytes, "AES")
            } finally {
                keyBytes.fill(0)
            }
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    fun isEncryptedEnvelope(json: String): Boolean {
        val trimmed = json.trim()
        if (!trimmed.startsWith("{")) return false
        return runCatching {
            val el = JsonParser.parseString(trimmed)
            if (!el.isJsonObject) return@runCatching false
            val obj = el.asJsonObject
            val app = obj.get("app")?.takeIf { it.isJsonPrimitive }?.asString
            val enc = obj.get("encrypted")?.takeIf { it.isJsonPrimitive }?.asBoolean == true
            app.equals("NotJustFin", ignoreCase = true) && enc
        }.getOrDefault(false)
    }

    fun encrypt(plaintextJson: String, passphrase: String): String {
        require(passphrase.isNotBlank()) { "Passphrase cannot be empty." }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val key = deriveKey(passphrase, salt, DEFAULT_ITERATIONS)
        val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintextJson.toByteArray(Charsets.UTF_8))
        val encoder = Base64.getEncoder()
        val envelope = EncryptedBackupEnvelope(
            app = "NotJustFin",
            encrypted = true,
            schemaVersion = 1,
            kdf = KDF_ALGORITHM,
            iterations = DEFAULT_ITERATIONS,
            salt = encoder.encodeToString(salt),
            iv = encoder.encodeToString(iv),
            ciphertext = encoder.encodeToString(ciphertext)
        )
        return gson.toJson(envelope)
    }

    fun decrypt(envelopeJson: String, passphrase: String?): String {
        if (passphrase.isNullOrBlank()) {
            throw BackupPassphraseRequiredException()
        }
        val element = runCatching { JsonParser.parseString(envelopeJson.trim()) }
            .getOrElse { throw IllegalArgumentException("Invalid encrypted backup JSON.", it) }
        require(element != null && element.isJsonObject) { "Invalid encrypted backup format." }
        val obj = element.asJsonObject
        val app = obj.get("app")?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asString }.getOrNull() }
        require(app.equals("NotJustFin", ignoreCase = true)) { "File is not a recognized NotJustFin backup." }
        val kdf = obj.get("kdf")?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asString }.getOrNull() }
        require(kdf == KDF_ALGORITHM) { "Unsupported backup encryption algorithm." }
        val iterations = obj.get("iterations")?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asInt }.getOrNull() } ?: 0
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "Unsupported backup encryption parameters." }

        val decoder = Base64.getDecoder()
        val saltB64 = obj.get("salt")?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asString }.getOrNull() }.orEmpty()
        val ivB64 = obj.get("iv")?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asString }.getOrNull() }.orEmpty()
        val ctB64 = obj.get("ciphertext")?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asString }.getOrNull() }.orEmpty()
        require(saltB64.isNotBlank() && ivB64.isNotBlank() && ctB64.isNotBlank()) { "Encrypted backup is missing required fields." }

        val salt = runCatching { decoder.decode(saltB64) }.getOrElse { throw IllegalArgumentException("Corrupted backup salt.", it) }
        val iv = runCatching { decoder.decode(ivB64) }.getOrElse { throw IllegalArgumentException("Corrupted backup IV.", it) }
        val ciphertext = runCatching { decoder.decode(ctB64) }.getOrElse { throw IllegalArgumentException("Corrupted backup payload.", it) }
        require(salt.size >= 16 && iv.size == IV_BYTES && ciphertext.isNotEmpty()) { "Corrupted encrypted backup data." }

        val key = deriveKey(passphrase, salt, iterations)
        val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plaintextBytes = try {
            cipher.doFinal(ciphertext)
        } catch (e: AEADBadTagException) {
            throw IllegalArgumentException("Incorrect passphrase or corrupted backup file.", e)
        } catch (e: Exception) {
            throw IllegalArgumentException("Incorrect passphrase or corrupted backup file.", e)
        }
        return String(plaintextBytes, Charsets.UTF_8)
    }
}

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

    fun encodeEncrypted(
        playbackPreferences: PlaybackPreferences,
        seriesTrackPreferences: Map<String, SeriesTrackPreference>,
        smbShares: List<SmbShareConfig>,
        indexedFolders: List<IndexedSmbFolder>,
        smbMediaRecords: List<SmbMediaRecord>,
        includeSmbPasswords: Boolean,
        jellyfinServers: List<BackupJellyfinServer> = emptyList(),
        passphrase: String
    ): String {
        val plain = encode(
            playbackPreferences = playbackPreferences,
            seriesTrackPreferences = seriesTrackPreferences,
            smbShares = smbShares,
            indexedFolders = indexedFolders,
            smbMediaRecords = smbMediaRecords,
            includeSmbPasswords = includeSmbPasswords,
            jellyfinServers = jellyfinServers
        )
        return BackupCrypto.encrypt(plain, passphrase)
    }

    fun isEncryptedBackup(json: String): Boolean = BackupCrypto.isEncryptedEnvelope(json)

    @Suppress("USELESS_ELVIS")
    fun decode(json: String, passphrase: String? = null): NotJustFinBackupPayload {
        val trimmed = json.trim()
        require(trimmed.isNotEmpty()) { "Empty backup file" }
        val plainJson = if (BackupCrypto.isEncryptedEnvelope(trimmed)) {
            BackupCrypto.decrypt(trimmed, passphrase)
        } else {
            trimmed
        }
        val element = runCatching { JsonParser.parseString(plainJson) }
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
            playerEngineMode = (rawPrefs.playerEngineMode as String?).orEmpty().ifBlank { "auto" },
            smbWatchSyncShareId = (rawPrefs.smbWatchSyncShareId as String?).orEmpty(),
            smbWatchSyncRelativePath = (rawPrefs.smbWatchSyncRelativePath as String?).orEmpty().ifBlank { "notjustfin-watch-sync.json" }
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

/**
 * Lightweight SMB watch-progress sync envelope (`notjustfin-watch-sync.json`).
 * Syncs watched/resume/favorite state across phones and TVs on the same LAN using
 * deterministic timestamp last-write-wins merging — no external cloud account required.
 */
data class WatchSyncEntry(
    val shareHost: String = "",
    val shareName: String = "",
    val relativePath: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val watched: Boolean = false,
    val favorite: Boolean = false,
    val updatedMs: Long = 0L
) {
    fun syncKey(): String {
        val host = shareHost.trim().lowercase()
        val share = shareName.trim().lowercase()
        val path = SmbPruneDiff.normalizePath(relativePath)
        return "$host|$share|$path"
    }
}

data class WatchSyncPayload(
    val app: String = "NotJustFin",
    val schemaVersion: Int = 1,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val entries: List<WatchSyncEntry> = emptyList()
)

data class WatchSyncMergeResult(
    val mergedEntries: List<WatchSyncEntry>,
    val remoteWins: List<WatchSyncEntry>,
    val localChangedCount: Int,
    val remoteUpdatedCount: Int
)

object WatchSyncCodec {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun encode(entries: List<WatchSyncEntry>, updatedAtMs: Long = System.currentTimeMillis()): String {
        val cleaned = entries
            .filter { it.shareHost.isNotBlank() && it.shareName.isNotBlank() && it.relativePath.isNotBlank() }
            .sortedBy { it.syncKey() }
        return gson.toJson(
            WatchSyncPayload(
                app = "NotJustFin",
                schemaVersion = 1,
                updatedAtMs = updatedAtMs,
                entries = cleaned
            )
        )
    }

    fun decode(json: String): WatchSyncPayload {
        val trimmed = json.trim()
        if (trimmed.isEmpty()) return WatchSyncPayload(entries = emptyList())
        val el = runCatching { JsonParser.parseString(trimmed) }
            .getOrElse { throw IllegalArgumentException("Invalid watch sync JSON.", it) }
        require(el != null && el.isJsonObject) { "Watch sync file is not a valid JSON object." }
        val obj = el.asJsonObject
        val app = obj.get("app")?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asString }.getOrNull() }
        require(app.equals("NotJustFin", ignoreCase = true)) { "Unrecognized watch sync file." }
        val parsed = gson.fromJson(obj, WatchSyncPayload::class.java)
            ?: return WatchSyncPayload(entries = emptyList())
        val safeEntries = (parsed.entries as List<WatchSyncEntry>?).orEmpty()
            .filter {
                (it.shareHost as String?).orEmpty().isNotBlank() &&
                    (it.shareName as String?).orEmpty().isNotBlank() &&
                    (it.relativePath as String?).orEmpty().isNotBlank()
            }
            .map {
                it.copy(
                    shareHost = it.shareHost.trim(),
                    shareName = it.shareName.trim(),
                    relativePath = it.relativePath.trim(),
                    positionMs = it.positionMs.coerceAtLeast(0L),
                    durationMs = it.durationMs.coerceAtLeast(0L),
                    updatedMs = it.updatedMs.coerceAtLeast(0L)
                )
            }
        return parsed.copy(entries = safeEntries)
    }

    /**
     * Merges local and remote entries by normalized `(host, shareName, relativePath)` using
     * timestamp last-write-wins. Entries where remote is strictly newer are returned in
     * [WatchSyncMergeResult.remoteWins] so callers can persist them into local SQLite.
     */
    fun merge(
        localEntries: List<WatchSyncEntry>,
        remoteEntries: List<WatchSyncEntry>
    ): WatchSyncMergeResult {
        val merged = LinkedHashMap<String, WatchSyncEntry>()
        val remoteWins = mutableListOf<WatchSyncEntry>()
        var remoteUpdated = 0

        val localByKey = LinkedHashMap<String, WatchSyncEntry>()
        for (l in localEntries) {
            val k = l.syncKey()
            val prev = localByKey[k]
            if (prev == null || l.updatedMs > prev.updatedMs) {
                localByKey[k] = l
            }
        }
        val remoteByKey = LinkedHashMap<String, WatchSyncEntry>()
        for (r in remoteEntries) {
            val k = r.syncKey()
            val prev = remoteByKey[k]
            if (prev == null || r.updatedMs > prev.updatedMs) {
                remoteByKey[k] = r
            }
        }

        val allKeys = (localByKey.keys + remoteByKey.keys).toSortedSet()
        for (key in allKeys) {
            val local = localByKey[key]
            val remote = remoteByKey[key]
            when {
                local != null && remote == null -> {
                    merged[key] = local
                    remoteUpdated++
                }
                local == null && remote != null -> {
                    merged[key] = remote
                    remoteWins.add(remote)
                }
                local != null && remote != null -> {
                    if (remote.updatedMs > local.updatedMs) {
                        merged[key] = remote
                        if (remote.positionMs != local.positionMs ||
                            remote.durationMs != local.durationMs ||
                            remote.watched != local.watched ||
                            remote.favorite != local.favorite
                        ) {
                            remoteWins.add(remote)
                        }
                    } else {
                        merged[key] = local
                        if (local.updatedMs > remote.updatedMs) {
                            remoteUpdated++
                        }
                    }
                }
            }
        }

        return WatchSyncMergeResult(
            mergedEntries = merged.values.toList(),
            remoteWins = remoteWins,
            localChangedCount = remoteWins.size,
            remoteUpdatedCount = remoteUpdated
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
            if (mappedShareId == folder.shareId) {
                folder
            } else {
                val remappedId = when {
                    folder.id.startsWith("smb:${folder.shareId}:") ->
                        "smb:$mappedShareId:${folder.id.removePrefix("smb:${folder.shareId}:")}"
                    folder.id.startsWith("${folder.shareId}:") ->
                        "$mappedShareId:${folder.id.removePrefix("${folder.shareId}:")}"
                    else -> folder.id
                }
                folder.copy(id = remappedId, shareId = mappedShareId)
            }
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
     * Strict unmetered connectivity check for Wi-Fi-only downloads.
     * Uses `!cm.isActiveNetworkMetered` (after verifying active connectivity) so VPN/Tailscale
     * over Wi-Fi or Ethernet is allowed while metered cellular/hotspots remain blocked.
     * Fails closed (`false`) if ConnectivityManager or active network capabilities cannot be verified.
     */
    fun isWifiOrEthernetConnected(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            val hasSupportedTransport = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            hasSupportedTransport && !cm.isActiveNetworkMetered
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

/**
 * Pure-JVM A-B dialogue loop state & wrap-around resolver for language learning and sync checks.
 */
data class AbLoopState(
    val startMs: Long? = null,
    val endMs: Long? = null
) {
    val isActive: Boolean
        get() = startMs != null && endMs != null && endMs > startMs + MIN_LOOP_SPAN_MS

    companion object {
        const val MIN_LOOP_SPAN_MS = 500L
    }
}

object AbLoopController {
    fun setPointA(current: AbLoopState, positionMs: Long): AbLoopState {
        val safePos = positionMs.coerceAtLeast(0L)
        val validEnd = current.endMs?.takeIf { it > safePos + AbLoopState.MIN_LOOP_SPAN_MS }
        return AbLoopState(startMs = safePos, endMs = validEnd)
    }

    fun setPointB(current: AbLoopState, positionMs: Long): AbLoopState {
        val safePos = positionMs.coerceAtLeast(0L)
        val start = current.startMs ?: return AbLoopState(startMs = safePos, endMs = null)
        return if (safePos > start + AbLoopState.MIN_LOOP_SPAN_MS) {
            current.copy(endMs = safePos)
        } else {
            // If user marks B before A, gracefully swap so the loop stays usable
            AbLoopState(startMs = safePos, endMs = start)
                .takeIf { it.isActive }
                ?: AbLoopState(startMs = safePos, endMs = null)
        }
    }

    fun clear(): AbLoopState = AbLoopState()

    fun resolveLoopSeekTarget(state: AbLoopState, positionMs: Long): Long? {
        if (!state.isActive) return null
        val start = state.startMs ?: return null
        val end = state.endMs ?: return null
        return if (positionMs >= end) start else null
    }
}

/**
 * Smooth volume fade-out calculator over the final 30 seconds of a sleep timer.
 */
object SleepFadeCalculator {
    const val DEFAULT_FADE_WINDOW_MS = 30_000L

    fun volumeMultiplier(remainingMs: Long, fadeWindowMs: Long = DEFAULT_FADE_WINDOW_MS): Float {
        if (fadeWindowMs <= 0L) return 1f
        if (remainingMs <= 0L) return 0f
        if (remainingMs >= fadeWindowMs) return 1f
        val linear = (remainingMs.toFloat() / fadeWindowMs.toFloat()).coerceIn(0f, 1f)
        // Ease-out curve feels more natural to human ears than a linear drop
        return linear * linear
    }
}

/**
 * Formats estimated finish time and remaining duration for the OLED-safe ambient pause screen.
 */
object AmbientFinishTimeFormatter {
    fun remainingDurationMs(positionMs: Long, durationMs: Long, playbackSpeed: Float): Long {
        if (durationMs <= 0L) return 0L
        val rawRemaining = (durationMs - positionMs).coerceAtLeast(0L)
        val speed = playbackSpeed.coerceIn(0.25f, 3.0f)
        return (rawRemaining / speed).toLong()
    }

    fun formatFinishClock(
        positionMs: Long,
        durationMs: Long,
        playbackSpeed: Float,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): String {
        val remMs = remainingDurationMs(positionMs, durationMs, playbackSpeed)
        if (remMs <= 0L) return ""
        val sdf = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).apply {
            this.timeZone = timeZone
        }
        return sdf.format(java.util.Date(nowMs + remMs))
    }

    fun formatCurrentClock(
        nowMs: Long = System.currentTimeMillis(),
        timeZone: java.util.TimeZone = java.util.TimeZone.getDefault()
    ): String {
        val sdf = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).apply {
            this.timeZone = timeZone
        }
        return sdf.format(java.util.Date(nowMs))
    }

    fun formatRemainingLabel(remainingMs: Long): String {
        val totalMin = ((remainingMs + 59_999L) / 60_000L).toInt().coerceAtLeast(0)
        if (totalMin == 0) return "<1m left"
        val hrs = totalMin / 60
        val mins = totalMin % 60
        return if (hrs > 0) "${hrs}h ${mins}m left" else "${mins}m left"
    }
}

/**
 * Pure-JVM planner that picks ONLY already-watched completed downloads (oldest first)
 * to free space when a user-configured offline storage cap is exceeded.
 */
data class QuotaDownloadEntry(
    val itemId: String,
    val sizeBytes: Long,
    val isCompleted: Boolean,
    val isWatched: Boolean,
    val createdMs: Long
)

object OfflineQuotaPlanner {
    fun selectWatchedIdsToPrune(
        entries: List<QuotaDownloadEntry>,
        storageCapBytes: Long,
        incomingBytes: Long = 0L
    ): List<String> {
        if (storageCapBytes <= 0L) return emptyList()
        var projected = entries.filter { it.isCompleted }.sumOf { it.sizeBytes.coerceAtLeast(0L) } +
            incomingBytes.coerceAtLeast(0L)
        if (projected <= storageCapBytes) return emptyList()

        val candidates = entries
            .filter { it.isCompleted && it.isWatched && it.sizeBytes > 0L }
            .sortedBy { it.createdMs }

        val toDelete = mutableListOf<String>()
        for (item in candidates) {
            if (projected <= storageCapBytes) break
            toDelete.add(item.itemId)
            projected -= item.sizeBytes
        }
        return toDelete
    }
}
