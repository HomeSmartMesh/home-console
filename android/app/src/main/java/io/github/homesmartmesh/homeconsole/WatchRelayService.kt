package io.github.homesmartmesh.homeconsole

import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class WatchRelayService : WearableListenerService() {
    private val requests = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val api by lazy { HomeApi(BuildConfig.HOME_API_ORIGIN, DeviceAccess.of(this)) }

    override fun onRequest(nodeId: String, path: String, request: ByteArray): Task<ByteArray>? {
        if (path != "/home-console/v1/office-main/state" || request.isNotEmpty()) return null

        val response = TaskCompletionSource<ByteArray>()
        requests.launch {
            Log.d("HomeConsoleWatch", "Office state requested")
            val state = try {
                readOfficeLight()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.d("HomeConsoleWatch", "Office state read failed: ${error.javaClass.simpleName}")
                "silent_unavailable"
            }
            Log.d("HomeConsoleWatch", "Office state request complete")
            response.trySetResult(state.encodeToByteArray())
        }.invokeOnCompletion { error ->
            if (error is Exception) response.trySetException(error)
        }
        return response.task
    }

    private suspend fun readOfficeLight(): String {
        val way = if (api.requiresLanPermission) {
            BuiltInTunnel.prepare("${api.origin.host}:${api.origin.port}")
            // The home Wi-Fi gets its chance first, and the built-in connection needs a moment more.
            withTimeoutOrNull(4_000) { homeWays(applicationContext, api).filterIsInstance<HomeState.Found>().first().way }
        } else {
            null
        }
        val light = api.snapshot(way).lightingRooms.firstOrNull { it.id == "office" }
            ?.lights?.firstOrNull { it.id == "hue:27" }
        val reading = light?.takeIf { it.available }?.on ?: return "unknown"
        val on = reading.value ?: return "unknown"
        return when {
            !reading.fresh -> "stale"
            on -> "on"
            else -> "off"
        }
    }

    override fun onDestroy() {
        requests.cancel()
        super.onDestroy()
    }
}
