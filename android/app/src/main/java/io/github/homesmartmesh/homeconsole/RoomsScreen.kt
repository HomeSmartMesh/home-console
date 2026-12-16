package io.github.homesmartmesh.homeconsole

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

private val Rooms = listOf(
    "balcony" to "Balcony",
    "livingroom" to "Living room",
    "bedroom" to "Bedroom",
    "office" to "Office",
    "kitchen" to "Kitchen",
    "bathroom" to "Bathroom",
    "hallway" to "Hallway",
)
private val ClimateMuted = Color(0xFF51585D)
private val ClimateBlue = Color(0xFF244C73)
private val RoomDivider = Color(0xFFD8DBD8)
private const val Drop = "M12 3C10 7 6 11 6 15a6 6 0 0 0 12 0c0-4-4-8-6-12Z"
private const val Cloud = "M6 17A4 4 0 1 1 7 9a5 5 0 0 1 9 2h2a3 3 0 0 1 0 6Z"
private const val Overcast = "M5 18a4 4 0 1 1 1-8 5 5 0 0 1 9 2h2a3 3 0 0 1 0 6Z M10 7a4 4 0 0 1 7-1h2a3 3 0 0 1 3 3"
private const val Sun = "M12 2V4 M12 20V22 M2 12H4 M20 12H22 M5 5L7 7 M17 17L19 19 M5 19L7 17 M17 7L19 5 M12 7a5 5 0 1 0 0 10 5 5 0 1 0 0-10Z"
private const val Moon = "M14 3a9 9 0 1 0 7 13A9 9 0 0 1 14 3Z"
private const val Rain = "$Cloud M8 20L7 22 M13 20L12 22 M18 20L17 22"
private const val Snow = "$Cloud M8 21H8.1 M13 21H13.1 M18 21H18.1"
private const val Sunset = "M2 15H22 M5 19H19 M7 15a5 5 0 0 1 10 0 M12 4V7 M4 8L6 10 M20 8L18 10"

private const val Sunrise = "M2 17H22 M5 21H19 M7 17a5 5 0 0 1 10 0 M12 9V2 M9 5L12 2L15 5 M4 10L6 12 M20 10L18 12"

@Composable
internal fun RoomsScreen(model: DashboardModel) {
    val snapshot = model.snapshot
    val heating = snapshot?.rooms.orEmpty().associateBy { it.id }
    val lighting = snapshot?.lightingRooms.orEmpty().associateBy { it.id }
    val apertures = snapshot?.roomApertures.orEmpty()
    val weather = snapshot?.outdoorWeather
    val outside = weather?.temperatureC?.takeIf { weather.isCurrent(model.now) }
    val zone = weather?.zone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
    val month = Instant.ofEpochSecond(model.now).atZone(zone).monthValue
    var expandedRoom by rememberSaveable { mutableStateOf<String?>(null) }
    WeatherStrip(weather, model.now)

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { HeatingAway(model) }
        AllLightsOff(model, Modifier.weight(1f))
    }

    Column(Modifier.fillMaxWidth()) {
        Rooms.forEach { (id, name) ->
            val climate = snapshot?.roomClimate?.get(id)
            val heat = heating[id]
            val expanded = expandedRoom == id
            Column(Modifier.fillMaxWidth().revealOnExpand(expanded)) {
                RoomLane(id, name, climate?.temperature ?: heat?.temperature, climate?.humidity ?: heat?.humidity,
                    lighting[id], model, outside, month, apertures.isNotEmpty(), apertures[id], expanded) {
                    expandedRoom = if (expanded) null else id
                }
                if (expanded) RoomHistoryPanel(id, model)
            }
            HorizontalDivider(color = RoomDivider)
        }
    }
}

