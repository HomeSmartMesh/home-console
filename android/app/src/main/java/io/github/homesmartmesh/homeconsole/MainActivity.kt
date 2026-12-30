package io.github.homesmartmesh.homeconsole

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import java.util.Locale
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.json.JSONException

private val Screen = HomeColors.Screen
private val Ink = HomeColors.Ink
private val Muted = HomeColors.Muted
/** "Target near room temperature": a meaning colour, not the theme accent. */
private val Green = Color(0xFF176349)
private val OnlineDot = HomeColors.Fresh
private val RadiatorHot = Color(0xFF9A4F25)
private val LaneGap = 9.dp
private val LaneEnd = 6.dp

class MainActivity : ComponentActivity() {
    private val model by viewModels<DashboardModel>()
    private var allowed by mutableStateOf(false)
    /** False once Android stops showing its own prompt, so only its settings can grant access. */
    private var canAskForLan by mutableStateOf(true)
    private var observation: Job? = null
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { updateAccess() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Answers.prepare(this)
        if (savedInstanceState == null) model.notifiedChat = Answers.chat(intent)
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { model.tick() } }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                InstallReports.question.collect { question ->
                    if (question != null) {
                        InstallReports.question.value = null
                        startActivity(question)
                    }
                }
            }
        }
        setContent {
            MaterialTheme(colorScheme = homeColorScheme()) {
                Dashboard(model, allowed, canAskForLan, onEnable = {
                    if (canAskForLan) {
                        getPreferences(MODE_PRIVATE).edit().putBoolean("askedForLan", true).apply()
                        permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                    } else {
                        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                    }
                })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        Answers.chat(intent)?.let { model.notifiedChat = it }
    }

    override fun onStart() {
        super.onStart()
        Answers.visible = model.agents.openId.takeIf { model.showingAgents }
        updateAccess()
    }

    override fun onStop() {
        super.onStop()
        Answers.visible = null
        model.pause()
    }

    private fun updateAccess() {
        allowed = !model.api.requiresLanPermission || Build.VERSION.SDK_INT < 37 ||
            checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
        canAskForLan = shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_LOCAL_NETWORK) ||
            !getPreferences(MODE_PRIVATE).getBoolean("askedForLan", false)
        if (allowed && observation == null) {
            observation = lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.STARTED) {
                    if (model.api.requiresLanPermission) {
                        homeWays(applicationContext, model.api).collectLatest { state ->
                            when (state) {
                                is HomeState.Found -> model.observeForeground(state.way)
                                is HomeState.Missing -> model.waitForHome(state)
                            }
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
private fun HomeTab(label: String, path: String, selected: Boolean, select: () -> Unit) {
    // Own content, because the text slot of Tab adds margins that leave no room for five tabs on a phone.
    Tab(selected = selected, onClick = select, unselectedContentColor = Muted) {
        Column(
            Modifier.heightIn(min = 64.dp).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            ControlPictogram(path, androidx.compose.material3.LocalContentColor.current, Modifier.size(22.dp))
            Text(label, maxLines = 1, softWrap = false, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun HealthPart(label: String, selected: Boolean, unread: Boolean = false, select: () -> Unit) =
    Tab(selected = selected, onClick = select, unselectedContentColor = Muted, text = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, maxLines = 1)
            if (unread) NewsDot("Unread warnings")
        }
    })

@Composable
private fun Dashboard(model: DashboardModel, allowed: Boolean, canAsk: Boolean, onEnable: () -> Unit) {
    var accessPromptClosed by rememberSaveable { mutableStateOf(false) }
    if (!allowed && !accessPromptClosed) {
        LocalAccessDialog(canAsk, onEnable, close = { accessPromptClosed = true })
    }
    if (!model.access.may(Access.Home)) {
        ApprovalPage(model, allowed, canAsk, onEnable)
        return
    }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val agents = model.access.may(Access.Agents)
    if (!agents && selected == 4) selected = 0
    val roomsScroll = rememberScrollState()
    var toolsScreen by rememberSaveable { mutableStateOf<String?>(null) }
    var healthBatteries by rememberSaveable { mutableStateOf(false) }
    val heatingScroll = rememberScrollState()
    val lightsScroll = rememberScrollState()
    val socketsScroll = rememberScrollState()
    val servicesScroll = rememberScrollState()
    val batteriesScroll = rememberScrollState()
    val healthScroll = rememberScrollState()
    val aboutScroll = rememberScrollState()
    val snackbar = remember { SnackbarHostState() }
    SideEffect {
        model.showingSockets = selected == 3 && toolsScreen == null
        model.showingAgents = selected == 4 && toolsScreen == null
        Answers.visible = model.agents.openId.takeIf { model.showingAgents }
        model.showingBatteries = toolsScreen == "Health" && healthBatteries
        model.showingDeviceHealth = toolsScreen == "Health" && !healthBatteries
        model.showingServices = toolsScreen == "Services"
    }
    LaunchedEffect(model.notifiedChat) {
        model.notifiedChat?.takeIf { agents }?.let {
            toolsScreen = null
            selected = 4
            model.agents.open(it)
            model.notifiedChat = null
        }
    }
    val heatingFeedback = model.heatingFeedback.takeIf { toolsScreen == null && selected in 0..1 }
    val lightingFeedback = model.lightingFeedback.takeIf { toolsScreen == null && (selected == 0 || selected == 2) }
    LaunchedEffect(heatingFeedback) {
        heatingFeedback?.let { snackbar.showSnackbar(it) }
    }
    LaunchedEffect(lightingFeedback) {
        lightingFeedback?.let { snackbar.showSnackbar(it) }
    }
    val scroll = when {
        toolsScreen == "Health" -> if (healthBatteries) batteriesScroll else healthScroll
        toolsScreen == "About" -> aboutScroll
        toolsScreen == "Services" -> servicesScroll
        selected == 0 -> roomsScroll
        selected == 1 -> heatingScroll
        selected == 2 -> lightsScroll
        else -> socketsScroll
    }

    val unread = (model.unreadWarnings ?: 0) > 0
    BackHandler(enabled = toolsScreen != null) { toolsScreen = null }
    Surface(Modifier.fillMaxSize(), color = Screen, contentColor = Ink) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            val wide = maxWidth >= 740.dp
            // An open chat takes the whole window. Its back arrow and Android's back return to the Agents page.
            val fullChat = allowed && selected == 4 && toolsScreen == null && model.agents.chatting
            Column(Modifier.widthIn(max = 920.dp).fillMaxSize()) {
                if (toolsScreen != null) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(onClick = { toolsScreen = null }) { Text("Back") }
                        Text(toolsScreen.orEmpty(), style = MaterialTheme.typography.titleLarge)
                    }
                    if (toolsScreen == "Health") {
                        PrimaryTabRow(selectedTabIndex = if (healthBatteries) 1 else 0, containerColor = Screen) {
                            HealthPart("Devices", !healthBatteries, unread) { healthBatteries = false }
                            HealthPart("Batteries", healthBatteries) { healthBatteries = true }
                        }
                    }
                } else if (!fullChat) {
                    PrimaryTabRow(selectedTabIndex = selected, containerColor = Screen) {
                        HomeTab("Home", RoomsIcon, selected == 0) { selected = 0 }
                        HomeTab("Heating", RadiatorIcon, selected == 1) { selected = 1 }
                        HomeTab("Lights", BulbIcon, selected == 2) { selected = 2 }
                        HomeTab("Sockets", OutletIcon, selected == 3) { selected = 3 }
                        if (agents) HomeTab("Agents", AgentsIcon, selected == 4) { selected = 4 }
                    }
                }
                if (allowed && selected == 4 && toolsScreen == null) {
                    AgentsScreen(model.agents, model.now, model.access.may(Access.Notifications), Modifier.weight(1f))
                } else Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)
                        .padding(horizontal = ScreenMargin, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (!allowed) {
                        Text(localAccessHelp(canAsk), color = Muted)
                        Button(onClick = onEnable) { Text(localAccessAction(canAsk)) }
                    }
                    CompositionLocalProvider(LocalPanelScroll provides scroll) {
                        when {
                            toolsScreen == "Services" -> ServicesPreview(model)
                            toolsScreen == "Health" -> if (healthBatteries) BatteriesScreen(model, wide) else DeviceHealthScreen(model)
                            toolsScreen == "About" -> AboutScreen(model)
                            selected == 0 -> RoomsScreen(model)
                            selected == 1 -> HeatingRooms(model, wide)
                            selected == 2 -> LightingScreen(model, wide)
                            else -> SocketsScreen(model, wide)
                        }
                    }
                }
                if (!fullChat && toolsScreen != "About" && model.update.banner) {
                    AppUpdateBanner(model.update, model.reachable == true && isRecent(model.checkedAt, model.now)) {
                        toolsScreen = "About"
                        model.update.install()
                    }
                }
                if (!fullChat) Row(
                    Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(start = ScreenMargin, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ServerStatus(model, allowed, Modifier.weight(1f))
                    if (toolsScreen == null) {
                        TextButton(onClick = {
                            if (unread) healthBatteries = false
                            toolsScreen = "Health"
                        }) {
                            Text("Health")
                            if (unread) NewsDot("Unread warnings")
                        }
                        TextButton(onClick = { toolsScreen = "Services" }) { Text("Services") }
                        TextButton(onClick = { toolsScreen = "About" }) {
                            Text("About")
                            if (model.update.dot) NewsDot("Update available")
                        }
                    }
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp, start = 10.dp, end = 10.dp))
        }
    }
}

/** The whole app while this phone is not approved: its code, and what it needs to reach Silent. */
@Composable
private fun ApprovalPage(model: DashboardModel, allowed: Boolean, canAsk: Boolean, onEnable: () -> Unit) {
    SideEffect {
        model.showingAgents = false
        Answers.visible = null
    }
    Surface(Modifier.fillMaxSize(), color = Screen, contentColor = Ink) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 920.dp).fillMaxSize()) {
                val online = allowed && model.reachable == true
                ApprovalScreen(model.access, online, Modifier.weight(1f)) {
                    if (!allowed) {
                        Text(localAccessHelp(canAsk), color = Muted)
                        Button(onClick = onEnable) { Text(localAccessAction(canAsk)) }
                    }
                    if (TunnelNative.available) TunnelCard(model)
                }
                ServerStatus(model, allowed, Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(start = ScreenMargin, end = 4.dp))
            }
        }
    }
}

