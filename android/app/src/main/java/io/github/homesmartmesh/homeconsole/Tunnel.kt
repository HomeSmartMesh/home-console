package io.github.homesmartmesh.homeconsole

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.Authenticator
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.PasswordAuthentication
import java.net.UnknownHostException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import java.util.zip.ZipInputStream
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** What the app needs from a WireGuard profile. It ignores the DNS servers, and of the routes it only uses the one to Silent. */
internal data class TunnelProfile(
    val name: String, val privateKey: String, val address: String,
    val serverKey: String, val sharedKey: String?, val endpointHost: String, val endpointPort: Int,
) {
    /** WireGuard's own configuration protocol, with keys in hex. */
    fun settings(endpoint: InetAddress, gateway: String) = buildString {
        append("private_key=${hexKey(privateKey)}\n")
        append("public_key=${hexKey(serverKey)}\n")
        sharedKey?.let { append("preshared_key=${hexKey(it)}\n") }
        append("endpoint=${endpointText(endpoint)}\n")
        append("allowed_ip=$gateway/32\n")
    }

    fun move(endpoint: InetAddress) = "public_key=${hexKey(serverKey)}\nupdate_only=true\nendpoint=${endpointText(endpoint)}\n"

    private fun endpointText(address: InetAddress): String {
        val text = address.hostAddress.orEmpty().substringBefore('%')
        return if (address is Inet6Address) "[$text]:$endpointPort" else "$text:$endpointPort"
    }

    /** Never the keys, wherever this ends up. */
    override fun toString() = "TunnelProfile($name)"

    fun json(): String = JSONObject().put("name", name).put("privateKey", privateKey).put("address", address)
        .put("serverKey", serverKey).put("sharedKey", sharedKey ?: JSONObject.NULL)
        .put("endpointHost", endpointHost).put("endpointPort", endpointPort).toString()

    companion object {
        fun fromJson(text: String) = JSONObject(text).run {
            TunnelProfile(getString("name"), getString("privateKey"), getString("address"), getString("serverKey"),
                if (isNull("sharedKey")) null else getString("sharedKey"), getString("endpointHost"), getInt("endpointPort"))
        }
    }
}

/** The text says what is wrong with the file, never what is in it. */
internal class WrongProfile(message: String) : IOException(message)

private fun hexKey(text: String): String {
    val bytes = runCatching { Base64.getDecoder().decode(text) }.getOrNull()
    if (bytes?.size != 32) throw WrongProfile("A key in this profile is not valid.")
    return bytes.joinToString("") { "%02x".format(it) }
}

private val Ipv4 = Regex("[0-9]{1,3}(\\.[0-9]{1,3}){3}")

private fun ipv4(text: String): Long? = text.takeIf { it.matches(Ipv4) }?.split('.')?.map { it.toLong() }
    ?.takeIf { parts -> parts.all { it in 0..255 } }?.fold(0L) { all, part -> all * 256 + part }

private fun covers(range: String, host: Long): Boolean {
    val base = ipv4(range.substringBefore('/')) ?: return false
    val bits = range.substringAfter('/', "32").toIntOrNull()?.takeIf { it in 0..32 } ?: return false
    val hidden = 32 - bits
    return base shr hidden == host shr hidden
}

