package io.github.homesmartmesh.homeconsole

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import kotlin.math.roundToInt

private val SurfaceColor = Color(0xFFFCFCF7)
private val SecondaryText = Color(0xFF43564D)
private val VerifiedGreen = Color(0xFF13B563)
private const val LightingFreshSeconds = 300L

@Composable
internal fun LightingScreen(model: DashboardModel) {
    val snapshot = model.snapshot
    val rooms = snapshot?.lightingRooms.orEmpty()
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    val pending = model.lightingPending
    val enabled = model.current && pending == null
    Button(
        onClick = { model.changeLighting("all", "", "on", false, "All lights off") },
        enabled = enabled && rooms.any { room -> room.lights.any { it.writable } },
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) { Text("All lights off", style = MaterialTheme.typography.titleMedium) }
    val feedback = pending ?: model.lightingFeedback
    if (feedback != null) {
        Text(feedback, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = SecondaryText, style = MaterialTheme.typography.bodyMedium)
    }
    if (rooms.isEmpty()) {
        Text("Waiting for room lighting", color = SecondaryText)
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 740.dp) 3 else 2
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rooms.chunked(columns).forEach { group ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.forEach { room ->
                        RoomTile(room, model, enabled, expandedId == room.id, Modifier.weight(1f)) {
                            expandedId = if (expandedId == room.id) null else room.id
                        }
                    }
                    repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                }
                group.firstOrNull { it.id == expandedId }?.let { RoomLights(it, model, enabled) }
            }
        }
    }
}

@Composable
private fun RoomTile(
    room: LightRoom,
    model: DashboardModel,
    enabled: Boolean,
    expanded: Boolean,
    modifier: Modifier,
    toggleDetails: () -> Unit,
) {
    val on = room.lights.any { it.on.value == true }
    val readings = room.lights.map { it.on }
    Card(modifier, shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceColor)) {
        Column(Modifier.fillMaxWidth().padding(10.dp)) {
            Column(
                Modifier.fillMaxWidth().heightIn(min = 55.dp)
                    .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                    .clickable(role = Role.Button, onClickLabel = "${if (expanded) "Hide" else "Show"} room lights",
                        onClick = toggleDetails),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(roomIcon(room.id), style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.semantics { hideFromAccessibility() })
                    Text(if (expanded) "−" else "+", color = SecondaryText,
                        modifier = Modifier.semantics { hideFromAccessibility() })
                }
                Text(room.name, style = MaterialTheme.typography.titleSmall)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                LightAge(readings, model, Modifier.weight(1f))
                Switch(checked = on, onCheckedChange = {
                    model.changeLighting("room", room.id, "on", it, room.name)
                }, enabled = enabled && room.lights.any { it.writable },
                    modifier = Modifier.semantics { contentDescription = "Switch ${room.name} lights" })
            }
        }
    }
}

@Composable
private fun RoomLights(room: LightRoom, model: DashboardModel, enabled: Boolean) {
    val dimmable = room.lights.filter { it.dimmable }
    val levels = dimmable.filter { it.on.value == true }.mapNotNull { it.brightness.value }
        .ifEmpty { dimmable.mapNotNull { it.brightness.value } }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceColor)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(room.name, style = MaterialTheme.typography.titleMedium)
            if (levels.isNotEmpty()) {
                Brightness("Room brightness", levels.average().roundToInt(), enabled && dimmable.any { it.writable }) {
                    model.changeLighting("room", room.id, "brightness", it, "${room.name} brightness")
                }
            }
            room.lights.forEach { light ->
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(light.name, style = MaterialTheme.typography.bodyLarge)
                        LightAge(listOf(light.on), model)
                    }
                    Switch(checked = light.on.value == true, onCheckedChange = {
                        model.changeLighting("light", light.id, "on", it, light.name)
                    }, enabled = enabled && light.writable,
                        modifier = Modifier.semantics { contentDescription = "Switch ${light.name}" })
                }
                if (light.dimmable) {
                    light.brightness.value?.let { value ->
                        Brightness("${light.name} brightness", value, enabled && light.writable) {
                            model.changeLighting("light", light.id, "brightness", it, "${light.name} brightness")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Brightness(label: String, value: Int, enabled: Boolean, commit: (Int) -> Unit) {
    var draft by rememberSaveable(label) { mutableStateOf<Float?>(null) }
    val shown = draft ?: value.toFloat()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Slider(
            value = shown,
            onValueChange = { draft = it },
            onValueChangeFinished = {
                val selection = draft?.roundToInt()
                draft = null
                if (selection != null && selection != value) commit(selection)
            },
            valueRange = 1f..100f,
            enabled = enabled,
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
        )
        Text("${shown.roundToInt()}%", Modifier.padding(start = 8.dp), color = SecondaryText,
            style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
internal fun SocketsScreen(model: DashboardModel) {
    val snapshot = model.snapshot
    val lightIds = snapshot?.lightingRooms.orEmpty().flatMap { it.lights }.map { it.id }.toSet()
    val sockets = snapshot?.outlets.orEmpty().filterNot { it.id == "poster" || it.id in lightIds }
    if (sockets.isEmpty()) {
        Text("Waiting for socket readings", color = SecondaryText)
        return
    }
    sockets.forEach { socket ->
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceColor)) {
            Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(socket.name, style = MaterialTheme.typography.titleMedium)
                    Text(when (socket.on.value) { true -> "On"; false -> "Off"; null -> "Unknown" },
                        color = SecondaryText, style = MaterialTheme.typography.bodyMedium)
                }
                Column(horizontalAlignment = Alignment.End) {
                    val watts = socket.power.value
                    if (watts != null) {
                        val format = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }
                        Text("${format.format(watts)} W", style = MaterialTheme.typography.titleMedium)
                    } else {
                        Text("No power reading", color = SecondaryText, style = MaterialTheme.typography.bodySmall)
                    }
                    LightAge(listOf(if (watts == null) socket.on else socket.power), model)
                }
            }
        }
    }
}

@Composable
private fun LightAge(readings: List<Reading<*>>, model: DashboardModel, modifier: Modifier = Modifier) {
    val observed = readings.mapNotNull { it.observedAt }.minOrNull()
    val bright = readings.isNotEmpty() && model.current && readings.all {
        val stamp = it.observedAt
        it.value != null && it.fresh && stamp != null && model.now - stamp in 0..LightingFreshSeconds
    }
    val old = observed != null && model.now - observed > LightingFreshSeconds
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).background(if (bright) VerifiedGreen else Color(0xFF767D72), CircleShape)
            .semantics { contentDescription = if (bright) "Current" else "Unverified or older reading" })
        if (old) Text(age(observed, model.now), color = SecondaryText, style = MaterialTheme.typography.labelSmall)
    }
}

private fun roomIcon(id: String) = when (id) {
    "livingroom" -> "🛋"
    "bedroom" -> "🛏"
    "office" -> "🖥"
    "kitchen" -> "🍳"
    "hallway" -> "🚪"
    "toilet" -> "🚽"
    "bathroom" -> "🛁"
    else -> "💡"
}
