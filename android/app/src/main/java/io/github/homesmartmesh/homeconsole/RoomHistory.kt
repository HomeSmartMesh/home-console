package io.github.homesmartmesh.homeconsole

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import org.json.JSONException
import org.json.JSONObject

internal data class HistoryPoint(val time: Long, val value: Double)
internal data class DemandSpan(val start: Long, val end: Long, val value: Double?)
internal data class ContactSpan(val start: Long, val end: Long, val state: String?)
internal data class ContactEvent(val start: Long, val end: Long, val openedAt: Long?, val closedAt: Long?)
internal data class ContactHistory(val name: String, val spans: List<ContactSpan>, val events: List<ContactEvent>)
internal data class RoomHistory(
    val available: Boolean, val start: Long, val end: Long,
    val humidity: List<HistoryPoint>, val temperature: List<HistoryPoint>,
    val demandConfigured: Boolean, val heatingDemand: List<DemandSpan>,
    val contacts: List<ContactHistory>, val openingCount: Int, val openSeconds: Long,
) {
    companion object {
        fun parse(json: JSONObject): RoomHistory {
            fun points(key: String) = json.optJSONArray(key)?.let { data ->
                List(data.length()) { index ->
                    val point = data.getJSONArray(index)
                    HistoryPoint(point.getLong(0), point.getDouble(1))
                }
            }.orEmpty()
            fun JSONObject.timeOrNull(key: String) = if (isNull(key)) null else getLong(key)
            val contacts = json.optJSONArray("contacts")?.let { data ->
                List(data.length()) { index ->
                    val contact = data.getJSONObject(index)
                    val spans = contact.getJSONArray("segments")
                    val events = contact.getJSONArray("events")
                    ContactHistory(contact.getString("name"), List(spans.length()) {
                        val span = spans.getJSONObject(it)
                        ContactSpan(span.getLong("start"), span.getLong("end"),
                            if (span.isNull("state")) null else span.getString("state"))
                    }, List(events.length()) {
                        val event = events.getJSONObject(it)
                        ContactEvent(event.getLong("start"), event.getLong("end"),
                            event.timeOrNull("openedAt"), event.timeOrNull("closedAt"))
                    })
                }
            }.orEmpty()
            val demand = json.optJSONArray("heatingDemand")?.let { data ->
                List(data.length()) { index ->
                    val span = data.getJSONObject(index)
                    DemandSpan(span.getLong("start"), span.getLong("end"),
                        span.optDouble("value").takeIf { it in 0.0..100.0 })
                }
            }.orEmpty()
            return RoomHistory(json.optBoolean("available"), json.getLong("start"), json.getLong("end"),
                points("humidity"), points("temperature"), json.optBoolean("demandConfigured"), demand, contacts,
                json.optInt("openingCount"), json.optLong("openSeconds"))
        }
    }

    fun position(time: Long) = ((time - start).toFloat() / (end - start).coerceAtLeast(1)).coerceIn(0f, 1f)
}

private val timelinePaper = HomeColors.Inset
private val timelineGrid = HomeColors.Divider
private val historyBlue = HomeColors.Humidity
private val historyRed = HomeColors.Temperature
private val openingBlue = Color(0xFF4F9ECD)
private val knownClosed = Color(0xFFDCE1E7)
private val unknownInk = Color(0xFFAEB6C0)
private val gutterInk = HomeColors.Muted
private val guideInk = Color(0xFFC3CBD5)
private const val ClimateGapSeconds = 3600L

