package io.github.homesmartmesh.homeconsole

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.NumberFormat

private val Panel = HomeColors.Card
private val Detail = HomeColors.Inset
private val Label = HomeColors.Muted
private val Attention = Color(0xFF90501F)
private val Fresh = HomeColors.Fresh
private val frame = CardShape

private enum class BatteryView(val label: String) {
    Attention("Attention first"), Rooms("By room"), Table("Table"),
}

@Composable
internal fun BatteriesScreen(model: DashboardModel, wide: Boolean) {
    var view by rememberSaveable { mutableStateOf(BatteryView.Attention) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var sort by rememberSaveable { mutableStateOf(BatterySort.Battery) }
    var descending by rememberSaveable { mutableStateOf(false) }
    var edit by remember { mutableStateOf<BatteryEdit?>(null) }
    val snapshot = model.batteries
    val live = model.batteryFeedCurrent && model.current

    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        BatteryView.entries.forEachIndexed { index, option ->
            SegmentedButton(
                selected = view == option,
                onClick = {
                    view = option
                    selected = null
                },
                shape = SegmentedButtonDefaults.itemShape(index, BatteryView.entries.size),
                icon = {},
            ) { Text(option.label, maxLines = 1) }
        }
    }
    if (snapshot?.available != true) {
        val label = when {
            model.reachable == false -> "Battery readings are unavailable while Silent is offline."
            snapshot == null -> "Loading battery devices…"
            else -> "Battery inventory is unavailable from Silent."
        }
        Text(label, color = Label)
        return
    }
    if (!live) Text("Showing last loaded readings", color = Attention, style = MaterialTheme.typography.labelLarge)
    if (snapshot.devices.isEmpty()) {
        Text("No battery devices configured", color = Label)
        return
    }

    val toggle: (BatteryDevice) -> Unit = { selected = if (selected == it.key) null else it.key }
    val history: @Composable (BatteryDevice) -> Unit = { device ->
        if (snapshot.replacementHistory) BatteryHistory(device, model.now, live) { change -> edit = change }
    }
    edit?.let { BatteryChangeDialog(it, snapshot.presets, model) { edit = null } }
    when (view) {
        BatteryView.Attention -> {
            val flagged = remember(snapshot) { snapshot.devices.filter { it.needsAttention }.sortedByBatteryField(BatterySort.Battery, false) }
            val other = remember(snapshot) { snapshot.devices.filterNot { it.needsAttention } }
            SectionTitle(if (flagged.isEmpty()) "No devices need attention" else "Check first")
            BatteryGroup(flagged, true, selected, model.now, live, toggle, history)
            if (other.isNotEmpty()) {
                SectionTitle("Other devices")
                BatteryGroup(other, true, selected, model.now, live, toggle, history)
            }
        }
        BatteryView.Rooms -> {
            val groups = remember(snapshot) { snapshot.devices.groupBy { it.room } }
            (snapshot.rooms + groups.keys).distinct().forEach { room ->
                val devices = groups[room].orEmpty()
                if (devices.isNotEmpty()) {
                    BatteryGroup(devices, false, selected, model.now, live, toggle, history, room)
                }
            }
        }
        BatteryView.Table -> {
            val devices = remember(snapshot, sort, descending) { snapshot.devices.sortedByBatteryField(sort, descending) }
            if (wide) {
                WideBatteryTable(devices, sort, descending, selected, model.now, live, toggle, history) { field ->
                    descending = if (sort == field) !descending else field.descendingByDefault
                    sort = field
                }
            } else {
                BatteryTableSort(sort, descending, onSort = {
                    sort = it
                    descending = it.descendingByDefault
                }, reverse = { descending = !descending })
                BatteryGroup(devices, true, selected, model.now, live, toggle, history, table = true)
            }
        }
    }
}

private val BatterySort.columnWeight get() = when (this) {
    BatterySort.Device -> 1.65f
    BatterySort.Type -> 1.12f
    BatterySort.Room, BatterySort.LastSeen -> 0.94f
    BatterySort.Changed -> 1.15f
    BatterySort.Cells -> 0.86f
    BatterySort.Battery, BatterySort.Voltage -> 0.66f
}

