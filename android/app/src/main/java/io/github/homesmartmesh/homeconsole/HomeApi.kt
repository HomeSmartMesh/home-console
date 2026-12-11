package io.github.homesmartmesh.homeconsole

import android.net.Network
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.util.UUID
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

internal data class LightGroup(val id: String, val name: String, val lights: List<DeviceLight>)

internal data class LightRoom(
    val id: String,
    val name: String,
    val lights: List<DeviceLight>,
    val controllable: Boolean = true,
    val groups: List<LightGroup> = emptyList(),
    val on: Boolean? = lights.filter { it.available && it.on.fresh }.mapNotNull { it.on.value }
        .takeIf { it.isNotEmpty() }?.any { it },
)

internal data class HeatingRoom(
    val id: String,
    val name: String,
    val temperature: Reading<Double>,
    val target: Reading<Double>,
    val effectiveTarget: Reading<Double>?,
    val humidity: Reading<Double>,
    val valveDemand: Reading<Double>,
    val thermostat: Reading<Double>,
    val mode: Reading<String>,
    val control: HeatingRoomControl?,
)

internal data class HeatingPreset(val name: String, val targetC: Double)

internal data class HeatingRoomControl(
    val minC: Double, val maxC: Double, val stepC: Double, val presets: List<HeatingPreset>, val writable: Boolean,
)

internal data class HeatingAwayControl(val targetC: Double, val writable: Boolean)

internal data class ValveRecoveryStatus(
    val enabled: Boolean,
    val observerLive: Boolean,
    val bridgeHealthy: Boolean,
    val lastFrameAt: Long?,
    val lastReportAt: Long?,
    val lastDemandAt: Long?,
    val currentValveTarget: Double?,
    val canCheck: Boolean,
    val canReconfigure: Boolean,
    val lastResult: String,
)

internal data class SocketMeter(
    val id: String, val name: String, val room: String, val power: Reading<Double>,
    val on: Reading<Boolean>, val relayStatus: Reading<String>, val configured: Boolean,
    val controllable: Boolean = false, val writable: Boolean = false,
)

internal enum class SocketPeriod(val query: String, val label: String, val description: String) {
    Day("24h", "24 h", "Hourly peak watts"),
    Month("30d", "30 d", "Daily energy"),
    Year("365d", "365 d", "Monthly energy"),
}

internal data class EnergyTotal(val kWh: Double, val partial: Boolean)
internal data class MeterHistory(val day: EnergyTotal?, val month: EnergyTotal?, val trend: List<Double?>)
internal data class SocketHistory(
    val available: Boolean, val meters: Map<String, MeterHistory>, val end: Long? = null,
    val supportsPeriods: Boolean = false,
)
internal data class SocketEnergyBar(val start: Long, val kWh: Double?, val partial: Boolean)
internal data class SocketEnergyHistory(
    val available: Boolean, val total: EnergyTotal? = null, val bars: List<SocketEnergyBar> = emptyList(),
)

