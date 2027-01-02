package com.notjustfin.android.data

import com.notjustfin.android.BuildConfig
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

interface JellyfinService {
    @GET("System/Info/Public")
    suspend fun getPublicInfo(
        @Header("Authorization") authHeader: String
    ): PublicSystemInfo

    @POST("Users/AuthenticateByName")
    suspend fun authenticateByName(
        @Header("Authorization") authHeader: String,
        @Body body: AuthRequest
    ): AuthResponse

    @POST("QuickConnect/Initiate")
    suspend fun initiateQuickConnect(
        @Header("Authorization") authHeader: String
    ): QuickConnectResult

    @GET("QuickConnect/Connect")
    suspend fun checkQuickConnect(
        @Header("Authorization") authHeader: String,
        @Query("secret") secret: String
    ): QuickConnectResult

    @POST("Users/AuthenticateWithQuickConnect")
    suspend fun authenticateQuickConnect(
        @Header("Authorization") authHeader: String,
        @Body body: QuickConnectAuthRequest
    ): AuthResponse

    @GET("Users/{userId}/Items/Resume")
    suspend fun getResumeItems(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String,
        @Query("Limit") limit: Int = 15,
        @Query("MediaTypes") mediaTypes: String = "Video",
        @Query("Fields") fields: String = "Overview,Genres,MediaSources,Chapters"
    ): ItemsResponse

    @GET("Shows/NextUp")
    suspend fun getNextUpItems(
        @Header("Authorization") authHeader: String,
        @Query("UserId") userId: String,
        @Query("Limit") limit: Int = 15,
        @Query("Fields") fields: String = "Overview,Genres,MediaSources,Chapters"
    ): ItemsResponse

    @GET("Users/{userId}/Items")
    suspend fun getLibraryItems(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String,
        @Query("Recursive") recursive: Boolean = true,
        @Query("IncludeItemTypes") includeItemTypes: String = "Movie,Series",
        @Query("SortBy") sortBy: String = "DateCreated",
        @Query("SortOrder") sortOrder: String = "Descending",
        @Query("SearchTerm") searchTerm: String? = null,
        @Query("Limit") limit: Int = 120,
        @Query("Fields") fields: String = "Overview,Genres,MediaSources,Chapters,People,Taglines,DateCreated,ProviderIds"
    ): ItemsResponse

    @GET("Users/{userId}/Items")
    suspend fun getCollections(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String,
        @Query("Recursive") recursive: Boolean = true,
        @Query("IncludeItemTypes") includeItemTypes: String = "BoxSet",
        @Query("SortBy") sortBy: String = "SortName",
        @Query("SortOrder") sortOrder: String = "Ascending",
        @Query("Limit") limit: Int = 60,
        @Query("Fields") fields: String = "Overview,Genres,DateCreated,ChildCount,ImageTags"
    ): ItemsResponse

    @GET("Users/{userId}/Items")
    suspend fun getCollectionItems(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String,
        @Query("ParentId") parentId: String,
        @Query("SortBy") sortBy: String = "PremiereDate,ProductionYear,SortName",
        @Query("SortOrder") sortOrder: String = "Ascending",
        @Query("Limit") limit: Int = 100,
        @Query("Fields") fields: String = "Overview,Genres,MediaSources,Chapters,People,Taglines,DateCreated"
    ): ItemsResponse

    @GET("MediaSegments/{itemId}")
    suspend fun getMediaSegments(
        @Header("Authorization") authHeader: String,
        @Path("itemId") itemId: String
    ): MediaSegmentsResponse

    @GET("Users/{userId}/Items/{itemId}")
    suspend fun getItemDetail(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String,
        @Path("itemId") itemId: String,
        @Query("Fields") fields: String = "Overview,Genres,MediaSources,Chapters,People,Taglines,Trickplay,ProviderIds"
    ): JellyfinItem

    @GET("Shows/{seriesId}/Seasons")
    suspend fun getSeriesSeasons(
        @Header("Authorization") authHeader: String,
        @Path("seriesId") seriesId: String,
        @Query("UserId") userId: String,
        @Query("Fields") fields: String = "Overview,ImageTags"
    ): ItemsResponse

    @GET("Shows/{seriesId}/Episodes")
    suspend fun getSeriesEpisodes(
        @Header("Authorization") authHeader: String,
        @Path("seriesId") seriesId: String,
        @Query("UserId") userId: String,
        @Query("SeasonId") seasonId: String? = null,
        @Query("Fields") fields: String = "Overview,MediaSources,Chapters,Genres,ImageTags,ProviderIds"
    ): ItemsResponse

