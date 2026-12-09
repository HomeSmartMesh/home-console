package io.github.homesmartmesh.homeconsole

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.net.URISyntaxException
import java.util.Locale
import javax.net.ssl.SSLException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONException

private const val FIXTURE_ORIGIN = "http://127.0.0.1:8077"

class MainActivity : ComponentActivity() {
    private val session by viewModels<ConsoleSession>()
    private var foreground by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF006658))) {
                Surface(Modifier.fillMaxSize()) {
                    HomeConsole(session, foreground)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        foreground = true
    }

    override fun onStop() {
        foreground = false
        session.live = false
        super.onStop()
    }

    @Composable
    private fun HomeConsole(session: ConsoleSession, active: Boolean) {
        var origin by rememberSaveable { mutableStateOf("") }
        var username by rememberSaveable { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var formMessage by rememberSaveable { mutableStateOf<String?>(null) }
        var pending by remember { mutableStateOf<HomeApi?>(null) }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
            if (allowed) session.connect(pending)
            else formMessage = "Local network access denied. Allow it to connect to Silent."
            pending = null
        }

        fun connect(api: HomeApi, fixture: Boolean = false) {
            formMessage = null
            if (!fixture && Build.VERSION.SDK_INT >= 37 &&
                checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED
            ) {
                session.connect(null)
                pending = api
                permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
            } else {
                session.connect(api)
            }
        }

        val api = session.api
        val lanAllowed = !session.usesLan || Build.VERSION.SDK_INT < 37 ||
            checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
        LaunchedEffect(api, active, lanAllowed, session.needsRetry) {
            if (!active || api == null || session.needsRetry) return@LaunchedEffect
            if (!lanAllowed) {
                session.fail("Allow local network access to connect to Silent.")
                return@LaunchedEffect
            }
            session.status = "Connecting"
            try {
                session.show(api.snapshot())
                api.updates().collect { session.show(it) }
            } catch (error: IOException) {
                currentCoroutineContext().ensureActive()
                session.fail(
                    when (error) {
                        is SSLException -> "Silent’s HTTPS certificate could not be verified."
                        is UnknownHostException -> "Could not resolve Silent’s hostname."
                        is ConnectException -> "Could not connect to Silent at this address."
                        is SocketTimeoutException -> "Silent did not respond in time."
                        else -> error.message ?: "Connection lost."
                    },
                )
            } catch (error: JSONException) {
                currentCoroutineContext().ensureActive()
                session.fail("Silent returned an unexpected response.")
            }
        }

        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val wide = maxWidth >= 840.dp
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text("Home Console", style = MaterialTheme.typography.headlineLarge)
                Text(session.status, style = MaterialTheme.typography.bodyLarge)
                if (api != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (session.needsRetry) {
                            TextButton(onClick = { session.retry() }) { Text("Retry") }
                        }
                        TextButton(onClick = { session.connect(null) }) { Text("Disconnect") }
                    }
                }
                val data = session.snapshot
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        LightCard(data, session.live, Modifier.weight(1f))
                        HeatingCard(data, session.live, Modifier.weight(1f))
                    }
                } else {
                    LightCard(data, session.live)
                    HeatingCard(data, session.live)
                }
                Text("Connect to Silent", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    origin, { origin = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("HTTPS server address") },
                )
                OutlinedTextField(
                    username, { username = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Username") },
                )
                OutlinedTextField(
                    password, { password = it }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Password") }, visualTransformation = PasswordVisualTransformation(),
                )
                Button(onClick = {
                    try {
                        val selected = HomeApi.create(origin, username, password)
                        session.usesLan = !origin.trim().startsWith("http://")
                        connect(selected, fixture = !session.usesLan)
                    } catch (error: IllegalArgumentException) {
                        formMessage = error.message ?: "Check the server address"
                    } catch (error: URISyntaxException) {
                        formMessage = "Check the server address"
                    }
                }) { Text("Connect") }
                formMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (BuildConfig.DEBUG) {
                    TextButton(onClick = {
                        session.usesLan = false
                        connect(HomeApi.create(FIXTURE_ORIGIN), fixture = true)
                    }) { Text("Use USB test server") }
                }
            }
        }
    }
}

internal class ConsoleSession : ViewModel() {
    var api by mutableStateOf<HomeApi?>(null)
        private set
    var snapshot by mutableStateOf<HomeSnapshot?>(null)
        private set
    var status by mutableStateOf("Disconnected")
    var live by mutableStateOf(false)
    var usesLan by mutableStateOf(false)
    var needsRetry by mutableStateOf(false)
        private set

    fun fail(message: String) {
        live = false
        status = message
        needsRetry = true
    }

    fun retry() {
        needsRetry = false
    }

    fun connect(api: HomeApi?) {
        this.api = api
        snapshot = null
        needsRetry = false
        live = false
        status = if (api == null) "Disconnected" else "Connecting"
    }

    fun show(data: HomeSnapshot) {
        snapshot = data
        live = data.brokerConnected
        status = if (live) "Connected · Read only" else "Connected · Device network unavailable"
    }
}

@Composable
private fun LightCard(data: HomeSnapshot?, live: Boolean, modifier: Modifier = Modifier) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Poster Light", style = MaterialTheme.typography.titleLarge)
            Text(format(data?.light, live) { if (it) "On" else "Off" })
        }
    }
}

@Composable
private fun HeatingCard(data: HomeSnapshot?, live: Boolean, modifier: Modifier = Modifier) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Living room heating", style = MaterialTheme.typography.titleLarge)
            Text("Room: " + format(data?.temperature, live, ::degrees))
            Text("Target: " + format(data?.target, live, ::degrees))
        }
    }
}

private fun degrees(value: Double): String = String.format(Locale.getDefault(), "%.1f °C", value)

private fun <T> format(reading: Reading<T>?, live: Boolean, text: (T) -> String): String {
    val value = reading?.value ?: return "Unknown"
    return text(value) + if (live && reading.fresh) "" else " (last known)"
}
