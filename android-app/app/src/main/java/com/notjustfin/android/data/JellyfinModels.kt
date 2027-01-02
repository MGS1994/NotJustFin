package com.notjustfin.android.data

import com.google.gson.annotations.SerializedName

data class PublicSystemInfo(
    @SerializedName("ServerName") private val rawServerName: String? = null,
    @SerializedName("Version") private val rawVersion: String? = null,
    @SerializedName("Id") private val rawId: String? = null
) {
    val serverName: String get() = rawServerName?.takeIf { it.isNotBlank() } ?: "Jellyfin Server"
    val version: String get() = rawVersion?.takeIf { it.isNotBlank() } ?: "10.x"
    val id: String get() = rawId.orEmpty()
}

data class AuthRequest(
    @SerializedName("Username") val username: String,
    @SerializedName("Pw") val password: String
)

data class AuthResponse(
    @SerializedName("AccessToken") val accessToken: String,
    @SerializedName("User") val user: JellyfinUser
)

data class JellyfinUser(
    @SerializedName("Id") val id: String,
    @SerializedName("Name") val name: String
)

data class QuickConnectResult(
    @SerializedName("Secret") private val rawSecret: String? = null,
    @SerializedName("Code") private val rawCode: String? = null,
    @SerializedName("Authenticated") val authenticated: Boolean = false
) {
    val secret: String get() = rawSecret.orEmpty()
    val code: String get() = rawCode.orEmpty()
}

data class QuickConnectAuthRequest(
    @SerializedName("Secret") val secret: String
)

data class ItemsResponse(
    @SerializedName("Items") private val rawItems: List<JellyfinItem>? = null
) {
    val items: List<JellyfinItem> get() = rawItems.orEmpty()
}

data class MediaSourceInfo(
    @SerializedName("Id") private val rawId: String? = null,
    @SerializedName("Bitrate") val bitrate: Long? = null,
    @SerializedName("Container") val container: String? = null,
    @SerializedName("Size") val size: Long? = null,
    @SerializedName("TranscodingUrl") val transcodingUrl: String? = null,
    @SerializedName("DirectStreamUrl") val directStreamUrl: String? = null,
    @SerializedName("SupportsDirectPlay") val supportsDirectPlay: Boolean = true,
    @SerializedName("SupportsDirectStream") val supportsDirectStream: Boolean = true,
    @SerializedName("SupportsTranscoding") val supportsTranscoding: Boolean = true,
    @SerializedName("MediaStreams") private val rawMediaStreams: List<MediaStreamInfo>? = null
) {
    val id: String get() = rawId.orEmpty()
    val mediaStreams: List<MediaStreamInfo> get() = rawMediaStreams.orEmpty()
}

data class MediaStreamInfo(
    @SerializedName("Index") val index: Int = 0,
    @SerializedName("Type") private val rawType: String? = null,
    @SerializedName("DisplayTitle") val displayTitle: String? = null,
    @SerializedName("Language") val language: String? = null,
    @SerializedName("Codec") val codec: String? = null,
    @SerializedName("Profile") val profile: String? = null,
    @SerializedName("Channels") val channels: Int? = null,
    @SerializedName("Width") val width: Int? = null,
    @SerializedName("Height") val height: Int? = null,
    @SerializedName("VideoRange") val videoRange: String? = null,
    @SerializedName("VideoRangeType") val videoRangeType: String? = null,
    @SerializedName("AudioSpatialFormat") val audioSpatialFormat: String? = null,
    @SerializedName("IsDefault") val isDefault: Boolean = false,
    @SerializedName("IsExternal") val isExternal: Boolean = false,
    @SerializedName("IsTextSubtitleStream") private val rawIsTextSubtitleStream: Boolean? = null
) {
    val type: String get() = rawType.orEmpty()

    val isTextSubtitleStream: Boolean
        get() {
            val c = codec?.lowercase().orEmpty()
            if (c in setOf("pgssub", "hdmv_pgs_subtitle", "dvdsub", "dvd_subtitle", "dvbsub", "dvb_subtitle", "xsub", "vobsub", "pgs")) {
                return false
            }
            if (rawIsTextSubtitleStream != null) return rawIsTextSubtitleStream
            return c in setOf("subrip", "srt", "ass", "ssa", "webvtt", "vtt", "mov_text", "tx3g", "ttml", "smi", "sami", "sub", "text")
        }
}

