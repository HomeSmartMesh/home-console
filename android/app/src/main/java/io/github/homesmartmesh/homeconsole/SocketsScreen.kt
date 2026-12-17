package io.github.homesmartmesh.homeconsole

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

private val MeterPanel = Color(0xFFFCFCF7)
private val RoomHeader = Color(0xFFDCE8DE)
private val RoomOutline = Color(0xFF9AAF9E)
private val Divider = Color(0xFFDCE4DB)
private val MeterLabel = Color(0xFF485B55)
private val TrendColor = Color(0xFF386C78)
private val VerifiedGreen = Color(0xFF13B563)
private val NeutralDot = Color(0xFF767D72)
private val RelayOn = Color(0xFFFFD833)
private const val ReportAgeSeconds = 60L
private const val FreshPowerSeconds = 300L
private val RoomOrder = listOf("bathroom", "kitchen", "office", "livingroom")

@Composable
internal fun SocketsScreen(model: DashboardModel, wide: Boolean) {
    val snapshot = model.snapshot
    val history = model.socketHistory
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    LaunchedEffect(model.socketFeedback) {
        model.takeSocketFeedback()?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
    val meters = snapshot?.socketMeters ?: snapshot?.outlets.orEmpty()
        .filter { it.id in setOf("pc", "sonos-front", "sonos-rear") }
        .map { SocketMeter(it.id, it.name, if (it.id == "pc") "Office" else "Living room",
            it.power, it.on, Reading(null), true) }
    if (meters.isEmpty()) {
        Text("Waiting for socket readings", color = MeterLabel)
        return
    }

    val rooms = meters.groupBy { it.room.lowercase(Locale.ROOT).filter(Char::isLetterOrDigit) }
        .entries.sortedBy { RoomOrder.indexOf(it.key).takeIf { index -> index >= 0 } ?: RoomOrder.size }
    val columns = if (wide) 2 else 1
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rooms.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (id, devices) ->
                    SocketRoomLane(id, devices, history, model, expandedId, Modifier.weight(1f)) { meterId ->
                        expandedId = if (expandedId == meterId) null else meterId
                    }
                }
                if (wide && row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SocketRoomLane(
    id: String,
    devices: List<SocketMeter>,
    history: SocketHistory?,
    model: DashboardModel,
    expandedId: String?,
    modifier: Modifier,
    toggleMeter: (String) -> Unit,
) {
    Card(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, RoomOutline),
        colors = CardDefaults.cardColors(containerColor = MeterPanel),
    ) {
        Row(
            Modifier.fillMaxWidth().background(RoomHeader).padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoomPictogram(id, 32.dp)
            Text(devices.first().room, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        }
        devices.forEach { meter ->
            key(meter.id) {
                HorizontalDivider(color = Divider)
                SocketMeterRow(meter, history, model, expandedId == meter.id) { toggleMeter(meter.id) }
            }
        }
    }
}

@Composable
private fun SocketMeterRow(
    meter: SocketMeter, history: SocketHistory?, model: DashboardModel, expanded: Boolean, toggleExpanded: () -> Unit,
) {
    val reading = meter.power
    val stamp = reading.observedAt
    val seconds = stamp?.let { model.now - it }
    val watts = reading.value
    val fresh = model.current && reading.fresh && watts != null && seconds != null && seconds in 0..FreshPowerSeconds
    val energy = history?.meters?.get(meter.id)
    val trend = energy?.trend.orEmpty()
    val hasTrend = trend.any { it != null }
    val supportsPeriods = history?.supportsPeriods == true
    val showExpanded = expanded && meter.configured
    var period by rememberSaveable { mutableStateOf(SocketPeriod.Day) }
    LaunchedEffect(showExpanded, supportsPeriods, model.current) {
        if (showExpanded && supportsPeriods) model.loadSocketPeriod(meter.id, SocketPeriod.Year)
    }
    LaunchedEffect(showExpanded, supportsPeriods, period, model.current) {
        if (showExpanded && supportsPeriods && period == SocketPeriod.Month) model.loadSocketPeriod(meter.id, period)
    }
    val supportsPowerDetail = history?.supportsPowerDetail == true
    LaunchedEffect(showExpanded, supportsPowerDetail, period, model.current) {
        if (showExpanded && supportsPowerDetail && period == SocketPeriod.Day) while (true) {
            model.loadSocketPower(meter.id)
            delay(60_000)
        }
    }
    val end = history?.end
    val live = watts?.takeIf { fresh && end != null && stamp > end }
    val powerDetail = if (supportsPowerDetail) model.socketPower[meter.id] else null
    val detailLive = watts?.takeIf { fresh && powerDetail != null && stamp > powerDetail.end }

    val action = if (meter.configured) Modifier.clickable(
        role = Role.Button,
        onClickLabel = if (showExpanded) "Hide ${meter.name} power chart" else "Show ${meter.name} power chart",
        onClick = toggleExpanded,
    ).semantics { stateDescription = if (showExpanded) "Expanded" else "Collapsed" } else Modifier
    Column(Modifier.fillMaxWidth().revealOnExpand(showExpanded), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Column(Modifier.fillMaxWidth().then(action)
            .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = if (showExpanded) 0.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically) {
                SocketPictogram(meter.id)
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(meter.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (meter.configured) ReadingDot(fresh, watts, stamp, seconds, model.now)
                }
                SocketSwitch(meter, model)
            }
            when {
                !meter.configured -> Text("No power feed found", color = MeterLabel, style = MaterialTheme.typography.bodySmall)
                showExpanded -> SocketChartHeader(supportsPeriods, period, watts) { period = it }
                else -> {
                    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).height(23.dp), contentAlignment = Alignment.CenterStart) {
                            if (hasTrend) CompactTrend(trend, live, Modifier.fillMaxWidth().height(23.dp))
                            else if (supportsPeriods) ControlPictogram("M4 4V19H21 M7 15L11 10L15 13L20 6",
                                MeterLabel, Modifier.size(19.dp))
                        }
                        Box(Modifier.widthIn(min = 85.dp * fontScale), contentAlignment = Alignment.CenterEnd) {
                            LivePower(watts)
                        }
                        SocketEnergy(energy, Modifier.widthIn(min = 100.dp * fontScale))
                    }
                }
            }
        }
        if (showExpanded) {
            Column(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ExpandedSocketChart(energy, watts, live, supportsPeriods, period, history?.available,
                    model.socketPeriods[meter.id to SocketPeriod.Month], model.socketPeriods[meter.id to SocketPeriod.Year],
                    supportsPowerDetail, powerDetail, detailLive)
            }
        }
    }
}

