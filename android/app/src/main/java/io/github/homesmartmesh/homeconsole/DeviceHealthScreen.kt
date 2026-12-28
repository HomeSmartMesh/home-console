package io.github.homesmartmesh.homeconsole

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val ClustersComplete = Color(0xFF12814C)

internal data class DeviceHealthSnapshot(
    val bridge: String,
    val parentMapAt: Long?,
    val parentScan: String?,
    val interview: InterviewRun?,
    val configure: ConfigureRun?,
    val devices: List<DeviceHealthEntry>,
    /** Null when the backend cannot open joining. */
    val join: JoinState? = null,
)

/** The latest reporting reconfiguration tracked by Silent. Only one runs at a time. */
internal data class ConfigureRun(
    val deviceId: String,
    val status: String,
    val startedAt: Long?,
    val finishedAt: Long?,
    val error: String?,
) {
    /** Running on the bridge, or waiting for the first contracted report afterwards. */
    val active: Boolean get() = status == "running" || status == "awaiting_report"
}

/** The latest targeted reinterview tracked by Silent. Only one runs at a time. */
internal data class InterviewRun(
    val deviceId: String,
    val status: String,
    val startedAt: Long?,
    val finishedAt: Long?,
    val error: String?,
    val clustersBefore: Int?,
) {
    val active: Boolean get() = status == "running" || status == "checking"
}

internal data class DeviceHealthEntry(
    val id: String,
    val name: String,
    val model: String?,
    val room: String?,
    val status: String,
    val interview: String?,
    val endpointCount: Int,
    val lastSeen: Long?,
    val contactAt: Long?,
    val closed: Boolean?,
    val endDevice: Boolean,
    val parentName: String?,
    val clusterCount: Int? = null,
    val expectedClusterCount: Int? = null,
    val linkQuality: Int? = null,
    val fields: List<HealthField> = emptyList(),
    val radiatorHealth: RadiatorHealth? = null,
    val type: String? = null,
) {
    val anyLate: Boolean get() = fields.any { it.late }
    val attention: Boolean get() = radiatorHealth?.attention == true || status in setOf("join_needed", "interview_incomplete", "overdue", "field_stale", "reporting_stopped")
    /** Null when the backend has no comparison, true when fewer clusters than a working peer of the same model. */
    val clustersMissing: Boolean? get() {
        val count = clusterCount ?: return null
        val expected = expectedClusterCount ?: return null
        return count < expected
    }
    val clusterSummary: String? get() {
        val count = clusterCount ?: return null
        val expected = expectedClusterCount
        return when {
            expected != null && count < expected -> "$count/$expected clusters"
            count == 0 -> "No clusters"
            else -> "$count clusters"
        }
    }
    val parentSummary: String? get() = when {
        clusterCount == null -> null
        endDevice -> parentName?.let { "via $it" } ?: "Parent unknown"
        else -> "Router"
    }
    val label: String get() {
        if (radiatorHealth?.alert == "active") return "Unexpected radiator heat"
        if (radiatorHealth?.auto == false) return "Valve not in Auto"
        if (radiatorHealth?.attention == true) return "Valve override needs attention"
        return registrationLabel
    }
    val registrationLabel: String get() = when (status) {
        "join_needed" -> "Join needed"
        "interviewing" -> "Interviewing"
        "interview_incomplete" -> "Interview incomplete"
        "overdue" -> "Last seen overdue"
        "field_stale" -> "Field not updating"
        "reporting_stopped" -> "Reporting stopped"
        "contact_observed" -> "Contact report seen"
        "registered", "contact_unverified" -> "Registered"
        "disabled" -> "Disabled"
        else -> "Unknown"
    }
}

