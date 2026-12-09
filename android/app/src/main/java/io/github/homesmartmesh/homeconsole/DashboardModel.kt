package io.github.homesmartmesh.homeconsole

import android.net.Network
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import javax.net.ssl.SSLException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONException

internal class DashboardModel : ViewModel() {
    val api = HomeApi(BuildConfig.HOME_API_ORIGIN)
    private val refreshLock = Mutex()
    private var activeNetwork: Network? = null

    var lightingPending by mutableStateOf<String?>(null)
        private set
    var lightingFeedback by mutableStateOf<String?>(null)
        private set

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

    suspend fun observeForeground(network: Network?) {
        activeNetwork = network
        needsLan = false
        current = false
        refreshHealth(network)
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
    }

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
            snapshot = state
            markReachable()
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
