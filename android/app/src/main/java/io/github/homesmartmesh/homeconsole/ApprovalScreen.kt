package io.github.homesmartmesh.homeconsole

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

/** The command for Silent. It names the smaller role, so that copying it never gives too much. */
internal fun approvalCommand(code: String, model: String): String {
    val name = model.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').take(40).ifEmpty { "phone" }
    return "~/raspi/home-api/devices.py approve $code --name $name --role user"
}

/** All that the app shows until Silent lets this phone in. The page checks by itself and then gives way. */
@Composable
internal fun ApprovalScreen(access: Access, online: Boolean, modifier: Modifier, connection: @Composable () -> Unit) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = ScreenMargin, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Approve this phone", style = MaterialTheme.typography.headlineSmall)
        Text("Home App works only on approved phones. This phone makes its own key in its secure hardware, which can’t be copied to another one.")
        when (access) {
            is Access.Waiting -> Code(access.code, online)
            is Access.Refused -> Text("Silent can’t accept this phone. ${access.reason}", color = HomeColors.Warning)
            else -> if (online) Waiting("Asking Silent") else Text("Connect to Silent to get a code.", color = HomeColors.Muted)
        }
        connection()
    }
}

@Composable
private fun Code(code: String, online: Boolean) {
    val command = approvalCommand(code, Build.MODEL)
    val context = LocalContext.current
    HomeCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Code of this phone", color = HomeColors.Muted, style = MaterialTheme.typography.bodyMedium)
            SelectionContainer { Text(code, style = MaterialTheme.typography.headlineSmall, fontFamily = FontFamily.Monospace) }
        }
    }
    Text("Run this on Silent, over SSH. For a phone with the agents and notifications, write admin instead of user.")
    ExpandedInset { SelectionContainer { Text(command, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium) } }
    TextButton(onClick = {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Home App", command))
    }) { Text("Copy the command") }
    if (online) Waiting("Waiting for approval") else Text("Silent isn’t reachable, so an approval can’t arrive.", color = HomeColors.Warning)
}

@Composable
private fun Waiting(text: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
    Text(text, color = HomeColors.Muted)
}