/** The latest value and time of one field the device sent, with its reporting contract from the telemetry policy. */
internal data class HealthField(
    val name: String,
    val value: Any?,
    val at: Long?,
    val min: Int?,
    val max: Int?,
    val poll: Int?,
    val onChange: Boolean,
    val expected: Boolean,
    val late: Boolean,
    val stale: Boolean = false,
) {
    val label: String get() = FieldLabels[name] ?: name.replace('_', ' ').replaceFirstChar { it.uppercase() }

    val display: String get() = when (val v = value) {
        null -> "—"
        is Boolean -> when (name) {
            "contact" -> if (v) "Closed" else "Open"
            else -> if (v) "On" else "Off"
        }
        is Number -> {
            val number = v.toDouble()
            val unit = when (name) {
                "power" -> " W"
                "energy", "total_energy" -> " kWh"
                "current" -> " A"
                "voltage" -> if (number > 1000) " mV" else " V"
                "temperature", "local_temperature", "current_heating_setpoint", "device_temperature" -> " °C"
                "humidity", "battery", "pi_heating_demand" -> " %"
                "pressure" -> " hPa"
                "illuminance" -> " lx"
                else -> ""
            }
            compactNumber(number) + unit
        }
        else -> v.toString()
    }

    val contract: String get() {
        val parts = buildList {
            if (max != null) add("${span(min ?: 0)}–${span(max)}")
            if (poll != null) add("poll ${span(poll)}")
            if (onChange) add("on change")
        }
        return parts.joinToString(" · ").ifEmpty { if (expected) "device" else "—" }
    }
}

private val FieldLabels = mapOf(
    "power" to "Active power", "energy" to "Energy", "total_energy" to "Energy", "current" to "Current",
    "voltage" to "Voltage", "state" to "State", "contact" to "Contact", "action" to "Action",
    "battery" to "Battery", "temperature" to "Temperature", "humidity" to "Humidity", "pressure" to "Pressure",
    "illuminance" to "Illuminance", "device_temperature" to "Device temp.", "local_temperature" to "Temperature",
    "pi_heating_demand" to "Heating demand", "current_heating_setpoint" to "Setpoint",
    "window_override" to "Window override", "trv_mode" to "TRV mode", "valve_position" to "Valve position",
    "error_status" to "Error status",
)

private fun compactNumber(value: Double): String =
    if (value == kotlin.math.floor(value) && kotlin.math.abs(value) < 1e9) value.toLong().toString()
    else String.format(java.util.Locale.ROOT, "%.2f", value).trimEnd('0').trimEnd('.')

private fun span(seconds: Int): String = when {
    seconds < 60 -> "${seconds}s"
    seconds < 3_600 -> "${seconds / 60}m"
    else -> "${seconds / 3_600}h"
}

/** Compact age without the "ago" suffix, for dense rows. */
private fun shortAge(at: Long?, now: Long): String {
    val seconds = at?.let { now - it } ?: return "never"
    return when {
        seconds < 60 -> "${seconds.coerceAtLeast(0)}s"
        seconds < 3_600 -> "${seconds / 60}m"
        seconds < 86_400 -> "${seconds / 3_600}h"
        else -> "${seconds / 86_400}d"
    }
}

/** Zigbee2MQTT frontend link-quality bands: red below 75, amber below 125. */
private val LqiLow = Color(0xFFB3261E)
private val LqiFair = Color(0xFFA15C00)

private enum class HealthTab(val label: String) {
    Attention("Attention"), All("All devices"), Warnings("Warnings")
}

