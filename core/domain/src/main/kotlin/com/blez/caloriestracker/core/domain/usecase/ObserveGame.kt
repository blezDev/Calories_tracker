package com.blez.caloriestracker.core.domain.usecase

import com.blez.caloriestracker.core.domain.calc.DayFacts
import com.blez.caloriestracker.core.domain.calc.GameExtras
import com.blez.caloriestracker.core.domain.calc.GameState
import com.blez.caloriestracker.core.domain.calc.Gamification
import com.blez.caloriestracker.core.domain.repository.MealRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WaterRepository
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@javax.inject.Singleton
/** Level, streak, quests, badges, cards and the heat-strip, live from everything you've logged. */
class ObserveGame @Inject constructor(
    private val users: UserRepository,
    private val meals: MealRepository,
    private val water: WaterRepository,
    private val workouts: WorkoutRepository,
    private val targets: ObserveDailyTargets,
    private val fasting: com.blez.caloriestracker.core.domain.repository.FastingRepository,
) {
    private data class Inputs(
        val days: Map<LocalDate, DayFacts>,
        val sets: List<com.blez.caloriestracker.core.model.LoggedSet>,
        val records: List<com.blez.caloriestracker.core.model.PersonalRecord>,
        val sessions: List<com.blez.caloriestracker.core.model.WorkoutSession>,
    )

    /** One shared computation for every screen (Home, Progress, overlay, widgets). */
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Default)
    private val shared: Flow<GameState> by lazy {
        build().shareIn(scope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(10_000), replay = 1)
    }

    operator fun invoke(): Flow<GameState> = shared

    private fun build(): Flow<GameState> {
        val today = LocalDate.now()
        val from = LocalDate.of(2020, 1, 1)
        val logs = combine(
            meals.dayLogs(from, today.plusDays(1)),
            water.dayTotals(from, today.plusDays(1)),
            workouts.history,
            workouts.completedSetsBetween(0, Long.MAX_VALUE),
            workouts.records,
        ) { m, w, sessions, sets, records -> listOf(m, w, sessions, sets, records) }
            .combine(fasting.sessions) { l, fasts ->
                @Suppress("UNCHECKED_CAST")
                val sessions = l[2] as List<com.blez.caloriestracker.core.model.WorkoutSession>
                @Suppress("UNCHECKED_CAST")
                val sets = l[3] as List<com.blez.caloriestracker.core.model.LoggedSet>
                @Suppress("UNCHECKED_CAST")
                val records = l[4] as List<com.blez.caloriestracker.core.model.PersonalRecord>
                @Suppress("UNCHECKED_CAST")
                val days = Gamification.buildDays(
                    from, today, l[0] as List<com.blez.caloriestracker.core.model.DayLog>, l[1] as Map<LocalDate, Int>,
                    sessions, sets, records, fasts = fasts,
                )
                Inputs(days, sets, records, sessions)
            }
        val extras = users.settings.map { s ->
            GameExtras(
                // Keys are "2026-12-31" or "2026-12-31:share"; several bonuses on one day add up.
                bonusXp = s.bonusXp.entries.mapNotNull { (k, v) -> runCatching { LocalDate.parse(k.substringBefore(':')) to v }.getOrNull() }
                    .groupBy({ it.first }, { it.second }).mapValues { it.value.sum() },
                prestigeOffsets = s.prestigeOffsets,
                questPicks = s.questPicks.mapNotNull { (k, v) -> runCatching { LocalDate.parse(k) to v }.getOrNull() }.toMap(),
                festivalDays = s.festivals.map { LocalDate.ofEpochDay(it.epochDay) }.toSet(),
                habitStack = s.habitStack,
                restMissions = s.restMissions.mapNotNull { (k, v) -> runCatching { LocalDate.parse(k) to v.toSet() }.getOrNull() }.toMap(),
            )
        }.distinctUntilChanged()
        return combine(logs, extras, targets()) { i, e, t ->
            val today = LocalDate.now()
            // First computation of the day: lock in today's adaptive quests (stored, so XP never shifts later).
            if (today !in e.questPicks) {
                Gamification.adaptivePicks(i.days, t, today)?.let { ids ->
                    scope.launch {
                        users.updateSettings { s ->
                            if (s.questPicks.containsKey(today.toString())) s
                            else s.copy(questPicks = (s.questPicks + (today.toString() to ids)).filterKeys { k -> runCatching { LocalDate.parse(k).isAfter(today.minusDays(400)) }.getOrDefault(false) })
                        }
                    }
                }
            }
            Gamification.compute(i.days, i.sets, i.records, i.sessions, t, e, today)
        }.flowOn(Dispatchers.Default)
    }
}

/** Weight trend + measured maintenance kcal from the last 3 weeks of logs. */
class ObserveAdaptiveTdee @Inject constructor(
    private val users: UserRepository,
    private val meals: MealRepository,
    private val weights: com.blez.caloriestracker.core.domain.repository.WeightRepository,
) {
    operator fun invoke(): Flow<com.blez.caloriestracker.core.domain.calc.TdeeEstimate?> {
        val today = LocalDate.now()
        return combine(
            weights.weighIns,
            meals.dayLogs(today.minusDays(com.blez.caloriestracker.core.domain.calc.AdaptiveTdee.WINDOW_DAYS.toLong() + 1), today),
            users.profile,
            users.goal,
        ) { w, m, p, g ->
            p ?: return@combine null
            com.blez.caloriestracker.core.domain.calc.AdaptiveTdee.estimate(
                w, m, com.blez.caloriestracker.core.domain.calc.TargetCalculator.tdee(p).toInt(),
                goalKg = g?.takeIf { it.type != com.blez.caloriestracker.core.model.GoalType.MAINTAIN }?.targetWeightKg,
                today = today,
            )
        }.flowOn(Dispatchers.Default)
    }
}
