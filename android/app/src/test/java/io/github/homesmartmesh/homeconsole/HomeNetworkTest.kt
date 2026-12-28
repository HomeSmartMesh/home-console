package io.github.homesmartmesh.homeconsole

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeNetworkTest {
    private val wifi = HomeLink(routesHome = true)
    private val homeVpn = HomeLink(vpn = true, routesHome = true)
    private val otherVpn = HomeLink(vpn = true)

    @Test
    fun vpnAloneReachesHomeFromMobileData() {
        assertEquals("vpn", homeNetwork(mapOf("vpn" to homeVpn)))
    }

    @Test
    fun homeVpnWinsOverWifiInEitherOrder() {
        assertEquals("vpn", homeNetwork(linkedMapOf("wifi" to wifi, "vpn" to homeVpn)))
        assertEquals("vpn", homeNetwork(linkedMapOf("vpn" to homeVpn, "wifi" to wifi)))
    }

    @Test
    fun vpnWithoutARouteHomeIsIgnored() {
        assertEquals("wifi", homeNetwork(linkedMapOf("wifi" to wifi, "vpn" to otherVpn)))
        assertNull(homeNetwork(mapOf("vpn" to otherVpn)))
    }

    @Test
    fun newestWifiOrEthernetWinsWithoutAVpn() {
        assertEquals("ethernet", homeNetwork(linkedMapOf("wifi" to wifi, "ethernet" to wifi)))
        assertNull(homeNetwork(emptyMap<String, HomeLink>()))
    }

    @Test
    fun builtInConnectionStaysOffWhileAVpnIsOn() {
        assertEquals(HomePlan.Use("vpn"), homePlan(linkedMapOf("wifi" to wifi, "vpn" to homeVpn), online = true, profile = true))
        assertEquals(HomePlan.Use("vpn"), homePlan(mapOf("vpn" to homeVpn), online = true, profile = true))
        assertEquals(HomePlan.Use("wifi"), homePlan(linkedMapOf("wifi" to wifi, "vpn" to otherVpn), online = true, profile = true))
        assertEquals(HomePlan.None(HomeState.Missing.OtherVpn), homePlan(mapOf("vpn" to otherVpn), online = true, profile = true))
    }

    @Test
    fun builtInConnectionTakesOverAwayFromHome() {
        assertEquals(HomePlan.BuiltIn, homePlan(emptyMap<String, HomeLink>(), online = true, profile = true))
        assertEquals(HomePlan.Try("wifi"), homePlan(mapOf("wifi" to wifi), online = true, profile = true))
        assertEquals(HomePlan.None(HomeState.Missing.Offline), homePlan(emptyMap<String, HomeLink>(), online = false, profile = true))
    }

    @Test
    fun withoutAProfileEverythingIsAsBefore() {
        assertEquals(HomePlan.Use("wifi"), homePlan(mapOf("wifi" to wifi), online = true, profile = false))
        assertEquals(HomePlan.None(HomeState.Missing.NotHome), homePlan(emptyMap<String, HomeLink>(), online = true, profile = false))
    }
}
