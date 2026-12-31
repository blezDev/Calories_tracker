package com.blez.caloriestracker.core.model

import kotlinx.serialization.Serializable

enum class HapticIntensity { OFF, SUBTLE, NORMAL, STRONG }

@Serializable
data class WaterReminderSettings(
    val enabled: Boolean = true,
    val intervalMinutes: Int = 60,
    /** Minutes after midnight. */
    val startMinute: Int = 7 * 60,
    val endMinute: Int = 22 * 60,
    val glassMl: Int = 250,
)

@Serializable
data class AppSettings(
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val proteinFirst: Boolean = false,
    val hapticIntensity: HapticIntensity = HapticIntensity.NORMAL,
    val autoCheckUpdates: Boolean = true,
    val waterReminder: WaterReminderSettings = WaterReminderSettings(),
    /** Minutes after midnight. */
    val wakeMinute: Int = 6 * 60 + 30,
    val sleepMinute: Int = 22 * 60 + 30,
    /** Where the user trains; filters the library and picks programs. */
    val equipmentProfile: EquipmentProfile = EquipmentProfile.COMMERCIAL_GYM,
    /** Followed program and which of its days comes next. */
    val program: ProgramState? = null,
    /** Default rest between sets, seconds. */
    val restSeconds: Int = 90,
    /** Pre-workout readiness check-ins, newest last (kept ~6 weeks). */
    val readiness: List<Readiness> = emptyList(),
    /** Accepted deload week runs through this day. */
    val deloadUntilEpochDay: Long? = null,
    /** Last time a deload was suggested and dismissed ("Not now"). */
    val deloadDismissedEpochDay: Long? = null,
    /** "Starting push day?" dismissed on this day. */
    val gymPromptDismissedEpochDay: Long? = null,
    /** Manual rest day toggled on for this day (Home recovery layout). */
    val restDayEpochDay: Long? = null,
    /** Favourite recipe ids. */
    val favouriteRecipes: Set<String> = emptySet(),
    /** On-device AI ("Smart suggestions"). Off until the user picks a model. */
    val smartEnabled: Boolean = false,
    /** "nano" for Gemini Nano, a catalogue id, or "import:<file>" for an imported model. */
    val smartModelId: String? = null,
    val smartWifiOnly: Boolean = true,
    val llmBench: Map<String, LlmBench> = emptyMap(),
    /** Clock style for times shown in the app; false = 12-hour (6:30 AM). */
    val use24Hour: Boolean = false,
    /** Mic buttons and voice logging. */
    val voiceEnabled: Boolean = true,
    /** Spoken cues during workouts. */
    val coachVoice: CoachVoice = CoachVoice.OFF,
    /** Text-to-speech rate, 0.7–1.4. */
    val speechRate: Float = 1.0f,
    /** Voice pitch, 0.7–1.3. */
    val speechPitch: Float = 1.0f,
    /** Speech engine package (null = the phone's default). */
    val ttsEngine: String? = null,
    /** Chosen voice name from that engine (null = best Indian English one). */
    val ttsVoice: String? = null,
    /** XP subtracted by each prestige (one entry per star). */
    val prestigeOffsets: List<Int> = emptyList(),
    /** Bonus XP by ISO date (e.g. sharing, once a day). */
    val bonusXp: Map<String, Int> = emptyMap(),
    /** Level and badges already celebrated; null until first seeded (no party on first launch). */
    val seenLevel: Int? = null,
    val seenBadges: Set<String> = emptySet(),
    /** Sunday-evening report notification. */
    val weeklyReport: Boolean = true,
    /** Active theme id (built-in or "user:<id>"). */
    val themeId: String = "buddy",
    /** Maintenance kcal measured from your logs (adaptive TDEE); null = formula. */
    val tdeeOverride: Int? = null,
    /** Adaptive TDEE suggestion dismissed on this day. */
    val tdeeDismissedEpochDay: Long? = null,
    /** Plateau explainer card dismissed on this day (shown again a week later at most once a week). */
    val plateauDismissedEpochDay: Long? = null,
    /** Evening-before reminder with tomorrow's overload targets. */
    val overloadReminder: Boolean = true,
    val overloadReminderHour: Int = 20,
    /** Notify when the fast's eating window opens; meal reminders stay quiet during a fast. */
    val fastWindowAlerts: Boolean = true,
    /** Your own habit stack (3 quest ids); null uses the template of the day. */
    val habitStack: List<String>? = null,
    /** Rest-day missions ticked, by date ("2026-12-31" → ids). */
    val restMissions: Map<String, List<String>> = emptyMap(),
    /** Quest ids chosen for a day (adaptive quests), by ISO date; kept ~2 weeks. */
    val questPicks: Map<String, List<String>> = emptyMap(),
    /** More carbs on training days, fewer on rest days; the weekly average stays the same. */
    val calorieCycling: Boolean = false,
    /** Planned training weekdays (1 = Monday … 7 = Sunday); null = from the profile's days per week. */
    val trainingWeekdays: Set<Int>? = null,
    /** Planned festival / cheat days. */
    val festivals: List<FestivalDay> = emptyList(),
    /** Your supplements; null until set up. */
    val supplements: List<Supplement>? = null,
    val fastPlan: FastPlan = FastPlan.P16_8,
    /** Fast length for the custom plan, hours. */
    val customFastHours: Int = 14,
    /** Health Connect sync switched on by the user. */
    val healthConnect: Boolean = false,
)

/** Gym voice coach: [MINIMAL] = rest countdown and next up; [FULL] adds set intros, PRs and the recap. */
enum class CoachVoice(val label: String) { OFF("Off"), MINIMAL("Minimal"), FULL("Full") }

/** Sleep, soreness and energy, each 1 (bad) to 5 (great). [adjust]: the user took the suggested lighter targets. */
@Serializable
data class Readiness(val epochDay: Long, val sleep: Int, val soreness: Int, val energy: Int, val adjust: Boolean = true)

enum class ReadinessLevel(val label: String) { GREEN("Good to go"), AMBER("Take it a bit easier"), RED("Recovery day?") }

@Serializable
data class ProgramState(val programId: String, val nextDay: Int = 0)

data class ReleaseInfo(
    val tag: String,
    val name: String,
    val notes: String,
    val apkUrl: String?,
    val sha256Url: String?,
    val htmlUrl: String,
)
