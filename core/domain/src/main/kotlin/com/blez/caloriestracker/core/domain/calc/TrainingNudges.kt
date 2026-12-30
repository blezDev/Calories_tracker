package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.AppSettings
import com.blez.caloriestracker.core.model.LoggedSet
import com.blez.caloriestracker.core.model.OverloadTarget
import com.blez.caloriestracker.core.model.PersonalRecord
import com.blez.caloriestracker.core.model.WorkoutSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.IsoFields
import kotlin.math.abs
import kotlin.math.ceil

/** Suggests a deload week: ~60% of the sets at the same weight. Always a suggestion. */
object DeloadCalc {
    const val DAY_MS = 86_400_000L

    fun isActive(s: AppSettings, today: Long) = s.deloadUntilEpochDay?.let { today <= it } == true

    /** Reasons to deload now, or empty. */
    fun reasons(
        sessions: List<WorkoutSession>,
        recentSets: List<LoggedSet>,
        records: List<PersonalRecord>,
        s: AppSettings,
        today: LocalDate,
        zone: ZoneId,
        nowMs: Long,
    ): List<String> {
        val day = today.toEpochDay()
        if (isActive(s, day)) return emptyList()
        if (s.deloadDismissedEpochDay?.let { day - it < 7 } == true) return emptyList()
        // A deload in the last 4 weeks: don't nag again.
        if (s.deloadUntilEpochDay?.let { day - it < 28 } == true) return emptyList()
        val out = mutableListOf<String>()

        val lifting = sessions.filter { (it.volumeKg ?: 0.0) > 0 && it.endedAtMs != null }
        val weeks = lifting.map { Instant.ofEpochMilli(it.startedAtMs).atZone(zone).toLocalDate() }
            .groupingBy { it.get(IsoFields.WEEK_BASED_YEAR) * 100 + it.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) }
            .eachCount()
        var streak = 0
        var d = today
        // This week may still be in progress, so it doesn't break the streak.
        if ((weeks[key(d)] ?: 0) < 2) d = d.minusWeeks(1)
        while ((weeks[key(d)] ?: 0) >= 2) { streak++; d = d.minusWeeks(1) }
        if (streak >= 5) out += "$streak weeks of steady training without a break"

        val from = nowMs - 21 * DAY_MS
        val stalled = recentSets.filter { it.completed && !it.isWarmup && (it.completedAtMs ?: 0) >= from }
            .groupBy { it.exerciseId }
            .filter { (_, sets) -> sets.map { it.sessionId }.distinct().size >= 3 }
            .filter { (id, _) -> records.none { it.exerciseId == id && it.achievedAtMs >= from } }
            .map { (_, sets) -> sets.first().exerciseName }
        if (stalled.size >= 2) out += "no new records on ${stalled.take(2).joinToString(" or ")} in 3 weeks"

        if (ReadinessCalc.lowStreak(s.readiness, day)) out += "low readiness several days running"
        return out
    }

    /** During a deload: same weight, about 60% of the sets. */
    fun apply(t: OverloadTarget, s: AppSettings, today: Long): OverloadTarget {
        if (!isActive(s, today)) return t
        return t.copy(sets = ceil(t.sets * 0.6).toInt().coerceAtLeast(1), reason = "Deload week: fewer sets, same weight. " + t.reason)
    }

    private fun key(d: LocalDate) = d.get(IsoFields.WEEK_BASED_YEAR) * 100 + d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
}

/** Learns when you usually train (no location) to ask "Starting push day?". */
object GymTime {
    /** Usual start, minutes after midnight, from recent lifting sessions; null if no clear habit yet. */
    fun usualMinute(sessions: List<WorkoutSession>, zone: ZoneId, nowMs: Long): Int? {
        val recent = sessions.filter { (it.volumeKg ?: 0.0) > 0 && it.startedAtMs >= nowMs - 60 * DeloadCalc.DAY_MS }.take(12)
        if (recent.size < 3) return null
        val mins = recent.map { Instant.ofEpochMilli(it.startedAtMs).atZone(zone).let { z -> z.hour * 60 + z.minute } }.sorted()
        val median = mins[mins.size / 2]
        // Only a habit if most sessions start within an hour of the median.
        val close = mins.count { abs(it - median) <= 60 }
        return if (close * 3 >= mins.size * 2) median else null
    }

    fun shouldAsk(sessions: List<WorkoutSession>, s: AppSettings, zone: ZoneId, nowMs: Long, hasActive: Boolean): Boolean {
        if (hasActive) return false
        val now = Instant.ofEpochMilli(nowMs).atZone(zone)
        val today = now.toLocalDate()
        if (s.gymPromptDismissedEpochDay == today.toEpochDay()) return false
        if (s.restDayEpochDay == today.toEpochDay()) return false
        if (sessions.any { Instant.ofEpochMilli(it.startedAtMs).atZone(zone).toLocalDate() == today && (it.volumeKg ?: 0.0) > 0 }) return false
        val usual = usualMinute(sessions, zone, nowMs) ?: return false
        val m = now.hour * 60 + now.minute
        return m in (usual - 45)..(usual + 45)
    }

    fun label(minute: Int) = "%d:%02d".format(minute / 60, minute % 60)
}
