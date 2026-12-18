package com.notjustfin.android.tv

import com.notjustfin.android.data.ExternalMediaUriHelper
import com.notjustfin.android.data.MediaOrigin
import com.notjustfin.android.data.UnifiedMediaMapper
import com.notjustfin.android.player.ActivePlayerEngine
import com.notjustfin.android.player.PlayerEngineRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TvSearchAndExternalUriTest {

    @Test
    fun tvSearchFormatsDetailDeepLinkSubtitleAndDedupesRank() {
        assertEquals(
            "notjustfin://detail?id=jf%3Amov-123",
            TvSearchContentProvider.formatSuggestionDeepLink("jf:mov-123")
        )
        assertEquals(
            "Series · 2019 · SMB",
            TvSearchContentProvider.buildSuggestionSubtitle("Series", 2019, MediaOrigin.SMB)
        )
        assertEquals(
            "Movie · Jellyfin",
            TvSearchContentProvider.buildSuggestionSubtitle("Movie", null, MediaOrigin.JELLYFIN)
        )

        val items = listOf(
            TvVoiceSearchSuggestion("jf:1", "Dune", "Movie", 2021, MediaOrigin.JELLYFIN, "", 9_000_000L),
            TvVoiceSearchSuggestion("jf:1", "Dune Duplicate", "Movie", 2021, MediaOrigin.JELLYFIN, "", 9_000_000L),
            TvVoiceSearchSuggestion("smb:2", "  ", "Movie", 2021, MediaOrigin.SMB, "", 9_000_000L),
            TvVoiceSearchSuggestion("smb:3", "Dune (1984)", "Movie", 1984, MediaOrigin.SMB, "", 8_000_000L)
        )
        val ranked = TvSearchContentProvider.dedupeAndRankSuggestions(items, maxCount = 10)
        assertEquals(listOf("jf:1", "smb:3"), ranked.map { it.id })
    }

    @Test
    fun externalMediaUriHelperValidatesSchemesAndExtractsDisplayNames() {
        assertTrue(ExternalMediaUriHelper.isSupportedExternalMediaUri("https://cdn.example.com/Movies/Arrival%20(2016).mkv"))
        assertTrue(ExternalMediaUriHelper.isSupportedExternalMediaUri("http://192.168.1.5:8080/live.ts"))
        assertTrue(ExternalMediaUriHelper.isSupportedExternalMediaUri("rtsp://cam.local:554/stream1"))
        assertTrue(ExternalMediaUriHelper.isSupportedExternalMediaUri("content://com.android.providers.downloads/document/42"))
        assertTrue(ExternalMediaUriHelper.isSupportedExternalMediaUri("file:///sdcard/Download/sample.mp4"))

        val magnet = "magnet:?xt=urn:btih:1234567890abcdef"
        assertTrue(ExternalMediaUriHelper.isMagnetUri(magnet))
        assertFalse(ExternalMediaUriHelper.isSupportedExternalMediaUri(magnet))
        assertFalse(ExternalMediaUriHelper.isSupportedExternalMediaUri(""))

        assertEquals(
            "Arrival (2016).mkv",
            ExternalMediaUriHelper.extractDisplayName("https://cdn.example.com/Movies/Arrival%20(2016).mkv?token=abc")
        )
        assertEquals(
            "My Home Video.mp4",
            ExternalMediaUriHelper.extractDisplayName("content://media/external/video/media/99", cursorDisplayName = "My Home Video.mp4")
        )
    }

    @Test
    fun rtspStreamsRouteDirectlyToMpvAndMapToExternalOrigin() {
        val rtspItem = UnifiedMediaMapper.fromExternalUri("rtsp://192.168.1.50:554/ch01")
        assertEquals(MediaOrigin.EXTERNAL, rtspItem.origin)
        assertEquals("rtsp://192.168.1.50:554/ch01", rtspItem.externalUri)
        assertTrue(ExternalMediaUriHelper.isRtspUri(rtspItem.externalUri))

        // Even when user prefers ExoPlayer/Auto, RTSP has no Media3 RTSP module and must route to Built-in MPV
        assertEquals(
            ActivePlayerEngine.MPV,
            PlayerEngineRouter.decideInitialEngine(
                enginePreference = "exoplayer",
                isSmb = false,
                isOffline = false,
                fileNameOrPath = rtspItem.externalUri
            ).engine
        )
        assertEquals(
            ActivePlayerEngine.MPV,
            PlayerEngineRouter.decideInitialEngine(
                enginePreference = "auto",
                isSmb = false,
                isOffline = false,
                fileNameOrPath = rtspItem.externalUri
            ).engine
        )
    }
}
