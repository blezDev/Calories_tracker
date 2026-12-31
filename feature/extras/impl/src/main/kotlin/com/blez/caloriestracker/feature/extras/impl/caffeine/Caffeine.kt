@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.blez.caloriestracker.feature.extras.impl.caffeine

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.blez.caloriestracker.core.domain.calc.Caffeine
import com.blez.caloriestracker.core.domain.repository.CaffeineRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.CaffeineEntry
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.MacroRow
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.feature.extras.impl.ExtrasScreen
import com.blez.caloriestracker.feature.extras.impl.GbField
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
import javax.inject.Inject
import kotlin.math.roundToInt

data class CaffeineUi(
    val today: List<CaffeineEntry> = emptyList(),
    val nowMg: Int = 0,
    val bedtimeMg: Int = 0,
    val bedtimeMinute: Int = 22 * 60 + 30,
    val todayMg: Int = 0,
    /** Last time today a cup still clears below the bedtime limit, minutes after midnight. */
    val cutoffMinute: Int? = null,
    val use24: Boolean = false,
)

@HiltViewModel
class CaffeineViewModel @Inject constructor(
    private val repo: CaffeineRepository,
    private val users: UserRepository,
    private val time: TimeProvider,
    private val haptics: HapticEngine,
) : ViewModel() {
    private val tick = MutableStateFlow(time.nowMs())

    val ui: StateFlow<CaffeineUi> = combine(repo.since(time.nowMs() - 36 * 3_600_000L), users.settings, tick) { entries, s, now ->
        val zone = time.zone()
        val today = time.today()
        var bed = today.atTime(s.sleepMinute / 60, s.sleepMinute % 60).atZone(zone).toInstant().toEpochMilli()
        // After midnight but before wake-up, "bedtime" already passed: look at tonight's.
        if (s.sleepMinute < s.wakeMinute) bed += 24 * 3_600_000L
        if (bed < now - 3 * 3_600_000L) bed += 24 * 3_600_000L
        val todays = entries.filter { Instant.ofEpochMilli(it.atMs).atZone(zone).toLocalDate() == today }
        // A typical 100 mg cup decays below 50 mg in one half-life (5 h): latest cup = bedtime − 5 h.
        val cutoff = ((bed - (Caffeine.HALF_LIFE_H * 3_600_000).toLong()))
        val cutoffMin = Instant.ofEpochMilli(cutoff).atZone(zone).toLocalTime().let { it.hour * 60 + it.minute }
        CaffeineUi(
            today = todays, nowMg = Caffeine.remainingAt(entries, now).roundToInt(), bedtimeMg = Caffeine.remainingAt(entries, bed).roundToInt(),
            bedtimeMinute = s.sleepMinute, todayMg = todays.sumOf { it.mg }, cutoffMinute = cutoffMin, use24 = s.use24Hour,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CaffeineUi())

    fun tick() { tick.value = time.nowMs() }

    fun add(mg: Int, label: String) = viewModelScope.launch {
        repo.add(mg.coerceIn(1, 1000), label, time.nowMs()); haptics.play(HapticEvent.SUCCESS); tick()
    }

    fun remove(id: Long) = viewModelScope.launch { repo.remove(id); haptics.play(HapticEvent.TAP) }
}

@Composable
internal fun CaffeineScreen(vm: CaffeineViewModel, onBack: () -> Unit) {
    val u by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { while (true) { vm.tick(); delay(60_000) } }
    var customMg by remember { mutableStateOf("") }
    ExtrasScreen("Caffeine", onBack) {
        item {
            GbCard {
                Row {
                    Column(Modifier.weight(1f)) {
                        Overline("In your system now")
                        Text("${u.nowMg} mg", style = Gb.type.bigNumber, color = Gb.spec.text)
                    }
                    Column(Modifier.weight(1f)) {
                        Overline("At bedtime (${fmtTime(u.bedtimeMinute, u.use24)})", color = if (u.bedtimeMg > Caffeine.BEDTIME_LIMIT_MG) Gb.spec.warning else Gb.spec.accent)
                        Text("${u.bedtimeMg} mg", style = Gb.type.bigNumber, color = if (u.bedtimeMg > Caffeine.BEDTIME_LIMIT_MG) Gb.spec.warning else Gb.spec.text)
                    }
                }
                Text(
                    when {
                        u.bedtimeMg > Caffeine.BEDTIME_LIMIT_MG -> "That's still a lot at bedtime and may keep you up. Switch to decaf, herbal tea or water for the rest of the day."
                        u.cutoffMinute != null -> "Caffeine halves about every 5 hours. Have your last cup by ${fmtTime(u.cutoffMinute!!, u.use24)} to sleep well."
                        else -> ""
                    },
                    style = Gb.type.body, color = Gb.spec.textMuted,
                )
                MacroRow("Today", "${u.todayMg} / ${Caffeine.DAILY_LIMIT_MG} mg", u.todayMg / Caffeine.DAILY_LIMIT_MG.toFloat(), if (u.todayMg > Caffeine.DAILY_LIMIT_MG) Gb.spec.warning else Gb.spec.accent)
            }
        }
        item {
            GbCard {
                Overline("Add a drink")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Caffeine.presets.forEach { p -> ChoiceChip("${p.label} · ${p.mg}", false, { vm.add(p.mg, p.label) }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GbField(customMg, { customMg = it.filter(Char::isDigit).take(4) }, "Other (mg)", Modifier.weight(1f), number = true)
                    SecondaryButton("Add", { customMg.toIntOrNull()?.let { vm.add(it, "Other"); customMg = "" } })
                }
            }
        }
        if (u.today.isNotEmpty()) item {
            GbCard {
                Overline("Today")
                u.today.forEach { e ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        val t = Instant.ofEpochMilli(e.atMs).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
                        Text(fmtTime(t.hour * 60 + t.minute, u.use24), style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.weight(0.35f))
                        Text("${e.label} · ${e.mg} mg", style = Gb.type.body, color = Gb.spec.text, modifier = Modifier.weight(1f))
                        Icon(GbIcons.Trash, null, tint = Gb.spec.textMuted, modifier = Modifier.size(36.dp).padding(8.dp)
                            .clickable(role = Role.Button) { vm.remove(e.id) }.semantics { contentDescription = "Remove ${e.label}" })
                    }
                }
            }
        }
    }
}
