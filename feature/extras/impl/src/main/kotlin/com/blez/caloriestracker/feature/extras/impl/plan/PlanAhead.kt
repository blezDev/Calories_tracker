@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.blez.caloriestracker.feature.extras.impl.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.domain.calc.DayPlanAdjust
import com.blez.caloriestracker.core.domain.calc.TargetCalculator
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.usecase.ObserveDailyTargets
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.FestivalDay
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.core.ui.Stepper
import com.blez.caloriestracker.feature.extras.impl.ExtrasScreen
import com.blez.caloriestracker.feature.extras.impl.GbField
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

data class PlanDay(val date: LocalDate, val kcal: Int, val carbsG: Int, val training: Boolean, val festival: FestivalDay?)

data class PlanAheadUi(
    val cycling: Boolean = false,
    val weekdays: Set<Int> = emptySet(),
    val baseKcal: Int = 0,
    val week: List<PlanDay> = emptyList(),
    val nextWeek: List<PlanDay> = emptyList(),
    val festivals: List<FestivalDay> = emptyList(),
    val today: LocalDate = LocalDate.now(),
)

@HiltViewModel
class PlanAheadViewModel @Inject constructor(
    private val users: UserRepository,
    targets: ObserveDailyTargets,
    private val time: TimeProvider,
    private val haptics: HapticEngine,
) : ViewModel() {
    val ui: StateFlow<PlanAheadUi> = combine(users.profile.filterNotNull(), users.settings, targets()) { p, s, base ->
        val wd = DayPlanAdjust.weekdays(s, p.trainingDaysPerWeek)
        val today = time.today()
        fun week(start: LocalDate) = (0..6L).map { i ->
            val d = start.plusDays(i)
            val t = DayPlanAdjust.adjust(base, d, s, p.trainingDaysPerWeek, TargetCalculator.kcalFloor(p.sex))
            PlanDay(d, t.kcal, t.carbsG, d.dayOfWeek.value in wd, DayPlanAdjust.festivalOn(d, s.festivals))
        }
        val start = DayPlanAdjust.weekStart(today)
        PlanAheadUi(
            s.calorieCycling, wd, base.kcal, week(start), week(start.plusDays(7)),
            s.festivals.filter { it.epochDay >= start.toEpochDay() }.sortedBy { it.epochDay }, today,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlanAheadUi())

    fun setCycling(on: Boolean) = viewModelScope.launch { users.updateSettings { it.copy(calorieCycling = on) }; haptics.play(HapticEvent.SELECT) }

    fun toggleWeekday(d: Int) = viewModelScope.launch {
        val cur = ui.value.weekdays
        val next = if (d in cur) cur - d else cur + d
        if (next.isEmpty()) return@launch
        users.updateSettings { it.copy(trainingWeekdays = next) }
        haptics.play(HapticEvent.TICK)
    }

    fun addFestival(date: LocalDate, name: String, extra: Int) = viewModelScope.launch {
        val today = time.today().toEpochDay()
        users.updateSettings { s ->
            val keep = s.festivals.filter { it.epochDay != date.toEpochDay() && it.epochDay >= today - 60 }
            s.copy(festivals = keep + FestivalDay(date.toEpochDay(), name.trim().ifBlank { "Festival" }, extra.coerceIn(100, DayPlanAdjust.MAX_FESTIVAL_EXTRA), today))
        }
        haptics.play(HapticEvent.SUCCESS)
    }

    fun removeFestival(epochDay: Long) = viewModelScope.launch { users.updateSettings { s -> s.copy(festivals = s.festivals.filter { it.epochDay != epochDay }) } }
}

private val festivalIdeas = listOf("Diwali", "Holi", "Wedding", "Birthday", "Eid", "Christmas", "Pongal", "Onam", "Party", "Cheat day")

@Composable
internal fun PlanAheadScreen(vm: PlanAheadViewModel, onBack: () -> Unit) {
    val u by vm.ui.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    ExtrasScreen("Plan ahead", onBack) {
        item {
            GbCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Calorie cycling", style = Gb.type.title, color = Gb.spec.text)
                        Text("More carbs on training days, fewer on rest days. Protein stays the same and the weekly total doesn't change.", style = Gb.type.label, color = Gb.spec.textMuted)
                    }
                    Switch(u.cycling, vm::setCycling, colors = SwitchDefaults.colors(checkedTrackColor = Gb.spec.accent, checkedThumbColor = Gb.spec.onAccent))
                }
                Overline("Training days")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DayOfWeek.entries.forEach { d ->
                        val on = d.value in u.weekdays
                        Box(
                            Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp)).background(if (on) Gb.spec.accent else Gb.spec.surfaceHigh)
                                .clickable(role = Role.Checkbox) { vm.toggleWeekday(d.value) }
                                .semantics { contentDescription = "${d.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${if (on) "training" else "rest"}" },
                            contentAlignment = Alignment.Center,
                        ) { Text(d.getDisplayName(TextStyle.NARROW, Locale.ENGLISH), style = Gb.type.bodyStrong, color = if (on) Gb.spec.onAccent else Gb.spec.textMuted) }
                    }
                }
            }
        }
        item { WeekCard("This week", u.week, u.today, u.baseKcal) }
        item {
            GbCard {
                Overline("Festival and cheat days")
                Text("Plan a bigger day in advance. The extra is taken off the other days of that week, so your weekly rate stays on track and your streak is safe.", style = Gb.type.body, color = Gb.spec.textMuted)
                u.festivals.forEach { f ->
                    val d = LocalDate.ofEpochDay(f.epochDay)
                    val payers = DayPlanAdjust.payDays(f).size
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${f.name} · ${d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}", style = Gb.type.bodyStrong, color = Gb.spec.text)
                            Text("+${f.extraKcal} kcal that day · −${if (payers > 0) f.extraKcal / payers else 0} on $payers other day${if (payers == 1) "" else "s"}", style = Gb.type.label, color = Gb.spec.textMuted)
                        }
                        Icon(GbIcons.Trash, null, tint = Gb.spec.textMuted, modifier = Modifier.size(40.dp).padding(10.dp)
                            .clickable(role = Role.Button) { vm.removeFestival(f.epochDay) }.semantics { contentDescription = "Remove ${f.name}" })
                    }
                }
                SecondaryButton("Plan a festival day", { adding = true }, Modifier.fillMaxWidth())
            }
        }
        if (u.nextWeek.any { it.festival != null }) item { WeekCard("Next week", u.nextWeek, u.today, u.baseKcal) }
    }
    if (adding) AddFestivalDialog(u.today, onAdd = { d, n, e -> vm.addFestival(d, n, e); adding = false }, onDismiss = { adding = false })
}

