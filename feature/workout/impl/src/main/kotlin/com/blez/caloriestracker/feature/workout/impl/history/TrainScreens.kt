package com.blez.caloriestracker.feature.workout.impl.history

import com.blez.caloriestracker.core.designsystem.GbHues
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.blez.caloriestracker.core.model.CardioType
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.core.ui.Stepper
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.model.PrType
import com.blez.caloriestracker.core.model.WorkoutSession
import com.blez.caloriestracker.core.ui.BuddyMascot
import com.blez.caloriestracker.core.ui.BuddyMood
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.feature.workout.impl.TopBar
import com.blez.caloriestracker.feature.workout.impl.kg
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val dateFmt = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm")
private fun fmtDate(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(dateFmt)

@Composable
internal fun TrainScreen(
    vm: TrainViewModel,
    onResume: () -> Unit,
    onLibrary: () -> Unit,
    onHistory: () -> Unit,
    onPrs: () -> Unit,
    onPrograms: () -> Unit,
    onPlates: () -> Unit,
    onHiit: () -> Unit,
    onPhotos: () -> Unit,
    onHeatmap: () -> Unit,
    onInjuries: () -> Unit = {},
    onGrooming: () -> Unit = {},
    onCoach: () -> Unit = {},
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val idea by vm.idea.collectAsStateWithLifecycle()
    val injuries by vm.openInjuries.collectAsStateWithLifecycle()
    val nudges by vm.nudges.collectAsStateWithLifecycle()
    var cardioOpen by remember { mutableStateOf(false) }
    if (cardioOpen) CardioDialog(onDismiss = { cardioOpen = false }, onSave = { t, m, d -> vm.logCardio(t, m, d); cardioOpen = false })
    val readiness by vm.readinessToday.collectAsStateWithLifecycle()
    val sleepHours by vm.sleepHours.collectAsStateWithLifecycle()
    // A start waits for today's check-in; "Change" reopens it without starting.
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    var checkOpen by remember { mutableStateOf(false) }
    val gate: (() -> Unit) -> Unit = { action -> if (readiness == null) { pending = action; checkOpen = true } else action() }
    if (checkOpen) ReadinessDialog(
        initial = readiness,
        sleepHours = sleepHours,
        startsWorkout = pending != null,
        onDismiss = { checkOpen = false; pending = null },
        onDone = { sleep, sore, energy, adjust, go ->
            vm.saveReadiness(com.blez.caloriestracker.core.model.Readiness(vm.today(), sleep, sore, energy, adjust))
            val p = pending
            checkOpen = false; pending = null
            if (go) p?.invoke()
        },
    )
    LazyColumn(
        Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding(),
        contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BuddyMascot(if (s.active != null) BuddyMood.CHEER else BuddyMood.HAPPY, size = 48.dp)
                Column {
                    Text("Train", style = Gb.type.headline, color = Gb.spec.text)
                    Text(
                        if (s.weekSessions == 0) "No workouts yet this week. Let's change that." else "${s.weekSessions} ${if (s.weekSessions == 1) "workout" else "workouts"} this week. Keep it rolling.",
                        style = Gb.type.label, color = Gb.spec.textMuted,
                    )
                }
            }
        }
        if (s.active == null) nudges.gymPrompt?.let { name ->
            item {
                GbCard {
                    Overline("Usual training time${nudges.usualTime?.let { " · $it" } ?: ""}")
                    Text("Starting $name?", style = Gb.type.title, color = Gb.spec.text)
                    Text("Everything's ready, with your targets filled in.", style = Gb.type.label, color = Gb.spec.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton("Start", {
                            val id = nudges.gymRepeatId
                            gate { if (id != null) vm.repeatSession(id, onResume) else vm.startProgramDay(onResume) }
                        }, Modifier.weight(1f))
                        SecondaryButton("Not today", { vm.dismissGymPrompt() }, Modifier.weight(1f))
                    }
                }
            }
        }
        nudges.deloadActiveUntil?.let { until ->
            item {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Gb.spec.surface).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Deload week", style = Gb.type.bodyStrong, color = Gb.spec.text)
                        Text(
                            "About 60% of your sets at the same weight, until ${java.time.LocalDate.ofEpochDay(until).format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.ENGLISH))}.",
                            style = Gb.type.label, color = Gb.spec.textMuted,
                        )
                    }
                    Text("End", style = Gb.type.label, color = Gb.spec.accent, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { vm.endDeload() }.padding(8.dp))
                }
            }
        }
        if (nudges.deloadReasons.isNotEmpty()) {
            item {
                GbCard {
                    Overline("Recovery")
                    Text("Time for a deload week?", style = Gb.type.title, color = Gb.spec.text)
                    Text(
                        nudges.deloadReasons.joinToString("; ").replaceFirstChar { it.uppercase() } +
                            ". A lighter week (about 60% of the sets, same weight) lets you come back stronger.",
                        style = Gb.type.label, color = Gb.spec.textMuted,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton("Start deload week", { vm.acceptDeload() }, Modifier.weight(1f))
                        SecondaryButton("Not now", { vm.dismissDeload() }, Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            val a = s.active
            if (a != null) {
                GbCard(Modifier.clickable(onClick = onResume)) {
                    Overline("In progress")
                    Text(a.session.name, style = Gb.type.title, color = Gb.spec.text)
                    Text("${a.sets.count { it.completed }} of ${a.sets.size} sets done", style = Gb.type.label, color = Gb.spec.textMuted)
                    PrimaryButton("Resume workout", onResume)
                }
            } else {
                val n = s.nextUp
                if (n != null) {
                    GbCard {
                        Overline("Next up · ${n.programName}")
                        Text(n.dayName, style = Gb.type.title, color = Gb.spec.text)
                        Text(n.exercises.joinToString(" · "), style = Gb.type.label, color = Gb.spec.textMuted)
                        PrimaryButton("Start ${n.dayName}", { gate { vm.startProgramDay(onResume) } })
                        SecondaryButton("Empty workout instead", { gate { vm.start(onResume) } }, Modifier.fillMaxWidth())
                        ReadinessLine(readiness) { checkOpen = true }
                    }
                } else {
                    PrimaryButton("Start empty workout", { gate { vm.start(onResume) } })
                    ReadinessLine(readiness) { checkOpen = true }
                }
            }
        }
        if (s.active == null) idea?.let { i ->
            item(key = "idea") { IdeaCard(i, onStart = { gate { vm.startIdea(i, onResume) } }, onCoach = onCoach) }
        }
        item {
            GbCard {
                Overline("This week")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Big("${s.weekSessions}", "workouts"); Big(kg(s.weekVolume.roundToInt().toDouble()), "kg lifted"); Big("${s.weekKcal}", "kcal")
                }
            }
        }
        item {
            GbCard(Modifier.clip(RoundedCornerShape(Gb.spec.cornerRadius)).clickable(role = Role.Button, onClick = onHeatmap)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Overline("Muscles · last 7 days", )
                    Spacer(Modifier.weight(1f))
                    Text("Open ›", style = Gb.type.label, color = Gb.spec.textMuted)
                }
                com.blez.caloriestracker.feature.workout.impl.heatmap.HeatmapPreview(s.load, Modifier.align(Alignment.CenterHorizontally).height(200.dp))
                val l = s.load
                if (l != null) {
                    val missing = com.blez.caloriestracker.core.model.MuscleGroup.entries.count { l.of(it) == 0.0 && it != com.blez.caloriestracker.core.model.MuscleGroup.NECK }
                    Text(
                        when {
                            l.sets.isEmpty() -> "Log a workout to light this up."
                            l.recovering.isNotEmpty() -> "Recovering: ${l.recovering.joinToString { it.label.lowercase() }}"
                            missing > 0 -> "$missing muscle groups not trained yet"
                            else -> "Every muscle group trained. Nice."
                        },
                        style = Gb.type.label, color = Gb.spec.textMuted,
                    )
                }
            }
        }
        item { Section("Plan") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigTile(GbIcons.Search, GbHues.Library, "Exercise library", "220 moves with demos", Modifier.weight(1f), onLibrary)
                BigTile(
                    GbIcons.Calendar, GbHues.Programs, "Programs",
                    s.nextUp?.let { "Following ${it.programName}" } ?: "Routines that tell you what to do",
                    Modifier.weight(1f), onPrograms,
                )
            }
        }
        item { Section("Quick tools") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolTile(GbIcons.Heart, GbHues.Cardio, "Log cardio", "Walk, run, cycle", Modifier.weight(1f)) { cardioOpen = true }
                ToolTile(GbIcons.Timer, GbHues.Hiit, "HIIT timer", "Work / rest", Modifier.weight(1f), onHiit)
                ToolTile(GbIcons.Dumbbell, GbHues.Plates, "Plates", "Bar + warm-up", Modifier.weight(1f), onPlates)
            }
        }
        item { Section("Progress") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolTile(
                    GbIcons.Trophy, GbHues.Records, "PR wall",
                    when (s.prCount) { 0 -> "No records yet"; 1 -> "1 record"; else -> "${s.prCount} records" },
                    Modifier.weight(1f), onPrs,
                )
                ToolTile(GbIcons.Clock, GbHues.History, "History", "Past workouts", Modifier.weight(1f), onHistory)
                ToolTile(GbIcons.Camera, GbHues.Photos, "Photos", "Selfies, body", Modifier.weight(1f), onPhotos)
            }
        }
        item {
            val hue = if (injuries.isEmpty()) GbHues.History else Color(0xFFFF6B6B)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(hue.copy(alpha = 0.12f))
                    .clickable(onClick = onInjuries).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(hue), contentAlignment = Alignment.Center) {
                    Icon(GbIcons.Heart, null, tint = Color(0xFF111111), modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("Injury log", style = Gb.type.bodyStrong, color = Gb.spec.text)
                    Text(
                        when (injuries.size) {
                            0 -> "Nothing logged. Tap if something hurts."
                            1 -> "${injuries[0].area.label}: pain ${injuries[0].pain}/5, lifts adjusted"
                            else -> "${injuries.size} active: " + injuries.joinToString { it.area.label.lowercase() }
                        },
                        style = Gb.type.label, color = Gb.spec.textMuted,
                    )
                }
                Text("›", style = Gb.type.title, color = Gb.spec.textMuted)
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(GbHues.Photos.copy(alpha = 0.12f))
                    .clickable(onClick = onGrooming).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(GbHues.Photos), contentAlignment = Alignment.Center) {
                    Icon(GbIcons.Sparkle, null, tint = Color(0xFF111111), modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text("Face card", style = Gb.type.bodyStrong, color = Gb.spec.text)
                    Text("Face shape, hairstyles, beard and a simple routine", style = Gb.type.label, color = Gb.spec.textMuted)
                }
                Text("›", style = Gb.type.title, color = Gb.spec.textMuted)
            }
        }
        if (s.recent.isNotEmpty()) {
            item { Overline("Recent") }
            items(s.recent, key = { it.id }) { SessionRow(it) }
        }
    }
}

