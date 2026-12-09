package io.github.homesmartmesh.homeconsole

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material3.lightColorScheme
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val Screen = Color(0xFFF4F3EC)
private val Ink = Color(0xFF182A23)
private val Muted = Color(0xFF43564D)
private val Green = Color(0xFF176349)
private val Panel = Color(0xFFFCFCF7)

class MainActivity : ComponentActivity() {
    private val model by viewModels<HeatingModel>()
    private var allowed by mutableStateOf(false)
    private var observation: Job? = null
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        updateAccess()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Green, onSurface = Ink)) {
                HeatingScreen(model, allowed, onEnable = {
                    if (shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_LOCAL_NETWORK) ||
                        !getPreferences(MODE_PRIVATE).getBoolean("askedForLan", false)
                    ) {
                        getPreferences(MODE_PRIVATE).edit().putBoolean("askedForLan", true).apply()
                        permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                    } else {
                        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                    }
                })
            }
        }
    }

    override fun onStart() {
        super.onStart()
        updateAccess()
    }

    override fun onStop() {
        super.onStop()
        model.pause()
    }

    private fun updateAccess() {
        allowed = !model.api.requiresLanPermission || Build.VERSION.SDK_INT < 37 ||
            checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
        if (allowed && observation == null) {
            observation = lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.STARTED) { model.observeForeground() }
            }
        } else if (!allowed) {
            observation?.cancel()
            observation = null
            model.pause()
        }
    }
}

@Composable
private fun HeatingScreen(model: HeatingModel, allowed: Boolean, onEnable: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = Screen, contentColor = Ink) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            val wide = maxWidth >= 740.dp
            Column(
                Modifier.widthIn(max = 920.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Home Console", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    ServerStatus(allowed, model.reachable)
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Heating", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
                    Text("Living room", style = MaterialTheme.typography.bodyLarge, color = Muted)
                }
                if (!allowed) {
                    Text("Allow local network access so Home Console can find Silent.", color = Muted)
                    Button(onClick = onEnable) { Text("Allow local network") }
                }
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        RoomCard(model, Modifier.weight(1f))
                        TargetCard(model, Modifier.weight(1f))
                    }
                } else {
                    RoomCard(model)
                    TargetCard(model)
                }
            }
        }
    }
}

@Composable
private fun ServerStatus(allowed: Boolean, reachable: Boolean?) {
    val label = when {
        !allowed -> "Access needed"
        reachable == true -> "Silent online"
        reachable == false -> "Silent unavailable"
        else -> "Checking Silent"
    }
    val color = if (allowed && reachable == true) Green else Muted
    Row(
        Modifier.background(if (color == Green) Color(0xFFE0EEE5) else Color(0xFFE7E8DE), CircleShape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).background(color, CircleShape))
        Text(label, color = color, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun RoomCard(model: HeatingModel, modifier: Modifier = Modifier) {
    val room = model.snapshot?.room
    Card(
        modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFDCECE2), contentColor = Ink),
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Room temperature", style = MaterialTheme.typography.titleMedium)
            Text(room?.value?.let { degrees(it) } ?: "—", style = MaterialTheme.typography.displayMedium)
            if (room?.value == null) Text("Waiting for a temperature reading", color = Muted)
            else if (!model.current || !room.fresh) Text("Last known reading", color = Muted)
        }
    }
}

@Composable
private fun TargetCard(model: HeatingModel, modifier: Modifier = Modifier) {
    val snapshot = model.snapshot
    val selected = model.selected
    Card(
        modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Panel, contentColor = Ink),
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Target temperature", style = MaterialTheme.typography.titleLarge)
            val reported = snapshot?.target
            if (reported?.value != null) {
                Text(
                    (if (reported.fresh && model.current) "Reported: " else "Last known: ") + degrees(reported.value),
                    color = Muted,
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { model.adjust(-1) },
                    enabled = model.canAdjust && selected != null && selected > (snapshot?.minimum ?: selected),
                    modifier = Modifier.heightIn(min = 48.dp)
                        .semantics { contentDescription = "Lower target" },
                ) { Text("−") }
                Text(selected?.let { degrees(it) } ?: "—", style = MaterialTheme.typography.headlineMedium)
                OutlinedButton(
                    onClick = { model.adjust(1) },
                    enabled = model.canAdjust && selected != null && selected < (snapshot?.maximum ?: selected),
                    modifier = Modifier.heightIn(min = 48.dp)
                        .semantics { contentDescription = "Raise target" },
                ) { Text("+") }
            }
            Button(
                onClick = model::applyTarget, enabled = model.canApply,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("Apply target") }
            val message = model.error ?: when {
                model.submitting -> "Sending target…"
                model.pending -> "Waiting for thermostat confirmation"
                !model.current -> "Controls available when readings refresh"
                snapshot?.target?.fresh != true || snapshot.room.fresh != true ->
                    "Waiting for fresh thermostat and room readings"
                snapshot.command?.status == "confirmed" -> "Target confirmed"
                snapshot.command?.status == "timed_out" -> "Thermostat confirmation timed out"
                snapshot.command?.status == "unresolved" -> "Check the reported target"
                !snapshot.writable -> "Heating controls are read only"
                else -> null
            }
            if (message != null) {
                Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = Muted)
            }
        }
    }
}

private fun degrees(value: Double): String = String.format(Locale.getDefault(), "%.1f °C", value)
