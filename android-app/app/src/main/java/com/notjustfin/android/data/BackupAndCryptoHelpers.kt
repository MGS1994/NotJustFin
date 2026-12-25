package com.notjustfin.android.data

import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import com.notjustfin.android.smb.IndexedSmbFolder
import com.notjustfin.android.smb.SmbMediaRecord
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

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
