package com.notjustfin.android.player

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.view.Display
import androidx.media3.common.AudioAttributes as Media3AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.util.Consumer
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.extractor.text.CuesWithTiming
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.Subtitle
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import com.notjustfin.android.data.ChapterInfo
import com.notjustfin.android.data.JellyfinItem
import com.notjustfin.android.data.MediaSegmentInfo
import com.notjustfin.android.data.PlaybackPreferences
import kotlin.math.abs

/**
 * Modern Media3 1.6.1 subtitle parser factory that applies positive/negative subtitle sync offsets
 * directly on parsed [CuesWithTiming] timestamps while keeping the genuine, unwrapped TextRenderer
 * intact inside ExoPlayer.
 */
@UnstableApi
class OffsetSubtitleParserFactory(
    private val delegate: SubtitleParser.Factory = DefaultSubtitleParserFactory(),
    private val getOffsetMs: () -> Long
) : SubtitleParser.Factory {

    override fun supportsFormat(format: Format): Boolean = delegate.supportsFormat(format)

    override fun getCueReplacementBehavior(format: Format): Int =
        delegate.getCueReplacementBehavior(format)

    override fun create(format: Format): SubtitleParser {
        val baseParser = delegate.create(format)
        return object : SubtitleParser {
            override fun parse(
                data: ByteArray,
                outputOptions: SubtitleParser.OutputOptions,
                output: Consumer<CuesWithTiming>
            ) {
                parse(data, 0, data.size, outputOptions, output)
            }

            override fun parse(
                data: ByteArray,
                offset: Int,
                length: Int,
                outputOptions: SubtitleParser.OutputOptions,
                output: Consumer<CuesWithTiming>
            ) {
                val shiftUs = getOffsetMs() * 1_000L
                if (shiftUs == 0L) {
                    baseParser.parse(data, offset, length, outputOptions, output)
                    return
                }
                baseParser.parse(data, offset, length, outputOptions) { item ->
                    val adjustedStart = if (item.startTimeUs == C.TIME_UNSET) {
                        item.startTimeUs
                    } else {
                        (item.startTimeUs + shiftUs).coerceAtLeast(0L)
                    }
                    output.accept(CuesWithTiming(item.cues, adjustedStart, item.durationUs))
                }
            }

            override fun getCueReplacementBehavior(): Int = baseParser.cueReplacementBehavior

            override fun parseToLegacySubtitle(data: ByteArray, offset: Int, length: Int): Subtitle =
                baseParser.parseToLegacySubtitle(data, offset, length)

            override fun reset() = baseParser.reset()
        }
    }
}

enum class SkipSegmentType(val buttonLabel: String) {
    INTRO("Skip Intro"),
    RECAP("Skip Recap"),
    OUTRO("Skip Credits")
}

data class SkipSegment(
    val type: SkipSegmentType,
    val startMs: Long,
    val endMs: Long
)

object SegmentResolver {
    private val INTRO_REGEX = Regex("""\b(intro|opening|op|title sequence|theme song)\b""", RegexOption.IGNORE_CASE)
    private val RECAP_REGEX = Regex("""\b(recap|previously)\b""", RegexOption.IGNORE_CASE)
    private val OUTRO_REGEX = Regex("""\b(outro|credits|end credits|ending|ed|next episode preview)\b""", RegexOption.IGNORE_CASE)

    fun resolve(
        serverSegments: List<MediaSegmentInfo>,
        chapters: List<ChapterInfo>,
        durationMs: Long
    ): List<SkipSegment> {
        val fromApi = serverSegments.mapNotNull { seg ->
            val segType = when (seg.type.lowercase()) {
                "intro" -> SkipSegmentType.INTRO
                "recap" -> SkipSegmentType.RECAP
                "outro" -> SkipSegmentType.OUTRO
                else -> null
            } ?: return@mapNotNull null
            if (seg.endMs <= seg.startMs + 3_000L) return@mapNotNull null
            SkipSegment(segType, seg.startMs, seg.endMs)
        }
        if (fromApi.isNotEmpty()) {
            return fromApi.sortedBy { it.startMs }
        }

        if (chapters.isEmpty()) return emptyList()
        val sorted = chapters.sortedBy { it.startSeconds }
        val derived = mutableListOf<SkipSegment>()
        for (i in sorted.indices) {
            val ch = sorted[i]
            val title = ch.name?.trim().orEmpty()
            if (title.isBlank()) continue
            val startMs = ch.startSeconds * 1_000L
            val rawEndMs = if (i + 1 < sorted.size) {
                sorted[i + 1].startSeconds * 1_000L
            } else {
                durationMs.coerceAtLeast(startMs + 60_000L)
            }
            val lengthMs = rawEndMs - startMs
            // Ignore unrealistically short (<5s) or full-show (>6m) chapter matches
            if (lengthMs < 5_000L || lengthMs > 360_000L) continue

            val type = when {
                INTRO_REGEX.containsMatchIn(title) -> SkipSegmentType.INTRO
                RECAP_REGEX.containsMatchIn(title) -> SkipSegmentType.RECAP
                OUTRO_REGEX.containsMatchIn(title) -> SkipSegmentType.OUTRO
                else -> null
            } ?: continue

            derived.add(SkipSegment(type, startMs, rawEndMs))
        }
        return derived
    }
}

