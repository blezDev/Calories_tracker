package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.WaterReminderSettings
import java.time.LocalDateTime
import java.time.LocalTime

/** Decides whether a water reminder should fire and when the next one is due. */
object WaterReminderPolicy {
    const val RECENT_LOG_MINUTES = 30L

    sealed interface Decision {
        data object Skip : Decision
        data class Remind(val glassesBehind: Int) : Decision
    }

    fun decide(
        now: LocalDateTime,
        settings: WaterReminderSettings,
        consumedMl: Int,
        targetMl: Int,
        lastLogAt: LocalDateTime?,
    ): Decision {
        if (!settings.enabled) return Decision.Skip
        val minute = now.toLocalTime().toSecondOfDay() / 60
        if (minute < settings.startMinute || minute > settings.endMinute) return Decision.Skip
        if (lastLogAt != null && lastLogAt.isAfter(now.minusMinutes(RECENT_LOG_MINUTES))) return Decision.Skip

        val activeMinutes = (settings.endMinute - settings.startMinute).coerceAtLeast(1)
        val elapsed = (minute - settings.startMinute).coerceIn(0, activeMinutes)
        val expected = targetMl * elapsed / activeMinutes
        if (consumedMl >= expected && consumedMl > 0) return Decision.Skip
        val behind = ((expected - consumedMl) / settings.glassMl.coerceAtLeast(1)).coerceAtLeast(1)
        return Decision.Remind(behind)
    }

    /** Next trigger time strictly after [now], inside the active window. */
    fun nextTrigger(now: LocalDateTime, settings: WaterReminderSettings, behind: Boolean = false): LocalDateTime {
        val interval = if (behind) (settings.intervalMinutes / 2).coerceAtLeast(20) else settings.intervalMinutes
        val candidate = now.plusMinutes(interval.toLong()).withSecond(0).withNano(0)
        val start = LocalTime.ofSecondOfDay(settings.startMinute * 60L)
        val end = LocalTime.ofSecondOfDay(settings.endMinute.coerceAtMost(24 * 60 - 1) * 60L)
        return when {
            candidate.toLocalTime().isBefore(start) -> candidate.toLocalDate().atTime(start)
            candidate.toLocalTime().isAfter(end) || candidate.toLocalDate().isAfter(now.toLocalDate()) ->
                now.toLocalDate().plusDays(1).atTime(start)
            else -> candidate
        }
    }
}
