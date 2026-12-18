package io.github.homesmartmesh.homeconsole

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import kotlin.math.roundToInt

private val Cool = Color(0xFF245EAA)
private val Mild = Color(0xFF655E77)
private val Warm = Color(0xFFA23E39)
private val ControlText = Color(0xFF4F5869)
private val ControlPanel = HomeColors.Card

private fun temperatureAccent(target: Double): Color = if (target <= 19) {
    lerp(Cool, Mild, ((target - 16) / 3).coerceIn(0.0, 1.0).toFloat())
} else {
    lerp(Mild, Warm, ((target - 19) / 3).coerceIn(0.0, 1.0).toFloat())
}

@Composable
internal fun HeatingAway(model: DashboardModel, modifier: Modifier = Modifier) {
    val away = model.snapshot?.heatingAway ?: return
    val pending = model.heatingPending
    val label = if (pending != null && pending.roomId == null) "Setting Away…" else "Away ${temperatureLabel(away.targetC)}"
    Button(
        onClick = { model.setHeating(null, away.targetC) },
        enabled = model.current && away.writable && pending == null && model.overridePending == null,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF244C73)),
        shape = CardShape,
    ) {
        ControlPictogram("M4 20V4H15V20 M2 20H17 M8 12H21 M18 9L21 12L18 15",
            androidx.compose.material3.LocalContentColor.current, Modifier.size(20.dp))
        Text(label, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun RoomHeatingControls(room: HeatingRoom, model: DashboardModel, onDiagnostics: () -> Unit) {
    val control = room.control
    if (control == null) {
        RoomDiagnosticsButton(onDiagnostics)
        return
    }
    val pending = model.heatingPending?.takeIf { it.roomId == room.id }
    val enabled = model.current && model.overridePending == null && (pending != null || (control.writable && model.heatingPending == null))
    val base = pending?.targetC ?: room.shownTarget.value
    var draft by remember(room.id) { mutableStateOf<Float?>(null) }
    val displayed = draft?.toDouble() ?: base
    val accent = temperatureAccent(displayed ?: 19.0)
    val shape = RoundedCornerShape(12.dp)

    fun submit(value: Double) {
        if (value != base) model.setHeating(room.id, value)
    }

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text(if (room.paused) "Target once resumed" else "Set target", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (pending != null) {
                Text("Updating…", color = ControlText, style = MaterialTheme.typography.labelMedium)
            }
            RoomDiagnosticsButton(onDiagnostics)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { base?.let { submit(it - 1) } },
                enabled = enabled && base != null && base - 1 >= control.minC, shape = shape, contentPadding = PaddingValues(0.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Cool),
                modifier = Modifier.size(60.dp, 52.dp).semantics { contentDescription = "Lower ${room.name} by 1 degree" }) {
                Text("−", style = MaterialTheme.typography.headlineSmall)
            }
            ValueText(displayed?.let(::temperatureNumber), "°C", MaterialTheme.typography.headlineMedium, color = accent)
            OutlinedButton(onClick = { base?.let { submit(it + 1) } },
                enabled = enabled && base != null && base + 1 <= control.maxC, shape = shape, contentPadding = PaddingValues(0.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Warm),
                modifier = Modifier.size(60.dp, 52.dp).semantics { contentDescription = "Raise ${room.name} by 1 degree" }) {
                Text("+", style = MaterialTheme.typography.headlineSmall)
            }
        }
        val steps = (((control.maxC - control.minC) / control.stepC).roundToInt() - 1).coerceAtLeast(0)
        Slider(
            value = (displayed ?: control.minC).coerceIn(control.minC, control.maxC).toFloat(),
            onValueChange = { draft = it },
            onValueChangeFinished = {
                val selection = draft
                draft = null
                if (selection != null) {
                    val increments = ((selection - control.minC) / control.stepC).roundToInt()
                    submit((control.minC + increments * control.stepC).coerceIn(control.minC, control.maxC))
                }
            },
            valueRange = control.minC.toFloat()..control.maxC.toFloat(), steps = steps,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent,
                inactiveTrackColor = HomeColors.Divider, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
            enabled = enabled, modifier = Modifier.semantics { contentDescription = "${room.name} target temperature" },
        )
        if (control.presets.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                control.presets.forEach { preset ->
                    val selected = preset.targetC == base
                    val presetColor = temperatureAccent(preset.targetC)
                    Surface(
                        modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                            .clickable(enabled = enabled, role = Role.Button) { submit(preset.targetC) },
                        shape = shape, color = lerp(ControlPanel, presetColor, if (selected) 0.18f else 0.08f),
                        contentColor = presetColor,
                        border = BorderStroke(1.dp, lerp(ControlPanel, presetColor, if (selected) 1f else 0.48f)),
                    ) {
                        Column(Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(preset.name, style = MaterialTheme.typography.labelMedium)
                            Text(temperatureLabel(preset.targetC),
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoomDiagnosticsButton(onClick: () -> Unit) {
    IconButton(onClick, modifier = Modifier.semantics { contentDescription = "Room diagnostics" }) {
        ControlPictogram("M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0-18 M12 11v5 M12 8v.1",
            ControlText, Modifier.size(22.dp))
    }
}

private fun temperatureNumber(value: Double) =
    NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }.format(value)

private fun temperatureLabel(value: Double) =
    "${NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }.format(value)} °C"
