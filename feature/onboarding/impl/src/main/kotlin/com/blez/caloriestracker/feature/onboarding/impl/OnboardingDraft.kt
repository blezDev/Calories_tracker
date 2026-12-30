package com.blez.caloriestracker.feature.onboarding.impl

import androidx.compose.runtime.Composable
import com.blez.caloriestracker.core.model.ActivityLevel
import com.blez.caloriestracker.core.model.DietPreference
import com.blez.caloriestracker.core.model.Goal
import com.blez.caloriestracker.core.model.GoalType
import com.blez.caloriestracker.core.model.Sex
import com.blez.caloriestracker.core.model.TrainingExperience
import com.blez.caloriestracker.core.model.UnitSystem
import com.blez.caloriestracker.core.model.UserProfile

/** Everything onboarding collects. Kept metric internally; the UI converts for display. */
data class OnboardingDraft(
    val name: String = "",
    val ageYears: Int = 25,
    val sex: Sex = Sex.MALE,
    val heightCm: Double = 170.0,
    val weightKg: Double = 75.0,
    val unit: UnitSystem = UnitSystem.METRIC,
    /** Height shown in feet and inches; separate from [unit] because many people use kg with ft. */
    val heightInFeet: Boolean = false,
    val goalType: GoalType = GoalType.LOSE,
    val targetKg: Double = 70.0,
    val weeklyRate: Double = 0.5,
    val activity: ActivityLevel = ActivityLevel.LIGHT,
    val experience: TrainingExperience = TrainingExperience.BEGINNER,
    val trainingDays: Int = 3,
    val diet: DietPreference = DietPreference.VEG,
    val hasAirFryer: Boolean = true,
    val proteinFirst: Boolean = false,
    val injuries: Set<String> = emptySet(),
    val wakeMinute: Int = 6 * 60 + 30,
    val sleepMinute: Int = 22 * 60 + 30,
    val waterReminder: Boolean = true,
    val use24Hour: Boolean = false,
) {
    fun profile() = UserProfile(
        name = name.trim().ifBlank { null },
        ageYears = ageYears, sex = sex, heightCm = heightCm, weightKg = weightKg, activity = activity,
        diet = diet, experience = experience, trainingDaysPerWeek = trainingDays, hasAirFryer = hasAirFryer,
        injuries = injuries.toList(),
    )

    fun goal() = Goal(
        type = goalType,
        targetWeightKg = if (goalType == GoalType.MAINTAIN || goalType == GoalType.RECOMP) weightKg else targetKg,
        weeklyRateKg = if (goalType == GoalType.LOSE || goalType == GoalType.GAIN) weeklyRate else 0.0,
    )
}

typealias DraftUpdate = ((OnboardingDraft) -> OnboardingDraft) -> Unit

/** One onboarding page. Each step is its own class added to a Hilt set, so steps can be added or reordered freely. */
interface OnboardingStep {
    val id: String
    val order: Int
    val title: String
    /** "Why we ask" line shown under the title. */
    val why: String
    val skippable: Boolean get() = false
    val buddyLine: String
    fun isValid(draft: OnboardingDraft): Boolean = true

    @Composable
    fun Content(draft: OnboardingDraft, update: DraftUpdate)
}
