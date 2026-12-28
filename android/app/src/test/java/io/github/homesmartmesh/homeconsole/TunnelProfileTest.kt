package io.github.homesmartmesh.homeconsole

import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TunnelProfileTest {
    private fun key(fill: Int) = Base64.getEncoder().encodeToString(ByteArray(32) { fill.toByte() })
    private val gateway = "10.0.0.91"

    private fun text(routes: String = "0.0.0.0/0, ::/0", endpoint: String = "home.example.org:51820", private: String = key(1)) = """
        [Interface]
        PrivateKey = $private
        Address = fd00::7/64, 10.200.200.7/24
        DNS = 10.200.200.254

        [Peer]
        PublicKey = ${key(2)}
        PresharedKey = ${key(3)}
        AllowedIPs = $routes
        Endpoint = $endpoint
        PersistentKeepalive = 25
    """.trimIndent()

    private fun zip(vararg files: Pair<String, String>) = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            files.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.encodeToByteArray())
            }
        }
    }.toByteArray().inputStream()

    @Test
    fun readsWhatTheTunnelNeedsAndNothingElse() {
        val profile = tunnelProfile("Phone", text(), gateway)
        assertEquals("10.200.200.7", profile.address)
        assertEquals("""
            private_key=${"01".repeat(32)}
            public_key=${"02".repeat(32)}
            preshared_key=${"03".repeat(32)}
            endpoint=192.0.2.1:51820
            allowed_ip=10.0.0.91/32

        """.trimIndent(), profile.settings(InetAddress.getByName("192.0.2.1"), gateway))
        assertTrue(profile.move(InetAddress.getByName("2001:db8::1")).endsWith("update_only=true\nendpoint=[2001:db8:0:0:0:0:0:1]:51820\n"))
        assertFalse(profile.toString().contains(key(1)))
    }

    @Test
    fun windowsLineEndsAndUnknownSectionsAreFine() {
        val odd = "\uFEFF" + ("[Speedport]\nModel = 4\n" + text(routes = "10.0.0.0/24")).replace("\n", "\r\n")
        assertEquals("home.example.org", tunnelProfile("Phone", odd, gateway).endpointHost)
    }

    @Test
    fun refusesWhatDoesNotLeadHome() {
        listOf("hello", text(routes = "10.0.1.0/24"), text(endpoint = "home.example.org"), text(private = "abc")).forEach {
            val error = assertThrows(WrongProfile::class.java) { tunnelProfile("x", it, gateway) }
            assertFalse(error.message.orEmpty().contains("abc"))
        }
    }

    @Test
    fun readsTheExportOfTheWireGuardApp() {
        val found = tunnelProfiles("wireguard-export.zip", zip("home.conf" to text(), "work.conf" to text(routes = "172.16.0.0/12")), gateway)
        assertEquals(listOf("home"), found.map { it.name })
        assertThrows(WrongProfile::class.java) { tunnelProfiles("x.zip", zip("readme.txt" to "x"), gateway) }
        assertEquals("phone", tunnelProfiles("phone.conf", text().byteInputStream(), gateway).single().name)
    }

    @Test
    fun triesIpv4First() {
        val v4 = InetAddress.getByName("192.0.2.1")
        val v6 = InetAddress.getByName("2001:db8::1")
        assertEquals(listOf(v4, v6), endpointOrder(listOf(v6, v4)))
    }
}
