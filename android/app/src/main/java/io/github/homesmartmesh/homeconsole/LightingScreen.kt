package io.github.homesmartmesh.homeconsole

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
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
    val enabled = model.current
    Box(Modifier.fillMaxWidth()) {
        Button(
            onClick = { model.changeLighting("all", "", "on", false, "All lights off") },
            enabled = enabled && rooms.any { room -> room.lights.any { it.writable } },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF191B1A)),
            shape = RoundedCornerShape(14.dp),
        ) {
            ControlPictogram("M12 3V11 M7 6A8 8 0 1 0 17 6", androidx.compose.material3.LocalContentColor.current,
                Modifier.size(21.dp))
            Text("All lights off", Modifier.padding(start = 9.dp), style = MaterialTheme.typography.titleMedium)
        }
        if (model.lightingPending != null) {
            LinearProgressIndicator(
                Modifier.align(Alignment.BottomCenter).padding(horizontal = 18.dp)
                    .fillMaxWidth().height(2.dp),
            )
        }
    }
    if (rooms.isEmpty()) {
        Text("Waiting for room lighting", color = SecondaryText)
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 740.dp) 3 else 2
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val index = rooms.indexOfFirst { it.id == expandedId }
            val before = if (index < 0) rooms else rooms.take(index)
            before.chunked(columns).forEach { group -> RoomTiles(group, columns, model) { expandedId = it } }
            if (index >= 0) {
                ExpandedRoom(rooms[index], model) { expandedId = null }
                rooms.drop(index + 1).chunked(columns).forEach { group ->
                    RoomTiles(group, columns, model) { expandedId = it }
                }
            }
        }
    }
}

@Composable
private fun RoomTiles(rooms: List<LightRoom>, columns: Int, model: DashboardModel, expand: (String) -> Unit) {
    if (rooms.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        rooms.forEach { room ->
            Card(Modifier.weight(1f), shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SurfaceColor)) {
                Column(Modifier.fillMaxWidth().padding(10.dp)) {
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = 55.dp)
                            .semantics { stateDescription = "Collapsed" }
                            .clickable(role = Role.Button, onClickLabel = "Show room lights") { expand(room.id) },
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            RoomPictogram(room.id)
                            ExpandMark(false)
                        }
                        Text(room.name, style = MaterialTheme.typography.titleSmall)
                    }
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        LightAge(room.lights.map { it.on }, model, Modifier.weight(1f))
                        RoomPower(room, model)
                    }
                }
            }
        }
        repeat(columns - rooms.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun ExpandedRoom(room: LightRoom, model: DashboardModel, collapse: () -> Unit) {
    val requester = remember(room.id) { BringIntoViewRequester() }
    LaunchedEffect(room.id) {
        withFrameNanos { }
        requester.bringIntoView()
    }
    Card(Modifier.fillMaxWidth().bringIntoViewRequester(requester), shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFF92AA9A)),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF1E9))) {
        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp)
                    .semantics { stateDescription = "Expanded" }
                    .clickable(role = Role.Button, onClickLabel = "Hide room lights", onClick = collapse),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                RoomPictogram(room.id)
                Text(room.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                ExpandMark(true)
            }
            RoomPower(room, model)
        }
        HorizontalDivider(color = Color(0xFFB8CCBE))
        Column(Modifier.fillMaxWidth().background(SurfaceColor).padding(horizontal = 10.dp, vertical = 7.dp)) {
            if (room.groups.isEmpty()) {
                if (room.controllable) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Room brightness", Modifier.weight(0.39f), style = MaterialTheme.typography.labelMedium)
                        ScopedBrightness("room", room.id, "Room brightness", room.lights, model, Modifier.weight(0.61f))
                    }
                }
                LightRows(room.lights, room.controllable, model)
            } else {
                var openGroup by rememberSaveable(room.id) { mutableStateOf<String?>(null) }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    room.groups.forEach { group ->
                        LightGroupTile(group, model, openGroup == group.id) {
                            openGroup = if (openGroup == group.id) null else group.id
                        }
                    }
                }
                val grouped = room.groups.flatMap { it.lights }.map { it.id }.toSet()
                LightRows(room.lights.filterNot { it.id in grouped }, room.controllable, model)
            }
        }
    }
}

