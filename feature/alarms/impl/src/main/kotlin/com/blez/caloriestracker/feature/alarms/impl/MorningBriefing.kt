package com.blez.caloriestracker.feature.alarms.impl

import com.blez.caloriestracker.core.domain.calc.AlarmTimes
import com.blez.caloriestracker.core.domain.repository.MorningBriefingSource
import com.blez.caloriestracker.core.domain.repository.PantryRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.usecase.ObserveDailyTargets
import com.blez.caloriestracker.core.domain.usecase.SuggestWorkout
import com.blez.caloriestracker.core.model.AlarmType
import com.blez.caloriestracker.core.model.SleepEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Builds the ~10-second wake-up briefing, logs the night's sleep, and feeds the Home card. */
@Singleton
class MorningBriefing @Inject constructor(
    private val store: AlarmStore,
    private val users: UserRepository,
    private val targets: ObserveDailyTargets,
    private val workout: SuggestWorkout,
    private val pantry: PantryRepository,
) : MorningBriefingSource {

    override val today: Flow<String?> = store.data.map { d -> d.briefingText.takeIf { d.briefingDate == LocalDate.now().toString() } }

    override val nextAlarm: Flow<String?> = combine(store.data, users.settings, tick()) { d, s, _ ->
        val now = LocalDateTime.now()
        d.alarms.filter { it.enabled && it.type == AlarmType.WAKE }
            .map { it to AlarmTimes.next(it, now) }.minByOrNull { it.second }
            ?.let { (a, at) -> "${AlarmTimes.clock(at.hour, at.minute, s.use24Hour)} · ${AlarmTimes.untilText(now, at)}" + if (a.label.isNotBlank()) " · ${a.label}" else "" }
    }

    override val lastNightHours: Flow<Double?> = store.data.map { d ->
        d.sleep.lastOrNull { it.date == LocalDate.now().toString() && !it.estimated }?.hours?.takeIf { it in 1.0..16.0 }
    }

    private fun tick() = flow { while (true) { emit(Unit); delay(60_000) } }

    /** Called when a wake-up alarm is dismissed. */
    suspend fun onWake(): String {
        val nowMs = System.currentTimeMillis()
        val d = store.current()
        val s = users.settings.first()
        val today = LocalDate.now()
        val bed = d.bedMs?.takeIf { nowMs - it in 2 * 3_600_000L..16 * 3_600_000L }
        val usualBed = today.minusDays(1).atStartOfDay().plusMinutes(s.sleepMinute.toLong()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            .let { if (nowMs - it > 16 * 3_600_000L) it + 86_400_000L else it }
        val entry = SleepEntry(today.toString(), bed ?: usualBed, nowMs, estimated = bed == null)

        val text = build(entry)
        store.update { cur ->
            cur.copy(
                sleep = (cur.sleep.filter { it.date != entry.date } + entry).takeLast(60),
                bedMs = null, briefingDate = today.toString(), briefingText = text,
            )
        }
        return text
    }

    private suspend fun build(sleep: SleepEntry): String {
        val name = users.profile.first()?.name?.split(' ', '.')?.firstOrNull { it.length > 1 }
        val t = targets().first()
        val idea = withTimeoutOrNull(3_000) { workout().first() }
        val soon = pantry.items.first().filter { it.expiresEpochDay != null && it.expiresEpochDay!! - LocalDate.now().toEpochDay() in 0..1 }
        val hours = sleep.hours
        return buildList {
            add("Good morning${name?.let { ", $it" } ?: ""}.")
            if (!sleep.estimated && hours in 2.0..14.0) {
                add("You slept ${"%.1f".format(hours)} hours" + if (hours < 6.5) ". Go a bit lighter today." else ".")
            }
            add("Today's target is ${t.kcal} calories and ${t.proteinG} grams of protein.")
            idea?.let { i -> add("Suggested workout: ${i.title.lowercase()}, starting with ${i.exercises.firstOrNull()?.exercise?.name ?: "a warm-up"}.") }
            if (soon.isNotEmpty()) add("Use up your ${soon.take(2).joinToString(" and ") { it.name.lowercase() }} soon.")
            add("Start with a glass of water.")
        }.joinToString(" ")
    }
}
