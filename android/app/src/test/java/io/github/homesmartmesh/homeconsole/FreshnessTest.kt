package io.github.homesmartmesh.homeconsole

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreshnessTest {
    @Test
    fun radiatorIsHotOnlyWithCurrentReadingsWellAboveTheRoom() {
        val room = Reading(20.0, fresh = true, observedAt = 50)
        val metal = Reading(25.0, fresh = true, observedAt = 50)
        assertTrue(radiatorIsHot(metal, room, true))
        assertFalse(radiatorIsHot(metal.copy(value = 24.9), room, true))
        assertFalse(radiatorIsHot(metal, room, false))
        assertFalse(radiatorIsHot(metal.copy(fresh = false), room, true))
        assertFalse(radiatorIsHot(metal, room.copy(fresh = false), true))
        assertFalse(radiatorIsHot(metal.copy(value = null), room, true))
    }

    @Test
    fun greenExpiresAtThirtySeconds() {
        assertTrue(isRecent(observedAt = 50, now = 79))
        assertFalse(isRecent(observedAt = 50, now = 80))
        assertFalse(isRecent(observedAt = 51, now = 50))
    }

    @Test
    fun greenRequiresAnObservedValueAndCurrentVerification() {
        val reading = Reading(value = false, fresh = true, observedAt = 50, source = "device")
        assertTrue(isFreshReading(reading, now = 51, current = true))
        assertFalse(isFreshReading(reading, now = 51, current = false))
        assertFalse(isFreshReading(reading.copy(fresh = false), now = 51, current = true))
        assertFalse(isFreshReading(reading.copy(value = null), now = 51, current = true))
        assertFalse(isFreshReading(reading.copy(observedAt = null), now = 51, current = true))
    }

    @Test
    fun agesUseShortUnitsAndPreserveUnknownTime() {
        assertEquals("3m ago", age(observedAt = 0, now = 180))
        assertEquals("3h ago", age(observedAt = 0, now = 10_801))
        assertEquals("Time unknown", age(observedAt = null, now = 40))
    }

    @Test
    fun heatingLabelsStayStableBetweenAgeBoundaries() {
        val reading = Reading(value = 47.0, fresh = true, observedAt = 50, source = "device")
        assertEquals(HeatingFreshness("Fresh", true), heatingFreshness(reading, 79, true))
        assertEquals(HeatingFreshness("<1m", false), heatingFreshness(reading, 80, true))
        assertEquals(heatingFreshness(reading, 80, true), heatingFreshness(reading, 109, true))
        assertEquals(HeatingFreshness("1m", false), heatingFreshness(reading, 110, true))
        assertEquals(HeatingFreshness("1m", false, true), heatingFreshness(reading, 110, false))
        assertEquals(HeatingFreshness("Last known", false, true),
            heatingFreshness(reading.copy(observedAt = null), 110, true))
        assertEquals(HeatingFreshness("No data", false), heatingFreshness(Reading<Double>(null), 110, true))
    }
}