@Composable
internal fun RoomHistoryPanel(room: String, model: DashboardModel) {
    var history by remember(room) { mutableStateOf<RoomHistory?>(null) }
    var attempted by remember(room) { mutableStateOf(false) }
    var reportOpen by rememberSaveable(room) { mutableStateOf(false) }
    LaunchedEffect(room, model.current) {
        if (!model.current) return@LaunchedEffect
        while (true) {
            history = try {
                model.roomHistory(room)
            } catch (_: IOException) {
                null
            } catch (_: JSONException) {
                null
            }
            attempted = true
            delay(60_000)
        }
    }
    Column(
        Modifier.fillMaxWidth().background(timelinePaper, InsetShape).padding(CardPadding),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Room history", style = MaterialTheme.typography.titleSmall)
        val current = history
        when {
            !model.current -> Text("History unavailable while Silent is offline", style = MaterialTheme.typography.bodySmall)
            current?.available != true -> Text(
                if (attempted) "Room history unavailable" else "Loading room history…",
                style = MaterialTheme.typography.bodySmall,
            )
            else -> {
                TimeAxis()
                ClimateTimeline("Humidity", "%", current.humidity, current, historyBlue)
                ClimateTimeline("Temperature", "°C", current.temperature, current, historyRed)
                if (current.demandConfigured) HeatingDemandTrack(current)
                if (current.contacts.isNotEmpty()) {
                    Text("Opening", style = MaterialTheme.typography.titleSmall)
                    for (contact in current.contacts) {
                        Heading(contact.name, "")
                        ContactTrack(current, contact.spans, contact.name)
                    }
                    val count = current.openingCount
                    val coverage = current.contacts.any { contact -> contact.spans.any { it.state != null } }
                    val summary = if (!coverage) "Opening history unavailable" else
                        "$count ${if (count == 1) "opening" else "openings"} · ${duration(current.openSeconds)} recorded open"
                    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp)
                        .clickable(role = Role.Button, onClickLabel = if (reportOpen) "Hide openings" else "Show openings") {
                            reportOpen = !reportOpen
                        }, verticalAlignment = Alignment.CenterVertically) {
                        Text(summary, Modifier.weight(1f), color = HomeColors.Accent,
                            style = MaterialTheme.typography.labelLarge)
                        ExpandChevron(reportOpen)
                    }
                    if (reportOpen) ContactReports(current)
                }
            }
        }
    }
}

/** Every lane shares this plot-plus-gutter split so plot edges stay identical. */
@Composable
internal fun Lane(plotHeight: Dp?, plot: @Composable (Modifier) -> Unit, gutter: @Composable () -> Unit = {}) {
    val gutterWidth = 42.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    fun Modifier.laneHeight() = if (plotHeight == null) this else height(plotHeight)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        plot(Modifier.weight(1f).laneHeight())
        Box(Modifier.width(gutterWidth).laneHeight().clearAndSetSemantics { }) { gutter() }
    }
}