data class ChapterInfo(
    @SerializedName("Name") val name: String? = null,
    @SerializedName("StartPositionTicks") val startPositionTicks: Long = 0L
) {
    val startSeconds: Long get() = startPositionTicks / 10_000_000L
}

data class TrickplayInfo(
    @SerializedName("Width") val width: Int = 0,
    @SerializedName("Height") val height: Int = 0,
    @SerializedName("TileWidth") val tileWidth: Int = 0,
    @SerializedName("TileHeight") val tileHeight: Int = 0,
    @SerializedName("ThumbnailCount") val thumbnailCount: Int = 0,
    @SerializedName("Interval") val interval: Int = 0,
    @SerializedName("Bandwidth") val bandwidth: Int? = null
) {
    val isValid: Boolean
        get() = width > 0 && height > 0 && tileWidth > 0 && tileHeight > 0 && thumbnailCount > 0 && interval > 0
}

data class PersonInfo(
    @SerializedName("Id") val id: String? = null,
    @SerializedName("Name") val name: String = "",
    @SerializedName("Role") val role: String? = null,
    @SerializedName("Type") val type: String? = null
)

data class JellyfinItem(
    @SerializedName("Id") private val rawId: String? = null,
    @SerializedName("Name") private val rawName: String? = null,
    @SerializedName("Type") private val rawType: String? = null,
    @SerializedName("Overview") val overview: String? = null,
    @SerializedName("Taglines") val taglines: List<String>? = null,
    @SerializedName("ProductionYear") val productionYear: Int? = null,
    @SerializedName("OfficialRating") val officialRating: String? = null,
    @SerializedName("CommunityRating") val communityRating: Float? = null,
    @SerializedName("RunTimeTicks") val runTimeTicks: Long? = null,
    @SerializedName("Genres") private val rawGenres: List<String>? = null,
    @SerializedName("SeriesId") val seriesId: String? = null,
    @SerializedName("SeriesName") val seriesName: String? = null,
    @SerializedName("SeasonId") val seasonId: String? = null,
    @SerializedName("ParentIndexNumber") val seasonNumber: Int? = null,
    @SerializedName("IndexNumber") val episodeNumber: Int? = null,
    @SerializedName("ImageTags") val imageTags: Map<String, String>? = null,
    @SerializedName("BackdropImageTags") val backdropImageTags: List<String>? = null,
    @SerializedName("ParentBackdropItemId") val parentBackdropItemId: String? = null,
    @SerializedName("ParentBackdropImageTags") val parentBackdropImageTags: List<String>? = null,
    @SerializedName("ParentLogoItemId") val parentLogoItemId: String? = null,
    @SerializedName("ParentLogoImageTag") val parentLogoImageTag: String? = null,
    @SerializedName("MediaSources") val mediaSources: List<MediaSourceInfo>? = null,
    @SerializedName("Chapters") val chapters: List<ChapterInfo>? = null,
    @SerializedName("Trickplay") val trickplay: Map<String, Map<String, TrickplayInfo>>? = null,
    @SerializedName("People") val people: List<PersonInfo>? = null,
    @SerializedName("ProviderIds") val providerIds: Map<String, String>? = null,
    @SerializedName("UserData") val userData: UserItemData? = null,
    @SerializedName("DateCreated") val dateCreated: String? = null,
    @SerializedName("ChildCount") val childCount: Int? = null,
    @SerializedName("RemoteTrailers") val remoteTrailers: List<RemoteTrailerInfo>? = null
) {
    val id: String get() = rawId.orEmpty()
    val name: String get() = rawName?.takeIf { it.isNotBlank() } ?: "Untitled"
    val type: String get() = rawType?.takeIf { it.isNotBlank() } ?: "Movie"
    val genres: List<String> get() = rawGenres.orEmpty()

    val runtimeSeconds: Long
        get() = (runTimeTicks ?: 0L) / 10_000_000L

    val playbackPositionSeconds: Long
        get() = (userData?.playbackPositionTicks ?: 0L) / 10_000_000L

    val primaryMediaSource: MediaSourceInfo?
        get() = mediaSources?.firstOrNull()

    val audioStreams: List<MediaStreamInfo>
        get() = primaryMediaSource?.mediaStreams?.filter { it.type == "Audio" } ?: emptyList()

    val subtitleStreams: List<MediaStreamInfo>
        get() = primaryMediaSource?.mediaStreams?.filter { it.type == "Subtitle" && it.isTextSubtitleStream } ?: emptyList()

    val resolutionLabel: String?
        get() {
            val video = primaryMediaSource?.mediaStreams?.firstOrNull { it.type == "Video" } ?: return null
            val w = video.width ?: 0
            val h = video.height ?: 0
            return when {
                w >= 3600 || h >= 2000 -> "4K"
                w >= 1800 || h >= 1000 -> "1080p"
                w >= 1200 || h >= 700 -> "720p"
                h > 0 -> "${h}p"
                else -> null
            }
        }

    val hdrLabel: String?
        get() {
            val video = primaryMediaSource?.mediaStreams?.firstOrNull { it.type == "Video" } ?: return null
            val combined = listOfNotNull(video.videoRangeType, video.videoRange, video.displayTitle, video.profile)
                .joinToString(" ")
                .uppercase()
            return when {
                combined.contains("DOVI") || combined.contains("DOLBY VISION") -> "Dolby Vision"
                combined.contains("HDR10+") || combined.contains("HDR10PLUS") -> "HDR10+"
                combined.contains("HDR10") -> "HDR10"
                combined.contains("HLG") -> "HLG"
                combined.contains("HDR") -> "HDR"
                else -> null
            }
        }

    val audioLabel: String?
        get() {
            val audio = audioStreams.firstOrNull { it.isDefault } ?: audioStreams.firstOrNull() ?: return null
            val combined = listOfNotNull(audio.audioSpatialFormat, audio.displayTitle, audio.profile, audio.codec)
                .joinToString(" ")
                .uppercase()
            val codec = audio.codec?.uppercase().orEmpty()
            val ch = when (audio.channels) {
                8 -> " 7.1"
                6 -> " 5.1"
                else -> ""
            }
            return when {
                combined.contains("ATMOS") -> "Dolby Atmos"
                codec.contains("TRUEHD") || combined.contains("TRUEHD") -> "TrueHD$ch"
                codec == "EAC3" || codec == "E-AC3" || codec == "EC-3" || combined.contains("DOLBY DIGITAL+") || combined.contains("DD+") -> "Dolby Digital+$ch"
                codec == "AC3" || codec == "AC-3" || combined.contains("DOLBY DIGITAL") -> "Dolby Digital$ch"
                combined.contains("DTS:X") || combined.contains("DTSX") -> "DTS:X"
                combined.contains("DTS-HD") || combined.contains("DTSHD") -> "DTS-HD MA"
                codec.contains("DTS") || codec == "DCA" -> "DTS$ch"
                codec == "FLAC" -> "FLAC$ch"
                codec == "AAC" -> "AAC$ch"
                codec == "OPUS" -> "Opus$ch"
                codec.isNotBlank() -> "$codec$ch"
                else -> null
            }
        }
}

