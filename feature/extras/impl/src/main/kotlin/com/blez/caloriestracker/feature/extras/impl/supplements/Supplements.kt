package com.blez.caloriestracker.feature.extras.impl.supplements

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.domain.calc.SupplementCatalog
import com.blez.caloriestracker.core.domain.repository.SupplementRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.Supplement
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.core.ui.Stepper
import com.blez.caloriestracker.feature.extras.impl.ExtrasScreen
import com.blez.caloriestracker.feature.extras.impl.GbField
import com.blez.caloriestracker.feature.extras.impl.fmtTime
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

data class SupplementsUi(
    val setUp: Boolean = true,
    val list: List<Supplement> = emptyList(),
    val takenToday: Set<String> = emptySet(),
    val streaks: Map<String, Int> = emptyMap(),
    val use24: Boolean = false,
)

@HiltViewModel
class SupplementsViewModel @Inject constructor(
    private val users: UserRepository,
    private val doses: SupplementRepository,
    private val time: TimeProvider,
    private val haptics: HapticEngine,
    private val scheduler: SupplementReminderScheduler,
) : ViewModel() {
    val ui: StateFlow<SupplementsUi> = combine(users.settings, doses.taken(time.today().minusDays(120), time.today())) { s, taken ->
        val list = s.supplements.orEmpty().sortedBy { it.minute }
        SupplementsUi(s.supplements != null, list, taken[time.today()].orEmpty(), list.associate { it.id to SupplementCatalog.streak(it.id, taken, time.today()) }, s.use24Hour)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SupplementsUi())

    fun toggle(id: String) = viewModelScope.launch {
        val wasTaken = id in ui.value.takenToday
        doses.toggle(id, time.today())
        haptics.play(if (wasTaken) HapticEvent.TAP else HapticEvent.SUCCESS)
    }

    fun finishSetup(picked: List<Supplement>) = save { picked }

    fun save(s: Supplement) = save { list -> list.filter { it.id != s.id } + s }

    fun delete(id: String) = save { list -> list.filter { it.id != id } }

    private fun save(change: (List<Supplement>) -> List<Supplement>) = viewModelScope.launch {
        users.updateSettings { it.copy(supplements = change(it.supplements.orEmpty())) }
        scheduler.reschedule()
    }
}

@Composable
internal fun SupplementsScreen(vm: SupplementsViewModel, onBack: () -> Unit) {
    val u by vm.ui.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Supplement?>(null) }
    ExtrasScreen("Supplements", onBack) {
        if (!u.setUp) {
            item { SetupCard(vm::finishSetup) }
            return@ExtrasScreen
        }
        item {
            GbCard {
                Overline("Today · ${u.takenToday.count { id -> u.list.any { it.id == id } }} of ${u.list.size}")
                if (u.list.isEmpty()) Text("No supplements yet. Add the ones you take.", style = Gb.type.body, color = Gb.spec.textMuted)
                u.list.forEach { s ->
                    val done = s.id in u.takenToday
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(if (done) Gb.spec.accent else Gb.spec.surfaceHigh)
                                .clickable(role = Role.Checkbox) { vm.toggle(s.id) }
                                .semantics { contentDescription = if (done) "${s.name} taken" else "Mark ${s.name} taken" },
                            contentAlignment = Alignment.Center,
                        ) { if (done) Icon(GbIcons.Check, null, tint = Gb.spec.onAccent) }
                        Column(Modifier.weight(1f).padding(start = 12.dp).clickable { editing = s }) {
                            Text(s.name, style = Gb.type.bodyStrong, color = Gb.spec.text)
                            val bits = buildList {
                                add(s.dose); add(fmtTime(s.minute, u.use24))
                                if (s.proteinG > 0) add("${s.proteinG.roundToInt()} g protein")
                                if (s.reminder) add("reminder on")
                            }
                            Text(bits.joinToString(" · "), style = Gb.type.label, color = Gb.spec.textMuted)
                        }
                        val streak = u.streaks[s.id] ?: 0
                        if (streak >= 2) Text("$streak-day streak", style = Gb.type.label, color = Gb.spec.accent)
                    }
                }
                if (u.list.any { it.proteinG > 0 }) Text("Protein supplements are added to Snacks when you tick them.", style = Gb.type.label, color = Gb.spec.textMuted)
            }
        }
        item { SecondaryButton("Add a supplement", { editing = Supplement("custom_${System.currentTimeMillis()}", "", "", 9 * 60) }, Modifier.fillMaxWidth()) }
    }
    editing?.let { s -> EditDialog(s, u.use24, onSave = { vm.save(it); editing = null }, onDelete = { vm.delete(s.id); editing = null }, onDismiss = { editing = null }) }
}

