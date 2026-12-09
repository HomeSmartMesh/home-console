package io.github.homesmartmesh.homeconsole

import android.util.Base64
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal data class Reading<T>(val value: T?, val fresh: Boolean)

internal data class HomeSnapshot(
    val brokerConnected: Boolean,
    val light: Reading<Boolean>,
    val temperature: Reading<Double>,
    val target: Reading<Double>,
)

internal class HomeApi private constructor(
    private val origin: URI,
    private val authorization: String?,
) {
    private fun connect(route: String, accept: String): HttpURLConnection =
        (origin.resolve("/api/home/v1/$route").toURL().openConnection() as HttpURLConnection).apply {
            connectTimeout = 5_000
            readTimeout = 15_000
            instanceFollowRedirects = false
            setRequestProperty("Accept", accept)
            authorization?.let { setRequestProperty("Authorization", it) }
        }

    suspend fun snapshot(): HomeSnapshot = withContext(Dispatchers.IO) {
        val connection = connect("state", "application/json")
        try {
            checkResponse(connection)
            connection.inputStream.bufferedReader().use { parseSnapshot(it.readText()) }
        } finally {
            connection.disconnect()
        }
    }

    fun updates() = flow {
        val connection = connect("events", "text/event-stream")
        try {
            checkResponse(connection)
            if (connection.contentType?.substringBefore(';') != "text/event-stream") {
                throw IOException("Silent did not return an event stream")
            }
            val context = currentCoroutineContext()
            connection.inputStream.bufferedReader().use { reader ->
                val data = mutableListOf<String>()
                while (true) {
                    context.ensureActive()
                    val line = reader.readLine() ?: throw IOException("Event stream ended")
                    if (line.isEmpty() && data.isNotEmpty()) {
                        emit(parseSnapshot(data.joinToString("\n")))
                        data.clear()
                    } else if (line.startsWith("data:")) {
                        data.add(line.substringAfter("data:").removePrefix(" "))
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }.flowOn(Dispatchers.IO)

    private fun checkResponse(connection: HttpURLConnection) {
        when (val status = connection.responseCode) {
            200 -> Unit
            401, 403 -> throw IOException("Silent rejected the credentials ($status)")
            else -> throw IOException("Silent returned HTTP $status")
        }
    }

    companion object {
        fun create(url: String, username: String = "", password: String = ""): HomeApi {
            val origin = URI(url.trim())
            val loopbackFixture = BuildConfig.DEBUG && origin.scheme == "http" &&
                origin.host == "127.0.0.1" && origin.port == 8077
            require(origin.scheme == "https" || loopbackFixture) { "Enter an HTTPS origin for Silent" }
            require(origin.host != null && origin.userInfo == null && origin.query == null &&
                origin.fragment == null && origin.path in listOf("", "/")) { "Enter only the server origin" }
            require(':' !in username) { "The username cannot contain a colon" }
            val authorization = if (username.isEmpty() && password.isEmpty()) null else {
                "Basic " + Base64.encodeToString("$username:$password".toByteArray(), Base64.NO_WRAP)
            }
            return HomeApi(origin, authorization)
        }
    }
}

private fun parseSnapshot(body: String): HomeSnapshot {
    val json = JSONObject(body)
    val light = json.getJSONObject("light").getJSONObject("on")
    val heating = json.getJSONObject("heating")
    fun temperature(field: String): Reading<Double> {
        val value = heating.getJSONObject(field)
        return Reading(if (value.isNull("value")) null else value.getDouble("value"), value.getBoolean("fresh"))
    }
    return HomeSnapshot(
        brokerConnected = json.getBoolean("brokerConnected"),
        light = Reading(if (light.isNull("value")) null else light.getBoolean("value"), light.getBoolean("fresh")),
        temperature = temperature("temperatureC"),
        target = temperature("targetC"),
    )
}
