package io.github.homesmartmesh.homeconsole

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomHistoryLabelsTest {
    @Test
    fun separatedLabelsStayAtTheirValues() {
        assertEquals(listOf(20f, 30f, 45f), spreadLabels(listOf(20f, 30f, 45f), 8f, 6.5f, 51.5f))
        assertEquals(listOf(6.5f, 30f, 51.5f), spreadLabels(listOf(5.8f, 30f, 52.2f), 13f, 6.5f, 51.5f))
    }

    @Test
    fun latestNearTheMaximumIsPushedBelowIt() {
        val (max, now, min) = spreadLabels(listOf(5.8f, 9f, 52.2f), 13f, 6.5f, 51.5f)
        assertEquals(6.5f, max)
        assertEquals(19.5f, now)
        assertEquals(51.5f, min)
    }

    @Test
    fun latestNearTheMinimumPushesTheMinimumBackInside() {
        val (max, now, min) = spreadLabels(listOf(5.8f, 50f, 52.2f), 13f, 6.5f, 51.5f)
        assertEquals(6.5f, max)
        assertEquals(38.5f, now)
        assertEquals(51.5f, min)
        assertTrue(min - now >= 13f)
    }
}