    @POST("Users/{userId}/FavoriteItems/{itemId}")
    suspend fun addFavorite(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String,
        @Path("itemId") itemId: String
    )

    @DELETE("Users/{userId}/FavoriteItems/{itemId}")
    suspend fun removeFavorite(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String,
        @Path("itemId") itemId: String
    )

    @POST("Users/{userId}/PlayedItems/{itemId}")
    suspend fun markPlayed(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String,
        @Path("itemId") itemId: String
    )

    @DELETE("Users/{userId}/PlayedItems/{itemId}")
    suspend fun markUnplayed(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String,
        @Path("itemId") itemId: String
    )

    @POST("Items/{itemId}/PlaybackInfo")
    suspend fun getPlaybackInfo(
        @Header("Authorization") authHeader: String,
        @Path("itemId") itemId: String,
        @Query("UserId") userId: String,
        @Body body: PlaybackInfoRequest
    ): PlaybackInfoResponse

    @POST("Sessions/Playing")
    suspend fun reportPlaybackStart(
        @Header("Authorization") authHeader: String,
        @Body payload: PlaybackProgressPayload
    )

    @POST("Sessions/Playing/Progress")
    suspend fun reportPlaybackProgress(
        @Header("Authorization") authHeader: String,
        @Body payload: PlaybackProgressPayload
    )

    @POST("Sessions/Playing/Stopped")
    suspend fun reportPlaybackStopped(
        @Header("Authorization") authHeader: String,
        @Body payload: PlaybackProgressPayload
    )

    @GET("Items/{itemId}/Similar")
    suspend fun getSimilarItems(
        @Header("Authorization") authHeader: String,
        @Path("itemId") itemId: String,
        @Query("UserId") userId: String,
        @Query("Limit") limit: Int = 16,
        @Query("Fields") fields: String = "Overview,Genres,MediaSources,ImageTags,People"
    ): ItemsResponse

    @GET("Users/{userId}/Items")
    suspend fun getItemsByPerson(
        @Header("Authorization") authHeader: String,
        @Path("userId") userId: String,
        @Query("PersonIds") personIds: String? = null,
        @Query("Person") person: String? = null,
        @Query("IncludeItemTypes") includeItemTypes: String = "Movie,Series",
        @Query("Recursive") recursive: Boolean = true,
        @Query("SortBy") sortBy: String = "ProductionYear,SortName",
        @Query("SortOrder") sortOrder: String = "Descending",
        @Query("Limit") limit: Int = 30,
        @Query("Fields") fields: String = "Overview,Genres,MediaSources,ImageTags"
    ): ItemsResponse

    // --- Remote Subtitle Search (OpenSubtitles / Jellyfin Plugins) ---

    @GET("Items/{itemId}/RemoteSearch/Subtitles/{language}")
    suspend fun searchRemoteSubtitles(
        @Header("Authorization") authHeader: String,
        @Path("itemId") itemId: String,
        @Path("language") language: String,
        @Query("isPerfectMatch") isPerfectMatch: Boolean? = null
    ): List<RemoteSubtitleInfo>

    @POST("Items/{itemId}/RemoteSearch/Subtitles/{subtitleId}")
    suspend fun downloadRemoteSubtitle(
        @Header("Authorization") authHeader: String,
        @Path("itemId") itemId: String,
        @Path("subtitleId") subtitleId: String
    )

    // --- Jellyfin 10.9+ SyncPlay Watch Together ---

    @GET("SyncPlay/List")
    suspend fun getSyncPlayGroups(
        @Header("Authorization") authHeader: String
    ): List<SyncPlayGroupInfo>

    @POST("SyncPlay/New")
    suspend fun createSyncPlayGroup(
        @Header("Authorization") authHeader: String,
        @Body body: SyncPlayCreateGroupRequest
    )

    @POST("SyncPlay/Join")
    suspend fun joinSyncPlayGroup(
        @Header("Authorization") authHeader: String,
        @Body body: SyncPlayJoinGroupRequest
    )

    @POST("SyncPlay/Leave")
    suspend fun leaveSyncPlayGroup(
        @Header("Authorization") authHeader: String
    )

    @POST("SyncPlay/SetNewQueue")
    suspend fun setSyncPlayQueue(
        @Header("Authorization") authHeader: String,
        @Body body: SyncPlayPlayRequest
    )

    @POST("SyncPlay/Pause")
    suspend fun pauseSyncPlay(
        @Header("Authorization") authHeader: String
    )

