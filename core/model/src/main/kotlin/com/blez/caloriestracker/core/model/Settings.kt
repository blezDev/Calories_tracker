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
)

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
