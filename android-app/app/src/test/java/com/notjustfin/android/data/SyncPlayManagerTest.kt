package com.notjustfin.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncPlayManagerTest {

    @Test
    fun buildWebSocketUrlNormalizesHttpAndHttpsToWsAndWss() {
        val httpsSession = ServerSession(
            serverUrl = "https://jellyfin.example.org/",
            serverName = "Test Server",
            userId = "u1",
            username = "alex",
            accessToken = "tok+1",
            deviceId = "dev 1"
        )
        val wssUrl = SyncPlayManager.buildWebSocketUrl(httpsSession)
        assertTrue(wssUrl.startsWith("wss://jellyfin.example.org/socket?"))
        assertTrue(wssUrl.contains("api_key="))
        assertTrue(wssUrl.contains("deviceId="))

        val httpSession = httpsSession.copy(serverUrl = "http://192.168.1.20:8096")
        val wsUrl = SyncPlayManager.buildWebSocketUrl(httpSession)
        assertTrue(wsUrl.startsWith("ws://192.168.1.20:8096/socket?"))
    }

    @Test
    fun ticksAndMillisecondsConvertAccurately() {
        assertEquals(0L, SyncPlayManager.ticksToMs(-100L))
        assertEquals(12_500L, SyncPlayManager.ticksToMs(125_000_000L))
        assertEquals(125_000_000L, SyncPlayManager.msToTicks(12_500L))
        assertEquals(0L, SyncPlayManager.msToTicks(-50L))
    }

    @Test
    fun driftCorrectionAddsElapsedAndHalfRttOnlyWhenPlaying() {
        val pausedTarget = SyncPlayManager.computeDriftCorrectedTargetMs(
            targetPositionMs = 60_000L,
            whenEpochMs = 1_000L,
            nowEpochMs = 1_500L,
            isPlaying = false,
            roundTripMs = 120L
        )
        assertEquals(60_000L, pausedTarget)

        val playingTarget = SyncPlayManager.computeDriftCorrectedTargetMs(
            targetPositionMs = 60_000L,
            whenEpochMs = 1_000L,
            nowEpochMs = 1_500L,
            isPlaying = true,
            roundTripMs = 120L
        )
        // 60_000 + 500ms elapsed + 60ms half-RTT = 60_560ms
        assertEquals(60_560L, playingTarget)
    }

    @Test
    fun driftThresholdAndEchoSuppressionBehaveDeterministically() {
        assertFalse(SyncPlayManager.shouldSeekForDrift(localPositionMs = 60_800L, expectedPositionMs = 60_000L))
        assertTrue(SyncPlayManager.shouldSeekForDrift(localPositionMs = 62_000L, expectedPositionMs = 60_000L))

        SyncPlayManager.markIncomingCommandApplied(windowMs = 2000L)
        assertTrue(SyncPlayManager.shouldSuppressOutgoingCommand())
        assertFalse(SyncPlayManager.shouldSuppressOutgoingCommand(nowMs = System.currentTimeMillis() + 5_000L))
    }
}
