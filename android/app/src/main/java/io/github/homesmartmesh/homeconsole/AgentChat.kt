package io.github.homesmartmesh.homeconsole

import android.net.Network
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** The agents on Silent. The service is VectorMind/agent-runner, and its api.md describes the calls. */
internal val AgentNames = linkedMapOf("claude" to "Claude", "codex" to "Codex")

internal data class AgentLimit(val window: String, val left: Double)

internal data class AgentInfo(val model: String, val jobs: Int, val left: Double?, val limits: List<AgentLimit>)

internal data class AgentStatus(val auto: String, val agents: Map<String, AgentInfo>)

internal data class AgentTopic(val id: String, val title: String, val agent: String, val status: String, val updated: Long)

internal data class AgentMessage(
    val id: Int, val text: String, val agent: String, val status: String, val answer: String, val error: String,
    val steps: List<String>, val created: Long, val started: Long?, val finished: Long?,
) {
    val active get() = status == "queued" || status == "running"
}

internal data class AgentTalk(val id: String, val title: String, val messages: List<AgentMessage>)

internal class AgentRefused(message: String) : IOException(message)

internal fun windowName(minutes: Int): String = when {
    minutes <= 0 -> "Limit"
    minutes % 1440 == 0 -> "${minutes / 1440} days"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "$minutes min"
}

internal fun percentLeft(left: Double?) = if (left == null) "?" else "${left.roundToInt()}%"

/** What the picker shows: the agent that a started conversation keeps, or the choice for a new one. */
internal fun pickerLabel(status: AgentStatus?, choice: String, owner: String?): String {
    val name = owner ?: choice
    if (status == null) return AgentNames[name] ?: "Auto"
    if (name == "auto") return "Auto · " + AgentNames.entries.joinToString(" · ") { "${it.value} ${percentLeft(status.agents[it.key]?.left)}" }
    val info = status.agents[name]
    return listOfNotNull(AgentNames[name] ?: name, info?.model, info?.let { "${percentLeft(it.left)} left" }).joinToString(" · ")
}

internal class AgentApi(private val origin: URI) {
    suspend fun status(network: Network?): AgentStatus {
        val result = request(network, "status")
        val engines = result.getJSONObject("engines")
        return AgentStatus(result.getString("auto"), AgentNames.keys.filter(engines::has).associateWith { name ->
            val item = engines.getJSONObject(name)
            val model = item.getJSONObject("model")
            val limits = item.optJSONObject("report")?.optJSONArray("limits") ?: JSONArray()
            AgentInfo(
                "${model.getString("label")} ${model.getString("effort")}", item.getInt("jobs"),
                if (item.isNull("left")) null else item.getDouble("left"),
                List(limits.length()) {
                    val limit = limits.getJSONObject(it)
                    AgentLimit(windowName(limit.optInt("window_minutes")), limit.getDouble("remaining_percent"))
                },
            )
        })
    }

    suspend fun topics(network: Network?): List<AgentTopic> {
        val items = JSONArray(call(network, "conversations"))
        return List(items.length()) {
            val item = items.getJSONObject(it)
            AgentTopic(item.getString("id"), item.getString("title"), item.getString("engine"),
                item.getString("status"), item.getDouble("updated").toLong())
        }
    }

    suspend fun talk(network: Network?, id: String): AgentTalk {
        val result = request(network, "conversations/$id")
        val messages = result.getJSONArray("messages")
        return AgentTalk(id, result.getString("title"), List(messages.length()) { message(messages.getJSONObject(it)) })
    }

    /** Returns the id of the conversation. Inside a conversation the service keeps its agent. */
    suspend fun send(network: Network?, text: String, agent: String, conversation: String?): String =
        request(network, "messages", JSONObject().put("text", text).put("engine", if (conversation == null) agent else "auto")
            .put("conversation", conversation ?: JSONObject.NULL)).getString("conversation")

    suspend fun stop(network: Network?, message: Int) {
        request(network, "messages/$message/cancel", JSONObject())
    }

    private fun message(item: JSONObject): AgentMessage {
        val steps = item.getJSONArray("steps")
        fun time(key: String) = if (item.isNull(key)) null else item.getDouble(key).toLong()
        return AgentMessage(
            item.getInt("id"), item.getString("text"), item.getString("engine"), item.getString("status"),
            item.textOr("answer"), item.textOr("error"), List(steps.length()) { steps.getString(it) },
            item.getDouble("created").toLong(), time("started"), time("finished"),
        )
    }

