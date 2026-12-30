package com.blez.caloriestracker.feature.settings.impl

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.tts.TextToSpeech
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.model.AppSettings
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.core.voice.EngineChoice
import com.blez.caloriestracker.core.voice.VoiceChoice
import com.blez.caloriestracker.core.voice.VoiceOutput
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class VoiceSettingsState(
    val settings: AppSettings = AppSettings(),
    val engines: List<EngineChoice> = emptyList(),
    val voices: List<VoiceChoice> = emptyList(),
    val loading: Boolean = true,
)

@HiltViewModel
class VoiceSettingsViewModel @Inject constructor(
    private val users: UserRepository,
    private val voice: VoiceOutput,
) : ViewModel() {
    private val engines = MutableStateFlow<List<EngineChoice>>(emptyList())
    private val voices = MutableStateFlow<List<VoiceChoice>>(emptyList())
    private val loading = MutableStateFlow(true)

    val state: StateFlow<VoiceSettingsState> = combine(users.settings, engines, voices, loading) { s, e, v, l -> VoiceSettingsState(s, e, v, l) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VoiceSettingsState())

    /** Re-reads engines and voices (also after returning from installing new voices). */
    fun refresh() = viewModelScope.launch {
        loading.value = true
        engines.value = voice.engines()
        voices.value = voice.voices()
        loading.value = false
    }

    fun pickEngine(pkg: String?) = viewModelScope.launch {
        users.updateSettings { it.copy(ttsEngine = pkg, ttsVoice = null) }
        voices.value = emptyList()
        kotlinx.coroutines.delay(300) // let the new engine start
        refresh()
    }

    fun pickVoice(name: String?) = viewModelScope.launch {
        users.updateSettings { it.copy(ttsVoice = name) }
        voice.preview(name)
    }

    fun preview(name: String?) = voice.preview(name)
    fun rate(v: Float) = viewModelScope.launch { users.updateSettings { it.copy(speechRate = Math.round(v * 10) / 10f) } }
    fun pitch(v: Float) = viewModelScope.launch { users.updateSettings { it.copy(speechPitch = Math.round(v * 10) / 10f) } }
    fun test() = voice.speak("Rest ninety seconds. Next: bench press, set three of four, sixty kilos, eight reps.")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VoiceSettingsScreen(vm: VoiceSettingsViewModel, onBack: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    // Coming back from the phone's speech settings may bring new voices.
    LaunchedEffect(owner) { owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) { vm.refresh() } }
    fun open(intent: Intent) = try { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: ActivityNotFoundException) {}

    Column(Modifier.fillMaxSize().background(Gb.spec.background)) {
        Row(Modifier.statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center,
            ) { Icon(GbIcons.Back, null, tint = Gb.spec.text) }
            Text("Buddy's voice", style = Gb.type.headline, color = Gb.spec.text, modifier = Modifier.padding(start = 8.dp))
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                GbCard {
                    Overline("How it sounds")
                    // Local while dragging; saved once on release.
                    var rate by remember(s.settings.speechRate) { mutableFloatStateOf(s.settings.speechRate) }
                    var pitch by remember(s.settings.speechPitch) { mutableFloatStateOf(s.settings.speechPitch) }
                    Text("Speed · ${"%.1f".format(rate)}×", style = Gb.type.body, color = Gb.spec.text)
                    Slider(
                        rate, { rate = it }, onValueChangeFinished = { vm.rate(rate) }, valueRange = 0.7f..1.4f,
                        colors = SliderDefaults.colors(thumbColor = Gb.spec.accent, activeTrackColor = Gb.spec.accent, inactiveTrackColor = Gb.spec.surfaceHigh),
                        modifier = Modifier.semantics { contentDescription = "Speed" },
                    )
                    Text("Pitch · ${"%.1f".format(pitch)}", style = Gb.type.body, color = Gb.spec.text)
                    Slider(
                        pitch, { pitch = it }, onValueChangeFinished = { vm.pitch(pitch) }, valueRange = 0.7f..1.3f,
                        colors = SliderDefaults.colors(thumbColor = Gb.spec.accent, activeTrackColor = Gb.spec.accent, inactiveTrackColor = Gb.spec.surfaceHigh),
                        modifier = Modifier.semantics { contentDescription = "Pitch" },
                    )
                    SecondaryButton("Play a sample", vm::test, Modifier.fillMaxWidth())
                }
            }
            if (s.engines.size > 1) {
                item {
                    GbCard {
                        Overline("Speech engine")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ChoiceChip("Phone default", s.settings.ttsEngine == null, { vm.pickEngine(null) })
                            s.engines.forEach { e -> ChoiceChip(e.label, s.settings.ttsEngine == e.pkg, { vm.pickEngine(e.pkg) }) }
                        }
                        Text("Google's engine usually has the most natural voices.", style = Gb.type.label, color = Gb.spec.textMuted)
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Overline("Voices")
                    Text(
                        if (s.loading) "Loading voices…" else if (s.voices.isEmpty()) "No English voices found. Get some below." else "Tap a voice to hear it and use it. Indian English is listed first.",
                        style = Gb.type.label, color = Gb.spec.textMuted,
                    )
                }
            }
            item { VoiceRow("Automatic", "Best offline Indian English voice", s.settings.ttsVoice == null) { vm.pickVoice(null) } }
            items(s.voices, key = { it.name }) { v ->
                VoiceRow(v.label, v.detail, s.settings.ttsVoice == v.name) { vm.pickVoice(v.name) }
            }
            item {
                GbCard {
                    Overline("Get better voices")
                    Text(
                        "Install “Speech Recognition & Synthesis from Google”, then download English (India) high-quality voices in the phone's text-to-speech settings. Offline voices work at the gym without data.",
                        style = Gb.type.label, color = Gb.spec.textMuted,
                    )
                    SecondaryButton("Download voices", { open(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply { s.settings.ttsEngine?.let { setPackage(it) } }) }, Modifier.fillMaxWidth())
                    SecondaryButton("Phone speech settings", { open(Intent("com.android.settings.TTS_SETTINGS")) }, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun VoiceRow(title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Gb.spec.surface)
            .border(2.dp, if (selected) Gb.spec.accent else Gb.spec.surface, RoundedCornerShape(16.dp))
            .clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics { contentDescription = "$title, $detail${if (selected) ", selected" else ""}" },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(GbIcons.Speaker, null, tint = if (selected) Gb.spec.accent else Gb.spec.textMuted, modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Gb.type.bodyStrong, color = Gb.spec.text)
            Text(detail, style = Gb.type.label, color = Gb.spec.textMuted)
        }
        if (selected) Text("In use", style = Gb.type.label, color = Gb.spec.accent)
    }
}
