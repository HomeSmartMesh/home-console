package io.github.homesmartmesh.homeconsole

import android.net.Network
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import java.io.IOException
import javax.net.ssl.SSLException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import org.json.JSONException

internal class DashboardModel : ViewModel() {
    val api = HomeApi(BuildConfig.HOME_API_ORIGIN)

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
        needsLan = true
        certificateError = false
        reachable = false
        current = false
    }

    suspend fun observeForeground(network: Network?) {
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
        current = false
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

    private suspend fun refreshState(network: Network?) {
        try {
            snapshot = api.snapshot(network)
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
