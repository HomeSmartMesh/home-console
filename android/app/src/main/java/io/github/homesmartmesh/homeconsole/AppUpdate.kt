package io.github.homesmartmesh.homeconsole

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageInstaller
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.text.DateFormat
import java.util.Date
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

private const val MaxApkBytes = 200_000_000L
private const val DownloadTries = 5

/** What the build on Silent offers. */
internal data class AppRelease(val code: Int, val name: String, val file: String, val size: Long, val sha256: String)

/** Reads what Silent sends with every state. Content that doesn't fit is an error, so that it never leads to an install. */
internal fun appRelease(item: JSONObject): AppRelease {
    val release = AppRelease(item.getInt("versionCode"), item.getString("versionName"), item.getString("file"),
        item.getLong("size"), item.getString("sha256"))
    if (!release.file.matches(Regex("HomeApp-[0-9]+\\.apk")) || !release.sha256.matches(Regex("[0-9a-f]{64}")) ||
        release.size !in 1..MaxApkBytes) throw JSONException("Unexpected release")
    return release
}

/** The bytes that arrived don't belong to the announced APK. Trying again doesn't help. */
internal class WrongDownload(message: String) : IOException(message)

/**
 * Copies the APK and fails unless it has exactly the announced size and hash. [open] gives the content from an offset.
 * After a dropout the copy goes on where it stopped. It gives up after [tries] attempts in a row without new bytes.
 */
internal fun copyChecked(
    output: OutputStream, release: AppRelease, tries: Int = DownloadTries, pause: () -> Unit = {},
    progress: (Long) -> Unit = {}, open: (Long, (InputStream) -> Unit) -> Unit,
) {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1_024)
    var total = 0L
    var failures = 0
    while (total < release.size) {
        val before = total
        val problem = try {
            open(total) { input ->
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (total + count > release.size) throw WrongDownload("The download is larger than announced.")
                    digest.update(buffer, 0, count)
                    output.write(buffer, 0, count)
                    total += count
                    progress(total)
                }
            }
            null
        } catch (error: WrongDownload) {
            throw error
        } catch (error: IOException) {
            error
        }
        if (total == release.size) break
        failures = if (total > before) 1 else failures + 1
        if (failures >= tries) throw IOException("The connection to Silent was lost.", problem)
        pause()
    }
    if (digest.digest().joinToString("") { "%02x".format(it) } != release.sha256) {
        throw WrongDownload("The download doesn't match its checksum.")
    }
}

/** What Android's installer reports back. The process has one update at a time. */
internal object InstallReports {
    /** Android's own question, which the activity shows as soon as the app is on the screen. */
    val question = MutableStateFlow<Intent?>(null)
    /** Keeps every report, since one of an older session may follow at once. */
    val failures = MutableSharedFlow<InstallFailure>(extraBufferCapacity = 16)
}

/** [text] is null when the owner cancelled. */
internal data class InstallFailure(val session: Int, val text: String?)

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                InstallReports.question.value = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> InstallReports.failures.tryEmit(InstallFailure(
                intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1),
                when (status) {
                    PackageInstaller.STATUS_FAILURE_ABORTED -> null
                    PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                        "Android refused the update. It may be signed with another key."
                    PackageInstaller.STATUS_FAILURE_STORAGE -> "The phone has too little free storage for the update."
                    PackageInstaller.STATUS_FAILURE_BLOCKED -> "The phone blocked the installation."
                    else -> "Android could not install the update."
                },
            ))
        }
    }
}

