package com.blez.caloriestracker.feature.workout.impl.logger

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.model.LoggedSet
import com.blez.caloriestracker.core.model.PersonalRecord
import com.blez.caloriestracker.core.model.PrType
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.ProgressBar
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.feature.workout.impl.ExerciseImage
import com.blez.caloriestracker.feature.workout.impl.TopBar
import com.blez.caloriestracker.feature.workout.impl.kg
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
internal fun LoggerScreen(
    vm: LoggerViewModel,
    onBack: () -> Unit,
    onAddExercise: () -> Unit,
    onOpenExercise: (String) -> Unit,
    onFinished: () -> Unit,
    onPlates: (Double) -> Unit,
) {
    val s by vm.state.collectAsStateWithLifecycle()
    var summary by remember { mutableStateOf<FinishSummary?>(null) }
    var confirmFinish by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var prStamp by remember { mutableStateOf<List<PersonalRecord>>(emptyList()) }
    var now by remember { mutableLongStateOf(vm.time.nowMs()) }

    LaunchedEffect(Unit) { while (true) { now = vm.time.nowMs(); delay(1000) } }
    LaunchedEffect(Unit) { vm.finished.collect { r -> if (r == null) onFinished() else summary = r } }
    LaunchedEffect(Unit) { vm.prs.collect { prStamp = it; delay(2600); prStamp = emptyList() } }

    val w = s.workout
    Box(Modifier.fillMaxSize().background(Gb.spec.background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopBar(w?.session?.name ?: "Workout", onBack) {
                if (w != null) {
                    Text(
                        "Finish", style = Gb.type.bodyStrong, color = Gb.spec.onAccent,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Gb.spec.accent)
                            .clickable(role = Role.Button) { confirmFinish = true }.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }
            if (w == null && !s.loading && summary == null) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("No workout running.", style = Gb.type.body, color = Gb.spec.textMuted)
                    PrimaryButton("Start empty workout", vm::start)
                }
                return@Column
            }
            if (w == null) return@Column
            val elapsed = (now - w.session.startedAtMs) / 1000
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Stat("Time", "%d:%02d".format(elapsed / 60, elapsed % 60))
                Stat("Volume", "${kg(s.volumeKg)} kg")
                Stat("Sets", "${s.doneSets}")
            }
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(s.blocks, key = { it.order }) { b ->
                    ExerciseCard(b, s.lastCompletedSetId, vm, onOpenExercise, onPlates)
                }
                item { SecondaryButton("Add exercise", onAddExercise, Modifier.fillMaxWidth()) }
                item {
                    Text(
                        "Discard workout", style = Gb.type.bodyStrong, color = Gb.spec.danger, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { confirmDiscard = true }.padding(12.dp),
                    )
                }
            }
            com.blez.caloriestracker.feature.workout.impl.music.MusicBar(Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            val restEnds = w.session.restEndsAtMs
            if (restEnds != null && restEnds > now) {
                RestBar(((restEnds - now) / 1000).toInt(), w.session.restSeconds, vm)
            }
        }
        AnimatedVisibility(prStamp.isNotEmpty(), enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.Center)) {
            PrStamp(prStamp)
        }
    }

    if (confirmFinish) {
        val open = w?.sets?.count { !it.completed } ?: 0
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            title = { Text("Finish workout?") },
            text = { Text(if (open > 0) "$open unticked set(s) will be removed." else "Nice work. Save it?") },
            confirmButton = { TextButton(onClick = { confirmFinish = false; vm.finish() }) { Text("Finish") } },
            dismissButton = { TextButton(onClick = { confirmFinish = false }) { Text("Keep going") } },
        )
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard this workout?") },
            text = { Text("All sets and any records from it will be deleted.") },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; vm.discard() }) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Cancel") } },
        )
    }
    summary?.let { r ->
        AlertDialog(
            onDismissRequest = { summary = null; onFinished() },
            title = { Text("Workout saved 💪") },
            text = { Text("About ${r.kcal} kcal (± ${r.range}) burned\n${kg(r.volumeKg)} kg total volume") },
            confirmButton = { TextButton(onClick = { summary = null; onFinished() }) { Text("Done") } },
        )
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(label, style = Gb.type.label, color = Gb.spec.textMuted)
        Text(value, style = Gb.type.number, color = Gb.spec.text)
    }
}