/** Reads a WireGuard profile that leads to [gateway]. */
internal fun tunnelProfile(name: String, text: String, gateway: String): TunnelProfile {
    val sections = mutableListOf<Pair<String, MutableMap<String, String>>>()
    text.removePrefix("\uFEFF").lineSequence().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.forEach { line ->
        if (line.startsWith("[")) sections += line.trim('[', ']', ' ').lowercase() to mutableMapOf()
        else sections.lastOrNull()?.second?.let { values ->
            val key = line.substringBefore('=').trim().lowercase()
            val value = line.substringAfter('=', "").trim()
            // Addresses and routes may be spread over several lines.
            values[key] = values[key]?.let { "$it,$value" } ?: value
        }
    }
    val own = sections.firstOrNull { it.first == "interface" }?.second ?: throw WrongProfile("This is not a WireGuard profile.")
    val privateKey = own["privatekey"] ?: throw WrongProfile("This profile has no private key.")
    val address = own["address"].orEmpty().split(',').map { it.trim().substringBefore('/') }.firstOrNull { ipv4(it) != null }
        ?: throw WrongProfile("This profile has no IPv4 address.")
    val host = ipv4(gateway) ?: throw WrongProfile("Silent has no fixed address in this build.")
    val peer = sections.filter { it.first == "peer" }.map { it.second }
        .firstOrNull { peer -> peer["allowedips"].orEmpty().split(',').any { covers(it.trim(), host) } }
        ?: throw WrongProfile("This profile does not lead to Silent.")
    val endpoint = peer["endpoint"] ?: throw WrongProfile("This profile does not say where home is.")
    val port = endpoint.substringAfterLast(':', "").toIntOrNull()?.takeIf { it in 1..65_535 }
        ?: throw WrongProfile("The address of home in this profile is not valid.")
    val serverKey = peer["publickey"] ?: throw WrongProfile("This profile has no public key.")
    val sharedKey = peer["presharedkey"]
    listOfNotNull(privateKey, serverKey, sharedKey).forEach(::hexKey)
    return TunnelProfile(name, privateKey, address, serverKey, sharedKey,
        endpoint.substringBeforeLast(':').trim('[', ']'), port)
}

private const val MaxProfileBytes = 64 * 1_024

private fun InputStream.text(): String {
    val bytes = readNBytes(MaxProfileBytes + 1)
    if (bytes.size > MaxProfileBytes) throw WrongProfile("This is not a WireGuard profile.")
    return bytes.decodeToString()
}

/** Reads one profile, or all that lead to Silent from the ZIP file that the WireGuard app exports. */
internal fun tunnelProfiles(name: String, input: InputStream, gateway: String): List<TunnelProfile> {
    val content = input.buffered()
    content.mark(4)
    val zip = content.read() == 'P'.code && content.read() == 'K'.code
    content.reset()
    if (!zip) return listOf(tunnelProfile(name.removeSuffix(".conf"), content.text(), gateway))
    val found = mutableListOf<TunnelProfile>()
    var problem: WrongProfile? = null
    val entries = ZipInputStream(content)
    while (true) {
        val entry = entries.nextEntry ?: break
        if (entry.isDirectory || !entry.name.endsWith(".conf")) continue
        try {
            found += tunnelProfile(entry.name.substringAfterLast('/').removeSuffix(".conf"), entries.text(), gateway)
        } catch (error: WrongProfile) {
            problem = error
        }
    }
    if (found.isEmpty()) throw problem ?: WrongProfile("This file has no WireGuard profile.")
    return found
}

/** Keeps the profile encrypted with a key that never leaves the phone's key store, and out of Android's backups. */
internal object TunnelProfiles {
    private const val Store = "AndroidKeyStore"
    private const val Alias = "tunnel-profile"
    private const val Transformation = "AES/GCM/NoPadding"
    private const val IvBytes = 12
    private val lock = Mutex()
    private val profile = MutableStateFlow<TunnelProfile?>(null)
    private var loaded = false

    private fun file(context: Context) = File(context.noBackupFilesDir, "tunnel-profile")

    fun watch(context: Context): Flow<TunnelProfile?> = flow {
        load(context)
        emitAll(profile)
    }