    @POST("SyncPlay/Unpause")
    suspend fun unpauseSyncPlay(
        @Header("Authorization") authHeader: String
    )

    @POST("SyncPlay/Seek")
    suspend fun seekSyncPlay(
        @Header("Authorization") authHeader: String,
        @Body body: SyncPlaySeekRequest
    )

    @POST("SyncPlay/Buffering")
    suspend fun reportSyncPlayBuffering(
        @Header("Authorization") authHeader: String,
        @Body body: SyncPlayBufferingRequest
    )

    @POST("SyncPlay/Ready")
    suspend fun reportSyncPlayReady(
        @Header("Authorization") authHeader: String,
        @Body body: SyncPlayReadyRequest
    )

    @POST("SyncPlay/Ping")
    suspend fun pingSyncPlay(
        @Header("Authorization") authHeader: String,
        @Body body: SyncPlayPingRequest
    )
}

data class ResolvedJellyfinStream(
    val url: String,
    val playSessionId: String?,
    val mediaSourceId: String,
    val isTranscoded: Boolean
)

object JellyfinClient {

    /**
     * Single shared OkHttpClient pooling sockets and dispatcher threads across API calls,
     * ExoPlayer HTTP streaming, and offline downloads (derived via [newHttpClientBuilder]).
     */
    val sharedOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val serviceCache = ConcurrentHashMap<String, JellyfinService>()

    fun newHttpClientBuilder(): OkHttpClient.Builder = sharedOkHttpClient.newBuilder()

