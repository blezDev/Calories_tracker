package com.blez.caloriestracker.feature.body.impl.injury

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.model.BodyArea
import com.blez.caloriestracker.core.model.Injury
import com.blez.caloriestracker.core.ui.BodyDiagram
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.ProgressBar
import com.blez.caloriestracker.core.ui.bodyBaseColor
import com.blez.caloriestracker.feature.body.impl.TopBar
import com.blez.caloriestracker.feature.body.impl.short
import java.time.LocalDate

private val painWords = listOf("Gone", "Barely", "Mild", "Medium", "Bad", "Severe")
private val recovery = listOf(3 to "3 days", 7 to "1 week", 14 to "2 weeks", 28 to "4 weeks", 42 to "6 weeks")

@Composable
internal fun InjuryScreen(vm: InjuryViewModel, onBack: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    var picked by remember { mutableStateOf<BodyArea?>(null) }
    Column(Modifier.fillMaxSize().background(Gb.spec.background)) {
    TopBar("Injury log", onBack)
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!s.loading && s.open.isEmpty()) {
            item {
                Text(
                    "No active injuries. Log a niggle here and Gym Buddy holds the weight on lifts that load it, offers safe swaps and checks in daily.",
                    style = Gb.type.body, color = Gb.spec.textMuted, modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
        items(s.open, key = { it.id }) { OpenCard(it, s.today, vm) }
        item { NewInjury(picked, s.open, onPick = { picked = it }, onSave = { a, p, d, n -> vm.add(a, p, d, n); picked = null }) }
        if (s.history.isNotEmpty()) {
            item { Box(Modifier.padding(horizontal = 16.dp)) { Overline("History") } }
            items(s.history, key = { it.id }) { HistoryRow(it, vm) }
        }
        item {
            Text(
                "Gym Buddy is not a medical tool and cannot diagnose. If pain is sharp, getting worse or lasts, see a physiotherapist or doctor.",
                style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
    }
}

@Composable
private fun painColor(p: Int): Color = when {
    p <= 1 -> Gb.spec.accent
    p <= 3 -> Gb.spec.warning
    else -> Gb.spec.danger
}

@Composable
private fun OpenCard(i: Injury, today: Long, vm: InjuryViewModel) {
    val day = i.day(today)
    GbCard(Modifier.padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(i.area.label, style = Gb.type.title, color = Gb.spec.text)
                Text(
                    "Day $day of ${i.expectedDays} · since ${LocalDate.ofEpochDay(i.startEpochDay).short()}",
                    style = Gb.type.label, color = Gb.spec.textMuted,
                )
            }
            Text("Pain ${i.pain}/5", style = Gb.type.bodyStrong, color = painColor(i.pain))
        }
        ProgressBar((day.toFloat() / i.expectedDays).coerceIn(0f, 1f), Gb.spec.accent)
        if (i.notes.isNotBlank()) Text(i.notes, style = Gb.type.label, color = Gb.spec.text)
        val checked = i.checkIns.firstOrNull { it.epochDay == today }?.pain
        Text(
            if (checked != null) "Today: ${painWords[checked].lowercase()}. Tap to change." else "How's your ${i.area.label.lowercase()} today?",
            style = Gb.type.bodyStrong, color = Gb.spec.text,
        )
        PainRow(selected = checked, from = 0) { vm.checkIn(i.id, it) }
        if (i.seePro(today)) {
            Text(
                (if (i.pain >= 4) "Pain this high is worth getting checked. " else "This has lasted over two weeks. ") +
                    "Please see a physio or doctor. Gym Buddy can't diagnose injuries.",
                style = Gb.type.label, color = Gb.spec.danger,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Gb.spec.danger.copy(alpha = 0.12f)).padding(10.dp),
            )
        }
        Text(
            "Lifts that load it: weight held, a warning in the logger, and safe swaps on program days.",
            style = Gb.type.label, color = Gb.spec.textMuted,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TextAction("Mark healed", Gb.spec.accent) { vm.close(i.id) }
            var confirm by remember { mutableStateOf(false) }
            TextAction("Delete", Gb.spec.textMuted) { confirm = true }
            if (confirm) androidx.compose.material3.AlertDialog(
                onDismissRequest = { confirm = false },
                title = { Text("Delete ${i.area.label.lowercase()} entry?") },
                text = { Text("It and its check-ins are removed. Use \"Mark healed\" to keep it in your history.") },
                confirmButton = { androidx.compose.material3.TextButton({ confirm = false; vm.delete(i.id) }) { Text("Delete", color = Gb.spec.danger) } },
                dismissButton = { androidx.compose.material3.TextButton({ confirm = false }) { Text("Cancel") } },
            )
        }
    }
}

@Composable
private fun TextAction(label: String, color: Color, onClick: () -> Unit) {
    Text(label, style = Gb.type.bodyStrong, color = color, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 6.dp, horizontal = 2.dp))
}

