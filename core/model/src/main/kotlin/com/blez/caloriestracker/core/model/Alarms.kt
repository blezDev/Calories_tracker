package com.blez.caloriestracker.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class AlarmType(val label: String, val rings: Boolean) {
    WAKE("Wake-up", true),
    WORKOUT("Workout reminder", false),
    MEAL("Meal reminder", false),
}

/** What it takes to stop a wake-up alarm. */
@Serializable
enum class DismissChallenge(val label: String) { NONE("Just a button"), SQUATS("10 squats"), MATH("3 quick sums") }

@Serializable
data class Alarm(
    val id: Long,
    val type: AlarmType = AlarmType.WAKE,
    val hour: Int = 6,
    val minute: Int = 30,
    /** 1 = Monday … 7 = Sunday; empty = once. */
    val days: Set<Int> = emptySet(),
    val enabled: Boolean = true,
    val label: String = "",
    val snoozeMinutes: Int = 5,
    val vibrate: Boolean = true,
    /** Volume climbs over 30 seconds. */
    val gentle: Boolean = true,
    /** Ringtone URI; null = the phone's default alarm sound. */
    val sound: String? = null,
    val challenge: DismissChallenge = DismissChallenge.NONE,
    /** Spoken morning briefing after dismissing (wake-up only). */
    val briefing: Boolean = true,
)

@Serializable
data class SleepEntry(
    /** The morning's date, "2026-12-31". */
    val date: String,
    val bedMs: Long,
    val wakeMs: Long,
    /** True when bedtime came from your usual time, not a "Going to bed" tap. */
    val estimated: Boolean = false,
) {
    val hours: Double get() = (wakeMs - bedMs) / 3_600_000.0
}

@Serializable
data class AlarmData(
    val alarms: List<Alarm> = emptyList(),
    val sleep: List<SleepEntry> = emptyList(),
    /** Set by "Going to bed", cleared when the next wake-up is dismissed. */
    val bedMs: Long? = null,
    val bag: List<String> = listOf("Shoes", "Towel", "Water bottle", "Earphones", "Lock"),
    /** Day → bag items packed that day. */
    val bagPacked: Map<String, List<String>> = emptyMap(),
    /** Today's briefing text, shown on Home. */
    val briefingDate: String? = null,
    val briefingText: String? = null,
    /** Shown once so the Alarms screen can offer an alarm at your usual wake time. */
    val offeredDefault: Boolean = false,
)
