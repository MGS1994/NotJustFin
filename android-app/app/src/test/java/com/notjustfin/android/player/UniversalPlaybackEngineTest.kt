package com.notjustfin.android.player

import androidx.media3.common.PlaybackException
import com.notjustfin.android.data.AppUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalPlaybackEngineTest {

    @Test
    fun smartAutoRoutesSmbHdrOnSdrDisplayToBuiltInMpvWithToneMapping() {
        val sdrDisplay = DisplayDynamicRangeCaps(
            supportsDolbyVision = false,
            supportsHdr10 = false,
            supportsHdr10Plus = false,
            supportsHlg = false
        )
        val decision = PlayerEngineRouter.decideInitialEngine(
            enginePreference = "auto",
            isSmb = true,
            isOffline = false,
            fileNameOrPath = "Movies/Dune.Part.Two.2024.2160p.HDR10.mkv",
            displayCaps = sdrDisplay
        )
        assertEquals(ActivePlayerEngine.MPV, decision.engine)
        assertTrue(decision.enableGpuToneMapping)
    }

    @Test
    fun smartAutoKeepsExoPlayerForSmbHdrOnHdrCapableDisplay() {
        val hdrTv = DisplayDynamicRangeCaps(
            supportsDolbyVision = false,
            supportsHdr10 = true,
            supportsHdr10Plus = false,
            supportsHlg = true
        )
        val decision = PlayerEngineRouter.decideInitialEngine(
            enginePreference = "auto",
            isSmb = true,
            isOffline = false,
            fileNameOrPath = "Movies/Dune.Part.Two.2024.2160p.HDR10.mkv",
            displayCaps = hdrTv
        )
        assertEquals(ActivePlayerEngine.EXOPLAYER, decision.engine)
        assertFalse(decision.enableGpuToneMapping)
    }

    @Test
    fun smartAutoRoutesDolbyVisionProfile5OnNonDvDisplayToMpv() {
        val hdr10OnlyTv = DisplayDynamicRangeCaps(supportsDolbyVision = false, supportsHdr10 = true)
        val decision = PlayerEngineRouter.decideInitialEngine(
            enginePreference = "auto",
            isSmb = false,
            isOffline = false,
            hdrHint = "Dolby Vision",
            isDolbyVisionProfile5 = true,
            displayCaps = hdr10OnlyTv
        )
        assertEquals(ActivePlayerEngine.MPV, decision.engine)
        assertTrue(decision.enableGpuToneMapping)
    }

    @Test
    fun smartAutoRoutesLegacyContainersAndHi10pAnimeAndStyledAssToMpv() {
        val hdrTv = DisplayDynamicRangeCaps(supportsHdr10 = true)

        val aviDecision = PlayerEngineRouter.decideInitialEngine(
            enginePreference = "auto",
            isSmb = true,
            isOffline = false,
            fileNameOrPath = "Classics/OldMovie.avi",
            displayCaps = hdrTv
        )
        assertEquals(ActivePlayerEngine.MPV, aviDecision.engine)

        val hi10pDecision = PlayerEngineRouter.decideInitialEngine(
            enginePreference = "auto",
            isSmb = true,
            isOffline = false,
            fileNameOrPath = "Anime/[SubGroup] Show - 01 [BD 1080p Hi10P].mkv",
            displayCaps = hdrTv
        )
        assertEquals(ActivePlayerEngine.MPV, hi10pDecision.engine)

        val assDecision = PlayerEngineRouter.decideInitialEngine(
            enginePreference = "auto",
            isSmb = false,
            isOffline = false,
            fileNameOrPath = "Anime/Episode01.mkv",
            preserveEmbeddedAssStyles = true,
            hasStyledAssSubtitles = true,
            displayCaps = hdrTv
        )
        assertEquals(ActivePlayerEngine.MPV, assDecision.engine)
    }

    @Test
    fun manualEnginePreferenceAlwaysOverridesSmartAuto() {
        val sdrDisplay = DisplayDynamicRangeCaps()
        val forcedExo = PlayerEngineRouter.decideInitialEngine(
            enginePreference = "exoplayer",
            isSmb = true,
            isOffline = false,
            fileNameOrPath = "Movie.2160p.HDR10.mkv",
            displayCaps = sdrDisplay
        )
        assertEquals(ActivePlayerEngine.EXOPLAYER, forcedExo.engine)

        val forcedMpv = PlayerEngineRouter.decideInitialEngine(
            enginePreference = "mpv",
            isSmb = false,
            isOffline = false,
            fileNameOrPath = "Simple1080p.mp4",
            displayCaps = DisplayDynamicRangeCaps(supportsHdr10 = true)
        )
        assertEquals(ActivePlayerEngine.MPV, forcedMpv.engine)
    }

    @Test
    fun exoErrorFallbackTriggersOnlyInAutoModeBeforeMpvAttempt() {
        assertTrue(
            PlayerEngineRouter.shouldAutoFallbackOnExoError(
                enginePreference = "auto",
                errorCode = PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                alreadyTriedMpv = false
            )
        )
        assertTrue(
            PlayerEngineRouter.shouldAutoFallbackOnExoError(
                enginePreference = "auto",
                errorCode = PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
                alreadyTriedMpv = false
            )
        )
        assertFalse(
            PlayerEngineRouter.shouldAutoFallbackOnExoError(
                enginePreference = "auto",
                errorCode = PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                alreadyTriedMpv = true
            )
        )
        assertFalse(
            PlayerEngineRouter.shouldAutoFallbackOnExoError(
                enginePreference = "exoplayer",
                errorCode = PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                alreadyTriedMpv = false
            )
        )
        assertFalse(
            PlayerEngineRouter.shouldAutoFallbackOnExoError(
                enginePreference = "auto",
                errorCode = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                alreadyTriedMpv = false
            )
        )
        // Media3 MKV/SSA extractor crash wrapped in ERROR_CODE_IO_UNSPECIFIED must auto-fallback to MPV
        assertTrue(
            PlayerEngineRouter.shouldAutoFallbackOnExoError(
                enginePreference = "auto",
                errorCode = PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                alreadyTriedMpv = false,
                cause = RuntimeException("Loader error", IndexOutOfBoundsException("index (0) must be less than size (0)"))
            )
        )
        // Genuine SMB/network IOException without extractor crash must NOT force MPV fallback
        assertFalse(
            PlayerEngineRouter.shouldAutoFallbackOnExoError(
                enginePreference = "auto",
                errorCode = PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                alreadyTriedMpv = false,
                cause = java.io.IOException("Connection timed out")
            )
        )
    }

    @Test
    fun smbLoopbackProxyBuildsCleanAsciiStreamSegmentForSpecialFilenames() {
        assertEquals(
            "stream.mkv",
            SmbLoopbackProxyEngine.buildCleanAsciiStreamSegment(
                "The World's Strongest Witch - S01E01 - I Tried Using the Internet! WEBDL-1080p.mkv"
            )
        )
        assertEquals(
            "stream.mp4",
            SmbLoopbackProxyEngine.buildCleanAsciiStreamSegment("Movie [2024] (4K HDR).MP4")
        )
        assertEquals(
            "stream.mkv",
            SmbLoopbackProxyEngine.buildCleanAsciiStreamSegment("no_extension_file")
        )
    }

    @Test
    fun mpvHttpHeaderFormatterStripsCommaContainingAuthHeadersAndKeepsToken() {
        val jellyfinHeaders = linkedMapOf(
            "Authorization" to """MediaBrowser Client="NotJustFin", Device="Android", DeviceId="abc", Version="1.0", Token="tok123"""",
            "X-Emby-Token" to "tok123"
        )
        assertEquals(
            "X-Emby-Token: tok123",
            MpvPlayerController.formatMpvHttpHeaderFields(jellyfinHeaders)
        )
        assertEquals("", MpvPlayerController.formatMpvHttpHeaderFields(emptyMap()))
        assertEquals(
            "X-Safe: ok",
            MpvPlayerController.formatMpvHttpHeaderFields(
                linkedMapOf(
                    "X-Bad" to "line1\r\nInjected: yes",
                    "X-Safe" to "ok"
                )
            )
        )
    }

    @Test
    fun cinemaFormatBadgeResolvesHdrDolbyVisionAndImmersiveAudioCombinations() {
        val dvAtmos = CinemaFormatBadgeResolver.resolve(
            hdrTag = "Dolby Vision",
            audioCodec = "Dolby Atmos"
        )
        assertEquals(CinemaVideoBadge.DOLBY_VISION, dvAtmos.video)
        assertEquals(CinemaAudioBadge.DOLBY_ATMOS, dvAtmos.audio)
        assertEquals("DOLBY VISION", dvAtmos.videoDisplayText)
        assertFalse(dvAtmos.isEmpty)

        val toneMappedHdr = CinemaFormatBadgeResolver.resolve(
            hdrTag = "HDR10 (Tone-Mapped)",
            audioCodec = "DTS-HD MA",
            isToneMapped = true
        )
        assertEquals(CinemaVideoBadge.HDR10, toneMappedHdr.video)
        assertEquals(CinemaAudioBadge.DTS_HD_MA, toneMappedHdr.audio)
        assertEquals("HDR10 · TONE-MAPPED", toneMappedHdr.videoDisplayText)

        val hlgTrueHd = CinemaFormatBadgeResolver.resolve(
            hdrTag = "HLG",
            audioCodec = "TrueHD"
        )
        assertEquals(CinemaVideoBadge.HLG, hlgTrueHd.video)
        assertEquals(CinemaAudioBadge.DOLBY_TRUEHD, hlgTrueHd.audio)

        val sdrStereo = CinemaFormatBadgeResolver.resolve(
            hdrTag = "",
            videoCodec = "AVC (H.264)",
            audioCodec = "AAC",
            audioHint = "Stereo",
            fileNameOrPath = "Sitcom.S01E01.1080p.mkv"
        )
        assertTrue(sdrStereo.isEmpty)
        assertNull(sdrStereo.video)
        assertNull(sdrStereo.audio)
    }

    @Test
    fun appUpdaterSelectsMatchingAbiOrSafeUniversalFallback() {
        val splitReleaseAssets = listOf(
            AppUpdater.ApkAssetCandidate("NotJustFin-v1.0.0-arm64-v8a.apk", "https://github.com/MGS1994/NotJustFin/releases/download/v1.0.0/arm64.apk", 22_000_000L),
            AppUpdater.ApkAssetCandidate("NotJustFin-v1.0.0-armeabi-v7a.apk", "https://github.com/MGS1994/NotJustFin/releases/download/v1.0.0/arm32.apk", 20_000_000L),
            AppUpdater.ApkAssetCandidate("NotJustFin-v1.0.0-universal.apk", "https://github.com/MGS1994/NotJustFin/releases/download/v1.0.0/universal.apk", 40_000_000L)
        )

        val picked64 = AppUpdater.selectBestApkAsset(splitReleaseAssets, listOf("arm64-v8a", "armeabi-v7a"))
        assertEquals("NotJustFin-v1.0.0-arm64-v8a.apk", picked64?.name)

        // 32-bit Android TV stick must pick armeabi-v7a, NEVER alphabetical arm64-v8a
        val picked32 = AppUpdater.selectBestApkAsset(splitReleaseAssets, listOf("armeabi-v7a", "armeabi"))
        assertEquals("NotJustFin-v1.0.0-armeabi-v7a.apk", picked32?.name)

        // Single universal APK works on every device
        val universalOnly = listOf(
            AppUpdater.ApkAssetCandidate("NotJustFin-v1.0.0.apk", "https://github.com/MGS1994/NotJustFin/releases/download/v1.0.0/NotJustFin-v1.0.0.apk", 38_000_000L)
        )
        assertEquals("NotJustFin-v1.0.0.apk", AppUpdater.selectBestApkAsset(universalOnly, listOf("armeabi-v7a"))?.name)

        // Incompatible ABI-only asset is rejected instead of downloading a broken APK
        val arm64Only = listOf(splitReleaseAssets.first())
        assertNull(AppUpdater.selectBestApkAsset(arm64Only, listOf("armeabi-v7a")))
    }

    @Test
    fun mpvAudioSpdifOptionMapsPassthroughModesAndHdmiCapabilities() {
        val fullAvr = HdmiAudioCapabilitySummary(
            supportedLabels = listOf("AC3", "E-AC3", "Atmos", "DTS", "DTS-HD", "TrueHD"),
            supportsPassthrough = true
        )
        val ddOnlyBar = HdmiAudioCapabilitySummary(
            supportedLabels = listOf("AC3", "E-AC3"),
            supportsPassthrough = true
        )
        val stereoTv = HdmiAudioCapabilitySummary(
            supportedLabels = emptyList(),
            supportsPassthrough = false
        )

        assertEquals("", MpvPlayerController.buildAudioSpdifOption("pcm", fullAvr))
        assertEquals("ac3,eac3,dts,dts-hd,truehd", MpvPlayerController.buildAudioSpdifOption("force", stereoTv))
        assertEquals("", MpvPlayerController.buildAudioSpdifOption("auto", stereoTv))
        assertEquals("ac3,eac3", MpvPlayerController.buildAudioSpdifOption("auto", ddOnlyBar))
        assertEquals("ac3,eac3,dts,dts-hd,truehd", MpvPlayerController.buildAudioSpdifOption("auto", fullAvr))
        assertEquals("", MpvPlayerController.buildAudioSpdifOption("auto", fullAvr, forceStereoDownmix = true))

        assertEquals("stereo", MpvPlayerController.resolveAudioChannelLayout("auto", stereoTv))
        assertEquals("stereo", MpvPlayerController.resolveAudioChannelLayout("auto", fullAvr, forceStereoDownmix = true))
        assertEquals("auto-safe", MpvPlayerController.resolveAudioChannelLayout("auto", fullAvr))
        assertEquals("stereo", MpvPlayerController.resolveAudioChannelLayout("pcm", fullAvr))
    }

    @Test
    fun exoRecoveryLadderTriesDvToHevcAndStereoPcmBeforeMpv() {
        val dvFirst = PlayerEngineRouter.nextExoRecoveryAction(
            enginePreference = "auto",
            errorCode = PlaybackException.ERROR_CODE_DECODING_FAILED,
            isDolbyVisionStream = true,
            isDolbyVisionProfile5 = false,
            alreadyForcedDvToHevc = false,
            alreadyForcedStereoPcm = false,
            alreadyPreferExtensionDecoders = false,
            alreadyTriedMpv = false
        )
        assertEquals(PlayerEngineRouter.ExoRecoveryAction.RETRY_DV_TO_HEVC, dvFirst)

        val audioAfterDv = PlayerEngineRouter.nextExoRecoveryAction(
            enginePreference = "auto",
            errorCode = PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
            isDolbyVisionStream = true,
            isDolbyVisionProfile5 = false,
            alreadyForcedDvToHevc = true,
            alreadyForcedStereoPcm = false,
            alreadyPreferExtensionDecoders = false,
            alreadyTriedMpv = false
        )
        assertEquals(PlayerEngineRouter.ExoRecoveryAction.RETRY_STEREO_PCM_AND_FFMPEG, audioAfterDv)

        val mpvAfterExoRetries = PlayerEngineRouter.nextExoRecoveryAction(
            enginePreference = "auto",
            errorCode = PlaybackException.ERROR_CODE_DECODING_FAILED,
            isDolbyVisionStream = true,
            isDolbyVisionProfile5 = false,
            alreadyForcedDvToHevc = true,
            alreadyForcedStereoPcm = true,
            alreadyPreferExtensionDecoders = true,
            alreadyTriedMpv = false
        )
        assertEquals(PlayerEngineRouter.ExoRecoveryAction.FALLBACK_MPV, mpvAfterExoRetries)
    }
}
