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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class ServiceRestart(val at: Long, val reason: String)
internal data class ServiceMetrics(
    val name: String, val state: String, val cpu: Double?, val cpuAverage: Double?,
    val memory: Double?, val memoryAverage: Double?, val samples: Int, val restartCount: Int?,
    val restarts: List<ServiceRestart>,
)
internal data class ServiceHttp(val name: String, val status: Int?, val ms: Int, val error: String?)
internal data class ServiceDiagnostics(
    val observedAt: Long?, val interval: Int, val services: List<ServiceMetrics>, val http: List<ServiceHttp>,
) {
    companion object {
        fun parse(json: JSONObject): ServiceDiagnostics = ServiceDiagnostics(
            json.number("observedAt")?.toLong(), json.optInt("intervalSeconds", 30),
            json.entries("services").map { item ->
                ServiceMetrics(item.getString("name"), item.getString("state"),
                    item.number("cpuPct"), item.number("cpuAvgPct"), item.number("memoryBytes"),
                    item.number("memoryAvgBytes"), item.optInt("samples"), item.number("restartCount")?.toInt(),
                    item.entries("recentRestarts").map { ServiceRestart(it.getLong("at"), it.getString("reason")) })
            },
            json.entries("http").map {
                ServiceHttp(it.getString("name"), it.number("status")?.toInt(),
                    it.getInt("ms"), it.opt("error") as? String)
            },
        )
    }
}

private fun JSONObject.number(key: String) = (opt(key) as? Number)?.toDouble()

private fun JSONObject.entries(key: String): List<JSONObject> = optJSONArray(key)?.let { array ->
    (0 until array.length()).mapNotNull { array.optJSONObject(it) }
}.orEmpty()

private val diagnosticTime = DateTimeFormatter.ofPattern("dd MMM HH:mm", Locale.getDefault())
private fun sampleTime(seconds: Long) = diagnosticTime.format(Instant.ofEpochSecond(seconds).atZone(ZoneId.systemDefault()))

@Composable
internal fun ServiceDetails(data: ServiceDiagnostics?, now: Long, online: Boolean?, live: DashboardSnapshot?) {
    val observed = data?.observedAt
    val interval = data?.interval ?: 30
    val fresh = observed != null && now - observed in -15..(interval * 3L)
    val statusByName = mapOf("Home API" to online, "MQTT broker" to live?.brokerConnected,
        "Zigbee2MQTT" to live?.zigbee2MqttHealthy, "Hue automation" to live?.hueReachable)
    val healthByName = mapOf("Home API" to "Home API health",
        "Zigbee2MQTT" to "Zigbee2MQTT web", "InfluxDB" to "InfluxDB health")
    val http = data?.http.orEmpty().associateBy { it.name }
    val rows = data?.services.orEmpty().ifEmpty {
        statusByName.map { (name,status) ->
            ServiceMetrics(name, if (status == true) "active" else "unknown",
                null, null, null, null, 0, null, emptyList())
        }
    }
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Service", Modifier.weight(1.48f), style = MaterialTheme.typography.labelMedium)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Text("Now", style = MaterialTheme.typography.labelMedium)
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Text("24 h avg", style = MaterialTheme.typography.labelMedium)
            }
        }
        HorizontalDivider()
        for (row in rows) {
            ServiceMetricRow(row, statusByName[row.name], http[healthByName[row.name]], observed != null && !fresh)
            HorizontalDivider()
        }
        if (observed != null) {
            val seconds = rows.minOf { it.samples } * interval
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(if (fresh) "Sampled ${sampleTime(observed)} · CPU 100% = one core"
                    else "Last sample ${sampleTime(observed)} · Metrics stale", style = MaterialTheme.typography.labelSmall)
                if (seconds < 86400) Text("24 h coverage ${coverage(seconds)}",
                    style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun ServiceMetricRow(service: ServiceMetrics, ready: Boolean?, check: ServiceHttp?, stale: Boolean) {
    var expanded by rememberSaveable(service.name) { mutableStateOf(false) }
    val state = when (service.state) {
        "active" -> if (ready == false) "Degraded" else "Running"
        "inactive" -> "Stopped"
        "failed" -> "Failed"
        "activating" -> "Starting"
        "deactivating" -> "Stopping"
        else -> if (ready == false) "Unavailable" else "Unknown"
    }
    val positive = !stale && state == "Running"
    val stateColor = if (positive) Color(0xFF176349) else MaterialTheme.colorScheme.onSurfaceVariant
    val restart = service.restartCount?.let { if (it == 1) "1 restart" else "$it restarts" }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1.48f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(service.name, style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(5.dp).background(stateColor, CircleShape))
                    Text(if (stale) "Last seen $state" else state, color = stateColor,
                        style = MaterialTheme.typography.labelSmall)
                }
                if (check != null) Text(check.status?.let { "HTTP $it · ${check.ms} ms" } ?: check.error ?: "HTTP unknown",
                    style = MaterialTheme.typography.labelSmall)
                if (restart != null && service.restarts.isEmpty()) Text(restart, style = MaterialTheme.typography.labelSmall)
            }
            MetricColumn(service.cpu, service.memory, Modifier.weight(1f), true)
            MetricColumn(service.cpuAverage, service.memoryAverage, Modifier.weight(1f), false)
        }
        if (restart != null) {
            if (service.restarts.isNotEmpty()) {
                Text(restart + if (expanded) "  ▴" else "  ▸",
                    Modifier.clickable(onClickLabel = if (expanded) "Hide restart details" else "Show restart details") {
                        expanded = !expanded
                    }.padding(vertical = 4.dp), color = Color(0xFF80501F), style = MaterialTheme.typography.labelMedium)
                if (expanded) for (restartEvent in service.restarts) {
                    Text("${sampleTime(restartEvent.at)} · ${restartEvent.reason}",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun MetricColumn(cpu: Double?, bytes: Double?, modifier: Modifier, current: Boolean) {
    Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val style = if (current) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall
        Text(cpu?.let { percent(it) + " CPU" } ?: "—", style = style)
        Text(memory(bytes), style = style)
    }
}

private fun percent(value: Double?): String = value?.let { String.format(Locale.getDefault(), "%.1f%%", it) } ?: "—"
private fun memory(value: Double?): String = value?.let {
    if (it >= 1073741824) String.format(Locale.getDefault(), "%.2f GiB", it / 1073741824)
    else String.format(Locale.getDefault(), "%.0f MiB", it / 1048576)
} ?: "—"

private fun coverage(seconds: Int) = when {
    seconds == 0 -> "pending"
    seconds < 60 -> "${seconds}s"
    else -> "${seconds / 60} min"
}