@Composable
private fun ExerciseCard(b: ExerciseBlock, lastCompleted: Long?, vm: LoggerViewModel, onOpen: (String) -> Unit, onPlates: (Double) -> Unit) {
    val timed = b.exercise?.isTimed == true
    val weighted = b.exercise?.isWeighted != false
    GbCard(padding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (b.exercise != null) ExerciseImage(b.exercise, Modifier.size(48.dp).clickable { onOpen(b.exercise.id) }, showGoogleLink = false)
            Column(Modifier.weight(1f).clickable { b.exercise?.let { onOpen(it.id) } }) {
                Text(b.name, style = Gb.type.bodyStrong, color = Gb.spec.text, maxLines = 2)
                b.target?.let { t ->
                    Text(
                        if (timed) "Today: hold ${b.sets.firstOrNull()?.durationSec ?: 60} s × ${b.sets.size}"
                        else "Today: " + (t.weightKg?.let { "${kg(it)} kg × " } ?: "") + "${t.reps.first}–${t.reps.last}",
                        style = Gb.type.label, color = Gb.spec.accent,
                    )
                }
            }
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { vm.removeExercise(b.order) }
                    .semantics { contentDescription = "Remove ${b.name}" },
                contentAlignment = Alignment.Center,
            ) { Icon(GbIcons.Close, null, tint = Gb.spec.textMuted, modifier = Modifier.size(18.dp)) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            Header("Set", 34); Header("Previous", 0, Modifier.weight(1f))
            if (timed) Header("Sec", 64) else { if (weighted) Header("kg", 64); Header("Reps", 56) }
            Header("", 48)
        }
        b.sets.forEachIndexed { i, set ->
            SetRow(i, set, b.previous.getOrNull(i), timed, weighted, vm)
            if (set.id == lastCompleted && set.completed && !timed) RirPicker { vm.setRir(set, it) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "+ Add set", style = Gb.type.bodyStrong, color = Gb.spec.accent,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { vm.addSet(b.order) }.padding(8.dp),
            )
            if (b.exercise?.equipment?.any { it == "BARBELL" || it == "SMITH MACHINE" } == true) {
                val w = b.sets.firstOrNull { !it.completed }?.weightKg ?: b.sets.lastOrNull()?.weightKg ?: 60.0
                Text(
                    "Plates for ${kg(w)} kg", style = Gb.type.bodyStrong, color = Gb.spec.textMuted,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onPlates(w) }.padding(8.dp),
                )
            }
        }
    }
}

@Composable
private fun Header(text: String, width: Int, modifier: Modifier = Modifier) {
    Text(text, style = Gb.type.label, color = Gb.spec.textMuted, modifier = if (width > 0) modifier.width(width.dp) else modifier, textAlign = TextAlign.Center)
}

@Composable
private fun SetRow(i: Int, set: LoggedSet, prev: LoggedSet?, timed: Boolean, weighted: Boolean, vm: LoggerViewModel) {
    val done = set.completed
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (done) Gb.spec.accent.copy(alpha = 0.12f) else Gb.spec.background.copy(alpha = 0f)).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${i + 1}", style = Gb.type.bodyStrong, color = Gb.spec.text, modifier = Modifier.width(34.dp), textAlign = TextAlign.Center)
        Text(
            prev?.let { p -> if (timed) "${p.durationSec ?: 0}s" else (p.weightKg?.let { "${kg(it)}×" } ?: "") + "${p.reps ?: 0}" } ?: "—",
            style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
        )
        if (timed) {
            NumberCell(set.durationSec?.toString() ?: "", 64, "Seconds") { v -> vm.update(set.copy(durationSec = v.toIntOrNull()?.coerceAtMost(7200))) }
        } else {
            if (weighted) NumberCell(set.weightKg?.let(::kg) ?: "", 64, "Weight in kilograms", decimal = true) { v -> vm.update(set.copy(weightKg = v.replace(',', '.').toDoubleOrNull()?.coerceAtMost(500.0))) }
            NumberCell(set.reps?.toString() ?: "", 56, "Reps") { v -> vm.update(set.copy(reps = v.toIntOrNull()?.coerceAtMost(200))) }
        }
        Box(
            Modifier.padding(start = 6.dp).size(42.dp).clip(RoundedCornerShape(10.dp))
                .background(if (done) Gb.spec.accent else Gb.spec.surfaceHigh)
                .clickable(role = Role.Checkbox) { vm.toggle(set) }
                .semantics { contentDescription = if (done) "Set ${i + 1} done" else "Mark set ${i + 1} done" },
            contentAlignment = Alignment.Center,
        ) { Icon(GbIcons.Check, null, tint = if (done) Gb.spec.onAccent else Gb.spec.textMuted) }
    }
}

