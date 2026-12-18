package io.github.homesmartmesh.homeconsole

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Heat Cut answers an opening within seconds, and a sleepy valve confirms up to 30 s later. */
private const val SETTLING_SECONDS = 60L

internal enum class WindowAction { HeatAnyway, Pause }

/** What the strip under a room's lane says. Without [warning] it only reports a silent sensor. */
internal data class WindowNotice(
    val title: String, val detail: String, val action: WindowAction? = null, val warning: Boolean = true,
)

/**
 * Derived from the latest snapshot only. The valve's reported mode says whether the room is paused and the
 * contacts say why, so a lost sensor or a missed message still leaves the way to heat the room.
 */
internal fun windowNotice(room: HeatingRoom, contacts: List<WindowContact>, now: Long): WindowNotice? {
    val open = contacts.filter { it.closed.value == false }.sortedBy { it.openedAt ?: 0 }
    val openedAt = open.firstOrNull()?.openedAt
    val since = openedAt?.let { " for ${openDuration(now - it)}" }.orEmpty()
    val lost = if (open.any { it.silent }) ". No report for ${silence(open.first { it.silent }, now)}" else ""
    val valve = when (room.valveDemand.value?.let { it > 0 }) {
        true -> " · valve closing"
        false -> " · valve closed"
        null -> ""
    }
    val names = open.firstOrNull()?.let { first ->
        displayName(first.name) + if (open.size > 1) " and ${open.size - 1} more" else ""
    }
    return when {
        names != null && room.paused -> WindowNotice(names, "Open$since$valve$lost", WindowAction.HeatAnyway)
        names != null && open.last().openedAt.let { it != null && now - it < SETTLING_SECONDS } ->
            WindowNotice(names, "Open, pausing heating")
        names != null -> WindowNotice("Heating anyway", "$names open$since$lost", WindowAction.Pause)
        room.paused -> if (contacts.any { it.closed.observedAt.let { at -> at != null && now - at < SETTLING_SECONDS } }) {
            WindowNotice("Heating paused", "Window closed, resuming", WindowAction.HeatAnyway)
        } else {
            WindowNotice("Heating paused", "No window is reported open", WindowAction.HeatAnyway)
        }
        else -> contacts.firstOrNull { it.silent }?.let {
            WindowNotice(displayName(it.name), "No report for ${silence(it, now)}, window state unknown", warning = false)
        }
    }
}

private fun silence(contact: WindowContact, now: Long) =
    contact.closed.observedAt?.let { openDuration(now - it) } ?: "a long time"

internal fun openDuration(seconds: Long): String = when {
    seconds < 60 -> "less than a minute"
    seconds < 3_600 -> "${seconds / 60} min"
    seconds < 86_400 -> "${seconds / 3_600} h" + (seconds % 3_600 / 60).let { if (it > 0) " $it min" else "" }
    else -> "${seconds / 86_400} d"
}

/** Contact names without the first word when the room's contacts all share it, such as "Balcony". */
internal fun contactLabels(contacts: List<WindowContact>): List<String> {
    val words = contacts.map { it.name.trim().split(Regex("\\s+")) }
    val shared = words.all { it.size > 1 && it.first().equals(words.first().first(), ignoreCase = true) }
    return words.map { displayName((if (shared) it.drop(1) else it).joinToString(" ")) }
}

@Composable
internal fun WindowStrip(notice: WindowNotice, room: HeatingRoom, model: DashboardModel) {
    val color = if (notice.warning) HomeColors.Warning else HomeColors.Muted
    Row(
        Modifier.padding(start = CardPadding, end = CardPadding, bottom = 10.dp).fillMaxWidth()
            .background(if (notice.warning) HomeColors.WarningTint else HomeColors.Inset, InsetShape)
            .padding(start = 10.dp, end = 8.dp, top = if (notice.action == null) 8.dp else 2.dp,
                bottom = if (notice.action == null) 8.dp else 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            Text(notice.title, color = color, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Text(notice.detail, color = color, style = MaterialTheme.typography.bodySmall)
        }
        notice.action?.let { action ->
            val heat = action == WindowAction.HeatAnyway
            val pending = model.overridePending == room.id
            OutlinedButton(
                onClick = { model.setHeatingOverride(room, heat) },
                enabled = model.current && model.overridePending == null && model.heatingPending == null,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = HomeColors.Card, contentColor = color),
                border = BorderStroke(1.dp, color),
            ) {
                Text(when {
                    pending && heat -> "Resuming…"
                    pending -> "Pausing…"
                    heat -> "Heat anyway"
                    else -> "Pause"
                })
            }
        }
    }
}

/** One low tile per window, below the heating controls. The icon and colour carry the state. */
@Composable
internal fun WindowTiles(contacts: List<WindowContact>) {
    if (contacts.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(top = 2.dp).height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        contacts.zip(contactLabels(contacts)).forEach { (contact, label) ->
            val status = when {
                contact.closed.value == false -> ApertureStatus.Open
                contact.silent || contact.closed.value == null -> ApertureStatus.Unknown
                else -> ApertureStatus.Closed
            }
            val open = status == ApertureStatus.Open
            Row(
                Modifier.weight(1f).fillMaxHeight()
                    .background(if (open) HomeColors.WarningTint else HomeColors.Card, InsetShape)
                    .padding(horizontal = 7.dp, vertical = 4.dp).semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                AperturePictogram(displayName(contact.name), status, 18.dp, single = true)
                Text(label, Modifier.weight(1f), color = if (open) HomeColors.Warning else HomeColors.Ink,
                    style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
