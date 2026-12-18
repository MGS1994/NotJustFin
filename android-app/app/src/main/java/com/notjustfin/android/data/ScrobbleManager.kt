package com.notjustfin.android.data

import com.notjustfin.android.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class DeviceCodePrompt(
    val deviceCode: String,
    val userCode: String,
    val verificationUrl: String,
    val expiresInSec: Int,
    val intervalSec: Int
)

sealed interface DevicePollOutcome {
    data object Pending : DevicePollOutcome
    data object SlowDown : DevicePollOutcome
    data class Success(val session: ScrobbleServiceSession) : DevicePollOutcome
    data class Failed(val message: String) : DevicePollOutcome
}

data class ScrobbleMediaIds(
    val isEpisode: Boolean,
    val title: String,
    val year: Int? = null,
    val seriesTitle: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val tmdbId: Int? = null,
    val imdbId: String? = null,
    val tvdbId: Int? = null
)

/**
 * Pure-Kotlin Trakt.tv and Simkl.com Device-Code OAuth & Scrobbling engine.
 * Reuses [JellyfinClient.sharedOkHttpClient] so zero extra thread/connection pools are created.
 */
object ScrobbleManager {

    private const val TRAKT_API = "https://api.trakt.tv"
    private const val SIMKL_API = "https://api.simkl.com"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val USER_AGENT = "NotJustFin/${BuildConfig.VERSION_NAME} (Android)"

    fun effectiveTraktClientId(saved: ScrobbleServiceSession): String =
        saved.clientId.trim().ifBlank { BuildConfig.TRAKT_CLIENT_ID.trim() }

    fun effectiveTraktClientSecret(saved: ScrobbleServiceSession): String =
        saved.clientSecret.trim().ifBlank { BuildConfig.TRAKT_CLIENT_SECRET.trim() }

    fun effectiveSimklClientId(saved: ScrobbleServiceSession): String =
        saved.clientId.trim().ifBlank { BuildConfig.SIMKL_CLIENT_ID.trim() }

    fun resolveExternalMediaIds(item: UnifiedMediaItem): ScrobbleMediaIds? {
        if (item.origin == MediaOrigin.EXTERNAL) return null
        val isEpisode = item.type.equals("Episode", ignoreCase = true) ||
            (item.seasonNumber != null && item.episodeNumber != null && !item.seriesName.isNullOrBlank())
        val jfProviders = item.jellyfinItem?.providerIds.orEmpty()
        val tmdb = jfProviders.entries.firstOrNull { it.key.equals("Tmdb", ignoreCase = true) }?.value
            ?.trim()?.toIntOrNull()
            ?: item.smbRecord?.tmdbId
        val imdb = jfProviders.entries.firstOrNull { it.key.equals("Imdb", ignoreCase = true) }?.value
            ?.trim()?.takeIf { it.isNotBlank() }
        val tvdb = jfProviders.entries.firstOrNull { it.key.equals("Tvdb", ignoreCase = true) }?.value
            ?.trim()?.toIntOrNull()
        val title = item.name.trim()
        if (title.isBlank()) return null

        return ScrobbleMediaIds(
            isEpisode = isEpisode,
            title = title,
            year = item.productionYear,
            seriesTitle = item.seriesName?.trim()?.takeIf { it.isNotBlank() },
            seasonNumber = item.seasonNumber,
            episodeNumber = item.episodeNumber,
            tmdbId = tmdb,
            imdbId = imdb,
            tvdbId = tvdb
        )
    }

