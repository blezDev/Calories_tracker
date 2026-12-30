package com.blez.caloriestracker.feature.onboarding.impl.steps

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.domain.calc.TargetCalculator
import com.blez.caloriestracker.core.model.Difficulty
import com.blez.caloriestracker.core.model.GoalType
import com.blez.caloriestracker.core.model.RateOption
import com.blez.caloriestracker.core.model.UnitSystem
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.feature.onboarding.impl.DraftUpdate
import com.blez.caloriestracker.feature.onboarding.impl.OnboardingDraft
import com.blez.caloriestracker.feature.onboarding.impl.OnboardingStep
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlin.math.abs

internal class GoalStep @Inject constructor() : OnboardingStep {
    override val id = "goal"
    override val order = 30
    override val title = "Your goal"
    override val why = "How fast you want to change sets your daily calories. Slower is easier to stick with."
    override val buddyLine = "Pick a pace you can keep for months."

    override fun isValid(draft: OnboardingDraft) = when (draft.goalType) {
        GoalType.LOSE -> draft.targetKg < draft.weightKg
        GoalType.GAIN -> draft.targetKg > draft.weightKg
        else -> true
    }

    @Composable
    override fun Content(draft: OnboardingDraft, update: DraftUpdate) {
        val imperial = draft.unit == UnitSystem.IMPERIAL
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Chips(GoalType.entries, { it == draft.goalType }, { it.label }) { g ->
                update { d ->
                    val target = when (g) {
                        GoalType.LOSE -> if (d.targetKg < d.weightKg) d.targetKg else d.weightKg - 5
                        GoalType.GAIN -> if (d.targetKg > d.weightKg) d.targetKg else d.weightKg + 3
                        else -> d.weightKg
                    }
                    val profile = d.profile()
                    d.copy(goalType = g, targetKg = target, weeklyRate = TargetCalculator.recommendedRate(profile, g).takeIf { it > 0 } ?: d.weeklyRate)
                }
            }
            when (draft.goalType) {
                GoalType.MAINTAIN -> Note("I'll keep you at about ${TargetCalculator.tdee(draft.profile()).toInt()} kcal a day — your maintenance.")
                GoalType.RECOMP -> Note("Recomposition: a small 200 kcal deficit with high protein, so you lose fat while building muscle. Scale weight moves slowly; that's normal.")
                else -> {
                    val lose = draft.goalType == GoalType.LOSE
                    NumberField(
                        "Target weight", kgText(draft.targetKg, imperial), draft.targetKg.toFloat(),
                        if (lose) 35f..(draft.weightKg - 0.5).toFloat() else (draft.weightKg + 0.5).toFloat()..200f, 0.5f,
                    ) { v -> update { it.copy(targetKg = v.toDouble()) } }
                    RatePicker(draft, update)
                }
            }
        }
    }
}

@Composable
private fun RatePicker(draft: OnboardingDraft, update: DraftUpdate) {
    val profile = draft.profile()
    val goal = draft.goal()
    val options = TargetCalculator.rateOptions(profile, goal, LocalDate.now())
    val maxSafe = if (draft.goalType == GoalType.LOSE) TargetCalculator.maxLossRate(draft.weightKg) else TargetCalculator.MAX_GAIN_RATE
    val floor = TargetCalculator.kcalFloor(draft.sex)
    val fmt = DateTimeFormatter.ofPattern("d MMM yyyy")
    val imperial = draft.unit == UnitSystem.IMPERIAL
    SectionLabel("How fast? (per week)")
    options.forEach { o ->
        val unsafe = o.weeklyRateKg > maxSafe + 1e-9 || o.dailyKcal < floor
        RateCard(o, draft.weeklyRate == o.weeklyRateKg, unsafe, imperial, fmt) { update { it.copy(weeklyRate = o.weeklyRateKg) } }
    }
    val chosen = options.firstOrNull { it.weeklyRateKg == draft.weeklyRate }
    if (chosen != null) {
        val delta = abs(TargetCalculator.tdee(profile) - chosen.dailyKcal).toInt()
        val target = TargetCalculator.targets(profile, goal, draft.proteinFirst)
        val line = buildString {
            append("At ${kgText(draft.weightKg, imperial)}, ${rateText(chosen.weeklyRateKg, imperial)}/week means about ")
            append(if (draft.goalType == GoalType.LOSE) "−$delta" else "+$delta")
            append(" kcal a day")
            chosen.goalDate?.let { append(" and gets you to ${kgText(draft.targetKg, imperial)} by ${it.format(fmt)}") }
            append(".")
            if (target.clamped) append(" I'll ease it to ${target.kcal} kcal so you stay above the safe minimum.")
        }
        Note(line)
    }
}

@Composable
private fun RateCard(o: RateOption, selected: Boolean, unsafe: Boolean, imperial: Boolean, fmt: DateTimeFormatter, onClick: () -> Unit) {
    val color = when (o.difficulty) {
        Difficulty.EASY -> Color(0xFF7BD88F)
        Difficulty.MODERATE -> Gb.spec.accent
        Difficulty.HARD -> Gb.spec.warning
        Difficulty.VERY_HARD -> Gb.spec.danger
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Gb.spec.surface)
            .border(2.dp, if (selected) Gb.spec.accent else Gb.spec.surfaceHigh, RoundedCornerShape(16.dp))
            .clickable(role = Role.RadioButton, onClick = onClick).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(rateText(o.weeklyRateKg, imperial), style = Gb.type.number, color = Gb.spec.text, modifier = Modifier.weight(1f))
            if (o.recommended) Badge("Recommended", Gb.spec.accent)
            Badge(o.difficulty.label, color)
        }
        Text(
            "${o.dailyKcal} kcal/day" + (o.goalDate?.let { " · goal ${it.format(fmt)}" } ?: ""),
            style = Gb.type.label, color = Gb.spec.textMuted,
        )
        Text("Hunger ${o.hunger} · energy ${o.energy} · tracking ${o.trackingEffort}", style = Gb.type.label, color = Gb.spec.textMuted)
        if (unsafe) Text("Too fast for your weight — it will be capped to a safe level.", style = Gb.type.label, color = Gb.spec.warning)
    }
}

@Composable
private fun Badge(text: String, color: Color) {
    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(color.copy(alpha = 0.18f)).padding(horizontal = 8.dp, vertical = 3.dp)) {
        Text(text, style = Gb.type.overline, color = color)
    }
}

@Composable
internal fun Note(text: String) {
    GbCard { Text(text, style = Gb.type.body, color = Gb.spec.text) }
}
