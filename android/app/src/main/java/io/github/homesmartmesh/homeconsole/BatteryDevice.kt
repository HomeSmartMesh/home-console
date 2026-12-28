package io.github.homesmartmesh.homeconsole

import java.util.Locale
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.text.NumberFormat

internal data class BatterySnapshot(
    val rooms: List<String>,
    val devices: List<BatteryDevice>,
    val available: Boolean = true,
    val replacementHistory: Boolean = false,
    val presets: List<BatteryPreset> = emptyList(),
)

internal data class InstalledCells(
    val brand: String? = null,
    val chemistry: String? = null,
    val rechargeable: Boolean? = null,
    val nominalV: Double? = null,
    val capacityMah: Int? = null,
)

internal data class BatteryPreset(val id: String, val format: String?, val cells: InstalledCells)

internal data class BatteryChange(
    val id: String, val date: String, val time: String?, val zone: String, val effectiveAt: Long,
    val source: String, val status: String, val cells: InstalledCells,
    val fromAt: Long? = null, val toAt: Long? = null, val fromV: Double? = null, val toV: Double? = null,
)

internal fun BatteryChange.relativeAge(now: Long): String {
    val elapsed = (now - effectiveAt).coerceAtLeast(0)
    if (time == null) {
        val today = Instant.ofEpochSecond(now).atZone(ZoneId.of(zone)).toLocalDate()
        val days = ChronoUnit.DAYS.between(LocalDate.parse(date), today).coerceAtLeast(0)
        if (days == 0L) return "Today"
        return replacementAge(days * 86400, dateOnly = true)
    }
    return replacementAge(elapsed, dateOnly = false)
}

private fun replacementAge(seconds: Long, dateOnly: Boolean): String {
    val minutes = seconds / 60
    val hours = seconds / 3600
    val days = seconds / 86400
    fun part(value: Double, unit: String): String {
        val formatted = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }.format(value)
        return "$formatted $unit${if (formatted == "1") "" else "s"} ago"
    }
    return when {
        days >= 365 -> part(seconds / (86400.0 * 365.2425), "year")
        days >= 30 -> part(seconds / (86400.0 * 30.4375), "month")
        days > 0 || dateOnly -> part(days.toDouble(), "day")
        hours > 0 -> "$hours hr ago"
        minutes > 0 -> "$minutes min ago"
        else -> "Just now"
    }
}

internal data class BatteryDevice(
    val id: String,
    val name: String,
    val room: String,
    val model: String,
    val transport: String,
    val type: String,
    val typeLabel: String,
    val cell: String?,
    val cellCount: Int?,
    val cellEvidence: String,
    val percent: Reading<Double>,
    val voltage: Reading<Double>,
    val lastSeen: Long?,
    val fresh: Boolean,
    /** What Silent decided, which also makes the warning. Null from an older Home API. */
    val attention: Boolean? = null,
    val changes: List<BatteryChange> = emptyList(),
) {
    val key get() = "$transport/$id"
    val lastChange get() = changes.firstOrNull { it.status == "recorded" }
    val needsAttention get() = attention ?: (!fresh || percent.value?.let { it <= 20 } == true ||
        (percent.value == null && voltage.value == null))
    val cellLabel get() = when {
        cell == null -> "Check battery compartment"
        cellCount == null -> cell
        else -> "$cellCount × $cell"
    }
}

internal enum class BatterySort(val label: String, val descendingByDefault: Boolean = false) {
    Device("Device"), Room("Room"), Type("Type"), Cells("Cells"), Battery("Battery"), Voltage("Voltage"),
    LastSeen("Last seen", true), Changed("Changed since", true),
}

internal fun List<BatteryDevice>.sortedByBatteryField(field: BatterySort, descending: Boolean): List<BatteryDevice> {
    fun <T : Comparable<T>> compare(left: T?, right: T?): Int = when {
        left == null -> if (right == null) 0 else 1
        right == null -> -1
        descending -> right.compareTo(left)
        else -> left.compareTo(right)
    }
    return sortedWith { left, right ->
        val order = when (field) {
            BatterySort.Device -> compare(left.name.lowercase(Locale.ROOT), right.name.lowercase(Locale.ROOT))
            BatterySort.Room -> compare(left.room, right.room)
            BatterySort.Type -> compare(left.typeLabel, right.typeLabel)
            BatterySort.Cells -> compare(left.cell, right.cell)
            BatterySort.Battery -> compare(left.percent.value, right.percent.value)
            BatterySort.Voltage -> compare(left.voltage.value, right.voltage.value)
            BatterySort.LastSeen -> compare(left.lastSeen, right.lastSeen)
            BatterySort.Changed -> compare(left.lastChange?.effectiveAt, right.lastChange?.effectiveAt)
        }
        order.takeUnless { it == 0 } ?: compareValuesBy(left, right, { it.name.lowercase(Locale.ROOT) }, { it.key })
    }
}
