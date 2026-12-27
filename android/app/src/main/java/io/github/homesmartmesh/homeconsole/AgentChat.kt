package io.github.homesmartmesh.homeconsole

import android.net.Network
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.GeneralSecurityException
import java.security.ProviderException
import java.util.Base64
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** The agents on Silent. The service is VectorMind/agent-runner, and its api.md describes the calls. */
internal val AgentNames = linkedMapOf("claude" to "Claude", "codex" to "Codex")

private const val SignInPurpose = "agent-runner sign-in v1"

internal data class AgentLimit(val window: String, val left: Double)

internal data class AgentInfo(val model: String, val jobs: Int, val left: Double?, val limits: List<AgentLimit>)

internal data class AgentStatus(val auto: String, val agents: Map<String, AgentInfo>)

internal data class AgentTopic(val id: String, val title: String, val agent: String, val status: String, val updated: Long) {
    val active get() = status == "queued" || status == "running"
}

internal data class AgentMessage(
    val id: Int, val text: String, val agent: String, val status: String, val answer: String, val error: String,
    val steps: List<String>, val created: Long, val started: Long?, val finished: Long?,
) {
    val active get() = status == "queued" || status == "running"
}

internal data class AgentTalk(val id: String, val title: String, val messages: List<AgentMessage>)

internal class AgentRefused(message: String, val status: Int = 0) : IOException(message)

/** The owner has not approved this phone on Silent yet. */
internal class NotApproved(val code: String) : IOException("This phone is not approved")

internal fun windowName(minutes: Int): String = when {
    minutes <= 0 -> "Limit"
    minutes % 1440 == 0 -> "${minutes / 1440} days"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "$minutes min"
}

internal fun percentLeft(left: Double?) = if (left == null) "?" else "${left.roundToInt()}%"

private val ShellWrapper = Regex("""^(?:/\S*/)?(?:ba|z)?sh -l?c (['"])([\s\S]*?)\1?$""")

/** One progress step as a short line: the agent's own sentence, or what it runs, reads or edits. */
internal fun readableStep(step: String): String {
    val line = { text: String -> text.trim().lineSequence().firstOrNull().orEmpty() }
    val detail = step.substringAfter(": ", "").trim()
    if (detail.isEmpty()) return line(step)
    val files = { detail.split(", ").joinToString(", ") { it.trimEnd('/').substringAfterLast('/') } }
    return when (step.substringBefore(": ")) {
        // Claude names most commands with a sentence of its own.
        "Bash", "Run" -> if (detail[0].isUpperCase()) line(detail) else "Run " + line(ShellWrapper.find(detail)?.groupValues?.get(2) ?: detail)
        "Read" -> "Read " + files()
        "Edit", "MultiEdit", "Write" -> "Edit " + files()
        "Grep", "Glob" -> "Search for " + line(detail)
        else -> line(step)
    }
}

internal fun jobTime(seconds: Long): String = when {
    seconds < 60 -> "$seconds s"
    seconds < 3600 -> "${seconds / 60} min"
    else -> "${seconds / 3600} h ${seconds % 3600 / 60} min"
}

/** Which finished chats the owner has opened, kept on the phone. Chats from before the first start count as read. */
internal class ReadChats(saved: String?, private val save: (String) -> Unit) {
    private var since by mutableStateOf<Long?>(null)
    private var read by mutableStateOf<Map<String, Long>>(emptyMap())

    init {
        // The first line is the start time, then one chat per line with the time of the answer that was read.
        val lines = saved?.lines().orEmpty()
        since = lines.firstOrNull()?.toLongOrNull()
        read = lines.drop(1).mapNotNull { line -> line.substringAfter(' ').toLongOrNull()?.let { line.substringBefore(' ') to it } }.toMap()
    }

    fun start(topics: List<AgentTopic>) {
        if (since != null) return
        since = topics.maxOfOrNull { it.updated } ?: 0
        store()
    }

    fun isNew(topic: AgentTopic): Boolean =
        (topic.status == "done" || topic.status == "failed") && topic.updated > (read[topic.id] ?: since ?: Long.MAX_VALUE)

