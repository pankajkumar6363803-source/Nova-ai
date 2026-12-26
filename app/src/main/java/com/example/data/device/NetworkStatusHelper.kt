package com.example.data.device

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

data class NetworkSnapshot(
    val isOnline: Boolean,
    val isSlowConnection: Boolean,
    val transportLabel: String,
    val downKbps: Int
)

/**
 * Lightweight real-time Android network quality reader using ConnectivityManager.
 * Used to automatically switch cloud requests into ultra-compact low-bandwidth mode
 * when the user is on weak/slow cellular internet.
 */
object NetworkStatusHelper {

    fun snapshot(context: Context): NetworkSnapshot {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return NetworkSnapshot(true, false, "Online", 0)
            val network = cm.activeNetwork
                ?: return NetworkSnapshot(false, true, "Offline", 0)
            val caps = cm.getNetworkCapabilities(network)
                ?: return NetworkSnapshot(false, true, "Offline", 0)

            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            if (!hasInternet) {
                return NetworkSnapshot(false, true, "Offline", 0)
            }

            val downKbps = caps.linkDownstreamBandwidthKbps.coerceAtLeast(0)
            val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            val isEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            val isCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
            val isMetered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)

            val transportLabel = when {
                isEthernet -> "Ethernet"
                isWifi -> "Wi-Fi"
                isCellular -> "Mobile"
                else -> "Online"
            }

            // Treat low estimated bandwidth (< 1500 kbps) or metered weak cellular as slow mode
            // so prompts & tokens stay ultra-compact and finish faster.
            val isSlow = (downKbps in 1..1500) || (isCellular && isMetered && downKbps < 3000)

            NetworkSnapshot(
                isOnline = true,
                isSlowConnection = isSlow,
                transportLabel = if (isSlow) "$transportLabel · Slow" else transportLabel,
                downKbps = downKbps
            )
        } catch (_: Exception) {
            NetworkSnapshot(true, false, "Online", 0)
        }
    }
}