@Composable
private fun NumberCell(value: String, width: Int, description: String, decimal: Boolean = false, onChange: (String) -> Unit) {
    var field by remember { mutableStateOf(TextFieldValue(value)) }
    var focused by remember { mutableStateOf(false) }
    // Follow outside changes (carry-over, notification) only while the user isn't typing here.
    LaunchedEffect(value) { if (!focused) field = TextFieldValue(value) }
    // Select the number after the tap has placed the cursor, so typing replaces it.
    LaunchedEffect(focused) {
        if (focused) { delay(60); field = field.copy(selection = TextRange(0, field.text.length)) }
    }
    Box(
        Modifier.width(width.dp).padding(horizontal = 3.dp).height(40.dp).clip(RoundedCornerShape(8.dp)).background(Gb.spec.surfaceHigh),
        contentAlignment = Alignment.Center,
    ) {
        BasicTextField(
            value = field,
            onValueChange = { v ->
                val clean = v.text.filter { it.isDigit() || (decimal && (it == '.' || it == ',')) }.take(if (decimal) 6 else 4)
                field = v.copy(text = clean, selection = if (clean == v.text) v.selection else TextRange(clean.length))
                if (clean != value) onChange(clean)
            },
            singleLine = true,
            textStyle = Gb.type.bodyStrong.copy(color = Gb.spec.text, textAlign = TextAlign.Center),
            cursorBrush = SolidColor(Gb.spec.accent),
            keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.semantics { contentDescription = description },
        )
    }
}

@Composable
private fun RirPicker(onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 34.dp, top = 2.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Reps left?", style = Gb.type.label, color = Gb.spec.textMuted)
        listOf(0, 1, 2, 3, 4).forEach { n ->
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, Gb.spec.outline, RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button) { onPick(n) }.semantics { contentDescription = "$n reps left" },
                contentAlignment = Alignment.Center,
            ) { Text(if (n == 4) "4+" else "$n", style = Gb.type.bodyStrong, color = Gb.spec.text) }
        }
    }
}

@Composable
private fun RestBar(remaining: Int, total: Int, vm: LoggerViewModel) {
    Column(Modifier.fillMaxWidth().background(Gb.spec.surface).padding(16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Overline("Rest")
                Text("%d:%02d".format(remaining / 60, remaining % 60), style = Gb.type.headline, color = Gb.spec.text)
            }
            Chip("−15") { vm.addRest(-15) }
            Spacer(Modifier.width(8.dp))
            Chip("+30") { vm.addRest(30) }
            Spacer(Modifier.width(8.dp))
            Chip("Skip") { vm.skipRest() }
        }
        ProgressBar(1f - remaining / total.coerceAtLeast(1).toFloat(), Gb.spec.accent)
    }
}

@Composable
private fun Chip(label: String, onClick: () -> Unit) {
    Box(
        Modifier.height(44.dp).clip(RoundedCornerShape(12.dp)).background(Gb.spec.surfaceHigh).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = Gb.type.bodyStrong, color = Gb.spec.text) }
}

@Composable
private fun PrStamp(records: List<PersonalRecord>) {
    val main = records.firstOrNull { it.type == PrType.WEIGHT } ?: records.firstOrNull { it.type == PrType.E1RM } ?: records.firstOrNull() ?: return
    Column(
        Modifier.padding(32.dp).clip(RoundedCornerShape(24.dp)).background(Gb.spec.accent).padding(horizontal = 28.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("NEW PR!", style = Gb.type.headline.copy(fontSize = 34.sp), color = Gb.spec.onAccent)
        Text(main.exerciseName, style = Gb.type.bodyStrong, color = Gb.spec.onAccent, textAlign = TextAlign.Center)
        Text(
            when (main.type) {
                PrType.WEIGHT -> "${kg(main.value)} kg × ${main.reps}"
                PrType.E1RM -> "Est. 1RM ${main.value.roundToInt()} kg"
                PrType.VOLUME -> "${kg(main.value)} kg in one set"
                PrType.REPS_AT_WEIGHT -> "${main.reps} reps at ${kg(main.weightKg ?: 0.0)} kg"
            },
            style = Gb.type.number, color = Gb.spec.onAccent,
        )
    }
}