/** Knows the version that Silent sent last, downloads it on a tap and hands it to Android's installer. */
internal class AppUpdate(
    private val context: Context,
    private val origin: URI,
    private val access: DeviceAccess?,
    private val scope: CoroutineScope,
    private val settings: SharedPreferences,
    private val way: () -> HomeWay?,
) {
    /** The newer version, or null while none is known. */
    var release by mutableStateOf<AppRelease?>(null)
        private set
    /** True once Silent named its newest version and it isn't newer than this one. */
    var upToDate by mutableStateOf(false)
        private set
    /** The version whose banner the owner closed. A later version shows its banner again. */
    private var hidden by mutableIntStateOf(settings.getInt("hidden", 0))
    val banner: Boolean get() = release?.let { it.code != hidden } == true
    /** A hidden update leaves only a dot on About. */
    val dot: Boolean get() = release != null && !banner
    val busy: Boolean get() = progress != null || installing
    /** From 0 to 1 during the download. */
    var progress by mutableStateOf<Float?>(null)
        private set
    /** Android has the update and asks or installs. */
    var installing by mutableStateOf(false)
        private set
    var problem by mutableStateOf<String?>(null)
        private set
    private var session = -1
    /** The sign-in that Silent no longer accepts. */
    @Volatile private var expired: String? = null

    init {
        scope.launch {
            InstallReports.failures.collect { failure ->
                if (failure.session == session) {
                    installing = false
                    problem = failure.text
                }
            }
        }
    }

    /** Takes the version from each state. Silent sends none while it has no build to offer. */
    fun offer(newest: AppRelease?) {
        if (busy) return
        release = newest?.takeIf { it.code > BuildConfig.VERSION_CODE }
        upToDate = newest != null && release == null
    }

    fun hide() {
        val code = release?.code ?: return
        hidden = code
        settings.edit().putInt("hidden", code).apply()
    }

    fun install() {
        val wanted = release ?: return
        if (progress != null) return
        problem = null
        if (!context.packageManager.canRequestPackageInstalls()) {
            problem = "Allow Home App to install apps, then come back and tap Update again."
            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        installing = false
        progress = 0f
        scope.launch {
            try {
                download(wanted)
            } catch (error: CancellationException) {
                throw error
            } catch (error: IOException) {
                problem = "The update was not installed. ${error.message.orEmpty()}".trim()
            } catch (_: SecurityException) {
                problem = "Android did not allow the installation."
            } finally {
                progress = null
            }
        }
    }

    /** Writes the APK straight into Android's installer. Nothing is handed over before the hash is right. */
    private suspend fun download(wanted: AppRelease) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        installer.mySessions.forEach { old -> runCatching { installer.abandonSession(old.sessionId) } }
        val id = installer.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(wanted.size)
        })
        try {
            installer.openSession(id).use { target ->
                target.openWrite("HomeApp", 0, wanted.size).use { output ->
                    copyChecked(output, wanted, pause = { Thread.sleep(2_000) }, progress = {
                        ensureActive()
                        progress = it.toFloat() / wanted.size
                    }) { offset, read -> open(wanted.file, offset, read) }
                    target.fsync(output)
                }
                val report = Intent(context, InstallReceiver::class.java)
                // Android adds the result to this intent, so it has to be mutable. It names our own receiver.
                session = id
                installing = true
                target.commit(PendingIntent.getBroadcast(context, id, report,
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT).intentSender)
            }
        } catch (error: Throwable) {
            installing = false
            runCatching { installer.abandonSession(id) }
            throw error
        }
    }

    private fun open(file: String, offset: Long, read: (InputStream) -> Unit) {
        val url = origin.resolve("/api/app/v1/$file").toURL()
        val way = way()
        // This runs on a thread of its own, which may wait for the sign-in.
        val session = access?.let { runBlocking { it.session(way, expired) } }
        val connection = way?.open(url) ?: url.openConnection() as HttpURLConnection
        try {
            if (session != null) connection.setRequestProperty("Authorization", "Bearer $session")
            // Packets get lost on the way home, so this waits longer than the status calls, which soon come again.
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            if (offset > 0) connection.setRequestProperty("Range", "bytes=$offset-")
            val status = connection.responseCode
            if (status == 401) expired = session // The next attempt signs in again.
            if (status != (if (offset > 0) 206 else 200)) throw IOException("Silent returned HTTP $status")
            connection.inputStream.use(read)
        } finally {
            connection.disconnect()
        }
    }
}

