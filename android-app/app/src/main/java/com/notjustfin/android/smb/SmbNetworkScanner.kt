package com.notjustfin.android.smb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

data class DiscoveredSmbHost(
    val ip: String,
    val hostname: String
)

/**
 * Discovers SMB2/SMB3 servers on the local Wi-Fi network using both Android NSD (_smb._tcp.)
 * and a fast concurrent TCP port-445 /24 subnet scan.
 */
object SmbNetworkScanner {

    suspend fun scanLanForSmbHosts(
        context: Context,
        onHostFound: (DiscoveredSmbHost) -> Unit
    ): List<DiscoveredSmbHost> = withContext(Dispatchers.IO) {
        val found = ConcurrentHashMap<String, DiscoveredSmbHost>()

        fun register(ip: String, rawName: String?) {
            if (ip.isBlank()) return
            val label = rawName?.takeIf { it.isNotBlank() && it != ip } ?: ip
            val entry = DiscoveredSmbHost(ip = ip, hostname = label)
            val prev = found.put(ip, entry)
            if (prev == null || (prev.hostname == ip && label != ip)) {
                onHostFound(entry)
            }
        }

        // 1. Start Android NSD (_smb._tcp.) discovery in parallel with a serialized resolve queue
        // (Android NsdManager rejects overlapping resolveService calls with FAILURE_ALREADY_ACTIVE)
        val nsdManager = runCatching {
            context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
        }.getOrNull()

        val resolveLock = Any()
        val pendingResolves = ArrayDeque<NsdServiceInfo>()
        val queuedServiceNames = HashSet<String>()
        var isResolving = false
        var nsdStopped = false

        fun resolveNextLocked() {
            if (nsdManager == null || nsdStopped || isResolving) return
            val next = pendingResolves.removeFirstOrNull() ?: return
            isResolving = true
            val started = runCatching {
                @Suppress("DEPRECATION")
                nsdManager.resolveService(next, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(si: NsdServiceInfo?, err: Int) {
                        synchronized(resolveLock) {
                            isResolving = false
                            resolveNextLocked()
                        }
                    }

                    override fun onServiceResolved(resolved: NsdServiceInfo?) {
                        @Suppress("DEPRECATION")
                        val hostAddr = resolved?.host?.hostAddress
                        if (!hostAddr.isNullOrBlank()) {
                            register(hostAddr, resolved.serviceName)
                        }
                        synchronized(resolveLock) {
                            isResolving = false
                            resolveNextLocked()
                        }
                    }
                })
                true
            }.getOrDefault(false)
            if (!started) {
                isResolving = false
                resolveNextLocked()
            }
        }

        var nsdListener: NsdManager.DiscoveryListener? = null
        if (nsdManager != null) {
            nsdListener = object : NsdManager.DiscoveryListener {
                override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {}
                override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {}
                override fun onDiscoveryStarted(serviceType: String?) {}
                override fun onDiscoveryStopped(serviceType: String?) {}
                override fun onServiceLost(serviceInfo: NsdServiceInfo?) {}
                override fun onServiceFound(serviceInfo: NsdServiceInfo?) {
                    val info = serviceInfo ?: return
                    synchronized(resolveLock) {
                        if (nsdStopped) return
                        val dedupKey = "${info.serviceName.orEmpty()}|${info.serviceType.orEmpty()}"
                        if (queuedServiceNames.add(dedupKey)) {
                            pendingResolves.addLast(info)
                            resolveNextLocked()
                        }
                    }
                }
            }
            runCatching {
                nsdManager.discoverServices("_smb._tcp.", NsdManager.PROTOCOL_DNS_SD, nsdListener)
            }
        }

        // 2. Concurrent TCP port 445 probe across the local Wi-Fi /24 subnet
        val localIp = findLocalIpv4Address()
        if (localIp != null) {
            val prefix = localIp.substringBeforeLast('.')
            val semaphore = Semaphore(48)
            coroutineScope {
                (1..254).map { octet ->
                    val candidate = "$prefix.$octet"
                    async(Dispatchers.IO) {
                        if (candidate == localIp) return@async
                        semaphore.withPermit {
                            if (isPortOpen(candidate, 445, timeoutMs = 260)) {
                                val resolvedName = runCatching {
                                    InetAddress.getByName(candidate).hostName
                                }.getOrNull()
                                register(candidate, resolvedName)
                            }
                        }
                    }
                }.awaitAll()
            }
        } else {
            delay(1500)
        }

        synchronized(resolveLock) {
            nsdStopped = true
            pendingResolves.clear()
        }
        if (nsdManager != null && nsdListener != null) {
            runCatching { nsdManager.stopServiceDiscovery(nsdListener) }
        }

        found.values.sortedBy { it.hostname.lowercase() }
    }

    private fun isPortOpen(ip: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun findLocalIpv4Address(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        return addr.hostAddress
                    }
                }
            }
            null
        }.getOrNull()
    }
}