@Composable
internal fun DeviceHealthScreen(model: DashboardModel) {
    val unread = (model.unreadWarnings ?: 0) > 0
    // Unread warnings are what the dot on Health leads to.
    var chosen by rememberSaveable { mutableStateOf(if (unread) HealthTab.Warnings else HealthTab.Attention) }
    // An older Home API has no list of warnings, and lists no sensor while window detection is turned off.
    val tabs = HealthTab.entries.filter {
        it != HealthTab.Warnings || model.unreadWarnings != null || model.warnings?.sensors?.isNotEmpty() == true
    }
    val tab = chosen.takeIf { it in tabs } ?: HealthTab.Attention
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        tabs.forEachIndexed { index, item ->
            SegmentedButton(
                selected = tab == item,
                onClick = { chosen = item },
                shape = SegmentedButtonDefaults.itemShape(index, tabs.size),
                icon = {},
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.label, maxLines = 1)
                    if (item == HealthTab.Warnings && unread) NewsDot("Unread warnings")
                }
            }
        }
    }
    if (tab == HealthTab.Warnings) {
        WarningsList(model.warnings, model.warningsUnavailable, model.now, model::readWarnings)
        return
    }
    val snapshot = model.deviceHealth
    if (snapshot == null) {
        Text(if (model.deviceHealthUnavailable || model.reachable == false) {
            "Device health is unavailable from Silent."
        } else {
            "Loading device health…"
        })
        return
    }
    val live = model.current && !model.deviceHealthUnavailable && snapshot.bridge == "online"
    if (!live) Text("Live Zigbee status unavailable. Showing the last known devices.")
    val scanning = model.parentScanStarting || snapshot.parentScan == "running"
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = model::startParentScan, enabled = live && !scanning) {
            Text(if (scanning) "Scanning parents…" else "Refresh parents")
        }
        snapshot.parentMapAt?.let {
            Text("Network map ${age(it, model.now)}", Modifier.weight(1f).padding(top = 12.dp),
                style = MaterialTheme.typography.bodySmall)
        }
    }
    when {
        scanning -> Text("Scanning the Zigbee mesh. This can take up to two minutes.")
        model.parentScanError || snapshot.parentScan == "failed" -> Text("Could not run the parent scan.")
        snapshot.parentScan == "timed_out" -> Text("The parent scan timed out.")
    }
    val join = snapshot.join
    if (live && join != null) {
        var joining by rememberSaveable { mutableStateOf(false) }
        val session = join.session
        if (join.open == true && session?.active != true) {
            // Opened elsewhere, or before the Home API restarted.
            Text("Zigbee joining is open" + (join.endsAt?.let { " for ${(it - model.now).coerceAtLeast(0)} s" } ?: "") + ".",
                color = MaterialTheme.colorScheme.error)
            if (model.joinError) Text("Silent could not change joining.", color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = model::closeJoin, enabled = !model.joinBusy) { Text("Close joining") }
        } else if (session?.active == true && session.expectedId != null) {
            Text("Joining is open for ${displayName(session.expectedName ?: session.expectedId)}.")
        } else if (joining || (session != null && session.expectedId == null && join.active)) {
            HomeCard { Column(Modifier.fillMaxWidth().padding(CardPadding)) { JoinSection(null, snapshot, model) } }
        } else {
            OutlinedButton(onClick = { joining = true }) { Text("Join a device") }
        }
    }
    val devices = if (tab == HealthTab.Attention && live) {
        snapshot.devices.filter { it.attention }
    } else {
        snapshot.devices.sortedWith(compareBy<DeviceHealthEntry> { it.room == null }
            .thenBy { it.room.orEmpty() }.thenBy { it.name.lowercase() })
    }
    if (devices.isEmpty()) {
        Text(if (tab == HealthTab.Attention && live) "No devices need attention." else "No devices available.")
    }
    devices.forEachIndexed { index, device ->
        if (tab == HealthTab.All && (index == 0 || device.room != devices[index - 1].room)) {
            SectionTitle(device.room ?: "Room not assigned", Modifier.padding(start = 4.dp))
        }
        val expanded = selected == device.id
        HomeCard(Modifier.revealOnExpand(expanded)) {
            Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { selected = if (expanded) null else device.id }
                .padding(start = CardPadding, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    HealthDeviceIcon(device)
                    val room = device.room.takeIf { tab == HealthTab.Attention }
                    val muted = MaterialTheme.colorScheme.onSurfaceVariant
                    Text(
                        buildAnnotatedString {
                            append(displayName(device.name))
                            room?.let { withStyle(SpanStyle(color = muted, fontWeight = FontWeight.Normal)) { append(" · $it") } }
                        },
                        Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        if (live) device.label else "Unknown",
                        color = if (live && device.attention) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    ExpandChevron(expanded)
                }
                Row(Modifier.fillMaxWidth().padding(start = 34.dp, end = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val small = MaterialTheme.typography.bodySmall
                    Text(
                        device.clusterSummary ?: "—", Modifier.weight(0.8f), maxLines = 1,
                        style = small, fontWeight = if (device.clustersMissing == true) FontWeight.SemiBold else null,
                        color = when (device.clustersMissing) {
                            true -> MaterialTheme.colorScheme.error
                            false -> if (device.clusterCount == 0) MaterialTheme.colorScheme.onSurfaceVariant else ClustersComplete
                            null -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Text(device.parentSummary ?: "—", Modifier.weight(1.25f), maxLines = 1,
                        overflow = TextOverflow.Ellipsis, style = small)
                    Text("LQI ${device.linkQuality ?: "—"}", Modifier.weight(0.6f), maxLines = 1, style = small,
                        color = lqiColor(device.linkQuality))
                    FieldAges(device, live, model.now, Modifier.weight(0.9f))
                }
            }
            if (expanded) {
                ExpandedInset(Modifier.padding(start = CardPadding, end = CardPadding, bottom = CardPadding), spacing = 8.dp) {
                    if (displayName(device.name) != device.name) Text(device.name, style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        device.radiatorHealth?.let {
                            if (device.label != device.registrationLabel) Text(device.registrationLabel)
                            RadiatorHealthActions(it, device.name, model, live)
                        }
                        if (device.fields.isNotEmpty()) FieldsSection(device, live, model.now)
                        DetailSection("Radio", buildList {
                            add("Link quality" to (device.linkQuality?.let { "LQI $it" } ?: "Unknown") +
                                (device.lastSeen?.let { " · ${age(it, model.now)}" } ?: ""))
                            if (device.endDevice) {
                                add("Parent" to (device.parentName ?: "Unknown") +
                                    (snapshot.parentMapAt?.let { " · map ${age(it, model.now)}" } ?: ""))
                            } else if (device.clusterCount != null) add("Role" to "Router")
                        })
                        DetailSection("Interview", buildList {
                            device.interview?.let {
                                add("Bridge" to "${it.lowercase().replace('_', ' ').replaceFirstChar { c -> c.uppercase() }} · " +
                                    "${device.endpointCount} endpoint${if (device.endpointCount == 1) "" else "s"}")
                            }
                            device.clusterCount?.let { count ->
                                val expected = device.expectedClusterCount
                                add("Clusters" to if (expected != null && device.clustersMissing == true) {
                                    "$count of $expected seen on a working ${device.model ?: "peer"}"
                                } else "$count input clusters")
                            }
                        }, highlight = if (device.clustersMissing == true) "Clusters" else null)
                        DetailSection("Device", listOfNotNull(device.model?.let { "Model" to it }, "IEEE" to device.id))
                    }
                    if (live) when (device.status) {
                        "join_needed" -> Text("This device is not on the Zigbee network. Join it again.")
                        "overdue" -> Text("Check power and radio reachability first. If it stays silent, join it again.")
                        "field_stale" -> Text("${device.fields.filter { it.stale }.joinToString { it.label }} stopped updating. " +
                            "Reconfigure reporting to set up its reports again. If nothing follows, check power and radio reachability.")
                        else -> Unit
                    }
                    if (live && (device.status == "join_needed" || device.status == "overdue" ||
                            snapshot.join?.session?.expectedId == device.id)) {
                        JoinSection(device, snapshot, model)
                    }
                    val configureRun = snapshot.configure?.takeIf { it.deviceId == device.id }
                    if (live && (device.status in setOf("reporting_stopped", "field_stale") || configureRun != null)) {
                        ConfigureSection(device, configureRun, snapshot.configure, model)
                    }
                    val run = snapshot.interview?.takeIf { it.deviceId == device.id }
                    if (live && (device.status == "interview_incomplete" || run != null)) {
                        InterviewSection(device, run, snapshot.interview, model)
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthDeviceIcon(device: DeviceHealthEntry) {
    val names = device.fields.map { it.name }.toSet()
    val path = when {
        "contact" in names || device.closed != null -> "M4 5H11V19H4Z M15 7H20V17H15Z"
        "pi_heating_demand" in names || "local_temperature" in names -> "M3 8H21V17H3Z M7 8V17 M12 8V17 M17 8V17 M5 17V20 M19 17V20"
        "temperature" in names && "humidity" in names -> "M9 14V5A3 3 0 0 1 15 5V14A5 5 0 1 1 9 14 M12 8V17 M12 18H12.1"
        "power" in names -> "M9 3V8 M15 3V8 M6 8H18V12Q18 17 12 17Q6 17 6 12Z M12 17V21"
        "action" in names -> "M5 3H19V21H5Z M8 7H16V17H8Z M8 11H16"
        else -> "M12 3A9 9 0 1 1 12 21A9 9 0 1 1 12 3 M12 8V13 M12 16H12.1"
    }
    ControlPictogram(path, HomeColors.Ink, Modifier.size(24.dp))
}

@Composable
private fun lqiColor(lqi: Int?): Color = when {
    lqi == null -> MaterialTheme.colorScheme.onSurfaceVariant
    lqi < 75 -> LqiLow
    lqi < 125 -> LqiFair
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** Newest and oldest field ages; the oldest turns red when any contracted field is past its limit. */
@Composable
private fun FieldAges(device: DeviceHealthEntry, live: Boolean, now: Long, modifier: Modifier) {
    val small = MaterialTheme.typography.bodySmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val seen = device.fields.mapNotNull { it.at }
    val late = live && device.anyLate
    val text = buildAnnotatedString {
        if (seen.isEmpty()) {
            if (late) withStyle(SpanStyle(color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)) {
                append("missing")
            } else append(device.lastSeen?.let { shortAge(it, now) } ?: "—")
        } else {
            val newest = shortAge(seen.max(), now)
            val oldest = shortAge(seen.min(), now)
            if (newest != oldest || late) append("$newest / ")
            if (late) withStyle(SpanStyle(color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)) {
                append(if (device.fields.any { it.late && it.at == null }) "missing" else oldest)
            } else if (newest != oldest) append(oldest) else append(newest)
        }
    }
    Text(text, modifier, maxLines = 1, overflow = TextOverflow.Ellipsis, style = small, color = muted,
        textAlign = TextAlign.End)
}

@Composable
private fun SectionLabel(text: String, trailing: String? = null) {
    Row(Modifier.fillMaxWidth()) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        trailing?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FieldsSection(device: DeviceHealthEntry, live: Boolean, now: Long) {
    val small = MaterialTheme.typography.bodySmall
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val error = MaterialTheme.colorScheme.error
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionLabel("Reported fields", "last · contract")
        device.fields.forEach { field ->
            val late = live && field.late
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(field.label, Modifier.weight(1.1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium)
                Text(field.display, Modifier.weight(0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
                Text(shortAge(field.at, now), Modifier.width(44.dp), maxLines = 1, textAlign = TextAlign.End,
                    style = MaterialTheme.typography.bodyMedium, color = if (late) error else Color.Unspecified,
                    fontWeight = if (late) FontWeight.SemiBold else null)
                Text(field.contract, Modifier.weight(1.1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = small, color = muted, textAlign = TextAlign.End)
            }
        }
    }
}

@Composable
private fun DetailSection(title: String, rows: List<Pair<String, String>>, highlight: String? = null) {
    if (rows.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SectionLabel(title)
        rows.forEach { (key, value) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(key, Modifier.width(96.dp), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                    color = if (key == highlight) MaterialTheme.colorScheme.error else Color.Unspecified)
            }
        }
    }
}

@Composable
private fun ConfigureSection(
    device: DeviceHealthEntry,
    run: ConfigureRun?,
    latest: ConfigureRun?,
    model: DashboardModel,
) {
    val error = MaterialTheme.colorScheme.error
    val stopped = device.fields.filter { it.stale }.joinToString { it.label }
    val running = run?.status == "running" || model.configureStarting == device.id
    when {
        running -> Text(
            if (device.endDevice) "Reconfiguring… press the device button once so it wakes and answers."
            else "Reconfiguring… this can take up to a minute.",
            fontWeight = FontWeight.SemiBold,
        )
        run != null -> {
            val ended = run.finishedAt?.let { " · ${age(it, model.now)}" }.orEmpty()
            val (message, failed) = when (run.status) {
                "awaiting_report" -> "Bridge accepted. Waiting for ${stopped.ifEmpty { "the first report" }}." to false
                "reporting_restored" -> "Reporting restored." to false
                "no_report" -> "Bridge accepted, but the stalled fields did not report again." to true
                "timed_out" -> "No answer from Zigbee2MQTT within a minute." to true
                "failed" -> "Reconfiguration failed${run.error?.let { ": $it" }.orEmpty()}" to true
                else -> "Reconfiguration ${run.status.replace('_', ' ')}" to true
            }
            Text("Last reconfiguration: $message$ended", color = if (failed) error else ClustersComplete)
        }
        device.status == "reporting_stopped" -> Text(
            "The device is still connected, but ${stopped.ifEmpty { "its reported fields" }} stopped updating. " +
                "Reconfigure reporting to bind and set up its reports again."
        )
    }
    if (model.configureError == device.id) Text("Could not start the reconfiguration.", color = error)
    val otherRunning = latest?.status == "running" && latest.deviceId != device.id
    if (otherRunning) Text("Another device is being reconfigured.")
    if (!running && run?.status != "awaiting_report") {
        OutlinedButton(
            onClick = { model.startConfigure(device.id) },
            enabled = model.configureStarting == null && !otherRunning,
        ) { Text(if (run == null) "Reconfigure reporting" else "Reconfigure again") }
    }
}

@Composable
private fun InterviewSection(
    device: DeviceHealthEntry,
    run: InterviewRun?,
    latest: InterviewRun?,
    model: DashboardModel,
) {
    val error = MaterialTheme.colorScheme.error
    val active = run?.active == true || model.interviewStarting == device.id
    when {
        active -> Text(
            if (device.endDevice) "Interviewing… keep short-pressing the sensor button every few seconds until this finishes."
            else "Interviewing… this can take up to two minutes.",
            fontWeight = FontWeight.SemiBold,
        )
        run != null -> {
            val ended = run.finishedAt?.let { " · ${age(it, model.now)}" }.orEmpty()
            val before = run.clustersBefore
            val (message, failed) = when (run.status) {
                "descriptors_obtained" -> "Descriptors obtained: ${before ?: "?"} → ${device.clusterCount} clusters" to false
                "descriptors_missing" -> ("Bridge accepted, but descriptors are still missing " +
                    "(${device.clusterSummary ?: "no clusters"}). Wake the sensor and retry.") to true
                "timed_out" -> "No answer from Zigbee2MQTT within two minutes." to true
                "failed" -> "Interview failed${run.error?.let { ": $it" }.orEmpty()}" to true
                else -> "Interview ${run.status.replace('_', ' ')}" to true
            }
            Text("Last retry: $message$ended", color = if (failed) error else ClustersComplete)
        }
        device.endDevice -> Text("Short-press the sensor button to wake it, then start the interview.")
    }
    if (model.interviewError == device.id) Text("Could not start the interview.", color = error)
    val otherRunning = latest?.active == true && latest.deviceId != device.id
    if (otherRunning) Text("Another device interview is running.")
    if (!active) {
        OutlinedButton(
            onClick = { model.startInterview(device.id) },
            enabled = model.interviewStarting == null && !otherRunning,
        ) { Text(if (run == null) "Retry interview" else "Retry again") }
    }
}