    private suspend fun load(context: Context) = lock.withLock {
        if (loaded) return@withLock
        profile.value = withContext(Dispatchers.IO) {
            val file = file(context)
            if (!TunnelNative.available || !file.exists()) return@withContext null
            // A profile that can't be read any more is as good as none. The owner adds it again.
            try {
                val data = file.readBytes()
                val cipher = Cipher.getInstance(Transformation)
                cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, IvBytes))
                TunnelProfile.fromJson(cipher.doFinal(data, IvBytes, data.size - IvBytes).decodeToString())
            } catch (_: GeneralSecurityException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            } catch (_: IOException) {
                null
            } catch (_: JSONException) {
                null
            }
        }
        loaded = true
    }

    suspend fun save(context: Context, chosen: TunnelProfile) = lock.withLock {
        withContext(Dispatchers.IO) {
            val cipher = Cipher.getInstance(Transformation)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val data = cipher.iv + cipher.doFinal(chosen.json().encodeToByteArray())
            val next = File(context.noBackupFilesDir, "tunnel-profile.new")
            next.writeBytes(data)
            if (!next.renameTo(file(context))) throw IOException("The phone could not store the profile.")
        }
        loaded = true
        profile.value = chosen
    }

    suspend fun remove(context: Context) = lock.withLock {
        withContext(Dispatchers.IO) { file(context).delete() }
        profile.value = null
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(Store).apply { load(null) }
        (store.getKey(Alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, Store).run {
            init(KeyGenParameterSpec.Builder(Alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build())
            generateKey()
        }
    }
}

/** The library from android/tunnel. A build without it, or a phone with another processor, works as before. */
internal object TunnelNative {
    val available = try {
        System.loadLibrary("hometunnel")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    }

    /** Returns the port and the password of the proxy, or "!" and the problem. */
    external fun start(settings: String, address: String, target: String): String
    external fun move(settings: String): Boolean
    external fun failing(): Boolean
    external fun stop()
}

/** The addresses to try, in order. The home's IPv4 address comes first, because the router is known to answer there. */
internal fun endpointOrder(found: List<InetAddress>) = found.sortedBy { if (it is Inet4Address) 0 else 1 }

/** Runs the app's own WireGuard connection, at most one, and only while something needs it. */
internal object BuiltInTunnel {
    /** An app update goes on for a while when the owner leaves the app. */
    var busy: () -> Boolean = { false }

    private const val Linger = 60_000L
    private const val Check = 5_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var running: TunnelProfile? = null
    @Volatile private var way: HomeWay.BuiltIn? = null
    private var care: Job? = null
    private var leaving: Job? = null
    private var users = 0
    @Volatile private var password = ""
    private var target = ""

    fun prepare(gateway: String) {
        target = gateway
        // Android's HTTP client gets the password of the proxy only this way. Other proxies get no answer.
        Authenticator.setDefault(object : Authenticator() {
            override fun getPasswordAuthentication(): PasswordAuthentication? =
                if (requestorType == RequestorType.PROXY && requestingPort == way?.port)
                    PasswordAuthentication("home", password.toCharArray()) else null
        })
    }

    @Synchronized
    fun enter() {
        users++
        leaving?.cancel()
    }

    @Synchronized
    fun leave() {
        if (--users > 0) return
        leaving?.cancel()
        leaving = scope.launch {
            delay(Linger)
            while (busy()) delay(Check)
            stop()
        }
    }

    /** Null when the name of the home can't be found. Called again after every change of network. */
    suspend fun start(profile: TunnelProfile): HomeWay.BuiltIn? = lock.withLock {
        withContext(Dispatchers.IO) {
            val addresses = resolve(profile)
            val known = way
            if (known != null && running == profile) {
                // The sockets belong to the network that was there before.
                addresses.firstOrNull()?.let { TunnelNative.move(profile.move(it)) }
                return@withContext known
            }
            val address = addresses.firstOrNull() ?: return@withContext null
            halt()
            val answer = TunnelNative.start(profile.settings(address, target.substringBeforeLast(':')), profile.address, target)
            if (answer.startsWith("!")) return@withContext null
            password = answer.substringAfter(' ')
            running = profile
            care = scope.launch { care(profile) }
            HomeWay.BuiltIn(answer.substringBefore(' ').toInt()).also { way = it }
        }
    }

    suspend fun stop() = withContext(Dispatchers.IO) { lock.withLock { halt() } }

    private fun halt() {
        care?.cancel()
        care = null
        if (way != null) TunnelNative.stop()
        way = null
        running = null
        password = ""
    }

    /** The internet address of the home can change, so this looks it up again while nothing answers. */
    private suspend fun care(profile: TunnelProfile) {
        var turn = 0
        while (true) {
            delay(Check)
            if (!TunnelNative.failing()) {
                turn = 0
                continue
            }
            val addresses = resolve(profile)
            if (addresses.isEmpty()) continue
            turn++
            lock.withLock { if (running == profile) TunnelNative.move(profile.move(addresses[turn % addresses.size])) }
            delay(Check * 2)
        }
    }

    private fun resolve(profile: TunnelProfile): List<InetAddress> = try {
        endpointOrder(InetAddress.getAllByName(profile.endpointHost).toList())
    } catch (_: UnknownHostException) {
        emptyList()
    } catch (_: SecurityException) {
        emptyList()
    }
}