@UnstableApi
object SubtitleStyleHelper {
    fun applyStyle(view: SubtitleView?, prefs: PlaybackPreferences) {
        if (view == null) return
        val fgColor = when (prefs.subtitleColorKey) {
            "amber" -> Color.parseColor("#F5A623")
            "yellow" -> Color.parseColor("#FDE047")
            "cyan" -> Color.parseColor("#67E8F9")
            else -> Color.WHITE
        }
        val bgColor = when (prefs.subtitleBgStyle) {
            "none" -> Color.TRANSPARENT
            "solid" -> Color.argb(225, 10, 12, 18)
            else -> Color.argb(145, 10, 12, 18)
        }
        val edgeType = if (prefs.subtitleBgStyle == "none") {
            CaptionStyleCompat.EDGE_TYPE_OUTLINE
        } else {
            CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
        }
        val typeface = when (prefs.subtitleFontKey) {
            "sans" -> Typeface.SANS_SERIF
            "serif" -> Typeface.SERIF
            "mono" -> Typeface.MONOSPACE
            else -> Typeface.DEFAULT_BOLD
        }
        val style = CaptionStyleCompat(
            fgColor,
            bgColor,
            Color.TRANSPARENT,
            edgeType,
            Color.BLACK,
            typeface
        )
        view.setApplyEmbeddedStyles(prefs.preserveEmbeddedAssStyles)
        view.setApplyEmbeddedFontSizes(prefs.preserveEmbeddedAssStyles)
        view.setStyle(style)
        val clampedScale = prefs.subtitleSizeScale.coerceIn(0.75f, 1.6f)
        view.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * clampedScale)
        view.setBottomPaddingFraction(prefs.subtitleBottomPadding.coerceIn(0.04f, 0.24f))
    }
}

/**
 * Inspects Android Display HDR capabilities and Dolby Vision codec profile strings
 * so Dolby Vision Profile 7/8 remuxes can fall back cleanly to their HDR10 HEVC base layer
 * while protecting Profile 5 (IPTPQc2, no HDR10 base layer) from purple/green color corruption.
 */
object DisplayHdrCapabilitiesHelper {

    fun supportsDolbyVision(activity: Activity?): Boolean {
        if (activity == null) return false
        return runCatching {
            val display: Display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager.defaultDisplay
            } ?: return@runCatching false
            val hdrTypes = display.hdrCapabilities?.supportedHdrTypes ?: return@runCatching false
            hdrTypes.contains(Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION)
        }.getOrDefault(false)
    }

    fun isDolbyVisionProfile5(codecs: String?): Boolean {
        if (codecs.isNullOrBlank()) return false
        val lower = codecs.lowercase()
        return lower.contains("dvhe.05") ||
            lower.contains("dvh1.05") ||
            lower.contains("dav1.05") ||
            lower.contains("profile 5") ||
            lower.contains("dvp5")
    }

    fun isDolbyVisionProfile7(codecs: String?): Boolean {
        if (codecs.isNullOrBlank()) return false
        val lower = codecs.lowercase()
        return lower.contains("dvhe.07") ||
            lower.contains("dvh1.07") ||
            lower.contains("profile 7") ||
            lower.contains("dvp7")
    }

    fun itemHasDolbyVisionProfile5(jfItem: JellyfinItem?): Boolean {
        val video = jfItem?.primaryMediaSource?.mediaStreams?.firstOrNull { it.type == "Video" }
            ?: return false
        val combined = listOfNotNull(
            video.codec,
            video.profile,
            video.videoRangeType,
            video.displayTitle
        ).joinToString(" ")
        return isDolbyVisionProfile5(combined)
    }

    fun itemHasDolbyVisionProfile7(jfItem: JellyfinItem?): Boolean {
        val video = jfItem?.primaryMediaSource?.mediaStreams?.firstOrNull { it.type == "Video" }
            ?: return false
        val combined = listOfNotNull(
            video.codec,
            video.profile,
            video.videoRangeType,
            video.displayTitle
        ).joinToString(" ")
        return isDolbyVisionProfile7(combined)
    }

    fun shouldFallbackDvToHevc(
        mode: String,
        displaySupportsDv: Boolean,
        isProfile5: Boolean,
        isProfile7: Boolean = false
    ): Boolean {
        if (isProfile5) return false
        return when (mode.lowercase()) {
            "hdr10" -> true
            "off" -> false
            else -> !displaySupportsDv || isProfile7 // "auto": TV decoders almost always choke on Blu-ray Profile 7 FEL/MEL
        }
    }
}

