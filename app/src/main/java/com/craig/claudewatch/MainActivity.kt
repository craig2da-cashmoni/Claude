package com.craig.claudewatch

import android.app.Activity
import android.app.RemoteInput
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.AutoCenteringParams
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListAnchorType
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.CompactChip
import androidx.wear.compose.material.ListHeader
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Switch
import androidx.wear.compose.material.Text
import androidx.wear.compose.material.TimeText
import androidx.wear.compose.material.ToggleChip
import androidx.wear.input.RemoteInputIntentHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val ClaudeOrange = Color(0xFFD97757)
private val UserBubble = Color(0xFF3A2A24)
private val ClaudeBubble = Color(0xFF202124)
private val ErrorRed = Color(0xFFFF8A80)

private val WatchColors = Colors(
    primary = ClaudeOrange,
    primaryVariant = ClaudeOrange,
    onPrimary = Color.Black,
    secondary = ClaudeOrange,
    onSecondary = Color.Black,
)

private const val INPUT_KEY = "input"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ClaudeWatchApp() }
    }
}

private fun keyboardIntent(label: String): Intent {
    val input = RemoteInput.Builder(INPUT_KEY).setLabel(label).build()
    val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
    RemoteInputIntentHelper.putRemoteInputsExtra(intent, listOf(input))
    return intent
}

private fun readKeyboardResult(data: Intent?): String? =
    data?.let { RemoteInput.getResultsFromIntent(it) }
        ?.getCharSequence(INPUT_KEY)?.toString()?.trim()?.takeIf { it.isNotEmpty() }

/** Only sends completed question/answer pairs plus the newest question to the API. */
private fun apiHistory(all: List<ChatMessage>): List<ChatMessage> {
    val out = mutableListOf<ChatMessage>()
    all.forEachIndexed { i, m ->
        when (m.role) {
            "user" -> {
                val next = all.getOrNull(i + 1)
                if (next == null || next.role == "assistant") out.add(m)
            }
            "assistant" -> out.add(m)
        }
    }
    return out.takeLast(20).dropWhile { it.role != "user" }
}

@Composable
fun ClaudeWatchApp() {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    val speaker = remember { Speaker(context) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }

    var apiKey by remember { mutableStateOf(prefs.apiKey) }
    var model by remember { mutableStateOf(prefs.model) }
    var speak by remember { mutableStateOf(prefs.speak) }
    var webSearch by remember { mutableStateOf(prefs.webSearch) }
    var showSettings by remember { mutableStateOf(apiKey.isBlank()) }

    val messages = remember { mutableStateListOf<ChatMessage>() }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun send(text: String) {
        val q = text.trim()
        if (q.isEmpty() || busy) return
        speaker.stop()
        messages.add(ChatMessage("user", q))
        val history = apiHistory(messages.toList())
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { ClaudeClient.send(apiKey, model, history, webSearch) }
            }
            busy = false
            result
                .onSuccess { reply ->
                    messages.add(ChatMessage("assistant", reply))
                    if (speak) speaker.speak(reply)
                }
                .onFailure { e ->
                    messages.add(ChatMessage("error", e.message ?: "Something went wrong"))
                }
        }
    }

    val askKeyboard = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res -> readKeyboardResult(res.data)?.let { send(it) } }

    val askVoice = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()?.let { send(it) }
        }
    }

    val keyEntry = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        readKeyboardResult(res.data)?.let {
            prefs.apiKey = it
            apiKey = prefs.apiKey
        }
    }

    fun startVoice() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask Claude")
        try {
            askVoice.launch(intent)
        } catch (e: ActivityNotFoundException) {
            // No speech service: fall back to the watch keyboard (which has its own mic button)
            askKeyboard.launch(keyboardIntent("Ask Claude"))
        }
    }

    MaterialTheme(colors = WatchColors) {
        if (showSettings) {
            BackHandler { showSettings = false }
            SettingsScreen(
                apiKey = apiKey,
                model = model,
                speak = speak,
                webSearch = webSearch,
                onEditKey = { keyEntry.launch(keyboardIntent("Paste API key")) },
                onCycleModel = {
                    val ids = Prefs.MODELS.map { it.id }
                    val next = ids[(ids.indexOf(model) + 1).mod(ids.size)]
                    prefs.model = next
                    model = next
                },
                onSpeak = { prefs.speak = it; speak = it; if (!it) speaker.stop() },
                onWebSearch = { prefs.webSearch = it; webSearch = it },
                onDone = { showSettings = false },
            )
        } else {
            ChatScreen(
                messages = messages,
                busy = busy,
                onSpeak = { startVoice() },
                onType = { askKeyboard.launch(keyboardIntent("Ask Claude")) },
                onNewChat = { speaker.stop(); messages.clear() },
                onSettings = { showSettings = true },
                onTapReply = { text -> if (speaker.isSpeaking()) speaker.stop() else speaker.speak(text) },
            )
        }
    }
}