    fun mark(topic: AgentTopic, topics: List<AgentTopic>) {
        if (read[topic.id] == topic.updated) return
        val listed = topics.mapTo(HashSet()) { it.id }
        read = read.filterKeys(listed::contains) + (topic.id to topic.updated)
        store()
    }

    private fun store() = save((listOf("$since") + read.map { "${it.key} ${it.value}" }).joinToString("\n"))
}

internal class AgentApi(private val origin: URI, private val key: DeviceKey, private val model: String) {
    private var session: String? = null
    private val signingIn = Mutex()

    /** The phone proves with a signature that it holds an approved key, and gets a session for an hour. */
    private suspend fun signIn(network: Network?, expired: String?): String = signingIn.withLock {
        session?.takeIf { it != expired }?.let { return it }
        try {
            val public = withContext(Dispatchers.IO) { key.public() }
            val hello = JSONObject(exchange(network, "devices/hello", JSONObject()
                .put("key", Base64.getEncoder().encodeToString(public)).put("model", model), null))
            if (!hello.getBoolean("approved")) throw NotApproved(deviceCode(public))
            val nonce = hello.getString("nonce")
            val signature = withContext(Dispatchers.IO) { key.sign("$SignInPurpose\n$nonce".encodeToByteArray()) }
            JSONObject(exchange(network, "devices/login", JSONObject()
                .put("nonce", nonce).put("signature", Base64.getEncoder().encodeToString(signature)), null))
                .getString("session").also { session = it }
        } catch (error: GeneralSecurityException) {
            throw AgentRefused("The key store of this phone failed: ${error.message}")
        } catch (error: ProviderException) {
            throw AgentRefused("The key store of this phone failed: ${error.message}")
        }
    }

    private suspend fun call(network: Network?, route: String, body: JSONObject? = null): String {
        val used = session ?: signIn(network, null)
        return try {
            exchange(network, route, body, used)
        } catch (error: AgentRefused) {
            // A session ends after an hour and when the service restarts. Silent did nothing with a refused call.
            if (error.status != 401) throw error
            exchange(network, route, body, signIn(network, used))
        }
    }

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

    /** Tells Silent where Firebase reaches this phone. */
    suspend fun register(network: Network?, token: String) {
        request(network, "devices/push", JSONObject().put("token", token))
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

    private suspend fun exchange(network: Network?, route: String, body: JSONObject?, session: String?): String =
        withContext(Dispatchers.IO) {
            val url = origin.resolve("/api/agents/v1/$route").toURL()
            val connection = (if (network == null) url.openConnection() else network.openConnection(url)) as HttpURLConnection
            try {
                connection.connectTimeout = 3_000
                connection.readTimeout = 10_000
                connection.instanceFollowRedirects = false
                if (session != null) connection.setRequestProperty("Authorization", "Bearer $session")
                if (body != null) {
                    connection.requestMethod = "POST"
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(body.toString().encodeToByteArray()) }
                }
                val status = connection.responseCode
                if (status !in 200..299) {
                    // The gateway answers without a text when the phone is neither at home nor on the VPN.
                    val reason = connection.errorStream?.bufferedReader()?.use { it.readText() }
                        ?.let { runCatching { JSONObject(it).getString("error") }.getOrNull() }
                    throw AgentRefused(reason ?: when (status) {
                        404 -> "The agents answer only on home Wi-Fi or over the VPN"
                        502, 503, 504 -> "The agent service on Silent is not running"
                        else -> "Silent returned HTTP $status"
                    }, status)
                }
                connection.inputStream.bufferedReader().use { it.readText() }
            } finally {
                connection.disconnect()
            }
        }
}