@Composable
private fun ReadingDot(fresh: Boolean, watts: Double?, stamp: Long?, seconds: Long?, now: Long) {
    val shortAge = if (watts != null && seconds != null && seconds > ReportAgeSeconds) {
        age(stamp, now).removeSuffix(" ago")
    } else null
    val label = when {
        watts == null -> "No power reading"
        fresh -> "Current power reading"
        else -> "Last known power reading"
    }
    Box(Modifier.size(7.dp).background(if (fresh) VerifiedGreen else NeutralDot, CircleShape)
        .semantics { contentDescription = label })
    if (shortAge != null) Text(shortAge, color = MeterLabel, style = MaterialTheme.typography.labelSmall,
        maxLines = 1, modifier = Modifier.semantics { contentDescription = age(stamp, now) })
}

@Composable
private fun LivePower(watts: Double?, modifier: Modifier = Modifier) {
    Text(watts?.let { "${meterNumber(it, 1)} W" } ?: "—", modifier,
        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
}

@Composable
private fun SocketSwitch(meter: SocketMeter, model: DashboardModel) {
    val status = meter.relayStatus.value
    val on = when {
        status == "on" -> true
        status == "off" || status == "overpower" -> false
        else -> meter.on.value
    }
    val pending = model.socketPending == meter.id
    val enabled = model.current && meter.controllable && meter.writable &&
        status != "overpower" && on != null && model.socketPending == null
    val state = when {
        pending -> "Waiting for relay confirmation"
        status == "overpower" -> "Overpower"
        on == true -> "On"
        on == false -> "Off"
        else -> "Unknown"
    }
    Switch(
        checked = on == true,
        onCheckedChange = { model.changeSocket(meter.id, it) },
        enabled = enabled,
        modifier = Modifier.semantics {
            contentDescription = if (meter.controllable) "${meter.name} relay" else "${meter.name} relay, read-only"
            stateDescription = state
        },
        colors = SwitchDefaults.colors(checkedTrackColor = RelayOn, checkedThumbColor = Color(0xFF3D3616),
            disabledCheckedTrackColor = Color(0xFFA8B5AA), disabledCheckedThumbColor = MeterLabel,
            disabledUncheckedTrackColor = Divider, disabledUncheckedThumbColor = NeutralDot),
        thumbContent = when {
            status == "overpower" -> { { Text("!", style = MaterialTheme.typography.labelSmall) } }
            on == null -> { { Text("?", style = MaterialTheme.typography.labelSmall) } }
            else -> null
        },
    )
}

@Composable
private fun SocketChartHeader(supportsPeriods: Boolean, period: SocketPeriod, watts: Double?, select: (SocketPeriod) -> Unit) {
    if (supportsPeriods) {
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Live power", color = MeterLabel, style = MaterialTheme.typography.labelSmall)
            LivePower(watts)
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SocketPeriod.entries.forEachIndexed { index, choice ->
                SegmentedButton(selected = choice == period, onClick = { select(choice) },
                    shape = SegmentedButtonDefaults.itemShape(index, SocketPeriod.entries.size),
                    label = { Text(choice.label) })
            }
        }
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(period.description, color = MeterLabel, style = MaterialTheme.typography.labelSmall)
        ControlPictogram("M5 15L12 8L19 15", MeterLabel, Modifier.size(18.dp))
    }
}

