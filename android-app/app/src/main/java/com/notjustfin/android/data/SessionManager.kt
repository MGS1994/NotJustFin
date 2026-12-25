package com.notjustfin.android.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.UUID

enum class AppSourceMode(val key: String, val label: String) {
    JELLYFIN("jellyfin", "Jellyfin"),
    SMB("smb", "SMB Shares"),
    BOTH("both", "Jellyfin + SMB");

    companion object {
        fun fromKey(raw: String?): AppSourceMode? = entries.firstOrNull { it.key == raw }
    }
}

data class SmbShareConfig(
    val id: String = UUID.randomUUID().toString(),
    val displayName: String,
    val host: String,
    val shareName: String,
    val port: Int = 445,
    val username: String = "",
    val password: String = "",
    val domain: String = "",
    val isGuest: Boolean = false
)

data class PlaybackPreferences(
    val directPlayOnly: Boolean = false,
    val preferredAudioLanguage: String = "auto",
    val preferredSubtitleLanguage: String = "off",
    val autoPlayNextEpisode: Boolean = true,
    val autoSkipIntro: Boolean = false,
    val skipBackSeconds: Int = 10,
    val skipForwardSeconds: Int = 30,
    val tvAutoFrameRate: Boolean = true,
    val audioBoostDb: Int = 0,
    val subtitleSizeScale: Float = 1.0f,
    val subtitleColorKey: String = "white", // "white", "amber", "yellow", "cyan"
    val subtitleBgStyle: String = "frosted", // "none", "frosted", "solid"
    val subtitleFontKey: String = "bold_sans", // "bold_sans", "sans", "serif", "mono"
    val subtitleBottomPadding: Float = 0.11f, // 0.06f (low), 0.11f (default), 0.18f (high)
    val dolbyVisionFallbackMode: String = "auto", // "auto", "hdr10", "off"
    val audioPassthroughMode: String = "auto", // "auto", "force", "pcm"
    val preserveEmbeddedAssStyles: Boolean = false,
    val playerEngineMode: String = "auto", // "auto", "exoplayer", "mpv"
    val downloadWifiOnly: Boolean = false,
    val autoDeleteWatchedDownloads: Boolean = false,
    val scrobbleSmbEnabled: Boolean = true,
    val scrobbleJellyfinEnabled: Boolean = true,
    val smbWatchSyncEnabled: Boolean = false,
    val smbWatchSyncShareId: String = "",
    val smbWatchSyncRelativePath: String = "notjustfin-watch-sync.json",
    val autoIndexSmbOnLaunch: Boolean = false,
    val nightModeAudioEnabled: Boolean = false,
    val sleepTimerFadeEnabled: Boolean = true,
    val tvAmbientPauseDimEnabled: Boolean = true,
    val offlineStorageCapBytes: Long = 0L, // 0L = Unlimited
    val offlineKeepNextEpisodes: Int = 0 // 0 = Off, 1..3
)

data class ScrobbleServiceSession(
    val clientId: String = "",
    val clientSecret: String = "",
    val accessToken: String = "",
    val refreshToken: String = "",
    val expiresAtMs: Long = 0L,
    val username: String = ""
) {
    val isConnected: Boolean get() = accessToken.isNotBlank() && clientId.isNotBlank()
}

class SessionManager(context: Context) {
    private val appContext = context.applicationContext
    private val gson = Gson()

    private val prefs: SharedPreferences by lazy {
        runCatching {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                appContext,
                "notjustfin_secure_session",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }.getOrElse {
            appContext.getSharedPreferences("notjustfin_session_fallback", Context.MODE_PRIVATE)
        }
    }

    fun getOrCreateDeviceId(): String {
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val created = UUID.randomUUID().toString()
        prefs.edit().putString(KEY_DEVICE_ID, created).apply()
        return created
    }

    // --- First-launch 3-way source mode (Jellyfin / SMB / Both) ---

    fun loadSourceMode(): AppSourceMode? {
        val saved = AppSourceMode.fromKey(prefs.getString(KEY_SOURCE_MODE, null))
        if (saved != null) return saved
        // Backward compatibility for existing upgraded users who already signed into Jellyfin
        return if (loadSession() != null) AppSourceMode.JELLYFIN else null
    }

    fun saveSourceMode(mode: AppSourceMode) {
        prefs.edit().putString(KEY_SOURCE_MODE, mode.key).apply()
    }

    fun clearSourceMode() {
        prefs.edit().remove(KEY_SOURCE_MODE).apply()
    }

    // --- Multi-Server & Multi-Profile Jellyfin sessions ---

