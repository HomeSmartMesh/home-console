package io.github.homesmartmesh.homeconsole

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale
import org.json.JSONObject

/** A sharp temperature drop at a window that no contact reported open. */
internal data class WindowDrop(
    val id: String, val room: String, val contactSilent: Boolean, val startedAt: Long, val detectedAt: Long,
    val endedAt: Long?, val fromC: Double, val lowestC: Double, val outdoorC: Double?,
)

internal data class WindowSensor(val room: String, val lastAt: Long?, val fresh: Boolean)

internal data class HomeWarnings(
    val available: Boolean, val days: Int, val sensors: List<WindowSensor>, val drops: List<WindowDrop>,
) {
    companion object {
        fun parse(json: JSONObject): HomeWarnings {
            fun list(key: String) = json.getJSONArray(key).let { array -> List(array.length()) { array.getJSONObject(it) } }
            fun JSONObject.time(key: String) = (opt(key) as? Number)?.toLong()
            return HomeWarnings(
                json.getBoolean("available"), json.getInt("days"),
                list("sensors").map { WindowSensor(it.getString("roomName"), it.time("lastAt"), it.getBoolean("fresh")) },
                // Other kinds of warning can be added later without breaking this version.
                list("events").filter { it.getString("kind") == "window_drop" }.map {
                    WindowDrop(it.getString("id"), it.getString("roomName"), it.getString("contacts") == "silent",
                        it.getLong("startedAt"), it.getLong("detectedAt"), it.time("endedAt"),
                        it.getDouble("fromC"), it.getDouble("lowestC"), (it.opt("outdoorC") as? Number)?.toDouble())
                },
            )
        }
    }
}

private fun degrees(value: Double) = String.format(Locale.getDefault(), "%.1f °C", value)

internal fun dropSummary(drop: WindowDrop): String =
    "The window sensor fell from ${degrees(drop.fromC)} to ${degrees(drop.lowestC)}" +
        (drop.outdoorC?.let { ", with ${degrees(it)} outside" } ?: "") + ". " +
        if (drop.contactSilent) "The window contact had no recent report." else "The window contact reported closed."

@Composable
internal fun WarningsList(warnings: HomeWarnings?, unavailable: Boolean, now: Long) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    if (warnings == null || !warnings.available) {
        Text(if (warnings == null && !unavailable) "Loading warnings…" else "Warnings are unavailable from Silent.")
        return
    }
    if (unavailable) Text("Could not refresh. Showing the last known warnings.")
    if (warnings.drops.isEmpty()) Text("No warnings in the last ${warnings.days} days.")
    warnings.drops.forEach { drop ->
        HomeCard {
            Column(Modifier.fillMaxWidth().padding(CardPadding), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${drop.room} window may be open", Modifier.weight(1f), color = HomeColors.Warning,
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(age(drop.detectedAt, now), style = MaterialTheme.typography.labelLarge, color = muted)
                }
                Text(dropSummary(drop), style = MaterialTheme.typography.bodyMedium)
                Text(drop.endedAt?.let { "Ended after ${openDuration((it - drop.startedAt).coerceAtLeast(0))}" }
                    ?: "Still cooling. Check the window.", style = MaterialTheme.typography.bodySmall, color = muted)
            }
        }
    }
    val small = MaterialTheme.typography.bodySmall
    warnings.sensors.filter { !it.fresh }.forEach {
        Text("${it.room} is not watched: last window temperature ${age(it.lastAt, now).lowercase()}.",
            color = HomeColors.Warning, style = small)
    }
    val watched = warnings.sensors.filter { it.fresh }.joinToString(" and ") { it.room }
    if (watched.isNotEmpty()) Text("Watching the window temperature in $watched. Heating is not changed by a warning.",
        style = small, color = muted)
}
