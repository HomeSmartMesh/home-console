package io.github.homesmartmesh.homeconsole

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private val Screen = Color(0xFFF4F3EC)
private val Ink = Color(0xFF182A23)
private val Muted = Color(0xFF43564D)
private val Green = Color(0xFF176349)
private val OnlineDot = Color(0xFF12A65B)
private val Panel = Color(0xFFFCFCF7)

class MainActivity : ComponentActivity() {
    private val model by viewModels<DashboardModel>()
    private var allowed by mutableStateOf(false)
    private var observation: Job? = null
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { updateAccess() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { model.tick() } }
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Green, onSurface = Ink)) {
                Dashboard(model, allowed, onEnable = {
                    if (shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_LOCAL_NETWORK) ||
                        !getPreferences(MODE_PRIVATE).getBoolean("askedForLan", false)
                    ) {
                        getPreferences(MODE_PRIVATE).edit().putBoolean("askedForLan", true).apply()
                        permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                    } else {
                        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                    }
                })
            }
        }
    }

    override fun onStart() {
        super.onStart()
        updateAccess()
    }

    override fun onStop() {
        super.onStop()
        model.pause()
    }

    private fun updateAccess() {
        allowed = !model.api.requiresLanPermission || Build.VERSION.SDK_INT < 37 ||
            checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
        if (allowed && observation == null) {
            observation = lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.STARTED) {
                    if (model.api.requiresLanPermission) {
                        lanNetworks(getSystemService(ConnectivityManager::class.java)).collectLatest { network ->
                            if (network == null) model.waitForLan() else model.observeForeground(network)
                        }
                    } else {
                        model.observeForeground(null)
                    }
                }
            }
        } else if (!allowed) {
            observation?.cancel()
            observation = null
            model.pause()
        }
    }
}

