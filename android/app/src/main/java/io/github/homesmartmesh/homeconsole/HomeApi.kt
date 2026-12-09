package io.github.homesmartmesh.homeconsole

import android.net.Network
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal data class Reading<T>(
    val value: T?,
    val fresh: Boolean = false,
    val observedAt: Long? = null,
    val source: String? = null,
)

internal data class DeviceLight(val id: String, val name: String, val on: Reading<Boolean>)

internal data class DashboardSnapshot(
    val room: Reading<Double>,
    val target: Reading<Double>,
    val thermostat: Reading<Double>,
    val mode: Reading<String>,
    val outlets: List<DeviceLight>,
    val hueReachable: Boolean?,
    val hueLights: List<DeviceLight>,
)

internal class HomeApi(url: String) {
    val origin = URI(url)
    val requiresLanPermission = origin.host != "127.0.0.1"

    init {
        val localFixture = BuildConfig.DEBUG && origin.scheme == "http" &&
            origin.host == "127.0.0.1" && origin.port == 8077
        require(origin.scheme == "https" || localFixture) { "Silent requires an HTTPS origin" }
        require(origin.host != null && origin.userInfo == null && origin.query == null &&
            origin.fragment == null && origin.path in listOf("", "/")) { "Invalid Silent origin" }
    }

    suspend fun health(network: Network?) {
        request(network, "health").getBoolean("brokerConnected")
    }

    suspend fun snapshot(network: Network?): DashboardSnapshot {
        val snapshot = request(network, "state")
        val heating = snapshot.getJSONObject("heating")
        val hue = snapshot.optJSONObject("hue")
        return DashboardSnapshot(
            room = heating.reading("temperatureC") { getDouble("value") },
            target = heating.reading("targetC") { getDouble("value") },
            thermostat = heating.reading("thermostatC") { getDouble("value") },
            mode = heating.reading("mode") { getString("value") },
            outlets = snapshot.lights("outlets"),
            hueReachable = if (hue?.optBoolean("configured") == true) hue.getBoolean("reachable") else null,
            hueLights = hue?.lights("lights").orEmpty(),
        )
    }

    private suspend fun request(network: Network?, route: String): JSONObject =
        withContext(Dispatchers.IO) {
            val url = origin.resolve("/api/home/v1/$route").toURL()
            val connection = (if (network == null) url.openConnection() else network.openConnection(url))
                as HttpURLConnection
            connection.apply {
                connectTimeout = 3_000
                readTimeout = 4_000
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
            }
            try {
                val status = connection.responseCode
                if (status != 200) throw IOException("Silent returned HTTP $status")
                connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            } finally {
                connection.disconnect()
            }
        }
}

private fun <T> JSONObject.reading(field: String, value: JSONObject.() -> T): Reading<T> {
    val reading = optJSONObject(field) ?: return Reading(null)
    return Reading(
        value = if (reading.isNull("value")) null else reading.value(),
        fresh = reading.optBoolean("fresh"),
        observedAt = if (reading.isNull("observedAt")) null else reading.getDouble("observedAt").toLong(),
        source = reading.optString("timestampSource").takeIf { it.isNotEmpty() },
    )
}

private fun JSONObject.lights(field: String): List<DeviceLight> {
    val array = optJSONArray(field) ?: return emptyList()
    return List(array.length()) { index ->
        val item = array.getJSONObject(index)
        DeviceLight(item.getString("id"), item.getString("name"), item.reading("on") { getBoolean("value") })
    }
}
