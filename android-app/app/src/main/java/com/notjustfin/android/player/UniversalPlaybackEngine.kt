package com.notjustfin.android.player

import android.app.Activity
import android.os.Build
import android.view.Display
import androidx.media3.common.PlaybackException
import com.notjustfin.android.data.JellyfinItem
import java.util.Locale

/**
 * Active in-app playback engine running inside NotJustFin's PlayerScreen.
 */
enum class ActivePlayerEngine(val displayName: String, val shortBadge: String) {
    EXOPLAYER("ExoPlayer", "EXO"),
    MPV("Built-in MPV", "MPV")
}

/**
 * Real display dynamic range capabilities queried from Android's Display.HdrCapabilities.
 */
data class DisplayDynamicRangeCaps(
    val supportsDolbyVision: Boolean = false,
    val supportsHdr10: Boolean = false,
    val supportsHdr10Plus: Boolean = false,
    val supportsHlg: Boolean = false
) {
    val supportsAnyHdr: Boolean
        get() = supportsDolbyVision || supportsHdr10 || supportsHdr10Plus || supportsHlg

    fun summaryLine(): String {
        val tags = mutableListOf<String>()
        if (supportsDolbyVision) tags += "Dolby Vision"
        if (supportsHdr10Plus) tags += "HDR10+"
        if (supportsHdr10) tags += "HDR10"
        if (supportsHlg) tags += "HLG"
        return if (tags.isEmpty()) "SDR Only" else tags.joinToString(" · ")
    }

    companion object {
        fun detect(activity: Activity?): DisplayDynamicRangeCaps {
            if (activity == null) return DisplayDynamicRangeCaps()
            return runCatching {
                val display: Display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    activity.display
                } else {
                    @Suppress("DEPRECATION")
                    activity.windowManager.defaultDisplay
                } ?: return@runCatching DisplayDynamicRangeCaps()

                val types = display.hdrCapabilities?.supportedHdrTypes ?: return@runCatching DisplayDynamicRangeCaps()
                val supportsHdr10Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    types.contains(Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS)
                DisplayDynamicRangeCaps(
                    supportsDolbyVision = types.contains(Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION),
                    supportsHdr10 = types.contains(Display.HdrCapabilities.HDR_TYPE_HDR10),
                    supportsHdr10Plus = supportsHdr10Plus,
                    supportsHlg = types.contains(Display.HdrCapabilities.HDR_TYPE_HLG)
                )
            }.getOrDefault(DisplayDynamicRangeCaps())
        }
    }
}

data class EngineRoutingDecision(
    val engine: ActivePlayerEngine,
    val reason: String,
    val enableGpuToneMapping: Boolean = false
)

/**
 * Smart Auto engine router choosing between lightweight hardware Media3 ExoPlayer
 * and NotJustFin's embedded universal libmpv engine (FFmpeg + libplacebo + libass).
 */
object PlayerEngineRouter {

    private val LEGACY_OR_UNIVERSAL_CONTAINERS = setOf(
        "avi", "wmv", "asf", "rmvb", "rm", "vob", "mpg", "mpeg", "m2v", "divx", "ogm", "3gp", "f4v", "mxf"
    )

    private val UNSUPPORTED_EXO_CODEC_REGEX = Regex(
        """\b(hi10p|hi10|10bit[\s._-]?h\.?264|h\.?264[\s._-]?10bit|x264[\s._-]?10bit|mpeg2video|mpeg1video|vc-?1|wmv[123]|rv[34]0|msmpeg4|divx|xvid)\b""",
        RegexOption.IGNORE_CASE
    )

    private val DV_TOKEN_REGEX = Regex(
        """\b(dolby[\s._-]?vision|dovi|dvhe|dvh1|dv)\b""",
        RegexOption.IGNORE_CASE
    )

    private val HDR10_PLUS_REGEX = Regex(
        """\b(hdr10\+|hdr10plus|hdr10[\s._-]?plus)\b""",
        RegexOption.IGNORE_CASE
    )

    private val HDR10_REGEX = Regex(
        """\b(hdr10|hdr|pq|st2084|bt\.?2020)\b""",
        RegexOption.IGNORE_CASE
    )

    private val HLG_REGEX = Regex(
        """\b(hlg|arib[\s._-]?std[\s._-]?b67)\b""",
        RegexOption.IGNORE_CASE
    )

    private val ASS_SUB_EXTENSIONS = setOf("ass", "ssa")

    fun detectHdrFormat(hdrHint: String?, fileNameOrPath: String? = null): String {
        val primary = hdrHint?.trim().orEmpty()
        val combined = listOfNotNull(primary.takeIf { it.isNotBlank() }, fileNameOrPath).joinToString(" ")
        if (combined.isBlank()) return ""
        return when {
            DV_TOKEN_REGEX.containsMatchIn(combined) -> "Dolby Vision"
            HDR10_PLUS_REGEX.containsMatchIn(combined) -> "HDR10+"
            HLG_REGEX.containsMatchIn(combined) -> "HLG"
            HDR10_REGEX.containsMatchIn(combined) -> "HDR10"
            else -> ""
        }
    }

