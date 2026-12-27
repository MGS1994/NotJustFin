package com.notjustfin.android.player

import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(UnstableApi::class)
class StereoDownmixMatrixTest {

    private val eps = 1e-4f
    private val scale = 0.70710677f

    @Test
    fun `5_1 downmix maps FL to L, FR to R, center equally to L and R, and mutes LFE`() {
        val m = HdmiAudioCapabilitiesHelper.createStereoDownmixMatrix(6)
        assertEquals(6, m.inputChannelCount)
        assertEquals(2, m.outputChannelCount)

        // FL -> L only
        assertEquals(scale, m.getMixingCoefficient(0, 0), eps)
        assertEquals(0f, m.getMixingCoefficient(0, 1), eps)

        // FR -> R only
        assertEquals(0f, m.getMixingCoefficient(1, 0), eps)
        assertEquals(scale, m.getMixingCoefficient(1, 1), eps)

        // FC (dialogue) -> equal L and R at -3 dB * scale
        val expectedCenter = scale * scale
        assertEquals(expectedCenter, m.getMixingCoefficient(2, 0), eps)
        assertEquals(expectedCenter, m.getMixingCoefficient(2, 1), eps)

        // LFE -> muted
        assertEquals(0f, m.getMixingCoefficient(3, 0), eps)
        assertEquals(0f, m.getMixingCoefficient(3, 1), eps)

        // BL -> L only, BR -> R only
        assertEquals(expectedCenter, m.getMixingCoefficient(4, 0), eps)
        assertEquals(0f, m.getMixingCoefficient(4, 1), eps)
        assertEquals(0f, m.getMixingCoefficient(5, 0), eps)
        assertEquals(expectedCenter, m.getMixingCoefficient(5, 1), eps)
    }

    @Test
    fun `7_1 downmix preserves center dialogue and mixes rear and side channels`() {
        val m = HdmiAudioCapabilitiesHelper.createStereoDownmixMatrix(8)
        assertEquals(8, m.inputChannelCount)
        assertEquals(2, m.outputChannelCount)

        assertEquals(scale, m.getMixingCoefficient(0, 0), eps)
        assertEquals(0f, m.getMixingCoefficient(0, 1), eps)
        assertEquals(0f, m.getMixingCoefficient(1, 0), eps)
        assertEquals(scale, m.getMixingCoefficient(1, 1), eps)

        val expectedCenter = scale * scale
        assertEquals(expectedCenter, m.getMixingCoefficient(2, 0), eps)
        assertEquals(expectedCenter, m.getMixingCoefficient(2, 1), eps)

        // LFE muted
        assertEquals(0f, m.getMixingCoefficient(3, 0), eps)
        assertEquals(0f, m.getMixingCoefficient(3, 1), eps)

        // BL/SL -> L, BR/SR -> R
        assertTrue(m.getMixingCoefficient(4, 0) > 0f && m.getMixingCoefficient(4, 1) == 0f)
        assertTrue(m.getMixingCoefficient(5, 0) == 0f && m.getMixingCoefficient(5, 1) > 0f)
        assertTrue(m.getMixingCoefficient(6, 0) > 0f && m.getMixingCoefficient(6, 1) == 0f)
        assertTrue(m.getMixingCoefficient(7, 0) == 0f && m.getMixingCoefficient(7, 1) > 0f)
    }

    @Test
    fun `all surround counts 3 through 8 isolate front left and front right properly`() {
        for (channels in intArrayOf(3, 4, 5, 6, 7, 8)) {
            val m = HdmiAudioCapabilitiesHelper.createStereoDownmixMatrix(channels)
            assertEquals("ch=$channels FL->L", scale, m.getMixingCoefficient(0, 0), eps)
            assertEquals("ch=$channels FL->R", 0f, m.getMixingCoefficient(0, 1), eps)
            assertEquals("ch=$channels FR->L", 0f, m.getMixingCoefficient(1, 0), eps)
            assertEquals("ch=$channels FR->R", scale, m.getMixingCoefficient(1, 1), eps)
            if (channels != 4) {
                assertTrue("ch=$channels FC->L > 0", m.getMixingCoefficient(2, 0) > 0f)
                assertEquals(
                    "ch=$channels FC balanced",
                    m.getMixingCoefficient(2, 0),
                    m.getMixingCoefficient(2, 1),
                    eps
                )
            }
        }
    }

    @Test
    fun `shouldUseStereoPcm returns true on phone auto mode without external HDMI sink`() {
        val phoneCaps = HdmiAudioCapabilitySummary(
            supportedLabels = emptyList(),
            supportsPassthrough = false,
            hasExternalBitstreamSink = false
        )
        assertTrue(
            HdmiAudioCapabilitiesHelper.shouldUseStereoPcm(
                mode = "auto",
                hdmiCaps = phoneCaps,
                forceStereoPcm = false
            )
        )
    }
}
