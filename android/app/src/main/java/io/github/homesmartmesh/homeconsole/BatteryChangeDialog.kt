package io.github.homesmartmesh.homeconsole

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.launch
import org.json.JSONException
import org.json.JSONObject

internal data class BatteryEdit(val device: BatteryDevice, val change: BatteryChange? = null, val action: String = "record")

@Composable
internal fun BatteryHistory(
    device: BatteryDevice, now: Long, writable: Boolean, edit: (BatteryEdit) -> Unit,
) {
    Text("Change history", style = MaterialTheme.typography.titleSmall)
    val context = if (device.lastChange == null) "Change date unknown" else changedSince(device, now)
    Text(context, style = MaterialTheme.typography.bodySmall)
    OutlinedButton(onClick = { edit(BatteryEdit(device)) }, enabled = writable) { Text("Record battery change") }
    for (change in device.changes) {
        HorizontalDivider()
        val candidate = change.status == "candidate"
        val source = when {
            candidate -> "Possible battery change"
            change.source == "automatic" -> "Detected · estimated"
            change.source == "confirmed" -> "Confirmed detection"
            else -> "Recorded manually"
        }
        Text(listOfNotNull(source, change.date, change.time).joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
        val details = listOfNotNull(
            change.cells.brand, change.cells.chemistry,
            change.cells.nominalV?.let { "$it V" }, change.cells.capacityMah?.let { "$it mAh" },
        )
        if (details.isNotEmpty()) Text(details.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
        if (change.fromAt != null && change.toAt != null) {
            val zone = ZoneId.of(change.zone)
            val formatter = DateTimeFormatter.ofPattern("MMM d, HH:mm").withZone(zone)
            val window = "${formatter.format(Instant.ofEpochSecond(change.fromAt))} to " +
                formatter.format(Instant.ofEpochSecond(change.toAt))
            Text("$window · ${change.fromV} V to ${change.toV} V", style = MaterialTheme.typography.bodySmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (candidate) {
                TextButton(onClick = { edit(BatteryEdit(device, change, "confirm")) }, enabled = writable) { Text("Confirm") }
                TextButton(onClick = { edit(BatteryEdit(device, change, "dismiss")) }, enabled = writable) { Text("Dismiss") }
            } else {
                TextButton(onClick = { edit(BatteryEdit(device, change, "correct")) }, enabled = writable) { Text("Edit") }
                TextButton(onClick = { edit(BatteryEdit(device, change, "remove")) }, enabled = writable) { Text("Remove") }
            }
        }
    }
}

internal fun changedSince(device: BatteryDevice, now: Long): String =
    device.lastChange?.let { "Changed ${it.relativeAge(now).replaceFirstChar { c -> c.lowercase() }}" } ?: "Change date unknown"

@Composable
internal fun BatteryChangeDialog(
    edit: BatteryEdit, presets: List<BatteryPreset>, model: DashboardModel, close: () -> Unit,
) {
    val device = edit.device
    val change = edit.change
    val form = edit.action == "record" || edit.action == "correct"
    val cylindrical = device.cell in listOf("AA", "AAA")
    val initial = remember { ZonedDateTime.now() }
    val timeFormat = remember { DateTimeFormatter.ofPattern("HH:mm:ss") }
    var day by rememberSaveable { mutableStateOf(change?.date ?: initial.toLocalDate().toString()) }
    var useTime by rememberSaveable { mutableStateOf(change == null || change.time != null) }
    var wallTime by rememberSaveable { mutableStateOf(change?.time ?: initial.format(timeFormat)) }
    val zone = change?.zone?.let(ZoneId::of) ?: initial.zone
    var brand by rememberSaveable { mutableStateOf(change?.cells?.brand.orEmpty()) }
    var chemistry by rememberSaveable { mutableStateOf(change?.cells?.chemistry.orEmpty()) }
    var voltage by rememberSaveable { mutableStateOf(change?.cells?.nominalV?.toString().orEmpty()) }
    var capacity by rememberSaveable { mutableStateOf(change?.cells?.capacityMah?.toString().orEmpty()) }
    var rechargeable by rememberSaveable { mutableStateOf(change?.cells?.rechargeable) }
    var presetId by rememberSaveable { mutableStateOf<String?>(null) }
    var presetMenu by remember { mutableStateOf(false) }
    var chemistryMenu by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var feedback by rememberSaveable { mutableStateOf<String?>(null) }
    val requests = remember { mutableMapOf<String, String>() }
    val job = rememberCoroutineScope()
    val eligible = presets.filter { it.format == device.cell || it.format == null }

    fun setFields(cells: InstalledCells) {
        brand = cells.brand.orEmpty()
        chemistry = cells.chemistry.orEmpty()
        voltage = cells.nominalV?.toString().orEmpty()
        capacity = cells.capacityMah?.toString().orEmpty()
        rechargeable = cells.rechargeable
    }

    fun submit(action: String) {
        val body = JSONObject().put("action", action)
        val volts = voltage.replace(',', '.').toDoubleOrNull()
        val mah = capacity.toIntOrNull()
        if (action == "preset" || form) {
            if (cylindrical && ((voltage.isNotBlank() && (volts == null || !volts.isFinite() || volts <= 0)) ||
                        (capacity.isNotBlank() && (mah == null || mah <= 0)))) {
                feedback = "Enter a valid nominal voltage and capacity."
                return
            }
            body.put("brand", brand.trim().takeIf { it.isNotEmpty() })
            if (cylindrical) {
                body.put("chemistry", chemistry.trim().takeIf { it.isNotEmpty() })
                body.put("nominalV", volts).put("capacityMah", mah).put("rechargeable", rechargeable)
            }
        }
        if (action == "preset") {
            if (brand.isBlank()) {
                feedback = "Enter a brand for this preset."
                return
            }
            body.put("presetId", presetId).put("format", device.cell)
        } else {
            body.put("deviceId", device.id).put("transport", device.transport).put("eventId", change?.id)
            if (form) {
                val date = runCatching { LocalDate.parse(day.trim()) }.getOrNull()
                val time = if (useTime) runCatching { LocalTime.parse(wallTime.trim()) }.getOrNull() else null
                if (date == null || (useTime && time == null)) {
                    feedback = "Enter a date as YYYY-MM-DD and a time as HH:MM or HH:MM:SS."
                    return
                }
                body.put("date", date.toString()).put("time", time?.format(timeFormat)).put("zone", zone.id)
                if (time != null) {
                    val offsets = zone.rules.getValidOffsets(date.atTime(time))
                    val preferred = initial.offset.takeIf { it in offsets } ?: offsets.firstOrNull()
                    if (preferred != null) body.put("offsetSeconds", preferred.totalSeconds)
                }
            }
        }
        val fingerprint = body.toString()
        body.put("requestId", requests.getOrPut(fingerprint) { UUID.randomUUID().toString() })
        saving = true
        feedback = null
        job.launch {
            try {
                val id = model.submitBatteryAction(body)
                if (action == "preset") {
                    presetId = id
                    feedback = "Preset saved"
                } else close()
            } catch (error: IOException) {
                feedback = error.message ?: "Battery history could not be saved."
            } catch (_: JSONException) {
                feedback = "Silent returned an invalid response. Try again."
            } finally {
                saving = false
            }
        }
    }

    val title = when (edit.action) {
        "correct" -> "Edit battery change"
        "remove" -> "Remove battery change?"
        "confirm" -> "Confirm battery change?"
        "dismiss" -> "Dismiss this suggestion?"
        else -> "Record battery change"
    }
    AlertDialog(
        onDismissRequest = { if (!saving) close() },
        title = { Text(title) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${device.name} · ${device.cellLabel}")
                if (form) {
                    if (edit.action == "record") Text("Remove the old battery, record the change here, then insert the new battery.")
                    OutlinedTextField(day, { day = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true,
                        enabled = !saving, modifier = Modifier.fillMaxWidth())
                    Row {
                        Checkbox(useTime, { useTime = it }, enabled = !saving)
                        Text("Include time", Modifier.padding(top = 12.dp))
                    }
                    if (useTime) OutlinedTextField(wallTime, { wallTime = it }, label = { Text("Time (HH:MM:SS)") },
                        singleLine = true, enabled = !saving, modifier = Modifier.fillMaxWidth())
                    if (cylindrical) {
                        Box {
                            OutlinedButton(onClick = { presetMenu = true }, enabled = !saving) { Text("Choose cell preset") }
                            DropdownMenu(expanded = presetMenu, onDismissRequest = { presetMenu = false }) {
                                DropdownMenuItem(text = { Text("Custom cells") }, onClick = {
                                    presetId = null
                                    setFields(InstalledCells())
                                    presetMenu = false
                                })
                                for (preset in eligible) {
                                    val values = listOfNotNull(
                                        preset.format, preset.cells.brand, preset.cells.chemistry,
                                        preset.cells.nominalV?.let { "$it V" }, preset.cells.capacityMah?.let { "$it mAh" },
                                        if (preset.format == null) "Assign format" else null,
                                    )
                                    DropdownMenuItem(text = { Text(values.joinToString(" · ")) }, onClick = {
                                        presetId = preset.id
                                        setFields(preset.cells)
                                        presetMenu = false
                                    })
                                }
                            }
                        }
                    }
                    OutlinedTextField(brand, { brand = it }, label = { Text("Brand (optional)") }, singleLine = true,
                        enabled = !saving, modifier = Modifier.fillMaxWidth())
                    if (cylindrical) {
                        OutlinedTextField(chemistry, { chemistry = it }, label = { Text("Chemistry (optional)") },
                            singleLine = true, enabled = !saving, modifier = Modifier.fillMaxWidth())
                        Box {
                            TextButton(onClick = { chemistryMenu = true }, enabled = !saving) { Text("Common chemistries") }
                            DropdownMenu(expanded = chemistryMenu, onDismissRequest = { chemistryMenu = false }) {
                                DropdownMenuItem(text = { Text("Alkaline · 1.5 V") }, onClick = {
                                    chemistry = "Alkaline"
                                    voltage = "1.5"
                                    rechargeable = false
                                    chemistryMenu = false
                                })
                                DropdownMenuItem(text = { Text("NiMH · 1.2 V") }, onClick = {
                                    chemistry = "NiMH"
                                    voltage = "1.2"
                                    rechargeable = true
                                    chemistryMenu = false
                                })
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(voltage, { voltage = it }, label = { Text("Volts") }, singleLine = true,
                                enabled = !saving, modifier = Modifier.weight(1f))
                            OutlinedTextField(capacity, { capacity = it }, label = { Text("mAh") }, singleLine = true,
                                enabled = !saving, modifier = Modifier.weight(1f))
                        }
                        TextButton(onClick = {
                            rechargeable = when (rechargeable) { null -> true; true -> false; false -> null }
                        }, enabled = !saving) {
                            Text(when (rechargeable) { null -> "Rechargeable unknown"; true -> "Rechargeable"; false -> "Single-use" })
                        }
                        TextButton(onClick = { submit("preset") }, enabled = !saving && brand.isNotBlank()) {
                            Text(if (presetId == null) "Save as preset" else "Update preset for ${device.cell}")
                        }
                    }
                } else if (change != null) {
                    Text("Change date ${change.date}")
                }
                feedback?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = { submit(edit.action) },
                enabled = !saving && !(form && eligible.any { it.id == presetId && it.format == null })) {
                Text(if (saving) "Saving…" else when (edit.action) {
                    "remove" -> "Remove"
                    "dismiss" -> "Dismiss"
                    "confirm" -> "Confirm"
                    else -> "Save change"
                })
            }
        },
        dismissButton = { TextButton(onClick = close, enabled = !saving) { Text("Cancel") } },
    )
}
