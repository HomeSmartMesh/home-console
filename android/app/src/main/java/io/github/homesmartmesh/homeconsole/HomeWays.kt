package io.github.homesmartmesh.homeconsole

import android.content.Context
import android.net.ConnectivityManager
import android.net.InetAddresses
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONException

/** How requests get to Silent. */
internal sealed interface HomeWay {
    val label: String

    fun open(url: URL): HttpURLConnection

    /** Through a network of Android: the home Wi-Fi, Ethernet, or Android's own VPN. */
    data class Direct(val network: Network, val vpn: Boolean) : HomeWay {
        override val label get() = if (vpn) "Android’s VPN" else "Home network"
        override fun open(url: URL) = network.openConnection(url) as HttpURLConnection
    }

    /** Through the app's own tunnel, which listens on this port of the phone. The address and the certificate check stay the same. */
    data class BuiltIn(val port: Int) : HomeWay {
        override val label get() = "Built-in connection"
        override fun open(url: URL) =
            url.openConnection(Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", port))) as HttpURLConnection
    }
}

/** Without a way there is a reason, which the owner sees. */
internal sealed interface HomeState {
    data class Found(val way: HomeWay) : HomeState

    enum class Missing(val label: String) : HomeState {
        NotHome("Connect to home Wi-Fi or VPN"),
        OtherVpn("Another VPN is on"),
        Offline("No internet connection"),
        NoAddress("Home’s address not found"),
    }
}

internal data class HomeLink(val vpn: Boolean = false, val routesHome: Boolean = false)

/**
 * Prefers a VPN that routes to Silent, since Android blocks an app from bypassing WireGuard over
 * the Wi-Fi below it. A VPN without that route is ignored. Otherwise the newest Wi-Fi or Ethernet wins.
 */
internal fun <T> homeNetwork(links: Map<T, HomeLink>): T? =
    links.entries.lastOrNull { it.value.vpn && it.value.routesHome }?.key
        ?: links.entries.lastOrNull { !it.value.vpn }?.key

internal sealed interface HomePlan<out T> {
    /** The only possible way, so nothing is tried first. */
    data class Use<T>(val network: T) : HomePlan<T>
    /** Any Wi-Fi may be the home one. If Silent doesn't answer there, the built-in connection takes over. */
    data class Try<T>(val network: T) : HomePlan<T>
    data object BuiltIn : HomePlan<Nothing>
    data class None(val reason: HomeState.Missing) : HomePlan<Nothing>
}

/** The built-in connection stays off while a VPN of Android is on, and without a profile everything is as before. */
internal fun <T> homePlan(links: Map<T, HomeLink>, online: Boolean, profile: Boolean): HomePlan<T> {
    val network = homeNetwork(links)
    val vpn = links.values.any { it.vpn }
    return when {
        network != null -> if (vpn || !profile) HomePlan.Use(network) else HomePlan.Try(network)
        vpn -> HomePlan.None(HomeState.Missing.OtherVpn)
        !profile -> HomePlan.None(HomeState.Missing.NotHome)
        online -> HomePlan.BuiltIn
        else -> HomePlan.None(HomeState.Missing.Offline)
    }
}

/** Android's connections: those that may lead home, and the one that carries ordinary traffic. */
internal data class Links(val home: Map<Network, HomeLink> = emptyMap(), val main: Network? = null)

@OptIn(FlowPreview::class)
private fun homeLinks(manager: ConnectivityManager, host: String) = callbackFlow {
    val address = if (InetAddresses.isNumericAddress(host)) InetAddresses.parseNumericAddress(host) else null
    val lock = Any()
    val home = linkedMapOf<Network, HomeLink>()
    var main: Network? = null
    // Android may call the two callbacks at the same time.
    fun change(edit: () -> Unit) = synchronized(lock) {
        edit()
        trySend(Links(LinkedHashMap(home), main))
        Unit
    }
    val request = NetworkRequest.Builder()
        .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
        .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
        // Requests exclude VPNs unless this default capability is removed.
        .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        .build()
    val callback = object : ConnectivityManager.NetworkCallback() {
        // Android always follows onAvailable with both of these callbacks.
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) = change {
            val vpn = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            home[network] = (home[network] ?: HomeLink()).copy(vpn = vpn)
        }

        override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) = change {
            val routesHome = address == null || properties.routes.any { it.matches(address) }
            home[network] = (home[network] ?: HomeLink()).copy(routesHome = routesHome)
        }

        override fun onLost(network: Network) = change { home.remove(network) }
    }
    val mainCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = change { main = network }
        override fun onLost(network: Network) = change { if (main == network) main = null }
    }
    trySend(Links())
    manager.registerNetworkCallback(request, callback)
    manager.registerDefaultNetworkCallback(mainCallback)
    awaitClose {
        manager.unregisterNetworkCallback(callback)
        manager.unregisterNetworkCallback(mainCallback)
    }
}.debounce(150).distinctUntilChanged() // Let the initial burst of callbacks settle.

/** How long the home Wi-Fi has to answer before the built-in connection starts beside the attempt. */
private const val DirectHeadStart = 1_200L
private const val DirectRetry = 30_000L
private const val AddressRetry = 10_000L

/** Emits the way to Silent, and the next one whenever Android's connections or the profile change. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun homeWays(context: Context, api: HomeApi): Flow<HomeState> =
    combine(homeLinks(context.getSystemService(ConnectivityManager::class.java), api.origin.host), TunnelProfiles.watch(context), ::Pair)
        .transformLatest { (links, profile) ->
            when (val plan = homePlan(links.home, links.main != null, profile != null)) {
                is HomePlan.Use -> {
                    // Two connections with one profile would take the answers from each other.
                    BuiltInTunnel.stop()
                    emit(HomeState.Found(direct(links, plan.network)))
                }
                is HomePlan.Try -> tryDirect(api, direct(links, plan.network), profile!!)
                HomePlan.BuiltIn -> builtIn(profile!!)
                is HomePlan.None -> {
                    BuiltInTunnel.stop()
                    emit(plan.reason)
                }
            }
        }
        .distinctUntilChanged()
        .onStart { BuiltInTunnel.enter() }
        .onCompletion { BuiltInTunnel.leave() }

private fun direct(links: Links, network: Network) = HomeWay.Direct(network, links.home[network]?.vpn == true)

private suspend fun FlowCollector<HomeState>.tryDirect(api: HomeApi, way: HomeWay.Direct, profile: TunnelProfile) {
    // On its own, because a blocked connection attempt can't be cancelled and must not hold up the next change.
    fun ask() = CoroutineScope(Dispatchers.IO).async { answers(api, way) }
    var attempt = ask()
    if (withTimeoutOrNull(DirectHeadStart) { attempt.await() } != true) {
        startBuiltIn(profile)
        while (!attempt.await()) {
            delay(DirectRetry)
            attempt = ask()
        }
    }
    emit(HomeState.Found(way))
    BuiltInTunnel.stop()
}

/** Only Silent has the certificate that this accepts, so another device with the same address doesn't count. */
private suspend fun answers(api: HomeApi, way: HomeWay): Boolean = try {
    api.health(way)
    true
} catch (_: IOException) {
    false
} catch (_: JSONException) {
    false
}

private suspend fun FlowCollector<HomeState>.startBuiltIn(profile: TunnelProfile): Boolean {
    val way = BuiltInTunnel.start(profile)
    emit(if (way == null) HomeState.Missing.NoAddress else HomeState.Found(way))
    return way != null
}

private suspend fun FlowCollector<HomeState>.builtIn(profile: TunnelProfile) {
    while (!startBuiltIn(profile)) delay(AddressRetry)
}
