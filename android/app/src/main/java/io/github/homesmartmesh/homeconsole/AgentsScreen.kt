package io.github.homesmartmesh.homeconsole

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

private const val BackIcon = "M15 5L8 12L15 19"
private const val PlusIcon = "M12 5V19 M5 12H19"
private const val SendIcon = "M12 19V5 M6 11L12 5L18 11"
private const val StopIcon = "M8 8H16V16H8Z"
private const val CheckIcon = "M5 12.5L10 17.5L19 7"
private const val SearchIcon = "M10.5 4A6.5 6.5 0 1 0 10.5 17A6.5 6.5 0 1 0 10.5 4Z M15.5 15.5L20 20"
private const val CloseIcon = "M6 6L18 18 M18 6L6 18"
private const val CopyIcon = "M9 9H19V20H9Z M15 9V4H5V15H9"
private const val EarlierShown = 15
private const val StepsShown = 4
private val ComposerShape = RoundedCornerShape(24.dp)
private val BubbleShape = RoundedCornerShape(18.dp)

/** Claude and Codex on Silent: a landing page with the chats, and one chat over the full window. */
@Composable
internal fun AgentsScreen(chat: AgentChat, now: Long, modifier: Modifier = Modifier) {
    val landing = rememberLazyListState()
    BackHandler(enabled = chat.chatting) { chat.close() }
    AskForNotifications(ready = chat.status != null && chat.approval == null)
    val code = chat.approval
    if (code != null) ApprovalPage(code, modifier)
    else if (chat.chatting) ChatPage(chat, now, modifier) else LandingPage(chat, now, landing, modifier)
}

/** Android's own question, once the phone may use the agents. Android stops asking after two refusals. */
@Composable
private fun AskForNotifications(ready: Boolean) {
    val context = LocalContext.current
    var asked by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(ready) {
        if (ready && !asked && Answers.available(context) && !Answers.allowed(context)) {
            asked = true
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
private fun IconAction(path: String, label: String, modifier: Modifier = Modifier, color: Color = HomeColors.Ink, onClick: () -> Unit) {
    Box(
        modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { ControlPictogram(path, color, Modifier.size(24.dp)) }
}

@Composable
private fun OfflineNote(chat: AgentChat) {
    chat.offline?.let {
        Text(it, Modifier.fillMaxWidth().background(HomeColors.WarningTint, InsetShape).padding(CardPadding), color = HomeColors.Warning)
    }
}

/** The phone waits until the owner approves its key on Silent. The page checks by itself and then gives way. */
@Composable
private fun ApprovalPage(code: String, modifier: Modifier) {
    val command = "agent device approve $code"
    val context = LocalContext.current
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = ScreenMargin, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Approve this phone", style = MaterialTheme.typography.headlineSmall)
        Text("The agents have full access to Silent, so only approved phones may use them. This phone has made its own key, which can't be copied to another one.")
        HomeCard {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Code of this phone", color = HomeColors.Muted, style = MaterialTheme.typography.bodyMedium)
                SelectionContainer { Text(code, style = MaterialTheme.typography.headlineSmall, fontFamily = FontFamily.Monospace) }
            }
        }
        Text("Run this on Silent, over SSH:")
        ExpandedInset { SelectionContainer { Text(command, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium) } }
        TextButton(onClick = { copy(context, command) }) { Text("Copy the command") }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Working()
            Text("Waiting for your approval", color = HomeColors.Muted)
        }
    }
}

private fun copy(context: Context, text: String) =
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Home App", text))

// Landing page

@Composable
private fun LandingPage(chat: AgentChat, now: Long, list: LazyListState, modifier: Modifier) {
    var search by rememberSaveable { mutableStateOf<String?>(null) }
    var showingAll by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = search != null) { search = null }
    val found = chat.topics.filter { it.title.contains(search.orEmpty().trim(), ignoreCase = true) }
    val working = found.filter { it.active }
    val fresh = found.filter(chat.read::isNew)
    val earlier = found.filterNot { it.active || chat.read.isNew(it) }
    Column(modifier.fillMaxSize().padding(horizontal = ScreenMargin)) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, contentPadding = PaddingValues(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(CardGap)) {
            item(key = "title") {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    val typed = search
                    if (typed == null) {
                        Text("Chats", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                        IconAction(SearchIcon, "Search chats") { search = "" }
                    } else {
                        OutlinedTextField(typed, { search = it }, Modifier.weight(1f), singleLine = true, shape = CardShape,
                            placeholder = { Text("Search chats") })
                        IconAction(CloseIcon, "Close search") { search = null }
                    }
                }
            }
            if (chat.offline != null) item(key = "offline") { OfflineNote(chat) }
            chat.status?.let { item(key = "usage") { Usage(it) } }
            topics("Working now", working, chat, now)
            topics("Ready to read", fresh, chat, now)
            val shown = if (showingAll || !search.isNullOrBlank()) earlier else earlier.take(EarlierShown)
            topics("Earlier", shown, chat, now)
            if (shown.size < earlier.size) {
                item(key = "more") { TextButton(onClick = { showingAll = true }) { Text("Show ${earlier.size - shown.size} more") } }
            }
            if (found.isEmpty() && chat.offline == null && chat.status != null) {
                item(key = "empty") {
                    Text(if (search.isNullOrBlank()) "No chats yet. Claude and Codex work on Silent with full access." else "No chat found",
                        color = HomeColors.Muted)
                }
            }
        }
        Button(onClick = { chat.open(null) }, Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 52.dp), shape = CardShape) {
            ControlPictogram(PlusIcon, Color.White, Modifier.size(20.dp))
            Text("New chat", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** What is left of both subscriptions, side by side. */
@Composable
private fun Usage(status: AgentStatus) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        AgentNames.forEach { (id, name) ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(name, style = MaterialTheme.typography.titleSmall)
                Limits(status.agents[id])
            }
        }
    }
}