/**
 * Custom Media3 MediaCodecSelector that maps `video/dolby-vision` to hardware `video/hevc`
 * decoders when Dolby Vision Profile 7/8 HDR10 fallback is active.
 */
@UnstableApi
class DolbyVisionFallbackCodecSelector(
    private val fallbackDvToHevc: Boolean
) : MediaCodecSelector {
    override fun getDecoderInfos(
        mimeType: String,
        requiresSecureDecoder: Boolean,
        requiresTunnelingDecoder: Boolean
    ): MutableList<MediaCodecInfo> {
        if (fallbackDvToHevc && mimeType.equals(MimeTypes.VIDEO_DOLBY_VISION, ignoreCase = true)) {
            val hevcDecoders = MediaCodecSelector.DEFAULT.getDecoderInfos(
                MimeTypes.VIDEO_H265,
                requiresSecureDecoder,
                requiresTunnelingDecoder
            )
            if (hevcDecoders.isNotEmpty()) {
                return hevcDecoders
            }
        }
        return MediaCodecSelector.DEFAULT.getDecoderInfos(
            mimeType,
            requiresSecureDecoder,
            requiresTunnelingDecoder
        )
    }
}

data class HdmiAudioCapabilitySummary(
    val supportedLabels: List<String>,
    val supportsPassthrough: Boolean,
    val hasExternalBitstreamSink: Boolean = supportsPassthrough
) {
    fun summaryLine(): String =
        if (supportedLabels.isEmpty()) "Stereo PCM" else supportedLabels.joinToString(" · ")
}

/**
 * Tiered HDMI audio passthrough detector and Media3 DefaultAudioSink factory:
 * - Inspects active Android audio output routes so internal TV speakers are not fed raw DTS/AC3 bitstreams
 *   or dropped 7.1 PCM dialogue channels
 * - API 33+: AudioManager.getDirectPlaybackSupport()
 * - API 29-32: AudioTrack.isDirectPlaybackSupported()
 * - API 26-28: Media3 AudioCapabilities.getCapabilities()
 */
@UnstableApi
object HdmiAudioCapabilitiesHelper {

    fun isExternalBitstreamSinkType(deviceType: Int): Boolean {
        if (deviceType == AudioDeviceInfo.TYPE_HDMI ||
            deviceType == AudioDeviceInfo.TYPE_HDMI_ARC ||
            deviceType == AudioDeviceInfo.TYPE_LINE_DIGITAL
        ) {
            return true
        }
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            deviceType == AudioDeviceInfo.TYPE_HDMI_EARC
    }

    fun hasExternalBitstreamOutputRoute(context: Context): Boolean {
        return runCatching {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return@runCatching false
            val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            if (outputs.isEmpty()) return@runCatching false
            outputs.any { isExternalBitstreamSinkType(it.type) }
        }.getOrDefault(false)
    }

    fun shouldUseStereoPcm(
        mode: String,
        hdmiCaps: HdmiAudioCapabilitySummary,
        forceStereoPcm: Boolean = false
    ): Boolean {
        if (forceStereoPcm) return true
        return when (mode.lowercase()) {
            "pcm" -> true
            "force" -> false
            else -> !hdmiCaps.hasExternalBitstreamSink || !hdmiCaps.supportsPassthrough
        }
    }