data class UserItemData(
    @SerializedName("PlaybackPositionTicks") val playbackPositionTicks: Long = 0L,
    @SerializedName("PlayedPercentage") val playedPercentage: Double = 0.0,
    @SerializedName("IsFavorite") val isFavorite: Boolean = false,
    @SerializedName("Played") val played: Boolean = false,
    @SerializedName("UnplayedItemCount") val unplayedItemCount: Int? = null
)

data class PlaybackProgressPayload(
    @SerializedName("ItemId") val itemId: String,
    @SerializedName("MediaSourceId") val mediaSourceId: String,
    @SerializedName("PositionTicks") val positionTicks: Long,
    @SerializedName("IsPaused") val isPaused: Boolean,
    @SerializedName("PlayMethod") val playMethod: String = "DirectStream",
    @SerializedName("CanSeek") val canSeek: Boolean = true,
    @SerializedName("PlaySessionId") val playSessionId: String? = null
)

data class PlaybackInfoRequest(
    @SerializedName("UserId") val userId: String,
    @SerializedName("MaxStreamingBitrate") val maxStreamingBitrate: Int,
    @SerializedName("MediaSourceId") val mediaSourceId: String? = null,
    @SerializedName("AudioStreamIndex") val audioStreamIndex: Int? = null,
    @SerializedName("SubtitleStreamIndex") val subtitleStreamIndex: Int? = null,
    @SerializedName("EnableDirectPlay") val enableDirectPlay: Boolean = false,
    @SerializedName("EnableDirectStream") val enableDirectStream: Boolean = false,
    @SerializedName("EnableTranscoding") val enableTranscoding: Boolean = true,
    @SerializedName("AllowVideoStreamCopy") val allowVideoStreamCopy: Boolean = true,
    @SerializedName("AllowAudioStreamCopy") val allowAudioStreamCopy: Boolean = true,
    @SerializedName("AutoOpenLiveStream") val autoOpenLiveStream: Boolean = false,
    @SerializedName("DeviceProfile") val deviceProfile: DeviceProfileRequest
)

