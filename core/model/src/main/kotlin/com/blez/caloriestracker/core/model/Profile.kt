package com.blez.caloriestracker.core.model

import kotlinx.serialization.Serializable

enum class Sex { MALE, FEMALE }

enum class ActivityLevel(val factor: Double, val label: String, val description: String) {
    SEDENTARY(1.2, "Mostly sitting", "Desk job, little walking"),
    LIGHT(1.375, "Lightly active", "On your feet sometimes, light exercise 1–3 days"),
    MODERATE(1.55, "Moderately active", "Exercise 3–5 days a week"),
    ACTIVE(1.725, "Very active", "Hard training 6–7 days a week"),
    VERY_ACTIVE(1.9, "Athlete", "Physical job plus daily training"),
}

enum class GoalType(val label: String) {
    LOSE("Lose weight"),
    MAINTAIN("Maintain"),
    GAIN("Gain weight"),
    RECOMP("Recomposition"),
}

enum class DietPreference(val label: String) {
    VEG("Vegetarian"),
    EGGETARIAN("Eggetarian"),
    NON_VEG("Non-vegetarian"),
    VEGAN("Vegan"),
    JAIN("Jain"),
}

enum class UnitSystem { METRIC, IMPERIAL }

enum class TrainingExperience(val label: String) {
    BEGINNER("Beginner"),
    INTERMEDIATE("Intermediate"),
    ADVANCED("Advanced"),
}

@Serializable
data class UserProfile(
    val name: String? = null,
    val ageYears: Int,
    val sex: Sex,
    val heightCm: Double,
    val weightKg: Double,
    val activity: ActivityLevel,
    val diet: DietPreference = DietPreference.VEG,
    val experience: TrainingExperience = TrainingExperience.BEGINNER,
    val trainingDaysPerWeek: Int = 3,
    val hasAirFryer: Boolean = true,
    /** Areas to go easy on (e.g. "knee", "lower back"); used by training in M2. */
    val injuries: List<String> = emptyList(),
)

/** [weeklyRateKg] is always positive; [type] decides whether it is a loss or a gain. */
@Serializable
data class Goal(
    val type: GoalType,
    val targetWeightKg: Double,
    val weeklyRateKg: Double,
)
