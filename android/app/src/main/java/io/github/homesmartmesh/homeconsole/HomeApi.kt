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

internal data class DeviceLight(
    val id: String,
    val name: String,
    val on: Reading<Boolean>,
    val brightness: Reading<Int>,
    val power: Reading<Double>,
    val dimmable: Boolean,
    val writable: Boolean,
    val available: Boolean,
)

internal data class LightRoom(
    val id: String,
    val name: String,
    val lights: List<DeviceLight>,
    val controllable: Boolean = true,
    val on: Boolean? = lights.filter { it.available && it.on.fresh }.mapNotNull { it.on.value }
        .takeIf { it.isNotEmpty() }?.any { it },
)

internal data class HeatingRoom(
    val id: String,
    val name: String,
    val temperature: Reading<Double>,
    val target: Reading<Double>,
    val thermostat: Reading<Double>,
    val mode: Reading<String>,
)

internal data class DashboardSnapshot(
    val rooms: List<HeatingRoom>,
    val outlets: List<DeviceLight>,
    val brokerConnected: Boolean?,
    val zigbee2MqttHealthy: Boolean?,
    val hueReachable: Boolean?,
    val lightingRooms: List<LightRoom>,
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
        val heating = snapshot.optJSONArray("heatingRooms")
        val rooms = if (heating == null) listOf(snapshot.getJSONObject("heating").room()) else {
            List(heating.length()) { index -> heating.getJSONObject(index).room() }
        }
        val hue = snapshot.optJSONObject("hue")
        val outlets = snapshot.lights("outlets")
        val lighting = snapshot.optJSONArray("lightingRooms")
        val lightingRooms = if (lighting != null) {
            List(lighting.length()) { index ->
                val room = lighting.getJSONObject(index)
                val lights = room.lights("lights")
                val parsed = LightRoom(room.getString("id"), room.getString("name"), lights,
                    room.optBoolean("controllable", true))
                if (room.has("on")) parsed.copy(on = room.opt("on") as? Boolean) else parsed
            }
        } else {
            val knownLights = hue?.lights("lights").orEmpty() + outlets.filter { it.id == "poster" }
            if (knownLights.isEmpty()) emptyList() else listOf(LightRoom("lights", "House lights", knownLights))
        }
        return DashboardSnapshot(
            rooms = rooms,
            outlets = outlets,
            brokerConnected = snapshot.opt("brokerConnected") as? Boolean,
            zigbee2MqttHealthy = snapshot.opt("zigbee2mqttHealthy") as? Boolean,
            hueReachable = if (hue?.optBoolean("configured") == true) hue.getBoolean("reachable") else null,
            lightingRooms = lightingRooms,
        )
    }

    suspend fun changeLighting(
        network: Network?, scope: String, id: String, field: String, value: Any,
    ): Pair<Int, Int> {
        val body = JSONObject().put("scope", scope).put("id", id).put("field", field).put("value", value)
        val results = request(network, "lighting/commands", body).getJSONArray("results")
        val unconfirmed = (0 until results.length()).count {
            results.getJSONObject(it).getString("status") != "confirmed"
        }
        return unconfirmed to results.length()
    }

    private suspend fun request(network: Network?, route: String, body: JSONObject? = null): JSONObject =
        withContext(Dispatchers.IO) {
            val url = origin.resolve("/api/home/v1/$route").toURL()
            val connection = (if (network == null) url.openConnection() else network.openConnection(url))
                as HttpURLConnection
            connection.apply {
                connectTimeout = 3_000
                readTimeout = if (body == null) 4_000 else 28_000
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (body != null) {
                    connection.requestMethod = "POST"
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    val payload = body.toString().encodeToByteArray()
                    connection.setFixedLengthStreamingMode(payload.size)
                    connection.outputStream.use { it.write(payload) }
                }
                val status = connection.responseCode
                if (status != 200) throw IOException("Silent returned HTTP $status")
                connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            } finally {
                connection.disconnect()
            }
        }
}

private fun JSONObject.room() = HeatingRoom(
    id = optString("id", "livingroom"),
    name = optString("name", "Living room"),
    temperature = reading("temperatureC") { getDouble("value") },
    target = reading("targetC") { getDouble("value") },
    thermostat = reading("thermostatC") { getDouble("value") },
    mode = reading("mode") { getString("value") },
)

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
        DeviceLight(
            id = item.getString("id"),
            name = item.getString("name"),
            on = item.reading("on") { getBoolean("value") },
            brightness = item.reading("brightness") { getInt("value") },
            power = item.reading("powerW") { getDouble("value") },
            dimmable = item.optBoolean("dimmable"),
            writable = item.optBoolean("writable"),
            available = item.optBoolean("available", item.optJSONObject("on")?.optBoolean("fresh") == true),
        )
    }
}
