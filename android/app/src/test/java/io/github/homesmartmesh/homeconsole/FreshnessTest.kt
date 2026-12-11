package io.github.homesmartmesh.homeconsole

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreshnessTest {
    @Test
    fun heatingDotsDistinguishRetainedReadingsFromExpiredAndOfflineReadings() {
        val reading = Reading(value = 47.0, fresh = true, observedAt = 50, source = "device")
        assertEquals(HeatingStatusTone.Fresh, heatingStatusTone(reading, 79, true))
        assertEquals(HeatingStatusTone.Neutral, heatingStatusTone(reading.copy(fresh = false), 79, true))
        assertEquals(HeatingStatusTone.Recent, heatingStatusTone(reading, 80, true))
        assertEquals(HeatingStatusTone.Neutral, heatingStatusTone(reading, 3_650, true))
        assertEquals(HeatingStatusTone.Neutral, heatingStatusTone(reading, 79, false))
        assertEquals(HeatingStatusTone.Old, heatingStatusTone(reading, 86_450, false))
        assertEquals(HeatingStatusTone.Neutral, heatingStatusTone(Reading<Double>(null), 79, false))
    }

    @Test
    fun heatingActivityRequiresKnownDemandAndHonorsOff() {
        val demand = Reading(value = 47.0, fresh = true, observedAt = 50)
        val mode = Reading(value = "auto", fresh = true, observedAt = 50)
        assertEquals(HeatingActivity.On, heatingActivity(demand, mode, 79, true))
        assertEquals(HeatingActivity.Off, heatingActivity(demand.copy(value = 0.0), mode, 79, true))
        assertEquals(HeatingActivity.Off, heatingActivity(demand, mode.copy(value = "off"), 79, true))
        assertEquals(HeatingActivity.Unknown, heatingActivity(demand.copy(value = null), mode, 79, true))
        assertEquals(HeatingActivity.Unknown, heatingActivity(demand, mode, 3_650, true))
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