    fun detectCapabilities(context: Context): HdmiAudioCapabilitySummary {
        val detected = mutableListOf<String>()
        val hasExternalSink = hasExternalBitstreamOutputRoute(context)
        val platformAttrs = PlatformAudioAttributes.Builder()
            .setUsage(PlatformAudioAttributes.USAGE_MEDIA)
            .setContentType(PlatformAudioAttributes.CONTENT_TYPE_MOVIE)
            .build()
        val legacyCaps = runCatching {
            AudioCapabilities.getCapabilities(context, Media3AudioAttributes.DEFAULT, null)
        }.getOrNull()

        fun isEncodingSupported(encoding: Int, channelMask: Int = AudioFormat.CHANNEL_OUT_5POINT1): Boolean {
            return runCatching {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                        val fmt = AudioFormat.Builder()
                            .setEncoding(encoding)
                            .setSampleRate(48_000)
                            .setChannelMask(channelMask)
                            .build()
                        AudioManager.getDirectPlaybackSupport(fmt, platformAttrs) !=
                            AudioManager.DIRECT_PLAYBACK_NOT_SUPPORTED
                    }
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                        val fmt = AudioFormat.Builder()
                            .setEncoding(encoding)
                            .setSampleRate(48_000)
                            .setChannelMask(channelMask)
                            .build()
                        @Suppress("DEPRECATION")
                        AudioTrack.isDirectPlaybackSupported(fmt, platformAttrs)
                    }
                    else -> legacyCaps?.supportsEncoding(encoding) == true
                }
            }.getOrDefault(false)
        }

        if (isEncodingSupported(AudioFormat.ENCODING_AC3)) detected += "AC3"
        if (isEncodingSupported(AudioFormat.ENCODING_E_AC3)) detected += "E-AC3"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            isEncodingSupported(AudioFormat.ENCODING_E_AC3_JOC)
        ) {
            detected += "Atmos"
        }
        if (isEncodingSupported(AudioFormat.ENCODING_DTS)) detected += "DTS"
        if (isEncodingSupported(AudioFormat.ENCODING_DTS_HD)) detected += "DTS-HD"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            isEncodingSupported(AudioFormat.ENCODING_DOLBY_TRUEHD, AudioFormat.CHANNEL_OUT_7POINT1_SURROUND)
        ) {
            detected += "TrueHD"
        }

        return HdmiAudioCapabilitySummary(
            supportedLabels = if (hasExternalSink) detected else emptyList(),
            supportsPassthrough = hasExternalSink && detected.isNotEmpty(),
            hasExternalBitstreamSink = hasExternalSink
        )
    }

    /**
     * Explicit ITU-R BS.775 stereo downmix matrices (input-major ordering: `coeff[in * 2 + out]`).
     * Works around upstream Media3 bug `androidx/media#3646` where
     * `ChannelMixingMatrix.createForConstantPower(inputChannels, 2)` orders coefficients by output
     * channel instead of input channel, dropping the center dialogue channel in 5.1/7.1 streams.
     */
    internal fun createStereoDownmixMatrix(inputChannels: Int): ChannelMixingMatrix {
        val c = 0.70710677f // 1 / sqrt(2) (-3 dB)
        val coeffs: FloatArray = when (inputChannels) {
            // FL, FR, FC
            3 -> floatArrayOf(
                1f, 0f,
                0f, 1f,
                c, c
            )
            // FL, FR, BL, BR
            4 -> floatArrayOf(
                1f, 0f,
                0f, 1f,
                c, 0f,
                0f, c
            )
            // FL, FR, FC, BL, BR
            5 -> floatArrayOf(
                1f, 0f,
                0f, 1f,
                c, c,
                c, 0f,
                0f, c
            )
            // FL, FR, FC, LFE, BL, BR (5.1)
            6 -> floatArrayOf(
                1f, 0f,
                0f, 1f,
                c, c,
                0f, 0f,
                c, 0f,
                0f, c
            )
            // FL, FR, FC, LFE, BL, BR, BC (6.1)
            7 -> floatArrayOf(
                1f, 0f,
                0f, 1f,
                c, c,
                0f, 0f,
                c, 0f,
                0f, c,
                0.5f, 0.5f
            )
            // FL, FR, FC, LFE, BL, BR, SL, SR (7.1)
            8 -> floatArrayOf(
                1f, 0f,
                0f, 1f,
                c, c,
                0f, 0f,
                0.5f, 0f,
                0f, 0.5f,
                0.5f, 0f,
                0f, 0.5f
            )
            else -> throw IllegalArgumentException("Unsupported surround channel count: $inputChannels")
        }
        return ChannelMixingMatrix(inputChannels, 2, coeffs).scaleBy(c)
    }

    fun buildStereoDownmixProcessor(): ChannelMixingAudioProcessor {
        return ChannelMixingAudioProcessor().apply {
            for (inputChannels in intArrayOf(3, 4, 5, 6, 7, 8)) {
                runCatching {
                    putChannelMixingMatrix(createStereoDownmixMatrix(inputChannels))
                }
            }
        }
    }

    fun buildAudioSink(
        context: Context,
        mode: String,
        enableFloatOutput: Boolean,
        enableAudioTrackPlaybackParams: Boolean,
        forceStereoPcm: Boolean = false,
        hdmiCaps: HdmiAudioCapabilitySummary = detectCapabilities(context)
    ): DefaultAudioSink {
        val useStereoPcm = shouldUseStereoPcm(mode, hdmiCaps, forceStereoPcm)
        val builder = DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)

        if (useStereoPcm) {
            @Suppress("DEPRECATION")
            builder.setAudioCapabilities(AudioCapabilities.DEFAULT_AUDIO_CAPABILITIES)
            builder.setAudioProcessors(arrayOf<AudioProcessor>(buildStereoDownmixProcessor()))
        } else if (mode.equals("force", ignoreCase = true)) {
            val encodings = mutableListOf(
                C.ENCODING_PCM_16BIT,
                C.ENCODING_AC3,
                C.ENCODING_E_AC3,
                C.ENCODING_DTS,
                C.ENCODING_DTS_HD
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                encodings += C.ENCODING_E_AC3_JOC
                encodings += C.ENCODING_DOLBY_TRUEHD
            }
            @Suppress("DEPRECATION")
            builder.setAudioCapabilities(AudioCapabilities(encodings.toIntArray(), 8))
        }
        // Else "auto" with an external HDMI/ARC/eARC/optical sink: preserve Media3's live sink detection
        return builder.build()
    }

    fun isCompressedBitstreamMime(mimeType: String?): Boolean {
        if (mimeType.isNullOrBlank()) return false
        return when (mimeType.lowercase()) {
            MimeTypes.AUDIO_AC3,
            MimeTypes.AUDIO_E_AC3,
            MimeTypes.AUDIO_E_AC3_JOC,
            MimeTypes.AUDIO_DTS,
            MimeTypes.AUDIO_DTS_HD,
            MimeTypes.AUDIO_DTS_X,
            MimeTypes.AUDIO_TRUEHD -> true
            else -> false
        }
    }
}

