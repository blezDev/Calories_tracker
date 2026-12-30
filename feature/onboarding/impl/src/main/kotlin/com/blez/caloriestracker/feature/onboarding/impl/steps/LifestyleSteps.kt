package com.blez.caloriestracker.feature.onboarding.impl.steps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.model.DietPreference
import com.blez.caloriestracker.core.model.TrainingExperience
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Stepper
import com.blez.caloriestracker.feature.onboarding.impl.DraftUpdate
import com.blez.caloriestracker.feature.onboarding.impl.OnboardingDraft
import com.blez.caloriestracker.feature.onboarding.impl.OnboardingStep
import javax.inject.Inject

internal class TrainingStep @Inject constructor() : OnboardingStep {
    override val id = "training"
    override val order = 50
    override val title = "Training"
    override val why = "Your experience and schedule pick a starter program when workouts arrive."
    override val buddyLine = "Three good days beat six half-hearted ones."
    override val skippable = true

    @Composable
    override fun Content(draft: OnboardingDraft, update: DraftUpdate) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionLabel("Experience")
            TrainingExperience.entries.forEach { e ->
                val sub = when (e) {
                    TrainingExperience.BEGINNER -> "New to lifting or back after a long break"
                    TrainingExperience.INTERMEDIATE -> "Training regularly for 6+ months"
                    TrainingExperience.ADVANCED -> "Years of structured training"
                }
                Tile(e.label, sub, draft.experience == e) { update { it.copy(experience = e) } }
            }
            GbCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Days per week", style = Gb.type.bodyStrong, color = Gb.spec.text, modifier = Modifier.weight(1f))
                    Stepper("${draft.trainingDays}", { update { it.copy(trainingDays = (it.trainingDays - 1).coerceAtLeast(1)) } },
                        { update { it.copy(trainingDays = (it.trainingDays + 1).coerceAtMost(7)) } })
                }
            }
        }
    }
}

internal class FoodPrefsStep @Inject constructor() : OnboardingStep {
    override val id = "food"
    override val order = 60
    override val title = "How you eat"
    override val why = "Food suggestions and recipes follow your diet. Protein-first puts protein at the centre of Home."
    override val buddyLine = "Dal, paneer, eggs — I speak thali."

    @Composable
    override fun Content(draft: OnboardingDraft, update: DraftUpdate) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionLabel("Diet")
            Chips(DietPreference.entries, { it == draft.diet }, { it.label }) { d -> update { it.copy(diet = d) } }
            GbCard {
                ToggleLine("I have an air fryer", "Recipes will be air-fryer versions.", draft.hasAirFryer) { v -> update { it.copy(hasAirFryer = v) } }
                ToggleLine("Protein-first mode", "Protein ring first; good for fat loss and muscle.", draft.proteinFirst) { v -> update { it.copy(proteinFirst = v) } }
            }
        }
    }
}

internal class HealthStep @Inject constructor() : OnboardingStep {
    override val id = "health"
    override val order = 70
    override val title = "Anything to go easy on?"
    override val why = "Workouts will avoid or swap exercises that load these areas."
    override val buddyLine = "Training around pain, never through it."
    override val skippable = true

    @Composable
    override fun Content(draft: OnboardingDraft, update: DraftUpdate) {
        val areas = listOf("Knee", "Lower back", "Shoulder", "Wrist", "Elbow", "Neck", "Ankle", "Hip")
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Chips(areas, { it in draft.injuries }, { it }) { a ->
                update { d -> d.copy(injuries = if (a in d.injuries) d.injuries - a else d.injuries + a) }
            }
            Note("Gym Buddy gives general fitness and nutrition guidance, not medical advice. If you have a condition such as diabetes, heart, kidney or thyroid issues, or you're pregnant, check your targets with a doctor.")
        }
    }
}

internal class SleepStep @Inject constructor() : OnboardingStep {
    override val id = "sleep"
    override val order = 80
    override val title = "Wake-up and bed time"
    override val why = "Water reminders only ring while you're awake. Wake-up alarms and sleep logs come later."
    override val buddyLine = "Muscles grow while you sleep."

    @Composable
    override fun Content(draft: OnboardingDraft, update: DraftUpdate) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val h24 = draft.use24Hour
            GbCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Clock", style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.blez.caloriestracker.core.ui.ChoiceChip("12 h", !h24, { update { it.copy(use24Hour = false) } })
                        com.blez.caloriestracker.core.ui.ChoiceChip("24 h", h24, { update { it.copy(use24Hour = true) } })
                    }
                }
                TimeLine("Wake up", draft.wakeMinute, h24) { d -> update { it.copy(wakeMinute = Math.floorMod(it.wakeMinute + d, 24 * 60)) } }
                TimeLine("Bed time", draft.sleepMinute, h24) { d -> update { it.copy(sleepMinute = Math.floorMod(it.sleepMinute + d, 24 * 60)) } }
            }
            GbCard {
                ToggleLine("Drink-water reminders", "Every hour between ${hm(draft.wakeMinute + 30, draft.use24Hour)} and ${hm(if (draft.sleepMinute > draft.wakeMinute) draft.sleepMinute - 60 else 23 * 60 + 30, draft.use24Hour)}. Skips when you're on track.", draft.waterReminder) { v ->
                    update { it.copy(waterReminder = v) }
                }
            }
        }
    }
}

@Composable
internal fun ToggleLine(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Gb.type.bodyStrong, color = Gb.spec.text)
            Text(subtitle, style = Gb.type.label, color = Gb.spec.textMuted)
        }
        Switch(
            checked, onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Gb.spec.accent, checkedThumbColor = Gb.spec.onAccent),
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}

@Composable
private fun TimeLine(label: String, minute: Int, use24Hour: Boolean, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Gb.type.bodyStrong, color = Gb.spec.text, modifier = Modifier.weight(1f))
        Stepper(hm(minute, use24Hour), { onChange(-15) }, { onChange(15) })
    }
}
