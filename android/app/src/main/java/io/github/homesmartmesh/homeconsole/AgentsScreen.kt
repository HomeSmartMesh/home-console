package io.github.homesmartmesh.homeconsole

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/** Chat with Claude and Codex on Silent. It fills the tab, with the input at the bottom. */
@Composable
internal fun AgentsScreen(chat: AgentChat, now: Long, modifier: Modifier = Modifier) {
    var showingAll by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showingAll) { showingAll = false }
    Column(modifier.fillMaxSize().padding(horizontal = ScreenMargin), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (showingAll) "All conversations" else chat.talk?.title ?: if (chat.openId == null) "New conversation" else "Loading…",
                Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            TextButton(onClick = { showingAll = !showingAll }) { Text(if (showingAll) "Close" else "All") }
            if (chat.openId != null || showingAll) {
                TextButton(onClick = { chat.open(null); showingAll = false }) { Text("New") }
            }
        }
        chat.offline?.let {
            Text(it, Modifier.fillMaxWidth().background(HomeColors.WarningTint, InsetShape).padding(CardPadding), color = HomeColors.Warning)
        }
        if (showingAll) {
            Topics(chat, now, Modifier.weight(1f)) { chat.open(it); showingAll = false }
        } else {
            Messages(chat, now, Modifier.weight(1f))
            Composer(chat)
        }
    }
}

@Composable
private fun Topics(chat: AgentChat, now: Long, modifier: Modifier, open: (String) -> Unit) {
    LazyColumn(modifier.fillMaxWidth()) {
        if (chat.topics.isEmpty()) item { Text("No conversation yet", color = HomeColors.Muted) }
        items(chat.topics, key = { it.id }) { topic ->
            Column(
                Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Open") { open(topic.id) }
                    .heightIn(min = 48.dp).padding(vertical = 8.dp),
            ) {
                Text(topic.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                val state = when (topic.status) {
                    "queued", "running" -> "working"
                    "done" -> null
                    "cancelled" -> "stopped"
                    else -> topic.status
                }
                Text(listOfNotNull(AgentNames[topic.agent] ?: topic.agent, state, age(topic.updated, maxOf(now, topic.updated))).joinToString(" · "),
                    color = HomeColors.Muted, style = MaterialTheme.typography.bodySmall)
            }
            HorizontalDivider(color = HomeColors.Divider)
        }
    }
}

@Composable
private fun Messages(chat: AgentChat, now: Long, modifier: Modifier) {
    val messages = chat.talk?.messages.orEmpty()
    if (messages.isEmpty()) {
        Text(
            if (chat.openId != null) "" else
                "Claude and Codex work on Silent with full access. Auto picks one by what is left of each subscription. The conversation then stays with that agent.",
            modifier.fillMaxWidth(), color = HomeColors.Muted,
        )
        return
    }
    // Reversed, so that the list starts at the newest message and stays there while an answer grows.
    LazyColumn(
        modifier.fillMaxWidth(), reverseLayout = true, contentPadding = PaddingValues(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(CardGap, Alignment.Top),
    ) {
        items(messages.asReversed(), key = { it.id }) { message ->
            Column(verticalArrangement = Arrangement.spacedBy(CardGap)) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    SelectionContainer {
                        Text(message.text, Modifier.padding(start = 40.dp).background(HomeColors.Accent, CardShape)
                            .padding(horizontal = 14.dp, vertical = 10.dp), color = Color.White)
                    }
                }
                Answer(message, now)
            }
        }
    }
}

@Composable
private fun Answer(message: AgentMessage, now: Long) {
    var showingSteps by rememberSaveable(message.id) { mutableStateOf(false) }
    HomeCard {
        Column(Modifier.padding(CardPadding), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (message.answer.isNotBlank()) {
                val text = remember(message.answer) { formatAnswer(message.answer) }
                SelectionContainer { Text(text) }
            }
            when {
                message.status == "queued" -> Text("Waiting for its turn", color = HomeColors.Muted)
                message.status == "running" -> Text(message.steps.lastOrNull() ?: "Thinking…", color = HomeColors.Muted,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                message.status == "cancelled" -> Text("Stopped", color = HomeColors.Muted)
                message.status == "failed" -> Text(message.error.ifBlank { "The job failed" }, color = MaterialTheme.colorScheme.error)
            }
            val seconds = ((message.finished ?: now) - (message.started ?: message.created)).coerceAtLeast(0)
            val steps = message.steps.size
            Row(
                Modifier.fillMaxWidth().then(if (steps == 0) Modifier else
                    Modifier.clickable(role = Role.Button, onClickLabel = "Show steps") { showingSteps = !showingSteps }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    listOfNotNull(AgentNames[message.agent] ?: message.agent, "$seconds s",
                        if (steps == 0) null else if (steps == 1) "1 step" else "$steps steps").joinToString(" · "),
                    Modifier.weight(1f), color = HomeColors.Muted, style = MaterialTheme.typography.bodySmall,
                )
                if (steps > 0) ExpandChevron(showingSteps)
            }
            if (showingSteps && steps > 0) {
                ExpandedInset {
                    message.steps.forEach { Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) }
                }
            }
        }
    }
}

