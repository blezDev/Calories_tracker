package com.blez.caloriestracker.feature.progress.impl

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.domain.calc.AdaptiveTdee
import com.blez.caloriestracker.core.domain.calc.TdeeEstimate
import com.blez.caloriestracker.core.domain.calc.TrendPoint
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WeightRepository
import com.blez.caloriestracker.core.domain.usecase.ObserveAdaptiveTdee
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.WeighIn
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlin.math.abs

internal data class WeightState(
    val trend: List<TrendPoint> = emptyList(),
    val estimate: TdeeEstimate? = null,
    val override: Int? = null,
    val dismissedToday: Boolean = false,
    val goalKg: Double? = null,
)

@HiltViewModel
internal class WeightViewModel @Inject constructor(
    private val weights: WeightRepository,
    private val users: UserRepository,
    adaptive: ObserveAdaptiveTdee,
    private val haptics: HapticEngine,
    private val plateau: com.blez.caloriestracker.core.domain.usecase.PlateauExplainer,
) : ViewModel() {
    /** The plateau explainer card, when your trend or lifts have stalled (at most once a week). */
    val plateauCard = kotlinx.coroutines.flow.MutableStateFlow<com.blez.caloriestracker.core.domain.usecase.PlateauCard?>(null)

    init { viewModelScope.launch { plateauCard.value = runCatching { plateau.card() }.getOrNull() } }

    fun plateauAction() = viewModelScope.launch {
        plateauCard.value?.result?.action?.let { plateau.apply(it) }
        plateauCard.value = null
        haptics.play(HapticEvent.SUCCESS)
    }

    fun plateauDismiss() = viewModelScope.launch { plateau.dismiss(); plateauCard.value = null }

    val state: StateFlow<WeightState> = combine(weights.weighIns, adaptive(), users.settings, users.goal) { w, e, s, g ->
        WeightState(
            AdaptiveTdee.trend(w), e, s.tdeeOverride,
            s.tdeeDismissedEpochDay == LocalDate.now().toEpochDay(), g?.targetWeightKg,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightState())

    fun log(kg: Double) = viewModelScope.launch {
        weights.log(WeighIn(LocalDate.now(), kg))
        // Keep the profile's weight current so protein and water targets follow it.
        users.profile.first()?.let { users.saveProfile(it.copy(weightKg = kg)) }
        haptics.play(HapticEvent.SUCCESS)
    }

    fun applyTdee(kcal: Int?) = viewModelScope.launch { users.updateSettings { it.copy(tdeeOverride = kcal) }; haptics.play(HapticEvent.SELECT) }
    fun dismiss() = viewModelScope.launch { users.updateSettings { it.copy(tdeeDismissedEpochDay = LocalDate.now().toEpochDay()) } }
}

private val dFmt = DateTimeFormatter.ofPattern("d MMM")

@Composable
internal fun WeightScreen(vm: WeightViewModel, onBack: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    var input by remember { mutableStateOf("") }
    var range by remember { mutableStateOf(30) }
    LazyColumn(
        Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Gb.spec.surface).clickable(role = Role.Button, onClick = onBack), contentAlignment = Alignment.Center) {
                    Icon(GbIcons.Back, "Back", tint = Gb.spec.text, modifier = Modifier.size(22.dp))
                }
                Text("Weight", style = Gb.type.headline, color = Gb.spec.text, modifier = Modifier.weight(1f).padding(start = 12.dp))
            }
        }
        item {
            GbCard {
                val last = s.trend.lastOrNull()
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(last?.let { "%.1f".format(it.trendKg) } ?: "–", style = Gb.type.bigNumber, color = Gb.spec.text)
                    Text(" kg trend", style = Gb.type.body, color = Gb.spec.textMuted, modifier = Modifier.padding(bottom = 4.dp))
                }
                Text("Your trend smooths out daily water swings. Weigh in the morning, after the bathroom, for the best read.", style = Gb.type.label, color = Gb.spec.textMuted)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        input, { input = it.take(5) }, label = { Text("Today (kg)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f),
                    )
                    val kg = input.replace(',', '.').toDoubleOrNull()?.takeIf { it in 25.0..300.0 }
                    PrimaryButton("Log", { kg?.let { vm.log(it); input = "" } }, Modifier.width(96.dp), enabled = kg != null)
                }
            }
        }
        item {
            GbCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(30, 90, 365).forEach { d -> ChoiceChip(if (d == 365) "1 year" else "$d days", range == d, { range = d }) }
                }
                val pts = s.trend.filter { !it.date.isBefore(LocalDate.now().minusDays(range.toLong())) }
                if (pts.size < 2) Text("Log a few weigh-ins to see your trend.", style = Gb.type.body, color = Gb.spec.textMuted)
                else TrendChart(pts, s.goalKg)
            }
        }
        item(key = "plateau") {
            val card by vm.plateauCard.collectAsStateWithLifecycle()
            card?.let { c ->
                com.blez.caloriestracker.core.ui.InsightCard(
                    overline = "Plateau check", headline = c.result.headline, body = c.explanation, byBuddy = c.smart,
                    actionLabel = c.result.action?.label, onAction = vm::plateauAction, onDismiss = vm::plateauDismiss,
                )
            }
        }
        item { s.estimate?.let { TdeeCard(it, s.override, s.dismissedToday, vm) } }
    }
}

