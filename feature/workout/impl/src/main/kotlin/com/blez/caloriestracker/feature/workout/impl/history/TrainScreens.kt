package com.blez.caloriestracker.feature.workout.impl.history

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
) {
    val s by vm.state.collectAsStateWithLifecycle()
    var cardioOpen by remember { mutableStateOf(false) }
    if (cardioOpen) CardioDialog(onDismiss = { cardioOpen = false }, onSave = { t, m, d -> vm.logCardio(t, m, d); cardioOpen = false })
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
                        PrimaryButton("Start ${n.dayName}", { vm.startProgramDay(onResume) })
                        SecondaryButton("Empty workout instead", { vm.start(onResume) }, Modifier.fillMaxWidth())
                    }
                } else {
                    PrimaryButton("Start empty workout", { vm.start(onResume) })
                }
            }
        }
        item {
            GbCard {
                Overline("This week")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Big("${s.weekSessions}", "workouts"); Big(kg(s.weekVolume.roundToInt().toDouble()), "kg lifted"); Big("${s.weekKcal}", "kcal")
                }
            }
        }
        item { NavCard(GbIcons.Search, "Exercise library", "220 exercises with demos and how-tos", onLibrary) }
        item { NavCard(GbIcons.Check, "Programs", if (s.nextUp == null) "Ready-made routines that tell you what to do" else "Following ${s.nextUp!!.programName}", onPrograms) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ToolTile("Log cardio", "Walk, run, cycle…", Modifier.weight(1f)) { cardioOpen = true }
                ToolTile("HIIT timer", "Work / rest rounds", Modifier.weight(1f), onHiit)
                ToolTile("Plates", "Bar loading + warm-up", Modifier.weight(1f), onPlates)
            }
        }
        item { NavCard(GbIcons.Flame, "PR wall", if (s.prCount == 0) "Your records show up here" else if (s.prCount == 1) "1 weight record" else "${s.prCount} weight records", onPrs) }
        item { NavCard(GbIcons.Undo, "History", "Past workouts", onHistory) }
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
private fun NavCard(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(Gb.spec.cornerRadius)).background(Gb.spec.surface).clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = Gb.spec.accent)
        Column(Modifier.weight(1f)) {
            Text(title, style = Gb.type.bodyStrong, color = Gb.spec.text)
            Text(subtitle, style = Gb.type.label, color = Gb.spec.textMuted)
        }
    }
}

@Composable
private fun ToolTile(title: String, subtitle: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.heightIn(min = 88.dp).clip(RoundedCornerShape(Gb.spec.cornerRadius)).background(Gb.spec.surface).clickable(onClick = onClick).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(title, style = Gb.type.bodyStrong, color = Gb.spec.text)
        Text(subtitle, style = Gb.type.label, color = Gb.spec.textMuted)
    }
}

@Composable
private fun SessionRow(s: WorkoutSession, onDelete: (() -> Unit)? = null) {
    val minutes = ((s.endedAtMs ?: s.startedAtMs) - s.startedAtMs) / 60000
    GbCard(padding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.name, style = Gb.type.bodyStrong, color = Gb.spec.text)
                val volume = (s.volumeKg ?: 0.0).takeIf { it > 0 }?.let { " · ${kg(it)} kg" } ?: ""
                val extra = s.notes?.let { " · $it" } ?: ""
                Text("${fmtDate(s.startedAtMs)} · $minutes min$volume$extra · ~${s.kcal ?: 0} kcal", style = Gb.type.label, color = Gb.spec.textMuted)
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
            items(sessions, key = { it.id }) { SessionRow(it, onDelete = { confirm = it }) }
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
