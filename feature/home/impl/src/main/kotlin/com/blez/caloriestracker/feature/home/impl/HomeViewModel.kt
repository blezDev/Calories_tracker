package com.blez.caloriestracker.feature.home.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WaterRepository
import com.blez.caloriestracker.core.domain.usecase.ObserveDaySummary
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.DaySummary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val loading: Boolean = true,
    val name: String? = null,
    val summary: DaySummary? = null,
    val proteinFirst: Boolean = false,
    val glassMl: Int = 250,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    observeDay: ObserveDaySummary,
    users: UserRepository,
    private val water: WaterRepository,
    private val time: TimeProvider,
    private val haptics: HapticEngine,
    private val injuries: com.blez.caloriestracker.core.domain.repository.InjuryRepository,
    private val workouts: com.blez.caloriestracker.core.domain.repository.WorkoutRepository,
    private val exercises: com.blez.caloriestracker.core.domain.repository.ExerciseRepository,
    muscleLoad: com.blez.caloriestracker.core.domain.usecase.ObserveMuscleLoad,
    private val startMobility: com.blez.caloriestracker.core.domain.usecase.StartMobilitySession,
    private val usersRepo: UserRepository,
    private val recipes: com.blez.caloriestracker.core.domain.repository.RecipeRepository,
    pantry: com.blez.caloriestracker.core.domain.repository.PantryRepository,
    private val smartTips: com.blez.caloriestracker.core.domain.usecase.SmartTips,
    briefingSource: com.blez.caloriestracker.core.domain.repository.MorningBriefingSource,
    game: com.blez.caloriestracker.core.domain.usecase.ObserveGame,
    private val fasting: com.blez.caloriestracker.core.domain.repository.FastingRepository,
    private val supplementDoses: com.blez.caloriestracker.core.domain.repository.SupplementRepository,
    caffeine: com.blez.caloriestracker.core.domain.repository.CaffeineRepository,
    private val health: com.blez.caloriestracker.core.domain.repository.HealthSync,
    private val plateau: com.blez.caloriestracker.core.domain.usecase.PlateauExplainer,
) : ViewModel() {
    /** Fasting, today's supplements and the caffeine bedtime check, for the Home "Today" card. */
    data class Extras(
        val fastStartMs: Long? = null,
        val fastTargetHours: Int = 0,
        val supplements: List<Pair<com.blez.caloriestracker.core.model.Supplement, Boolean>> = emptyList(),
        val bedtimeCaffeineMg: Int = 0,
        val nowMs: Long = 0,
    ) {
        val isEmpty get() = fastStartMs == null && supplements.isEmpty() && bedtimeCaffeineMg <= com.blez.caloriestracker.core.domain.calc.Caffeine.BEDTIME_LIMIT_MG
    }

    private val extrasTick = kotlinx.coroutines.flow.MutableStateFlow(time.nowMs())

    val extras: StateFlow<Extras> = combine(
        fasting.sessions, users.settings, supplementDoses.taken(time.today(), time.today()), caffeine.since(time.nowMs() - 36 * 3_600_000L), extrasTick,
    ) { fasts, s, taken, cups, now ->
        val active = fasts.firstOrNull { it.active }
        var bed = time.today().atTime(s.sleepMinute / 60, s.sleepMinute % 60).atZone(time.zone()).toInstant().toEpochMilli()
        if (s.sleepMinute < s.wakeMinute) bed += 24 * 3_600_000L
        val todayTaken = taken[time.today()].orEmpty()
        Extras(
            active?.startMs, active?.targetHours ?: 0,
            s.supplements.orEmpty().sortedBy { it.minute }.map { it to (it.id in todayTaken) },
            if (bed > now) com.blez.caloriestracker.core.domain.calc.Caffeine.remainingAt(cups, bed).toInt() else 0, now,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Extras())

    fun tickExtras() { extrasTick.value = time.nowMs() }

    /** Plateau explainer card (M8), checked once when Home opens. */
    val plateauCard = kotlinx.coroutines.flow.MutableStateFlow<com.blez.caloriestracker.core.domain.usecase.PlateauCard?>(null)
    init { viewModelScope.launch { plateauCard.value = runCatching { plateau.card() }.getOrNull() } }

    fun plateauAction() = viewModelScope.launch {
        plateauCard.value?.result?.action?.let { plateau.apply(it) }
        plateauCard.value = null
    }

    fun plateauDismiss() = viewModelScope.launch { plateau.dismiss(); plateauCard.value = null }

    fun toggleSupplement(id: String) = viewModelScope.launch {
        supplementDoses.toggle(id, time.today()); haptics.play(HapticEvent.SUCCESS)
    }

    init {
        // Health Connect: refresh steps, active kcal and sleep when Home opens (at most every 15 minutes).
        viewModelScope.launch {
            val last = health.snapshot.first().lastSyncMs ?: 0
            if (time.nowMs() - last > 15 * 60_000L) runCatching { health.sync() }
        }
    }

    val game: StateFlow<com.blez.caloriestracker.core.domain.calc.GameState?> =
        game().stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5_000), null)

    /** Today's morning briefing (after the wake-up alarm) and the next alarm. */
    val morning: StateFlow<Pair<String?, String?>> = combine(briefingSource.today, briefingSource.nextAlarm) { b, n -> b to n }
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5_000), null to null)

    data class Kitchen(
        val picks: List<Pair<com.blez.caloriestracker.core.model.Recipe, String>> = emptyList(),
        val meal: String = "",
        val useSoon: List<String> = emptyList(),
        /** "Paneer expires tomorrow: Paneer tikka fits today." */
        val nudge: String? = null,
        val nudgeRecipeId: String? = null,
        /** Buddy's one-liner from the on-device model, when it's on and answered in time. */
        val tip: String? = null,
        val kcalLeft: Int = 0,
        val proteinLeft: Int = 0,
        val diet: String = "",
    )

    /** Rule-based "fits your day" picks plus pantry items about to expire. */
    val kitchen: StateFlow<Kitchen> = combine(
        observeDay(time.today()), kotlinx.coroutines.flow.flow { emit(recipes.all()) }, pantry.items, users.profile,
    ) { day, all, items, profile ->
        val today = time.today().toEpochDay()
        val hour = time.now().hour
        val expiring = com.blez.caloriestracker.core.domain.calc.RecipeEngine.expiringKeys(items, today)
        val diet = profile?.diet ?: com.blez.caloriestracker.core.model.DietPreference.NON_VEG
        val soonest = items.filter { p -> p.expiresEpochDay?.let { it - today in 0..1 } == true }.minByOrNull { it.expiresEpochDay ?: 0 }
        val rescue = soonest?.let { p ->
            all.filter { r -> r.fits(diet) && r.ingredients.any { it.key == p.key && !it.optional } }
                .maxByOrNull { com.blez.caloriestracker.core.domain.calc.RecipeEngine.fit(it, day.kcalLeft, day.proteinLeft) }
        }
        val nudge = soonest?.let { p ->
            val whenText = if (p.expiresEpochDay == today) "expires today" else "expires tomorrow"
            "${p.name} $whenText" + (rescue?.let { r -> ": ${r.name} fits today." } ?: ".")
        }
        Kitchen(
            nudge = nudge, nudgeRecipeId = rescue?.id, kcalLeft = day.kcalLeft, proteinLeft = day.proteinLeft, diet = diet.name.lowercase().replace('_', '-'),
            picks = com.blez.caloriestracker.core.domain.calc.RecipeEngine.suggest(
                all, profile?.diet ?: com.blez.caloriestracker.core.model.DietPreference.NON_VEG, hour, day.kcalLeft, day.proteinLeft, expiring, limit = 3,
            ),
            meal = com.blez.caloriestracker.core.domain.calc.RecipeEngine.mealFor(hour).label,
            useSoon = items.filter { it.expiresEpochDay != null && it.expiresEpochDay!! - today <= 1 }.map { it.name },
        )
    }.let { rules ->
        // The rule engine answers at once; the LLM (if on) reorders the same picks and adds a tip later.
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        rules.distinctUntilChangedBy { k -> k.picks.map { it.first.id } to k.nudge }
            .transformLatest { k ->
                emit(k)
                var smart = runCatching { smartTips(k.picks, k.meal, k.kcalLeft, k.proteinLeft, k.diet) }.getOrNull()
                // First call only starts loading the model; try once more when it's ready.
                if (smart == null && smartTips.awaitReady()) {
                    smart = runCatching { smartTips(k.picks, k.meal, k.kcalLeft, k.proteinLeft, k.diet) }.getOrNull()
                }
                if (smart != null) {
                    val byId = k.picks.associateBy { it.first.id }
                    emit(k.copy(picks = smart.orderedIds.mapNotNull { byId[it] }, tip = smart.tip))
                }
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Kitchen())

    data class RestDay(
        val isRestDay: Boolean = false,
        val daysSinceWorkout: Int? = null,
        val recovering: List<String> = emptyList(),
        val mobility: List<com.blez.caloriestracker.core.model.Exercise> = emptyList(),
        val sleepBy: String = "",
        val wake: String = "",
        val hasActiveWorkout: Boolean = false,
        /** Today isn't a training day and nothing's been done: rest without having to say so. */
        val scheduledRest: Boolean = false,
        val missions: Set<String> = emptySet(),
        val waterHit: Boolean = false,
        val steps: Long? = null,
    )

    private val catalog = kotlinx.coroutines.flow.flow { emit(exercises.all()) }

    private val restExtras = combine(users.profile, observeDay(time.today()), health.snapshot) { p, d, hs -> Triple(p, d, hs) }

    val restDay: StateFlow<RestDay> = combine(users.settings, workouts.history, muscleLoad(), catalog, workouts.active) { st, h, load, all, active ->
        listOf(st, h, load, all, active)
    }.combine(restExtras) { l, (profile, day, hs) ->
        @Suppress("UNCHECKED_CAST") val st = l[0] as com.blez.caloriestracker.core.model.AppSettings
        @Suppress("UNCHECKED_CAST") val h = l[1] as List<com.blez.caloriestracker.core.model.WorkoutSession>
        val load = l[2] as com.blez.caloriestracker.core.domain.calc.MuscleLoad
        @Suppress("UNCHECKED_CAST") val all = l[3] as List<com.blez.caloriestracker.core.model.Exercise>
        val active = l[4]
        val today = time.today().toEpochDay()
        val trainedToday = h.any { it.endedAtMs != null && java.time.Instant.ofEpochMilli(it.startedAtMs).atZone(java.time.ZoneId.systemDefault()).toLocalDate() == time.today() }
        val scheduled = profile != null && active == null && !trainedToday &&
            time.today().dayOfWeek.value !in com.blez.caloriestracker.core.domain.calc.DayPlanAdjust.weekdays(st, profile.trainingDaysPerWeek)
        RestDay(
            isRestDay = st.restDayEpochDay == today || scheduled,
            scheduledRest = scheduled && st.restDayEpochDay != today,
            missions = st.restMissions[time.today().toString()].orEmpty().toSet() +
                (if ((hs.steps ?: 0L) >= 5000L) setOf("walk") else emptySet()),
            waterHit = day.waterMl >= day.targets.waterMl * 0.95,
            steps = hs.steps,
            daysSinceWorkout = com.blez.caloriestracker.core.domain.calc.RestDayPlan.daysSince(h.firstOrNull()?.startedAtMs, time.nowMs()),
            recovering = load.recovering.map { it.label },
            mobility = com.blez.caloriestracker.core.domain.calc.RestDayPlan.mobility(all, load.recovering),
            sleepBy = "%d:%02d".format(st.sleepMinute / 60, st.sleepMinute % 60),
            wake = "%d:%02d".format(st.wakeMinute / 60, st.wakeMinute % 60),
            hasActiveWorkout = active != null,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RestDay())

    fun toggleMission(id: String) = viewModelScope.launch {
        val key = time.today().toString()
        usersRepo.updateSettings { s ->
            val cur = s.restMissions[key].orEmpty()
            val next = if (id in cur) cur - id else cur + id
            // Keep ~60 days.
            s.copy(restMissions = (s.restMissions + (key to next)).filterKeys { k -> runCatching { java.time.LocalDate.parse(k).isAfter(time.today().minusDays(60)) }.getOrDefault(false) })
        }
        haptics.play(com.blez.caloriestracker.core.haptics.HapticEvent.SUCCESS)
    }

    fun setRestDay(on: Boolean) = viewModelScope.launch {
        usersRepo.updateSettings { it.copy(restDayEpochDay = if (on) time.today().toEpochDay() else null) }
        haptics.play(com.blez.caloriestracker.core.haptics.HapticEvent.SELECT)
    }

    fun startMobility(then: () -> Unit) = viewModelScope.launch {
        val r = restDay.value
        if (r.hasActiveWorkout || startMobility(r.mobility)) then()
    }

    init { viewModelScope.launch { injuries.autoClose() } }

    /** Open injuries not yet checked in today ("How's the knee today?"). */
    val checkIns: StateFlow<List<com.blez.caloriestracker.core.model.Injury>> = injuries.injuries
        .map { all -> all.filter { it.isOpen && !it.checkedIn(time.today().toEpochDay()) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun checkIn(id: Long, pain: Int) = viewModelScope.launch {
        injuries.checkIn(id, pain)
        haptics.play(com.blez.caloriestracker.core.haptics.HapticEvent.TAP)
    }

    val state: StateFlow<HomeUiState> = combine(
        observeDay(time.today()),
        users.profile,
        users.settings,
    ) { day, profile, settings ->
        HomeUiState(
            loading = false,
            name = profile?.name,
            summary = day,
            proteinFirst = settings.proteinFirst,
            glassMl = settings.waterReminder.glassMl,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun addGlass() = viewModelScope.launch {
        val s = state.value
        water.add(s.glassMl, time.now())
        val target = s.summary?.targets?.waterMl ?: Int.MAX_VALUE
        val before = s.summary?.waterMl ?: 0
        haptics.play(if (before < target && before + s.glassMl >= target) HapticEvent.GOAL_HIT else HapticEvent.WATER)
    }

    fun removeGlass() = viewModelScope.launch {
        water.removeLast(time.today())
        haptics.play(HapticEvent.TICK)
    }
}