    fun itemHasStyledAssSubtitles(jfItem: JellyfinItem?): Boolean {
        val subs = jfItem?.subtitleStreams.orEmpty()
        return subs.any { s ->
            val codec = s.codec?.lowercase(Locale.US).orEmpty()
            codec == "ass" || codec == "ssa"
        }
    }

    fun extractVideoCodecHint(jfItem: JellyfinItem?): String {
        val video = jfItem?.primaryMediaSource?.mediaStreams?.firstOrNull { it.type == "Video" }
            ?: return ""
        return listOfNotNull(
            video.codec,
            video.profile,
            video.videoRange,
            video.videoRangeType,
            video.displayTitle
        ).joinToString(" ")
    }

    fun decideInitialEngine(
        enginePreference: String,
        isSmb: Boolean,
        isOffline: Boolean,
        fileNameOrPath: String? = null,
        videoCodecHint: String? = null,
        hdrHint: String? = null,
        isDolbyVisionProfile5: Boolean = false,
        preserveEmbeddedAssStyles: Boolean = false,
        hasStyledAssSubtitles: Boolean = false,
        displayCaps: DisplayDynamicRangeCaps = DisplayDynamicRangeCaps()
    ): EngineRoutingDecision {
        val detectedHdr = detectHdrFormat(hdrHint, fileNameOrPath)
        val isHdrVideo = detectedHdr.isNotBlank()
        val needsToneMapping = isHdrVideo && (
            !displayCaps.supportsAnyHdr ||
                (detectedHdr == "Dolby Vision" && isDolbyVisionProfile5 && !displayCaps.supportsDolbyVision)
            )

        return when (enginePreference.trim().lowercase(Locale.US)) {
            "mpv" -> EngineRoutingDecision(
                engine = ActivePlayerEngine.MPV,
                reason = if (needsToneMapping) "Built-in MPV · GPU HDR→SDR tone-mapping" else "Built-in MPV (Manual)",
                enableGpuToneMapping = needsToneMapping
            )
            "exoplayer" -> {
                if (fileNameOrPath?.trim()?.startsWith("rtsp://", ignoreCase = true) == true) {
                    EngineRoutingDecision(
                        engine = ActivePlayerEngine.MPV,
                        reason = "RTSP network stream (FFmpeg/MPV)",
                        enableGpuToneMapping = needsToneMapping
                    )
                } else {
                    EngineRoutingDecision(
                        engine = ActivePlayerEngine.EXOPLAYER,
                        reason = "ExoPlayer (Manual)",
                        enableGpuToneMapping = false
                    )
                }
            }
            else -> {
                // Smart Auto policy: use ExoPlayer by default for lightweight startup + HDMI passthrough,
                // and proactively route to embedded MPV when ExoPlayer cannot decode or tone-map properly.
                if (fileNameOrPath?.trim()?.startsWith("rtsp://", ignoreCase = true) == true) {
                    return EngineRoutingDecision(
                        engine = ActivePlayerEngine.MPV,
                        reason = "RTSP network stream (FFmpeg/MPV)",
                        enableGpuToneMapping = needsToneMapping
                    )
                }

                if (isDolbyVisionProfile5 && !displayCaps.supportsDolbyVision) {
                    return EngineRoutingDecision(
                        engine = ActivePlayerEngine.MPV,
                        reason = "Dolby Vision Profile 5 GPU tone-mapping",
                        enableGpuToneMapping = true
                    )
                }

                if ((isSmb || isOffline) && isHdrVideo && !displayCaps.supportsAnyHdr) {
                    return EngineRoutingDecision(
                        engine = ActivePlayerEngine.MPV,
                        reason = "On-device HDR→SDR GPU tone-mapping",
                        enableGpuToneMapping = true
                    )
                }

                val ext = fileNameOrPath
                    ?.substringBefore('?')
                    ?.substringAfterLast('/')
                    ?.substringAfterLast('\\')
                    ?.substringAfterLast('.', "")
                    ?.lowercase(Locale.US)
                    .orEmpty()
                if (ext in LEGACY_OR_UNIVERSAL_CONTAINERS) {
                    return EngineRoutingDecision(
                        engine = ActivePlayerEngine.MPV,
                        reason = "Universal ${ext.uppercase(Locale.US)} container support",
                        enableGpuToneMapping = needsToneMapping
                    )
                }

                val codecCombined = listOfNotNull(videoCodecHint, fileNameOrPath).joinToString(" ")
                if (codecCombined.isNotBlank() && UNSUPPORTED_EXO_CODEC_REGEX.containsMatchIn(codecCombined)) {
                    return EngineRoutingDecision(
                        engine = ActivePlayerEngine.MPV,
                        reason = "Universal FFmpeg/MPV codec decoding",
                        enableGpuToneMapping = needsToneMapping
                    )
                }

                if (preserveEmbeddedAssStyles && hasStyledAssSubtitles) {
                    return EngineRoutingDecision(
                        engine = ActivePlayerEngine.MPV,
                        reason = "Native libass styled ASS/SSA rendering",
                        enableGpuToneMapping = needsToneMapping
                    )
                }

                EngineRoutingDecision(
                    engine = ActivePlayerEngine.EXOPLAYER,
                    reason = "Hardware Direct Play + HDMI Passthrough",
                    enableGpuToneMapping = false
                )
            }
        }
    }

