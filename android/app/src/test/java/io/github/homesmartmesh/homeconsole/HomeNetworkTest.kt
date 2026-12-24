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
}
