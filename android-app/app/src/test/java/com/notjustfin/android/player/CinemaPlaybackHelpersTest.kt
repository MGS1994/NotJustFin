package com.notjustfin.android.player

import android.media.AudioDeviceInfo
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import com.notjustfin.android.data.JellyfinItem
import com.notjustfin.android.data.MediaSourceInfo
import com.notjustfin.android.data.MediaStreamInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(UnstableApi::class)
class CinemaPlaybackHelpersTest {

    @Test
    fun detectsDolbyVisionProfile5AcrossCodecAndMetadataFormats() {
        assertTrue(DisplayHdrCapabilitiesHelper.isDolbyVisionProfile5("dvhe.05.06"))
        assertTrue(DisplayHdrCapabilitiesHelper.isDolbyVisionProfile5("dvh1.05.09"))
        assertTrue(DisplayHdrCapabilitiesHelper.isDolbyVisionProfile5("dav1.05.01"))
        assertTrue(DisplayHdrCapabilitiesHelper.isDolbyVisionProfile5("4K Dolby Vision Profile 5"))
        assertTrue(DisplayHdrCapabilitiesHelper.isDolbyVisionProfile5("HEVC DVP5"))

        assertFalse(DisplayHdrCapabilitiesHelper.isDolbyVisionProfile5("dvhe.07.06"))
        assertFalse(DisplayHdrCapabilitiesHelper.isDolbyVisionProfile5("dvhe.08.06"))
        assertFalse(DisplayHdrCapabilitiesHelper.isDolbyVisionProfile5("hvc1.2.4.L153.B0"))
        assertFalse(DisplayHdrCapabilitiesHelper.isDolbyVisionProfile5(null))
        assertFalse(DisplayHdrCapabilitiesHelper.isDolbyVisionProfile5(""))
    }

    @Test
    fun jellyfinItemProfile5InspectionReadsVideoMediaStream() {
        val profile5Item = JellyfinItem(
            rawId = "dv5-movie",
            rawName = "Profile 5 Sample",
            mediaSources = listOf(
                MediaSourceInfo(
                    rawId = "src-1",
                    rawMediaStreams = listOf(
                        MediaStreamInfo(
                            index = 0,
                            rawType = "Video",
                            codec = "hevc",
                            profile = "Main 10",
                            videoRangeType = "DOVI",
                            displayTitle = "4K HEVC Dolby Vision Profile 5"
                        )
                    )
                )
            )
        )
        val profile8Item = JellyfinItem(
            rawId = "dv8-movie",
            rawName = "Profile 8 Sample",
            mediaSources = listOf(
                MediaSourceInfo(
                    rawId = "src-2",
                    rawMediaStreams = listOf(
                        MediaStreamInfo(
                            index = 0,
                            rawType = "Video",
                            codec = "hevc",
                            profile = "Main 10",
                            videoRangeType = "DOVIWithHDR10",
                            displayTitle = "4K HEVC Dolby Vision Profile 8.1"
                        )
                    )
                )
            )
        )

        assertTrue(DisplayHdrCapabilitiesHelper.itemHasDolbyVisionProfile5(profile5Item))
        assertFalse(DisplayHdrCapabilitiesHelper.itemHasDolbyVisionProfile5(profile8Item))
        assertFalse(DisplayHdrCapabilitiesHelper.itemHasDolbyVisionProfile5(null))
    }

    @Test
    fun shouldFallbackDvToHevcRespectsModeDisplayAndProfile5Guard() {
        // Profile 5 must NEVER fall back to HEVC regardless of mode or display
        assertFalse(DisplayHdrCapabilitiesHelper.shouldFallbackDvToHevc("auto", displaySupportsDv = false, isProfile5 = true))
        assertFalse(DisplayHdrCapabilitiesHelper.shouldFallbackDvToHevc("hdr10", displaySupportsDv = false, isProfile5 = true))
        assertFalse(DisplayHdrCapabilitiesHelper.shouldFallbackDvToHevc("off", displaySupportsDv = false, isProfile5 = true))

        // Auto mode falls back only when display lacks Dolby Vision
        assertTrue(DisplayHdrCapabilitiesHelper.shouldFallbackDvToHevc("auto", displaySupportsDv = false, isProfile5 = false))
        assertFalse(DisplayHdrCapabilitiesHelper.shouldFallbackDvToHevc("auto", displaySupportsDv = true, isProfile5 = false))

        // Force HDR10 falls back even on DV displays (for Profile 7/8)
        assertTrue(DisplayHdrCapabilitiesHelper.shouldFallbackDvToHevc("hdr10", displaySupportsDv = true, isProfile5 = false))
        assertTrue(DisplayHdrCapabilitiesHelper.shouldFallbackDvToHevc("hdr10", displaySupportsDv = false, isProfile5 = false))

        // Native DV ("off") never falls back
        assertFalse(DisplayHdrCapabilitiesHelper.shouldFallbackDvToHevc("off", displaySupportsDv = false, isProfile5 = false))
        assertFalse(DisplayHdrCapabilitiesHelper.shouldFallbackDvToHevc("off", displaySupportsDv = true, isProfile5 = false))
    }