data class DeviceProfileRequest(
    @SerializedName("Name") val name: String = "NotJustFin Android",
    @SerializedName("MaxStreamingBitrate") val maxStreamingBitrate: Int,
    @SerializedName("MaxStaticBitrate") val maxStaticBitrate: Int = 140_000_000,
    @SerializedName("DirectPlayProfiles") val directPlayProfiles: List<DirectPlayProfileRequest> = emptyList(),
    @SerializedName("TranscodingProfiles") val transcodingProfiles: List<TranscodingProfileRequest> = emptyList(),
    @SerializedName("SubtitleProfiles") val subtitleProfiles: List<SubtitleProfileRequest> = emptyList()
)

data class DirectPlayProfileRequest(
    @SerializedName("Container") val container: String,
    @SerializedName("Type") val type: String = "Video",
    @SerializedName("VideoCodec") val videoCodec: String? = null,
    @SerializedName("AudioCodec") val audioCodec: String? = null
)

data class TranscodingProfileRequest(
    @SerializedName("Container") val container: String,
    @SerializedName("Type") val type: String = "Video",
    @SerializedName("VideoCodec") val videoCodec: String,
    @SerializedName("AudioCodec") val audioCodec: String,
    @SerializedName("Protocol") val protocol: String = "hls",
    @SerializedName("Context") val context: String = "Streaming",
    @SerializedName("MaxAudioChannels") val maxAudioChannels: String = "6",
    @SerializedName("MinSegments") val minSegments: Int = 1,
    @SerializedName("BreakOnNonKeyFrames") val breakOnNonKeyFrames: Boolean = true,
    @SerializedName("SegmentLength") val segmentLength: Int = 6,
    @SerializedName("EstimateContentLength") val estimateContentLength: Boolean = false,
    @SerializedName("EnableMpegtsM2TsMode") val enableMpegtsM2TsMode: Boolean = false,
    @SerializedName("TranscodeSeekInfo") val transcodeSeekInfo: String = "Auto",
    @SerializedName("CopyTimestamps") val copyTimestamps: Boolean = false
)

data class SubtitleProfileRequest(
    @SerializedName("Format") val format: String,
    @SerializedName("Method") val method: String
)

data class PlaybackInfoResponse(
    @SerializedName("MediaSources") private val rawMediaSources: List<MediaSourceInfo>? = null,
    @SerializedName("PlaySessionId") val playSessionId: String? = null,
    @SerializedName("ErrorCode") val errorCode: String? = null
) {
    val mediaSources: List<MediaSourceInfo> get() = rawMediaSources.orEmpty()
}

data class MediaSegmentsResponse(
    @SerializedName("Items") private val rawItems: List<MediaSegmentInfo>? = null
) {
    val items: List<MediaSegmentInfo> get() = rawItems.orEmpty()
}

data class MediaSegmentInfo(
    @SerializedName("Id") val id: String? = null,
    @SerializedName("ItemId") val itemId: String? = null,
    @SerializedName("Type") private val rawType: String? = null,
    @SerializedName("StartTicks") val startTicks: Long = 0L,
    @SerializedName("EndTicks") val endTicks: Long = 0L
) {
    val type: String get() = rawType.orEmpty()
    val startMs: Long get() = startTicks / 10_000L
    val endMs: Long get() = endTicks / 10_000L
}

