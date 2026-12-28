package io.github.homesmartmesh.homeconsole

import android.net.Network
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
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
    val retroLight: RetroFixture? = null,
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
    /** The make of valve. Mode "heat" is normal operation on a Shelly valve and boost on a Eurotronic one. */
    val valve: String = "eurotronic",
    val paused: Boolean = false,
    /** The target a paused valve returns to. A paused Eurotronic valve reports 5 °C as its target. */
    val resumeTarget: Double? = null,
    /** Temperature of the radiator metal. Null in a room without that sensor. */
    val radiator: Reading<Double>? = null,
) {
    /** The target to show and edit. */
    val shownTarget: Reading<Double>
        get() {
            val reported = effectiveTarget ?: target
            return if (paused && resumeTarget != null) reported.copy(value = resumeTarget) else reported
        }
}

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
    val radiatorHealth: RadiatorHealth? = null,
)

internal data class SocketMeter(
    val id: String, val name: String, val room: String, val power: Reading<Double>,
    val on: Reading<Boolean>, val relayStatus: Reading<String>, val configured: Boolean,
    val controllable: Boolean = false, val writable: Boolean = false,
)

internal enum class SocketPeriod(val query: String, val label: String, val description: String) {
    Day("24h", "24 h", "Power over 24 hours"),
    Month("30d", "30 d", "Daily energy"),
    Year("365d", "365 d", "Monthly energy"),
}

internal data class EnergyTotal(val kWh: Double, val partial: Boolean)
internal data class MeterHistory(val day: EnergyTotal?, val month: EnergyTotal?, val trend: List<Double?>)
internal data class SocketHistory(
    val available: Boolean, val meters: Map<String, MeterHistory>, val end: Long? = null,
    val supportsPeriods: Boolean = false, val supportsPowerDetail: Boolean = false,
)
/** Stored power readings over the last 24 h, unaveraged: [offsets] are seconds after [start]. */
internal data class SocketPowerDetail(
    val available: Boolean, val start: Long = 0, val end: Long = 0,
    val offsets: IntArray = IntArray(0), val watts: DoubleArray = DoubleArray(0),
)
internal data class SocketEnergyBar(val start: Long, val kWh: Double?, val partial: Boolean)
internal data class SocketEnergyHistory(
    val available: Boolean, val total: EnergyTotal? = null, val bars: List<SocketEnergyBar> = emptyList(),
)

internal data class RoomClimate(val temperature: Reading<Double>, val humidity: Reading<Double>)

internal data class MoonPhase(val illuminatedPct: Int, val waxing: Boolean, val date: String? = null)

internal data class TwilightTimes(val dawnAt: Long, val sunriseAt: Long, val duskEndsAt: Long)

internal data class OutdoorWeather(
    val temperatureC: Double,
    val humidityPct: Int,
    val weatherCode: Int,
    val daylight: Boolean,
    val observedAt: Long,
    val sunsetAt: Long?,
    val zone: String,
    val moonPhase: MoonPhase? = null,
    val twilight: TwilightTimes? = null,
)

internal enum class ApertureStatus { Open, Closed, Unknown }

internal data class WindowContact(
    val name: String, val closed: Reading<Boolean>, val openedAt: Long? = null, val silent: Boolean = false,
) {
    /**
     * Contacts report a change at once and otherwise about hourly, so the last state holds until the sensor has been
     * silent too long. An open window stays open until a report says otherwise.
     */
    val status: ApertureStatus
        get() = when {
            closed.value == false -> ApertureStatus.Open
            silent || closed.value == null -> ApertureStatus.Unknown
            else -> ApertureStatus.Closed
        }
}

internal fun apertureStatus(contacts: List<WindowContact>): ApertureStatus {
    val states = contacts.map { it.status }
    return when {
        ApertureStatus.Open in states -> ApertureStatus.Open
        states.isEmpty() || ApertureStatus.Unknown in states -> ApertureStatus.Unknown
        else -> ApertureStatus.Closed
    }
}

