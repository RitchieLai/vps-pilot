package com.vpspilot.data.vpn.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * 网络状态。
 */
data class NetworkState(
    val available: Boolean = false,
    val type: NetworkType = NetworkType.NONE,
    /** 是否计费网络（蜂窝） */
    val metered: Boolean = false
)

enum class NetworkType { WIFI, CELLULAR, ETHERNET, VPN, OTHER, NONE }

/**
 * 网络切换监听器。
 *
 * 之前 VPN 状态机里有 [Reconnecting]，但**没有任何地方监听网络变化**。
 * 本类用 ConnectivityManager.NetworkCallback 把它接上。
 */
class NetworkMonitor(private val context: Context) {

    private val cm: ConnectivityManager
        get() = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    /**
     * 当前网络状态（一次性读取）。
     */
    fun currentState(): NetworkState {
        val active = cm.activeNetwork ?: return NetworkState()
        val caps = cm.getNetworkCapabilities(active) ?: return NetworkState()
        return caps.toState()
    }

    /**
     * 网络变化流。
     *
     * 会去重（相同状态不重复发）。
     */
    fun observe(): Flow<NetworkState> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val caps = cm.getNetworkCapabilities(network)
                if (caps != null) {
                    runCatching { trySend(caps.toState()) }
                }
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                runCatching { trySend(networkCapabilities.toState()) }
            }

            override fun onLost(network: Network) {
                runCatching { trySend(NetworkState(available = false, type = NetworkType.NONE)) }
            }

            override fun onUnavailable() {
                runCatching { trySend(NetworkState(available = false, type = NetworkType.NONE)) }
            }
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()

        runCatching { cm.registerNetworkCallback(request, callback) }

        awaitClose {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }.distinctUntilChanged()
}

/**
 * NetworkCapabilities → NetworkState
 */
internal fun NetworkCapabilities.toState(): NetworkState {
    val type = when {
        hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> NetworkType.VPN
        hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
        hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkType.CELLULAR
        hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkType.ETHERNET
        else -> NetworkType.OTHER
    }
    return NetworkState(
        available = hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
        type = type,
        metered = !hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    )
}