@Composable
private fun Big(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = Gb.type.number, color = Gb.spec.text)
        Text(label, style = Gb.type.label, color = Gb.spec.textMuted)
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = Gb.type.title, color = Gb.spec.text, modifier = Modifier.padding(top = 8.dp))
}

/** Solid colour badge with a dark icon: the colour is what tells options apart. */
@Composable
private fun Badge(icon: ImageVector, hue: Color, size: Dp = 40.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(hue), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Gb.spec.onAccent, modifier = Modifier.size(size * 0.55f))
    }
}

private fun tileBackground(hue: Color) = Brush.verticalGradient(listOf(hue.copy(alpha = 0.22f), hue.copy(alpha = 0.08f)))

@Composable
private fun BigTile(icon: ImageVector, hue: Color, title: String, subtitle: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Gb.spec.cornerRadius)
    Column(
        modifier.heightIn(min = 132.dp).clip(shape).background(Gb.spec.surface).background(tileBackground(hue))
            .border(1.dp, hue.copy(alpha = 0.35f), shape)
            .clickable(role = Role.Button, onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Badge(icon, hue, 44.dp)
        Column {
            Text(title, style = Gb.type.bodyStrong, color = Gb.spec.text)
            Text(subtitle, style = Gb.type.label, color = Gb.spec.textMuted, maxLines = 2)
        }
    }
}