@Composable
private fun SetupCard(onDone: (List<Supplement>) -> Unit) {
    var picked by rememberSaveable { mutableStateOf(setOf<String>()) }
    GbCard {
        Overline("Which do you take?")
        Text("Pick yours; you can change doses, times and reminders after.", style = Gb.type.body, color = Gb.spec.textMuted)
        SupplementCatalog.presets.forEach { p ->
            val on = p.id in picked
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Checkbox) { picked = if (on) picked - p.id else picked + p.id }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(if (on) Gb.spec.accent else Gb.spec.surfaceHigh), contentAlignment = Alignment.Center) {
                    if (on) Icon(GbIcons.Check, null, tint = Gb.spec.onAccent, modifier = Modifier.size(18.dp))
                }
                Column(Modifier.padding(start = 12.dp)) {
                    Text(p.name, style = Gb.type.body, color = Gb.spec.text)
                    Text(p.dose, style = Gb.type.label, color = Gb.spec.textMuted)
                }
            }
        }
        PrimaryButton(if (picked.isEmpty()) "I don't take any" else "Save ${picked.size}", { onDone(SupplementCatalog.presets.filter { it.id in picked }) })
    }
}

@Composable
private fun EditDialog(s: Supplement, use24: Boolean, onSave: (Supplement) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(s.name) }
    var dose by remember { mutableStateOf(s.dose) }
    var minute by remember { mutableStateOf(s.minute) }
    var reminder by remember { mutableStateOf(s.reminder) }
    var protein by remember { mutableStateOf(if (s.proteinG > 0) s.proteinG.roundToInt().toString() else "") }
    var kcal by remember { mutableStateOf(if (s.kcal > 0) s.kcal.roundToInt().toString() else "") }
    val isNew = s.name.isBlank()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Gb.spec.surface,
        title = { Text(if (isNew) "Add supplement" else s.name, color = Gb.spec.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GbField(name, { name = it }, "Name")
                GbField(dose, { dose = it }, "Dose (e.g. 5 g, 1 tablet)")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Time", style = Gb.type.body, color = Gb.spec.text, modifier = Modifier.weight(1f))
                    Stepper(fmtTime(minute, use24), { minute = (minute - 30 + 1440) % 1440 }, { minute = (minute + 30) % 1440 })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Reminder", style = Gb.type.body, color = Gb.spec.text, modifier = Modifier.weight(1f))
                    Switch(reminder, { reminder = it }, colors = SwitchDefaults.colors(checkedTrackColor = Gb.spec.accent, checkedThumbColor = Gb.spec.onAccent))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GbField(protein, { protein = it.filter { c -> c.isDigit() || c == '.' } }, "Protein g", Modifier.weight(1f), number = true)
                    GbField(kcal, { kcal = it.filter { c -> c.isDigit() || c == '.' } }, "kcal", Modifier.weight(1f), number = true)
                }
            }
        },
        confirmButton = {
            TextButton({
                onSave(s.copy(name = name.trim(), dose = dose.trim().ifBlank { "1 dose" }, minute = minute, reminder = reminder,
                    proteinG = protein.toDoubleOrNull() ?: 0.0, kcal = kcal.toDoubleOrNull() ?: 0.0))
            }, enabled = name.isNotBlank()) { Text("Save", color = Gb.spec.accent) }
        },
        dismissButton = {
            Row {
                if (!isNew) TextButton(onDelete) { Text("Delete", color = Gb.spec.danger) }
                TextButton(onDismiss) { Text("Cancel", color = Gb.spec.textMuted) }
            }
        },
    )
}
