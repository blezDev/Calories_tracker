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
import androidx.compose.foundation.layout.aspectRatio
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
    onAsk: (String) -> Unit = {},
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val mic = com.blez.caloriestracker.core.voice.rememberVoiceInput(
        onResult = vm::voice,
        onError = { android.widget.Toast.makeText(ctx, it, android.widget.Toast.LENGTH_SHORT).show() },
    )
    val proposal by vm.voiceProposal.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.voiceNote.collect { android.widget.Toast.makeText(ctx, it, android.widget.Toast.LENGTH_SHORT).show() } }
    LaunchedEffect(Unit) { vm.ask.collect(onAsk) }
    proposal?.let { p ->
        AlertDialog(
            onDismissRequest = vm::dismissVoice,
            title = { Text(p.title) },
            text = {
                androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("“${p.heard}”", style = Gb.type.label, color = Gb.spec.textMuted)
                    p.lines.forEach { Text(it, style = Gb.type.bodyStrong, color = Gb.spec.text) }
                }
            },
            confirmButton = { TextButton(onClick = vm::confirmVoice) { Text("Log") } },
            dismissButton = { TextButton(onClick = { vm.dismissVoice(); mic.start() }) { Text("Retry") } },
        )
    }
    var summary by remember { mutableStateOf<FinishSummary?>(null) }
    var confirmFinish by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var prStamp by remember { mutableStateOf<List<PersonalRecord>>(emptyList()) }
    var now by remember { mutableLongStateOf(vm.time.nowMs()) }

    LaunchedEffect(Unit) { while (true) { now = vm.time.nowMs(); delay(1000) } }
    // Screen stays on while logging, so it doesn't lock between sets.
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    LaunchedEffect(Unit) { vm.finished.collect { r -> if (r == null) onFinished() else summary = r } }
    LaunchedEffect(Unit) { vm.prs.collect { prStamp = it; delay(2600); prStamp = emptyList() } }
    var passedGhost by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.ghostPassed.collect { passedGhost = true; delay(2500); passedGhost = false } }
    val swap by vm.swap.collectAsStateWithLifecycle()
    var switchTo by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { vm.switches.collect { switchTo = it; delay(4000); switchTo = null } }
    swap?.let { SwapDialog(it, vm, onOpenExercise) }

    val w = s.workout
    Box(Modifier.fillMaxSize().background(Gb.spec.background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopBar(w?.session?.name ?: "Workout", onBack) {
                if (w != null) {
                    if (mic.available) {
                        com.blez.caloriestracker.core.voice.MicButton(mic, size = 44.dp)
                        androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
                    }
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
            switchTo?.let { name ->
                Text(
                    "Superset: straight to $name, no rest",
                    style = Gb.type.bodyStrong, color = Gb.spec.onAccent,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(Gb.spec.accent).padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
            s.ghost?.let { d ->
                GhostBanner(s.ghostName.orEmpty(), s.ghostDateMs, d, passedGhost)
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
        val none = w?.sets?.none { it.completed } ?: true
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            title = { Text(if (none) "Nothing logged yet" else "Finish workout?") },
            text = {
                Text(when {
                    none -> "Tick at least one set to save this workout. Ending now discards it."
                    open > 0 -> "$open unticked set(s) will be removed."
                    else -> "Nice work. Save it?"
                })
            },
            confirmButton = {
                TextButton(onClick = { confirmFinish = false; if (none) vm.discard() else vm.finish() }) { Text(if (none) "Discard" else "Finish") }
            },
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
        val lines by vm.debrief.collectAsStateWithLifecycle()
        val smart by vm.debriefSmart.collectAsStateWithLifecycle()
        AlertDialog(
            onDismissRequest = { summary = null; onFinished() },
            title = { Text("Workout saved 💪") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("About ${r.kcal} kcal (± ${r.range}) burned\n${kg(r.volumeKg)} kg total volume")
                    if (lines.isNotEmpty()) {
                        Text(if (smart) "DEBRIEF · BUDDY" else "DEBRIEF", style = Gb.type.label, color = Gb.spec.accent)
                        lines.forEach { Text(it, style = Gb.type.body) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { summary = null; onFinished() }) { Text("Done") } },
            dismissButton = { if (lines.isNotEmpty()) TextButton(onClick = vm::readDebrief) { Text("Read aloud") } },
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
    var showForm by remember(b.order) { mutableStateOf(false) }
    GbCard(padding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (b.exercise != null) ExerciseImage(b.exercise, Modifier.size(48.dp).clickable { onOpen(b.exercise.id) }, showGoogleLink = false)
            Column(Modifier.weight(1f).clickable { b.exercise?.let { onOpen(it.id) } }) {
                b.superset?.let { tag ->
                    Text(
                        tag, style = Gb.type.label, color = Gb.spec.onAccent,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Gb.spec.accent).padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
                Text(b.name, style = Gb.type.bodyStrong, color = Gb.spec.text, maxLines = 2)
                b.target?.let { t ->
                    Text(
                        if (timed) "Today: hold ${b.sets.firstOrNull()?.durationSec ?: 60} s × ${b.sets.size}"
                        else "Today: " + (t.weightKg?.let { "${kg(it)} kg × " } ?: "") + "${t.reps.first}–${t.reps.last}",
                        style = Gb.type.label, color = Gb.spec.accent,
                    )
                }
            }
            if (b.exercise?.videoUrl != null || b.exercise?.imageUrl != null) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(if (showForm) Gb.spec.accent.copy(alpha = 0.18f) else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable(role = Role.Button) { showForm = !showForm }
                        .semantics { contentDescription = if (showForm) "Hide form clip for ${b.name}" else "Show form clip for ${b.name}" },
                    contentAlignment = Alignment.Center,
                ) { Icon(GbIcons.Play, null, tint = if (showForm) Gb.spec.accent else Gb.spec.textMuted, modifier = Modifier.size(20.dp)) }
            }
            if (b.exercise != null && !timed && b.sets.any { !it.completed }) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { vm.openSwap(b) }
                        .semantics { contentDescription = "Machine busy? Swap ${b.name}" },
                    contentAlignment = Alignment.Center,
                ) { Icon(GbIcons.Swap, null, tint = Gb.spec.textMuted, modifier = Modifier.size(20.dp)) }
            }
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { vm.removeExercise(b.order) }
                    .semantics { contentDescription = "Remove ${b.name}" },
                contentAlignment = Alignment.Center,
            ) { Icon(GbIcons.Close, null, tint = Gb.spec.textMuted, modifier = Modifier.size(18.dp)) }
        }
        if (showForm && b.exercise != null) {
            // Looping, muted form clip; first cue under it.
            com.blez.caloriestracker.feature.workout.impl.ExerciseVideo(b.exercise, Modifier.fillMaxWidth().then(Modifier.aspectRatio(16 / 10f)))
            (b.exercise.tips.firstOrNull() ?: b.exercise.instructions.firstOrNull())?.let { cue ->
                Text(cue, style = Gb.type.label, color = Gb.spec.textMuted, maxLines = 3)
            }
        }
        b.injury?.let { area ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Gb.spec.warning.copy(alpha = 0.14f))
                    .clickable(enabled = !timed) { vm.openSwap(b) }.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Loads your ${area.lowercase()}. Weight held, no progression.", style = Gb.type.label, color = Gb.spec.warning, modifier = Modifier.weight(1f))
                if (!timed) Text("Swap", style = Gb.type.label, color = Gb.spec.accent)
            }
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
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "+ Add set", style = Gb.type.bodyStrong, color = Gb.spec.accent,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { vm.addSet(b.order) }.padding(8.dp),
            )
            if (b.superset != null) {
                Text(
                    "Unlink", style = Gb.type.bodyStrong, color = Gb.spec.textMuted,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { vm.unlink(b.order) }.padding(8.dp),
                )
            }
            if (!b.isLast && !b.nextInGroup) {
                Text(
                    if (b.superset != null) "Add next ↓" else "Superset ↓", style = Gb.type.bodyStrong, color = Gb.spec.textMuted,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { vm.linkWithNext(b.order) }.padding(8.dp)
                        .semantics { contentDescription = "Make a superset with the next exercise" },
                )
            }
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
            NumberCell(set.durationSec?.toString() ?: "", 64, "Seconds") { v -> vm.patch(set) { it.copy(durationSec = v.toIntOrNull()?.coerceAtMost(7200)) } }
        } else {
            if (weighted) NumberCell(set.weightKg?.let(::kg) ?: "", 64, "Weight in kilograms", decimal = true) { v -> vm.patch(set) { it.copy(weightKg = v.replace(',', '.').toDoubleOrNull()?.coerceAtMost(500.0)) } }
            NumberCell(set.reps?.toString() ?: "", 56, "Reps") { v -> vm.patch(set) { it.copy(reps = v.toIntOrNull()?.coerceAtMost(200)) } }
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


@Composable
private fun GhostBanner(name: String, dateMs: Long?, d: com.blez.caloriestracker.core.domain.calc.GhostDelta, passed: Boolean) {
    val ahead = d.reps > 0 || d.volumeKg > 0.5
    val color = when { d.matchedSets == 0 -> Gb.spec.textMuted; ahead -> Gb.spec.accent; d.reps == 0 && kotlin.math.abs(d.volumeKg) < 0.5 -> Gb.spec.text; else -> Gb.spec.warning }
    val date = dateMs?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }
        ?.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.ENGLISH))
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (passed) Gb.spec.accent.copy(alpha = 0.18f) else Gb.spec.surface).padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (passed) "You passed the ghost!" else "Racing your ghost",
                style = Gb.type.bodyStrong, color = if (passed) Gb.spec.accent else Gb.spec.text, modifier = Modifier.weight(1f),
            )
            Text(date ?: name, style = Gb.type.label, color = Gb.spec.textMuted, maxLines = 1)
        }
        Text(
            if (d.matchedSets == 0) "Finish a set to compare" else buildList {
                add((if (d.reps >= 0) "+" else "−") + "${kotlin.math.abs(d.reps)} reps")
                add((if (d.volumeKg >= 0) "+" else "−") + "${kg(kotlin.math.abs(d.volumeKg))} kg")
                d.secondsAhead?.let { t -> add("%d:%02d %s".format(kotlin.math.abs(t) / 60, kotlin.math.abs(t) % 60, if (t >= 0) "ahead" else "behind")) }
            }.joinToString("  ·  "),
            style = Gb.type.bodyStrong, color = color,
        )
    }
}

