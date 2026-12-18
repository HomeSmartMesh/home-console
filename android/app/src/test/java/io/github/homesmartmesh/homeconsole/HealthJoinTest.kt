package io.github.homesmartmesh.homeconsole

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthJoinTest {
    private val now = 100_000L

    private fun session(status: String, vararg devices: JoinedDevice, expected: String? = "0x03") = JoinSession(
        status, "sonos front", expected, expected?.let { "balcony window left" }, now + 125, null, devices.toList())

    private fun entry(id: String, name: String, type: String, status: String = "registered") = DeviceHealthEntry(
        id, name, null, null, status, null, 1, null, null, null, type == "EndDevice", null, type = type)

    @Test
    fun anOpenWindowCountsDown() {
        assertEquals(listOf(JoinMessage("Joining is open through Sonos front · 2:05 left")),
            joinMessages(session("open"), now))
    }

    @Test
    fun aDifferentDeviceIsCalledUnexpectedAndTheMissingOneIsNamed() {
        val messages = joinMessages(session("expired", JoinedDevice("0x04", "0x04", "interviewed", false)), now)
        assertTrue(messages[1].failed && messages[1].text.startsWith("Unexpected device joined"))
        assertTrue(messages.last().text.startsWith("No join was seen from Balcony window left"))
    }

    @Test
    fun aFinishedJoinReportsNoFailure() {
        val messages = joinMessages(session("finished", JoinedDevice("0x03", "balcony window left", "interviewed", true)), now)
        assertFalse(messages.any { it.failed })
        assertEquals("Balcony window left joined and was interviewed.", messages.last().text)
    }

    @Test
    fun onlyRoutersAndTheCoordinatorCanOpenJoining() {
        val routers = joinRouters(listOf(entry("0x02", "tv", "Router"), entry("0x03", "window", "EndDevice"),
            entry("0x05", "old plug", "Router", "disabled"), entry("0x01", "Coordinator", "Coordinator")))
        assertEquals(listOf("0x01", "0x02"), routers.map { it.id })
    }

    @Test
    fun aDropSaysWhatTheContactReported() {
        val drop = WindowDrop("a", "Bedroom", false, now - 130, now, null, 18.0, 16.0, null)
        assertTrue(dropSummary(drop).endsWith("The window contact reported closed."))
        assertTrue(dropSummary(drop.copy(contactSilent = true)).endsWith("had no recent report."))
    }
}
