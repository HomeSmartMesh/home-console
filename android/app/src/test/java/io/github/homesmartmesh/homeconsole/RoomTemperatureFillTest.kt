package io.github.homesmartmesh.homeconsole

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomTemperatureFillTest {
    @Test
    fun warmerRoomsFillMoreAndExtremesStayInsideTheIcon() {
        assertEquals(0f, roomTemperatureFill("office", 10.0, 3.0, 12))
        assertEquals(1f, roomTemperatureFill("office", 35.0, 3.0, 12))
        assertTrue(roomTemperatureFill("office", 17.0, 3.0, 12) <
            roomTemperatureFill("office", 24.0, 3.0, 12))
    }

    @Test
    fun roomAndOutdoorWeatherChangeTheReference() {
        val winterOffice = roomTemperatureFill("office", 22.0, 3.0, 12)
        assertTrue(winterOffice > roomTemperatureFill("office", 22.0, 28.0, 7))
        assertTrue(roomTemperatureFill("bedroom", 22.0, 3.0, 12) > winterOffice)
        assertTrue(roomTemperatureFill("bathroom", 22.0, 3.0, 12) < winterOffice)
        assertTrue(roomTemperatureFill("balcony", 8.0, 3.0, 12) > 0f)
    }

    @Test
    fun seasonIsOnlyNeededWhenOutdoorWeatherIsMissing() {
        assertTrue(roomTemperatureFill("office", 22.0, null, 12) >
            roomTemperatureFill("office", 22.0, null, 7))
        assertEquals(roomTemperatureFill("office", 22.0, 8.0, 12),
            roomTemperatureFill("office", 22.0, 8.0, 7))
    }
}