@Composable
private fun ToolTile(icon: ImageVector, hue: Color, title: String, subtitle: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Gb.spec.cornerRadius)
    Column(
        modifier.heightIn(min = 118.dp).clip(shape).background(Gb.spec.surface).background(tileBackground(hue))
            .border(1.dp, hue.copy(alpha = 0.35f), shape)
            .clickable(role = Role.Button, onClick = onClick).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Badge(icon, hue)
        Column {
            Text(title, style = Gb.type.bodyStrong, color = Gb.spec.text, maxLines = 1)
            Text(subtitle, style = Gb.type.label, color = Gb.spec.textMuted, maxLines = 2)
        }
    }
}

@Composable
private fun SessionRow(s: WorkoutSession, onDelete: (() -> Unit)? = null, debrief: List<String>? = null) {
    val minutes = ((s.endedAtMs ?: s.startedAtMs) - s.startedAtMs) / 60000
    GbCard(padding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.name, style = Gb.type.bodyStrong, color = Gb.spec.text)
                val volume = (s.volumeKg ?: 0.0).takeIf { it > 0 }?.let { " · ${kg(it)} kg" } ?: ""
                val extra = s.notes?.let { " · $it" } ?: ""
                Text("${fmtDate(s.startedAtMs)} · $minutes min$volume$extra · ~${s.kcal ?: 0} kcal", style = Gb.type.label, color = Gb.spec.textMuted)
                debrief?.takeIf { it.isNotEmpty() }?.let { d ->
                    Text(d.joinToString("\n"), style = Gb.type.label, color = Gb.spec.text, modifier = Modifier.padding(top = 6.dp))
                }
            }
            if (onDelete != null) {
                Icon(
                    GbIcons.Close, "Delete ${s.name}", tint = Gb.spec.textMuted,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onDelete).padding(10.dp),
                )
            }
        }
    }
}

