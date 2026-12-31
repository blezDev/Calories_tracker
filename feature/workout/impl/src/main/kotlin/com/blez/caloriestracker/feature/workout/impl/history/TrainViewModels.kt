package com.blez.caloriestracker.feature.workout.impl.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import com.blez.caloriestracker.core.domain.repository.ExerciseRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.calc.CardioCalories
import com.blez.caloriestracker.core.domain.calc.Programs
import com.blez.caloriestracker.core.model.CardioType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import com.blez.caloriestracker.core.model.PersonalRecord
import com.blez.caloriestracker.core.model.PrType
import com.blez.caloriestracker.core.model.WorkoutSession
import com.blez.caloriestracker.core.model.WorkoutWithSets
import com.blez.caloriestracker.feature.workout.impl.WorkoutSessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject

data class NextUp(val programName: String, val dayName: String, val exercises: List<String>)

data class TrainUiState(
    val nextUp: NextUp? = null,
    val active: WorkoutWithSets? = null,
    val recent: List<WorkoutSession> = emptyList(),
    val weekSessions: Int = 0,
    val weekVolume: Double = 0.0,
    val weekKcal: Int = 0,
    val prCount: Int = 0,
    val load: com.blez.caloriestracker.core.domain.calc.MuscleLoad? = null,
)

