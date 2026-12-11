package io.github.homesmartmesh.homeconsole

import java.util.Locale

internal data class BatterySnapshot(
    val rooms: List<String>,
    val devices: List<BatteryDevice>,
    val available: Boolean = true,
)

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
) {
    val key get() = "$transport/$id"
    val needsAttention get() = !fresh || percent.value?.let { it <= 20 } == true ||
        (percent.value == null && voltage.value == null)
    val cellLabel get() = when {
        cell == null -> "Check battery compartment"
        cellCount == null -> cell
        else -> "$cellCount × $cell"
    }
}

internal enum class BatterySort(val label: String, val descendingByDefault: Boolean = false) {
    Device("Device"), Room("Room"), Type("Type"), Cells("Cells"), Battery("Battery"), Voltage("Voltage"),
    LastSeen("Last seen", true),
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
        }
        order.takeUnless { it == 0 } ?: compareValuesBy(left, right, { it.name.lowercase(Locale.ROOT) }, { it.key })
    }
}