@Composable
private fun RoomPower(room: LightRoom, model: DashboardModel) {
    if (room.controllable) {
        LightSwitch(room.name, room.on == true, room.lights.any { it.writable }, model) {
            model.changeLighting("room", room.id, "on", it, room.name)
        }
    } else {
        Text(lightStatus(room.on.takeIf { model.current }), color = SecondaryText, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun ExpandMark(expanded: Boolean) {
    Text(if (expanded) "−" else "+", color = SecondaryText,
        modifier = Modifier.semantics { hideFromAccessibility() })
}

@Composable
private fun LightGroupTile(group: LightGroup, model: DashboardModel, expanded: Boolean, toggleDetails: () -> Unit) {
    val on = group.lights.any { it.available && it.on.fresh && it.on.value == true }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(11.dp),
        border = BorderStroke(1.dp, if (expanded) Color(0xFF92AA9A) else Color(0xFFDCE4DB)),
        colors = CardDefaults.cardColors(containerColor = if (expanded) Color(0xFFEAF1E9) else SurfaceColor)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.weight(0.46f).heightIn(min = 48.dp)
                    .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                    .clickable(role = Role.Button, onClickLabel = if (expanded) "Hide ${group.name} lights"
                        else "Show ${group.name} lights", onClick = toggleDetails),
                verticalArrangement = Arrangement.Center,
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(group.name, style = MaterialTheme.typography.titleSmall)
                    ExpandMark(expanded)
                }
                LightAge(group.lights.map { it.on }, model)
            }
            ScopedBrightness("group", group.id, "${group.name} brightness", group.lights, model, Modifier.weight(0.54f))
            LightSwitch(group.name, on, group.lights.any { it.writable }, model) {
                model.changeLighting("group", group.id, "on", it, group.name)
            }
        }
        if (expanded) {
            Column(Modifier.fillMaxWidth().background(SurfaceColor).padding(horizontal = 7.dp)) {
                LightRows(group.lights, true, model)
            }
        }
    }
}

@Composable
private fun ScopedBrightness(
    scope: String, id: String, label: String, lights: List<DeviceLight>, model: DashboardModel, modifier: Modifier,
) {
    val dimmable = lights.filter { it.available && it.dimmable && it.brightness.value != null }
    if (dimmable.isEmpty()) {
        Spacer(modifier)
        return
    }
    val levels = dimmable.filter { it.on.value == true && it.on.fresh }.mapNotNull { it.brightness.value }
    val activeLevel = levels.takeIf { model.current && it.isNotEmpty() }?.average()?.roundToInt()
    Brightness(label, activeLevel, model.current, model.current && dimmable.any { it.writable }, modifier) {
        model.changeLighting(scope, id, "brightness", it, label)
    }
}

@Composable
private fun LightRows(lights: List<DeviceLight>, controllable: Boolean, model: DashboardModel) {
    lights.forEach { light ->
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(0.43f)) {
                Text(light.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                LightAge(listOf(light.on), model)
            }
            if (light.available && controllable) {
                ScopedBrightness("light", light.id, "${light.name} brightness", listOf(light), model, Modifier.weight(0.57f))
            } else {
                Text(lightStatus(light.on.value.takeIf { model.current && light.available && light.on.fresh }),
                    Modifier.weight(0.57f), color = SecondaryText, style = MaterialTheme.typography.labelMedium)
            }
            if (controllable) {
                LightSwitch(light.name, light.available && light.on.value == true, light.writable, model) {
                    model.changeLighting("light", light.id, "on", it, light.name)
                }
            }
        }
    }
}

@Composable
private fun LightSwitch(name: String, on: Boolean, writable: Boolean, model: DashboardModel, change: (Boolean) -> Unit) {
    Switch(checked = model.current && on, onCheckedChange = change, enabled = model.current && writable,
        modifier = Modifier.semantics { contentDescription = "Switch $name lights" })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Brightness(label: String, value: Int?, current: Boolean, enabled: Boolean, modifier: Modifier, commit: (Int) -> Unit) {
    var draft by rememberSaveable(label) { mutableStateOf<Float?>(null) }
    val shown = draft ?: (value ?: 1).toFloat()
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        val colors = SliderDefaults.colors(inactiveTrackColor = Color(0xFFDCE4DB))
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
            colors = colors,
            track = { SliderDefaults.Track(sliderState = it, modifier = Modifier.height(6.dp),
                colors = colors, enabled = enabled, drawStopIndicator = null, thumbTrackGapSize = 2.dp) },
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
        )
        val level = when {
            !current -> "—"
            draft == null && value == null -> "Off"
            else -> "${shown.roundToInt()}%"
        }
        Text(level, Modifier.padding(start = 3.dp), color = SecondaryText,
            style = MaterialTheme.typography.labelSmall)
    }
}

private fun lightStatus(on: Boolean?) = when (on) {
    true -> "On"
    false -> "Off"
    null -> "Unavailable"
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