private fun localAccessAction(canAsk: Boolean) = if (canAsk) "Allow access" else "Open settings"

private fun localAccessHelp(canAsk: Boolean) =
    "Home App needs Android's Nearby devices permission to reach your home, on Wi-Fi and over VPN. " +
        if (canAsk) "Tap Allow access, then Allow." else "In settings, tap Permissions, Nearby devices, then Allow."

@Composable
private fun LocalAccessDialog(canAsk: Boolean, onEnable: () -> Unit, close: () -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Allow access to your home") },
        text = { Text(localAccessHelp(canAsk)) },
        dismissButton = { TextButton(onClick = close) { Text("Not now") } },
        confirmButton = { TextButton(onClick = onEnable) { Text(localAccessAction(canAsk)) } },
    )
}

@Composable
private fun ServerStatus(model: DashboardModel, allowed: Boolean, modifier: Modifier) {
    val recent = model.reachable == true && isRecent(model.checkedAt, model.now)
    val label = when {
        !allowed -> "Permission needed"
        model.missing != null -> model.missing?.label.orEmpty()
        model.certificateError -> "Silent certificate error"
        recent -> "Silent online"
        model.reachable == false && (model.way as? HomeWay.Direct)?.vpn == true -> "No answer through the VPN"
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
            } else {
                Text("App ${BuildConfig.VERSION_NAME}", color = Muted, style = MaterialTheme.typography.labelSmall)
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
    Column(verticalArrangement = Arrangement.spacedBy(CardGap)) {
        HeatingAway(model)
        if (wide) {
            rooms.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(CardGap)) {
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
    val displayedTarget = room.shownTarget
    val contacts = model.snapshot?.roomContacts?.get(room.id).orEmpty()
    val notice = windowNotice(room, contacts, model.now)
    var showDiagnostics by rememberSaveable(room.id) { mutableStateOf(false) }
    val comparison by remember(measured, displayedTarget, model) {
        derivedStateOf { compareTemperatures(displayedTarget, measured, model.now, model.current) }
    }
    HomeCard(modifier.revealOnExpand(expanded)) {
        Column(
            Modifier.fillMaxWidth()
                .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (expanded) "Hide ${room.name} details" else "Show ${room.name} details",
                    onClick = onToggle,
                )
                .padding(start = CardPadding, end = 6.dp, top = 10.dp, bottom = 10.dp),
        ) {
            BoxWithConstraints {
                // Fixed here so the window icon and humidity above line up with the radiator icon and value.
                val valveColumn = (maxWidth - LaneEnd - LaneGap * 4 - 2.dp) * 0.4f
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RoomPictogram(room.id, 24.dp, framed = false)
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(room.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            TargetFreshness(displayedTarget, model)
                        }
                        Row(Modifier.width(valveColumn + LaneEnd), horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            // The slot stays empty without a contact, so humidity lines up in every room.
                            Box(Modifier.size(20.dp)) {
                                if (contacts.isNotEmpty()) {
                                    AperturePictogram(room.name,
                                        if (model.current) apertureStatus(contacts) else ApertureStatus.Unknown, 20.dp)
                                }
                            }
                            val percent = room.humidity.value?.roundToInt()
                            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                HumidityDrop(percent, 16.dp)
                                ValueText(percent?.toString(), "%", MaterialTheme.typography.bodyLarge)
                            }
                            ExpandChevron(expanded)
                        }
                    }
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(end = LaneEnd),
                        horizontalArrangement = Arrangement.spacedBy(LaneGap)) {
                        Column(Modifier.weight(1.1f)) {
                            LaneLabel("Room")
                            ValueText(measured.value?.let(::degreesNumber), "°C", MaterialTheme.typography.headlineMedium)
                        }
                        VerticalDivider(Modifier.fillMaxHeight(), color = HomeColors.Divider)
                        Column(Modifier.weight(0.95f)) {
                            LaneLabel("Target")
                            Row(Modifier.heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                                ValueText(displayedTarget.value?.let(::degreesNumber), "°C",
                                    MaterialTheme.typography.bodyLarge, Modifier.weight(1f, fill = false), color = Muted)
                                comparison?.let { TemperatureDirectionIcon(it.direction) }
                            }
                        }
                        VerticalDivider(Modifier.fillMaxHeight(), color = HomeColors.Divider)
                        Column(Modifier.width(valveColumn), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val radiator = room.radiator
                            if (radiator == null) LaneLabel("Valve") else RadiatorReading(radiator, measured, model)
                            Row(Modifier.heightIn(min = 24.dp), horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                ValveDemandIcon(room.valveDemand.value)
                                if (room.paused) {
                                    Text("Paused", Modifier.semantics { contentDescription = "Heating paused" },
                                        color = HomeColors.Warning, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                } else {
                                    room.valveDemand.value?.let { value ->
                                        Text("${value.roundToInt()}%", color = Muted, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (expanded) {
            ExpandedInset(Modifier.padding(start = CardPadding, end = CardPadding, bottom = CardPadding), spacing = 7.dp) {
                RoomHeatingControls(room, model, onDiagnostics = { showDiagnostics = true })
                WindowTiles(contacts)
                notice?.let { WindowStrip(it, room, model) }
            }
        }
    }
    if (showDiagnostics) {
        AlertDialog(
            onDismissRequest = { showDiagnostics = false },
            title = { Text("${room.name} diagnostics") },
            text = {
                Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ValveRecoveryActions(room.id, room.name, model)
                    ReadingRow("Room temperature", room.temperature, model, ::degrees)
                    room.radiator?.let { ReadingRow("Radiator metal", it, model, ::degrees) }
                    ReadingRow("Target", displayedTarget, model, ::degrees)
                    ReadingRow("Humidity", room.humidity, model) { "${it.roundToInt()}%" }
                    ReadingRow("Valve demand", room.valveDemand, model) { "${it.roundToInt()}%" }
                    ReadingRow("Thermostat sensor", room.thermostat, model, ::degrees)
                    ReadingRow("Valve mode", room.mode, model) {
                        when (it) {
                            "off" -> "Heating paused"
                            "heat" -> if (room.valve == "shelly") "Heating" else "Boost"
                            else -> it.replaceFirstChar(Char::uppercaseChar)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDiagnostics = false }) { Text("Done") } },
        )
    }
}

@Composable
private fun ValveRecoveryActions(roomId: String, roomName: String, model: DashboardModel) {
    var status by remember(roomId) { mutableStateOf<ValveRecoveryStatus?>(null) }
    var pending by remember(roomId) { mutableStateOf<String?>(null) }
    var outcome by remember(roomId) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(roomId, model.current) {
        if (model.current) {
            while (true) {
                try {
                    status = model.valveRecovery(roomId)
                } catch (_: IOException) {
                    status = null
                } catch (_: JSONException) {
                    status = null
                }
                if (status?.enabled == false) break
                delay(5_000)
            }
        }
    }
    val report = status ?: return
    if (!report.enabled) {
        report.radiatorHealth?.let { RadiatorHealthActions(it, roomName, model, model.current) }
        return
    }
    Text("Reporting recovery", style = MaterialTheme.typography.titleMedium)
    fun start(action: String) {
        pending = action
        outcome = null
        scope.launch {
            try {
                outcome = model.valveRecoveryAction(roomId, action)
                status = model.valveRecovery(roomId)
            } catch (_: IOException) {
                outcome = "connection_error"
            } catch (_: JSONException) {
                outcome = "connection_error"
            } finally {
                pending = null
            }
        }
    }
    TextButton(enabled = model.current && report.canCheck && pending == null, onClick = { start("check") }) {
        Text("Check connection")
    }
    TextButton(enabled = model.current && report.canReconfigure && pending == null, onClick = { start("configure") }) {
        Text("Reconfigure reporting")
    }
    val hint = when {
        pending == "check" -> "Checking the valve connection…"
        pending == "configure" -> "Reconfiguring reporting…"
        !model.current || !report.bridgeHealthy -> "Check the Zigbee service connection."
        !report.observerLive -> "The valve observer is unavailable."
        report.lastResult == "reporting_restored" -> "A new valve-demand report arrived."
        outcome == "connection_error" -> "Silent didn’t return a result. Check status before trying again."
        outcome == "no_read_reply" -> "The valve didn’t answer the read. Check its display and batteries."
        outcome == "reachable" && report.canReconfigure -> "The valve answered. Reconfigure reporting is now available."
        outcome == "reachable" -> "The valve answered the connection check."
        report.lastResult == "timeout" -> "The valve didn’t answer. Check its display and batteries."
        report.lastResult == "failed" -> "Zigbee2MQTT couldn’t apply the reporting settings."
        report.lastResult == "awaiting_report" -> "Reporting settings applied. Waiting for new valve demand."
        outcome == "busy" -> "Another heating operation is in progress."
        report.canReconfigure -> "Use Reconfigure reporting if the valve is reachable and expected reports are missing."
        else -> "Tap Check connection to see if the valve responds."
    }
    Text(hint, color = Muted, style = MaterialTheme.typography.bodySmall)
    fun reportAge(stamp: Long?) = stamp?.let { age(it, model.now) } ?: "No report yet"
    Text("Last valve contact · ${reportAge(report.lastFrameAt)}")
    Text("Last thermostat report · ${reportAge(report.lastReportAt)}")
    Text("Last valve demand · ${reportAge(report.lastDemandAt)}")
    report.currentValveTarget?.let { Text("Valve display target · ${degrees(it)}") }
    report.radiatorHealth?.let { RadiatorHealthActions(it, roomName, model, model.current) }
    HorizontalDivider(color = HomeColors.Divider)
}

@Composable
internal fun HumidityDrop(percent: Int?, iconSize: Dp = 26.dp) {
    val (level, fillHeight) = when (percent) {
        null -> "Humidity unavailable" to 0f
        in 0..29 -> "Low humidity" to 5f
        in 30..60 -> "Medium humidity" to 10f
        else -> "High humidity" to 18f
    }
    val outline = remember {
        PathParser().parsePathString("M12 2C10 6 5 10 5 15a7 7 0 0 0 14 0c0-5-5-9-7-13Z").toPath()
    }
    val water = Color(0xFF27618A)
    Canvas(Modifier.size(iconSize).semantics { contentDescription = level }) {
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            clipPath(outline) {
                drawRect(water, Offset(0f, 22f - fillHeight), Size(24f, fillHeight))
            }
            drawPath(outline, water, style = Stroke(width = 1.8f))
        }
    }
}

@Composable
private fun ValveDemandIcon(percent: Double?) {
    val demand = percent?.coerceIn(0.0, 100.0)
    Canvas(Modifier.size(20.dp).semantics {
        contentDescription = demand?.let { "Valve demand ${it.roundToInt()} percent" } ?: "Valve demand unavailable"
    }) {
        val stroke = 2.4.dp.toPx()
        val radius = (size.minDimension - stroke) / 2f
        drawCircle(Color(0xFFCBD2DA), radius, style = Stroke(stroke))
        if (demand == null) {
            val halfLength = radius * 0.6f
            drawLine(Color(0xFF767D72), Offset(center.x - halfLength, center.y + halfLength),
                Offset(center.x + halfLength, center.y - halfLength),
                strokeWidth = 1.7.dp.toPx(), cap = StrokeCap.Round)
        } else if (demand > 0) {
            drawArc(Color(0xFF9A4F25), startAngle = -90f, sweepAngle = (demand * 3.6).toFloat(),
                useCenter = false, topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2, radius * 2), style = Stroke(stroke, cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun TemperatureDirectionIcon(direction: ThermalDirection) {
    val (color, description) = when (direction) {
        ThermalDirection.Below -> Color(0xFF245EAA) to "Target below room temperature"
        ThermalDirection.Near -> Green to "Target near room temperature"
        ThermalDirection.Above -> Color(0xFFB63D36) to "Target above room temperature"
    }
    Canvas(Modifier.size(24.dp, 20.dp).semantics { contentDescription = description }) {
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
private fun <T> ReadingRow(
    label: String,
    reading: Reading<T>,
    model: DashboardModel,
    render: (T) -> String,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(reading.value?.let(render) ?: "—", style = MaterialTheme.typography.titleMedium)
        }
        val status by remember(reading, model) {
            derivedStateOf { heatingFreshness(reading, model.now, model.current) }
        }
        val description = if (status.lastKnown && status.label != "Last known") {
            "Last known · ${status.label}"
        } else {
            status.label
        }
        Text(description, color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun LaneLabel(text: String) {
    Text(text, color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
}

/** The temperature measured on the radiator's metal. An old reading shows its age in place of the unit. */
@Composable
private fun RadiatorReading(radiator: Reading<Double>, room: Reading<Double>, model: DashboardModel) {
    val hot = radiatorIsHot(radiator, room, model.current)
    val color = if (hot) RadiatorHot else Muted
    val old = radiator.value != null && radiator.observedAt != null && !(model.current && radiator.fresh)
    Row(Modifier.heightIn(min = 24.dp).semantics(mergeDescendants = true) {
        contentDescription = if (hot) "Radiator hot" else "Radiator"
    }, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        ControlPictogram(RadiatorIcon, color, Modifier.size(20.dp))
        ValueText(radiator.value?.let(::degreesNumber), if (old) null else "°C", MaterialTheme.typography.bodyLarge,
            Modifier.weight(1f, fill = false), color = color, fontWeight = if (hot) FontWeight.Medium else null)
        if (old) {
            Text(age(radiator.observedAt, model.now).removeSuffix(" ago"), color = Muted,
                style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

/** Freshness of the target report, placed after the room name as on Lights. */
@Composable
private fun TargetFreshness(target: Reading<Double>, model: DashboardModel) {
    val fresh by remember(target, model) {
        derivedStateOf { isFreshReading(target, model.now, model.current) }
    }
    val elapsed by remember(target, model) {
        derivedStateOf {
            val now = model.now
            target.observedAt?.takeIf { target.value != null && now - it >= 60 }
                ?.let { age(it, now).removeSuffix(" ago") }
        }
    }
    FreshDot(fresh, if (fresh) "Target report fresh" else "Target report not fresh")
    elapsed?.let { Text(it, color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
}

@Composable
private fun Dot(green: Boolean, activeColor: Color = Green) {
    Box(Modifier.size(8.dp).background(if (green) activeColor else Color(0xFF767D72), CircleShape))
}

private fun degrees(value: Double): String = String.format(Locale.getDefault(), "%.1f °C", value)

private fun degreesNumber(value: Double): String = String.format(Locale.getDefault(), "%.1f", value)
