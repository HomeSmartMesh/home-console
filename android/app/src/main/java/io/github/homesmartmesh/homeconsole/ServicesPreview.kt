package io.github.homesmartmesh.homeconsole

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

private val ServiceSurface = Color(0xFFFCFCF7)
private val StatusGreen = Color(0xFF176349)
private val StatusMuted = Color(0xFF57675D)

private data class ServiceItem(
    val title: String,
    val detail: String,
    val online: Boolean? = null,
    val url: Uri? = null,
)

@Composable
internal fun ServicesPreview(model: DashboardModel) {
    var grid by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val online = model.reachable?.let { it && isRecent(model.checkedAt, model.now) }
    val current = model.snapshot.takeIf { model.current && online == true }
    val statuses = listOf(
        status("Home API", online),
        status("MQTT broker", current?.brokerConnected),
        status("Hue Bridge", current?.hueReachable),
        status("Zigbee2MQTT", current?.zigbee2MqttHealthy),
    )
    val tools = if (model.api.requiresLanPermission) listOf(
        shortcut(model, "Media Library", "Audio and NFC", 4322),
        shortcut(model, "Zigbee2MQTT", "Devices and network", 8030),
        shortcut(model, "OpenThread", "Border Router", 8085),
        shortcut(model, "Grafana", "Dashboards and metrics", 3000),
    ) else emptyList()

    fun open(url: Uri) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, url))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No browser is available", Toast.LENGTH_SHORT).show()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !grid, onClick = { grid = false }, label = { Text("List") })
            FilterChip(selected = grid, onClick = { grid = true }, label = { Text("Grid") })
        }
        ServiceGroup("Live status", statuses, grid, ::open)
        if (tools.isNotEmpty()) ServiceGroup("Open on Silent", tools, grid, ::open)
    }
}

private fun status(title: String, online: Boolean?): ServiceItem = ServiceItem(
    title = title,
    detail = when (online) {
        true -> "Online"
        false -> "Unavailable"
        null -> "Unknown"
    },
    online = online,
)

private fun shortcut(model: DashboardModel, title: String, detail: String, port: Int) =
    ServiceItem(title, detail, url = Uri.Builder().scheme("http")
        .encodedAuthority("${model.api.origin.host}:$port").path("/").build())

@Composable
private fun ServiceGroup(title: String, items: List<ServiceItem>, grid: Boolean, open: (Uri) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (grid) {
            items.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { ServiceTile(it, open, Modifier.weight(1f)) }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            Surface(color = ServiceSurface, shape = RoundedCornerShape(16.dp)) {
                Column {
                    items.forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp))
                        ServiceLine(item, open)
                    }
                }
            }
        }
    }
}

@Composable
private fun ServiceLine(item: ServiceItem, open: (Uri) -> Unit) {
    Row(
        Modifier.fillMaxWidth().openShortcut(item, open).heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.url == null) {
            Text(item.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            ServiceStatus(item)
        } else {
            Column(Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.bodyLarge)
                Text(item.detail, color = StatusMuted, style = MaterialTheme.typography.bodySmall)
            }
            Text("↗", color = StatusMuted)
        }
    }
}

@Composable
private fun ServiceTile(item: ServiceItem, open: (Uri) -> Unit, modifier: Modifier) {
    Surface(modifier, color = ServiceSurface, shape = RoundedCornerShape(16.dp)) {
        Column(
            Modifier.fillMaxWidth().openShortcut(item, open).heightIn(min = 82.dp).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                if (item.url != null) Text("↗", color = StatusMuted)
            }
            if (item.url == null) ServiceStatus(item)
            else Text(item.detail, color = StatusMuted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ServiceStatus(item: ServiceItem) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = if (item.online == true) StatusGreen else StatusMuted
        Box(Modifier.size(7.dp).background(color, CircleShape))
        Text(item.detail, color = color, style = MaterialTheme.typography.bodySmall)
    }
}

private fun Modifier.openShortcut(item: ServiceItem, open: (Uri) -> Unit): Modifier =
    item.url?.let { url -> clickable(role = Role.Button, onClickLabel = "Open ${item.title}") { open(url) } } ?: this