/**
 * Matches Android TV / Google TV display refresh rate to native cinema frame rate (e.g. 23.976/24/25/50/60Hz)
 * for judder-free playback, restoring the default display mode on player exit.
 */
object TvFrameRateMatcher {
    fun matchFrameRate(activity: Activity?, videoFps: Float): Float? {
        if (activity == null || videoFps < 15f || videoFps > 125f) return null
        return runCatching {
            val win = activity.window ?: return@runCatching null
            val display: Display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager.defaultDisplay
            } ?: return@runCatching null

            val currentMode = display.mode ?: return@runCatching null
            val sameResModes = display.supportedModes.filter { mode ->
                mode.physicalWidth == currentMode.physicalWidth &&
                    mode.physicalHeight == currentMode.physicalHeight
            }
            if (sameResModes.size <= 1) return@runCatching null

            var bestMode: Display.Mode? = null
            var bestScore = Float.MAX_VALUE
            for (mode in sameResModes) {
                val hz = mode.refreshRate
                for (mult in 1..5) {
                    val target = videoFps * mult
                    val diff = abs(hz - target)
                    if (diff <= 0.15f) {
                        // Prefer exact 1x match (23.976Hz) or clean 2x/5x integer multiples
                        val penalty = diff * 10f + (mult - 1) * 0.25f
                        if (penalty < bestScore) {
                            bestScore = penalty
                            bestMode = mode
                        }
                    }
                }
            }

            val chosen = bestMode ?: return@runCatching null
            if (chosen.modeId == currentMode.modeId) return@runCatching null
            val lp = win.attributes
            lp.preferredDisplayModeId = chosen.modeId
            win.attributes = lp
            chosen.refreshRate
        }.getOrNull()
    }

    fun restoreDefaultMode(activity: Activity?) {
        if (activity == null) return
        runCatching {
            val win = activity.window ?: return@runCatching
            val lp = win.attributes
            if (lp.preferredDisplayModeId != 0) {
                lp.preferredDisplayModeId = 0
                win.attributes = lp
            }
        }
    }
}