    fun computeProgressPercent(positionMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L) return 0f
        return ((positionMs.toDouble() / durationMs.toDouble()) * 100.0)
            .toFloat()
            .coerceIn(0f, 100f)
    }

    fun buildTraktScrobblePayload(
        ids: ScrobbleMediaIds,
        progressPercent: Float
    ): JSONObject {
        val root = JSONObject()
        root.put("progress", progressPercent.coerceIn(0f, 100f).toDouble())
        root.put("app_version", BuildConfig.VERSION_NAME)

        val idsJson = JSONObject().apply {
            if (!ids.imdbId.isNullOrBlank()) put("imdb", ids.imdbId)
            if (ids.tmdbId != null && ids.tmdbId > 0) put("tmdb", ids.tmdbId)
            if (ids.tvdbId != null && ids.tvdbId > 0) put("tvdb", ids.tvdbId)
        }

        if (ids.isEpisode && ids.seasonNumber != null && ids.episodeNumber != null) {
            val showObj = JSONObject().apply {
                put("title", ids.seriesTitle ?: ids.title)
                if (ids.year != null && ids.year > 1880) put("year", ids.year)
                // For Jellyfin episodes, ProviderIds on the episode may hold episode-level tmdb/tvdb rather than show-level
                // so include show title + year cleanly and keep episode ids on the episode object.
            }
            val epObj = JSONObject().apply {
                put("season", ids.seasonNumber)
                put("number", ids.episodeNumber)
                if (idsJson.length() > 0) put("ids", idsJson)
            }
            root.put("show", showObj)
            root.put("episode", epObj)
        } else {
            val movieObj = JSONObject().apply {
                put("title", ids.title)
                if (ids.year != null && ids.year > 1880) put("year", ids.year)
                if (idsJson.length() > 0) put("ids", idsJson)
            }
            root.put("movie", movieObj)
        }
        return root
    }

    fun buildSimklScrobblePayload(
        ids: ScrobbleMediaIds,
        progressPercent: Float
    ): JSONObject {
        val root = JSONObject()
        root.put("progress", progressPercent.coerceIn(0f, 100f).toDouble())

        val idsJson = JSONObject().apply {
            if (!ids.imdbId.isNullOrBlank()) put("imdb", ids.imdbId)
            if (ids.tmdbId != null && ids.tmdbId > 0) put("tmdb", ids.tmdbId)
            if (ids.tvdbId != null && ids.tvdbId > 0) put("tvdb", ids.tvdbId)
        }

        if (ids.isEpisode && ids.seasonNumber != null && ids.episodeNumber != null) {
            val showObj = JSONObject().apply {
                put("title", ids.seriesTitle ?: ids.title)
                if (ids.year != null && ids.year > 1880) put("year", ids.year)
            }
            val epObj = JSONObject().apply {
                put("season", ids.seasonNumber)
                put("number", ids.episodeNumber)
                if (idsJson.length() > 0) put("ids", idsJson)
            }
            root.put("show", showObj)
            root.put("episode", epObj)
        } else {
            val movieObj = JSONObject().apply {
                put("title", ids.title)
                if (ids.year != null && ids.year > 1880) put("year", ids.year)
                if (idsJson.length() > 0) put("ids", idsJson)
            }
            root.put("movie", movieObj)
        }
        return root
    }

    // --- Trakt Device Code OAuth ---

    suspend fun requestTraktDeviceCode(clientId: String): Result<DeviceCodePrompt> =
        withContext(Dispatchers.IO) {
            val cid = clientId.trim()
            if (cid.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Enter your Trakt Client ID first."))
            }
            try {
                val body = JSONObject().put("client_id", cid).toString()
                    .toRequestBody(JSON_MEDIA_TYPE)
                val req = Request.Builder()
                    .url("$TRAKT_API/oauth/device/code")
                    .header("Content-Type", "application/json")
                    .header("User-Agent", USER_AGENT)
                    .post(body)
                    .build()
                JellyfinClient.sharedOkHttpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        error("Trakt returned HTTP ${resp.code}")
                    }
                    val json = JSONObject(raw)
                    Result.success(
                        DeviceCodePrompt(
                            deviceCode = json.getString("device_code"),
                            userCode = json.getString("user_code"),
                            verificationUrl = json.optString("verification_url", "https://trakt.tv/activate"),
                            expiresInSec = json.optInt("expires_in", 600).coerceAtLeast(30),
                            intervalSec = json.optInt("interval", 5).coerceAtLeast(2)
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }

    suspend fun pollTraktDeviceToken(
        clientId: String,
        clientSecret: String,
        deviceCode: String
    ): DevicePollOutcome = withContext(Dispatchers.IO) {
        val cid = clientId.trim()
        val csec = clientSecret.trim()
        try {
            val bodyJson = JSONObject()
                .put("code", deviceCode)
                .put("client_id", cid)
                .apply {
                    if (csec.isNotBlank()) put("client_secret", csec)
                }
            val req = Request.Builder()
                .url("$TRAKT_API/oauth/device/token")
                .header("Content-Type", "application/json")
                .header("User-Agent", USER_AGENT)
                .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            JellyfinClient.sharedOkHttpClient.newCall(req).execute().use { resp ->
                when (resp.code) {
                    200 -> {
                        val json = JSONObject(resp.body?.string().orEmpty())
                        val access = json.getString("access_token")
                        val refresh = json.optString("refresh_token", "")
                        val expiresInSec = json.optLong("expires_in", 7_776_000L)
                        val username = fetchTraktUsername(cid, access)
                        DevicePollOutcome.Success(
                            ScrobbleServiceSession(
                                clientId = cid,
                                clientSecret = csec,
                                accessToken = access,
                                refreshToken = refresh,
                                expiresAtMs = System.currentTimeMillis() + expiresInSec * 1000L,
                                username = username
                            )
                        )
                    }
                    400 -> DevicePollOutcome.Pending
                    429 -> DevicePollOutcome.SlowDown
                    404 -> DevicePollOutcome.Failed("Invalid Trakt pairing code.")
                    409 -> DevicePollOutcome.Failed("Code was already used.")
                    410 -> DevicePollOutcome.Failed("Pairing code expired. Request a new code.")
                    418 -> DevicePollOutcome.Failed("Authorization was denied on Trakt.")
                    else -> DevicePollOutcome.Failed("Trakt pairing failed (HTTP ${resp.code}).")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            DevicePollOutcome.Failed(t.message ?: "Network error polling Trakt.")
        }
    }

    private fun fetchTraktUsername(clientId: String, accessToken: String): String {
        return runCatching {
            val req = Request.Builder()
                .url("$TRAKT_API/users/settings")
                .header("Authorization", "Bearer $accessToken")
                .header("trakt-api-version", "2")
                .header("trakt-api-key", clientId)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            JellyfinClient.sharedOkHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use ""
                val json = JSONObject(resp.body?.string().orEmpty())
                json.optJSONObject("user")?.optString("username").orEmpty()
            }
        }.getOrDefault("")
    }

    private fun refreshTraktTokenIfNeeded(
        sessionManager: SessionManager,
        session: ScrobbleServiceSession
    ): ScrobbleServiceSession {
        val cid = effectiveTraktClientId(session)
        val csec = effectiveTraktClientSecret(session)
        if (cid.isBlank() || session.refreshToken.isBlank()) return session
        // Refresh proactively if within 12 hours of expiry
        if (session.expiresAtMs > System.currentTimeMillis() + 12 * 3_600_000L) return session

        return runCatching {
            val body = JSONObject()
                .put("refresh_token", session.refreshToken)
                .put("client_id", cid)
                .apply { if (csec.isNotBlank()) put("client_secret", csec) }
                .put("redirect_uri", "urn:ietf:wg:oauth:2.0:oob")
                .put("grant_type", "refresh_token")
                .toString()
                .toRequestBody(JSON_MEDIA_TYPE)
            val req = Request.Builder()
                .url("$TRAKT_API/oauth/token")
                .header("Content-Type", "application/json")
                .header("User-Agent", USER_AGENT)
                .post(body)
                .build()
            JellyfinClient.sharedOkHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use session
                val json = JSONObject(resp.body?.string().orEmpty())
                val updated = session.copy(
                    clientId = cid,
                    clientSecret = csec,
                    accessToken = json.optString("access_token", session.accessToken),
                    refreshToken = json.optString("refresh_token", session.refreshToken),
                    expiresAtMs = System.currentTimeMillis() + json.optLong("expires_in", 7_776_000L) * 1000L
                )
                sessionManager.saveTraktSession(updated)
                updated
            }
        }.getOrDefault(session)
    }

    // --- Simkl Device PIN OAuth ---

    suspend fun requestSimklPin(clientId: String): Result<DeviceCodePrompt> =
        withContext(Dispatchers.IO) {
            val cid = clientId.trim()
            if (cid.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Enter your Simkl Client ID first."))
            }
            try {
                val req = Request.Builder()
                    .url("$SIMKL_API/oauth/pin?client_id=${JellyfinClient.encodeQueryParam(cid)}")
                    .header("User-Agent", USER_AGENT)
                    .get()
                    .build()
                JellyfinClient.sharedOkHttpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        error("Simkl returned HTTP ${resp.code}")
                    }
                    val json = JSONObject(raw)
                    val code = json.getString("user_code")
                    Result.success(
                        DeviceCodePrompt(
                            deviceCode = code,
                            userCode = code,
                            verificationUrl = json.optString("verification_url", "https://simkl.com/pin"),
                            expiresInSec = json.optInt("expires_in", 900).coerceAtLeast(30),
                            intervalSec = json.optInt("interval", 5).coerceAtLeast(2)
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }

    suspend fun pollSimklPinToken(
        clientId: String,
        userCode: String
    ): DevicePollOutcome = withContext(Dispatchers.IO) {
        val cid = clientId.trim()
        try {
            val encodedCode = JellyfinClient.encodeQueryParam(userCode.trim())
            val req = Request.Builder()
                .url("$SIMKL_API/oauth/pin/$encodedCode?client_id=${JellyfinClient.encodeQueryParam(cid)}")
                .header("User-Agent", USER_AGENT)
                .get()
                .build()

            JellyfinClient.sharedOkHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@use DevicePollOutcome.Failed("Simkl pairing failed (HTTP ${resp.code}).")
                }
                val json = JSONObject(resp.body?.string().orEmpty())
                val status = json.optString("result", "")
                when {
                    status.equals("OK", ignoreCase = true) -> {
                        val access = json.optString("access_token", "")
                        if (access.isBlank()) {
                            return@use DevicePollOutcome.Failed("Simkl returned an empty token.")
                        }
                        val username = fetchSimklUsername(cid, access)
                        DevicePollOutcome.Success(
                            ScrobbleServiceSession(
                                clientId = cid,
                                accessToken = access,
                                username = username
                            )
                        )
                    }
                    json.optString("message", "").contains("Expired", ignoreCase = true) -> {
                        DevicePollOutcome.Failed("Simkl PIN expired. Request a new code.")
                    }
                    else -> DevicePollOutcome.Pending
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            DevicePollOutcome.Failed(t.message ?: "Network error polling Simkl.")
        }
    }

    private fun fetchSimklUsername(clientId: String, accessToken: String): String {
        return runCatching {
            val req = Request.Builder()
                .url("$SIMKL_API/users/settings")
                .header("Authorization", "Bearer $accessToken")
                .header("simkl-api-key", clientId)
                .header("User-Agent", USER_AGENT)
                .post("{}".toRequestBody(JSON_MEDIA_TYPE))
                .build()
            JellyfinClient.sharedOkHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use ""
                val json = JSONObject(resp.body?.string().orEmpty())
                json.optJSONObject("user")?.optString("name").orEmpty()
            }
        }.getOrDefault("")
    }

    // --- Live Playback Scrobbling (Trakt + Simkl) ---

    suspend fun scrobblePlaybackEvent(
        sessionManager: SessionManager,
        prefs: PlaybackPreferences,
        item: UnifiedMediaItem,
        action: String, // "start", "pause", or "stop"
        positionMs: Long,
        durationMs: Long
    ) = withContext(Dispatchers.IO) {
        if (item.origin == MediaOrigin.JELLYFIN && !prefs.scrobbleJellyfinEnabled) return@withContext
        if ((item.origin == MediaOrigin.SMB || item.origin == MediaOrigin.OFFLINE) && !prefs.scrobbleSmbEnabled) return@withContext
        if (item.origin == MediaOrigin.EXTERNAL) return@withContext

        val ids = resolveExternalMediaIds(item) ?: return@withContext
        val progress = computeProgressPercent(positionMs, durationMs)
        val safeAction = when (action.lowercase()) {
            "start" -> "start"
            "pause" -> "pause"
            else -> "stop"
        }

        // Trakt scrobble
        val rawTrakt = sessionManager.loadTraktSession()
        val traktCid = effectiveTraktClientId(rawTrakt)
        if (rawTrakt.accessToken.isNotBlank() && traktCid.isNotBlank()) {
            val trakt = refreshTraktTokenIfNeeded(sessionManager, rawTrakt)
            runCatching {
                val payload = buildTraktScrobblePayload(ids, progress).toString()
                    .toRequestBody(JSON_MEDIA_TYPE)
                val req = Request.Builder()
                    .url("$TRAKT_API/scrobble/$safeAction")
                    .header("Authorization", "Bearer ${trakt.accessToken}")
                    .header("trakt-api-version", "2")
                    .header("trakt-api-key", traktCid)
                    .header("Content-Type", "application/json")
                    .header("User-Agent", USER_AGENT)
                    .post(payload)
                    .build()
                JellyfinClient.sharedOkHttpClient.newCall(req).execute().close()
            }
        }

        // Simkl scrobble
        val simkl = sessionManager.loadSimklSession()
        val simklCid = effectiveSimklClientId(simkl)
        if (simkl.accessToken.isNotBlank() && simklCid.isNotBlank()) {
            runCatching {
                val payload = buildSimklScrobblePayload(ids, progress).toString()
                    .toRequestBody(JSON_MEDIA_TYPE)
                val req = Request.Builder()
                    .url("$SIMKL_API/scrobble/$safeAction")
                    .header("Authorization", "Bearer ${simkl.accessToken}")
                    .header("simkl-api-key", simklCid)
                    .header("Content-Type", "application/json")
                    .header("User-Agent", USER_AGENT)
                    .post(payload)
                    .build()
                JellyfinClient.sharedOkHttpClient.newCall(req).execute().close()
            }
        }
    }
}