@Composable
private fun ExpandedSocketChart(
    energy: MeterHistory?, watts: Double?, live: Double?, supportsPeriods: Boolean,
    period: SocketPeriod, available: Boolean?, monthly: SocketEnergyHistory?, yearly: SocketEnergyHistory?,
    supportsPowerDetail: Boolean, powerDetail: SocketPowerDetail?, detailLive: Double?,
) {
    val buckets = energy?.trend.orEmpty()
    val peak = buckets.filterNotNull().maxOrNull()
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val selected = when (period) {
        SocketPeriod.Day -> null
        SocketPeriod.Month -> monthly
        SocketPeriod.Year -> yearly
    }
    when {
        period == SocketPeriod.Day && supportsPowerDetail && powerDetail?.available == true && powerDetail.watts.isNotEmpty() ->
            PowerTrend(powerDetail.watts.max(), watts, detailLive, fontScale,
                "Line chart of stored power readings over the last 24 hours", Modifier.fillMaxWidth()) { y ->
                drawPowerSteps(powerDetail, y)
            }
        period == SocketPeriod.Day && !supportsPowerDetail && peak != null ->
            PowerTrend(peak, watts, live, fontScale, "Line chart of hourly maximum watts over 24 hours",
                Modifier.fillMaxWidth()) { y -> drawTrend(buckets, y) }
        period != SocketPeriod.Day && selected?.bars?.any { it.kWh != null } == true ->
            EnergyBars(selected.bars, period, fontScale)
        else -> {
            val ready = when {
                period != SocketPeriod.Day -> selected?.available
                supportsPowerDetail -> powerDetail?.available
                else -> available
            }
            Box(Modifier.fillMaxWidth().height(104.dp * fontScale), contentAlignment = Alignment.CenterStart) {
                Text(when (ready) {
                    null -> "Loading history…"
                    false -> "History unavailable"
                    true -> "No readings for this period"
                }, color = MeterLabel, style = MaterialTheme.typography.bodySmall)
                if (period == SocketPeriod.Day) LivePower(watts, Modifier.align(Alignment.CenterEnd))
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        EnergyFooter("24 h", energy?.day, Modifier.weight(1f))
        EnergyFooter("30 d", if (monthly?.available == true) monthly.total else energy?.month, Modifier.weight(1f))
        EnergyFooter("365 d", yearly?.total, Modifier.weight(1f), loading = supportsPeriods && yearly == null)
    }
}

@Composable
private fun EnergyFooter(period: String, total: EnergyTotal?, modifier: Modifier, loading: Boolean = false) {
    Column(modifier) {
        Text(period, color = MeterLabel, style = MaterialTheme.typography.labelSmall)
        EnergyValue(total, loading)
    }
}

@Composable
private fun SocketEnergy(history: MeterHistory?, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        EnergyRow("24 h", history?.day)
        EnergyRow("30 d", history?.month)
    }
}

@Composable
private fun EnergyRow(period: String, total: EnergyTotal?, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(period, color = MeterLabel, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        EnergyValue(total)
    }
}

@Composable
private fun EnergyValue(total: EnergyTotal?, loading: Boolean = false) {
    val value = total?.let { "${meterNumber(it.kWh, 2)} kWh" } ?: if (loading) "…" else "—"
    Text(if (total?.partial == true) "≈ $value" else value, style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.semantics {
            if (total?.partial == true) contentDescription = "$value from partial history"
            if (loading) contentDescription = "Loading energy history"
        })
}

@Composable
private fun PowerTrend(
    peak: Double, watts: Double?, live: Double?, fontScale: Float, summary: String, modifier: Modifier,
    plot: DrawScope.(y: (Double) -> Float) -> Unit,
) {
    val maximum = powerScale(peak, live)
    val plotHeight = 104.dp * fontScale
    val top = 21.dp * fontScale
    val bottom = plotHeight - top
    fun y(value: Double) = bottom - (bottom - top) * (value / maximum).toFloat()
    val liveY = live?.let(::y)
    val maximumY = y(peak)
    val labelGap = 13.dp * fontScale
    val peakLabelY = if (liveY != null && liveY >= maximumY - labelGap && liveY <= maximumY + labelGap) {
        (liveY - labelGap).coerceAtLeast(labelGap / 2)
    } else maximumY
    val baselineY = if (liveY != null && liveY > bottom - labelGap) liveY + labelGap else bottom
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        DetailedTrend(summary, live, bottom, maximumY, liveY, ::y, Modifier.weight(1f).height(plotHeight), plot)
        Box(Modifier.height(plotHeight).widthIn(min = 110.dp * fontScale)) {
            if (peak > 0.0) TrendLabel("Max ${meterNumber(peak, 1)} W", peakLabelY, fontScale)
            if (liveY != null) TrendLabel("Now", liveY, fontScale)
            TrendLabel("0 W", baselineY, fontScale)
            LivePower(watts, Modifier.align(Alignment.CenterStart).padding(start = 27.dp * fontScale))
        }
    }
}