    enum class ExoRecoveryAction {
        RETRY_DV_TO_HEVC,
        RETRY_STEREO_PCM_AND_FFMPEG,
        FALLBACK_MPV,
        NONE
    }

    fun nextExoRecoveryAction(
        enginePreference: String,
        errorCode: Int,
        cause: Throwable? = null,
        isDolbyVisionStream: Boolean = false,
        isDolbyVisionProfile5: Boolean = false,
        alreadyForcedDvToHevc: Boolean = false,
        alreadyForcedStereoPcm: Boolean = false,
        alreadyPreferExtensionDecoders: Boolean = false,
        alreadyTriedMpv: Boolean = false
    ): ExoRecoveryAction {
        val isDecoderFailure = errorCode in setOf(
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES
        )
        val isAudioTrackFailure = errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
            errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED

        val causeMessages = generateSequence(cause) { it.cause }
            .take(10)
            .mapNotNull { "${it.javaClass.simpleName} ${it.message.orEmpty()}" }
            .joinToString(" ")
            .lowercase(Locale.US)

        val looksLikeAudioError = isAudioTrackFailure ||
            causeMessages.contains("audiosink") ||
            causeMessages.contains("audiotrack") ||
            causeMessages.contains("audio/") ||
            causeMessages.contains("dts") ||
            causeMessages.contains("truehd") ||
            causeMessages.contains("ac-3") ||
            causeMessages.contains("ec-3") ||
            causeMessages.contains("eac3") ||
            causeMessages.contains("mediacodecaudiorenderer")

        val looksLikeDvVideoError = causeMessages.contains("dolby-vision") ||
            causeMessages.contains("dvhe") ||
            causeMessages.contains("dvh1") ||
            causeMessages.contains("video/dolby") ||
            causeMessages.contains("mediacodecvideorenderer")

        if (isAudioTrackFailure || (looksLikeAudioError && !looksLikeDvVideoError)) {
            if (!alreadyForcedStereoPcm || !alreadyPreferExtensionDecoders) {
                return ExoRecoveryAction.RETRY_STEREO_PCM_AND_FFMPEG
            }
        }

        if (isDecoderFailure && isDolbyVisionStream && !isDolbyVisionProfile5 && !alreadyForcedDvToHevc) {
            return ExoRecoveryAction.RETRY_DV_TO_HEVC
        }

        if ((isDecoderFailure || isAudioTrackFailure) && (!alreadyForcedStereoPcm || !alreadyPreferExtensionDecoders)) {
            return ExoRecoveryAction.RETRY_STEREO_PCM_AND_FFMPEG
        }

        if (shouldAutoFallbackOnExoError(enginePreference, errorCode, alreadyTriedMpv, cause)) {
            return ExoRecoveryAction.FALLBACK_MPV
        }

        return ExoRecoveryAction.NONE
    }

    fun shouldAutoFallbackOnExoError(
        enginePreference: String,
        errorCode: Int,
        alreadyTriedMpv: Boolean,
        cause: Throwable? = null
    ): Boolean {
        if (alreadyTriedMpv) return false
        if (!enginePreference.trim().equals("auto", ignoreCase = true)) return false
        if (errorCode in setOf(
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
                PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
                PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
                PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED
            )
        ) {
            return true
        }
        if (cause != null && (
                errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                    errorCode == PlaybackException.ERROR_CODE_UNSPECIFIED
                )
        ) {
            val hasExtractorBug = generateSequence(cause) { it.cause }
                .take(10)
                .any { err ->
                    err is IndexOutOfBoundsException ||
                        err is IllegalStateException ||
                        err is IllegalArgumentException
                }
            if (hasExtractorBug) return true
        }
        return false
    }

    fun isStyledSubtitleExtension(fileName: String?): Boolean {
        val ext = fileName?.substringAfterLast('.', "")?.lowercase(Locale.US).orEmpty()
        return ext in ASS_SUB_EXTENSIONS
    }
}