@Composable
private fun WideBatteryTable(
    devices: List<BatteryDevice>,
    sort: BatterySort,
    descending: Boolean,
    selected: String?,
    now: Long,
    live: Boolean,
    toggle: (BatteryDevice) -> Unit,
    history: @Composable (BatteryDevice) -> Unit,
    onSort: (BatterySort) -> Unit,
) {
    HomeCard {
        Column {
            Row(Modifier.fillMaxWidth().background(Detail).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BatterySort.entries.forEach { field ->
                    val arrow = when {
                        field != sort -> ""
                        descending -> " ↓"
                        else -> " ↑"
                    }
                    Box(Modifier.weight(field.columnWeight).heightIn(min = 48.dp)
                        .clickable(role = Role.Button) { onSort(field) }, contentAlignment = Alignment.CenterStart) {
                        Text(field.label + arrow, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            devices.forEach { device ->
                key(device.key) {
                    val expanded = selected == device.key
                    HorizontalDivider(color = HomeColors.Divider)
                    Column(Modifier.fillMaxWidth().revealOnExpand(expanded)) {
                        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { toggle(device) }
                            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                            .padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.weight(BatterySort.Device.columnWeight), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                BatteryDeviceIcon(device.type)
                                Text(displayName(device.name), style = MaterialTheme.typography.titleSmall)
                            }
                            Text(device.room, Modifier.weight(BatterySort.Room.columnWeight), style = MaterialTheme.typography.bodySmall)
                            Text(device.typeLabel, Modifier.weight(BatterySort.Type.columnWeight), style = MaterialTheme.typography.bodySmall)
                            Text(device.cellLabel, Modifier.weight(BatterySort.Cells.columnWeight), style = MaterialTheme.typography.bodySmall)
                            Text(batteryPercent(device), Modifier.weight(BatterySort.Battery.columnWeight),
                                color = batteryLevelColor(device), style = MaterialTheme.typography.titleSmall)
                            Text(batteryVoltage(device), Modifier.weight(BatterySort.Voltage.columnWeight),
                                style = MaterialTheme.typography.bodySmall)
                            Box(Modifier.weight(BatterySort.LastSeen.columnWeight)) {
                                BatteryContact(batteryContactColor(device, live), batteryContactAge(device, now))
                            }
                            Text(device.lastChange?.relativeAge(now) ?: "Unknown",
                                Modifier.weight(BatterySort.Changed.columnWeight), style = MaterialTheme.typography.bodySmall)
                        }
                        if (expanded) BatteryDetails(device, now, history)
                    }
                }
            }
        }
    }
}

@Composable
private fun BatteryTableSort(sort: BatterySort, descending: Boolean, onSort: (BatterySort) -> Unit, reverse: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Box {
            OutlinedButton(onClick = { menu = true }) { Text("Sort by ${sort.label.lowercase()} ▾") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                BatterySort.entries.forEach { field ->
                    DropdownMenuItem(text = { Text(field.label) }, onClick = {
                        onSort(field)
                        menu = false
                    })
                }
            }
        }
        TextButton(onClick = reverse) { Text(if (descending) "Descending ↓" else "Ascending ↑") }
    }
}

@Composable
private fun BatteryGroup(
    devices: List<BatteryDevice>,
    showRoom: Boolean,
    selected: String?,
    now: Long,
    live: Boolean,
    toggle: (BatteryDevice) -> Unit,
    history: @Composable (BatteryDevice) -> Unit,
    room: String? = null,
    table: Boolean = false,
) {
    if (devices.isEmpty()) return
    if (room != null) {
        Row(Modifier.padding(start = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RoomPictogram(room.lowercase().replace(" ", ""), 20.dp, framed = false)
            SectionTitle(room, Modifier.padding(bottom = 4.dp))
        }
    }
    HomeCard {
        Column {
            if (table) {
                Row(Modifier.fillMaxWidth().background(Detail).padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Device", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                    Text("Battery", Modifier.width(55.dp), style = MaterialTheme.typography.labelMedium)
                    Text("Last seen", Modifier.width(69.dp), style = MaterialTheme.typography.labelMedium)
                }
            }
            devices.forEachIndexed { index, device ->
                key(device.key) {
                    if (index > 0) HorizontalDivider(color = HomeColors.Divider)
                    BatteryRow(device, showRoom, table, selected == device.key, now, live, history) { toggle(device) }
                }
            }
        }
    }
}

@Composable
private fun BatteryRow(
    device: BatteryDevice, showRoom: Boolean, table: Boolean, expanded: Boolean, now: Long, live: Boolean,
    history: @Composable (BatteryDevice) -> Unit, toggle: () -> Unit,
) {
    val contactColor = batteryContactColor(device, live)
    val contactAge = batteryContactAge(device, now)
    Column(Modifier.fillMaxWidth().revealOnExpand(expanded)) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = toggle)
                .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                .padding(start = CardPadding, end = 4.dp, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            BatteryDeviceIcon(device.type)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(displayName(device.name), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall,
                        maxLines = if (table) 2 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
                    if (!table) BatteryContact(contactColor, if (device.lastSeen == null) "unknown"
                        else contactAge.removeSuffix(" ago"))
                }
                Text(if (showRoom) "${device.room} · ${device.typeLabel}" else device.typeLabel,
                    style = MaterialTheme.typography.bodySmall, color = Label)
                if (device.cell != null) Text(device.cellLabel, style = MaterialTheme.typography.labelMedium, color = Label)
                Text(changedSince(device, now), style = MaterialTheme.typography.bodySmall, color = Label)
            }
            Column(if (table) Modifier.width(55.dp) else Modifier.widthIn(min = 60.dp)) {
                ValueText(device.percent.value?.let { format(it, 1) }, "%", MaterialTheme.typography.titleMedium,
                    color = batteryLevelColor(device))
                if (device.voltage.value != null) Text(batteryVoltage(device), style = MaterialTheme.typography.bodySmall, color = Label)
            }
            if (table) Box(Modifier.width(69.dp)) { BatteryContact(contactColor, contactAge) }
            ExpandChevron(expanded)
        }
        if (expanded) BatteryDetails(device, now, history)
    }
}

