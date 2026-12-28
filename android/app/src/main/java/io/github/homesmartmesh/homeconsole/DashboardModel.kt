package io.github.homesmartmesh.homeconsole

import android.app.Application
import android.content.Context
import android.net.Network
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import javax.net.ssl.SSLException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONException
import org.json.JSONObject

internal data class HeatingEdit(val roomId: String?, val targetC: Double)

internal class DashboardModel(application: Application) : AndroidViewModel(application) {
    val api = HomeApi(BuildConfig.HOME_API_ORIGIN)
    private val refreshLock = Mutex()
    private var activeNetwork: Network? = null
    private val agentSettings = application.getSharedPreferences("agents", Context.MODE_PRIVATE)
    val agents = AgentChat(
        AgentApi(api.origin, PhoneKey, "${Build.MANUFACTURER} ${Build.MODEL}"), viewModelScope,
        ReadChats(agentSettings.getString("read", null)) { agentSettings.edit().putString("read", it).apply() },
        object : AgentChat.Notices {
            override suspend fun token() = Answers.token(application)
            override fun seen(chat: String) = Answers.clear(application, chat)
        },
    ) { activeNetwork }
    val update = AppUpdate(application, api.origin, viewModelScope,
        application.getSharedPreferences("update", Context.MODE_PRIVATE)) { activeNetwork }
    var showingAgents by mutableStateOf(false)
    /** The chat of a tapped notification, until the screen has opened it. */
    var notifiedChat by mutableStateOf<String?>(null)

    var lightingPending by mutableStateOf<String?>(null)
        private set
    var lightingFeedback by mutableStateOf<String?>(null)
        private set

    var heatingPending by mutableStateOf<HeatingEdit?>(null)
        private set
    var heatingFeedback by mutableStateOf<String?>(null)
        private set
    private var queuedHeating: HeatingEdit? = null

    /** The room whose window override is being changed. */
    var overridePending by mutableStateOf<String?>(null)
        private set

    var showingSockets by mutableStateOf(false)
    var showingBatteries by mutableStateOf(false)
    var showingDeviceHealth by mutableStateOf(false)
    var showingServices by mutableStateOf(false)
    var batteries by mutableStateOf<BatterySnapshot?>(null)
        private set
    var batteryFeedCurrent by mutableStateOf(false)
        private set
    var deviceHealth by mutableStateOf<DeviceHealthSnapshot?>(null)
        private set
    var deviceHealthUnavailable by mutableStateOf(false)
        private set
    var parentScanStarting by mutableStateOf(false)
        private set
    var parentScanError by mutableStateOf(false)
        private set
    var interviewStarting by mutableStateOf<String?>(null)
        private set
    var interviewError by mutableStateOf<String?>(null)
        private set
    var configureStarting by mutableStateOf<String?>(null)
        private set
    var configureError by mutableStateOf<String?>(null)
        private set
    var joinBusy by mutableStateOf(false)
        private set
    var joinError by mutableStateOf(false)
        private set
    /** Null when Silent keeps no list of warnings. */
    val unreadWarnings: Int? get() = snapshot?.unreadWarnings
    var warnings by mutableStateOf<HomeWarnings?>(null)
        private set
    var warningsUnavailable by mutableStateOf(false)
        private set
    var serviceDiagnostics by mutableStateOf<ServiceDiagnostics?>(null)
        private set
    var serviceDiagnosticsUnavailable by mutableStateOf(false)
        private set
    private val batteryLock = Mutex()
    var socketHistory by mutableStateOf<SocketHistory?>(null)
        private set
    var socketPeriods by mutableStateOf<Map<Pair<String, SocketPeriod>, SocketEnergyHistory>>(emptyMap())
        private set
    var socketPending by mutableStateOf<String?>(null)
        private set
    var socketFeedback by mutableStateOf<String?>(null)
        private set
    private val socketHistoryLock = Mutex()
    private val socketPeriodFetchedAt = mutableMapOf<Pair<String, SocketPeriod>, Long>()
    var socketPower by mutableStateOf<Map<String, SocketPowerDetail>>(emptyMap())
        private set
    private val socketPowerFetchedAt = mutableMapOf<String, Long>()

    var reachable by mutableStateOf<Boolean?>(null)
        private set
    var checkedAt by mutableStateOf<Long?>(null)
        private set
    var snapshot by mutableStateOf<DashboardSnapshot?>(null)
        private set
    var current by mutableStateOf(false)
        private set
    var now by mutableLongStateOf(epochSeconds())
        private set

    var needsLan by mutableStateOf(false)
        private set
    var certificateError by mutableStateOf(false)
        private set

