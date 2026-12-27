package io.github.homesmartmesh.homeconsole

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Network
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

private const val MaxApkBytes = 200_000_000L
private const val CheckEverySeconds = 6 * 3_600L

/** What the build on Silent offers. */
internal data class AppRelease(val code: Int, val name: String, val file: String, val size: Long, val sha256: String)

/** Reads version.json. A file that doesn't fit is an error, so that a wrong one never leads to an install. */
internal fun appRelease(json: String): AppRelease {
    val item = JSONObject(json)
    val release = AppRelease(item.getInt("versionCode"), item.getString("versionName"), item.getString("file"),
        item.getLong("size"), item.getString("sha256"))
    if (!release.file.matches(Regex("HomeApp-[0-9]+\\.apk")) || !release.sha256.matches(Regex("[0-9a-f]{64}")) ||
        release.size !in 1..MaxApkBytes) throw JSONException("Unexpected release")
    return release
}

/** Copies the APK and fails unless it has exactly the announced size and hash. */
internal fun copyChecked(input: InputStream, output: OutputStream, release: AppRelease, progress: (Long) -> Unit) {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1_024)
    var total = 0L
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        total += count
        if (total > release.size) throw IOException("The download is larger than announced")
        digest.update(buffer, 0, count)
        output.write(buffer, 0, count)
        progress(total)
    }
    if (total != release.size) throw IOException("The download is incomplete")
    if (digest.digest().joinToString("") { "%02x".format(it) } != release.sha256) {
        throw IOException("The download doesn't match its checksum")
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

/** Finds a newer version on Silent, downloads it on a tap and hands it to Android's installer. */
internal class AppUpdate(
    private val context: Context,
    private val origin: URI,
    private val scope: CoroutineScope,
    private val network: () -> Network?,
) {
    /** The newer version, or null while none is known. */
    var release by mutableStateOf<AppRelease?>(null)
        private set
    var checking by mutableStateOf(false)
        private set
    /** True after a check that found nothing newer. */
    var upToDate by mutableStateOf(false)
        private set
    /** From 0 to 1 during the download. */
    var progress by mutableStateOf<Float?>(null)
        private set
    /** Android has the update and asks or installs. */
    var installing by mutableStateOf(false)
        private set
    var problem by mutableStateOf<String?>(null)
        private set
    private var checkedAt = 0L
    private var session = -1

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

    /** Quiet check while the app connects. A failure waits for the next connection or a tap. */
    fun checkSometimes(now: Long) {
        if (now - checkedAt >= CheckEverySeconds) check(now, quiet = true)
    }

    fun check(now: Long, quiet: Boolean = false) {
        if (checking || progress != null || installing) return
        checking = true
        if (!quiet) problem = null
        scope.launch {
            try {
                val found = appRelease(withContext(Dispatchers.IO) {
                    open("version.json") { it.inputStream.bufferedReader().use { reader -> reader.readText() } }
                })
                checkedAt = now
                release = found.takeIf { it.code > BuildConfig.VERSION_CODE }
                upToDate = release == null
            } catch (_: IOException) {
                if (!quiet) problem = "The check for updates failed. Try again when Silent is online."
            } catch (_: JSONException) {
                if (!quiet) problem = "Silent’s answer about updates could not be read."
            } finally {
                checking = false
            }
        }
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
                open(wanted.file) { connection ->
                    target.openWrite("HomeApp", 0, wanted.size).use { output ->
                        connection.inputStream.use { input ->
                            copyChecked(input, output, wanted) {
                                ensureActive()
                                progress = it.toFloat() / wanted.size
                            }
                        }
                        target.fsync(output)
                    }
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

    private fun <T> open(file: String, read: (HttpURLConnection) -> T): T {
        val url = origin.resolve("/api/app/v1/$file").toURL()
        val connection = (network()?.openConnection(url) ?: url.openConnection()) as HttpURLConnection
        try {
            connection.connectTimeout = 3_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            if (connection.responseCode != 200) throw IOException("Silent returned HTTP ${connection.responseCode}")
            return read(connection)
        } finally {
            connection.disconnect()
        }
    }
}

/** The version of the app and what can be done about it, on the Services page. */
@Composable
internal fun AppUpdateCard(update: AppUpdate, now: Long, online: Boolean) {
    val release = update.release
    HomeCard {
        Column(Modifier.fillMaxWidth().padding(CardPadding), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(if (release == null) "Home App ${BuildConfig.VERSION_NAME}" else "Home App ${release.name} is available",
                style = MaterialTheme.typography.titleMedium)
            Text(
                when {
                    release != null -> "Installed: ${BuildConfig.VERSION_NAME}. Download: ${(release.size / 1e6).roundToInt()} MB"
                    update.upToDate -> "Build ${BuildConfig.VERSION_CODE}, the newest version."
                    else -> "Build ${BuildConfig.VERSION_CODE}"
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
                else -> Button(onClick = { update.check(now) }, enabled = online && !update.checking) {
                    Text(if (update.checking) "Checking…" else "Check for updates")
                }
            }
        }
    }
}
