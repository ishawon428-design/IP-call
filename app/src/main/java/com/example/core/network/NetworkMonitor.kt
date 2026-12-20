package com.example.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.core.common.NetworkStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Observes real Android connectivity transitions (Wi-Fi <-> Mobile Data <-> Offline)
 * so SIP engine can automatically re-register and recover sessions.
 */
class NetworkMonitor(context: Context) {

    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _status = MutableStateFlow(readCurrentStatus())
    val status: StateFlow<NetworkStatus> = _status.asStateFlow()

    private val _networkChangedEvents = MutableStateFlow(0L)
    val networkChangedEvents: StateFlow<Long> = _networkChangedEvents.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            refresh()
            _networkChangedEvents.value = System.currentTimeMillis()
        }

        override fun onLost(network: Network) {
            refresh()
            _networkChangedEvents.value = System.currentTimeMillis()
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            val previous = _status.value
            val updated = buildStatus(capabilities)
            _status.value = updated
            if (previous.isWifi != updated.isWifi || previous.isCellular != updated.isCellular) {
                _networkChangedEvents.value = System.currentTimeMillis()
            }
        }
    }

    fun start() {
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager.registerNetworkCallback(request, callback)
        }
        refresh()
    }

    fun stop() {
        runCatching {
            connectivityManager.unregisterNetworkCallback(callback)
        }
    }

    fun refresh() {
        _status.value = readCurrentStatus()
    }

    private fun readCurrentStatus(): NetworkStatus {
        val activeNetwork = connectivityManager.activeNetwork ?: return NetworkStatus()
        val caps = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return NetworkStatus()
        return buildStatus(caps)
    }

    private fun buildStatus(caps: NetworkCapabilities): NetworkStatus {
        val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val isCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        val isEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val isConnected = isWifi || isCellular || isEthernet ||
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isMetered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)

        val type = when {
            isWifi -> "Wi-Fi"
            isEthernet -> "Ethernet"
            isCellular -> "Mobile Data"
            isConnected -> "Connected"
            else -> "Offline"
        }

        val signal = when {
            !isConnected -> 0
            hasInternet && isWifi -> 4
            hasInternet && isEthernet -> 4
            hasInternet && isCellular -> 3
            else -> 1
        }

        return NetworkStatus(
            isConnected = isConnected,
            hasInternet = hasInternet || isConnected,
            isWifi = isWifi,
            isCellular = isCellular,
            isEthernet = isEthernet,
            networkType = type,
            signalStrengthLevel = signal,
            isMetered = isMetered
        )
    }
}
