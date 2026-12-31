@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.blez.caloriestracker.feature.extras.impl.fasting

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.domain.calc.FastingStages
import com.blez.caloriestracker.core.domain.repository.FastingRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.FastPlan
import com.blez.caloriestracker.core.model.FastSession
import com.blez.caloriestracker.core.ui.BuddyMascot
import com.blez.caloriestracker.core.ui.BuddyMood
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.ProgressRing
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.core.ui.Stepper
import com.blez.caloriestracker.feature.extras.impl.ExtrasScreen
import com.blez.caloriestracker.feature.extras.impl.fmtDuration
import com.blez.caloriestracker.feature.extras.impl.fmtTime
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

data class FastingUi(
    val plan: FastPlan = FastPlan.P16_8,
    val customHours: Int = 14,
    val targetHours: Int = 16,
    val active: FastSession? = null,
    val nowMs: Long = 0,
    val history: List<FastSession> = emptyList(),
    val streak: Int = 0,
    val use24: Boolean = false,
)

@HiltViewModel
class FastingViewModel @Inject constructor(
    private val repo: FastingRepository,
    private val users: UserRepository,
    private val time: TimeProvider,
    private val haptics: HapticEngine,
    private val reminders: com.blez.caloriestracker.feature.extras.impl.reminders.SmartReminderScheduler,
) : ViewModel() {
    private val tick = MutableStateFlow(time.nowMs())

    val ui: StateFlow<FastingUi> = combine(repo.sessions, users.settings, tick) { sessions, s, now ->
        val target = FastingStages.target(s.fastPlan, s.customFastHours)
        FastingUi(s.fastPlan, s.customFastHours, target, sessions.firstOrNull { it.active }, now, sessions.filter { !it.active }.take(10), streak(sessions), s.use24Hour)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FastingUi())

    fun tick() { tick.value = time.nowMs() }

    fun setPlan(p: FastPlan) = viewModelScope.launch { users.updateSettings { it.copy(fastPlan = p) }; haptics.play(HapticEvent.SELECT) }
    fun setCustom(h: Int) = viewModelScope.launch { users.updateSettings { it.copy(customFastHours = h.coerceIn(10, 36)) } }

    /** [hoursAgo]: the fast began after a meal earlier (0 = now). */
    fun start(hoursAgo: Int) = viewModelScope.launch {
        val u = ui.value
        repo.start(u.targetHours, if (u.plan == FastPlan.CUSTOM) "${u.customHours}h" else u.plan.label, time.nowMs() - hoursAgo * 3_600_000L)
        runCatching { reminders.rescheduleFast() }
        haptics.play(HapticEvent.SUCCESS); tick()
    }

    fun end() = viewModelScope.launch {
        ui.value.active?.let { repo.end(it.id, time.nowMs()); haptics.play(HapticEvent.SUCCESS) }
        runCatching { reminders.rescheduleFast() }
    }

    fun delete(id: Long) = viewModelScope.launch { repo.delete(id) }

    /** Days in a row (ending today or yesterday) with a fast that reached ~90% of its target. */
    private fun streak(sessions: List<FastSession>): Int {
        val zone = time.zone()
        val doneDays = sessions.filter { val e = it.endMs; e != null && e - it.startMs >= it.targetHours * 3_600_000L * 0.9 }
            .map { Instant.ofEpochMilli(it.endMs!!).atZone(zone).toLocalDate() }.toSet()
        var d: LocalDate = time.today().let { if (it in doneDays) it else it.minusDays(1) }
        var n = 0
        while (d in doneDays) { n++; d = d.minusDays(1) }
        return n
    }
}

