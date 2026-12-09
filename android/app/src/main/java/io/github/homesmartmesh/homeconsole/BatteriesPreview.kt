package io.github.homesmartmesh.homeconsole

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

private val BatteryPanel = Color(0xFFFCFCF7)
private val BatteryDetail = Color(0xFFEAF1E9)
private val BatteryMuted = Color(0xFF485B50)
private val BatteryLow = Color(0xFF90501F)

private data class SampleBattery(
    val room: String,
    val device: String,
    val level: Int?,
    val lastSeen: String,
    val needsCheck: Boolean,
    val replacement: String,
    val cycle: String? = null,
)

private val sampleBatteries = listOf(
    SampleBattery("Bedroom", "Radiator valve", 12, "2 hours ago", true, "Recorded 11 February", "Previous interval · 9 months"),
    SampleBattery("Hallway", "Wall light switch", 18, "45 minutes ago", true, "Possible change · 3 May"),
    SampleBattery("Bathroom", "Radiator valve", null, "No recent report", true, "Replacement date unknown"),
    SampleBattery("Bedroom", "Window handle", 78, "Yesterday", false, "Possible change · 26 August"),
    SampleBattery("Living room", "Room sensor", 91, "25 minutes ago", false, "Recorded 8 October"),
    SampleBattery("Office", "Radiator valve", 65, "1 hour ago", false, "Replacement date unknown"),
)

@Composable
internal fun BatteriesPreview() {
    var byRoom by rememberSaveable { mutableStateOf(false) }
    var openRoom by rememberSaveable { mutableStateOf("Bedroom") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    Text("Sample devices · layout preview", color = BatteryMuted, style = MaterialTheme.typography.bodyMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !byRoom, onClick = { byRoom = false }, label = { Text("Attention first") })
        FilterChip(selected = byRoom, onClick = { byRoom = true }, label = { Text("By room") })
    }

    if (byRoom) {
        sampleBatteries.groupBy { it.room }.forEach { (room, devices) ->
            val expanded = openRoom == room
            Surface(shape = RoundedCornerShape(14.dp), color = BatteryPanel) {
                Column {
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { openRoom = if (expanded) "" else room }
                        .padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
                        RoomPictogram(when (room) { "Living room" -> "livingroom"; else -> room.lowercase() })
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(room, style = MaterialTheme.typography.titleMedium)
                            val concern = devices.count { it.needsCheck }
                            val subtitle = when {
                                concern > 0 -> "$concern to check"
                                devices.size == 1 -> "1 device"
                                else -> "${devices.size} devices"
                            }
                            Text(subtitle,
                                color = BatteryMuted, style = MaterialTheme.typography.labelMedium)
                        }
                        Text(if (expanded) "−" else "+", color = BatteryMuted)
                    }
                    if (expanded) devices.forEach { device ->
                        HorizontalDivider(Modifier.padding(horizontal = 12.dp))
                        BatteryRow(device, showRoom = false, expanded = selected == device.key()) {
                            selected = if (selected == device.key()) null else device.key()
                        }
                    }
                }
            }
        }
    } else {
        listOf("Check first" to sampleBatteries.filter { it.needsCheck },
            "Other devices" to sampleBatteries.filterNot { it.needsCheck }).forEach { (heading, devices) ->
            Text(heading, style = MaterialTheme.typography.titleMedium)
            Surface(shape = RoundedCornerShape(14.dp), color = BatteryPanel) {
                Column {
                    devices.forEachIndexed { index, device ->
                        if (index != 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp))
                        BatteryRow(device, showRoom = true, expanded = selected == device.key()) {
                            selected = if (selected == device.key()) null else device.key()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BatteryRow(device: SampleBattery, showRoom: Boolean, expanded: Boolean, toggle: () -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = toggle).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).background(when {
                device.level == null -> BatteryMuted
                device.needsCheck -> BatteryLow
                else -> Color(0xFF12814C)
            }, CircleShape))
            Column(Modifier.weight(1f)) {
                Text(if (showRoom) "${device.room} · ${device.device}" else device.device,
                    style = MaterialTheme.typography.bodyLarge)
                Text(device.lastSeen, color = BatteryMuted, style = MaterialTheme.typography.bodySmall)
            }
            Text(device.level?.let { "$it%" } ?: "Unknown", color = if (device.needsCheck) BatteryLow else BatteryMuted,
                style = MaterialTheme.typography.labelLarge)
        }
        if (expanded) {
            Column(Modifier.fillMaxWidth().background(BatteryDetail).padding(horizontal = 27.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Battery history", style = MaterialTheme.typography.labelLarge)
                Text(device.replacement, color = BatteryMuted, style = MaterialTheme.typography.bodyMedium)
                device.cycle?.let { Text(it, color = BatteryMuted, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

private fun SampleBattery.key() = "$room/$device"
