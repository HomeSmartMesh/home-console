package io.github.homesmartmesh.homeconsole

import android.net.Network
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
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

internal data class HeatingEdit(val roomId: String?, val targetC: Double)

internal class DashboardModel : ViewModel() {
    val api = HomeApi(BuildConfig.HOME_API_ORIGIN)
    private val refreshLock = Mutex()
    private var activeNetwork: Network? = null

    var lightingPending by mutableStateOf<String?>(null)
        private set
    var lightingFeedback by mutableStateOf<String?>(null)
        private set

    var heatingPending by mutableStateOf<HeatingEdit?>(null)
        private set
    var heatingFeedback by mutableStateOf<String?>(null)
        private set
    private var queuedHeating: HeatingEdit? = null

    var showingSockets by mutableStateOf(false)
    var showingBatteries by mutableStateOf(false)
    var batteries by mutableStateOf<BatterySnapshot?>(null)
        private set
    var batteryFeedCurrent by mutableStateOf(false)
        private set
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
                    val result = try {
                        api.batteries(network)
                    } catch (_: IOException) {
                        null
                    } catch (_: JSONException) {
                        null
                    }
                    currentCoroutineContext().ensureActive()
                    batteryFeedCurrent = result?.available == true
                    if (batteryFeedCurrent) batteries = result
                    if (batteries == null && !batteryFeedCurrent) {
                        batteries = BatterySnapshot(emptyList(), emptyList(), false)
                    }
                    delay(30_000)
                }
            }
        }
        while (true) {
            refreshState(network)
            delay(12_000)
        }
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

    suspend fun valveRecovery(roomId: String) = api.valveRecovery(activeNetwork, roomId)

    suspend fun valveRecoveryAction(roomId: String, action: String) = api.valveRecoveryAction(activeNetwork, roomId, action)

    fun setHeating(roomId: String?, targetC: Double) {
        if (!current) return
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