@Composable
private fun Composer(chat: AgentChat) {
    val last = chat.talk?.messages?.lastOrNull()
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        chat.refused?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        OutlinedTextField(
            chat.draft, { chat.draft = it }, Modifier.fillMaxWidth(), minLines = 1, maxLines = 6, shape = CardShape,
            placeholder = { Text("Ask the agents on Silent") },
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { AgentPicker(chat, last?.agent) }
            if (last?.active == true) {
                OutlinedButton(onClick = chat::stop, enabled = !chat.sending, shape = CardShape) { Text("Stop") }
            } else {
                Button(onClick = chat::send, enabled = !chat.sending && chat.draft.isNotBlank() && (chat.openId == null || last != null),
                    shape = CardShape) { Text("Send") }
            }
        }
    }
}

@Composable
private fun AgentPicker(chat: AgentChat, owner: String?) {
    var open by remember { mutableStateOf(false) }
    val label = pickerLabel(chat.status, chat.choice, owner)
    if (owner != null || chat.openId != null) {
        Text(label, color = HomeColors.Muted, style = MaterialTheme.typography.bodyMedium)
        return
    }
    OutlinedButton(onClick = { open = true }, shape = CardShape, contentPadding = PaddingValues(horizontal = 12.dp)) {
        Text(label, maxLines = 2, style = MaterialTheme.typography.bodyMedium)
    }
    DropdownMenu(open, onDismissRequest = { open = false }, containerColor = HomeColors.Card) {
        (listOf("auto") + AgentNames.keys).forEach { name ->
            DropdownMenuItem(
                modifier = if (name == chat.choice) Modifier.background(HomeColors.Tint) else Modifier,
                onClick = { chat.choice = name; open = false },
                text = { PickerEntry(name, chat.status) },
            )
        }
    }
}

@Composable
private fun PickerEntry(name: String, status: AgentStatus?) {
    val info = status?.agents?.get(name)
    Column(Modifier.widthIn(min = 230.dp).padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(listOfNotNull(AgentNames[name] ?: "Auto", info?.model, if ((info?.jobs ?: 0) > 0) "working" else null).joinToString(" · "),
            style = MaterialTheme.typography.bodyLarge)
        if (name == "auto") {
            status?.let { Text("Would pick ${AgentNames[it.auto] ?: it.auto} now", color = HomeColors.Muted, style = MaterialTheme.typography.bodySmall) }
        }
        info?.limits?.forEach { limit ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(limit.window, Modifier.width(48.dp), color = HomeColors.Muted, style = MaterialTheme.typography.bodySmall)
                LinearProgressIndicator(
                    progress = { (limit.left / 100).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.width(100.dp),
                    color = if (limit.left < 15) HomeColors.Warning else HomeColors.Accent, trackColor = HomeColors.Divider,
                    drawStopIndicator = {},
                )
                Text("${percentLeft(limit.left)} left", color = HomeColors.Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private val AnswerMarks = Regex(
    "```[^\\n]*\\n([\\s\\S]*?)\\n?```|`([^`\\n]+)`|\\*\\*(.+?)\\*\\*|^#{1,6} +(.+)$|\\[([^\\]\\n]+)]\\(([^)\\s]+)\\)|^( *)[-*] +",
    RegexOption.MULTILINE,
)

/** The little Markdown that the agents use: code, bold, headings, links and lists. Anything else stays as written. */
internal fun formatAnswer(text: String): AnnotatedString = buildAnnotatedString {
    val code = SpanStyle(fontFamily = FontFamily.Monospace, background = HomeColors.Inset)
    val bold = SpanStyle(fontWeight = FontWeight.SemiBold)
    var at = 0
    AnswerMarks.findAll(text).forEach { mark ->
        append(text.substring(at, mark.range.first))
        at = mark.range.last + 1
        val part = mark.groups
        when {
            part[1] != null -> withStyle(code) { append(part[1]!!.value) }
            part[2] != null -> withStyle(code) { append(part[2]!!.value) }
            part[3] != null -> withStyle(bold) { append(part[3]!!.value.replace("`", "")) }
            part[4] != null -> withStyle(bold) { append(part[4]!!.value.replace("**", "").replace("`", "")) }
            part[5] != null -> {
                val url = part[6]!!.value
                if (url.startsWith("https://") || url.startsWith("http://")) {
                    val style = TextLinkStyles(SpanStyle(color = HomeColors.Accent, textDecoration = TextDecoration.Underline))
                    withLink(LinkAnnotation.Url(url, style)) { append(part[5]!!.value) }
                } else {
                    append(part[5]!!.value)
                }
            }
            else -> append(part[7]!!.value + "• ")
        }
    }
    append(text.substring(at))
}