/**
 * Real-time dialogue boost / late-night dynamic range compression backed by Android's native
 * LoudnessEnhancer and DynamicsProcessing DSP (API 28+).
 */
class AudioBoostController {
    private var enhancer: LoudnessEnhancer? = null
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var attachedSessionId: Int = 0

    fun applyBoost(audioSessionId: Int, boostDb: Int, nightMode: Boolean = false) {
        if (audioSessionId == 0) return
        runCatching {
            val effectiveBoost = when {
                nightMode && boostDb <= 0 -> 4
                else -> boostDb
            }.coerceIn(0, 12)

            if (effectiveBoost <= 0 && !nightMode) {
                enhancer?.enabled = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    dynamicsProcessing?.enabled = false
                }
                return@runCatching
            }

            if (attachedSessionId != audioSessionId) {
                release()
                attachedSessionId = audioSessionId
            }

            if (effectiveBoost > 0) {
                if (enhancer == null) {
                    enhancer = LoudnessEnhancer(audioSessionId)
                }
                enhancer?.setTargetGain(effectiveBoost * 100)
                enhancer?.enabled = true
            } else {
                enhancer?.enabled = false
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                if (nightMode) {
                    if (dynamicsProcessing == null) {
                        val config = DynamicsProcessing.Config.Builder(
                            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                            2,
                            false, 0,
                            false, 0,
                            false, 0,
                            true // Limiter keeps loud explosions / peaks gentle for late-night viewing
                        ).build()
                        val dp = DynamicsProcessing(0, audioSessionId, config)
                        val limiter = DynamicsProcessing.Limiter(
                            /* inUse = */ true,
                            /* enabled = */ true,
                            /* linkGroup = */ 0,
                            /* attackTime = */ 2f,
                            /* releaseTime = */ 120f,
                            /* ratio = */ 8f,
                            /* threshold = */ -10f,
                            /* postGain = */ 3f
                        )
                        dp.setLimiterAllChannelsTo(limiter)
                        dynamicsProcessing = dp
                    }
                    dynamicsProcessing?.enabled = true
                } else {
                    dynamicsProcessing?.enabled = false
                }
            }
        }
    }

    fun release() {
        runCatching { enhancer?.release() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { dynamicsProcessing?.release() }
        }
        enhancer = null
        dynamicsProcessing = null
        attachedSessionId = 0
    }
}

object LanguageCatalog {
    val audioOptions: List<Pair<String, String>> = listOf(
        "auto" to "Device Default",
        "eng" to "English",
        "jpn" to "Japanese",
        "hin" to "Hindi",
        "spa" to "Spanish",
        "fra" to "French",
        "deu" to "German",
        "kor" to "Korean"
    )

    val subtitleOptions: List<Pair<String, String>> = listOf(
        "off" to "Off",
        "eng" to "English",
        "spa" to "Spanish",
        "fra" to "French",
        "deu" to "German",
        "hin" to "Hindi",
        "jpn" to "Japanese",
        "kor" to "Korean"
    )

    fun toIso2(code: String): String? {
        val normalized = code.trim().lowercase().substringBefore('-').substringBefore('_')
        if (normalized.isBlank() || normalized == "auto" || normalized == "off" || normalized == "und") {
            return null
        }
        return when (normalized) {
            "eng" -> "en"
            "jpn" -> "ja"
            "hin" -> "hi"
            "spa" -> "es"
            "fra", "fre" -> "fr"
            "deu", "ger" -> "de"
            "kor" -> "ko"
            "ita" -> "it"
            "por" -> "pt"
            "rus" -> "ru"
            "zho", "chi" -> "zh"
            "ara" -> "ar"
            else -> normalized
        }
    }

    fun labelFor(code: String, isSubtitle: Boolean): String {
        val list = if (isSubtitle) subtitleOptions else audioOptions
        return list.firstOrNull { it.first == code }?.second ?: code.uppercase()
    }
}
