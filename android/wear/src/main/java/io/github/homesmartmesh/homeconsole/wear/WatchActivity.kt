package io.github.homesmartmesh.homeconsole.wear

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TextButton
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class WatchActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var refreshCount by remember { mutableIntStateOf(0) }
            var status by remember { mutableStateOf("Connecting to phone…") }
            var loading by remember { mutableStateOf(true) }
            LaunchedEffect(refreshCount) {
                status = "Connecting to phone…"
                loading = true
                status = readOfficeLight()
                loading = false
            }
            MaterialTheme {
                Column(
                    modifier = Modifier.fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Office main", style = MaterialTheme.typography.titleMedium)
                    Text(
                        status,
                        modifier = Modifier.padding(vertical = 8.dp),
                        textAlign = TextAlign.Center,
                    )
                    TextButton(onClick = { refreshCount++ }, enabled = !loading) {
                        Text("Refresh")
                    }
                }
            }
        }
    }

    private suspend fun readOfficeLight(): String = withContext(Dispatchers.IO) {
        try {
            val capability = Wearable.getCapabilityClient(this@WatchActivity)
                .getCapability("home_console_phone_relay", CapabilityClient.FILTER_REACHABLE)
            val nodes = Tasks.await(capability, 6, TimeUnit.SECONDS).nodes
            val phone = nodes.filter { it.isNearby }.singleOrNull() ?: nodes.singleOrNull()
            if (phone == null) {
                return@withContext if (nodes.isEmpty()) "Phone unavailable" else "Multiple phones found"
            }

            Log.d("HomeConsoleWatch", "Requesting Office state; nearby=${phone.isNearby}")
            val request = Wearable.getMessageClient(this@WatchActivity)
                .sendRequest(phone.id, "/home-console/v1/office-main/state", byteArrayOf())
            val response = Tasks.await(request, 15, TimeUnit.SECONDS).decodeToString()
            Log.d("HomeConsoleWatch", "Office state response received")
            when (response) {
                "on" -> "On"
                "off" -> "Off"
                "stale" -> "State out of date"
                "unknown" -> "State unavailable"
                "silent_unavailable" -> "Silent unavailable"
                else -> "Unexpected phone response"
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.d("HomeConsoleWatch", "Phone request failed: ${error.javaClass.simpleName}")
            "Phone request failed"
        }
    }
}