@Composable
private fun TrendLabel(text: String, y: Dp, fontScale: Float) {
    val height = 16.dp * fontScale
    Box(Modifier.offset(y = y - height / 2).height(height), contentAlignment = Alignment.CenterStart) {
        Text(text, color = MeterLabel, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun DetailedTrend(
    summary: String, live: Double?, bottom: Dp, maximumY: Dp, liveY: Dp?,
    y: (Double) -> Dp, modifier: Modifier, plot: DrawScope.(y: (Double) -> Float) -> Unit,
) {
    val description = buildString {
        append(summary)
        if (live != null) append(", dashed guide at ${meterNumber(live, 1)} live watts")
    }
    Canvas(modifier.semantics { contentDescription = description }) {
        drawLine(Divider, Offset(0f, bottom.toPx()), Offset(size.width, bottom.toPx()), 1.dp.toPx())
        drawLine(Divider, Offset(0f, maximumY.toPx()), Offset(size.width, maximumY.toPx()), 1.dp.toPx())
        plot { y(it).toPx() }
        if (liveY != null) {
            drawLine(TrendColor.copy(alpha = 0.65f), Offset(0f, liveY.toPx()), Offset(size.width, liveY.toPx()),
                strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
        }
    }
}

@Composable
private fun CompactTrend(values: List<Double?>, live: Double?, modifier: Modifier) {
    val maximum = powerScale(values.filterNotNull().maxOrNull() ?: 0.0, live)
    Canvas(modifier) {
        val margin = 1.dp.toPx()
        drawTrend(values) { margin + (size.height - 2 * margin) * (1 - it / maximum).toFloat() }
    }
}

private fun powerScale(peak: Double, live: Double?) = maxOf(peak, live ?: 0.0).takeIf { it > 0.0 } ?: 1.0

/**
 * Draws every stored reading without averaging. A reading holds until the next one, as reports arrive on change or
 * on a timer; a gap longer than the longest report interval breaks the line instead of inventing a value.
 */
private fun DrawScope.drawPowerSteps(detail: SocketPowerDetail, y: (Double) -> Float) {
    val span = (detail.end - detail.start).toFloat()
    if (span <= 0f || detail.offsets.isEmpty()) return
    fun x(offset: Int) = size.width * offset / span
    val path = Path()
    detail.offsets.forEachIndexed { index, offset ->
        val point = y(detail.watts[index])
        if (index > 0 && offset - detail.offsets[index - 1] <= MaxHoldSeconds) {
            path.lineTo(x(offset), y(detail.watts[index - 1]))
            path.lineTo(x(offset), point)
        } else {
            if (index > 0) path.lineTo(x(detail.offsets[index - 1] + 30), y(detail.watts[index - 1]))
            path.moveTo(x(offset), point)
        }
    }
    val last = detail.offsets.last()
    path.lineTo(x(minOf(span.toInt(), last + MaxHoldSeconds)), y(detail.watts.last()))
    drawPath(path, TrendColor, style = Stroke(1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private const val MaxHoldSeconds = 3_900

private fun DrawScope.drawTrend(values: List<Double?>, y: (Double) -> Float) {
    val margin = 1.dp.toPx()
    val step = (size.width - 2 * margin).coerceAtLeast(0f) / (values.size - 1).coerceAtLeast(1)
    var previous: Offset? = null
    values.forEachIndexed { index, value ->
        val point = value?.let { Offset(margin + index * step, y(it)) }
        if (point != null) {
            val last = previous
            if (last == null) drawCircle(TrendColor, 1.dp.toPx(), point)
            else drawLine(TrendColor, last, point, 1.8.dp.toPx(), StrokeCap.Round)
        }
        previous = point
    }
}

@Composable
private fun EnergyBars(bars: List<SocketEnergyBar>, period: SocketPeriod, fontScale: Float) {
    val maximum = bars.mapNotNull { it.kWh }.maxOrNull()?.takeIf { it > 0.0 } ?: 1.0
    val dates = DateTimeFormatter.ofPattern(if (period == SocketPeriod.Year) "MMM yyyy" else "d MMM")
        .withZone(ZoneOffset.UTC)
    val partial = bars.count { it.partial && it.kWh != null }
    val missing = bars.count { it.kWh == null }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Canvas(Modifier.weight(1f).height(84.dp * fontScale).semantics {
                contentDescription = "${period.description} in kilowatt-hours, $partial partial and $missing missing periods"
            }) {
                val slot = size.width / bars.size
                val barWidth = slot * 0.68f
                val baseline = size.height - 2.dp.toPx()
                drawLine(Divider, Offset(0f, baseline), Offset(size.width, baseline))
                bars.forEachIndexed { index, bar ->
                    val energy = bar.kWh ?: return@forEachIndexed
                    val height = (baseline * (energy / maximum).toFloat()).coerceAtLeast(1.dp.toPx())
                    val left = index * slot + (slot - barWidth) / 2
                    val top = baseline - height
                    drawRect(TrendColor.copy(alpha = if (bar.partial) 0.45f else 0.9f),
                        Offset(left, top), Size(barWidth, height))
                    if (bar.partial) drawLine(TrendColor, Offset(left, top), Offset(left + barWidth, top),
                        strokeWidth = 2.dp.toPx())
                }
            }
            Column(Modifier.height(84.dp * fontScale), verticalArrangement = Arrangement.SpaceBetween) {
                Text("${meterNumber(maximum, 2)} kWh", style = MaterialTheme.typography.labelSmall, color = MeterLabel)
                Text("0 kWh", style = MaterialTheme.typography.labelSmall, color = MeterLabel)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(dates.format(Instant.ofEpochSecond(bars.first().start)), style = MaterialTheme.typography.labelSmall,
                color = MeterLabel)
            Text(dates.format(Instant.ofEpochSecond(bars.last().start)), style = MaterialTheme.typography.labelSmall,
                color = MeterLabel)
        }
        if (partial > 0) Text("Capped bars mark partial periods", style = MaterialTheme.typography.labelSmall,
            color = MeterLabel)
    }
}

@Composable
private fun SocketPictogram(id: String) {
    val path = when (id) {
        "washing-machine" -> "M5 3H19V21H5Z M5 7H19 M13 5H16 M12 10A4 4 0 1 1 12 18A4 4 0 1 1 12 10 M8 14Q10 12 12 14T16 14"
        "dryer" -> "M5 3H19V21H5Z M5 7H19 M13 5H16 M12 10A4 4 0 1 1 12 18A4 4 0 1 1 12 10 M10 15L13 12 M12 17L15 14"
        "dishwasher" -> "M4 3H20V21H4Z M4 7H20 M8 5H9 M7 17H17 M8 14L10 17 M11 13L13 17 M15 12L17 17"
        "microwave" -> "M3 5H21V18H3Z M6 8H15V15H6Z M18 9H18.1 M18 13H18.1 M5 18V20 M19 18V20"
        "tv" -> "M3 5H21V16H3Z M8 19H16 M10 16L8 19 M14 16L16 19"
        "sonos-front", "sonos-rear" -> "M7 3H17V21H7Z M12 7H12.1 M12 10A3.5 3.5 0 1 1 12 17A3.5 3.5 0 1 1 12 10"
        "wifi-mesh" -> "M3 9Q12 1 21 9 M6 12Q12 7 18 12 M9 15Q12 12 15 15 M12 18H12.1"
        "routers-servers" -> "M4 6H20V11H4Z M4 14H20V19H4Z M7 8.5H7.1 M7 16.5H7.1 M12 8.5H17 M12 16.5H17"
        "pc" -> "M3 4H21V16H3Z M3 13H21 M12 16V20 M8 20H16"
        "office-lifx" -> "M7 13L9 5H15L17 13Z M12 13V20 M8 20H16"
        "poster" -> "M4 4H20V20H4Z M7 16L11 12L14 15L17 11 M9 8H9.1"
        else -> "M9 4V8 M15 4V8 M7 8H17V12Q17 16 12 16Q7 16 7 12Z M12 16V21"
    }
    ControlPictogram(path, MeterLabel,
        Modifier.size(25.dp).background(RoomHeader, RoundedCornerShape(7.dp)).padding(4.dp))
}

private fun meterNumber(value: Double, digits: Int) =
    NumberFormat.getNumberInstance().apply { maximumFractionDigits = digits }.format(value)
