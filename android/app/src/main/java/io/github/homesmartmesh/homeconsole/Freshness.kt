package io.github.homesmartmesh.homeconsole

private const val GREEN_SECONDS = 30L

internal fun isRecent(observedAt: Long?, now: Long) =
    observedAt != null && now - observedAt in 0 until GREEN_SECONDS

internal fun isFreshReading(reading: Reading<*>?, now: Long, current: Boolean): Boolean =
    current && reading?.value != null && reading.fresh && isRecent(reading.observedAt, now)

internal fun age(observedAt: Long?, now: Long): String {
    val seconds = observedAt?.let { now - it } ?: return "Time unknown"
    return when {
        seconds < 0 -> "Time unavailable"
        seconds < 1 -> "Just now"
        seconds < 60 -> "${seconds}s ago"
        seconds < 3_600 -> "${seconds / 60}m ago"
        seconds < 86_400 -> "${seconds / 3_600}h ago"
        else -> "${seconds / 86_400}d ago"
    }
}

internal data class HeatingFreshness(val label: String, val green: Boolean, val lastKnown: Boolean = false)

/** How far the radiator metal must be above the room before it counts as hot. */
private const val RADIATOR_HOT_C = 5.0

internal fun radiatorIsHot(radiator: Reading<Double>, room: Reading<Double>, current: Boolean): Boolean {
    if (!current || !radiator.fresh || !room.fresh) return false
    return (radiator.value ?: return false) - (room.value ?: return false) >= RADIATOR_HOT_C
}

internal fun heatingFreshness(reading: Reading<*>, now: Long, current: Boolean): HeatingFreshness {
    if (reading.value == null) return HeatingFreshness("No data", false)
    if (isFreshReading(reading, now, current)) return HeatingFreshness("Fresh", true)
    val observedAt = reading.observedAt
    val lastKnown = !current || !reading.fresh || observedAt == null || observedAt > now
    val label = when {
        observedAt == null || observedAt > now -> "Last known"
        now - observedAt < 60 -> "<1m"
        else -> age(observedAt, now).removeSuffix(" ago")
    }
    return HeatingFreshness(label, false, lastKnown)
}