    fun waitForLan() {
        activeNetwork = null
        needsLan = true
        agents.waitForHome()
        certificateError = false
        reachable = false
        current = false
    }

    suspend fun observeForeground(network: Network?): Unit = coroutineScope {
        activeNetwork = network
        needsLan = false
        current = false
        refreshHealth(network)
        launch {
            snapshotFlow { showingSockets && current }.collectLatest { visible ->
                if (!visible) return@collectLatest
                while (true) {
                    val history = try {
                        api.socketHistory(network)
                    } catch (_: IOException) {
                        SocketHistory(false, emptyMap())
                    } catch (_: JSONException) {
                        SocketHistory(false, emptyMap())
                    }
                    currentCoroutineContext().ensureActive()
                    if (history.available || socketHistory?.available != true) socketHistory = history
                    delay(if (history.available) 300_000 else 30_000)
                }
            }
        }
        launch {
            snapshotFlow { showingBatteries && current }.collectLatest { visible ->
                if (!visible) {
                    batteryFeedCurrent = false
                    return@collectLatest
                }
                while (true) {
                    batteryLock.withLock { refreshBatteries(network) }
                    delay(30_000)
                }
            }
        }
        launch {
            snapshotFlow {
                (showingDeviceHealth && current) to
                    (deviceHealth?.parentScan == "running" || deviceHealth?.interview?.active == true ||
                        deviceHealth?.configure?.active == true || deviceHealth?.join?.active == true)
            }
                .collectLatest { (visible, scanning) ->
                if (!visible) return@collectLatest
                while (true) {
                    refreshDeviceHealth(network)
                    delay(if (scanning) 3_000 else 30_000)
                }
            }
        }
        launch {
            snapshotFlow { (showingDeviceHealth && current) to unreadWarnings }.collectLatest { (visible, _) ->
                if (!visible) return@collectLatest
                while (true) {
                    val result = try {
                        api.warnings(network)
                    } catch (_: IOException) {
                        null
                    } catch (_: JSONException) {
                        null
                    }
                    currentCoroutineContext().ensureActive()
                    warningsUnavailable = result?.available != true
                    if (result != null) warnings = result.keepingWindows(warnings)
                    delay(60_000)
                }
            }
        }
        launch {
            snapshotFlow { showingServices && current && api.requiresLanPermission }.collectLatest { visible ->
                if (!visible) return@collectLatest
                while (true) {
                    val result = try {
                        api.serviceDiagnostics(network)
                    } catch (_: IOException) {
                        null
                    } catch (_: JSONException) {
                        null
                    }
                    currentCoroutineContext().ensureActive()
                    serviceDiagnosticsUnavailable = result == null
                    if (result != null) serviceDiagnostics = result
                    delay(15_000)
                }
            }
        }
        launch {
            snapshotFlow { showingAgents }.collectLatest { visible -> if (visible) agents.watch() }
        }
        while (true) {
            refreshState(network)
            delay(12_000)
        }
    }

    /** Returns whether Silent knows that these were read. */
    suspend fun readWarnings(ids: List<Long>): Boolean {
        val network = activeNetwork
        if (!current) return false
        try {
            api.readWarnings(network, ids)
        } catch (_: IOException) {
            return false
        } catch (_: JSONException) {
            return false
        }
        refreshState(network)
        return true
    }

    fun startParentScan() {
        if (parentScanStarting || !current || deviceHealth?.bridge != "online") return
        val network = activeNetwork
        parentScanStarting = true
        parentScanError = false
        viewModelScope.launch {
            try {
                api.startParentScan(network)
                refreshDeviceHealth(network)
            } catch (_: IOException) {
                parentScanError = true
            } catch (_: JSONException) {
                parentScanError = true
            } finally {
                parentScanStarting = false
            }
        }
    }

    fun startJoin(routerId: String, deviceId: String?) = changeJoin { api.startJoin(it, routerId, deviceId) }

    fun closeJoin() = changeJoin { api.closeJoin(it) }

    private fun changeJoin(request: suspend (Network?) -> Unit) {
        if (joinBusy || !current) return
        val network = activeNetwork
        joinBusy = true
        joinError = false
        viewModelScope.launch {
            try {
                request(network)
            } catch (_: IOException) {
                joinError = true
            } catch (_: JSONException) {
                joinError = true
            } finally {
                try {
                    refreshDeviceHealth(network)
                } finally {
                    joinBusy = false
                }
            }
        }
    }

