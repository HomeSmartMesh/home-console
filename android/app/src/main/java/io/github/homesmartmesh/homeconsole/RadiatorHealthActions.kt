package io.github.homesmartmesh.homeconsole

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

internal data class RadiatorHealth(
    val roomId: String,
    val canClose: Boolean,
    val alert: String?,
    val evidence: JSONObject?,
    val action: String?,
    val thermal: String?,
    val readback: JSONObject?,
    val motor: JSONObject? = null,
) {
    val attention: Boolean
        get() = alert == "active" || alert == "evidence_stale" ||
            action in setOf("unverified", "override_lost") || retryAfterWarm

    /** A verified close whose radiator stayed warm may need another full stroke. */
    val retryAfterWarm: Boolean
        get() = action == "verified" && thermal == "still_warm"

    val canStartClose: Boolean
        get() = canClose && (action !in setOf("working", "verified") || retryAfterWarm)

    companion object {
        fun parse(json: JSONObject): RadiatorHealth {
            val alert = json.optJSONObject("alert")
            val action = json.optJSONObject("action")
            return RadiatorHealth(
                json.getString("roomId"), json.optBoolean("canClose"), alert?.optString("status"),
                if (alert?.optString("status") in setOf("active", "evidence_stale"))
                    alert?.optJSONObject("evidence") ?: json.optJSONObject("evidence")
                else json.optJSONObject("evidence"),
                action?.optString("status"), json.optString("thermal"), action?.optJSONObject("readback"),
                action?.optJSONObject("motor"),
            )
        }
    }
}

@Composable
internal fun RadiatorHealthActions(initial: RadiatorHealth, name: String, model: DashboardModel, live: Boolean) {
    var status by remember(initial.roomId) { mutableStateOf(initial) }
    var confirmation by remember(initial.roomId) { mutableStateOf(false) }
    var pending by remember(initial.roomId) { mutableStateOf(false) }
    var outcome by remember(initial.roomId) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(initial.roomId, live) {
        status = initial
        while (live) {
            try {
                model.valveRecovery(initial.roomId).radiatorHealth?.let { status = it }
            } catch (_: IOException) {
                status = status.copy(canClose = false)
            } catch (_: JSONException) {
                status = status.copy(canClose = false)
            }
            delay(if (status.action == "working") 1_000 else 5_000)
        }
    }

    if (status.alert in setOf("active", "evidence_stale")) {
        Text("Unexpected radiator heat", color = MaterialTheme.colorScheme.error)
        if (status.alert == "evidence_stale") Text("Latest evidence is incomplete. Showing the last recorded warning.")
        status.evidence?.let { reading ->
            listOf(
                Triple("Radiator", "radiatorC", "°C"), Triple("Room", "ambientC", "°C"),
                Triple("Effective target", "targetC", "°C"), Triple("Thermostat", "valveC", "°C"),
                Triple("Heating demand", "demand", "%"),
            ).forEach { (label, key, unit) ->
                if (!reading.isNull(key)) {
                    val value = String.format(Locale.getDefault(), if (unit == "%") "%.0f" else "%.1f",
                        reading.getDouble(key))
                    val stamp = reading.optDouble(key + "At")
                    val observed = if (stamp.isFinite()) " · ${age(stamp.toLong(), model.now)}" else ""
                    Text("$label $value $unit$observed", style = MaterialTheme.typography.bodySmall)
                }
            }
            when (reading.optInt("mode")) {
                1 -> Text("Direct valve control", style = MaterialTheme.typography.bodySmall)
                2 -> Text("Automatic regulation", style = MaterialTheme.typography.bodySmall)
            }
            if (reading.optBoolean("windowOverride")) Text("Window setback active", style = MaterialTheme.typography.bodySmall)
        }
    } else {
        status.evidence?.takeUnless { it.isNull("radiatorC") }?.let { reading ->
            val value = String.format(Locale.getDefault(), "%.1f °C", reading.getDouble("radiatorC"))
            val observed = age(reading.getDouble("radiatorCAt").toLong(), model.now)
            Text("Radiator $value · $observed", style = MaterialTheme.typography.bodySmall)
        }
    }

    val result = when {
        pending || status.action == "working" -> "Opening the valve fully, then closing it and checking the motor…"
        outcome == "connection_error" -> "Could not read the close result. Check status before trying again."
        outcome == "busy" -> "Another heating operation is in progress."
        outcome == "not_ready" -> "The valve is unavailable."
        status.retryAfterWarm -> "The valve reported closed, but the radiator is still warm. Try the close again, " +
            "then check the valve pin."
        status.action == "verified" -> "Valve closed: the motor confirmed the full stroke. Direct valve control is active."
        status.action == "no_read_reply" -> "The valve did not answer the initial check. No close command was sent."
        status.action == "override_lost" -> "The valve left the confirmed closed setting."
        status.action == "unverified" && status.readback?.optInt("valve_position", -1) == 0 &&
            status.motor?.optBoolean("closed") == false ->
            "The valve reports closed, but the motor did not confirm moving. Check that the radiator cools."
        status.action == "unverified" && status.readback?.optInt("trv_mode") == 1 ->
            "Direct control confirmed. Closed position is unverified."
        status.action == "unverified" -> "Closed position and override are unverified."
        status.action == "failed" && status.motor?.optBoolean("leftOpen") == true ->
            "The valve was opened but the close could not be sent. Try again now."
        status.action == "failed" -> "The close request could not be sent."
        else -> null
    }
    result?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    when (status.thermal) {
        "waiting" -> Text("Waiting for radiator cooling evidence.", style = MaterialTheme.typography.bodySmall)
        "cooling" -> Text("Radiator cooling observed.", style = MaterialTheme.typography.bodySmall)
        "still_warm" -> Text("Radiator cooling has not been verified.", style = MaterialTheme.typography.bodySmall)
    }
    TextButton(
        enabled = live && status.canStartClose && !pending,
        onClick = { confirmation = true },
    ) { Text(if (status.retryAfterWarm) "Force valve closed again" else "Force valve closed") }

    if (confirmation) {
        AlertDialog(
            onDismissRequest = { confirmation = false },
            title = { Text("Force valve closed") },
            text = { Text("Close $name using direct valve control? The valve first opens fully for about " +
                "15 seconds so the motor runs its whole stroke, then closes. Normal heating stays off until " +
                "someone restores Auto. A restart can clear the override.") },
            dismissButton = { TextButton(onClick = { confirmation = false }) { Text("Cancel") } },
            confirmButton = {
                TextButton(enabled = live && status.canClose, onClick = {
                    confirmation = false
                    pending = true
                    outcome = null
                    scope.launch {
                        try {
                            outcome = model.valveRecoveryAction(initial.roomId, "force_close")
                            model.valveRecovery(initial.roomId).radiatorHealth?.let { status = it }
                        } catch (_: IOException) {
                            outcome = "connection_error"
                        } catch (_: JSONException) {
                            outcome = "connection_error"
                        } finally {
                            pending = false
                        }
                    }
                }) { Text("Close valve") }
            },
        )
    }
}