@Composable
internal fun FastingScreen(vm: FastingViewModel, onBack: () -> Unit) {
    val u by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(u.active?.id) { while (u.active != null) { vm.tick(); delay(30_000) } }
    ExtrasScreen("Fasting", onBack) {
        item {
            GbCard {
                val a = u.active
                if (a != null) {
                    val elapsedMs = u.nowMs - a.startMs
                    val hours = elapsedMs / 3_600_000.0
                    val targetMs = a.targetHours * 3_600_000L
                    val stage = FastingStages.stageAt(hours)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProgressRing(
                            (elapsedMs.toFloat() / targetMs).coerceIn(0f, 1f), fmtDuration(elapsedMs), "of ${a.targetHours} h",
                            "Fasting for ${fmtDuration(elapsedMs)} of ${a.targetHours} hours", size = 150.dp,
                        )
                        Column(Modifier.weight(1f).padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            BuddyMascot(BuddyMood.SLEEPY, size = 44.dp)
                            Overline(stage.title)
                            Text(stage.text, style = Gb.type.body, color = Gb.spec.text)
                        }
                    }
                    val left = targetMs - elapsedMs
                    Text(
                        if (left > 0) "${fmtDuration(left)} to go · eating window opens at ${fmtTime(minuteOf(a.startMs + targetMs, vm), u.use24)}"
                        else "Target reached ${fmtDuration(-left)} ago. Nice work!",
                        style = Gb.type.label, color = Gb.spec.textMuted,
                    )
                    PrimaryButton(if (left > 0) "End fast" else "Break fast", vm::end)
                } else {
                    Text("Not fasting", style = Gb.type.title, color = Gb.spec.text)
                    Text("Start when you finish your last meal. Water, black coffee and plain tea are fine during a fast.", style = Gb.type.body, color = Gb.spec.textMuted)
                    PrimaryButton("Start ${u.targetHours}-hour fast", { vm.start(0) })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton("Ate 1 h ago", { vm.start(1) }, Modifier.weight(1f))
                        SecondaryButton("Ate 2 h ago", { vm.start(2) }, Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            GbCard {
                Overline("Plan")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FastPlan.entries.forEach { p -> ChoiceChip(p.label, u.plan == p, { vm.setPlan(p) }) }
                }
                if (u.plan == FastPlan.CUSTOM) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Fast length", style = Gb.type.body, color = Gb.spec.text, modifier = Modifier.weight(1f))
                        Stepper("${u.customHours} h", { vm.setCustom(u.customHours - 1) }, { vm.setCustom(u.customHours + 1) })
                    }
                }
                Text(
                    when (u.plan) {
                        FastPlan.OMAD -> "One meal a day: a 23-hour fast and a 1-hour eating window. Hard to hit protein; plan a big, protein-rich meal."
                        FastPlan.CUSTOM -> "Fast for ${u.customHours} hours, eat within ${24 - u.customHours}."
                        else -> "Fast for ${u.plan.fastHours} hours, eat within ${24 - u.plan.fastHours}."
                    },
                    style = Gb.type.label, color = Gb.spec.textMuted,
                )
                if (u.targetHours >= 20) Text("Long fasts aren't for everyone. Skip them if you're pregnant, diabetic or have a history of eating disorders.", style = Gb.type.label, color = Gb.spec.warning)
            }
        }
        item {
            GbCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Overline("Fasting streak")
                        Text("${u.streak} day${if (u.streak == 1) "" else "s"}", style = Gb.type.number, color = Gb.spec.text)
                    }
                    Text("A fast counts when you reach 90% of its target.", style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.weight(1.4f))
                }
                if (u.history.isNotEmpty()) {
                    Overline("Recent")
                    u.history.forEach { f ->
                        val dur = (f.endMs ?: 0) - f.startMs
                        val hit = dur >= f.targetHours * 3_600_000L * 0.9
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(java.time.Instant.ofEpochMilli(f.startMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate().let { "${it.dayOfMonth} ${it.month.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() }}" },
                                style = Gb.type.body, color = Gb.spec.textMuted, modifier = Modifier.weight(0.6f))
                            Text("${fmtDuration(dur)} of ${f.targetHours} h", style = Gb.type.body, color = Gb.spec.text, modifier = Modifier.weight(1f))
                            Box(Modifier.weight(0.4f), contentAlignment = Alignment.CenterEnd) {
                                Text(if (hit) "Done" else "Short", style = Gb.type.label, color = if (hit) Gb.spec.accent else Gb.spec.textMuted)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun minuteOf(ms: Long, @Suppress("UNUSED_PARAMETER") vm: FastingViewModel): Int =
    java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalTime().let { it.hour * 60 + it.minute }
