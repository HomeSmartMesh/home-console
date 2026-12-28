package io.github.homesmartmesh.homeconsole

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

private data class ServiceShortcut(val title: String, val detail: String, val port: Int)

private val Shortcuts = listOf(
    ServiceShortcut("Media Library", "Audio and NFC", 4322),
    ServiceShortcut("Zigbee2MQTT", "Devices and network", 8030),
    ServiceShortcut("Grafana", "Dashboards and metrics", 3000),
)

@Composable
internal fun ServicesPreview(model: DashboardModel) {
    val context = LocalContext.current
    val online = model.reachable?.takeIf { isRecent(model.checkedAt, model.now) }
    val current = model.snapshot.takeIf { model.current && online == true }
    val fixture = !model.api.requiresLanPermission
    val diagnostics = model.serviceDiagnostics

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            fixture -> Text("This test build uses a local fixture. Silent metrics are available in the LAN-connected build.")
            model.certificateError -> Text("Silent’s HTTPS certificate could not be verified.")
            model.missing != null -> Text("Silent is not reachable. ${model.missing?.label.orEmpty()}.")
            online == false -> Text("The phone could not reach Silent’s Home API.")
            model.serviceDiagnosticsUnavailable -> Text("Service diagnostics could not refresh. Try again after checking the Home API connection.")
            diagnostics?.observedAt == null && online == true -> Text("Collecting service metrics…")
        }
        ServiceDetails(diagnostics, model.now, online, current)
        if (!fixture) {
            Text("Open on Silent", style = MaterialTheme.typography.titleMedium)
            if (model.way is HomeWay.BuiltIn) Text("These pages open in the browser and need the home Wi-Fi or Android’s VPN.",
                style = MaterialTheme.typography.bodySmall)
            Surface(color = HomeColors.Card, shape = CardShape, shadowElevation = 1.dp) {
                Column {
                    Shortcuts.forEachIndexed { index, shortcut ->
                        if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp))
                        Row(
                            Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Open ${shortcut.title}") {
                                val uri = Uri.Builder().scheme("http")
                                    .encodedAuthority("${model.api.origin.host}:${shortcut.port}").path("/").build()
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                } catch (_: ActivityNotFoundException) {
                                    Toast.makeText(context, "No browser is available", Toast.LENGTH_SHORT).show()
                                }
                            }.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(shortcut.title, style = MaterialTheme.typography.bodyLarge)
                                Text(shortcut.detail, style = MaterialTheme.typography.bodySmall)
                            }
                            Text("↗")
                        }
                    }
                }
            }
        }
    }
}
