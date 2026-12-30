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
)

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
