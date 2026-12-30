package io.github.homesmartmesh.homeconsole

import java.io.IOException
import java.util.Base64
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceAccessTest {
    private class FakeKey : DeviceKey {
        var made = 0
        override fun public() = if (made == 0) null else byteArrayOf(made.toByte())
        override fun make(challenge: ByteArray): List<ByteArray> = listOf(challenge, "root".encodeToByteArray()).also { made++ }
        override fun sign(data: ByteArray) = data
    }

    /** Stands in for the Home API. */
    private class Silent {
        val calls = mutableListOf<String>()
        val known = mutableMapOf<String, Boolean>()
        var sessions = 0
        var refuse: SilentRefused? = null

        fun answer(route: String, body: JSONObject): JSONObject {
            calls += route.removePrefix("devices/")
            refuse?.let { throw it }
            return when (route) {
                "devices/challenge" -> JSONObject().put("challenge", Base64.getEncoder().encodeToString("number".encodeToByteArray()))
                "devices/hello" -> {
                    val key = body.getString("key")
                    if (body.has("certificates")) {
                        assertEquals(body.getString("challenge"), body.getJSONArray("certificates").getString(0))
                        known.putIfAbsent(key, false)
                    }
                    when (known[key]) {
                        null -> JSONObject("""{"approved": false, "proof": true}""")
                        false -> JSONObject("""{"approved": false}""")
                        true -> JSONObject("""{"approved": true, "nonce": "n"}""")
                    }
                }
                else -> {
                    val text = Base64.getDecoder().decode(body.getString("signature")).decodeToString()
                    assertEquals("agent-runner sign-in v1\nn", text)
                    JSONObject("""{"session": "s${++sessions}", "seconds": 3600, "role": "user", "parts": ["home"]}""")
                }
            }
        }
    }

    private val key = FakeKey()
    private val silent = Silent()
    private val kept = mutableListOf<String?>()
    private fun access(saved: String? = null) = DeviceAccess(key, "Phone", saved, { kept += it }) { _, route, body -> silent.answer(route, body) }

    private fun fails(block: suspend () -> Unit): IOException =
        assertThrows(IOException::class.java) { runBlocking { block() } }

    @Test
    fun aNewPhoneProvesItsKeyThenWaitsAndThenSignsIn() {
        val access = access()
        assertTrue(fails { access.session(null, null) } is NotApproved)
        val code = deviceCode(byteArrayOf(1))
        assertEquals(Access.Waiting(code), access.state.value)
        fails { access.session(null, null) }
        // The same key keeps its code while it waits.
        assertEquals(listOf("challenge", "hello", "hello"), silent.calls)
        assertEquals(Access.Waiting(code), access.state.value)
        silent.known.replaceAll { _, _ -> true }
        assertEquals("s1", runBlocking { access.session(null, null) })
        assertEquals("s1", runBlocking { access.session(null, null) })
        assertEquals(Access.Granted("user", setOf("home")), access.state.value)
        assertEquals(1, key.made)
        assertEquals(Access.Granted("user", setOf("home")), Access.restore(kept.last()))
    }

    @Test
    fun anEndedSessionIsRenewedOnceAndOtherErrorsAreNot() {
        val access = access()
        fails { access.session(null, null) }
        silent.known.replaceAll { _, _ -> true }
        val used = mutableListOf<String>()
        val result = runBlocking {
            access.signedIn(null) { used += it; if (it == "s1") throw SilentRefused("ended", 401) else "done" }
        }
        assertEquals("done", result)
        assertEquals(listOf("s1", "s2"), used)
        fails { access.signedIn(null) { used += it; throw SilentRefused("always", 401) } }
        assertEquals(listOf("s1", "s2", "s2", "s3"), used)
        fails { access.signedIn(null) { used += it; throw SilentRefused("busy", 409) } }
        assertEquals(5, used.size)
    }

    @Test
    fun aRemovedPhoneLosesItsAccessAndMakesANewKey() {
        val access = access("admin home agents notifications")
        assertTrue(access.state.value.may(Access.Agents))
        key.made = 1
        fails { access.session(null, null) }
        assertEquals(2, key.made)
        assertEquals(Access.Waiting(deviceCode(byteArrayOf(2))), access.state.value)
        assertEquals(null, kept.last())
    }

    @Test
    fun onlyAnAnswerAboutTheKeyChangesTheAccess() {
        val access = access("user home")
        silent.refuse = SilentRefused("Silent returned HTTP 502", 502)
        fails { access.session(null, null) }
        assertEquals(Access.Granted("user", setOf("home")), access.state.value)
        silent.refuse = SilentRefused("The key isn't in secure hardware", 400)
        fails { access.session(null, null) }
        assertEquals(Access.Refused("The key isn't in secure hardware"), access.state.value)
    }

    @Test
    fun nothingIsAllowedWithoutAnAnswerOfSilent() {
        assertEquals(Access.Unknown, Access.restore(null))
        assertEquals(Access.Unknown, Access.restore(""))
        for (access in listOf(Access.Unknown, Access.Waiting("x"), Access.Refused("x"))) {
            assertTrue(listOf(Access.Home, Access.Agents, Access.Notifications).none(access::may))
            assertEquals(null, Access.save(access))
        }
    }

    @Test
    fun theCommandNamesTheSmallerRole() {
        assertEquals("~/raspi/home-api/devices.py approve AB --name sm-s926b --role user", approvalCommand("AB", "SM-S926B"))
        assertEquals("~/raspi/home-api/devices.py approve AB --name phone --role user", approvalCommand("AB", "???"))
    }
}