@Composable
private fun Dashboard(model: DashboardModel, allowed: Boolean, onEnable: () -> Unit) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var expandHue by rememberSaveable { mutableStateOf(false) }
    var showServices by rememberSaveable { mutableStateOf(false) }
    val heatingScroll = rememberScrollState()
    val lightsScroll = rememberScrollState()
    val servicesScroll = rememberScrollState()
    val scroll = when {
        showServices -> servicesScroll
        selected == 0 -> heatingScroll
        else -> lightsScroll
    }

    BackHandler(enabled = showServices) { showServices = false }
    Surface(Modifier.fillMaxSize(), color = Screen, contentColor = Ink) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            val wide = maxWidth >= 740.dp
            Column(Modifier.widthIn(max = 920.dp).fillMaxSize()) {
                if (showServices) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { showServices = false }) { Text("Back") }
                        Text("Services", style = MaterialTheme.typography.titleLarge)
                    }
                } else {
                    PrimaryTabRow(selectedTabIndex = selected, containerColor = Screen) {
                        Tab(selected == 0, onClick = { selected = 0 }, text = { Text("Heating") })
                        Tab(selected == 1, onClick = { selected = 1 }, text = { Text("Lights") })
                    }
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (!allowed) {
                        Text("Allow local network access to reach Silent.", color = Muted)
                        Button(onClick = onEnable) { Text("Allow local network") }
                    }
                    when {
                        showServices -> ServicesPreview(model)
                        selected == 0 -> HeatingRooms(model, wide)
                        else -> DashboardPanels(wide,
                            left = { modifier -> Outlets(model, modifier) },
                            right = { modifier -> HueLights(model, expandHue, { expandHue = !expandHue }, modifier) },
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ServerStatus(model, allowed, Modifier.weight(1f))
                    if (BuildConfig.DEBUG && !showServices) {
                        TextButton(onClick = { showServices = true }) { Text("Services") }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardPanels(
    wide: Boolean,
    left: @Composable (Modifier) -> Unit,
    right: @Composable (Modifier) -> Unit,
) {
    if (wide) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            left(Modifier.weight(1f))
            right(Modifier.weight(1f))
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            left(Modifier)
            right(Modifier)
        }
    }
}

@Composable
private fun ServerStatus(model: DashboardModel, allowed: Boolean, modifier: Modifier) {
    val recent = model.reachable == true && isRecent(model.checkedAt, model.now)
    val label = when {
        !allowed -> "Access needed"
        model.needsLan -> "Connect to home Wi-Fi"
        model.certificateError -> "Silent certificate error"
        recent -> "Silent online"
        model.reachable == false -> "Silent unavailable"
        else -> "Checking Silent"
    }
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dot(recent && allowed, activeColor = OnlineDot)
        Column {
            Text(label, color = Muted, style = MaterialTheme.typography.labelMedium)
            if (allowed && !recent && model.checkedAt != null) {
                Text("Last reached · ${age(model.checkedAt, model.now)}", color = Muted,
                    style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun HeatingRooms(model: DashboardModel, wide: Boolean) {
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    val rooms = model.snapshot?.rooms.orEmpty().sortedBy { room ->
        when (room.id) {
            "livingroom" -> 0
            "bedroom" -> 1
            "office" -> 2
            "kitchen" -> 3
            "bathroom" -> 5
            else -> 4
        }
    }
    if (rooms.isEmpty()) {
        Text("Waiting for heating readings", color = Muted)
        return
    }
    Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (wide) {
            rooms.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { room ->
                        RoomCard(room, model, expandedId == room.id, {
                            expandedId = if (expandedId == room.id) null else room.id
                        }, Modifier.weight(1f))
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        } else {
            rooms.forEach { room ->
                RoomCard(room, model, expandedId == room.id, {
                    expandedId = if (expandedId == room.id) null else room.id
                })
            }
        }
    }
}

@Composable
private fun RoomCard(
    room: HeatingRoom,
    model: DashboardModel,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val useThermostat = room.temperature.value == null && room.thermostat.value != null
    val measured = if (useThermostat) room.thermostat else room.temperature
    val comparison = compareTemperatures(measured, room.target, model.now, model.current)
    Card(
        modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Panel, contentColor = Ink),
    ) {
        Column(
            Modifier.fillMaxWidth()
                .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (expanded) "Hide ${room.name} details" else "Show ${room.name} details",
                    onClick = onToggle,
                )
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(room.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold)
                Text(if (expanded) "−" else "+", color = Muted)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SummaryTemperature(if (useThermostat) "Thermostat sensor" else "Room",
                    measured, model, Modifier.weight(1f))
                SummaryTemperature("Target", room.target, model, Modifier.weight(1f))
            }
            TemperatureScale(comparison)
        }
        if (expanded) {
            HorizontalDivider()
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (useThermostat) {
                    ReadingRow("Room sensor", room.temperature, model, ::degrees, compact = true)
                } else {
                    ReadingRow("Thermostat sensor", room.thermostat, model, ::degrees, compact = true)
                }
                ReadingRow("Mode", room.mode, model,
                    { it.replaceFirstChar(Char::uppercaseChar) }, compact = true)
            }
        }
    }
}

@Composable
private fun SummaryTemperature(label: String, reading: Reading<Double>, model: DashboardModel, modifier: Modifier) {
    Column(modifier) {
        Text(label, color = Muted, style = MaterialTheme.typography.labelLarge)
        Text(reading.value?.let(::degrees) ?: "—", style = MaterialTheme.typography.titleMedium)
        Freshness(reading, model.now, model.current, compact = true)
    }
}

@Composable
private fun TemperatureScale(comparison: ThermalComparison?) {
    Row(
        Modifier.fillMaxWidth().height(20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (comparison == null) return@Row

        Canvas(Modifier.weight(1f).height(7.dp)) {
            val radius = size.height / 2
            val rounding = CornerRadius(radius, radius)
            drawRoundRect(Color(0xFFDCE0D8), cornerRadius = rounding)

            val fillWidth = (size.width * comparison.marker).coerceIn(minOf(radius, size.width), size.width)
            drawRoundRect(
                Brush.horizontalGradient(
                    0f to Color(0xFF72A6DF),
                    0.32f to Color(0xFF72A6DF),
                    0.5f to Color(0xFFC9DFD1),
                    0.68f to Color(0xFFD77A6F),
                    1f to Color(0xFFD77A6F),
                    endX = size.width,
                ),
                size = Size(fillWidth, size.height),
                cornerRadius = rounding,
            )
        }
        TemperatureDirectionIcon(comparison.direction)
    }
}

@Composable
private fun TemperatureDirectionIcon(direction: ThermalDirection) {
    val color = when (direction) {
        ThermalDirection.Below -> Color(0xFF245EAA)
        ThermalDirection.Near -> Green
        ThermalDirection.Above -> Color(0xFFB63D36)
    }
    Canvas(Modifier.size(24.dp, 20.dp).semantics { contentDescription = direction.description }) {
        val stroke = 2.4.dp.toPx()
        val x = center.x
        val y = center.y
        val halfWidth = 5.dp.toPx()
        if (direction == ThermalDirection.Near) {
            val gap = 2.5.dp.toPx()
            drawLine(color, Offset(x - halfWidth, y - gap), Offset(x + halfWidth, y - gap), stroke, StrokeCap.Round)
            drawLine(color, Offset(x - halfWidth, y + gap), Offset(x + halfWidth, y + gap), stroke, StrokeCap.Round)
        } else {
            val toward = if (direction == ThermalDirection.Above) -1 else 1
            val tip = Offset(x, y + toward * 7.dp.toPx())
            val shoulder = y + toward * 2.dp.toPx()
            drawLine(color, Offset(x, y - toward * 7.dp.toPx()), tip, stroke, StrokeCap.Round)
            drawLine(color, Offset(x - halfWidth, shoulder), tip, stroke, StrokeCap.Round)
            drawLine(color, Offset(x + halfWidth, shoulder), tip, stroke, StrokeCap.Round)
        }
    }
}

@Composable
private fun Outlets(model: DashboardModel, modifier: Modifier) {
    PanelCard("Outlets", modifier) {
        val outlets = model.snapshot?.outlets.orEmpty()
        if (outlets.isEmpty()) Text("Waiting for outlet readings", color = Muted)
        outlets.forEachIndexed { index, light ->
            if (index > 0) HorizontalDivider()
            ReadingRow(light.name, light.on, model, ::powerLabel)
        }
    }
}

@Composable
private fun HueLights(model: DashboardModel, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier) {
    val snapshot = model.snapshot
    val lights = snapshot?.hueLights.orEmpty()
    PanelCard("Hue lights", modifier) {
        if (snapshot?.hueReachable == false) Text("Hue bridge unavailable", color = Muted)
        if (lights.isEmpty()) Text("Waiting for Hue readings", color = Muted)
        (if (expanded) lights else lights.take(3)).forEachIndexed { index, light ->
            if (index > 0) HorizontalDivider()
            ReadingRow(light.name, light.on, model, ::powerLabel)
        }
        if (lights.size > 3) {
            TextButton(onClick = onToggle) { Text(if (expanded) "Show fewer" else "Show all ${lights.size} lights") }
        }
    }
}

@Composable
private fun PanelCard(title: String, modifier: Modifier, content: @Composable () -> Unit) {
    Card(
        modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Panel, contentColor = Ink),
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@Composable
private fun <T> ReadingRow(
    label: String,
    reading: Reading<T>?,
    model: DashboardModel,
    render: (T) -> String,
    compact: Boolean = false,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(reading?.value?.let(render) ?: "—", style = MaterialTheme.typography.titleMedium)
        }
        Freshness(reading, model.now, model.current, compact)
    }
}

@Composable
private fun Freshness(reading: Reading<*>?, now: Long, current: Boolean, compact: Boolean = false) {
    val known = reading?.value != null
    val verified = known && current && reading?.fresh == true
    val recent = isFreshReading(reading, now, current)
    val timing = if (known) age(reading?.observedAt, now) else "No reading yet"
    val source = when (reading?.source) {
        "device" -> "Device report"
        "server" -> "Server received"
        "bridge" -> "Bridge checked"
        else -> null
    }
    val status = when {
        recent -> "Fresh"
        known && !verified -> "Last known"
        else -> null
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Dot(recent)
        Text(if (compact) timing else listOfNotNull(status, timing, source).joinToString(" · "), color = Muted,
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Dot(green: Boolean, activeColor: Color = Green) {
    Box(Modifier.size(8.dp).background(if (green) activeColor else Color(0xFF767D72), CircleShape))
}

private fun degrees(value: Double): String = String.format(Locale.getDefault(), "%.1f °C", value)

private fun powerLabel(on: Boolean) = if (on) "On" else "Off"