@Composable
private fun ChatScreen(
    messages: List<ChatMessage>,
    busy: Boolean,
    onSpeak: () -> Unit,
    onType: () -> Unit,
    onNewChat: () -> Unit,
    onSettings: () -> Unit,
    onTapReply: (String) -> Unit,
) {
    val listState = rememberScalingLazyListState()

    // Jump to the newest message (header is item 0, messages start at item 1)
    LaunchedEffect(messages.size, busy) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(if (busy) messages.size + 1 else messages.size)
        }
    }

    Scaffold(
        timeText = { TimeText() },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) },
    ) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            anchorType = ScalingLazyListAnchorType.ItemStart,
            autoCentering = AutoCenteringParams(itemIndex = 0),
        ) {
            item { ListHeader { Text("Claude", color = ClaudeOrange) } }

            if (messages.isEmpty()) {
                item {
                    Text(
                        "Tap Speak and ask me anything",
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.caption1,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }

            items(messages.size) { i ->
                val m = messages[i]
                MessageBubble(m, onTap = { if (m.role == "assistant") onTapReply(m.text) })
            }

            if (busy) {
                item {
                    Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            indicatorColor = ClaudeOrange,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
            }

            item {
                Chip(
                    onClick = onSpeak,
                    enabled = !busy,
                    label = { Text("🎤  Speak") },
                    colors = ChipDefaults.primaryChipColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Chip(
                    onClick = onType,
                    enabled = !busy,
                    label = { Text("⌨  Type") },
                    colors = ChipDefaults.secondaryChipColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (messages.isNotEmpty()) {
                item {
                    CompactChip(
                        onClick = onNewChat,
                        label = { Text("New chat") },
                        colors = ChipDefaults.secondaryChipColors(),
                    )
                }
            }
            item {
                CompactChip(
                    onClick = onSettings,
                    label = { Text("Settings") },
                    colors = ChipDefaults.secondaryChipColors(),
                )
            }
        }
    }
}

@Composable
private fun MessageBubble(m: ChatMessage, onTap: () -> Unit) {
    val (bg, fg, align) = when (m.role) {
        "user" -> Triple(UserBubble, ClaudeOrange, TextAlign.End)
        "error" -> Triple(Color(0xFF3B1F1F), ErrorRed, TextAlign.Center)
        else -> Triple(ClaudeBubble, Color.White, TextAlign.Start)
    }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .clickable(onClick = onTap)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = m.text,
            color = fg,
            textAlign = align,
            style = MaterialTheme.typography.body2,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SettingsScreen(
    apiKey: String,
    model: String,
    speak: Boolean,
    webSearch: Boolean,
    onEditKey: () -> Unit,
    onCycleModel: () -> Unit,
    onSpeak: (Boolean) -> Unit,
    onWebSearch: (Boolean) -> Unit,
    onDone: () -> Unit,
) {
    val listState = rememberScalingLazyListState()
    val maskedKey = when {
        apiKey.isBlank() -> "Not set — tap to add"
        apiKey.length > 12 -> apiKey.take(7) + "…" + apiKey.takeLast(4)
        else -> "Set"
    }
    Scaffold(
        timeText = { TimeText() },
        positionIndicator = { PositionIndicator(scalingLazyListState = listState) },
    ) {
        ScalingLazyColumn(modifier = Modifier.fillMaxSize(), state = listState) {
            item { ListHeader { Text("Settings", color = ClaudeOrange) } }
            item {
                Chip(
                    onClick = onEditKey,
                    label = { Text("API key") },
                    secondaryLabel = { Text(maskedKey) },
                    colors = ChipDefaults.secondaryChipColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Chip(
                    onClick = onCycleModel,
                    label = { Text("Model") },
                    secondaryLabel = { Text(Prefs.labelFor(model)) },
                    colors = ChipDefaults.secondaryChipColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                ToggleChip(
                    checked = speak,
                    onCheckedChange = onSpeak,
                    label = { Text("Read replies aloud") },
                    toggleControl = { Switch(checked = speak) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                ToggleChip(
                    checked = webSearch,
                    onCheckedChange = onWebSearch,
                    label = { Text("Web search") },
                    toggleControl = { Switch(checked = webSearch) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Chip(
                    onClick = onDone,
                    label = { Text("Done") },
                    colors = ChipDefaults.primaryChipColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
