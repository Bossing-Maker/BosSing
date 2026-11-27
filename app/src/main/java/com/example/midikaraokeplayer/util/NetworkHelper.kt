package com.example.midikaraokeplayer.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.util.Log
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections
import java.util.Locale

object NetworkHelper {

    private const val TAG = "NetworkHelper"

    @Volatile
    private var cachedIp: String? = null

    @Volatile
    private var lastIpCheckTimeMs: Long = 0L

    /**
     * Retrieves the device's local IPv4 address on the active Wi-Fi or Hotspot network.
     * Uses ConnectivityManager / WifiManager when Context is provided, and falls back to
     * robust NetworkInterface enumeration. Returns "127.0.0.1" only if completely offline.
     */
    fun getLocalIpAddress(context: Context? = null): String {
        val now = System.currentTimeMillis()
        val cached = cachedIp
        if (cached != null && (now - lastIpCheckTimeMs < 4000L)) {
            return cached
        }

        // 1. Try ConnectivityManager (modern, official Android API)
        if (context != null) {
            try {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                if (cm != null) {
                    val activeNetwork = cm.activeNetwork
                    if (activeNetwork != null) {
                        val linkProps = cm.getLinkProperties(activeNetwork)
                        val ipv4 = linkProps?.linkAddresses?.firstOrNull { linkAddr ->
                            val addr = linkAddr.address
                            addr is Inet4Address && !addr.isLoopbackAddress && (addr.hostAddress?.startsWith("127.") == false)
                        }?.address?.hostAddress
                        if (!ipv4.isNullOrEmpty()) {
                            if (ipv4 != cachedIp) {
                                Log.i(TAG, "IP resolved via ConnectivityManager: $ipv4")
                            }
                            cachedIp = ipv4
                            lastIpCheckTimeMs = now
                            return ipv4
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "ConnectivityManager lookup failed: ${e.message}")
            }

            // 2. Try WifiManager (fallback for older / specific OEM Wi-Fi stacks)
            try {
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                @Suppress("DEPRECATION")
                val ipInt = wm?.connectionInfo?.ipAddress ?: 0
                if (ipInt != 0) {
                    val ip = String.format(
                        Locale.US,
                        "%d.%d.%d.%d",
                        ipInt and 0xff,
                        ipInt shr 8 and 0xff,
                        ipInt shr 16 and 0xff,
                        ipInt shr 24 and 0xff
                    )
                    if (ip != "0.0.0.0" && !ip.startsWith("127.")) {
                        if (ip != cachedIp) {
                            Log.i(TAG, "IP resolved via WifiManager: $ip")
                        }
                        cachedIp = ip
                        lastIpCheckTimeMs = now
                        return ip
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "WifiManager lookup failed: ${e.message}")
            }
        }

        // 3. Fallback: NetworkInterface enumeration (Hotspots, ad-hoc, or JVM unit tests)
        try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            val sorted = interfaces.sortedByDescending { iface ->
                val name = iface.name.lowercase(Locale.US)
                when {
                    name.startsWith("wlan") -> 4
                    name.startsWith("ap") || name.startsWith("softap") -> 3
                    name.startsWith("eth") -> 2
                    name.startsWith("rndis") -> 1
                    else -> 0
                }
            }

            for (iface in sorted) {
                try {
                    val isLoopback = try { iface.isLoopback } catch (_: Exception) { false }
                    if (isLoopback) continue

                    val addresses = Collections.list(iface.inetAddresses)
                    for (addr in addresses) {
                        if (!addr.isLoopbackAddress && addr is Inet4Address) {
                            val hostAddress = addr.hostAddress ?: continue
                            if (!hostAddress.startsWith("127.") && !hostAddress.startsWith("169.254.")) {
                                if (hostAddress != cachedIp) {
                                    Log.i(TAG, "IP resolved via NetworkInterface (${iface.name}): $hostAddress")
                                }
                                cachedIp = hostAddress
                                lastIpCheckTimeMs = now
                                return hostAddress
                            }
                        }
                    }
                } catch (e: Exception) {
                    // Do not break the loop; continue to evaluate subsequent interfaces
                    Log.d(TAG, "Skipping interface ${iface.name}: ${e.message}")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "NetworkInterface enumeration failed: ${e.message}")
        }

        cachedIp = "127.0.0.1"
        lastIpCheckTimeMs = now
        return "127.0.0.1"
    }
}
