package io.github.homesmartmesh.homeconsole

import android.content.Context
import android.os.Build
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.GeneralSecurityException
import java.security.ProviderException
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

private const val SignInPurpose = "agent-runner sign-in v1"

/** Silent refused a request, with its reason. */
internal class SilentRefused(message: String, val status: Int = 0) : IOException(message)

/** The owner has not approved this phone on Silent yet. */
internal class NotApproved(val code: String) : IOException("This phone is not approved")

/** What Silent lets this phone do. Silent enforces it, and the app only follows. */
internal sealed interface Access {
    /** Not asked yet since the app was installed. */
    data object Unknown : Access
    data class Waiting(val code: String) : Access
    data class Refused(val reason: String) : Access
    data class Granted(val role: String, val parts: Set<String>) : Access

    fun may(part: String) = this is Granted && part in parts

    companion object {
        const val Home = "home"
        const val Agents = "agents"
        const val Notifications = "notifications"

        /** The role and its parts, as kept on the phone for the next start. */
        fun restore(saved: String?): Access {
            val words = saved.orEmpty().split(' ').filter(String::isNotEmpty)
            return if (words.isEmpty()) Unknown else Granted(words.first(), words.drop(1).toSet())
        }

        fun save(access: Access): String? = (access as? Granted)?.let { (listOf(it.role) + it.parts).joinToString(" ") }
    }
}

/**
 * Signs this phone in to Silent with the key from its secure hardware. All requests of the app share one session.
 * [ask] sends a request without a session, so that the steps can be tested without a server.
 */
internal class DeviceAccess(
    private val key: DeviceKey, private val model: String, saved: String?, private val keep: (String?) -> Unit,
    private val ask: suspend (HomeWay?, String, JSONObject) -> JSONObject,
) {
    private val known = MutableStateFlow(Access.restore(saved))
    val state: StateFlow<Access> = known
    private var session: String? = null
    private val signingIn = Mutex()

    /** Runs [send] with a session. A 401 means that it has ended and that Silent did nothing, so it signs in again once. */
    suspend fun <T> signedIn(way: HomeWay?, send: suspend (String) -> T): T {
        val used = session(way, null)
        return try {
            send(used)
        } catch (error: SilentRefused) {
            if (error.status != 401) throw error
            send(session(way, used))
        }
    }

    /** A session that isn't [expired]. */
    suspend fun session(way: HomeWay?, expired: String?): String = signingIn.withLock {
        session?.takeIf { it != expired }?.let { return it }
        session = null
        try {
            signIn(way)
        } catch (error: NotApproved) {
            change(Access.Waiting(error.code))
            throw error
        } catch (error: SilentRefused) {
            // 400 is an answer about this key. Anything else can be a passing problem.
            if (error.status == 400) change(Access.Refused(error.message.orEmpty()))
            throw error
        } catch (error: GeneralSecurityException) {
            throw keyFailed(error)
        } catch (error: ProviderException) {
            throw keyFailed(error)
        }
    }

    private fun keyFailed(error: Exception): SilentRefused {
        val refused = SilentRefused("The secure hardware of this phone failed: ${error.message}")
        if (known.value !is Access.Granted) change(Access.Refused(refused.message.orEmpty()))
        return refused
    }

    private suspend fun signIn(way: HomeWay?): String {
        var public = withContext(Dispatchers.IO) { key.public() }
        var hello = public?.let { hello(way, it) }
        if (hello == null || hello.optBoolean("proof")) {
            // The certificates have to answer a fresh number, so each proof needs a new key.
            val challenge = ask(way, "devices/challenge", JSONObject()).getString("challenge")
            val chain = withContext(Dispatchers.IO) { key.make(Base64.getDecoder().decode(challenge)) }
            public = withContext(Dispatchers.IO) { key.public() } ?: throw GeneralSecurityException("no key")
            hello = hello(way, public, JSONObject().put("challenge", challenge)
                .put("certificates", org.json.JSONArray(chain.map(::base64))))
        }
        if (!hello.getBoolean("approved")) throw NotApproved(deviceCode(public!!))
        val nonce = hello.getString("nonce")
        val signature = withContext(Dispatchers.IO) { key.sign("$SignInPurpose\n$nonce".encodeToByteArray()) }
        val reply = ask(way, "devices/login", JSONObject().put("nonce", nonce).put("signature", base64(signature)))
        val parts = reply.getJSONArray("parts")
        change(Access.Granted(reply.getString("role"), List(parts.length()) { parts.getString(it) }.toSet()))
        return reply.getString("session").also { session = it }
    }

    private suspend fun hello(way: HomeWay?, public: ByteArray, body: JSONObject = JSONObject()) =
        ask(way, "devices/hello", body.put("key", base64(public)).put("model", model))

    private fun change(access: Access) {
        if (known.value == access) return
        known.value = access
        keep(Access.save(access))
    }

    private fun base64(data: ByteArray) = Base64.getEncoder().encodeToString(data)

    companion object {
        @Volatile private var shared: DeviceAccess? = null

        /** The one of this process, for the app and for the watch. */
        fun of(context: Context): DeviceAccess = shared ?: synchronized(this) {
            shared ?: context.applicationContext.getSharedPreferences("access", Context.MODE_PRIVATE).let { settings ->
                DeviceAccess(PhoneKey, "${Build.MANUFACTURER} ${Build.MODEL}", settings.getString("granted", null),
                    { settings.edit().putString("granted", it).apply() }) { way, route, body ->
                    // Silent may first have to ask Google for its list of revoked certificates.
                    JSONObject(exchange(URI(BuildConfig.HOME_API_ORIGIN), way, "/api/home/v1/$route", body, null, 15_000))
                }.also { shared = it }
            }
        }
    }
}

/** One request to Silent. Everything but success is a [SilentRefused] or another IOException. */
internal suspend fun exchange(
    origin: URI, way: HomeWay?, path: String, body: JSONObject?, session: String?, patience: Int,
): String = withContext(Dispatchers.IO) {
    val url = origin.resolve(path).toURL()
    val connection = way?.open(url) ?: url.openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 3_000
        connection.readTimeout = patience
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("Accept", "application/json")
        if (session != null) connection.setRequestProperty("Authorization", "Bearer $session")
        if (body != null) {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            val payload = body.toString().encodeToByteArray()
            connection.setFixedLengthStreamingMode(payload.size)
            connection.outputStream.use { it.write(payload) }
        }
        val status = connection.responseCode
        if (status !in 200..299) {
            // The gateway answers without a text when the phone is neither at home nor on the VPN.
            val reason = connection.errorStream?.bufferedReader()?.use { it.readText() }
                ?.let { try { JSONObject(it).getString("error") } catch (_: JSONException) { null } }
            throw SilentRefused(reason ?: when (status) {
                404 -> "Silent answers only on home Wi-Fi or over the VPN"
                502, 503, 504 -> "The service on Silent is not running"
                else -> "Silent returned HTTP $status"
            }, status)
        }
        connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}
