package io.github.homesmartmesh.homeconsole

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

internal fun lanNetworks(manager: ConnectivityManager) = callbackFlow<Network?> {
    val available = linkedSetOf<Network>()
    val request = NetworkRequest.Builder()
        .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
        .build()
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            available.add(network)
            trySend(available.lastOrNull())
        }

        override fun onLost(network: Network) {
            available.remove(network)
            trySend(available.lastOrNull())
        }
    }
    trySend(null)
    manager.registerNetworkCallback(request, callback)
    awaitClose { manager.unregisterNetworkCallback(callback) }
}.distinctUntilChanged()