@Composable
private fun PainRow(selected: Int?, from: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (from..5).forEach { n ->
            val on = n == selected
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (on) painColor(n) else Gb.spec.surfaceHigh)
                    .clickable(role = Role.RadioButton) { onPick(n) }.padding(vertical = 6.dp)
                    .semantics { contentDescription = "Pain $n of 5, ${painWords[n]}" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("$n", style = Gb.type.bodyStrong, color = if (on) Gb.spec.onAccent else Gb.spec.text)
                Text(
                    painWords[n], style = Gb.type.label.copy(fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp)),
                    color = if (on) Gb.spec.onAccent else Gb.spec.textMuted, maxLines = 1, softWrap = false,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewInjury(picked: BodyArea?, open: List<Injury>, onPick: (BodyArea) -> Unit, onSave: (BodyArea, Int, Int, String) -> Unit) {
    val base = bodyBaseColor()
    val hurt = Gb.spec.danger
    val pick = Gb.spec.accent
    val openAreas = open.map { it.area }.toSet()
    GbCard(Modifier.padding(horizontal = 16.dp)) {
        Overline("Log an injury")
        Text("Tap where it hurts: a muscle or a joint ring.", style = Gb.type.label, color = Gb.spec.textMuted)
        BodyDiagram(
            Modifier.fillMaxWidth().height(320.dp),
            fill = { g ->
                val a = BodyArea.Muscle(g)
                when { a == picked -> pick; a in openAreas -> hurt.copy(alpha = 0.8f); else -> base }
            },
            showJoints = true,
            jointFill = { j ->
                val a = BodyArea.JointArea(j)
                when { a == picked -> pick; a in openAreas -> hurt; else -> Color.Transparent }
            },
            description = "Body diagram. Tap a muscle or joint to log an injury.",
            onTap = onPick,
        )
        if (picked != null) {
            var pain by remember(picked) { mutableIntStateOf(2) }
            var days by remember(picked) { mutableIntStateOf(7) }
            var notes by remember(picked) { mutableStateOf("") }
            Text(picked.label, style = Gb.type.title, color = Gb.spec.text)
            Text("Pain now", style = Gb.type.bodyStrong, color = Gb.spec.text)
            PainRow(selected = pain, from = 1) { pain = it }
            Text("Expected recovery", style = Gb.type.bodyStrong, color = Gb.spec.text)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                recovery.forEach { (d, label) ->
                    com.blez.caloriestracker.core.ui.ChoiceChip(label, days == d, { days = d })
                }
            }
            OutlinedTextField(
                notes, { notes = it.take(200) }, Modifier.fillMaxWidth(),
                label = { Text("Notes (optional)") }, placeholder = { Text("e.g. tweaked on squats, hurts going downstairs") },
            )
            PrimaryButton("Save", { onSave(picked, pain, days, notes) })
        }
    }
}

@Composable
private fun HistoryRow(i: Injury, vm: InjuryViewModel) {
    GbCard(Modifier.padding(horizontal = 16.dp), padding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(i.area.label, style = Gb.type.bodyStrong, color = Gb.spec.text)
                val end = i.closedEpochDay ?: i.startEpochDay
                Text(
                    "${LocalDate.ofEpochDay(i.startEpochDay).short()} – ${LocalDate.ofEpochDay(end).short()} · ${end - i.startEpochDay + 1} days",
                    style = Gb.type.label, color = Gb.spec.textMuted,
                )
            }
            TextAction("Reopen", Gb.spec.accent) { vm.reopen(i.id) }
        }
        // Pain timeline: one dot per check-in, height = pain.
        val points = listOf(i.startPain) + i.checkIns.map { it.pain }
        Row(Modifier.height(28.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
            points.takeLast(40).forEach { p ->
                Box(Modifier.size(width = 6.dp, height = (4 + p * 4).dp).clip(RoundedCornerShape(3.dp)).background(painColor(p)))
            }
        }
    }
}