    fun loadSavedSessions(): List<ServerSession> {
        val raw = prefs.getString(KEY_SAVED_SESSIONS, null)
        val parsed = if (!raw.isNullOrBlank()) {
            runCatching {
                val type = object : TypeToken<List<ServerSession>>() {}.type
                (gson.fromJson<List<ServerSession>>(raw, type) ?: emptyList()).map { s ->
                    s.copy(
                        primaryServerUrl = s.primaryServerUrl.orEmpty(),
                        lanServerUrl = s.lanServerUrl.orEmpty(),
                        tailscaleServerUrl = s.tailscaleServerUrl.orEmpty()
                    )
                }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        if (parsed.isNotEmpty()) return parsed

        // Seamless one-time migration for upgraded users with a single legacy session
        val legacy = loadLegacyActiveSession()
        if (legacy != null) {
            val migrated = listOf(legacy)
            prefs.edit()
                .putString(KEY_SAVED_SESSIONS, gson.toJson(migrated))
                .putString(KEY_ACTIVE_PROFILE_KEY, legacy.profileKey)
                .apply()
            return migrated
        }
        return emptyList()
    }

    private fun loadLegacyActiveSession(): ServerSession? {
        val serverUrl = prefs.getString(KEY_SERVER_URL, null)
        val userId = prefs.getString(KEY_USER_ID, null)
        val accessToken = prefs.getString(KEY_ACCESS_TOKEN, null)
        if (serverUrl.isNullOrBlank() || userId.isNullOrBlank() || accessToken.isNullOrBlank()) {
            return null
        }
        return ServerSession(
            serverUrl = serverUrl,
            serverName = prefs.getString(KEY_SERVER_NAME, "Jellyfin") ?: "Jellyfin",
            userId = userId,
            username = prefs.getString(KEY_USERNAME, "User") ?: "User",
            accessToken = accessToken,
            deviceId = getOrCreateDeviceId()
        )
    }

    private fun writeActiveSessionFields(session: ServerSession?) {
        val editor = prefs.edit()
        if (session == null) {
            editor
                .remove(KEY_SERVER_URL)
                .remove(KEY_SERVER_NAME)
                .remove(KEY_USER_ID)
                .remove(KEY_USERNAME)
                .remove(KEY_ACCESS_TOKEN)
                .remove(KEY_ACTIVE_PROFILE_KEY)
        } else {
            editor
                .putString(KEY_SERVER_URL, session.serverUrl)
                .putString(KEY_SERVER_NAME, session.serverName)
                .putString(KEY_USER_ID, session.userId)
                .putString(KEY_USERNAME, session.username)
                .putString(KEY_ACCESS_TOKEN, session.accessToken)
                .putString(KEY_DEVICE_ID, session.deviceId)
                .putString(KEY_LAST_URL, session.serverUrl)
                .putString(KEY_LAST_USER, session.username)
                .putString(KEY_ACTIVE_PROFILE_KEY, session.profileKey)
        }
        editor.apply()
    }

    fun saveSession(session: ServerSession) {
        val existing = loadSavedSessions().filterNot { it.profileKey == session.profileKey }
        val updated = existing + session
        prefs.edit().putString(KEY_SAVED_SESSIONS, gson.toJson(updated)).apply()
        writeActiveSessionFields(session)
    }

    fun loadSession(): ServerSession? {
        val saved = loadSavedSessions()
        val activeKey = prefs.getString(KEY_ACTIVE_PROFILE_KEY, null)
        if (!activeKey.isNullOrBlank()) {
            saved.firstOrNull { it.profileKey == activeKey }?.let { return it }
        }
        return loadLegacyActiveSession() ?: saved.firstOrNull()
    }

    fun switchActiveSession(profileKey: String): ServerSession? {
        val target = loadSavedSessions().firstOrNull { it.profileKey == profileKey } ?: return null
        writeActiveSessionFields(target)
        return target
    }

    fun removeSavedSession(profileKey: String): ServerSession? {
        val remaining = loadSavedSessions().filterNot { it.profileKey == profileKey }
        prefs.edit().putString(KEY_SAVED_SESSIONS, gson.toJson(remaining)).apply()
        val currentActiveKey = prefs.getString(KEY_ACTIVE_PROFILE_KEY, null)
        return if (currentActiveKey == profileKey) {
            val next = remaining.firstOrNull()
            writeActiveSessionFields(next)
            next
        } else {
            loadSession()
        }
    }

    fun clearSession() {
        val active = loadSession()
        if (active != null) {
            removeSavedSession(active.profileKey)
        } else {
            writeActiveSessionFields(null)
        }
    }

    fun saveRestoredSessions(incoming: List<ServerSession>): List<ServerSession> {
        if (incoming.isEmpty()) return loadSavedSessions()
        val merged = loadSavedSessions().toMutableList()
        for (sess in incoming) {
            val idx = merged.indexOfFirst { it.profileKey == sess.profileKey }
            if (idx >= 0) {
                merged[idx] = sess
            } else {
                merged.add(sess)
            }
        }
        prefs.edit().putString(KEY_SAVED_SESSIONS, gson.toJson(merged)).apply()
        if (loadSession() == null && merged.isNotEmpty()) {
            writeActiveSessionFields(merged.first())
        }
        return merged
    }

    fun saveLastServerHints(serverUrl: String, username: String) {
        val editor = prefs.edit()
        if (serverUrl.isNotBlank()) editor.putString(KEY_LAST_URL, serverUrl.trim())
        if (username.isNotBlank()) editor.putString(KEY_LAST_USER, username.trim())
        editor.apply()
    }

    fun getLastServerUrl(): String = prefs.getString(KEY_LAST_URL, "") ?: ""

    fun getLastUsername(): String = prefs.getString(KEY_LAST_USER, "") ?: ""

    // --- Playback Preferences & Subtitle Styling ---

    fun loadPlaybackPreferences(): PlaybackPreferences {
        val raw = prefs.getString(KEY_PLAYBACK_PREFS, null) ?: return PlaybackPreferences()
        return runCatching {
            val loaded = gson.fromJson(raw, PlaybackPreferences::class.java) ?: return@runCatching PlaybackPreferences()
            // Guard against Gson leaving newly added String properties null when upgrading from older JSON
            loaded.copy(
                preferredAudioLanguage = loaded.preferredAudioLanguage.ifNullOrBlank("auto"),
                preferredSubtitleLanguage = loaded.preferredSubtitleLanguage.ifNullOrBlank("off"),
                subtitleColorKey = loaded.subtitleColorKey.ifNullOrBlank("white"),
                subtitleBgStyle = loaded.subtitleBgStyle.ifNullOrBlank("frosted"),
                subtitleFontKey = loaded.subtitleFontKey.ifNullOrBlank("bold_sans"),
                dolbyVisionFallbackMode = loaded.dolbyVisionFallbackMode.ifNullOrBlank("auto"),
                audioPassthroughMode = loaded.audioPassthroughMode.ifNullOrBlank("auto"),
                playerEngineMode = loaded.playerEngineMode.ifNullOrBlank("auto"),
                smbWatchSyncShareId = loaded.smbWatchSyncShareId.ifNullOrBlank(""),
                smbWatchSyncRelativePath = loaded.smbWatchSyncRelativePath.ifNullOrBlank("notjustfin-watch-sync.json")
            )
        }.getOrDefault(PlaybackPreferences())
    }

    private fun String?.ifNullOrBlank(fallback: String): String =
        if (this.isNullOrBlank()) fallback else this

    fun savePlaybackPreferences(playbackPrefs: PlaybackPreferences) {
        prefs.edit().putString(KEY_PLAYBACK_PREFS, gson.toJson(playbackPrefs)).apply()
    }

    // --- Encrypted SMB share credentials ---

    fun loadSmbShares(): List<SmbShareConfig> {
        val raw = prefs.getString(KEY_SMB_SHARES, null) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<SmbShareConfig>>() {}.type
            gson.fromJson<List<SmbShareConfig>>(raw, type) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun saveSmbShares(shares: List<SmbShareConfig>) {
        prefs.edit().putString(KEY_SMB_SHARES, gson.toJson(shares)).apply()
    }

    fun upsertSmbShare(share: SmbShareConfig): List<SmbShareConfig> {
        val updated = loadSmbShares().filterNot { it.id == share.id } + share
        saveSmbShares(updated)
        return updated
    }

    fun removeSmbShare(shareId: String): List<SmbShareConfig> {
        val updated = loadSmbShares().filterNot { it.id == shareId }
        saveSmbShares(updated)
        return updated
    }

    // --- Per-Series Audio & Subtitle Track Memory ---

    fun loadSeriesTrackPreferences(): Map<String, SeriesTrackPreference> {
        val raw = prefs.getString(KEY_SERIES_TRACK_PREFS, null) ?: return emptyMap()
        return runCatching {
            val type = object : TypeToken<Map<String, SeriesTrackPreference>>() {}.type
            gson.fromJson<Map<String, SeriesTrackPreference>>(raw, type) ?: emptyMap()
        }.getOrDefault(emptyMap())
    }

    fun saveSeriesTrackPreferences(map: Map<String, SeriesTrackPreference>) {
        // Cap stored entries to keep encrypted SharedPreferences compact
        val trimmed = if (map.size > 120) {
            map.entries
                .sortedByDescending { it.value.updatedMs }
                .take(120)
                .associate { it.key to it.value }
        } else {
            map
        }
        prefs.edit().putString(KEY_SERIES_TRACK_PREFS, gson.toJson(trimmed)).apply()
    }

    fun getSeriesTrackPreference(seriesKey: String): SeriesTrackPreference? {
        if (seriesKey.isBlank()) return null
        return loadSeriesTrackPreferences()[seriesKey]
    }

    fun updateSeriesTrackPreference(
        seriesKey: String,
        audioLanguage: String? = null,
        audioTitleHint: String? = null,
        subtitleLanguage: String? = null,
        subtitleTitleHint: String? = null
    ) {
        if (seriesKey.isBlank()) return
        val current = loadSeriesTrackPreferences().toMutableMap()
        val prev = current[seriesKey] ?: SeriesTrackPreference()
        val audioChanged = audioLanguage != null || audioTitleHint != null
        val subChanged = subtitleLanguage != null || subtitleTitleHint != null
        val nextAudioHint = if (audioChanged) audioTitleHint?.trim()?.takeIf { it.isNotBlank() } else prev.audioTitleHint
        val nextSubHint = when {
            subtitleLanguage == "off" -> null
            subChanged -> subtitleTitleHint?.trim()?.takeIf { it.isNotBlank() }
            else -> prev.subtitleTitleHint
        }
        current[seriesKey] = prev.copy(
            audioLanguage = audioLanguage ?: prev.audioLanguage,
            audioTitleHint = nextAudioHint,
            subtitleLanguage = subtitleLanguage ?: prev.subtitleLanguage,
            subtitleTitleHint = nextSubHint,
            updatedMs = System.currentTimeMillis()
        )
        saveSeriesTrackPreferences(current)
    }

    // --- Encrypted Trakt & Simkl Scrobble Credentials ---

    fun loadTraktSession(): ScrobbleServiceSession = loadScrobbleSession(KEY_TRAKT_SESSION)

    fun saveTraktSession(session: ScrobbleServiceSession) {
        prefs.edit().putString(KEY_TRAKT_SESSION, gson.toJson(session)).apply()
    }

    fun clearTraktSession() {
        val current = loadTraktSession()
        // Keep configured Client ID/Secret so users can re-pair quickly without retyping keys
        saveTraktSession(ScrobbleServiceSession(clientId = current.clientId, clientSecret = current.clientSecret))
    }

    fun loadSimklSession(): ScrobbleServiceSession = loadScrobbleSession(KEY_SIMKL_SESSION)

    fun saveSimklSession(session: ScrobbleServiceSession) {
        prefs.edit().putString(KEY_SIMKL_SESSION, gson.toJson(session)).apply()
    }

    fun clearSimklSession() {
        val current = loadSimklSession()
        saveSimklSession(ScrobbleServiceSession(clientId = current.clientId))
    }

    private fun loadScrobbleSession(key: String): ScrobbleServiceSession {
        val raw = prefs.getString(key, null) ?: return ScrobbleServiceSession()
        return runCatching {
            val loaded = gson.fromJson(raw, ScrobbleServiceSession::class.java) ?: ScrobbleServiceSession()
            loaded.copy(
                clientId = (loaded.clientId as String?).orEmpty(),
                clientSecret = (loaded.clientSecret as String?).orEmpty(),
                accessToken = (loaded.accessToken as String?).orEmpty(),
                refreshToken = (loaded.refreshToken as String?).orEmpty(),
                username = (loaded.username as String?).orEmpty()
            )
        }.getOrDefault(ScrobbleServiceSession())
    }

    companion object {
        private const val KEY_SOURCE_MODE = "app_source_mode"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_SERVER_NAME = "server_name"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USERNAME = "username"
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_LAST_URL = "last_url"
        private const val KEY_LAST_USER = "last_user"
        private const val KEY_SMB_SHARES = "smb_shares_json"
        private const val KEY_SAVED_SESSIONS = "saved_jellyfin_sessions_json"
        private const val KEY_ACTIVE_PROFILE_KEY = "active_jellyfin_profile_key"
        private const val KEY_PLAYBACK_PREFS = "playback_preferences_json"
        private const val KEY_SERIES_TRACK_PREFS = "series_track_preferences_json"
        private const val KEY_TRAKT_SESSION = "trakt_scrobble_session_json"
        private const val KEY_SIMKL_SESSION = "simkl_scrobble_session_json"
    }
}