internal data class DashboardSnapshot(
    val rooms: List<HeatingRoom>,
    val outlets: List<DeviceLight>,
    val brokerConnected: Boolean?,
    val zigbee2MqttHealthy: Boolean?,
    val hueReachable: Boolean?,
    val lightingRooms: List<LightRoom>,
    val heatingAway: HeatingAwayControl?,
    val socketMeters: List<SocketMeter>?,
    val roomClimate: Map<String, RoomClimate> = emptyMap(),
    val outdoorWeather: OutdoorWeather? = null,
    val roomContacts: Map<String, List<WindowContact>> = emptyMap(),
    /** The newest app that Silent offers. */
    val app: AppRelease? = null,
    /** Warnings that nobody has opened yet. Null when Silent keeps no list of them. */
    val unreadWarnings: Int? = null,
) {
    val roomApertures: Map<String, ApertureStatus> = roomContacts.mapValues { apertureStatus(it.value) }
}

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
                val retro = room.optJSONObject("retroLight")?.let { fixture ->
                    val curve = fixture.optJSONObject("curve")?.let {
                        RetroCurve(it.getInt("master"), it.getInt("left"),
                            if (it.isNull("middle")) null else it.getInt("middle"), it.getInt("right"))
                    }
                    RetroFixture(fixture.getString("id"), fixture.optBoolean("available"),
                        fixture.optBoolean("writable"), curve)
                }
                val parsed = LightRoom(room.getString("id"), room.getString("name"), lights,
                    controllable = room.optBoolean("controllable", true), groups = groups, retroLight = retro)
                if (room.has("on")) parsed.copy(on = room.opt("on") as? Boolean) else parsed
            }
        } else {
            val knownLights = hue?.lights("lights").orEmpty() + outlets.filter { it.id == "poster" }
            if (knownLights.isEmpty()) emptyList() else listOf(LightRoom("lights", "House lights", knownLights))
        }
        return DashboardSnapshot(
            app = snapshot.optJSONObject("app")?.let { runCatching { appRelease(it) }.getOrNull() },
            unreadWarnings = (snapshot.opt("unreadWarnings") as? Number)?.toInt(),
            rooms = rooms,
            outlets = outlets,
            brokerConnected = snapshot.opt("brokerConnected") as? Boolean,
            zigbee2MqttHealthy = snapshot.opt("zigbee2mqttHealthy") as? Boolean,
            hueReachable = if (hue?.optBoolean("configured") == true) hue.getBoolean("reachable") else null,
            lightingRooms = lightingRooms,
            roomClimate = snapshot.optJSONArray("roomClimate")?.let { items ->
                (0 until items.length()).associate { index ->
                    val room = items.getJSONObject(index)
                    room.getString("id") to RoomClimate(
                        room.reading("temperatureC") { getDouble("value") },
                        room.reading("humidityPct") { getDouble("value") },
                    )
                }
            }.orEmpty(),
            roomContacts = snapshot.optJSONArray("roomApertures")?.let { rooms ->
                (0 until rooms.length()).associate { index ->
                    val room = rooms.getJSONObject(index)
                    val contacts = room.getJSONArray("contacts")
                    room.getString("id") to List(contacts.length()) {
                        val contact = contacts.getJSONObject(it)
                        WindowContact(contact.getString("name"), contact.reading("closed") { getBoolean("value") },
                            contact.epochOrNull("openedAt"), contact.optBoolean("silent"))
                    }
                }
            }.orEmpty(),
            outdoorWeather = snapshot.optJSONObject("outdoorWeather")?.let { weather ->
                OutdoorWeather(
                    weather.getDouble("temperatureC"), weather.getInt("humidityPct"),
                    weather.getInt("weatherCode"), weather.optBoolean("daylight"),
                    weather.getLong("observedAt"), weather.optLong("sunsetAt").takeIf { it > 0 },
                    weather.getString("zone"),
                    weather.optJSONObject("moonPhase")?.let { phase ->
                        phase.optInt("illuminatedPct", -1).takeIf { it in 0..100 }?.let {
                            MoonPhase(it, phase.optBoolean("waxing"), phase.optString("date").ifBlank { null })
                        }
                    },
                    weather.optJSONObject("twilight")?.let { times ->
                        val dawn = times.optLong("dawnAt")
                        val sunrise = times.optLong("sunriseAt")
                        val duskEnds = times.optLong("duskEndsAt")
                        if (dawn > 0 && sunrise > dawn && duskEnds > sunrise) TwilightTimes(dawn, sunrise, duskEnds)
                        else null
                    },
                )
            },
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

    suspend fun roomHistory(network: Network?, id: String): RoomHistory =
        RoomHistory.parse(request(network, "rooms/$id/history"))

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
        return SocketHistory(result.optBoolean("available"), meters, end, result.optBoolean("energyPeriods"),
            result.optBoolean("powerDetail"))
    }

    suspend fun socketPower(network: Network?, meter: String): SocketPowerDetail {
        val id = android.net.Uri.encode(meter)
        val result = request(network, "sockets/history?period=${SocketPeriod.Day.query}&id=$id")
        if (!result.optBoolean("available")) return SocketPowerDetail(false)
        val offsets = result.getJSONArray("offsets")
        val watts = result.getJSONArray("watts")
        require(offsets.length() == watts.length())
        return SocketPowerDetail(true, result.getLong("start"), result.getLong("end"),
            IntArray(offsets.length()) { offsets.getInt(it) }, DoubleArray(watts.length()) { watts.getDouble(it) })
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
        return heatingResults(network, body)
    }

    /** Heats the room although a window is open, or ends that override. Heat Cut keeps its own window state. */
    suspend fun setHeatingOverride(network: Network?, roomId: String, heat: Boolean): Map<String, String> =
        heatingResults(network, JSONObject().put("requestId", UUID.randomUUID().toString()).put("scope", "mode")
            .put("id", roomId).put("action", if (heat) "resume" else "pause"))

    private suspend fun heatingResults(network: Network?, body: JSONObject): Map<String, String> {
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
            result.optJSONObject("radiatorHealth")?.let(RadiatorHealth::parse),
        )
    }

    suspend fun valveRecoveryAction(network: Network?, roomId: String, action: String): String =
        request(network, "heating/recovery", JSONObject().put("id", roomId).put("action", action)).getString("status")

    suspend fun serviceDiagnostics(network: Network?): ServiceDiagnostics =
        ServiceDiagnostics.parse(request(network, "services"))

    suspend fun startParentScan(network: Network?) {
        request(network, "device-health/scan", JSONObject())
    }

    suspend fun startInterview(network: Network?, deviceId: String) {
        request(network, "device-health/interview", JSONObject().put("id", deviceId))
    }

    suspend fun startConfigure(network: Network?, deviceId: String) {
        request(network, "device-health/configure", JSONObject().put("id", deviceId))
    }

    suspend fun startJoin(network: Network?, routerId: String, deviceId: String?) {
        request(network, "device-health/join", JSONObject().put("router", routerId).apply {
            deviceId?.let { put("id", it) }
        })
    }

    suspend fun closeJoin(network: Network?) {
        request(network, "device-health/join/close", JSONObject())
    }

    suspend fun warnings(network: Network?): HomeWarnings = HomeWarnings.parse(request(network, "warnings"))

    suspend fun readWarnings(network: Network?, ids: List<Long>) {
        request(network, "warnings/read", JSONObject().put("ids", JSONArray(ids)))
    }

    suspend fun deviceHealth(network: Network?): DeviceHealthSnapshot {
        val result = request(network, "device-health")
        return DeviceHealthSnapshot(result.getString("bridge"), result.epochOrNull("parentMapAt"),
            result.textOrNull("parentScan"), result.optJSONObject("interview")?.let {
                InterviewRun(it.getString("id"), it.getString("status"), it.epochOrNull("startedAt"),
                    it.epochOrNull("finishedAt"), it.textOrNull("error"), it.intOrNull("clustersBefore"))
            }, result.optJSONObject("configure")?.let {
                ConfigureRun(it.getString("id"), it.getString("status"), it.epochOrNull("startedAt"),
                    it.epochOrNull("finishedAt"), it.textOrNull("error"))
            }, result.objects("devices").map { item ->
            val contact = item.optJSONObject("lastContactReport")
            val parent = item.optJSONObject("parent")
            DeviceHealthEntry(
                item.getString("id"), item.getString("name"), item.textOrNull("model"),
                item.textOrNull("room"), item.getString("status"), item.textOrNull("interview"),
                item.optInt("endpointCount"), item.epochOrNull("lastSeenAt"),
                contact?.epochOrNull("at"), contact?.optBoolean("closed"),
                item.textOrNull("type") == "EndDevice", parent?.textOrNull("name"),
                item.intOrNull("clusterCount"), item.intOrNull("expectedClusterCount"),
                item.intOrNull("linkQuality"),
                item.objects("fields").map { field ->
                    HealthField(
                        field.getString("name"), field.opt("value")?.takeUnless { it == JSONObject.NULL },
                        field.epochOrNull("at"), field.intOrNull("min"), field.intOrNull("max"),
                        field.intOrNull("poll"), field.optBoolean("onChange"), field.optBoolean("expected"),
                        field.optBoolean("late"), field.optBoolean("stale"),
                    )
                },
                item.optJSONObject("radiatorHealth")?.let(RadiatorHealth::parse),
                type = item.textOrNull("type"),
            )
        }, result.optJSONObject("join")?.let(JoinState::parse))
    }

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
                    attention = if (item.has("attention")) !item.isNull("attention") else null,
                    changes = item.objects("changes").map { change ->
                        val evidence = change.optJSONObject("evidence")
                        BatteryChange(
                            change.getString("id"), change.getString("date"), change.textOrNull("time"),
                            change.getString("zone"), change.getLong("effectiveAt"), change.getString("source"),
                            change.getString("status"), change.getJSONObject("cells").installedCells(),
                            evidence?.epochOrNull("fromAt"), evidence?.epochOrNull("toAt"),
                            evidence?.doubleOrNull("fromV"), evidence?.doubleOrNull("toV"),
                        )
                    },
                )
            },
            replacementHistory = result.optBoolean("replacementHistory"),
            presets = result.objects("presets").map { BatteryPreset(it.getString("id"), it.textOrNull("format"), it.installedCells()) },
        )
    }

    suspend fun batteryAction(network: Network?, body: JSONObject): String =
        request(network, "batteries/changes", body).getString("id")

    private suspend fun request(network: Network?, route: String, body: JSONObject? = null): JSONObject =
        withContext(Dispatchers.IO) {
            val url = origin.resolve("/api/home/v1/$route").toURL()
            val connection = (if (network == null) url.openConnection() else network.openConnection(url))
                as HttpURLConnection
            connection.apply {
                connectTimeout = 3_000
                readTimeout = when {
                    route.startsWith("sockets/history") || route.startsWith("rooms/") -> 19_000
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
                if (status != 200) {
                    if (route == "batteries/changes") {
                        val errorBody = connection.errorStream?.bufferedReader()?.use { it.readText() }
                        val message = errorBody?.let { runCatching { JSONObject(it).getString("error") }.getOrNull() }
                        throw IOException(message ?: "Silent returned HTTP $status")
                    }
                    throw IOException("Silent returned HTTP $status")
                }
                connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            } finally {
                connection.disconnect()
            }
        }
}

private fun JSONObject.epochOrNull(key: String) = if (isNull(key)) null else getDouble(key).toLong()

private fun JSONObject.textOrNull(key: String) = if (isNull(key)) null else getString(key)
private fun JSONObject.doubleOrNull(key: String) = if (isNull(key)) null else getDouble(key)
private fun JSONObject.intOrNull(key: String) = if (isNull(key)) null else getInt(key)
private fun JSONObject.objects(key: String): List<JSONObject> {
    val array = optJSONArray(key) ?: return emptyList()
    return List(array.length()) { array.getJSONObject(it) }
}

private fun JSONObject.installedCells() = InstalledCells(
    textOrNull("brand"), textOrNull("chemistry"),
    if (isNull("rechargeable")) null else getBoolean("rechargeable"), doubleOrNull("nominalV"),
    if (isNull("capacityMah")) null else getInt("capacityMah"),
)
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
    valve = optString("valve", "eurotronic"),
    paused = optBoolean("paused"),
    resumeTarget = if (isNull("resumeTargetC")) null else optDouble("resumeTargetC").takeIf { it.isFinite() },
    radiator = optJSONObject("radiatorC")?.let { reading("radiatorC") { getDouble("value") } },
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
