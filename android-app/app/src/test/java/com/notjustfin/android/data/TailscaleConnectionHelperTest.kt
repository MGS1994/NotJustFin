package com.notjustfin.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TailscaleConnectionHelperTest {

    @Test
    fun detectsTailscaleCgnatIpv4RangeBoundaries() {
        assertFalse(TailscaleConnectionHelper.isTailscaleHost("100.63.255.255"))
        assertTrue(TailscaleConnectionHelper.isTailscaleHost("100.64.0.0"))
        assertTrue(TailscaleConnectionHelper.isTailscaleHost("100.88.12.34"))
        assertTrue(TailscaleConnectionHelper.isTailscaleHost("100.127.255.255"))
        assertFalse(TailscaleConnectionHelper.isTailscaleHost("100.128.0.0"))
        assertFalse(TailscaleConnectionHelper.isTailscaleHost("192.168.1.50"))
    }

    @Test
    fun detectsTailscaleMagicDnsAndIpv6() {
        assertTrue(TailscaleConnectionHelper.isTailscaleUrl("https://jellyfin.my-tailnet.ts.net"))
        assertTrue(TailscaleConnectionHelper.isTailscaleUrl("http://nas.tail1234.ts.net:8096"))
        assertTrue(TailscaleConnectionHelper.isTailscaleUrl("http://[fd7a:115c:a1e0::1]:8096"))
        assertFalse(TailscaleConnectionHelper.isTailscaleUrl("https://media.example.com"))
    }

    @Test
    fun classifiesConnectionRoutesCorrectly() {
        assertEquals(JellyfinConnectionRoute.LAN, TailscaleConnectionHelper.routeForUrl("http://192.168.1.10:8096"))
        assertEquals(JellyfinConnectionRoute.LAN, TailscaleConnectionHelper.routeForUrl("http://10.0.0.5:8096"))
        assertEquals(JellyfinConnectionRoute.LAN, TailscaleConnectionHelper.routeForUrl("http://nas.local:8096"))
        assertEquals(JellyfinConnectionRoute.TAILSCALE, TailscaleConnectionHelper.routeForUrl("http://100.90.20.1:8096"))
        assertEquals(JellyfinConnectionRoute.TAILSCALE, TailscaleConnectionHelper.routeForUrl("https://box.tailnet.ts.net"))
        assertEquals(JellyfinConnectionRoute.REMOTE, TailscaleConnectionHelper.routeForUrl("https://jellyfin.mydomain.com"))
    }

    @Test
    fun normalizesBareIpv4WithDefaultJellyfinPort() {
        assertEquals(
            "http://100.88.12.34:8096",
            TailscaleConnectionHelper.normalizeServerUrlWithDefaultPort("100.88.12.34")
        )
        assertEquals(
            "http://100.88.12.34:8096",
            TailscaleConnectionHelper.normalizeServerUrlWithDefaultPort("http://100.88.12.34")
        )
        assertEquals(
            "http://100.88.12.34:9000",
            TailscaleConnectionHelper.normalizeServerUrlWithDefaultPort("100.88.12.34:9000")
        )
        assertEquals(
            "https://box.tailnet.ts.net",
            TailscaleConnectionHelper.normalizeServerUrlWithDefaultPort("https://box.tailnet.ts.net")
        )
    }

    @Test
    fun candidateUrlsAlwaysPreferLanFirstAndProfileKeyStaysStable() {
        val lanSession = ServerSession(
            serverUrl = "http://192.168.1.10:8096",
            serverName = "Home",
            userId = "u1",
            username = "alex",
            accessToken = "tok",
            deviceId = "dev1",
            primaryServerUrl = "http://192.168.1.10:8096",
            lanServerUrl = "http://192.168.1.10:8096",
            tailscaleServerUrl = "http://100.88.12.34:8096"
        )
        val switchedToTailscale = lanSession.copy(serverUrl = "http://100.88.12.34:8096")

        assertEquals(lanSession.profileKey, switchedToTailscale.profileKey)
        assertFalse(lanSession.isConnectedViaTailscale)
        assertTrue(switchedToTailscale.isConnectedViaTailscale)
        assertTrue(switchedToTailscale.hasFailover)

        assertEquals(
            listOf("http://192.168.1.10:8096", "http://100.88.12.34:8096"),
            TailscaleConnectionHelper.candidateUrlsFor(switchedToTailscale)
        )
    }

    @Test
    fun errorHintMentionsTailscaleOnlyForTailscaleUrls() {
        val tsHint = TailscaleConnectionHelper.tailscaleErrorHint("http://100.88.12.34:8096", "Timed out")
        assertTrue(tsHint.contains("Tailscale", ignoreCase = true))

        val lanHint = TailscaleConnectionHelper.tailscaleErrorHint("http://192.168.1.10:8096", "Timed out")
        assertEquals("Timed out", lanHint)
    }

    @Test
    fun legacyServerSessionGsonDeserializationDoesNotCrashOnHashCode() {
        val legacyJson = """
            {
              "serverUrl": "http://192.168.1.10:8096",
              "serverName": "Home Jellyfin",
              "userId": "u1",
              "username": "alex",
              "accessToken": "tok-123",
              "deviceId": "dev-1"
            }
        """.trimIndent()
        val parsed = com.google.gson.Gson().fromJson(legacyJson, ServerSession::class.java)
        // Before the fix, Kotlin's generated hashCode() threw NullPointerException on null primaryServerUrl/lanServerUrl/tailscaleServerUrl
        val hash = parsed.hashCode()
        assertEquals(hash, parsed.copy().hashCode())
        assertTrue(parsed == parsed.copy())
        assertTrue(parsed.toString().contains("Home Jellyfin"))
        assertEquals("http://192.168.1.10:8096|u1", parsed.profileKey)
        assertEquals("http://192.168.1.10:8096", parsed.safeLanServerUrl)
        assertEquals("", parsed.safeTailscaleServerUrl)
        assertFalse(parsed.isConnectedViaTailscale)
    }
}