enum class CinemaVideoBadge(val label: String) {
    DOLBY_VISION("DOLBY VISION"),
    HDR10_PLUS("HDR10+"),
    HDR10("HDR10"),
    HLG("HLG")
}

enum class CinemaAudioBadge(val label: String) {
    DOLBY_ATMOS("DOLBY ATMOS"),
    DOLBY_TRUEHD("TRUEHD"),
    DTS_X("DTS:X"),
    DTS_HD_MA("DTS-HD MA"),
    DTS("DTS"),
    DOLBY_DIGITAL_PLUS("DOLBY DIGITAL+")
}

data class CinemaFormatBadge(
    val video: CinemaVideoBadge? = null,
    val audio: CinemaAudioBadge? = null,
    val isToneMapped: Boolean = false
) {
    val isEmpty: Boolean get() = video == null && audio == null

    val badgeKey: String
        get() = "${video?.name.orEmpty()}|${audio?.name.orEmpty()}|$isToneMapped"

    val videoDisplayText: String?
        get() = when {
            video == null -> null
            isToneMapped && video == CinemaVideoBadge.DOLBY_VISION -> "DV · TONE-MAPPED"
            isToneMapped -> "${video.label} · TONE-MAPPED"
            else -> video.label
        }
}

/**
 * Classifies live ExoPlayer or libmpv stream telemetry into authentic top-right TV cinema badges
 * (Dolby Vision / HDR10+ / HDR10 / HLG + Dolby Atmos / TrueHD / DTS:X / DTS-HD MA / DTS / DD+).
 */
object CinemaFormatBadgeResolver {

    private val ATMOS_REGEX = Regex("""\b(atmos|ec\+3|joc)\b""", RegexOption.IGNORE_CASE)
    private val TRUEHD_REGEX = Regex("""\b(truehd|true[\s._-]?hd|mlp)\b""", RegexOption.IGNORE_CASE)
    private val DTS_X_REGEX = Regex("""\b(dts[\s:._-]?x|dtsx)\b""", RegexOption.IGNORE_CASE)
    private val DTS_HD_REGEX = Regex("""\b(dts[\s._-]?hd|dts-hd[\s._-]?ma|dts[\s._-]?ma)\b""", RegexOption.IGNORE_CASE)
    private val DTS_REGEX = Regex("""\bdts\b""", RegexOption.IGNORE_CASE)
    private val DDP_REGEX = Regex("""\b(dolby[\s._-]?digital\+|dd\+|ddp|e-?ac-?3|ec-?3|eac3)\b""", RegexOption.IGNORE_CASE)

    fun resolve(
        hdrTag: String?,
        videoCodec: String? = null,
        audioCodec: String? = null,
        audioHint: String? = null,
        fileNameOrPath: String? = null,
        isToneMapped: Boolean = false
    ): CinemaFormatBadge {
        val videoCombined = listOfNotNull(
            hdrTag?.takeIf { it.isNotBlank() },
            videoCodec?.takeIf { it.isNotBlank() }
        ).joinToString(" ")
        val detectedHdr = PlayerEngineRouter.detectHdrFormat(
            hdrHint = videoCombined,
            fileNameOrPath = if (videoCombined.isBlank()) fileNameOrPath else null
        )
        val videoBadge = when (detectedHdr) {
            "Dolby Vision" -> CinemaVideoBadge.DOLBY_VISION
            "HDR10+" -> CinemaVideoBadge.HDR10_PLUS
            "HDR10" -> CinemaVideoBadge.HDR10
            "HLG" -> CinemaVideoBadge.HLG
            else -> null
        }

        val audioCombined = listOfNotNull(
            audioCodec?.takeIf { it.isNotBlank() },
            audioHint?.takeIf { it.isNotBlank() }
        ).joinToString(" ")
        val audioBadge = when {
            audioCombined.isBlank() -> null
            ATMOS_REGEX.containsMatchIn(audioCombined) -> CinemaAudioBadge.DOLBY_ATMOS
            TRUEHD_REGEX.containsMatchIn(audioCombined) -> CinemaAudioBadge.DOLBY_TRUEHD
            DTS_X_REGEX.containsMatchIn(audioCombined) -> CinemaAudioBadge.DTS_X
            DTS_HD_REGEX.containsMatchIn(audioCombined) -> CinemaAudioBadge.DTS_HD_MA
            DTS_REGEX.containsMatchIn(audioCombined) -> CinemaAudioBadge.DTS
            DDP_REGEX.containsMatchIn(audioCombined) -> CinemaAudioBadge.DOLBY_DIGITAL_PLUS
            else -> null
        }

        return CinemaFormatBadge(
            video = videoBadge,
            audio = audioBadge,
            isToneMapped = isToneMapped && videoBadge != null
        )
    }
}