private fun batteryContactColor(device: BatteryDevice, live: Boolean): Color = when {
    !live || device.lastSeen == null -> Label
    device.fresh -> Fresh
    else -> Attention
}

private fun batteryContactAge(device: BatteryDevice, now: Long) =
    device.lastSeen?.let { age(it, now) } ?: "Unknown"

private fun batteryPercent(device: BatteryDevice) =
    device.percent.value?.let { "${format(it, 1)}%" } ?: "—"

private fun batteryVoltage(device: BatteryDevice) =
    device.voltage.value?.let { "${format(it, 3)} V" } ?: "—"

@Composable
private fun batteryLevelColor(device: BatteryDevice) =
    if (device.percent.value?.let { it <= 20 } == true) Attention else MaterialTheme.colorScheme.onSurface

@Composable
private fun BatteryContact(color: Color, label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).background(color, CircleShape))
        Text(label, color = if (color == Fresh) Label else color, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun BatteryDetails(device: BatteryDevice, now: Long, history: @Composable (BatteryDevice) -> Unit) {
    ExpandedInset(Modifier.padding(start = CardPadding, end = CardPadding, bottom = CardPadding), spacing = 4.dp) {
        if (displayName(device.name) != device.name) Text(device.name, style = MaterialTheme.typography.labelSmall, color = Label)
        Text("${device.model} · ${device.transport.replaceFirstChar { it.uppercase() }}", style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BatteryCellPictogram(device.cell)
            Text(device.cellLabel, style = MaterialTheme.typography.titleSmall)
        }
        if (device.cellEvidence == "community reference") Text("Check the cell type in the compartment", style = MaterialTheme.typography.bodySmall)
        Text(batteryReadingAge("Reported battery %", device.percent, now), style = MaterialTheme.typography.bodySmall, color = Label)
        Text(batteryReadingAge("Voltage", device.voltage, now), style = MaterialTheme.typography.bodySmall, color = Label)
        history(device)
    }
}

@Composable
private fun BatteryCellPictogram(cell: String?) {
    val outline = when (cell) {
        "AA" -> "M4 6H18Q20 6 20 8V16Q20 18 18 18H4Q2 18 2 16V8Q2 6 4 6Z M20 10H22V14H20 M13 12H17 M15 10V14 M5 12H8"
        "AAA" -> "M5 8H17Q19 8 19 10V14Q19 16 17 16H5Q3 16 3 14V10Q3 8 5 8Z M19 10.5H21V13.5H19 M13 12H16 M14.5 10.5V13.5 M6 12H8"
        "CR1632" -> "M5 11A7 4 0 1 0 19 11A7 4 0 1 0 5 11 M5 11V13A7 4 0 0 0 19 13V11 M10.5 11H13.5 M12 9.5V12.5"
        "CR2032" -> "M3 11A9 5 0 1 0 21 11A9 5 0 1 0 3 11 M3 11V13.5A9 5 0 0 0 21 13.5V11 M10 11H14 M12 9V13"
        "CR2450" -> "M2 10A10 5 0 1 0 22 10A10 5 0 1 0 2 10 M2 10V14A10 5 0 0 0 22 14V10 M10 10H14 M12 8V12"
        "USB-C rechargeable Li-Po" -> "M6 4H18Q20 4 20 6V19Q20 21 18 21H6Q4 21 4 19V6Q4 4 6 4Z M9 4V2H15V4 M13 8L9 13H14L11 17"
        else -> return
    }
    ControlPictogram(outline, Label, Modifier.size(36.dp))
}

private fun batteryReadingAge(label: String, reading: Reading<Double>, now: Long): String {
    if (reading.value == null) return "$label unavailable"
    val description = when (reading.source) {
        "hue-bridge" -> "bridge value first seen"
        "zigbee-cache" -> "value first seen"
        else -> "reported"
    }
    return "$label $description ${age(reading.observedAt, now)}"
}

private fun format(value: Double, decimalPlaces: Int): String =
    NumberFormat.getNumberInstance().apply { maximumFractionDigits = decimalPlaces }.format(value)

@Composable
private fun BatteryDeviceIcon(type: String) {
    val path = when (type) {
        "weather" -> "M9 14V5A3 3 0 0 1 15 5V14A5 5 0 1 1 9 14 M12 8V17 M12 18H12.1"
        "valve" -> "M3 8H21V17H3Z M7 8V17 M12 8V17 M17 8V17 M5 17V20 M19 17V20"
        "switch" -> "M5 3H19V21H5Z M8 7H16V17H8Z M8 11H16"
        "button" -> "M12 3A9 9 0 1 1 12 21A9 9 0 1 1 12 3 M12 8A4 4 0 1 1 12 16A4 4 0 1 1 12 8"
        "contact" -> "M4 5H11V19H4Z M15 7H20V17H15Z"
        else -> "M4 7H19V17H4Z M19 10H22V14H19 M7 12H15"
    }
    ControlPictogram(path, HomeColors.Ink, Modifier.size(24.dp))
}
