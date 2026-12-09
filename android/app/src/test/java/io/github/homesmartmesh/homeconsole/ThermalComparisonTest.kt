package io.github.homesmartmesh.homeconsole

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ThermalComparisonTest {
    @Test
    fun comparesAgainstTheRoomTargetAndClampsTheMarker() {
        val target = Reading(21.0, observedAt = 90)
        val cold = compareTemperatures(Reading(16.0, observedAt = 99), target, 100, true)!!
        assertEquals(ThermalDirection.Below, cold.direction)
        assertEquals(0f, cold.marker, 0f)
        val warm = compareTemperatures(Reading(26.0, observedAt = 99), target, 100, true)!!
        assertEquals(ThermalDirection.Above, warm.direction)
        assertEquals(1f, warm.marker, 0f)
        val near = compareTemperatures(Reading(21.0, observedAt = 99), target, 100, true)!!
        assertEquals(ThermalDirection.Near, near.direction)
        assertEquals(0.5f, near.marker, 0f)
    }

    @Test
    fun skipsMissingOldOrOfflineReadings() {
        val room = Reading(19.0, observedAt = 4000)
        val target = Reading(21.0, observedAt = 4000)
        assertNull(compareTemperatures(room, target, 4012, false))
        assertNull(compareTemperatures(room.copy(observedAt = null), target, 4012, true))
        assertNull(compareTemperatures(room, target, 7600, true))
    }
}