    fun startInterview(deviceId: String) {
        if (interviewStarting != null || !current || deviceHealth?.bridge != "online") return
        if (deviceHealth?.interview?.active == true) return
        val network = activeNetwork
        interviewStarting = deviceId
        interviewError = null
        viewModelScope.launch {
            try {
                api.startInterview(network, deviceId)
                refreshDeviceHealth(network)
            } catch (_: IOException) {
                interviewError = deviceId
            } catch (_: JSONException) {
                interviewError = deviceId
            } finally {
                interviewStarting = null
            }
        }
    }

    fun startConfigure(deviceId: String) {
        if (configureStarting != null || !current || deviceHealth?.bridge != "online") return
        if (deviceHealth?.configure?.active == true) return
        val network = activeNetwork
        configureStarting = deviceId
        configureError = null
        viewModelScope.launch {
            try {
                api.startConfigure(network, deviceId)
                refreshDeviceHealth(network)
            } catch (_: IOException) {
                configureError = deviceId
            } catch (_: JSONException) {
                configureError = deviceId
            } finally {
                configureStarting = null
            }
        }
    }

    private suspend fun refreshDeviceHealth(network: Network?) {
        val result = try {
            api.deviceHealth(network)
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            null
        }
        currentCoroutineContext().ensureActive()
        if (activeNetwork != network || !current) return
        deviceHealthUnavailable = result == null
        if (result != null) deviceHealth = result
    }

    private suspend fun refreshBatteries(network: Network?) {
        val result = try {
            api.batteries(network)
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            null
        }
        currentCoroutineContext().ensureActive()
        if (activeNetwork != network || !current) return
        batteryFeedCurrent = result?.available == true
        if (batteryFeedCurrent) batteries = result
        if (batteries == null && !batteryFeedCurrent) {
            batteries = BatterySnapshot(emptyList(), emptyList(), false)
        }
    }

    suspend fun submitBatteryAction(body: JSONObject): String = batteryLock.withLock {
        if (!batteryFeedCurrent || !current) throw IOException("Reconnect to Silent to update battery history")
        val network = activeNetwork
        val id = api.batteryAction(network, body)
        refreshBatteries(network)
        id
    }

    suspend fun tick() {
        while (true) {
            now = epochSeconds()
            delay(1_000)
        }
    }

    fun pause() {
        activeNetwork = null
        current = false
        batteryFeedCurrent = false
    }

    suspend fun loadSocketPower(meter: String) = socketHistoryLock.withLock {
        if (!current) return@withLock
        val expires = socketPowerFetchedAt[meter] ?: 0L
        if (now < expires) return@withLock
        val network = activeNetwork
        val detail = try {
            api.socketPower(network, meter)
        } catch (_: IOException) {
            SocketPowerDetail(false)
        } catch (_: JSONException) {
            SocketPowerDetail(false)
        } catch (_: IllegalArgumentException) {
            SocketPowerDetail(false)
        }
        currentCoroutineContext().ensureActive()
        if (!current || activeNetwork != network) return@withLock
        if (detail.available || socketPower[meter]?.available != true) socketPower += meter to detail
        socketPowerFetchedAt[meter] = now + if (detail.available) 60 else 30
    }

    suspend fun loadSocketPeriod(meter: String, period: SocketPeriod) = socketHistoryLock.withLock {
        if (period == SocketPeriod.Day || !current) return@withLock
        val key = meter to period
        val expires = socketPeriodFetchedAt[key] ?: 0L
        if (now < expires) return@withLock
        val network = activeNetwork
        val history = try {
            api.socketEnergy(network, meter, period)
        } catch (_: IOException) {
            SocketEnergyHistory(false)
        } catch (_: JSONException) {
            SocketEnergyHistory(false)
        }
        currentCoroutineContext().ensureActive()
        if (!current || activeNetwork != network) return@withLock
        if (history.available || socketPeriods[key]?.available != true) socketPeriods += key to history
        socketPeriodFetchedAt[key] = now + if (history.available) 300 else 30
    }

    fun changeSocket(id: String, on: Boolean) {
        val meter = snapshot?.socketMeters?.firstOrNull { it.id == id } ?: return
        if (!current || socketPending != null || !meter.controllable || !meter.writable) return
        val network = activeNetwork
        socketPending = id
        socketFeedback = null
        viewModelScope.launch {
            val failure = "Silent could not confirm the change to ${meter.name}"
            try {
                if (!api.changeSocket(network, id, on)) socketFeedback = failure
            } catch (_: IOException) {
                socketFeedback = failure
            } catch (_: JSONException) {
                socketFeedback = failure
            } finally {
                try {
                    if (current && activeNetwork == network) refreshState(network)
                } finally {
                    socketPending = null
                }
            }
        }
    }

