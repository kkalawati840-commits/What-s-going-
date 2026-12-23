package com.example.data.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.data.model.NetworkStatus
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

class NetworkMonitor(context: Context) {
    private val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java)

    val status: Flow<NetworkStatus> = callbackFlow {
        fun computeStatus(): NetworkStatus {
            val active = cm?.activeNetwork ?: return NetworkStatus.OFFLINE
            val caps = cm.getNetworkCapabilities(active) ?: return NetworkStatus.OFFLINE
            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            if (!hasInternet) {
                return if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                    NetworkStatus.LOW_BANDWIDTH
                } else {
                    NetworkStatus.OFFLINE
                }
            }
            val downKbps = caps.linkDownstreamBandwidthKbps
            return when {
                downKbps in 1..1200 -> NetworkStatus.LOW_BANDWIDTH
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                    !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) -> NetworkStatus.ONLINE
                else -> NetworkStatus.ONLINE
            }
        }

        trySend(computeStatus())

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(computeStatus())
            }

            override fun onLost(network: Network) {
                trySend(computeStatus())
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trySend(computeStatus())
            }
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        runCatching { cm?.registerNetworkCallback(request, callback) }
        awaitClose {
            runCatching { cm?.unregisterNetworkCallback(callback) }
        }
    }.distinctUntilChanged()
}