    private fun JSONObject.textOr(key: String) = if (isNull(key)) "" else getString(key)

    private suspend fun request(network: Network?, route: String, body: JSONObject? = null) = JSONObject(call(network, route, body))

    private suspend fun call(network: Network?, route: String, body: JSONObject? = null): String =
        withContext(Dispatchers.IO) {
            val url = origin.resolve("/api/agents/v1/$route").toURL()
            val connection = (if (network == null) url.openConnection() else network.openConnection(url)) as HttpURLConnection
            try {
                connection.connectTimeout = 3_000
                connection.readTimeout = 10_000
                connection.instanceFollowRedirects = false
                if (body != null) {
                    connection.requestMethod = "POST"
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(body.toString().encodeToByteArray()) }
                }
                val status = connection.responseCode
                if (status !in 200..299) {
                    // The gateway answers without a text when the phone comes from outside the VPN.
                    val reason = connection.errorStream?.bufferedReader()?.use { it.readText() }
                        ?.let { runCatching { JSONObject(it).getString("error") }.getOrNull() }
                    throw AgentRefused(reason ?: when (status) {
                        404 -> "Turn on the VPN to use the agents"
                        502, 503, 504 -> "The agent service on Silent is not running"
                        else -> "Silent returned HTTP $status"
                    })
                }
                connection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                connection.disconnect()
            }
        }
}

/** The state of the Agents tab. It lives as long as the app, so a draft survives a change of tab. */
internal class AgentChat(private val api: AgentApi, private val scope: CoroutineScope, private val network: () -> Network?) {
    var status by mutableStateOf<AgentStatus?>(null)
        private set
    var topics by mutableStateOf<List<AgentTopic>>(emptyList())
        private set
    var talk by mutableStateOf<AgentTalk?>(null)
        private set
    /** Why the last refresh failed. */
    var offline by mutableStateOf<String?>(null)
        private set
    /** Why the last action failed. */
    var refused by mutableStateOf<String?>(null)
        private set
    var sending by mutableStateOf(false)
        private set
    var openId by mutableStateOf<String?>(null)
        private set
    var choice by mutableStateOf("auto")
    var draft by mutableStateOf("")
    private val changed = Channel<Unit>(Channel.CONFLATED)

    /** Refreshes while the tab is visible: every second during a job, otherwise every 15 seconds. */
    suspend fun watch() {
        while (true) {
            val working = refresh()
            withTimeoutOrNull(if (working) 1_000 else 15_000) { changed.receive() }
        }
    }

    private suspend fun refresh(): Boolean {
        val id = openId
        val before = talk?.takeIf { it.id == id }?.messages?.lastOrNull()?.active == true
        try {
            val found = id?.let { api.talk(network(), it) }
            if (openId == id) talk = found
            val working = found?.messages?.lastOrNull()?.active == true
            if (!working || !before) {
                status = api.status(network())
                topics = api.topics(network())
            }
            offline = null
            return working
        } catch (error: IOException) {
            offline = (error as? AgentRefused)?.message ?: "Silent is not reachable"
        } catch (_: JSONException) {
            offline = "Silent sent an unexpected answer"
        }
        return false
    }

    fun open(id: String?) {
        if (id != openId) talk = null
        openId = id
        refused = null
        changed.trySend(Unit)
    }

    fun send() {
        val text = draft.trim()
        if (text.isEmpty()) return
        val from = openId
        act {
            val id = api.send(network(), text, choice, from)
            if (draft.trim() == text) draft = ""
            if (openId == from) openId = id
        }
    }

    fun stop() {
        val message = talk?.messages?.lastOrNull()?.takeIf { it.active } ?: return
        act { api.stop(network(), message.id) }
    }

    private fun act(request: suspend () -> Unit) {
        if (sending) return
        sending = true
        refused = null
        scope.launch {
            try {
                request()
            } catch (error: IOException) {
                refused = (error as? AgentRefused)?.message ?: "No answer from Silent. Look in All before sending it again."
            } catch (_: JSONException) {
                refused = "Silent sent an unexpected answer"
            } finally {
                sending = false
                changed.trySend(Unit)
            }
        }
    }
}
