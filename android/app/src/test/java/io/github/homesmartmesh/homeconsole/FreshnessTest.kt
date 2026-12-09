package io.github.homesmartmesh.homeconsole

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreshnessTest {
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
}
