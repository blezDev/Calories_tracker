package com.blez.caloriestracker.feature.coach.impl

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.model.AssistantStatus
import com.blez.caloriestracker.core.model.ChatTurn
import com.blez.caloriestracker.core.ui.BuddyMascot
import com.blez.caloriestracker.core.ui.BuddyMood
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CoachScreen(vm: CoachViewModel, onBack: () -> Unit, onSetup: () -> Unit) {
    val context = LocalContext.current
    val turns by vm.turns.collectAsStateWithLifecycle()
    val replying by vm.replying.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val draft by vm.draft.collectAsStateWithLifecycle()
    var speakReplies by rememberSaveable { mutableStateOf(vm.askedByVoice) }
    var talkMode by rememberSaveable { mutableStateOf(false) }
    var voiceError by remember { mutableStateOf<String?>(null) }
    val input = com.blez.caloriestracker.core.voice.rememberVoiceInput(
        onResult = { voiceError = null; vm.send(it) },
        onError = { voiceError = it; talkMode = false },
    )
    val speech = object {
        val listening get() = input.listening
        val partial get() = input.partial
        val level get() = input.level
        val canListen get() = input.available
        val onDevice get() = input.speech.onDevice
        fun stopListening() = input.cancel()
        fun stopSpeaking() = vm.voice.stop()
    }
    fun mic() { vm.voice.stop(); input.toggle() }
    DisposableEffect(Unit) { onDispose { vm.voice.stop() } }
    // Talk mode: read the answer, then listen for the next question.
    LaunchedEffect(Unit) {
        vm.finished.collect { reply ->
            if (speakReplies || talkMode) vm.voice.speak(reply) { if (talkMode) input.start() }
        }
    }

    val list = rememberLazyListState()
    LaunchedEffect(turns.size, turns.lastOrNull()?.text?.length) { if (turns.isNotEmpty()) list.animateScrollToItem(turns.size) }

    Column(Modifier.fillMaxSize().background(Gb.spec.background).imePadding()) {
        Row(Modifier.statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(GbIcons.Back, "Back", onClick = onBack)
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text("Coach", style = Gb.type.headline, color = Gb.spec.text)
                Text(statusLine(status, speech.onDevice), style = Gb.type.label, color = Gb.spec.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            RoundIcon(
                GbIcons.Headset, if (talkMode) "Talk mode on" else "Talk mode off", active = talkMode,
                onClick = {
                    talkMode = !talkMode
                    if (talkMode) { speakReplies = true; if (!replying) mic() } else { speech.stopListening(); speech.stopSpeaking() }
                },
            )
            RoundIcon(
                if (speakReplies) GbIcons.Speaker else GbIcons.SpeakerOff, if (speakReplies) "Read replies aloud: on" else "Read replies aloud: off",
                active = speakReplies,
                onClick = { speakReplies = !speakReplies; if (!speakReplies) speech.stopSpeaking() },
            )
            if (turns.isNotEmpty()) {
                Text(
                    "New", style = Gb.type.bodyStrong, color = Gb.spec.accent,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(enabled = !replying) { speech.stopSpeaking(); vm.newChat() }.padding(10.dp),
                )
            }
        }

        val unavailable = status?.let { !it.enabled || it.engine == null } ?: false
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = list,
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (unavailable) item { SetupCard(status, onSetup) }
            if (turns.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        BuddyMascot(BuddyMood.HAPPY, size = 72.dp)
                        Text("Ask me about food or training", style = Gb.type.title, color = Gb.spec.text)
                        Text(
                            "I know today's calories, protein, workouts and injuries. Everything stays on your phone.",
                            style = Gb.type.label, color = Gb.spec.textMuted,
                        )
                    }
                }
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // With the AI off, only questions about your logs work (they're answered by rules).
                        vm.starters.filter { !unavailable || vm.isDataQuestion(it) }.forEach { q ->
                            Text(
                                q, style = Gb.type.label, color = Gb.spec.text,
                                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Gb.spec.surface)
                                    .clickable { vm.send(q) }.padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
            itemsIndexed(turns) { i, t ->
                val writing = replying && i == turns.lastIndex && !t.fromUser
                Bubble(t, writing, status?.ready == true)
            }
            item { Box(Modifier.size(1.dp)) }
        }

        voiceError?.let { Text(it, style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
        InputBar(
            text = if (speech.listening) speech.partial.ifEmpty { "Listening…" } else draft,
            listening = speech.listening,
            level = speech.level,
            replying = replying,
            enabled = true,
            aiOff = unavailable,
            canListen = speech.canListen,
            onText = { vm.draft.value = it },
            onSend = { vm.send() },
            onStop = vm::stop,
            onMic = { mic() },
        )
    }
}

private fun statusLine(s: AssistantStatus?, onDeviceVoice: Boolean): String = when {
    s == null -> "…"
    !s.enabled || s.engine == null -> "AI is off"
    s.reason != null && !s.ready -> "${s.engine} · ${s.reason.orEmpty().replaceFirstChar { it.lowercase() }}"
    else -> "${s.engine} · on your phone" + if (onDeviceVoice) " · voice on-device" else ""
}

@Composable
private fun SetupCard(s: AssistantStatus?, onSetup: () -> Unit) {
    GbCard {
        Overline("On-device AI")
        Text("Coach needs a local model", style = Gb.type.title, color = Gb.spec.text)
        Text(
            s?.reason ?: "Download a small model once (from 343 MB). It runs offline and nothing you say leaves the phone.",
            style = Gb.type.label, color = Gb.spec.textMuted,
        )
        PrimaryButton("Set up Smart suggestions", onSetup)
    }
}

@Composable
private fun Bubble(t: ChatTurn, writing: Boolean, ready: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (t.fromUser) Arrangement.End else Arrangement.Start) {
        val shape = if (t.fromUser) RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp) else RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)
        Box(
            Modifier.widthIn(max = 300.dp).clip(shape)
                .background(if (t.fromUser) Gb.spec.accent else Gb.spec.surface)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            val text = when {
                t.text.isNotEmpty() -> t.text + if (writing) " ▍" else ""
                writing && !ready -> "Waking up the model…"
                writing -> "Thinking…"
                else -> ""
            }
            Text(
                text, style = Gb.type.body,
                color = if (t.fromUser) Gb.spec.onAccent else if (t.text.isEmpty()) Gb.spec.textMuted else Gb.spec.text,
            )
        }
    }
}