    fun takeSocketFeedback(): String? = socketFeedback.also { socketFeedback = null }

    fun changeLighting(scope: String, id: String, field: String, value: Any, label: String) {
        if (!current || lightingPending != null) return
        val network = activeNetwork
        lightingPending = "Updating $label…"
        lightingFeedback = null
        viewModelScope.launch {
            try {
                val (unconfirmed, total) = api.changeLighting(network, scope, id, field, value)
                lightingFeedback = if (unconfirmed == 0) null
                    else "$unconfirmed of $total lights could not be confirmed"
            } catch (_: IOException) {
                lightingFeedback = "Silent could not confirm the change"
            } catch (_: JSONException) {
                lightingFeedback = "Silent could not confirm the change"
            } finally {
                try {
                    if (current && activeNetwork == network) refreshState(network)
                } finally {
                    lightingPending = null
                }
            }
        }
    }

    suspend fun roomHistory(roomId: String) = api.roomHistory(activeNetwork, roomId)

    suspend fun valveRecovery(roomId: String) = api.valveRecovery(activeNetwork, roomId)

    suspend fun valveRecoveryAction(roomId: String, action: String) = api.valveRecoveryAction(activeNetwork, roomId, action)

    fun setHeatingOverride(room: HeatingRoom, heat: Boolean) {
        if (!current || overridePending != null || heatingPending != null) return
        val network = activeNetwork
        overridePending = room.id
        heatingFeedback = null
        viewModelScope.launch {
            try {
                val confirmed = api.setHeatingOverride(network, room.id, heat).values.all { it == "confirmed" }
                if (current && activeNetwork == network) refreshState(network)
                if (!confirmed) heatingFeedback = "${room.name} valve has not confirmed yet"
            } catch (_: IOException) {
                heatingFeedback = "Silent could not confirm the heating change"
            } catch (_: JSONException) {
                heatingFeedback = "Silent could not confirm the heating change"
            } finally {
                overridePending = null
            }
        }
    }

    fun setHeating(roomId: String?, targetC: Double) {
        if (!current || overridePending != null) return
        val requested = HeatingEdit(roomId, targetC)
        val pending = heatingPending
        if (pending != null) {
            if (roomId != null && pending.roomId == roomId) {
                queuedHeating = requested
                heatingPending = requested
            }
            return
        }
        val network = activeNetwork
        queuedHeating = requested
        heatingPending = requested
        heatingFeedback = null
        viewModelScope.launch {
            try {
                delay(180)
                while (current && activeNetwork == network) {
                    val next = queuedHeating ?: break
                    queuedHeating = null
                    val results = api.setHeating(network, next.roomId, next.targetC)
                    if (current && activeNetwork == network) refreshState(network)
                    val unconfirmed = results.filterValues { it != "confirmed" }.keys
                    if (unconfirmed.isNotEmpty()) {
                        val rooms = snapshot?.rooms.orEmpty()
                        heatingFeedback = "Unconfirmed: " + unconfirmed.joinToString { id ->
                            rooms.firstOrNull { it.id == id }?.name ?: id
                        }
                        break
                    }
                    if (next.roomId == null) heatingFeedback = "Away set in ${results.size} rooms"
                    if (queuedHeating == next) queuedHeating = null
                }
            } catch (_: IOException) {
                heatingFeedback = "Silent could not confirm the heating change"
            } catch (_: JSONException) {
                heatingFeedback = "Silent could not confirm the heating change"
            } finally {
                queuedHeating = null
                heatingPending = null
            }
        }
    }

    private fun markReachable() {
        now = epochSeconds()
        checkedAt = now
        reachable = true
        certificateError = false
    }

    private suspend fun refreshHealth(network: Network?) {
        try {
            api.health(network)
            markReachable()
        } catch (error: IOException) {
            currentCoroutineContext().ensureActive()
            reachable = false
            certificateError = error is SSLException
        } catch (_: JSONException) {
            reachable = false
            certificateError = false
        }
    }

    private suspend fun refreshState(network: Network?) = refreshLock.withLock {
        if (activeNetwork != network) return@withLock
        try {
            val state = api.snapshot(network)
            currentCoroutineContext().ensureActive()
            if (activeNetwork != network) return@withLock
            markReachable()
            snapshot = state
            current = true
            update.offer(state.app)
        } catch (_: IOException) {
            currentCoroutineContext().ensureActive()
            current = false
            refreshHealth(network)
        } catch (_: JSONException) {
            current = false
            refreshHealth(network)
        }
    }
}

private fun epochSeconds() = System.currentTimeMillis() / 1_000
