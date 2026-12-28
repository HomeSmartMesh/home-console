package io.github.homesmartmesh.homeconsole

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WarningsTest {
    private val notice = HomeNotice(1, "The battery of x is low, 5%", urgent = false, present = true, since = 1, lastSeenAt = 2, read = false)

    @Test
    fun theWindowsStayWhileTheirHistoryIsUnavailable() {
        val old = HomeWarnings(true, 7, listOf(WindowSensor("Kitchen", 1, true)), emptyList(), listOf(notice))
        val new = HomeWarnings(false, 7, emptyList(), emptyList(), listOf(notice.copy(read = true)))
        assertEquals(old.copy(notices = new.notices), new.keepingWindows(old))
        assertEquals(new, new.keepingWindows(null))
        assertEquals(old, old.keepingWindows(new))
    }

    @Test
    fun silentDecidesWhichBatteryNeedsAttention() {
        val good = BatteryDevice("1", "x", "Office", "m", "hue", "switch", "Switch", "CR2450", 1, "", Reading(90.0),
            Reading(null), 1, fresh = false)
        assertTrue(good.needsAttention)
        assertFalse(good.copy(attention = false).needsAttention)
        assertTrue(good.copy(attention = true, fresh = true).needsAttention)
    }
}
