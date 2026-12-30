package com.blez.caloriestracker.feature.onboarding.impl.steps

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import com.blez.caloriestracker.core.ui.ChoiceChip
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.model.ActivityLevel
import com.blez.caloriestracker.core.model.Sex
import com.blez.caloriestracker.core.model.UnitSystem
import com.blez.caloriestracker.core.ui.BuddyMascot
import com.blez.caloriestracker.core.ui.BuddyMood
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.feature.onboarding.impl.DraftUpdate
import com.blez.caloriestracker.feature.onboarding.impl.OnboardingDraft
import com.blez.caloriestracker.feature.onboarding.impl.OnboardingStep
import javax.inject.Inject

internal class WelcomeStep @Inject constructor() : OnboardingStep {
    override val id = "welcome"
    override val order = 10
    override val title = "Hey, I'm Buddy!"
    override val why = "A few quick questions and I'll set your calorie, protein and water targets. Takes about two minutes."
    override val buddyLine = "Let's build something strong together."

    @Composable
    override fun Content(draft: OnboardingDraft, update: DraftUpdate) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
            BuddyMascot(BuddyMood.CHEER, size = 140.dp)
            GbCard {
                Text("Theme", style = Gb.type.bodyStrong, color = Gb.spec.text)
                Tile("Buddy", "Charcoal and lime. More themes unlock later.", selected = true, onClick = {})
            }
            Text("Gym Buddy gives general guidance, not medical advice.", style = Gb.type.label, color = Gb.spec.textMuted)
        }
    }
}

internal class AboutYouStep @Inject constructor() : OnboardingStep {
    override val id = "about"
    override val order = 20
    override val title = "About you"
    override val why = "Age, sex, height and weight set how many calories your body burns at rest."
    override val buddyLine = "Numbers stay on your phone."
    override fun isValid(draft: OnboardingDraft) = draft.ageYears in 14..90 && draft.weightKg in 30.0..250.0

    @Composable
    override fun Content(draft: OnboardingDraft, update: DraftUpdate) {
        val imperial = draft.unit == UnitSystem.IMPERIAL
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GbCard {
                Text("Name (optional)", style = Gb.type.label, color = Gb.spec.textMuted)
                Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).background(Gb.spec.surfaceHigh).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                    if (draft.name.isEmpty()) Text("What should I call you?", style = Gb.type.body, color = Gb.spec.textMuted)
                    BasicTextField(
                        value = draft.name,
                        onValueChange = { v -> update { it.copy(name = v.take(24)) } },
                        singleLine = true,
                        textStyle = Gb.type.body.copy(color = Gb.spec.text),
                        cursorBrush = SolidColor(Gb.spec.accent),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Name" },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { Tile("Male", null, draft.sex == Sex.MALE) { update { it.copy(sex = Sex.MALE) } } }
                Box(Modifier.weight(1f)) { Tile("Female", null, draft.sex == Sex.FEMALE) { update { it.copy(sex = Sex.FEMALE) } } }
            }
            Chips(UnitSystem.entries, { it == draft.unit }, { if (it == UnitSystem.METRIC) "kg / cm" else "lb / ft" }) { u -> update { it.copy(unit = u, heightInFeet = u == UnitSystem.IMPERIAL) } }
            NumberField("Age", "${draft.ageYears} years", draft.ageYears.toFloat(), 14f..90f, 1f) { v -> update { it.copy(ageYears = v.toInt()) } }
            val feet = draft.heightInFeet
            NumberField(
                "Height", cmText(draft.heightCm, feet), draft.heightCm.toFloat(), 130f..220f,
                // Feet mode moves an inch at a time.
                step = if (feet) 2.54f else 1f,
                unitToggle = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ChoiceChip("cm", !feet, { update { it.copy(heightInFeet = false) } })
                        ChoiceChip("ft · in", feet, { update { it.copy(heightInFeet = true) } })
                    }
                },
            ) { v -> update { it.copy(heightCm = v.toDouble()) } }
            NumberField("Weight", kgText(draft.weightKg, imperial), draft.weightKg.toFloat(), 35f..200f, 0.5f) { v ->
                update { d ->
                    val keepGap = d.targetKg - d.weightKg
                    d.copy(weightKg = v.toDouble(), targetKg = (v + keepGap).coerceIn(35.0, 200.0))
                }
            }
        }
    }
}

internal class ActivityStep @Inject constructor() : OnboardingStep {
    override val id = "activity"
    override val order = 25
    override val title = "How active is your day?"
    override val why = "Your daily movement multiplies your resting burn. Pick your usual week, not your best one."
    override val buddyLine = "Be honest — I won't judge."

    @Composable
    override fun Content(draft: OnboardingDraft, update: DraftUpdate) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ActivityLevel.entries.forEach { a ->
                Tile(a.label, a.description, draft.activity == a) { update { it.copy(activity = a) } }
            }
        }
    }
}
