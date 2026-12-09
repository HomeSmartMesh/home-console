package io.github.homesmartmesh.homeconsole

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.util.UUID
import kotlin.math.abs
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONException

internal class HeatingModel : ViewModel() {
    val api = HomeApi(BuildConfig.HOME_API_ORIGIN)
    private val refresh = Channel<Unit>(Channel.CONFLATED)

    var reachable by mutableStateOf<Boolean?>(null)
        private set
    var snapshot by mutableStateOf<HeatingSnapshot?>(null)
        private set
    var current by mutableStateOf(false)
        private set
    private var draft by mutableStateOf<Double?>(null)
    private var sentCommand by mutableStateOf<CommandOutcome?>(null)
    var submitting by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    val selected: Double? get() = draft ?: snapshot?.target?.value
    val command: CommandOutcome? get() = sentCommand ?: snapshot?.command
    val pending: Boolean get() = command?.status == "pending"
    val canAdjust: Boolean get() = current && snapshot?.writable == true && !submitting && !pending
    val canApply: Boolean get() {
        val target = snapshot?.target?.value ?: return false
        val value = selected ?: return false
        return canAdjust && abs(target - value) > 0.0001
    }

    suspend fun observeForeground() {
        refreshHealth()
        while (true) {
            refreshState()
            withTimeoutOrNull(if (pending || submitting) 750L else 12_000L) { refresh.receive() }
        }
    }

    fun pause() {
        current = false
    }

    private suspend fun refreshHealth() {
        reachable = try {
            api.health()
            true
        } catch (_: IOException) {
            currentCoroutineContext().ensureActive()
            false
        } catch (_: JSONException) {
            false
        }
    }

    private suspend fun refreshState() {
        val commandAtStart = sentCommand
        try {
            val latest = api.snapshot()
            reachable = true
            snapshot = latest
            current = true
            if (sentCommand === commandAtStart) sentCommand = null
            if (draft != null && draft == latest.target.value) draft = null
        } catch (_: IOException) {
            currentCoroutineContext().ensureActive()
            current = false
            refreshHealth()
        } catch (_: JSONException) {
            current = false
            refreshHealth()
        }
    }

    fun adjust(direction: Int) {
        if (!canAdjust) return
        val settings = snapshot ?: return
        val start = selected ?: return
        draft = (start + direction * settings.step).coerceIn(settings.minimum, settings.maximum)
        error = null
    }

    fun applyTarget() {
        if (!canApply) return
        val zone = snapshot?.id ?: return
        val value = selected ?: return
        val requestId = UUID.randomUUID().toString()
        submitting = true
        error = null
        viewModelScope.launch {
            try {
                sentCommand = api.setTarget(requestId, zone, value)
                draft = null
            } catch (failure: ApiFailure) {
                error = failure.message
            } catch (_: IOException) {
                error = "Request outcome unknown. Check the reported target."
            } catch (_: JSONException) {
                error = "Silent returned an invalid command response."
            } finally {
                submitting = false
                refresh.trySend(Unit)
            }
        }
    }
}