/** The state of the Agents tab. It lives as long as the app, so a draft survives a change of tab. */
internal class AgentChat(
    private val api: AgentApi, private val scope: CoroutineScope, val read: ReadChats, private val notices: Notices, private val network: () -> Network?,
) {
    /** What the phone does for notifications about answers. */
    internal interface Notices {
        suspend fun token(): String?
        /** The owner has the answer of this chat on the screen. */
        fun seen(chat: String)
    }

    /** A chat fills the window, a new one or [openId]. Otherwise the tab shows its landing page. */
    var chatting by mutableStateOf(false)
        private set
    /** The last message of each working chat, for the landing page. */
    var progress by mutableStateOf<Map<String, AgentMessage>>(emptyMap())
        private set
    var status by mutableStateOf<AgentStatus?>(null)
        private set
    var topics by mutableStateOf<List<AgentTopic>>(emptyList())
        private set
    var talk by mutableStateOf<AgentTalk?>(null)
        private set
    /** The code to approve on Silent, while this phone is not approved. */
    var approval by mutableStateOf<String?>(null)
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
    private var visit = 0
    private var registered = false
    private val drafts = HashMap<String?, String>()
    private val changed = Channel<Unit>(Channel.CONFLATED)

    /** Refreshes while the tab is visible: every 1 to 2 seconds during a job on the page, otherwise every 15 seconds. */
    suspend fun watch() {
        while (true) {
            val pause = refresh()
            withTimeoutOrNull(pause) { changed.receive() }
        }
    }

    private suspend fun refresh(): Long {
        val id = openId
        val before = talk?.takeIf { it.id == id }?.messages?.lastOrNull()?.active == true
        try {
            val found = id?.let { api.talk(network(), it) }
            if (openId == id) talk = found
            val working = found?.messages?.lastOrNull()?.active == true
            if (!working || !before) {
                val list = api.topics(network())
                approval = null
                topics = list
                read.start(list)
                if (found != null && !working && openId == id) list.find { it.id == id }?.let {
                    read.mark(it, list)
                    notices.seen(id)
                }
                val busy = list.filter { it.active }
                if (!chatting) {
                    progress = busy.take(3).mapNotNull { topic ->
                        api.talk(network(), topic.id).messages.lastOrNull()?.let { topic.id to it }
                    }.toMap()
                }
                status = api.status(network())
                offline = null
                register()
                return if (working) 1_000 else if (busy.isNotEmpty() && !chatting) 2_000 else 15_000
            }
            offline = null
            return 1_000
        } catch (error: NotApproved) {
            approval = error.code
            registered = false
            if (chatting) close()
            offline = null
            return 4_000
        } catch (error: IOException) {
            offline = (error as? AgentRefused)?.message ?: "Silent is not reachable"
        } catch (_: JSONException) {
            offline = "Silent sent an unexpected answer"
        }
        return 15_000
    }

    /** Once per start of the app, because Firebase may have changed the token. */
    private fun register() {
        if (registered) return
        registered = true
        scope.launch {
            try {
                notices.token()?.let { api.register(network(), it) }
            } catch (_: IOException) {
                registered = false
            } catch (_: JSONException) {
                registered = false
            }
        }
    }

    /** The phone has no way to Silent, so nothing refreshes. */
    fun waitForHome() {
        offline = "Connect to home Wi-Fi or the VPN to reach the agents"
    }

    /** Opens a chat over the full window, or a new one without [id]. */
    fun open(id: String?) = show(id, true)

    /** Back to the landing page. A running job continues on Silent. */
    fun close() = show(null, false)

    private fun show(id: String?, chat: Boolean) {
        if (id != openId) talk = null
        drafts[openId] = draft
        draft = drafts[id].orEmpty()
        openId = id
        chatting = chat
        visit++
        refused = null
        changed.trySend(Unit)
    }

    fun send() {
        val text = draft.trim()
        if (text.isEmpty()) return
        val from = openId
        val here = visit
        act {
            val id = api.send(network(), text, choice, from)
            if (drafts[from]?.trim() == text) drafts.remove(from)
            if (visit == here) {
                if (draft.trim() == text) draft = ""
                openId = id
            }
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
                refused = (error as? AgentRefused ?: error as? NotApproved)?.message ?: "No answer from Silent. Look in the list of chats before sending it again."
            } catch (_: JSONException) {
                refused = "Silent sent an unexpected answer"
            } finally {
                sending = false
                changed.trySend(Unit)
            }
        }
    }
}