@Composable
private fun Limits(info: AgentInfo?) {
    val limits = info?.limits.orEmpty()
    if (limits.isEmpty()) Text("Limits not known yet", color = HomeColors.Muted, style = MaterialTheme.typography.bodySmall)
    limits.forEach { limit ->
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text(limit.window, Modifier.weight(1f), color = HomeColors.Muted, style = MaterialTheme.typography.bodySmall)
                Text("${percentLeft(limit.left)} left", color = HomeColors.Muted, style = MaterialTheme.typography.bodySmall)
            }
            LinearProgressIndicator(
                progress = { (limit.left / 100).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(),
                color = if (limit.left < 15) HomeColors.Warning else HomeColors.Accent, trackColor = HomeColors.Divider,
                drawStopIndicator = {},
            )
        }
    }
}

private fun LazyListScope.topics(title: String, topics: List<AgentTopic>, chat: AgentChat, now: Long) {
    if (topics.isEmpty()) return
    item(key = title) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionTitle(title)
            HomeCard {
                topics.forEachIndexed { index, topic ->
                    if (index > 0) HorizontalDivider(color = HomeColors.Divider)
                    TopicRow(topic, chat, now)
                }
            }
        }
    }
}

@Composable
private fun TopicRow(topic: AgentTopic, chat: AgentChat, now: Long) {
    val fresh = chat.read.isNew(topic)
    val message = chat.progress[topic.id]?.takeIf { topic.active }
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Open chat") { chat.open(topic.id) }
            .heightIn(min = 60.dp).padding(horizontal = CardPadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.width(20.dp), contentAlignment = Alignment.Center) {
            when {
                topic.active -> Working()
                fresh -> Box(Modifier.size(10.dp).background(HomeColors.Accent, CircleShape))
                topic.status == "done" -> ControlPictogram(CheckIcon, HomeColors.Muted, Modifier.size(18.dp))
                else -> ControlPictogram(StopIcon, HomeColors.Muted, Modifier.size(18.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(topic.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (fresh) FontWeight.SemiBold else null)
            message?.steps?.lastOrNull()?.let {
                Text(readableStep(it), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            }
            val state = when (topic.status) {
                "queued" -> "waiting for its turn"
                "running" -> message?.let { "working for ${jobTime(elapsed(it, now))}" } ?: "working"
                "cancelled" -> "stopped"
                "failed" -> "failed"
                else -> null
            }
            Text(listOfNotNull(AgentNames[topic.agent] ?: topic.agent, state,
                if (topic.active) null else age(topic.updated, maxOf(now, topic.updated))).joinToString(" · "),
                color = if (topic.status == "failed") MaterialTheme.colorScheme.error else HomeColors.Muted,
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Working() = CircularProgressIndicator(
    Modifier.size(18.dp).semantics { contentDescription = "Working" }, color = HomeColors.Accent, strokeWidth = 2.dp, trackColor = HomeColors.Divider,
)

private fun elapsed(message: AgentMessage, now: Long) =
    ((message.finished ?: now) - (message.started ?: message.created)).coerceAtLeast(0)

// One chat, over the full window

@Composable
private fun ChatPage(chat: AgentChat, now: Long, modifier: Modifier) {
    val owner = chat.talk?.messages?.lastOrNull()?.agent
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(BackIcon, "Back to all chats", onClick = chat::close)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(chat.talk?.title ?: if (chat.openId == null) "New chat" else "Loading…",
                    style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                owner?.let {
                    Text(listOfNotNull(AgentNames[it] ?: it, chat.status?.agents?.get(it)?.model).joinToString(" · "),
                        color = HomeColors.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (chat.openId == null) Spacer(Modifier.size(48.dp)) else IconAction(PlusIcon, "New chat") { chat.open(null) }
        }
        Column(Modifier.weight(1f).padding(horizontal = ScreenMargin)) {
            OfflineNote(chat)
            Messages(chat, now, Modifier.weight(1f))
        }
        Composer(chat)
    }
}

@Composable
private fun Messages(chat: AgentChat, now: Long, modifier: Modifier) {
    val messages = chat.talk?.messages.orEmpty()
    if (messages.isEmpty()) {
        Spacer(modifier.fillMaxWidth())
        return
    }
    val list = rememberLazyListState()
    // The list would hold its place when a question is added, so go to the new one.
    LaunchedEffect(messages.last().id) { list.scrollToItem(0) }
    // Reversed, so that the list starts at the newest message and stays there while an answer grows.
    LazyColumn(
        modifier.fillMaxWidth(), list, reverseLayout = true, contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.Top),
    ) {
        items(messages.asReversed(), key = { it.id }) { message ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    SelectionContainer {
                        Text(message.text, Modifier.padding(start = 48.dp).background(HomeColors.Tint, BubbleShape)
                            .padding(horizontal = 16.dp, vertical = 10.dp))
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
    val steps = remember(message.steps) { message.steps.map(::readableStep) }
    if (message.active) {
        Progress(message, steps, now, showingSteps) { showingSteps = true }
        return
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val worked = "Worked for ${jobTime(elapsed(message, now))}"
        if (steps.isEmpty()) Text(worked, color = HomeColors.Muted, style = MaterialTheme.typography.bodyMedium) else {
            Row(
                Modifier.clickable(role = Role.Button, onClickLabel = "Show steps") { showingSteps = !showingSteps }.heightIn(min = 40.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("$worked, ${if (steps.size == 1) "1 step" else "${steps.size} steps"}", color = HomeColors.Muted,
                    style = MaterialTheme.typography.bodyMedium)
                ExpandChevron(showingSteps)
            }
            if (showingSteps) ExpandedInset { steps.forEach { Text(it, style = MaterialTheme.typography.bodySmall) } }
        }
        if (message.answer.isNotBlank()) {
            val text = remember(message.answer) { formatAnswer(message.answer) }
            SelectionContainer { Text(text) }
        }
        when (message.status) {
            "cancelled" -> Text("Stopped", color = HomeColors.Muted)
            "failed" -> Text(message.error.ifBlank { "The job failed" }, color = MaterialTheme.colorScheme.error)
        }
        if (message.answer.isNotBlank()) {
            val context = LocalContext.current
            IconAction(CopyIcon, "Copy answer", Modifier.offset(x = (-12).dp), HomeColors.Muted) {
                copy(context, message.answer)
            }
        }
    }
}

/** The steps of a running job, newest last. The one it works on has the turning mark. */
@Composable
private fun Progress(message: AgentMessage, steps: List<String>, now: Long, showingAll: Boolean, showAll: () -> Unit) {
    HomeCard {
        Column(Modifier.padding(CardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val shown = if (showingAll) steps else steps.takeLast(StepsShown)
            if (shown.size < steps.size) {
                Text("${steps.size - shown.size} earlier steps", Modifier.fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = "Show all steps", onClick = showAll).padding(vertical = 4.dp),
                    color = HomeColors.Accent, style = MaterialTheme.typography.bodyMedium)
            }
            val waiting = if (message.status == "queued") "Waiting for its turn" else "Thinking…"
            shown.ifEmpty { listOf(waiting) }.let { lines ->
                lines.forEachIndexed { index, line ->
                    val current = index == lines.lastIndex
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                            if (current) Working() else ControlPictogram(CheckIcon, HomeColors.Accent, Modifier.size(18.dp))
                        }
                        Text(line, Modifier.weight(1f), maxLines = if (current) 3 else 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium, fontWeight = if (current) FontWeight.Medium else null)
                    }
                }
            }
            Text("${AgentNames[message.agent] ?: message.agent} · ${jobTime(elapsed(message, now))}", color = HomeColors.Muted,
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Composer(chat: AgentChat) {
    val last = chat.talk?.messages?.lastOrNull()
    val working = last?.active == true
    val focus = remember { FocusRequester() }
    // A new chat starts with the keyboard open.
    LaunchedEffect(chat.openId == null) { if (chat.openId == null) focus.requestFocus() }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        chat.refused?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        Surface(shape = ComposerShape, color = HomeColors.Card, contentColor = HomeColors.Ink, shadowElevation = 2.dp) {
            Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val name = last?.let { AgentNames[it.agent] ?: it.agent }
                BasicTextField(
                    chat.draft, { chat.draft = it }, Modifier.fillMaxWidth().padding(end = 8.dp).focusRequester(focus), maxLines = 6,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = HomeColors.Ink), cursorBrush = SolidColor(HomeColors.Accent),
                    decorationBox = { field ->
                        Box {
                            if (chat.draft.isEmpty()) {
                                Text(if (name == null) "Ask anything" else "Reply to $name", color = HomeColors.Muted)
                            }
                            field()
                        }
                    },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        if (chat.openId == null) AgentPicker(chat)
                        else if (working) Text("$name is working", color = HomeColors.Muted, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (working) RoundAction(StopIcon, "Stop", HomeColors.Ink, !chat.sending, chat::stop)
                    else RoundAction(SendIcon, "Send", HomeColors.Accent,
                        !chat.sending && chat.draft.isNotBlank() && (chat.openId == null || last != null), chat::send)
                }
            }
        }
    }
}

@Composable
private fun RoundAction(path: String, label: String, color: Color, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }.padding(2.dp).background(if (enabled) color else HomeColors.Tint, CircleShape),
        contentAlignment = Alignment.Center,
    ) { ControlPictogram(path, if (enabled) Color.White else HomeColors.Muted, Modifier.size(22.dp)) }
}

/** The choice for a new chat. It opens a sheet with the models and the limits. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AgentPicker(chat: AgentChat) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.offset(x = (-8).dp).clip(CircleShape).background(HomeColors.Inset)
            .clickable(role = Role.Button, onClickLabel = "Choose the agent") { open = true }
            .heightIn(min = 44.dp).padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(AgentNames[chat.choice] ?: "Auto", style = MaterialTheme.typography.titleSmall)
        ExpandChevron(open)
    }
    if (open) {
        ModalBottomSheet(onDismissRequest = { open = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = HomeColors.Screen) {
            AgentChoices(chat.status, chat.choice) { chat.choice = it; open = false }
        }
    }
}

@Composable
internal fun AgentChoices(status: AgentStatus?, choice: String, choose: (String) -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = ScreenMargin).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(CardGap)) {
        Text("Who answers?", Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.titleLarge)
        (listOf("auto") + AgentNames.keys).forEach { id ->
            val info = status?.agents?.get(id)
            val note = if (id == "auto") status?.let { "would pick ${AgentNames[it.auto] ?: it.auto} now" } else info?.model
            Column(
                Modifier.fillMaxWidth().clip(CardShape).background(if (id == choice) HomeColors.Tint else HomeColors.Card)
                    .selectable(id == choice, role = Role.RadioButton) { choose(id) }.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(AgentNames[id] ?: "Auto", style = MaterialTheme.typography.titleMedium)
                    Text(note.orEmpty(), Modifier.weight(1f), color = HomeColors.Muted, style = MaterialTheme.typography.bodyMedium)
                    if (id == choice) ControlPictogram(CheckIcon, HomeColors.Accent, Modifier.size(20.dp))
                }
                if (id != "auto") Limits(info)
            }
        }
        Text("The chat then stays with that agent.", color = HomeColors.Muted, style = MaterialTheme.typography.bodyMedium)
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