@Composable
private fun RoomLane(
    id: String, name: String, temperature: Reading<Double>?, humidity: Reading<Double>?,
    lighting: LightRoom?, model: DashboardModel, outside: Double?, month: Int,
    showApertureColumn: Boolean, aperture: ApertureStatus?, expanded: Boolean, toggle: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp)
            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
            .clickable(role = Role.Button, onClickLabel = if (expanded) "Hide $name history" else "Show $name history",
                onClick = toggle).padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(if (showApertureColumn) 5.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoomPictogram(id, 30.dp, framed = false)
        Text(name + if (expanded) " −" else " +", Modifier.weight(if (showApertureColumn) 1.18f else 1.15f),
            style = MaterialTheme.typography.titleSmall)
        if (showApertureColumn) {
            Box(Modifier.width(21.dp), contentAlignment = Alignment.CenterEnd) {
                if (aperture != null) {
                    AperturePictogram(name, if (model.current) aperture else ApertureStatus.Unknown)
                }
            }
        }
        val currentTemperature = model.current && temperature?.fresh == true
        Row(Modifier.weight(if (showApertureColumn) 1.22f else 1.38f), horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically) {
            RoomThermometer(temperature?.value?.takeIf { currentTemperature }
                ?.let { roomTemperatureFill(id, it, outside, month) })
            ClimateReading(
                temperature?.value?.let { String.format("%.1f", it) },
                "Temperature", currentTemperature, temperature?.observedAt?.let { age(it, model.now) },
                unit = "\u00b0C", modifier = Modifier.weight(1f),
            )
        }
        Row(Modifier.weight(if (showApertureColumn) 0.78f else 0.76f), horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically) {
            val percent = humidity?.value?.roundToInt()
            HumidityDrop(percent, 21.dp)
            ClimateReading(
                percent?.let { "$it%" },
                "Humidity", model.current && humidity?.fresh == true,
                humidity?.observedAt?.let { age(it, model.now) },
            )
        }
        Box(Modifier.width(50.dp).heightIn(min = 48.dp), contentAlignment = Alignment.CenterEnd) {
            if (lighting?.controllable == true) {
                val on = lighting.on
                LightSwitch(
                    name, on == true, on != null && lighting.lights.any { it.writable } && model.lightingPending == null,
                    model, Modifier.drawWithContent { scale(0.8f) { this@drawWithContent.drawContent() } },
                ) {
                    model.changeLighting("room", id, "on", it, name)
                }
            }
        }
    }
}

@Composable
private fun AperturePictogram(room: String, status: ApertureStatus) {
    val path = when (status) {
        ApertureStatus.Open -> "M4 3H20V21H4Z M9 5L17 2V22L9 19Z M9 11H11"
        ApertureStatus.Closed -> "M4 3H20V21H4Z M12 3V21 M4 12H20"
        ApertureStatus.Unknown -> "M4 3H20V21H4Z M9 8a3 3 0 1 1 4 3Q12 12 12 14 M12 17H12.1"
    }
    val color = if (status == ApertureStatus.Open) Color(0xFF9A4F25) else ClimateMuted
    val description = when (status) {
        ApertureStatus.Open -> "At least one $room window or door is open"
        ApertureStatus.Closed -> "All monitored $room windows and doors are closed"
        ApertureStatus.Unknown -> "$room window and door status unknown"
    }
    ControlPictogram(path, color, Modifier.size(21.dp).semantics { contentDescription = description })
}

@Composable
private fun ClimateReading(
    value: String?, label: String, fresh: Boolean, ageLabel: String?, unit: String? = null,
    modifier: Modifier = Modifier,
) {
    val measured = listOfNotNull(value, unit).joinToString(" ")
    val description = when {
        value == null -> "$label unavailable"
        fresh -> "$label $measured"
        else -> "$label $measured, last known"
    }
    val text = buildAnnotatedString {
        append(value ?: "\u2014")
        if (unit != null && value != null) {
            withStyle(SpanStyle(fontSize = 12.sp)) { append(unit) }
        }
    }
    val alignment = if (unit == null) Alignment.End else Alignment.Start
    val textAlignment = if (unit == null) TextAlign.End else TextAlign.Start
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = alignment) {
        Text(text, style = if (unit == null) MaterialTheme.typography.bodyMedium
            else MaterialTheme.typography.headlineMedium, textAlign = textAlignment,
            color = if (fresh) MaterialTheme.colorScheme.onSurface else ClimateMuted,
            fontWeight = if (fresh && unit == null) FontWeight.SemiBold else FontWeight.Normal)
        if (value != null && !fresh) {
            Text(ageLabel ?: "Stale", style = MaterialTheme.typography.labelSmall, color = ClimateMuted,
                textAlign = textAlignment)
        }
    }
}

