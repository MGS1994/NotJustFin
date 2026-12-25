package com.notjustfin.android.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

enum class JellyfinConnectionRoute(val label: String) {
    LAN("LAN"),
    TAILSCALE("Tailscale"),
    REMOTE("Remote")
}

/**
 * Pure-JVM helpers for detecting Tailscale addresses (CGNAT 100.64.0.0/10, IPv6 fd7a:115c:a1e0::/48,
 * and MagicDNS *.ts.net), normalizing server URLs, and resolving automatic LAN <-> Tailscale failover.
 */
object TailscaleConnectionHelper {

    private val BARE_IPV4_REGEX = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")

    fun normalizeServerUrlWithDefaultPort(raw: String, defaultPort: Int = 8096): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank()) return ""
        val hasScheme = trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        val candidate = if (hasScheme) trimmed else "http://$trimmed"
        val normalized = JellyfinClient.normalizeUrl(candidate)
        val uri = runCatching { URI(normalized) }.getOrNull() ?: return normalized
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.trim().orEmpty()
        // Only append :8096 when the user supplied a bare HTTP IPv4 address without a port
        return if (scheme == "http" && uri.port == -1 && BARE_IPV4_REGEX.matches(host) && uri.rawPath.isNullOrEmpty()) {
            "http://$host:$defaultPort"
        } else {
            normalized
        }
    }

    fun extractHost(url: String?): String? {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "http://$trimmed"
        }
        return runCatching { URI(withScheme).host }.getOrNull()
            ?.trim()
            ?.trim('[', ']')
            ?.takeIf { it.isNotBlank() }
    }

    fun isTailscaleHost(host: String?): Boolean {
        val clean = host?.trim()?.trim('[', ']')?.lowercase().orEmpty()
        if (clean.isBlank()) return false
        if (clean.endsWith(".ts.net") || clean == "ts.net") return true
        if (clean.startsWith("fd7a:115c:a1e0:")) return true

        val match = BARE_IPV4_REGEX.matchEntire(clean) ?: return false
        val octets = match.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
        if (octets.size != 4 || octets.any { it !in 0..255 }) return false
        // Tailscale IPv4 CGNAT range: 100.64.0.0/10 (100.64.0.0 – 100.127.255.255)
        return octets[0] == 100 && octets[1] in 64..127
    }

    fun isTailscaleUrl(url: String?): Boolean = isTailscaleHost(extractHost(url))

    fun isLanHost(host: String?): Boolean {
        val clean = host?.trim()?.trim('[', ']')?.lowercase().orEmpty()
        if (clean.isBlank()) return false
        if (clean == "localhost" || clean.endsWith(".local") || clean.endsWith(".lan")) return true
        if (isTailscaleHost(clean)) return false

        val match = BARE_IPV4_REGEX.matchEntire(clean) ?: return false
        val o = match.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
        if (o.size != 4 || o.any { it !in 0..255 }) return false
        return o[0] == 10 ||
            o[0] == 127 ||
            (o[0] == 192 && o[1] == 168) ||
            (o[0] == 172 && o[1] in 16..31)
    }

    fun routeForUrl(url: String?): JellyfinConnectionRoute {
        val host = extractHost(url)
        return when {
            isTailscaleHost(host) -> JellyfinConnectionRoute.TAILSCALE
            isLanHost(host) -> JellyfinConnectionRoute.LAN
            else -> JellyfinConnectionRoute.REMOTE
        }
    }

    /**
     * Returns ordered, deduplicated Jellyfin candidate URLs for a session.
     * Always prefers the LAN/primary URL first (fastest at home), then Tailscale failover.
     */
    fun candidateUrlsFor(session: ServerSession): List<String> {
        val raw = listOf(
            session.safeLanServerUrl,
            session.safePrimaryServerUrl,
            session.serverUrl,
            session.safeTailscaleServerUrl
        )
        val seen = LinkedHashSet<String>()
        for (url in raw) {
            val clean = url.trim().trimEnd('/')
            if (clean.isNotBlank()) seen.add(clean)
        }
        return seen.toList()
    }

    /**
     * Probes Jellyfin `System/Info/Public` endpoints in priority order (LAN before Tailscale)
     * with a short timeout so failover feels instant when leaving or returning home.
     */
    suspend fun resolveReachableServerUrl(
        candidates: List<String>,
        probeTimeoutMs: Long = 2_000L
    ): String? = withContext(Dispatchers.IO) {
        if (candidates.isEmpty()) return@withContext null
        if (candidates.size == 1) return@withContext candidates.first()

        val probeClient = JellyfinClient.newHttpClientBuilder()
            .connectTimeout(probeTimeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(probeTimeoutMs, TimeUnit.MILLISECONDS)
            .callTimeout(probeTimeoutMs + 500L, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()

        for (baseUrl in candidates) {
            val url = "${baseUrl.trimEnd('/')}/System/Info/Public"
            val reachable = runCatching {
                val request = Request.Builder().url(url).get().build()
                probeClient.newCall(request).execute().use { resp ->
                    resp.isSuccessful
                }
            }.getOrDefault(false)
            if (reachable) return@withContext baseUrl.trimEnd('/')
        }
        null
    }

    fun tailscaleErrorHint(url: String?, fallback: String): String {
        return if (isTailscaleUrl(url)) {
            "$fallback — Check that Tailscale is connected on this device and your server allows port 8096."
        } else {
            fallback
        }
    }
}