@Composable
private fun SwapDialog(o: SwapOptions, vm: LoggerViewModel, onOpen: (String) -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = vm::closeSwap,
        title = { Text("Swap ${o.from}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (o.options.isEmpty()) {
                    Text("No close alternatives with your equipment. Try changing the equipment profile in Programs.", style = Gb.type.body, color = Gb.spec.textMuted)
                } else {
                    Text(
                        (o.injury?.let { "Options that spare your ${it.lowercase()}, for the same muscles. " } ?: "Same main muscles, different kit. ") +
                            "Sets already done stay as they are.",
                        style = Gb.type.label, color = Gb.spec.textMuted,
                    )
                }
                o.options.forEach { e ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Gb.spec.surfaceHigh)
                            .clickable(role = Role.Button) { vm.swapTo(o.order, e) }.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ExerciseImage(e, Modifier.size(48.dp), showGoogleLink = false)
                        Column(Modifier.weight(1f)) {
                            Text(e.name, style = Gb.type.bodyStrong, color = Gb.spec.text, maxLines = 2)
                            Text(e.equipment.joinToString { it.lowercase() }.replaceFirstChar { it.uppercase() }, style = Gb.type.label, color = Gb.spec.textMuted)
                        }
                    }
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(vm::closeSwap) { Text("Cancel") } },
    )
}