/** A newer version, above the bottom row until the owner closes it. */
@Composable
internal fun AppUpdateBanner(update: AppUpdate, online: Boolean, install: () -> Unit) {
    val release = update.release ?: return
    val progress = update.progress
    Surface(Modifier.fillMaxWidth().padding(horizontal = ScreenMargin, vertical = 4.dp), color = HomeColors.Tint, shape = CardShape) {
        Row(Modifier.padding(start = CardPadding, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when {
                    progress != null -> "Downloading ${release.name}, ${(progress * 100).toInt()} %"
                    update.installing -> "Confirm the update in Android’s window"
                    else -> "Home App ${release.name} is available"
                }, Modifier.weight(1f).padding(vertical = 14.dp), style = MaterialTheme.typography.bodyMedium,
            )
            if (!update.busy) {
                TextButton(onClick = install, enabled = online) { Text("Update") }
                TextButton(onClick = update::hide) { Text("Hide") }
            }
        }
    }
}

/** The version of the app, its updates and how it reaches Silent. */
@Composable
internal fun AboutScreen(model: DashboardModel) {
    val context = LocalContext.current
    val online = model.reachable == true && isRecent(model.checkedAt, model.now)
    AppUpdateCard(model.update, online)
    if (TunnelNative.available) TunnelCard(model)
    val installed = remember {
        val at = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(at))
    }
    HomeCard {
        Column(Modifier.fillMaxWidth().padding(CardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AboutRow("Version", "${BuildConfig.VERSION_NAME}, build ${BuildConfig.VERSION_CODE}")
            AboutRow("Installed", installed)
            AboutRow("Silent", "${model.api.origin.host}, " + if (online) "online" else "not reached")
            AboutRow("Way to Silent", model.way?.label ?: model.missing?.label ?: "None")
            model.checkedAt?.let { AboutRow("Last reached", age(it, model.now)) }
            val access = model.access as? Access.Granted
            access?.let { AboutRow("Role of this phone", it.role) }
            if (model.access.may(Access.Notifications)) AboutRow("Notifications", when {
                !Answers.available(context) -> "Not in this build"
                Answers.allowed(context) -> "Allowed"
                else -> "Not allowed"
            })
        }
    }
}

@Composable
private fun AboutRow(label: String, value: String) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(label, Modifier.weight(1f), color = HomeColors.Muted, style = MaterialTheme.typography.bodyMedium)
    Text(value, Modifier.weight(2f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
}

/** What can be done about a newer version, on the About page. */
@Composable
internal fun AppUpdateCard(update: AppUpdate, online: Boolean) {
    val release = update.release
    HomeCard {
        Column(Modifier.fillMaxWidth().padding(CardPadding), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (release == null) "Home App ${BuildConfig.VERSION_NAME}" else "Home App ${release.name} is available",
                style = MaterialTheme.typography.titleMedium)
            Text(
                when {
                    release != null -> "Installed: ${BuildConfig.VERSION_NAME}. Download: ${(release.size / 1e6).roundToInt()} MB"
                    update.upToDate -> "This is the newest version."
                    else -> "Silent hasn’t named its newest version yet."
                }, color = HomeColors.Muted, style = MaterialTheme.typography.bodyMedium,
            )
            update.problem?.let { Text(it, color = HomeColors.Warning) }
            val progress = update.progress
            when {
                update.installing -> {
                    Text("Confirm in Android’s window. The app closes for the update. Open it again afterwards.")
                    TextButton(onClick = update::install, enabled = online) { Text("Start again") }
                }
                progress != null -> {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Text("Downloading, ${(progress * 100).toInt()} %", color = HomeColors.Muted)
                }
                release != null -> Button(onClick = update::install, enabled = online) { Text("Update") }
            }
        }
    }
}
