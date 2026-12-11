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

internal enum class HeatingStatusTone { Fresh, Recent, Neutral, Old }

internal fun heatingStatusTone(reading: Reading<*>, now: Long, current: Boolean): HeatingStatusTone = when {
    isFreshReading(reading, now, current) -> HeatingStatusTone.Fresh
    reading.observedAt?.let { now - it >= 86_400 } == true -> HeatingStatusTone.Old
    current && reading.fresh && reading.value != null &&
        reading.observedAt?.let { now - it in 0 until 3_600 } == true -> HeatingStatusTone.Recent
    else -> HeatingStatusTone.Neutral
}

internal enum class HeatingActivity { On, Off, Unknown }

internal fun heatingActivity(demand: Reading<Double>, mode: Reading<String>, now: Long, current: Boolean): HeatingActivity {
    if (!current) return HeatingActivity.Unknown
    if (mode.fresh && mode.value == "off") return HeatingActivity.Off
    if (!demand.fresh || demand.observedAt?.let { now - it in 0 until 3_600 } != true) {
        return HeatingActivity.Unknown
    }
    val value = demand.value ?: return HeatingActivity.Unknown
    return if (value > 0) HeatingActivity.On else HeatingActivity.Off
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
