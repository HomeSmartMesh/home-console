package io.github.homesmartmesh.homeconsole

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WindowHeatingTest {
    private val now = 100_000L

    private fun room(paused: Boolean, demand: Double? = 0.0) = HeatingRoom(
        "office", "Office", Reading(20.0), Reading(if (paused) 5.0 else 18.0), null, Reading(50.0),
        Reading(demand), Reading(20.0), Reading("auto"), null, paused = paused, resumeTarget = 18.0,
    )

    private fun contact(name: String, closed: Boolean?, openedAgo: Long? = null, seenAgo: Long = 600, silent: Boolean = false) =
        WindowContact(name, Reading(closed, true, now - seenAgo), openedAgo?.let { now - it }, silent)

    private val closed = contact("office window left", true)

    @Test
    fun anOpenWindowNamesItselfAndOffersHeating() {
        val open = contact("office window right", false, openedAgo = 250)
        assertEquals(WindowNotice("Office window right", "Open for 4 min · valve closed", WindowAction.HeatAnyway),
            windowNotice(room(paused = true), listOf(closed, open), now))
        assertEquals("Open for 4 min · valve closing",
            windowNotice(room(paused = true, demand = 30.0), listOf(closed, open), now)?.detail)
        assertEquals("Office window right and 1 more",
            windowNotice(room(paused = true), listOf(contact("office window left", false, 60), open), now)?.title)
    }

    @Test
    fun heatingWithAWindowOpenIsAnOverrideOnlyAfterThePauseHadTimeToArrive() {
        val recent = contact("office window right", false, openedAgo = 20)
        assertNull(windowNotice(room(paused = false), listOf(recent), now)?.action)
        val open = contact("office window right", false, openedAgo = 720)
        assertEquals(WindowNotice("Heating anyway", "Office window right open for 12 min", WindowAction.Pause),
            windowNotice(room(paused = false), listOf(closed, open), now))
    }

    @Test
    fun aPausedRoomCanAlwaysBeHeated() {
        listOf(emptyList(), listOf(closed), listOf(contact("office window left", null, silent = true)),
            listOf(contact("office window left", false, 90_000, seenAgo = 18_000, silent = true))).forEach {
            assertEquals(WindowAction.HeatAnyway, windowNotice(room(paused = true), it, now)?.action)
        }
    }

    @Test
    fun aSilentSensorIsReportedWithoutPausingAndClosedWindowsSayNothing() {
        assertNull(windowNotice(room(paused = false), listOf(closed), now))
        assertEquals(WindowNotice("Office window left", "No report for 5 h, window state unknown", warning = false),
            windowNotice(room(paused = false), listOf(contact("office window left", true, seenAgo = 18_000, silent = true)), now))
    }

    @Test
    fun aPausedRoomShowsTheTargetItResumesAt() {
        assertEquals(18.0, room(paused = true).shownTarget.value!!, 0.0)
        assertEquals(5.0, room(paused = true).copy(resumeTarget = null).shownTarget.value!!, 0.0)
    }

    @Test
    fun labelsDropTheSharedRoomWord() {
        fun labels(vararg names: String) = contactLabels(names.map { contact(it, true) })
        assertEquals(listOf("Door", "Window right"), labels("balcony door", "balcony window right"))
        assertEquals(listOf("Window"), labels("bedroom window"))
        assertEquals(listOf("Balcony door", "Kitchen window"), labels("balcony door", "kitchen window"))
    }

    @Test
    fun theLastReportHoldsUntilTheSensorIsSilent() {
        val notHeardSinceRestart = closed.copy(closed = closed.closed.copy(fresh = false))
        assertEquals(ApertureStatus.Closed, apertureStatus(listOf(notHeardSinceRestart)))
        assertEquals(ApertureStatus.Unknown, apertureStatus(listOf(closed, notHeardSinceRestart.copy(silent = true))))
        assertEquals(ApertureStatus.Open, apertureStatus(listOf(contact("a b", false, silent = true), closed.copy(silent = true))))
        assertEquals(ApertureStatus.Unknown, apertureStatus(emptyList()))
    }

    @Test
    fun durations() {
        assertEquals("less than a minute", openDuration(59))
        assertEquals("1 h", openDuration(3_600))
        assertEquals("2 h 5 min", openDuration(7_500))
        assertEquals("2 d", openDuration(180_000))
    }
}
