package com.blez.caloriestracker.feature.voice.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.model.MealType
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.core.ui.Stepper
import com.blez.caloriestracker.core.voice.MicButton
import com.blez.caloriestracker.core.voice.rememberVoiceInput
import kotlin.math.roundToInt

@Composable
internal fun VoiceSheet(vm: VoiceViewModel, onNav: (VoiceNav) -> Unit) {
    val phase by vm.phase.collectAsStateWithLifecycle()
    val mic = rememberVoiceInput(onResult = vm::heard, onError = vm::failed)
    LaunchedEffect(Unit) { vm.nav.collect(onNav) }
    // Start listening as soon as the sheet opens, and again on "Retry".
    LaunchedEffect(phase) { if (phase is VoicePhase.Listening) mic.start() }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Gb.spec.surface)
            .heightIn(max = 620.dp).verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Talk to Buddy", style = Gb.type.title, color = Gb.spec.text, modifier = Modifier.weight(1f))
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).clickable { mic.cancel(); onNav(VoiceNav.Close) }.semantics { contentDescription = "Close" },
                contentAlignment = Alignment.Center,
            ) { Icon(GbIcons.Close, null, tint = Gb.spec.textMuted) }
        }
        when (val p = phase) {
            VoicePhase.Listening -> Listening(mic.partial, mic.listening, vm.hint) { MicButton(mic, size = 76.dp) }
            is VoicePhase.Thinking -> Heard(p.heard, "Understanding…")
            is VoicePhase.Food -> FoodCard(p, vm)
            is VoicePhase.Water -> {
                Heard(p.heard, null)
                Text("Add ${p.ml} ml of water?", style = Gb.type.title, color = Gb.spec.text)
                Buttons("Add water", vm::saveWater, vm::listenAgain)
            }
            is VoicePhase.Message -> {
                p.heard?.let { Heard(it, null) }
                Text(p.text, style = Gb.type.body, color = Gb.spec.text)
                p.action?.let { a -> PrimaryButton(a.label, { vm.action(a) }) }
                SecondaryButton("Try again", vm::listenAgain, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Listening(partial: String, listening: Boolean, hint: String, mic: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            partial.ifEmpty { if (listening) "Listening…" else "Tap the mic and speak" },
            style = Gb.type.title, color = if (partial.isEmpty()) Gb.spec.textMuted else Gb.spec.text, textAlign = TextAlign.Center,
        )
        mic()
        Text(hint, style = Gb.type.label, color = Gb.spec.textMuted, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Heard(text: String, status: String?) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("“$text”", style = Gb.type.body, color = Gb.spec.textMuted)
        status?.let { Text(it, style = Gb.type.bodyStrong, color = Gb.spec.accent) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FoodCard(p: VoicePhase.Food, vm: VoiceViewModel) {
    Heard(p.heard, null)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MealType.entries.forEach { m -> ChoiceChip(m.label, p.draft.meal == m, { vm.meal(m) }) }
    }
    p.draft.lines.forEachIndexed { i, l ->
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Gb.spec.surfaceHigh).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    val f = l.food
                    if (f != null) {
                        Text(f.name, style = Gb.type.bodyStrong, color = Gb.spec.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${portionText(l.portions)} × ${f.portionLabel} · ${(f.kcal * l.portions).roundToInt()} kcal · ${(f.proteinG * l.portions).roundToInt()} g protein",
                            style = Gb.type.label, color = Gb.spec.textMuted,
                        )
                    } else {
                        Text("“${l.said.name}”", style = Gb.type.bodyStrong, color = Gb.spec.text)
                        Text("Not found — pick one below or remove", style = Gb.type.label, color = Gb.spec.textMuted)
                    }
                }
                if (l.food != null) Stepper(portionText(l.portions), { vm.portions(i, -0.5) }, { vm.portions(i, 0.5) })
                Box(
                    Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).clickable { vm.remove(i) }.semantics { contentDescription = "Remove" },
                    contentAlignment = Alignment.Center,
                ) { Icon(GbIcons.Close, null, tint = Gb.spec.textMuted, modifier = Modifier.size(18.dp)) }
            }
            if (l.alternatives.isNotEmpty()) {
                Text(if (l.food == null) "Did you mean" else "Or", style = Gb.type.label, color = Gb.spec.textMuted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    l.alternatives.take(3).forEach { alt -> ChoiceChip(alt.name, false, { vm.swap(i, alt) }) }
                }
            }
        }
    }
    Text(
        "Total ${p.draft.kcal.roundToInt()} kcal · ${p.draft.protein.roundToInt()} g protein",
        style = Gb.type.bodyStrong, color = Gb.spec.text,
    )
    Buttons("Save to ${p.draft.meal.label.lowercase()}", vm::saveFood, vm::listenAgain, enabled = p.draft.lines.any { it.food != null })
}

@Composable
private fun Buttons(save: String, onSave: () -> Unit, onRetry: () -> Unit, enabled: Boolean = true) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SecondaryButton("Retry", onRetry, Modifier.weight(1f))
        PrimaryButton(save, onSave, Modifier.weight(2f), enabled = enabled)
    }
}

private fun portionText(p: Double) = if (p % 1.0 == 0.0) "${p.toInt()}" else "%.2f".format(p).trimEnd('0').trimEnd('.')