@HiltViewModel
class TrainViewModel @Inject constructor(
    private val workouts: WorkoutRepository,
    private val manager: WorkoutSessionManager,
    private val users: UserRepository,
    exercises: ExerciseRepository,
    private val time: TimeProvider,
    muscleLoad: com.blez.caloriestracker.core.domain.usecase.ObserveMuscleLoad,
    injuries: com.blez.caloriestracker.core.domain.repository.InjuryRepository,
    suggestWorkout: com.blez.caloriestracker.core.domain.usecase.SuggestWorkout,
    private val smartWorkout: com.blez.caloriestracker.core.domain.usecase.SmartWorkout,
    private val briefingSource: com.blez.caloriestracker.core.domain.repository.MorningBriefingSource,
    private val health: com.blez.caloriestracker.core.domain.repository.HealthSync,
) : ViewModel() {
    /** Rules first (instant), then the LLM's order and "why" when it's on. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val idea: StateFlow<com.blez.caloriestracker.core.domain.calc.WorkoutIdea?> = suggestWorkout()
        .distinctUntilChangedBy { i -> i?.exercises?.map { it.exercise.id } }
        .transformLatest { rules ->
            emit(rules)
            if (rules == null) return@transformLatest
            val readiness = users.settings.first().readiness.lastOrNull { it.epochDay == time.today().toEpochDay() }
                ?.let { "Today's check-in: sleep ${it.sleep}/5, soreness ${it.soreness}/5, energy ${it.energy}/5." }
            var smart = runCatching { smartWorkout(rules, readiness) }.getOrNull()
            if (smart == null && smartWorkout.awaitReady()) smart = runCatching { smartWorkout(rules, readiness) }.getOrNull()
            if (smart != null) emit(smart)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun startIdea(idea: com.blez.caloriestracker.core.domain.calc.WorkoutIdea, then: () -> Unit) = viewModelScope.launch {
        if (workouts.activeNow() == null) manager.start(idea.title)
        idea.exercises.forEach { manager.addExercise(it.exercise) }
        then()
    }

    val openInjuries: StateFlow<List<com.blez.caloriestracker.core.model.Injury>> = injuries.injuries
        .map { all -> all.filter { it.isOpen } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val names = flow { emit(exercises.all().associate { it.id to it.name }) }
    private val nextUp = combine(users.settings, names) { s, n ->
        val st = s.program ?: return@combine null
        val p = Programs.byId(st.programId) ?: return@combine null
        val d = p.days[st.nextDay % p.days.size]
        NextUp(p.name, d.name, d.exerciseIds.map { n[it] ?: it })
    }

    private val weekStart = time.today().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay(time.zone()).toInstant().toEpochMilli()

    val state: StateFlow<TrainUiState> = combine(workouts.active, workouts.history, workouts.records, nextUp, muscleLoad()) { a, h, r, n, load ->
        val week = h.filter { it.startedAtMs >= weekStart }
        TrainUiState(n, a, h.take(5), week.size, week.sumOf { it.volumeKg ?: 0.0 }, week.sumOf { it.kcal ?: 0 }, r.count { it.type == PrType.WEIGHT }, load)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TrainUiState())

    /** Last night's logged sleep (or Health Connect's), to pre-fill the readiness check. */
    val sleepHours: StateFlow<Double?> = combine(briefingSource.lastNightHours, health.snapshot) { logged, hc -> logged ?: hc.sleepHours }
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5_000), null)

    val readinessToday: StateFlow<com.blez.caloriestracker.core.model.Readiness?> =
        users.settings.map { s -> s.readiness.lastOrNull { it.epochDay == time.today().toEpochDay() } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun today() = time.today().toEpochDay()

    /** Deload suggestion and "Starting push day?" prompt. */
    data class Nudges(
        val deloadReasons: List<String> = emptyList(),
        val deloadActiveUntil: Long? = null,
        val gymPrompt: String? = null,
        val gymRepeatId: Long? = null,
        val usualTime: String? = null,
    )

    val nudges: StateFlow<Nudges> = combine(
        workouts.history, workouts.records, workouts.completedSetsBetween(time.nowMs() - 21 * 86_400_000L, Long.MAX_VALUE),
        users.settings, combine(workouts.active, nextUp) { a, n -> a to n },
    ) { h, r, sets, st, (active, next) ->
        val today = time.today()
        val reasons = com.blez.caloriestracker.core.domain.calc.DeloadCalc.reasons(h, sets, r, st, today, time.zone(), time.nowMs())
        val ask = com.blez.caloriestracker.core.domain.calc.GymTime.shouldAsk(h, st, time.zone(), time.nowMs(), active != null)
        val last = h.firstOrNull { (it.volumeKg ?: 0.0) > 0 }
        val usual = com.blez.caloriestracker.core.domain.calc.GymTime.usualMinute(h, time.zone(), time.nowMs())
        Nudges(
            deloadReasons = reasons,
            deloadActiveUntil = st.deloadUntilEpochDay?.takeIf { it >= today.toEpochDay() },
            gymPrompt = if (!ask) null else next?.dayName ?: last?.name,
            gymRepeatId = if (ask && next == null) last?.id else null,
            usualTime = usual?.let { com.blez.caloriestracker.core.domain.calc.GymTime.label(it) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Nudges())

    fun acceptDeload() = viewModelScope.launch { users.updateSettings { it.copy(deloadUntilEpochDay = time.today().toEpochDay() + 6) } }
    fun dismissDeload() = viewModelScope.launch { users.updateSettings { it.copy(deloadDismissedEpochDay = time.today().toEpochDay()) } }
    fun endDeload() = viewModelScope.launch { users.updateSettings { it.copy(deloadUntilEpochDay = time.today().toEpochDay() - 1) } }
    fun dismissGymPrompt() = viewModelScope.launch { users.updateSettings { it.copy(gymPromptDismissedEpochDay = time.today().toEpochDay()) } }
    fun repeatSession(id: Long, then: () -> Unit) = viewModelScope.launch { if (manager.repeatSession(id)) then() }

    fun saveReadiness(r: com.blez.caloriestracker.core.model.Readiness) = viewModelScope.launch { manager.saveReadiness(r) }

    fun start(then: () -> Unit) = viewModelScope.launch { manager.start(); then() }
    fun startProgramDay(then: () -> Unit) = viewModelScope.launch { if (manager.startProgramDay()) then() }

    fun logCardio(type: CardioType, minutes: Int, distanceKm: Double?) = viewModelScope.launch {
        val kg = users.profile.first()?.weightKg ?: 70.0
        workouts.logCardio(type, minutes, distanceKm, CardioCalories.estimate(type, minutes, kg), time.nowMs())
    }
}

@HiltViewModel
class HistoryViewModel @Inject constructor(private val workouts: WorkoutRepository, debriefRepo: com.blez.caloriestracker.core.domain.repository.DebriefRepository) : ViewModel() {
    /** Saved workout debriefs by session id. */
    val debriefs: StateFlow<Map<Long, List<String>>> = debriefRepo.all.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())
    val sessions: StateFlow<List<WorkoutSession>> = workouts.history.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    fun delete(id: Long) = viewModelScope.launch { workouts.deleteSession(id) }
}

/** PR wall: best weight / e1RM per exercise plus a timeline of every record. */
data class PrWallState(val best: List<Pair<String, List<PersonalRecord>>> = emptyList(), val timeline: List<PersonalRecord> = emptyList())

@HiltViewModel
class PrWallViewModel @Inject constructor(workouts: WorkoutRepository) : ViewModel() {
    val state: StateFlow<PrWallState> = workouts.records.map { all ->
        val shown = all.filter { it.type == PrType.WEIGHT || it.type == PrType.E1RM }
        PrWallState(
            best = shown.groupBy { it.exerciseName }.map { (name, l) ->
                name to listOfNotNull(l.filter { it.type == PrType.WEIGHT }.maxByOrNull { it.value }, l.filter { it.type == PrType.E1RM }.maxByOrNull { it.value })
            }.sortedBy { it.first },
            timeline = all.filter { it.type == PrType.WEIGHT }.sortedByDescending { it.achievedAtMs },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PrWallState())
}
