package io.github.homesmartmesh.homeconsole

import android.net.ConnectivityManager
import android.net.InetAddresses
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged

internal data class HomeLink(val vpn: Boolean = false, val routesHome: Boolean = false)

/**
 * Prefers a VPN that routes to Silent, since Android blocks an app from bypassing WireGuard over
 * the Wi-Fi below it. A VPN without that route is ignored. Otherwise the newest Wi-Fi or Ethernet wins.
 */
internal fun <T> homeNetwork(links: Map<T, HomeLink>): T? =
    links.entries.lastOrNull { it.value.vpn && it.value.routesHome }?.key
        ?: links.entries.lastOrNull { !it.value.vpn }?.key

/** Emits the network that reaches [host]: home Wi-Fi, Ethernet, or a VPN over any connection. */
@OptIn(FlowPreview::class)
internal fun lanNetworks(manager: ConnectivityManager, host: String) = callbackFlow<Network?> {
    val address = if (InetAddresses.isNumericAddress(host)) InetAddresses.parseNumericAddress(host) else null
    val links = linkedMapOf<Network, HomeLink>()
    val request = NetworkRequest.Builder()
        .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
        .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
        // Requests exclude VPNs unless this default capability is removed.
        .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        .build()
    val callback = object : ConnectivityManager.NetworkCallback() {
        // Android always follows onAvailable with both of these callbacks.
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            val vpn = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            links[network] = (links[network] ?: HomeLink()).copy(vpn = vpn)
            trySend(homeNetwork(links))
        }

        override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) {
            val routesHome = address == null || properties.routes.any { it.matches(address) }
            links[network] = (links[network] ?: HomeLink()).copy(routesHome = routesHome)
            trySend(homeNetwork(links))
        }

        override fun onLost(network: Network) {
            links.remove(network)
            trySend(homeNetwork(links))
        }
    }
    trySend(null)
    manager.registerNetworkCallback(request, callback)
    awaitClose { manager.unregisterNetworkCallback(callback) }
}.debounce(150).distinctUntilChanged() // Let the initial burst of callbacks settle on one network.
