package io.github.homesmartmesh.homeconsole

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlinx.coroutines.delay
import org.json.JSONObject

/** A sharp temperature drop at a window that no contact reported open. */
internal data class WindowDrop(
    val id: String, val room: String, val contactSilent: Boolean, val startedAt: Long, val detectedAt: Long,
    val endedAt: Long?, val fromC: Double, val lowestC: Double, val outdoorC: Double?,
)

internal data class WindowSensor(val room: String, val lastAt: Long?, val fresh: Boolean)

/** A warning that Silent found once and notified once. [present] is false when it is gone. */
internal data class HomeNotice(
    val id: Long, val text: String, val urgent: Boolean, val present: Boolean, val since: Long, val lastSeenAt: Long,
    val read: Boolean,
)

/** [available] is about the windows only. [notices] is null from an older Home API. */
internal data class HomeWarnings(
    val available: Boolean, val days: Int, val sensors: List<WindowSensor>, val drops: List<WindowDrop>,
    val notices: List<HomeNotice>? = null,
) {
    /** The last known windows stay while Silent cannot read their history. */
    fun keepingWindows(old: HomeWarnings?): HomeWarnings =
        if (available || old == null) this else old.copy(notices = notices)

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
                if (json.has("warnings")) list("warnings").map {
                    HomeNotice(it.getLong("id"), it.getString("text"), it.getBoolean("urgent"), it.getBoolean("present"),
                        it.getLong("since"), it.getLong("lastSeenAt"), it.getBoolean("read"))
                } else null,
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
private fun Notices(notices: List<HomeNotice>, now: Long, markRead: suspend (List<Long>) -> Boolean) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // What was unread when it appeared keeps its dot until the list is left.
    val news = remember { mutableStateSetOf<Long>() }
    val unread = notices.filterNot { it.read }.map { it.id }
    LaunchedEffect(unread) {
        news += unread
        while (unread.isNotEmpty() && !markRead(unread)) delay(5_000)
    }
    if (notices.isEmpty()) Text("No warnings in the last 30 days.")
    notices.forEach { notice ->
        HomeCard {
            Column(Modifier.fillMaxWidth().padding(CardPadding), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Text(notice.text, Modifier.weight(1f, fill = false), fontWeight = FontWeight.SemiBold,
                            color = when {
                                !notice.present -> muted
                                notice.urgent -> MaterialTheme.colorScheme.error
                                else -> HomeColors.Warning
                            }, style = MaterialTheme.typography.titleSmall)
                        if (notice.id in news || !notice.read) NewsDot("New")
                    }
                    Text(age(notice.since, now), style = MaterialTheme.typography.labelLarge, color = muted)
                }
                if (!notice.present) Text("Gone. Last seen ${age(notice.lastSeenAt, now).lowercase()}.",
                    style = MaterialTheme.typography.bodySmall, color = muted)
            }
        }
    }
}

@Composable
internal fun WarningsList(
    warnings: HomeWarnings?, unavailable: Boolean, now: Long, markRead: suspend (List<Long>) -> Boolean,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    warnings?.notices?.let {
        Notices(it, now, markRead)
        // Silent lists no sensor while window detection is turned off.
        if (warnings.sensors.isEmpty() && warnings.available) return
        SectionTitle("Windows", Modifier.padding(start = 4.dp))
    }
    if (warnings == null || !warnings.available) {
        Text(when {
            warnings == null && !unavailable -> "Loading warnings…"
            warnings?.notices != null -> "Window warnings are unavailable from Silent."
            else -> "Warnings are unavailable from Silent."
        })
        return
    }
    if (unavailable) Text("Could not refresh. Showing the last known warnings.")
    if (warnings.drops.isEmpty()) Text("No window warnings in the last ${warnings.days} days.")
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