data class ServerSession(
    val serverUrl: String,
    val serverName: String,
    val userId: String,
    val username: String,
    val accessToken: String,
    val deviceId: String,
    val primaryServerUrl: String? = null,
    val lanServerUrl: String? = null,
    val tailscaleServerUrl: String? = null
) {
    val safePrimaryServerUrl: String
        get() = primaryServerUrl.orEmpty().ifBlank { serverUrl }

    val safeLanServerUrl: String
        get() = lanServerUrl.orEmpty().ifBlank {
            if (!TailscaleConnectionHelper.isTailscaleUrl(safePrimaryServerUrl)) safePrimaryServerUrl else ""
        }

    val safeTailscaleServerUrl: String
        get() = tailscaleServerUrl.orEmpty().ifBlank {
            if (TailscaleConnectionHelper.isTailscaleUrl(safePrimaryServerUrl)) safePrimaryServerUrl else ""
        }

    val hasFailover: Boolean
        get() = TailscaleConnectionHelper.candidateUrlsFor(this).size > 1

    val connectionRoute: JellyfinConnectionRoute
        get() = TailscaleConnectionHelper.routeForUrl(serverUrl)

    val isConnectedViaTailscale: Boolean
        get() = connectionRoute == JellyfinConnectionRoute.TAILSCALE

    val profileKey: String
        get() = "${safePrimaryServerUrl.trimEnd('/').lowercase()}|$userId"
}

// --- Jellyfin 10.9+ SyncPlay Watch Together Models ---

data class SyncPlayGroupInfo(
    @SerializedName("GroupId") val groupId: String = "",
    @SerializedName("GroupName") val groupName: String = "Watch Party",
    @SerializedName("State") val state: String = "Idle",
    @SerializedName("Participants") val participants: List<String> = emptyList(),
    @SerializedName("PlayingItemId") val playingItemId: String? = null,
    @SerializedName("PlayingItemName") val playingItemName: String? = null,
    @SerializedName("PositionTicks") val positionTicks: Long = 0L,
    @SerializedName("LastUpdatedAt") val lastUpdatedAt: String? = null
)

data class SyncPlayCreateGroupRequest(
    @SerializedName("GroupName") val groupName: String
)

data class SyncPlayJoinGroupRequest(
    @SerializedName("GroupId") val groupId: String
)

data class SyncPlayPlayRequest(
    @SerializedName("PlayingQueue") val playingQueue: List<String>,
    @SerializedName("PlayingItemPosition") val playingItemPosition: Int = 0,
    @SerializedName("StartPositionTicks") val startPositionTicks: Long = 0L
)

data class SyncPlaySeekRequest(
    @SerializedName("PositionTicks") val positionTicks: Long
)

data class SyncPlayBufferingRequest(
    @SerializedName("When") val whenIso: String,
    @SerializedName("PositionTicks") val positionTicks: Long,
    @SerializedName("IsPlaying") val isPlaying: Boolean,
    @SerializedName("PlaylistItemId") val playlistItemId: String
)

data class SyncPlayReadyRequest(
    @SerializedName("When") val whenIso: String,
    @SerializedName("PositionTicks") val positionTicks: Long,
    @SerializedName("IsPlaying") val isPlaying: Boolean,
    @SerializedName("PlaylistItemId") val playlistItemId: String
)

data class SyncPlayPingRequest(
    @SerializedName("Ping") val ping: Long
)

data class RemoteTrailerInfo(
    @SerializedName("Url") val url: String? = null,
    @SerializedName("Name") val name: String? = null
)

data class RemoteSubtitleInfo(
    @SerializedName("Id") val id: String? = null,
    @SerializedName("Name") val name: String? = null,
    @SerializedName("ProviderName") val providerName: String? = null,
    @SerializedName("Format") val format: String? = null,
    @SerializedName("ThreeLetterISOLanguageName") val language: String? = null,
    @SerializedName("DownloadCount") val downloadCount: Int? = null,
    @SerializedName("CommunityRating") val communityRating: Float? = null,
    @SerializedName("IsHashMatch") val isHashMatch: Boolean? = null,
    @SerializedName("IsHearingImpaired") val isHearingImpaired: Boolean? = null
)

