package io.github.homesmartmesh.homeconsole

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val MeterPanel = Color(0xFFFCFCF7)
private val MeterLabel = Color(0xFF485B55)
private val TrendColor = Color(0xFF386C78)

@Composable
internal fun SocketsScreen(model: DashboardModel) {
    val snapshot = model.snapshot
    val history = model.socketHistory
    val meters = snapshot?.socketMeters ?: snapshot?.outlets.orEmpty()
        .filter { it.id in setOf("pc", "sonos-front", "sonos-rear") }
        .map { SocketMeter(it.id, it.name, if (it.id == "pc") "Office" else "Living room",
            it.power, it.on, Reading(null), true) }
    if (meters.isEmpty()) {
        Text("Waiting for socket readings", color = MeterLabel)
        return
    }

    if (history?.available == true) {
        val end = history.end
        val through = if (end != null && model.now - end > 3900) {
            Instant.ofEpochSecond(end).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("EEE HH:mm"))
        } else "the last full hour"
        Text("Energy through $through. ≈ marks partial history.", color = MeterLabel,
            style = MaterialTheme.typography.bodySmall)
    } else {
        Text(if (history == null) "Loading power history…" else "Power history unavailable",
            color = MeterLabel, style = MaterialTheme.typography.bodySmall)
    }
    meters.groupBy { it.room }.forEach { (room, devices) ->
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(room, style = MaterialTheme.typography.titleMedium)
            devices.forEach { meter -> SocketMeterCard(meter, history?.meters?.get(meter.id), model) }
        }
    }
}

@Composable
private fun SocketMeterCard(meter: SocketMeter, history: MeterHistory?, model: DashboardModel) {
    val reading = meter.power
    val stamp = reading.observedAt
    val fresh = model.current && reading.fresh && stamp != null && model.now - stamp in 0..300
    val watts = reading.value
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MeterPanel) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(meter.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                val relay = when {
                    meter.relayStatus.value == "overpower" ->
                        if (model.current && meter.relayStatus.fresh) "Overpower" else "Last report: overpower"
                    !model.current -> null
                    meter.relayStatus.fresh && meter.relayStatus.value == "on" -> "Relay on"
                    meter.relayStatus.fresh && meter.relayStatus.value == "off" -> "Relay off"
                    meter.on.fresh && meter.on.value == true -> "Relay on"
                    meter.on.fresh && meter.on.value == false -> "Relay off"
                    else -> null
                }
                if (relay != null) {
                    Text(relay, color = if (relay.contains("overpower", ignoreCase = true)) Color(0xFF8F472C) else MeterLabel,
                        style = MaterialTheme.typography.labelSmall)
                }
            }
            if (!meter.configured) {
                Text("No power feed found", color = MeterLabel, style = MaterialTheme.typography.bodySmall)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(0.90f)) {
                        Text(watts?.let { "${meterNumber(it, 1)} W" } ?: "—", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(6.dp).background(if (fresh) Color(0xFF12814C) else Color(0xFF767D72),
                                CircleShape))
                            Text(when {
                                fresh -> "Now"
                                watts == null -> "No reading"
                                stamp == null -> "Last known"
                                else -> age(stamp, model.now)
                            }, color = MeterLabel, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    val trend = history?.trend.orEmpty()
                    if (trend.isNotEmpty()) Sparkline(trend, Modifier.weight(0.72f).height(32.dp))
                    else Spacer(Modifier.weight(0.72f))
                    Column(Modifier.weight(1.15f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        EnergyRow("24 h", history?.day)
                        EnergyRow("30 d", history?.month)
                    }
                }
            }
        }
    }
}

@Composable
private fun EnergyRow(period: String, total: EnergyTotal?) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(period, color = MeterLabel, style = MaterialTheme.typography.labelSmall)
        val value = total?.let { "${meterNumber(it.kWh, 2)} kWh" } ?: "—"
        Text(if (total?.partial == true) "≈ $value" else value, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.semantics {
                contentDescription = if (total?.partial == true) "$period, $value from partial history" else "$period, $value"
            })
    }
}

@Composable
private fun Sparkline(values: List<Double?>, modifier: Modifier) {
    val max = values.filterNotNull().maxOrNull() ?: return
    if (max == 0.0 || values.size < 2) return
    Canvas(modifier.semantics { contentDescription = "Hourly peak watts over the last 24 hours" }) {
        val margin = 2.dp.toPx()
        val step = (size.width - 2 * margin).coerceAtLeast(0f) / (values.size - 1)
        val height = (size.height - 2 * margin).coerceAtLeast(0f)
        var previous: Offset? = null
        values.forEachIndexed { index, value ->
            val point = value?.let { Offset(margin + index * step, margin + height * (1 - it / max).toFloat()) }
            if (point != null) {
                val last = previous
                if (last == null) drawCircle(TrendColor, 1.dp.toPx(), point)
                else drawLine(TrendColor, last, point, 1.8.dp.toPx(), StrokeCap.Round)
            }
            previous = point
        }
    }
}

private fun meterNumber(value: Double, digits: Int) =
    NumberFormat.getNumberInstance().apply { maximumFractionDigits = digits }.format(value)
