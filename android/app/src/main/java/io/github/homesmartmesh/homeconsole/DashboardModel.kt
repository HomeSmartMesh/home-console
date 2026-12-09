package io.github.homesmartmesh.homeconsole

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import java.io.IOException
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

    suspend fun observeForeground() {
        refreshHealth()
        while (true) {
            refreshState()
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
    }

    private suspend fun refreshHealth() {
        try {
            api.health()
            markReachable()
        } catch (_: IOException) {
            currentCoroutineContext().ensureActive()
            reachable = false
        } catch (_: JSONException) {
            reachable = false
        }
    }

    private suspend fun refreshState() {
        try {
            snapshot = api.snapshot()
            markReachable()
            current = true
        } catch (_: IOException) {
            currentCoroutineContext().ensureActive()
            current = false
            refreshHealth()
        } catch (_: JSONException) {
            current = false
            refreshHealth()
        }
    }
}

private fun epochSeconds() = System.currentTimeMillis() / 1_000
