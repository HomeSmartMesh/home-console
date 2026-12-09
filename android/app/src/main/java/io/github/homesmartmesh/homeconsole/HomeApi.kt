package io.github.homesmartmesh.homeconsole

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal data class Reading(val value: Double?, val fresh: Boolean)

internal data class CommandOutcome(val requestId: String, val status: String)

internal data class HeatingSnapshot(
    val id: String,
    val room: Reading,
    val target: Reading,
    val minimum: Double,
    val maximum: Double,
    val step: Double,
    val writable: Boolean,
    val command: CommandOutcome?,
)

internal class ApiFailure(message: String) : IOException(message)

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

    suspend fun health() {
        request("health").getBoolean("brokerConnected")
    }

    suspend fun snapshot(): HeatingSnapshot {
        val heating = request("state").getJSONObject("heating")
        return HeatingSnapshot(
            id = heating.getString("id"),
            room = heating.reading("temperatureC"),
            target = heating.reading("targetC"),
            minimum = heating.getDouble("minC"),
            maximum = heating.getDouble("maxC"),
            step = heating.getDouble("stepC"),
            writable = heating.getBoolean("writable"),
            command = heating.optJSONObject("command")?.outcome(),
        )
    }

    suspend fun setTarget(requestId: String, zone: String, value: Double): CommandOutcome =
        request("commands", JSONObject()
            .put("requestId", requestId)
            .put("entityId", zone)
            .put("value", value)).outcome()

    private suspend fun request(route: String, body: JSONObject? = null): JSONObject =
        withContext(Dispatchers.IO) {
            val connection = (origin.resolve("/api/home/v1/$route").toURL()
                .openConnection() as HttpURLConnection).apply {
                connectTimeout = 3_000
                readTimeout = 4_000
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (body != null) {
                    val payload = body.toString().encodeToByteArray()
                    connection.requestMethod = "POST"
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.setFixedLengthStreamingMode(payload.size)
                    connection.outputStream.use { it.write(payload) }
                }
                val status = connection.responseCode
                if (status !in 200..299) {
                    val error = connection.errorStream?.bufferedReader()?.use { it.readText() }
                    val detail = error?.let {
                        runCatching { JSONObject(it).getString("error") }.getOrNull()
                    }
                    throw ApiFailure(detail ?: "Silent returned HTTP $status")
                }
                connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            } finally {
                connection.disconnect()
            }
        }
}

private fun JSONObject.reading(field: String): Reading {
    val reading = getJSONObject(field)
    return Reading(
        if (reading.isNull("value")) null else reading.getDouble("value"),
        reading.getBoolean("fresh"),
    )
}

private fun JSONObject.outcome() = CommandOutcome(getString("requestId"), getString("status"))