@Composable
private fun CardioDialog(onDismiss: () -> Unit, onSave: (CardioType, Int, Double?) -> Unit) {
    var type by remember { mutableStateOf(CardioType.WALK) }
    var minutes by remember { mutableIntStateOf(30) }
    var km by remember { mutableStateOf(2.0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Gb.spec.surface,
        title = { Text("Log cardio", color = Gb.spec.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CardioType.entries.filter { it != CardioType.HIIT }.forEach { t -> ChoiceChip(t.label, type == t, { type = t }) }
                }
                Overline("Minutes")
                Stepper("$minutes min", { minutes = (minutes - 5).coerceAtLeast(5) }, { minutes = (minutes + 5).coerceAtMost(300) })
                if (type.hasDistance) {
                    Overline("Distance (optional)")
                    Stepper("${kg(km)} km", { km = (km - 0.5).coerceAtLeast(0.0) }, { km = (km + 0.5).coerceAtMost(100.0) })
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(type, minutes, if (type.hasDistance && km > 0) km else null) }) { Text("Save", color = Gb.spec.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Gb.spec.textMuted) } },
    )
}

@Composable
internal fun HistoryScreen(vm: HistoryViewModel, onBack: () -> Unit) {
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val debriefs by vm.debriefs.collectAsStateWithLifecycle()
    var confirm by remember { mutableStateOf<WorkoutSession?>(null) }
    confirm?.let { c ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            containerColor = Gb.spec.surface,
            title = { Text("Delete ${c.name}?", color = Gb.spec.text) },
            text = { Text("Its sets, burned calories and any records from it are removed.", color = Gb.spec.textMuted) },
            confirmButton = { TextButton(onClick = { vm.delete(c.id); confirm = null }) { Text("Delete", color = Gb.spec.danger) } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel", color = Gb.spec.textMuted) } },
        )
    }
    Column(Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding()) {
        TopBar("History", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (sessions.isEmpty()) item { Text("Finished workouts appear here.", style = Gb.type.body, color = Gb.spec.textMuted) }
            items(sessions, key = { it.id }) { SessionRow(it, onDelete = { confirm = it }, debrief = debriefs[it.id]) }
        }
    }
}