@Composable
private fun RoomThermometer(fraction: Float?) {
    val outline = remember {
        PathParser().parsePathString("M9 14V5a3 3 0 0 1 6 0v9a5 5 0 1 1-6 0Z").toPath()
    }
    val color = if (fraction == null) ClimateMuted else lerp(Color(0xFF245EAA), Color(0xFFB63D36), fraction)
    val temperatureContext = when {
        fraction == null -> "Relative temperature unavailable"
        fraction < 0.33f -> "Cool for this room"
        fraction > 0.66f -> "Warm for this room"
        else -> "Typical for this room"
    }
    Canvas(Modifier.size(width = 15.dp, height = 25.dp).semantics {
        contentDescription = temperatureContext
    }) {
        scale(size.width / 15f, size.height / 25f, pivot = Offset.Zero) {
            translate(left = -4.5f) {
                val height = 19f * (fraction ?: 0f)
                if (height > 0) {
                    clipPath(outline) {
                        drawRect(color, topLeft = Offset(0f, 23f - height), size = Size(24f, height))
                    }
                }
                drawPath(outline, color, style = Stroke(width = 1.65f))
            }
        }
    }
}

private fun OutdoorWeather.isCurrent(now: Long) = now - observedAt in -60..3600

@Composable
private fun WeatherStrip(weather: OutdoorWeather?, now: Long) {
    val zone = weather?.zone?.let { runCatching { ZoneId.of(it) }.getOrNull() }
    val today = zone?.let { Instant.ofEpochSecond(now).atZone(it).toLocalDate() }
    val sunset = if (zone != null) {
        weather?.sunsetAt?.takeIf { Instant.ofEpochSecond(it).atZone(zone).toLocalDate() == today }
    } else null
    val timely = weather != null && weather.isCurrent(now)
    val condition = when {
        !timely -> Cloud to "Weather unavailable"
        weather.weatherCode == 0 -> null to "Clear"
        weather.weatherCode in 1..2 -> Cloud to "Partly cloudy"
        weather.weatherCode in 71..77 || weather.weatherCode in 85..86 -> Snow to "Snow"
        weather.weatherCode >= 51 -> Rain to "Precipitation"
        weather.weatherCode in 45..48 -> Overcast to "Fog"
        else -> Overcast to "Overcast"
    }
    val twilight = weather?.twilight?.takeIf { times ->
        zone != null && Instant.ofEpochSecond(times.dawnAt).atZone(zone).toLocalDate() == today
    }
    val secondsToSunset = sunset?.minus(now)
    val afterSunset = secondsToSunset?.let { it <= 0 } == true
    val inDusk = timely && afterSunset && twilight?.let { now < it.duskEndsAt } == true
    val inDawn = timely && twilight?.let { now >= it.dawnAt && now < it.sunriseAt } == true
    val dawnSoon = timely && twilight?.let { it.dawnAt - now in 1L..3600L } == true
    val night = timely && !inDusk && !inDawn && !dawnSoon && if (twilight != null) {
        now < twilight.dawnAt || afterSunset
    } else {
        !weather.daylight || afterSunset
    }
    val moon = if (night) weather?.moonPhase?.takeIf { it.date == null || it.date == today?.toString() } else null
    val settingSoon = timely && !night && secondsToSunset?.let { it in 1L..3600L } == true
    fun minutesUntil(time: Long) = (time - now + 59) / 60
    val daylightIcon = when {
        !timely -> null
        night -> Moon
        inDawn || dawnSoon -> Sunrise
        inDusk || settingSoon -> Sunset
        else -> Sun
    }
    val daylightValue = when {
        !timely -> "\u2014"
        moon?.illuminatedPct == 100 -> "Full Moon"
        moon?.illuminatedPct == 0 -> "New Moon"
        moon != null -> "${moon.illuminatedPct} % Moon"
        night -> "Night"
        inDusk -> "${minutesUntil(requireNotNull(twilight).duskEndsAt)} min left"
        inDawn -> "${minutesUntil(requireNotNull(twilight).sunriseAt)} min"
        dawnSoon -> "${minutesUntil(requireNotNull(twilight).dawnAt)} min"
        settingSoon -> "${minutesUntil(requireNotNull(sunset))} min"
        else -> "Daylight"
    }
    val uri = LocalUriHandler.current
    val attribution = if (weather == null) Modifier else Modifier.clickable(
        onClickLabel = "Open-Meteo weather source",
        onClick = { uri.openUri("https://open-meteo.com/") },
    )
    Surface(modifier = attribution, shape = RoundedCornerShape(14.dp), color = Color(0xFFE9EDF0)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            val (weatherIcon, weatherLabel) = condition
            Box(Modifier.width(30.dp), contentAlignment = Alignment.Center) {
                if (weatherIcon == null) {
                    Text(weatherLabel, color = ClimateBlue, style = MaterialTheme.typography.labelSmall)
                } else {
                    ControlPictogram(weatherIcon, ClimateBlue, Modifier.size(27.dp).semantics {
                        contentDescription = weatherLabel
                    })
                }
            }
            Column(Modifier.weight(1f)) {
                Text("Outside", style = MaterialTheme.typography.labelMedium)
                Text(if (timely) "${weather.temperatureC.roundToInt()} \u00b0C" else "\u2014",
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (weather != null) {
                    Text("Open-Meteo", style = MaterialTheme.typography.labelSmall, color = ClimateBlue)
                }
            }
            ControlPictogram(Drop, ClimateBlue, Modifier.size(16.dp))
            Text(if (timely) "${weather.humidityPct}%" else "\u2014",
                style = MaterialTheme.typography.bodyMedium)
            Box(Modifier.width(21.dp), contentAlignment = Alignment.Center) {
                if (moon != null) {
                    MoonPhaseIcon(moon)
                } else if (daylightIcon != null) {
                    ControlPictogram(daylightIcon, if (night) ClimateBlue else Color(0xFFA26017), Modifier.size(21.dp))
                }
            }
            Column(Modifier.weight(0.9f)) {
                val label = when {
                    moon != null -> "Night"
                    inDusk -> "Dusk"
                    inDawn -> "Sunrise in"
                    dawnSoon -> "Dawn in"
                    settingSoon -> "Sunset in"
                    else -> "Sky light"
                }
                Text(label, style = MaterialTheme.typography.labelMedium)
                Text(daylightValue, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun MoonPhaseIcon(phase: MoonPhase) {
    val percent = phase.illuminatedPct
    val description = when (percent) {
        0 -> "New moon"
        100 -> "Full moon"
        else -> "Moon $percent percent illuminated, ${if (phase.waxing) "waxing" else "waning"}"
    }
    Canvas(Modifier.size(21.dp).semantics { contentDescription = description }) {
        val radius = size.minDimension / 2f - 1.dp.toPx()
        val bounds = Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius)
        val moonlight = Color.White
        drawCircle(Color(0xFF677B91), radius)
        when (percent) {
            0 -> Unit
            100 -> drawCircle(moonlight, radius)
            else -> {
                val direction = if (phase.waxing) 1f else -1f
                val terminator = center.x + direction * radius * (1f - 2f * percent / 100f) * 4f / 3f
                val lit = Path().apply {
                    moveTo(center.x, bounds.top)
                    arcTo(bounds, -90f, 180f * direction, forceMoveTo = false)
                    cubicTo(terminator, bounds.bottom, terminator, bounds.top, center.x, bounds.top)
                    close()
                }
                drawPath(lit, moonlight)
            }
        }
        drawCircle(ClimateBlue, radius, style = Stroke(width = 1.dp.toPx()))
    }
}