@Composable
internal fun GutterLabel(text: String, centerY: Dp, color: Color = gutterInk, bold: Boolean = false) {
    val height = 16.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    // A label may be taller than a 13 dp track lane: measure it unbounded and centre it on centerY.
    Box(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).offset(y = centerY - height / 2).height(height),
        contentAlignment = Alignment.CenterStart) {
        Text(text, color = color, maxLines = 1, fontWeight = if (bold) FontWeight.Bold else null,
            style = if (bold) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun TimeAxis() {
    Lane(null, { modifier -> TimeTicks(modifier) })
}

@Composable
private fun TimeTicks(modifier: Modifier) {
    Layout(content = {
        for (tick in listOf("24h ago", "−18h", "−12h", "−6h", "Now")) {
            Text(tick, style = MaterialTheme.typography.labelSmall)
        }
    }, modifier = modifier) { labels, bounds ->
        val width = bounds.maxWidth
        val items = labels.map { it.measure(bounds.copy(minWidth = 0, minHeight = 0)) }
        layout(width, items.maxOf { it.height }) {
            items.forEachIndexed { index, item ->
                val x = index * width / (items.size - 1) - item.width / 2
                item.placeRelative(x.coerceIn(0, width - item.width), 0)
            }
        }
    }
}

@Composable
internal fun Heading(label: String, summary: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
        if (summary.isNotEmpty()) Text(summary, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun ClimateTimeline(label: String, unit: String, points: List<HistoryPoint>, history: RoomHistory, color: Color) {
    val low = points.minOfOrNull { it.value }
    val high = points.maxOfOrNull { it.value }
    val latest = points.lastOrNull()?.value
    fun number(value: Double) = String.format(Locale.getDefault(), "%.1f", value)
    val description = if (low == null || high == null || latest == null) "$label history, no readings" else
        "$label history, ${number(low)} to ${number(high)} $unit, latest ${number(latest)} $unit"
    Heading(label, if (low == null) "No readings" else unit)
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val plotHeight = 58.dp * fontScale
    // Same vertical mapping as the plot: max at 10 %, min at 90 % of the height.
    fun y(value: Double): Dp {
        val fraction = if (low == null || high == null || high == low) 0.5 else (value - low) / (high - low)
        return plotHeight * (0.9f - 0.8f * fraction.toFloat())
    }
    Lane(plotHeight, { modifier ->
        Canvas(modifier.semantics { contentDescription = description }) {
            for (index in 0..4) {
                val x = size.width * index / 4
                drawLine(timelineGrid, Offset(x, 0f), Offset(x, size.height))
            }
            if (low == null || high == null) {
                hatch(0f, size.width)
                return@Canvas
            }
            val times = listOf(history.start) + points.map { it.time } + history.end
            for ((left, right) in times.zipWithNext()) {
                if (right - left > ClimateGapSeconds) {
                    hatch(size.width * history.position(left), size.width * history.position(right))
                }
            }
            if (high != low) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
                for (guide in listOf(high, low)) {
                    val guideY = y(guide).toPx()
                    drawLine(guideInk, Offset(0f, guideY), Offset(size.width, guideY), 1.dp.toPx(), pathEffect = dash)
                }
            }
            fun chartPoint(point: HistoryPoint) = Offset(size.width * history.position(point.time), y(point.value).toPx())
            for ((previous, next) in points.zipWithNext()) {
                if (next.time - previous.time <= ClimateGapSeconds) {
                    drawLine(color, chartPoint(previous), chartPoint(next), 2.dp.toPx())
                }
            }
            points.forEach { drawCircle(color, 1.5.dp.toPx(), chartPoint(it)) }
        }
    }) {
        if (low != null && high != null && latest != null) {
            val gap = 13.dp * fontScale
            if (high == low) {
                GutterLabel(number(latest), y(latest), color, bold = true)
            } else {
                val (maxY, nowY, minY) = spreadLabels(
                    listOf(y(high).value, y(latest).value, y(low).value), gap.value, gap.value / 2, (plotHeight - gap / 2).value)
                GutterLabel(number(high), maxY.dp)
                GutterLabel(number(low), minY.dp)
                GutterLabel(number(latest), nowY.dp, color, bold = true)
            }
        }
    }
}

/**
 * Moves label centres apart by at least [gap] while keeping them within [top]..[bottom] where space allows.
 * Labels keep their vertical order; the result follows the input order.
 */
internal fun spreadLabels(centers: List<Float>, gap: Float, top: Float, bottom: Float): List<Float> {
    val order = centers.indices.sortedBy { centers[it] }
    val placed = order.map { centers[it].coerceIn(top, bottom) }.toMutableList()
    for (index in 1 until placed.size) placed[index] = maxOf(placed[index], placed[index - 1] + gap)
    if (placed.isNotEmpty()) placed[placed.lastIndex] = minOf(placed.last(), bottom)
    for (index in placed.lastIndex - 1 downTo 0) placed[index] = minOf(placed[index], placed[index + 1] - gap)
    if (placed.isNotEmpty()) placed[0] = maxOf(placed[0], top)
    val result = MutableList(centers.size) { 0f }
    order.forEachIndexed { rank, original -> result[original] = placed[rank] }
    return result
}

@Composable
private fun HeatingDemandTrack(history: RoomHistory) {
    val spans = history.heatingDemand.ifEmpty { listOf(DemandSpan(history.start, history.end, null)) }
    val values = spans.mapNotNull { it.value }
    val low = values.minOrNull()?.roundToInt()
    val high = values.maxOrNull()?.roundToInt()
    val summary = when {
        low == null || high == null -> "History unavailable"
        low == high -> ""
        else -> "$low–$high%"
    }
    val latest = spans.lastOrNull()?.value?.roundToInt()
    Heading("Heating demand", summary)
    val trackHeight = 13.dp
    Lane(trackHeight, { modifier ->
        Canvas(modifier.semantics {
            contentDescription = "Heating demand history, ${summary.ifEmpty { "$low%" }}" +
                (latest?.let { ", latest $it%" } ?: "")
        }) {
            for (span in spans) {
                val left = size.width * history.position(span.start)
                val right = size.width * history.position(span.end)
                if (right <= left) continue
                val color = span.value?.let(::heatingDemandColor) ?: timelineGrid
                drawRect(color, Offset(left, 0f), Size(right - left, size.height))
                if (span.value == null) hatch(left, right)
            }
            // Keep subpixel demand peaks visible on the 24-hour scale.
            for (span in spans) {
                val demand = span.value ?: continue
                val left = size.width * history.position(span.start)
                val width = size.width * history.position(span.end) - left
                if (demand > 0 && width > 0 && width < 1f) {
                    drawRect(heatingDemandColor(demand),
                        Offset(left, 0f), Size(minOf(1f, size.width - left), size.height))
                }
            }
        }
    }) {
        if (latest != null) GutterLabel("$latest%", trackHeight / 2, historyRed, bold = true)
    }
}

private fun heatingDemandColor(percent: Double): Color {
    if (percent == 0.0) return knownClosed
    val ramp = ((percent - 1.0) / 99.0).coerceIn(0.0, 1.0).toFloat()
    return lerp(knownClosed, historyRed, 0.4f + 0.6f * ramp)
}

@Composable
private fun ContactTrack(history: RoomHistory, spans: List<ContactSpan>, name: String) {
    val state = spans.lastOrNull()?.state
    val trackHeight = 13.dp
    Lane(trackHeight, { modifier ->
        Canvas(modifier.semantics { contentDescription = "$name timeline" + (state?.let { ", now $it" } ?: "") }) {
            for (span in spans) {
                val x = size.width * history.position(span.start)
                val end = size.width * history.position(span.end)
                val right = minOf(size.width, maxOf(x + if (span.state == "open") 1f else 0f, end))
                if (right <= x) continue
                val color = when (span.state) {
                    "open" -> openingBlue
                    "closed" -> knownClosed
                    else -> timelineGrid
                }
                drawRect(color, Offset(x, 0f), Size(right - x, size.height))
                if (span.state == null) hatch(x, right)
            }
        }
    }) {
        when (state) {
            "open" -> GutterLabel("open", trackHeight / 2, historyBlue, bold = true)
            "closed" -> GutterLabel("closed", trackHeight / 2)
        }
    }
}

private fun DrawScope.hatch(left: Float, right: Float) = clipRect(left = left, right = right) {
    val step = 5.dp.toPx()
    var x = left - size.height
    while (x < right) {
        drawLine(unknownInk.copy(alpha = 0.6f), Offset(x, size.height), Offset(x + size.height, 0f))
        x += step
    }
}

@Composable
private fun ContactReports(history: RoomHistory) {
    val formatter = remember { DateTimeFormatter.ofPattern("EEE HH:mm:ss").withZone(ZoneId.systemDefault()) }
    fun time(epoch: Long) = formatter.format(Instant.ofEpochSecond(epoch))
    for (contact in history.contacts) {
        Text(contact.name, style = MaterialTheme.typography.labelLarge)
        if (contact.events.isEmpty() && contact.spans.any { it.state != null }) {
            Text("No recorded openings", style = MaterialTheme.typography.bodySmall)
        }
        for (event in contact.events.asReversed()) {
            val opening = event.openedAt?.let { "Opened ${time(it)}" } ?: "Open when observed ${time(event.start)}"
            val closing = event.closedAt?.let { "closed ${time(it)}" }
                ?: if (event.end == history.end) "open at end of record" else "coverage ended ${time(event.end)}"
            Text("$opening · $closing · ${duration(event.end - event.start)}", style = MaterialTheme.typography.bodySmall)
        }
        for (span in contact.spans.filter { it.state == null }) {
            Text("${time(span.start)}–${time(span.end)} · Unknown", style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun duration(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = (seconds / 60) % 60
    return when {
        hours > 0 -> "${hours}h ${minutes}m"
        minutes > 0 -> "${minutes}m"
        else -> "${seconds}s"
    }
}
