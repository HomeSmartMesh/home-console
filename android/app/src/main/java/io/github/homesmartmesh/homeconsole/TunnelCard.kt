package io.github.homesmartmesh.homeconsole

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.IOException
import java.security.GeneralSecurityException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The WireGuard profile for the app's own connection, on the About page. */
@Composable
internal fun TunnelCard(model: DashboardModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profile by model.profile.collectAsState(null)
    var choices by remember { mutableStateOf<List<TunnelProfile>>(emptyList()) }
    var problem by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf(false) }

    fun save(chosen: TunnelProfile) {
        choices = emptyList()
        scope.launch {
            problem = try {
                TunnelProfiles.save(context, chosen)
                null
            } catch (_: IOException) {
                "The phone could not store the profile."
            } catch (_: GeneralSecurityException) {
                "The key store of this phone failed."
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            problem = null
            try {
                val found = withContext(Dispatchers.IO) { read(context, uri, model.api.origin.host) }
                if (found.size == 1) save(found.single()) else choices = found
            } catch (error: WrongProfile) {
                problem = error.message
            } catch (_: IOException) {
                problem = "The file could not be read."
            } catch (_: SecurityException) {
                problem = "The file could not be read."
            }
        }
    }

    HomeCard {
        Column(Modifier.fillMaxWidth().padding(CardPadding), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Connection away from home", style = MaterialTheme.typography.titleMedium)
            Text(
                profile?.let { "Uses the profile ${it.name} by itself when Silent isn’t on this network. It stays off while Android’s VPN is on." }
                    ?: ("Reach Silent from anywhere without starting a VPN. In the WireGuard app, open the settings and tap " +
                        "Export tunnels to zip file. Then choose that file here, and delete it afterwards."),
                color = HomeColors.Muted, style = MaterialTheme.typography.bodyMedium,
            )
            problem?.let { Text(it, color = HomeColors.Warning) }
            if (profile == null) Button(onClick = { picker.launch(arrayOf("*/*")) }) { Text("Add profile") }
            else TextButton(onClick = { removing = true }) { Text("Remove profile") }
        }
    }

    if (choices.isNotEmpty()) AlertDialog(
        onDismissRequest = { choices = emptyList() },
        title = { Text("Which profile leads home?") },
        text = { Column { choices.forEach { choice -> TextButton(onClick = { save(choice) }) { Text(choice.name) } } } },
        confirmButton = { TextButton(onClick = { choices = emptyList() }) { Text("Cancel") } },
    )
    if (removing) AlertDialog(
        onDismissRequest = { removing = false },
        title = { Text("Remove the profile?") },
        text = { Text("Away from home the app then needs Android’s VPN again.") },
        dismissButton = { TextButton(onClick = { removing = false }) { Text("Cancel") } },
        confirmButton = {
            TextButton(onClick = {
                removing = false
                scope.launch { TunnelProfiles.remove(context) }
            }) { Text("Remove") }
        },
    )
}

private fun read(context: Context, uri: Uri, gateway: String): List<TunnelProfile> {
    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Home"
    val input = context.contentResolver.openInputStream(uri) ?: throw IOException("No content")
    return input.use { tunnelProfiles(name, it, gateway) }
}