@Composable
internal fun PrWallScreen(vm: PrWallViewModel, onBack: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding()) {
        TopBar("PR wall", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (s.best.isEmpty()) item { Text("Lift something heavy and your records will land here.", style = Gb.type.body, color = Gb.spec.textMuted) }
            items(s.best, key = { it.first }) { (name, recs) ->
                GbCard(padding = PaddingValues(14.dp)) {
                    Text(name, style = Gb.type.bodyStrong, color = Gb.spec.text)
                    recs.forEach { r ->
                        Row(Modifier.fillMaxWidth()) {
                            Text(r.type.label, style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.weight(1f))
                            Text(
                                if (r.type == PrType.E1RM) "${r.value.roundToInt()} kg" else "${kg(r.value)} kg × ${r.reps}",
                                style = Gb.type.bodyStrong, color = Gb.spec.accent,
                            )
                        }
                    }
                }
            }
            if (s.timeline.isNotEmpty()) {
                item { Overline("Timeline") }
                items(s.timeline, key = { it.id }) { r ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(fmtDate(r.achievedAtMs), style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.weight(1f))
                        Text("${r.exerciseName}: ${kg(r.value)} kg × ${r.reps}", style = Gb.type.label, color = Gb.spec.text)
                    }
                }
            }
        }
    }
}


private fun levelColor(l: com.blez.caloriestracker.core.model.ReadinessLevel) = when (l) {
    com.blez.caloriestracker.core.model.ReadinessLevel.GREEN -> androidx.compose.ui.graphics.Color(0xFF4DD9AC)
    com.blez.caloriestracker.core.model.ReadinessLevel.AMBER -> androidx.compose.ui.graphics.Color(0xFFFFC94D)
    com.blez.caloriestracker.core.model.ReadinessLevel.RED -> androidx.compose.ui.graphics.Color(0xFFFF6B6B)
}

@Composable
private fun ReadinessLine(r: com.blez.caloriestracker.core.model.Readiness?, onChange: () -> Unit) {
    if (r == null) return
    val l = com.blez.caloriestracker.core.domain.calc.ReadinessCalc.level(r)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onChange).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(levelColor(l)))
        Text(
            "Readiness: ${l.label}" + if (l != com.blez.caloriestracker.core.model.ReadinessLevel.GREEN) (if (r.adjust) " · lighter targets" else " · as planned") else "",
            style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.weight(1f),
        )
        Text("Change", style = Gb.type.label, color = Gb.spec.accent)
    }
}