@Composable
private fun TrendChart(pts: List<TrendPoint>, goal: Double?) {
    val dot = Gb.spec.textMuted
    val line = Gb.spec.accent
    val goalC = Gb.spec.water
    val vals = pts.flatMap { listOfNotNull(it.scaleKg, it.trendKg) } + listOfNotNull(goal?.takeIf { g -> pts.any { abs(it.trendKg - g) < 8 } })
    val min = vals.min() - 0.5; val max = vals.max() + 0.5
    Canvas(Modifier.fillMaxWidth().height(180.dp)) {
        fun x(i: Int) = i * size.width / (pts.size - 1).coerceAtLeast(1)
        fun y(v: Double) = (size.height * (1 - (v - min) / (max - min))).toFloat()
        goal?.let { g -> if (g in min..max) drawLine(goalC.copy(alpha = 0.6f), Offset(0f, y(g)), Offset(size.width, y(g)), strokeWidth = 2f) }
        pts.forEachIndexed { i, p -> p.scaleKg?.let { drawCircle(dot, 4f, Offset(x(i), y(it))) } }
        val path = Path()
        pts.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(i), y(p.trendKg)) else path.lineTo(x(i), y(p.trendKg)) }
        drawPath(path, line, style = Stroke(5f))
    }
    Row {
        Text(pts.first().date.format(dFmt), style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.weight(1f))
        Text(pts.last().date.format(dFmt), style = Gb.type.label, color = Gb.spec.textMuted)
    }
}

@Composable
private fun TdeeCard(e: TdeeEstimate, override: Int?, dismissed: Boolean, vm: WeightViewModel) {
    GbCard {
        Overline("Your real burn")
        val tdee = e.tdee
        if (tdee == null) {
            Text("Gym Buddy measures your actual maintenance calories from what you log and how your trend moves.", style = Gb.type.body, color = Gb.spec.text)
            Text("Needs ${e.needs}.", style = Gb.type.label, color = Gb.spec.textMuted)
            return@GbCard
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$tdee", style = Gb.type.bigNumber, color = Gb.spec.text)
            Text(" kcal/day", style = Gb.type.body, color = Gb.spec.textMuted, modifier = Modifier.padding(bottom = 4.dp))
        }
        val diff = e.difference ?: 0
        Text(
            "Formula said ${e.formulaTdee}. " + when {
                abs(diff) < 100 -> "That's close: the formula fits you."
                diff > 0 -> "You burn about $diff kcal more than it guessed."
                else -> "You burn about ${-diff} kcal less than it guessed."
            },
            style = Gb.type.body, color = Gb.spec.text,
        )
        Text(
            "From ${e.loggedDays} fully logged days, avg ${e.avgIntake} kcal eaten, trend %+.2f kg/week.".format(e.trendKgPerWeek ?: 0.0),
            style = Gb.type.label, color = Gb.spec.textMuted,
        )
        val early = e.goalEarliest; val late = e.goalLatest
        if (early != null && late != null) {
            Text("At this pace you reach your goal between ${early.format(dFmt)} and ${late.format(DateTimeFormatter.ofPattern("d MMM yyyy"))}.", style = Gb.type.bodyStrong, color = Gb.spec.accent)
        }
        when {
            override != null -> {
                Text("Your targets use the measured $override kcal.", style = Gb.type.label, color = Gb.spec.accent)
                Row {
                    if (abs(override - tdee) >= 50) TextButton({ vm.applyTdee(tdee) }) { Text("Update to $tdee") }
                    TextButton({ vm.applyTdee(null) }) { Text("Back to the formula") }
                }
            }
            e.worthSuggesting && !dismissed -> Row {
                TextButton({ vm.applyTdee(tdee) }) { Text("Use $tdee for my targets") }
                TextButton(vm::dismiss) { Text("Not now") }
            }
        }
        Text("Targets still respect the safety floor and the max weekly rate.", style = Gb.type.label, color = Gb.spec.textMuted)
    }
}
