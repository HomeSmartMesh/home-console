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