    @Test
    fun identifiesCompressedHdmiBitstreamAudioMimeTypes() {
        assertTrue(HdmiAudioCapabilitiesHelper.isCompressedBitstreamMime(MimeTypes.AUDIO_AC3))
        assertTrue(HdmiAudioCapabilitiesHelper.isCompressedBitstreamMime(MimeTypes.AUDIO_E_AC3))
        assertTrue(HdmiAudioCapabilitiesHelper.isCompressedBitstreamMime(MimeTypes.AUDIO_E_AC3_JOC))
        assertTrue(HdmiAudioCapabilitiesHelper.isCompressedBitstreamMime(MimeTypes.AUDIO_DTS))
        assertTrue(HdmiAudioCapabilitiesHelper.isCompressedBitstreamMime(MimeTypes.AUDIO_DTS_HD))
        assertTrue(HdmiAudioCapabilitiesHelper.isCompressedBitstreamMime(MimeTypes.AUDIO_DTS_X))
        assertTrue(HdmiAudioCapabilitiesHelper.isCompressedBitstreamMime(MimeTypes.AUDIO_TRUEHD))

        assertFalse(HdmiAudioCapabilitiesHelper.isCompressedBitstreamMime(MimeTypes.AUDIO_AAC))
        assertFalse(HdmiAudioCapabilitiesHelper.isCompressedBitstreamMime(MimeTypes.AUDIO_OPUS))
        assertFalse(HdmiAudioCapabilitiesHelper.isCompressedBitstreamMime(MimeTypes.AUDIO_FLAC))
        assertFalse(HdmiAudioCapabilitiesHelper.isCompressedBitstreamMime(null))
        assertFalse(HdmiAudioCapabilitiesHelper.isCompressedBitstreamMime(""))
    }

    @Test
    fun detectsDolbyVisionProfile7AndForcesHevcBaseLayerInAutoMode() {
        assertTrue(DisplayHdrCapabilitiesHelper.isDolbyVisionProfile7("dvhe.07.06"))
        assertTrue(DisplayHdrCapabilitiesHelper.isDolbyVisionProfile7("4K HEVC Dolby Vision Profile 7.6"))
        assertFalse(DisplayHdrCapabilitiesHelper.isDolbyVisionProfile7("dvhe.08.06"))

        val profile7Item = JellyfinItem(
            rawId = "dv7-remux",
            rawName = "The Odyssey",
            mediaSources = listOf(
                MediaSourceInfo(
                    rawId = "src-dv7",
                    rawMediaStreams = listOf(
                        MediaStreamInfo(
                            index = 0,
                            rawType = "Video",
                            codec = "hevc",
                            profile = "Main 10",
                            videoRangeType = "DOVIWithHDR10",
                            displayTitle = "4K HEVC Dolby Vision Profile 7"
                        )
                    )
                )
            )
        )
        assertTrue(DisplayHdrCapabilitiesHelper.itemHasDolbyVisionProfile7(profile7Item))
        assertTrue(
            DisplayHdrCapabilitiesHelper.shouldFallbackDvToHevc(
                mode = "auto",
                displaySupportsDv = true,
                isProfile5 = false,
                isProfile7 = true
            )
        )
        assertFalse(
            DisplayHdrCapabilitiesHelper.shouldFallbackDvToHevc(
                mode = "off",
                displaySupportsDv = true,
                isProfile5 = false,
                isProfile7 = true
            )
        )
    }

    @Test
    fun stereoPcmDownmixIsUsedForBuiltInTvSpeakersAndPcmMode() {
        val builtInTvSpeakers = HdmiAudioCapabilitySummary(
            supportedLabels = emptyList(),
            supportsPassthrough = false,
            hasExternalBitstreamSink = false
        )
        val externalArcBar = HdmiAudioCapabilitySummary(
            supportedLabels = listOf("AC3", "DTS-HD"),
            supportsPassthrough = true,
            hasExternalBitstreamSink = true
        )

        assertTrue(HdmiAudioCapabilitiesHelper.shouldUseStereoPcm("auto", builtInTvSpeakers))
        assertFalse(HdmiAudioCapabilitiesHelper.shouldUseStereoPcm("auto", externalArcBar))
        assertTrue(HdmiAudioCapabilitiesHelper.shouldUseStereoPcm("auto", externalArcBar, forceStereoPcm = true))
        assertTrue(HdmiAudioCapabilitiesHelper.shouldUseStereoPcm("pcm", externalArcBar))
        assertFalse(HdmiAudioCapabilitiesHelper.shouldUseStereoPcm("force", builtInTvSpeakers))

        assertTrue(HdmiAudioCapabilitiesHelper.isExternalBitstreamSinkType(AudioDeviceInfo.TYPE_HDMI_ARC))
        assertFalse(HdmiAudioCapabilitiesHelper.isExternalBitstreamSinkType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
        assertNotNull(HdmiAudioCapabilitiesHelper.buildStereoDownmixProcessor())
    }
}