@Composable
private fun InputBar(
    text: String, listening: Boolean, level: Float, replying: Boolean, enabled: Boolean, canListen: Boolean, aiOff: Boolean = false,
    onText: (String) -> Unit, onSend: () -> Unit, onStop: () -> Unit, onMic: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp, 6.dp, 12.dp, 10.dp),
        verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(Gb.spec.surface)
                .border(1.dp, if (listening) Gb.spec.accent else Gb.spec.surface, RoundedCornerShape(26.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (text.isEmpty() && !listening) Text(if (aiOff) "Ask about your logs…" else if (enabled) "Ask your coach…" else "Set up the AI to chat", style = Gb.type.body, color = Gb.spec.textMuted)
            BasicTextField(
                value = text, onValueChange = onText, enabled = enabled && !listening,
                textStyle = Gb.type.body.copy(color = if (listening) Gb.spec.textMuted else Gb.spec.text),
                cursorBrush = SolidColor(Gb.spec.accent), maxLines = 5,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSend() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (canListen) {
            val pulse by animateFloatAsState(if (listening) 1f + level * 0.25f else 1f, label = "mic")
            RoundIcon(GbIcons.Mic, if (listening) "Stop listening" else "Speak", active = listening, size = 52, enabled = enabled && !replying, modifier = Modifier.scale(pulse), onClick = onMic)
        }
        if (replying) RoundIcon(GbIcons.Stop, "Stop", size = 52, onClick = onStop)
        else RoundIcon(GbIcons.Send, "Send", active = text.isNotBlank() && !listening, size = 52, enabled = enabled && text.isNotBlank() && !listening, onClick = onSend)
    }
}

@Composable
private fun RoundIcon(
    icon: ImageVector, label: String, active: Boolean = false, size: Int = 44, enabled: Boolean = true,
    modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    Box(
        modifier.size(size.dp).clip(CircleShape)
            .background(if (active) Gb.spec.accent else if (size > 44) Gb.spec.surface else Gb.spec.background)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (active) Gb.spec.onAccent else if (enabled) Gb.spec.text else Gb.spec.textMuted, modifier = Modifier.size(22.dp))
    }
}