    internal fun encodeQueryParam(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "http://$trimmed"
        }
        val uri = runCatching { URI(withScheme) }.getOrNull()
        val scheme = uri?.scheme?.lowercase()
        require(scheme == "http" || scheme == "https") {
            "Only http:// and https:// server addresses are supported."
        }
        return withScheme
    }

    fun authHeader(deviceId: String, token: String? = null): String {
        return buildString {
            append("""MediaBrowser Client="NotJustFin Android", Device="Android", DeviceId="$deviceId", Version="${BuildConfig.VERSION_NAME}"""")
            if (!token.isNullOrBlank()) {
                append(""", Token="$token"""")
            }
        }
    }

    fun createService(serverUrl: String): JellyfinService {
        val normalized = normalizeUrl(serverUrl) + "/"
        return serviceCache.computeIfAbsent(normalized) { baseUrl ->
            Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(sharedOkHttpClient)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(JellyfinService::class.java)
        }
    }

    fun posterUrl(session: ServerSession, item: JellyfinItem): String {
        val encodedToken = encodeQueryParam(session.accessToken)
        return "${session.serverUrl}/Items/${item.id}/Images/Primary?fillHeight=640&quality=90&api_key=$encodedToken"
    }

    fun backdropUrl(session: ServerSession, item: JellyfinItem): String {
        val encodedToken = encodeQueryParam(session.accessToken)
        return when {
            !item.backdropImageTags.isNullOrEmpty() ->
                "${session.serverUrl}/Items/${item.id}/Images/Backdrop/0?fillWidth=1280&quality=88&api_key=$encodedToken"
            !item.parentBackdropItemId.isNullOrBlank() && !item.parentBackdropImageTags.isNullOrEmpty() ->
                "${session.serverUrl}/Items/${item.parentBackdropItemId}/Images/Backdrop/0?fillWidth=1280&quality=88&api_key=$encodedToken"
            else -> posterUrl(session, item)
        }
    }

    fun logoUrl(session: ServerSession, item: JellyfinItem): String {
        val encodedToken = encodeQueryParam(session.accessToken)
        return when {
            !item.imageTags?.get("Logo").isNullOrBlank() ->
                "${session.serverUrl}/Items/${item.id}/Images/Logo?maxWidth=480&quality=90&api_key=$encodedToken"
            !item.parentLogoItemId.isNullOrBlank() && !item.parentLogoImageTag.isNullOrBlank() ->
                "${session.serverUrl}/Items/${item.parentLogoItemId}/Images/Logo?maxWidth=480&quality=90&api_key=$encodedToken"
            else -> ""
        }
    }

    fun httpHeaders(session: ServerSession): Map<String, String> = mapOf(
        "Authorization" to authHeader(session.deviceId, session.accessToken),
        "X-Emby-Token" to session.accessToken
    )

    fun resolveServerPath(session: ServerSession, rawPathOrUrl: String): String {
        val base = session.serverUrl.trimEnd('/')
        val full = when {
            rawPathOrUrl.startsWith("http://", ignoreCase = true) ||
                rawPathOrUrl.startsWith("https://", ignoreCase = true) -> rawPathOrUrl
            rawPathOrUrl.startsWith("/") -> "$base$rawPathOrUrl"
            else -> "$base/$rawPathOrUrl"
        }
        return if (full.contains("api_key=", ignoreCase = true)) {
            full
        } else {
            val sep = if (full.contains("?")) "&" else "?"
            "$full${sep}api_key=${encodeQueryParam(session.accessToken)}"
        }
    }

    fun normalizeContainerExtension(rawContainer: String?): String? {
        if (rawContainer.isNullOrBlank()) return null
        val tokens = rawContainer
            .lowercase()
            .split(',', ';', ' ')
            .map { it.trim() }
            .filter { it.isNotBlank() }
        return when {
            tokens.any { it == "mkv" || it == "matroska" } -> "mkv"
            tokens.any { it == "mp4" || it == "m4v" } -> "mp4"
            tokens.any { it == "webm" } -> "webm"
            tokens.any { it == "ts" || it == "mpegts" || it == "m2ts" } -> "ts"
            tokens.any { it == "avi" } -> "avi"
            tokens.any { it == "mov" } -> "mov"
            tokens.any { it == "flv" } -> "flv"
            tokens.any { it == "wmv" || it == "asf" } -> "wmv"
            else -> tokens.firstOrNull { it.matches(Regex("^[a-z0-9]{2,5}$")) }
        }
    }

    /**
     * Returns an ordered list of zero-transcoding Direct Play URLs (label -> URL):
     * 0: Universal Jellyfin static stream (/Videos/{id}/stream?static=true)
     * 1: Normalized container static stream (/Videos/{id}/stream.{ext}?static=true)
     * 2: Raw physical file download endpoint (/Items/{id}/Download)
     */
    fun directStreamUrls(session: ServerSession, item: JellyfinItem): List<Pair<String, String>> {
        val source = item.primaryMediaSource
        val sourceId = encodeQueryParam(source?.id?.takeIf { it.isNotBlank() } ?: item.id)
        val encodedToken = encodeQueryParam(session.accessToken)
        val encodedDevice = encodeQueryParam(session.deviceId)
        val ext = normalizeContainerExtension(source?.container)

        val list = mutableListOf<Pair<String, String>>()
        list += "Static Stream" to "${session.serverUrl}/Videos/${item.id}/stream?static=true&MediaSourceId=$sourceId&DeviceId=$encodedDevice&api_key=$encodedToken"
        if (ext != null) {
            list += "Direct ${ext.uppercase()}" to "${session.serverUrl}/Videos/${item.id}/stream.$ext?static=true&MediaSourceId=$sourceId&DeviceId=$encodedDevice&api_key=$encodedToken"
        }
        list += "Raw File" to itemDownloadUrl(session, item)
        return list.distinctBy { it.second }
    }

    fun directStreamUrl(session: ServerSession, item: JellyfinItem): String {
        return directStreamUrls(session, item).first().second
    }

    fun itemDownloadUrl(session: ServerSession, item: JellyfinItem): String {
        val encodedToken = encodeQueryParam(session.accessToken)
        return "${session.serverUrl}/Items/${item.id}/Download?api_key=$encodedToken"
    }

    fun hlsStreamUrl(
        session: ServerSession,
        item: JellyfinItem,
        maxBitrate: Int = 14_000_000,
        audioStreamIndex: Int? = null,
        playSessionId: String = UUID.randomUUID().toString().replace("-", "")
    ): String {
        val sourceId = encodeQueryParam(item.primaryMediaSource?.id?.takeIf { it.isNotBlank() } ?: item.id)
        val encodedToken = encodeQueryParam(session.accessToken)
        val encodedDevice = encodeQueryParam(session.deviceId)
        val audioParam = if (audioStreamIndex != null) "&AudioStreamIndex=$audioStreamIndex" else ""
        return "${session.serverUrl}/Videos/${item.id}/master.m3u8?MediaSourceId=$sourceId&PlaySessionId=$playSessionId&VideoCodec=h264&AudioCodec=aac,mp3&TranscodingMaxAudioChannels=6&SegmentContainer=ts&VideoBitrate=$maxBitrate&AudioBitrate=384000&DeviceId=$encodedDevice$audioParam&api_key=$encodedToken"
    }

    /**
     * Negotiates an official Jellyfin HLS transcoding session via POST /Items/{itemId}/PlaybackInfo
     * so Jellyfin 10.9/10.10/10.11 returns a validated PlaySessionId and server-built TranscodingUrl.
     */
    suspend fun requestHlsPlayback(
        session: ServerSession,
        item: JellyfinItem,
        maxBitrate: Int = 14_000_000,
        audioStreamIndex: Int? = null
    ): ResolvedJellyfinStream {
        val preferredSourceId = item.primaryMediaSource?.id?.takeIf { it.isNotBlank() } ?: item.id
        val fallbackSessionId = UUID.randomUUID().toString().replace("-", "")
        val service = createService(session.serverUrl)
        val auth = authHeader(session.deviceId, session.accessToken)

        val request = PlaybackInfoRequest(
            userId = session.userId,
            maxStreamingBitrate = maxBitrate,
            mediaSourceId = preferredSourceId,
            audioStreamIndex = audioStreamIndex,
            enableDirectPlay = false,
            enableDirectStream = false,
            enableTranscoding = true,
            allowVideoStreamCopy = true,
            allowAudioStreamCopy = true,
            autoOpenLiveStream = false,
            deviceProfile = DeviceProfileRequest(
                name = "NotJustFin Android",
                maxStreamingBitrate = maxBitrate,
                maxStaticBitrate = maxBitrate,
                directPlayProfiles = emptyList(),
                transcodingProfiles = listOf(
                    TranscodingProfileRequest(
                        container = "ts",
                        type = "Video",
                        videoCodec = "h264,hevc",
                        audioCodec = "aac,mp3",
                        protocol = "hls",
                        context = "Streaming",
                        maxAudioChannels = "6",
                        minSegments = 1,
                        breakOnNonKeyFrames = true
                    ),
                    TranscodingProfileRequest(
                        container = "mp4",
                        type = "Video",
                        videoCodec = "h264,hevc",
                        audioCodec = "aac",
                        protocol = "hls",
                        context = "Streaming",
                        maxAudioChannels = "6",
                        minSegments = 1,
                        breakOnNonKeyFrames = true
                    )
                ),
                subtitleProfiles = listOf(
                    SubtitleProfileRequest(format = "vtt", method = "External"),
                    SubtitleProfileRequest(format = "srt", method = "External"),
                    SubtitleProfileRequest(format = "ass", method = "External"),
                    SubtitleProfileRequest(format = "ssa", method = "External")
                )
            )
        )

        val negotiated = runCatching {
            service.getPlaybackInfo(auth, item.id, session.userId, request)
        }.getOrNull()

        val matchedSource = negotiated?.mediaSources?.firstOrNull { it.id == preferredSourceId }
            ?: negotiated?.mediaSources?.firstOrNull()
        val transcodingPath = matchedSource?.transcodingUrl?.takeIf { it.isNotBlank() }
        val resolvedSourceId = matchedSource?.id?.takeIf { it.isNotBlank() } ?: preferredSourceId
        val resolvedSessionId = negotiated?.playSessionId?.takeIf { it.isNotBlank() } ?: fallbackSessionId

        val resolvedUrl = if (transcodingPath != null) {
            resolveServerPath(session, transcodingPath)
        } else {
            hlsStreamUrl(
                session = session,
                item = item,
                maxBitrate = maxBitrate,
                audioStreamIndex = audioStreamIndex,
                playSessionId = resolvedSessionId
            )
        }

        return ResolvedJellyfinStream(
            url = resolvedUrl,
            playSessionId = resolvedSessionId,
            mediaSourceId = resolvedSourceId,
            isTranscoded = true
        )
    }

    fun subtitleVttUrl(
        session: ServerSession,
        item: JellyfinItem,
        subtitleIndex: Int
    ): String {
        val sourceId = encodeQueryParam(item.primaryMediaSource?.id?.takeIf { it.isNotBlank() } ?: item.id)
        val encodedToken = encodeQueryParam(session.accessToken)
        return "${session.serverUrl}/Videos/${item.id}/$sourceId/Subtitles/$subtitleIndex/Stream.vtt?api_key=$encodedToken"
    }

    fun trickplayTileUrl(
        session: ServerSession,
        itemId: String,
        mediaSourceId: String?,
        width: Int,
        tileIndex: Int
    ): String {
        val encodedToken = encodeQueryParam(session.accessToken)
        val sourceParam = if (!mediaSourceId.isNullOrBlank()) {
            "mediaSourceId=${encodeQueryParam(mediaSourceId)}&"
        } else {
            ""
        }
        return "${session.serverUrl}/Videos/$itemId/Trickplay/$width/$tileIndex.jpg?${sourceParam}api_key=$encodedToken"
    }
}