@Composable
private fun WeekCard(title: String, days: List<PlanDay>, today: LocalDate, base: Int) {
    GbCard {
        Overline(title)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            days.forEach { d ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (d.date == today) Gb.spec.surfaceHigh else Gb.spec.surface).padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(d.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.ENGLISH), style = Gb.type.label, color = Gb.spec.textMuted)
                    Text("${d.kcal}", style = Gb.type.bodyStrong, color = when {
                        d.festival != null -> Gb.spec.warning
                        d.kcal > base -> Gb.spec.accent
                        else -> Gb.spec.text
                    }, textAlign = TextAlign.Center)
                    Text(if (d.festival != null) "fest" else if (d.training) "train" else "rest", style = Gb.type.label, color = Gb.spec.textMuted)
                }
            }
        }
        Text("Weekly total: ${days.sumOf { it.kcal }} kcal (${base * 7} without adjustments).", style = Gb.type.label, color = Gb.spec.textMuted)
    }
}

@Composable
private fun AddFestivalDialog(today: LocalDate, onAdd: (LocalDate, String, Int) -> Unit, onDismiss: () -> Unit) {
    // Upcoming days whose week still has at least 2 other days ahead to balance it.
    val options = remember(today) { (0..45L).map { today.plusDays(it) }.filter { DayPlanAdjust.canPlan(it.toEpochDay(), today.toEpochDay()) } }
    var date by remember { mutableStateOf(options.firstOrNull()) }
    var name by remember { mutableStateOf("") }
    var extra by remember { mutableIntStateOf(700) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Gb.spec.surface,
        title = { Text("Plan a festival day", color = Gb.spec.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    festivalIdeas.forEach { ChoiceChip(it, name == it, { name = it }) }
                }
                GbField(name, { name = it.take(24) }, "Name")
                Overline("Day")
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(options.size) { i ->
                        val d = options[i]
                        ChoiceChip("${d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} ${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}", date == d, { date = d })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Extra kcal", style = Gb.type.body, color = Gb.spec.text, modifier = Modifier.weight(1f))
                    Stepper("+$extra", { extra = (extra - 100).coerceAtLeast(100) }, { extra = (extra + 100).coerceAtMost(DayPlanAdjust.MAX_FESTIVAL_EXTRA) })
                }
                Text("A festive thali with sweets is often 600–1,000 kcal more than usual.", style = Gb.type.label, color = Gb.spec.textMuted)
            }
        },
        confirmButton = { TextButton({ date?.let { onAdd(it, name, extra) } }, enabled = date != null) { Text("Plan it", color = Gb.spec.accent) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel", color = Gb.spec.textMuted) } },
    )
}
