package com.blez.caloriestracker.feature.workout.impl.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Icon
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
) {
    val s by vm.state.collectAsStateWithLifecycle()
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
                        if (s.weekSessions == 0) "No workouts yet this week. Let's change that." else "${s.weekSessions} workout(s) this week. Keep it rolling.",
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
                PrimaryButton("Start empty workout", { vm.start(onResume) })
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
private fun SessionRow(s: WorkoutSession) {
    val minutes = ((s.endedAtMs ?: s.startedAtMs) - s.startedAtMs) / 60000
    GbCard(padding = PaddingValues(14.dp)) {
        Text(s.name, style = Gb.type.bodyStrong, color = Gb.spec.text)
        Text("${fmtDate(s.startedAtMs)} · $minutes min · ${kg(s.volumeKg ?: 0.0)} kg · ~${s.kcal ?: 0} kcal", style = Gb.type.label, color = Gb.spec.textMuted)
    }
}

@Composable
internal fun HistoryScreen(vm: HistoryViewModel, onBack: () -> Unit) {
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding()) {
        TopBar("History", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (sessions.isEmpty()) item { Text("Finished workouts appear here.", style = Gb.type.body, color = Gb.spec.textMuted) }
            items(sessions, key = { it.id }) { SessionRow(it) }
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
