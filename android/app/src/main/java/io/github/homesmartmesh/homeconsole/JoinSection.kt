package io.github.homesmartmesh.homeconsole

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.json.JSONObject

internal data class JoinedDevice(val id: String, val name: String, val phase: String, val expected: Boolean?)

/** One bounded join window run by Silent. The window closes by itself at [endsAt]. */
internal data class JoinSession(
    val status: String, val routerName: String, val expectedId: String?, val expectedName: String?,
    val endsAt: Long, val error: String?, val devices: List<JoinedDevice>,
) {
    val active: Boolean get() = status == "opening" || status == "open" || status == "closing"
}

/** [active] while the bridge can still report something, such as an interview after the window closed. */
internal data class JoinState(val open: Boolean?, val endsAt: Long?, val active: Boolean, val session: JoinSession?) {
    companion object {
        fun parse(json: JSONObject) = JoinState(
            json.opt("open") as? Boolean, (json.opt("endsAt") as? Number)?.toLong(),
            json.optBoolean("waiting"), json.optJSONObject("session")?.let { session ->
                val devices = session.getJSONArray("devices")
                JoinSession(session.getString("status"), session.getString("routerName"),
                    session.opt("expectedId") as? String, session.opt("expectedName") as? String,
                    session.getLong("endsAt"), session.opt("error") as? String,
                    List(devices.length()) { index ->
                        val item = devices.getJSONObject(index)
                        JoinedDevice(item.getString("id"), item.getString("name"), item.getString("phase"),
                            item.opt("expected") as? Boolean)
                    })
            },
        )
    }
}

internal data class JoinMessage(val text: String, val failed: Boolean = false)

/** The last confirmed step and what to do next. */
internal fun joinMessages(session: JoinSession, now: Long): List<JoinMessage> = buildList {
    val left = (session.endsAt - now).coerceAtLeast(0)
    val expected = session.expectedName?.let(::displayName)
    val arrived = session.devices.any { it.expected != false }
    when (session.status) {
        "opening" -> add(JoinMessage("Opening joining through ${displayName(session.routerName)}…"))
        "open" -> add(JoinMessage("Joining is open through ${displayName(session.routerName)} · " +
            "${left / 60}:${(left % 60).toString().padStart(2, '0')} left"))
        "closing" -> add(JoinMessage("Closing joining…"))
        "failed", "timed_out" -> add(JoinMessage("Joining did not work: ${session.error ?: "unknown reason"}.", true))
        else -> add(JoinMessage("Joining is closed."))
    }
    for (device in session.devices) {
        val name = displayName(device.name)
        if (device.expected == false) add(JoinMessage("Unexpected device joined: " +
            if (device.name == device.id) "$name." else "$name (${device.id}).", true))
        add(when (device.phase) {
            "joined" -> JoinMessage("$name joined. Waiting for its interview.")
            "interviewing" -> JoinMessage("$name joined. Interviewing; short-press its button every few seconds.")
            "interviewed" -> JoinMessage("$name joined and was interviewed.")
            "interview_failed" -> JoinMessage("$name joined, but its interview failed. Retry the interview.", true)
            else -> JoinMessage("$name left the network again.", true)
        })
    }
    if (!arrived && session.status in setOf("expired", "closed")) {
        add(JoinMessage("No join was seen from ${expected ?: "any device"}. Move it closer or try another router.", true))
    }
}

internal fun pairingHint(model: String?): String = when (model) {
    "MCCGQ11LM" -> "Then hold the sensor's reset button for about 5 seconds until its blue light blinks, " +
        "and short-press it every few seconds until the interview ends."
    else -> "Then put the device in pairing mode."
}

/** Routers that can open joining, with the coordinator first. */
internal fun joinRouters(devices: List<DeviceHealthEntry>): List<DeviceHealthEntry> =
    devices.filter { it.type == "Coordinator" || (it.type == "Router" && it.status != "disabled") }
        .sortedWith(compareBy({ it.type != "Coordinator" }, { it.name.lowercase() }))

/** Opens joining for [device], or for any device when it is null. */
@Composable
internal fun JoinSection(device: DeviceHealthEntry?, snapshot: DeviceHealthSnapshot, model: DashboardModel) {
    val join = snapshot.join ?: return
    val error = MaterialTheme.colorScheme.error
    val routers = joinRouters(snapshot.devices)
    var chosen by rememberSaveable(device?.id) { mutableStateOf<String?>(null) }
    var choosing by rememberSaveable(device?.id) { mutableStateOf(false) }
    // The last known parent is the best first try for a device that stays where it was.
    val router = routers.firstOrNull { it.id == chosen }
        ?: routers.firstOrNull { device?.parentName != null && it.name == device.parentName }
        ?: routers.firstOrNull()
    val session = join.session?.takeIf { it.expectedId == device?.id }
    val busy = join.open == true || join.session?.active == true
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        session?.let {
            joinMessages(it, model.now).forEachIndexed { index, message ->
                Text(message.text, color = if (message.failed) error else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (index == 0 && it.active) FontWeight.SemiBold else null)
            }
            if (it.status == "open" && it.devices.isEmpty()) Text(pairingHint(device?.model).removePrefix("Then ")
                .replaceFirstChar { c -> c.uppercase() })
        }
        if (model.joinError) Text("Silent could not change joining.", color = error)
        when {
            busy && session == null -> Text("Joining is already open for another device.")
            busy -> OutlinedButton(onClick = model::closeJoin, enabled = !model.joinBusy && session?.status != "closing") {
                Text("Close joining")
            }
            session?.status == "finished" && session.devices.any { it.expected == true && it.phase == "interviewed" } -> Unit
            router != null -> {
                Text("Opens joining for three minutes. ${pairingHint(device?.model)}")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box {
                        OutlinedButton(onClick = { choosing = true }, enabled = !model.joinBusy) {
                            Text("Via ${displayName(router.name)}", maxLines = 1)
                        }
                        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                            routers.forEach { item ->
                                DropdownMenuItem(
                                    text = { Text(displayName(item.name) + (item.room?.let { " · $it" } ?: "")) },
                                    onClick = { chosen = item.id; choosing = false },
                                )
                            }
                        }
                    }
                    Button(onClick = { model.startJoin(router.id, device?.id) }, enabled = !model.joinBusy) {
                        Text(if (session == null) "Open joining" else "Try again")
                    }
                }
            }
        }
    }
}
