package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.Alarm
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

object AlarmTimes {
    /** The next time [a] should go off after [now] (strictly later). */
    fun next(a: Alarm, now: LocalDateTime): LocalDateTime {
        val at = LocalTime.of(a.hour, a.minute)
        var day = now.toLocalDate()
        repeat(8) {
            val candidate = day.atTime(at)
            if (candidate.isAfter(now) && (a.days.isEmpty() || day.dayOfWeek.value in a.days)) return candidate
            day = day.plusDays(1)
        }
        return now.toLocalDate().plusDays(1).atTime(at)
    }

    /** "in 7 h 20 min". */
    fun untilText(now: LocalDateTime, at: LocalDateTime): String {
        val m = Duration.between(now, at).toMinutes().coerceAtLeast(0)
        val d = m / 1440; val h = (m % 1440) / 60; val min = m % 60
        return buildString {
            append("in ")
            if (d > 0) append("$d d ")
            if (h > 0) append("$h h ")
            if (d == 0L) append("$min min")
        }.trim()
    }

    fun daysText(days: Set<Int>): String = when {
        days.isEmpty() -> "Once"
        days.size == 7 -> "Every day"
        days == setOf(1, 2, 3, 4, 5) -> "Weekdays"
        days == setOf(6, 7) -> "Weekends"
        else -> days.sorted().joinToString(" ") { listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")[it - 1] }
    }

    fun clock(hour: Int, minute: Int, use24: Boolean): String =
        if (use24) "%02d:%02d".format(hour, minute)
        else "%d:%02d %s".format(if (hour % 12 == 0) 12 else hour % 12, minute, if (hour < 12) "AM" else "PM")
}