internal data class DashboardSnapshot(
    val rooms: List<HeatingRoom>,
    val outlets: List<DeviceLight>,
    val brokerConnected: Boolean?,
    val zigbee2MqttHealthy: Boolean?,
    val hueReachable: Boolean?,
    val lightingRooms: List<LightRoom>,
    val heatingAway: HeatingAwayControl?,
    val socketMeters: List<SocketMeter>?,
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
                val groups = room.optJSONArray("groups")?.let { groups ->
                    val members = lights.associateBy { it.id }
                    List(groups.length()) { index ->
                        val group = groups.getJSONObject(index)
                        val ids = group.getJSONArray("lightIds")
                        LightGroup(group.getString("id"), group.getString("name"),
                            (0 until ids.length()).mapNotNull { members[ids.getString(it)] })
                    }
                }.orEmpty()
                val parsed = LightRoom(room.getString("id"), room.getString("name"), lights,
                    controllable = room.optBoolean("controllable", true), groups = groups)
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
            socketMeters = snapshot.optJSONArray("socketMeters")?.let { meters ->
                List(meters.length()) { index ->
                    val meter = meters.getJSONObject(index)
                    SocketMeter(meter.getString("id"), meter.getString("name"), meter.getString("room"),
                        meter.reading("powerW") { getDouble("value") }, meter.reading("on") { getBoolean("value") },
                        meter.reading("relayStatus") { getString("value") }, meter.optBoolean("configured"),
                        meter.optBoolean("controllable"), meter.optBoolean("writable"))
                }
            },
            heatingAway = snapshot.optJSONObject("heatingAway")?.let {
                if (it.isNull("targetC")) null else HeatingAwayControl(it.getDouble("targetC"), it.optBoolean("writable"))
            },
        )
    }

    suspend fun socketHistory(network: Network?): SocketHistory {
        val result = request(network, "sockets/history")
        val entries = result.getJSONArray("meters")
        val meters = (0 until entries.length()).associate { index ->
            val item = entries.getJSONObject(index)
            val trend = item.optJSONArray("hourlyPeaksW") ?: item.getJSONArray("trendW")
            item.getString("id") to MeterHistory(
                item.energy("day"), item.energy("month"),
                List(trend.length()) { if (trend.isNull(it)) null else trend.getDouble(it) },
            )
        }
        val end = if (result.isNull("end")) null else result.getLong("end")
        return SocketHistory(result.optBoolean("available"), meters, end, result.optBoolean("energyPeriods"))
    }

    suspend fun socketEnergy(network: Network?, meter: String, period: SocketPeriod): SocketEnergyHistory {
        val id = android.net.Uri.encode(meter)
        val result = request(network, "sockets/history?period=${period.query}&id=$id")
        val bars = result.optJSONArray("energyBars")
        return SocketEnergyHistory(result.optBoolean("available"), result.energy("total"),
            List(bars?.length() ?: 0) { index ->
                val bar = requireNotNull(bars).getJSONObject(index)
                SocketEnergyBar(bar.getLong("start"),
                    if (bar.isNull("kWh")) null else bar.getDouble("kWh"), bar.optBoolean("partial"))
            })
    }

    suspend fun changeSocket(network: Network?, id: String, on: Boolean): Boolean {
        val body = JSONObject().put("id", id).put("on", on)
        val results = request(network, "sockets/commands", body).getJSONArray("results")
        val reply = results.optJSONObject(0)
        return reply?.optString("id") == id && reply.optString("status") == "confirmed"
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

    suspend fun setHeating(network: Network?, roomId: String?, targetC: Double): Map<String, String> {
        val body = JSONObject().put("requestId", UUID.randomUUID().toString())
        if (roomId == null) {
            body.put("scope", "away")
        } else {
            body.put("scope", "room").put("id", roomId).put("valueC", targetC)
        }
        val results = request(network, "heating/commands", body).getJSONArray("results")
        return (0 until results.length()).associate {
            val result = results.getJSONObject(it)
            result.getString("id") to result.getString("status")
        }
    }

    suspend fun valveRecovery(network: Network?, roomId: String): ValveRecoveryStatus {
        val result = request(network, "heating/recovery/$roomId")
        return ValveRecoveryStatus(
            result.optBoolean("enabled"), result.optBoolean("observerLive"), result.optBoolean("bridgeHealthy"),
            result.epochOrNull("lastFrameAt"), result.epochOrNull("lastReportAt"), result.epochOrNull("lastDemandAt"),
            if (result.isNull("currentValveTargetC")) null else result.getDouble("currentValveTargetC"),
            result.optBoolean("canCheck"), result.optBoolean("canReconfigure"), result.optString("lastResult"),
        )
    }

    suspend fun valveRecoveryAction(network: Network?, roomId: String, action: String): String =
        request(network, "heating/recovery", JSONObject().put("id", roomId).put("action", action)).getString("status")

    suspend fun batteries(network: Network?): BatterySnapshot {
        val result = request(network, "batteries")
        if (!result.getBoolean("available")) return BatterySnapshot(emptyList(), emptyList(), false)
        val rooms = result.getJSONArray("rooms")
        val devices = result.getJSONArray("devices")
        return BatterySnapshot(
            List(rooms.length()) { rooms.getString(it) },
            List(devices.length()) { index ->
                val item = devices.getJSONObject(index)
                BatteryDevice(
                    id = item.getString("id"),
                    name = item.getString("name"),
                    room = item.getString("room"),
                    model = item.getString("model"),
                    transport = item.getString("transport"),
                    type = item.getString("type"),
                    typeLabel = item.getString("typeLabel"),
                    cell = item.optString("cell").takeUnless { item.isNull("cell") },
                    cellCount = if (item.isNull("cellCount")) null else item.getInt("cellCount"),
                    cellEvidence = item.getString("cellEvidence"),
                    percent = item.reading("percent") { getDouble("value") },
                    voltage = item.reading("voltageV") { getDouble("value") },
                    lastSeen = item.epochOrNull("lastSeenAt"),
                    fresh = item.getBoolean("fresh"),
                )
            },
        )
    }

    private suspend fun request(network: Network?, route: String, body: JSONObject? = null): JSONObject =
        withContext(Dispatchers.IO) {
            val url = origin.resolve("/api/home/v1/$route").toURL()
            val connection = (if (network == null) url.openConnection() else network.openConnection(url))
                as HttpURLConnection
            connection.apply {
                connectTimeout = 3_000
                readTimeout = when {
                    route.startsWith("sockets/history") -> 19_000
                    body == null -> 4_000
                    route == "heating/commands" -> 38_000
                    else -> 28_000
                }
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

private fun JSONObject.epochOrNull(key: String) = if (isNull(key)) null else getDouble(key).toLong()

private fun JSONObject.room() = HeatingRoom(
    id = optString("id", "livingroom"),
    name = optString("name", "Living room"),
    temperature = reading("temperatureC") { getDouble("value") },
    target = reading("targetC") { getDouble("value") },
    effectiveTarget = optJSONObject("effectiveTargetC")?.let {
        reading("effectiveTargetC") { getDouble("value") }
    },
    humidity = reading("humidityPct") { getDouble("value") },
    valveDemand = reading("valveDemandPct") { getDouble("value") },
    thermostat = reading("thermostatC") { getDouble("value") },
    mode = reading("mode") { getString("value") },
    control = optJSONObject("control")?.let { control ->
        val presets = control.getJSONArray("presets")
        HeatingRoomControl(control.getDouble("minC"), control.getDouble("maxC"), control.getDouble("stepC"),
            List(presets.length()) { index ->
                val preset = presets.getJSONObject(index)
                HeatingPreset(preset.getString("name"), preset.getDouble("targetC"))
            }, control.optBoolean("writable"))
    },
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

private fun JSONObject.energy(field: String): EnergyTotal? =
    optJSONObject(field)?.let { EnergyTotal(it.getDouble("kWh"), it.optBoolean("partial")) }