@Composable
private fun ReadinessDialog(
    initial: com.blez.caloriestracker.core.model.Readiness?,
    sleepHours: Double? = null,
    startsWorkout: Boolean,
    onDismiss: () -> Unit,
    onDone: (sleep: Int, soreness: Int, energy: Int, adjust: Boolean, start: Boolean) -> Unit,
) {
    // Pre-filled from the sleep log (Going to bed + wake-up alarm) when there is one.
    val fromLog = sleepHours?.let { h -> when { h < 5 -> 1; h < 6 -> 2; h < 7 -> 3; h < 8 -> 4; else -> 5 } }
    var sleep by remember { mutableStateOf(initial?.sleep ?: fromLog ?: 0) }
    var sore by remember { mutableStateOf(initial?.soreness ?: 0) }
    var energy by remember { mutableStateOf(initial?.energy ?: 0) }
    val done = sleep > 0 && sore > 0 && energy > 0
    val r = if (done) com.blez.caloriestracker.core.model.Readiness(0, sleep, sore, energy) else null
    val level = r?.let { com.blez.caloriestracker.core.domain.calc.ReadinessCalc.level(it) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("How are you today?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ScaleRow("Sleep", "Awful", "Great", sleep) { sleep = it }
                if (sleepHours != null) Text("From your sleep log: ${"%.1f".format(sleepHours)} h last night", style = Gb.type.label, color = Gb.spec.textMuted)
                ScaleRow("Soreness", "Very sore", "Fresh", sore) { sore = it }
                ScaleRow("Energy", "Drained", "Buzzing", energy) { energy = it }
                if (r != null && level != null) {
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(levelColor(level).copy(alpha = 0.15f)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(level.label, style = Gb.type.bodyStrong, color = levelColor(level))
                        Text(com.blez.caloriestracker.core.domain.calc.ReadinessCalc.reason(r), style = Gb.type.label, color = Gb.spec.text)
                    }
                }
            }
        },
        confirmButton = {
            if (level != null) {
                val green = level == com.blez.caloriestracker.core.model.ReadinessLevel.GREEN
                Column(horizontalAlignment = Alignment.End) {
                    if (green) {
                        androidx.compose.material3.TextButton({ onDone(sleep, sore, energy, false, true) }) { Text(if (startsWorkout) "Start" else "Save") }
                    } else {
                        androidx.compose.material3.TextButton({ onDone(sleep, sore, energy, true, true) }) { Text(if (startsWorkout) "Start lighter" else "Use lighter targets") }
                        androidx.compose.material3.TextButton({ onDone(sleep, sore, energy, false, true) }) { Text(if (startsWorkout) "Train as planned" else "Keep planned targets") }
                        if (startsWorkout && level == com.blez.caloriestracker.core.model.ReadinessLevel.RED) {
                            androidx.compose.material3.TextButton({ onDone(sleep, sore, energy, true, false) }) { Text("Rest today") }
                        }
                    }
                }
            }
        },
        dismissButton = { androidx.compose.material3.TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ScaleRow(label: String, low: String, high: String, value: Int, onPick: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            Text(label, style = Gb.type.bodyStrong, color = Gb.spec.text, modifier = Modifier.weight(1f))
            Text(if (value == 0) "$low → $high" else listOf(low, "Meh", "OK", "Good", high)[value - 1], style = Gb.type.label, color = Gb.spec.textMuted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..5).forEach { n ->
                val on = n == value
                Box(
                    Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (on) Gb.spec.accent else Gb.spec.surfaceHigh)
                        .clickable(role = androidx.compose.ui.semantics.Role.RadioButton) { onPick(n) }
                        .semantics { contentDescription = "$label $n of 5" },
                    contentAlignment = Alignment.Center,
                ) { Text("$n", style = Gb.type.bodyStrong, color = if (on) Gb.spec.onAccent else Gb.spec.text) }
            }
        }
    }
}


/** Buddy's pick: rules choose the exercises from your week; the AI (if on) orders them and says why. */
@Composable
private fun IdeaCard(idea: com.blez.caloriestracker.core.domain.calc.WorkoutIdea, onStart: () -> Unit, onCoach: () -> Unit) {
    GbCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (idea.why != null) Icon(com.blez.caloriestracker.core.designsystem.GbIcons.Sparkle, null, tint = Gb.spec.accent, modifier = Modifier.size(16.dp))
            Overline("Buddy's pick · fits your week")
        }
        Text(idea.title, style = Gb.type.title, color = Gb.spec.text)
        Text(
            idea.why ?: "Built from what you've trained least this week${if (idea.skipped.isNotEmpty()) ", skipping what's still recovering" else ""}.",
            style = Gb.type.label, color = Gb.spec.textMuted,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            idea.exercises.forEachIndexed { n, e ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(Gb.spec.surfaceHigh),
                        contentAlignment = Alignment.Center,
                    ) { Text("${n + 1}", style = Gb.type.label, color = Gb.spec.text) }
                    Column(Modifier.weight(1f)) {
                        Text(e.exercise.name.replaceFirstChar { it.uppercase() }, style = Gb.type.bodyStrong, color = Gb.spec.text, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text(e.reason, style = Gb.type.label, color = Gb.spec.textMuted, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (idea.skipped.isNotEmpty() || idea.avoidedForInjury > 0) {
            Text(
                listOfNotNull(
                    idea.skipped.takeIf { it.isNotEmpty() }?.let { "Resting: ${it.joinToString { g -> g.label.lowercase() }}" },
                    idea.avoidedForInjury.takeIf { it > 0 }?.let { "$it exercises skipped for your injury" },
                ).joinToString(" · "),
                style = Gb.type.label, color = Gb.spec.textMuted,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Start this", onStart, Modifier.weight(1f))
            SecondaryButton("Ask coach", onCoach, Modifier.weight(1f))
        }
    }
}
