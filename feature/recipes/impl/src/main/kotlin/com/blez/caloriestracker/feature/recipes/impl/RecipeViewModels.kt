package com.blez.caloriestracker.feature.recipes.impl

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.domain.calc.MealPrepPlanner
import com.blez.caloriestracker.core.domain.calc.PantryVocab
import com.blez.caloriestracker.core.domain.calc.PrepPlan
import com.blez.caloriestracker.core.domain.calc.RecipeEngine
import com.blez.caloriestracker.core.domain.calc.RecipeMatch
import com.blez.caloriestracker.core.domain.repository.MealRepository
import com.blez.caloriestracker.core.domain.repository.PantryRepository
import com.blez.caloriestracker.core.domain.repository.RecipeRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.usecase.ObserveDaySummary
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.DietPreference
import com.blez.caloriestracker.core.model.ImageHit
import com.blez.caloriestracker.core.model.MealEntry
import com.blez.caloriestracker.core.model.MealType
import com.blez.caloriestracker.core.model.PantryItem
import com.blez.caloriestracker.core.model.Recipe
import com.blez.caloriestracker.feature.recipes.api.RecipeRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class RecipeFilter(val label: String) { VEG("Veg"), HIGH_PROTEIN("High protein"), QUICK("Under 30 min"), FAVOURITES("Favourites"), FITS_DIET("My diet") }

data class ListState(
    val loading: Boolean = true,
    val recipes: List<Recipe> = emptyList(),
    val query: String = "",
    val filters: Set<RecipeFilter> = setOf(RecipeFilter.FITS_DIET),
    val category: com.blez.caloriestracker.core.model.RecipeCategory? = null,
    val favourites: Set<String> = emptySet(),
    val photos: Map<String, ImageHit> = emptyMap(),
    val diet: DietPreference = DietPreference.NON_VEG,
    val discover: List<Recipe> = emptyList(),
    val discoverPage: Int = 0,
    val discoverHasMore: Boolean = true,
    val discoverLoading: Boolean = false,
    val discoverMsg: String? = null,
    val callsLeft: Int? = null,
)

@HiltViewModel
class RecipeListViewModel @Inject constructor(
    private val repo: RecipeRepository,
    private val users: UserRepository,
) : ViewModel() {
    private val ui = MutableStateFlow(ListState())
    private val all = flow { emit(repo.all()) }

    val state: StateFlow<ListState> = combine(ui, all, users.settings, users.profile) { s, recipes, settings, profile ->
        val diet = profile?.diet ?: DietPreference.NON_VEG
        val q = s.query.trim().lowercase()
        val shown = recipes.filter { r ->
            (q.isEmpty() || r.name.lowercase().contains(q) || r.ingredients.any { it.text.lowercase().contains(q) } || r.tags.any { it.contains(q) }) &&
                (s.category == null || r.category == s.category) &&
                s.filters.all { f ->
                    when (f) {
                        RecipeFilter.VEG -> r.diet == com.blez.caloriestracker.core.model.RecipeDiet.VEG || r.diet == com.blez.caloriestracker.core.model.RecipeDiet.VEGAN
                        RecipeFilter.HIGH_PROTEIN -> r.isHighProtein
                        RecipeFilter.QUICK -> r.totalMin <= 30
                        RecipeFilter.FAVOURITES -> r.id in settings.favouriteRecipes
                        RecipeFilter.FITS_DIET -> r.fits(diet)
                    }
                }
        }
        s.copy(loading = false, recipes = shown, favourites = settings.favouriteRecipes, diet = diet)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListState())

    init {
        // Cached photos only: the list never triggers network lookups (rate limits).
        viewModelScope.launch {
            val hits = repo.all().mapNotNull { r -> repo.cachedPhoto(r)?.let { r.id to it } }.toMap()
            ui.update { it.copy(photos = hits) }
        }
    }

    fun query(q: String) = ui.update { it.copy(query = q, discover = emptyList(), discoverPage = 0, discoverHasMore = true, discoverMsg = null) }

    /** Loads the next "Discover more" page for the current search (cached; counts against the free quota). */
    fun discover() {
        val s = state.value
        if (s.discoverLoading) return
        ui.update { it.copy(discoverLoading = true, discoverMsg = null) }
        viewModelScope.launch {
            val veg = RecipeFilter.VEG in s.filters || (RecipeFilter.FITS_DIET in s.filters && s.diet != DietPreference.NON_VEG)
            val page = repo.discover(s.query, s.discoverPage + 1, veg)
            val shown = page.recipes.filter { RecipeFilter.FITS_DIET !in s.filters || it.fits(s.diet) }
            ui.update {
                it.copy(
                    discover = (it.discover + shown).distinctBy { r -> r.id },
                    discoverPage = page.page, discoverHasMore = page.hasMore && page.error == null, discoverLoading = false,
                    discoverMsg = page.error ?: if (page.recipes.isEmpty()) "No online recipes found." else null,
                    callsLeft = page.callsLeft,
                )
            }
        }
    }
    fun toggle(f: RecipeFilter) = ui.update { it.copy(filters = if (f in it.filters) it.filters - f else it.filters + f) }
    fun category(c: com.blez.caloriestracker.core.model.RecipeCategory?) = ui.update { it.copy(category = if (it.category == c) null else c) }
    fun favourite(id: String) = viewModelScope.launch { users.updateSettings { s -> s.copy(favouriteRecipes = if (id in s.favouriteRecipes) s.favouriteRecipes - id else s.favouriteRecipes + id) } }
}

/** A running cook-mode timer. */
data class CookTimer(val step: Int, val totalSec: Int, val leftSec: Int, val running: Boolean)

data class DetailState(
    val recipe: Recipe? = null,
    val photo: ImageHit? = null,
    val favourite: Boolean = false,
    val pantryKeys: Set<String> = emptySet(),
    val cookStep: Int? = null,
    val timer: CookTimer? = null,
    val servingsLogged: Double? = null,
)

@HiltViewModel
class RecipeDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: RecipeRepository,
    private val users: UserRepository,
    private val meals: MealRepository,
    private val pantry: PantryRepository,
    private val time: TimeProvider,
    private val haptics: HapticEngine,
) : ViewModel() {
    private val id = savedState.toRoute<RecipeRoute>().id
    private val ui = MutableStateFlow(DetailState())
    private val done = Channel<Unit>(Channel.CONFLATED)
    /** Fires when a cook timer reaches zero (the screen plays a sound). */
    val timerDone: Flow<Unit> = done.receiveAsFlow()

    val state: StateFlow<DetailState> = combine(ui, users.settings, pantry.items) { s, settings, items ->
        s.copy(favourite = id in settings.favouriteRecipes, pantryKeys = items.map { it.key }.toSet())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailState())

    private var tick: Job? = null

    init {
        viewModelScope.launch {
            val r = repo.byId(id) ?: return@launch
            ui.update { it.copy(recipe = r, photo = repo.cachedPhoto(r)) }
            if (ui.value.photo == null) runCatching { repo.photo(r) }.getOrNull()?.let { p -> ui.update { it.copy(photo = p) } }
        }
    }

    fun favourite() = viewModelScope.launch {
        users.updateSettings { s -> s.copy(favouriteRecipes = if (id in s.favouriteRecipes) s.favouriteRecipes - id else s.favouriteRecipes + id) }
        haptics.play(HapticEvent.SELECT)
    }

    fun defaultMeal(): MealType = RecipeEngine.mealFor(time.now().hour)

    fun log(servings: Double, meal: MealType, useUpPantry: Boolean) = viewModelScope.launch {
        val r = ui.value.recipe ?: return@launch
        meals.add(listOf(MealEntry(
            date = time.today(), mealType = meal, foodId = r.logId, foodName = r.name, portions = servings,
            kcal = r.kcal * servings, proteinG = r.proteinG * servings, carbsG = r.carbsG * servings, fatG = r.fatG * servings,
            loggedAtEpochMs = time.nowMs(),
        )))
        if (useUpPantry) pantry.useUp(r.ingredients.map { it.key }.filter { it !in PantryVocab.staples })
        haptics.play(HapticEvent.SUCCESS)
        ui.update { it.copy(servingsLogged = servings) }
    }

    fun clearLogged() = ui.update { it.copy(servingsLogged = null) }

    fun startCooking() = ui.update { it.copy(cookStep = 0) }
    fun stopCooking() { tick?.cancel(); ui.update { it.copy(cookStep = null, timer = null) } }
    fun step(delta: Int) {
        val r = ui.value.recipe ?: return
        val next = ((ui.value.cookStep ?: 0) + delta).coerceIn(0, r.steps.lastIndex)
        ui.update { it.copy(cookStep = next) }
        haptics.play(HapticEvent.TICK)
    }

    fun startTimer(step: Int, seconds: Int) {
        tick?.cancel()
        ui.update { it.copy(timer = CookTimer(step, seconds, seconds, true)) }
        runTimer()
    }

    fun pauseTimer() {
        val t = ui.value.timer ?: return
        if (t.running) { tick?.cancel(); ui.update { it.copy(timer = t.copy(running = false)) } }
        else { ui.update { it.copy(timer = t.copy(running = true)) }; runTimer() }
    }

    fun addMinute() = ui.update { s -> s.copy(timer = s.timer?.let { it.copy(leftSec = it.leftSec + 60, totalSec = it.totalSec + 60) }) }
    fun clearTimer() { tick?.cancel(); ui.update { it.copy(timer = null) } }

    private fun runTimer() {
        tick = viewModelScope.launch {
            while (true) {
                delay(1_000)
                val t = ui.value.timer ?: return@launch
                if (!t.running) return@launch
                val left = t.leftSec - 1
                ui.update { it.copy(timer = t.copy(leftSec = left.coerceAtLeast(0), running = left > 0)) }
                if (left <= 0) { haptics.play(HapticEvent.GOAL_HIT); done.trySend(Unit); return@launch }
            }
        }
    }
}

data class CookState(
    val have: Set<String> = emptySet(),
    val pantryKeys: Set<String> = emptySet(),
    val results: List<RecipeMatch> = emptyList(),
    val kcalLeft: Int? = null,
    val online: List<RecipeMatch> = emptyList(),
    val onlineMsg: String? = null,
    val onlineLoading: Boolean = false,
)

@HiltViewModel
class WhatCanICookViewModel @Inject constructor(
    private val repo: RecipeRepository,
    users: UserRepository,
    pantry: PantryRepository,
    observeDay: ObserveDaySummary,
    time: TimeProvider,
    savedState: androidx.lifecycle.SavedStateHandle,
) : ViewModel() {
    // Ingredients said out loud replace the pantry as the starting set.
    private val picked = MutableStateFlow<Set<String>?>(
        runCatching { savedState.toRoute<com.blez.caloriestracker.feature.recipes.api.WhatCanICookRoute>().ingredients }.getOrNull()
            ?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.map { PantryVocab.keyFor(it) }?.toSet()?.takeIf { it.isNotEmpty() },
    )
    private val all = flow { emit(repo.all()) }
    private val today = time.today().toEpochDay()
    private val online = MutableStateFlow(Triple<List<Recipe>, String?, Boolean>(emptyList(), null, false))
    private var diet = DietPreference.NON_VEG

    private val base = combine(picked, pantry.items, all, users.profile, observeDay(time.today())) { p, items, recipes, profile, day ->
        val pantryKeys = items.map { it.key }.toSet()
        val have = p ?: pantryKeys
        val expiring = RecipeEngine.expiringKeys(items, today)
        CookState(
            have = have, pantryKeys = pantryKeys,
            results = if (have.isEmpty()) emptyList() else RecipeEngine.whatCanICook(
                recipes, have, profile?.diet ?: DietPreference.NON_VEG, day.kcalLeft, day.proteinLeft, expiring,
            ),
            kcalLeft = day.kcalLeft,
        ).also { diet = profile?.diet ?: DietPreference.NON_VEG }
    }

    val state: StateFlow<CookState> = combine(base, online) { s, (list, msg, loading) ->
        s.copy(
            online = list.filter { it.fits(diet) }.map { RecipeEngine.match(it, s.have) }.sortedByDescending { it.coverage },
            onlineMsg = msg, onlineLoading = loading,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CookState())

    fun searchOnline() {
        val have = state.value.have
        if (have.isEmpty() || online.value.third) return
        online.value = Triple(online.value.first, null, true)
        viewModelScope.launch {
            val page = repo.discoverByIngredients(have, diet != DietPreference.NON_VEG)
            online.value = Triple(page.recipes, page.error ?: if (page.recipes.isEmpty()) "Nothing found online for these ingredients." else null, false)
        }
    }

    fun toggle(key: String) = picked.update { (it ?: state.value.have).let { s -> if (key in s) s - key else s + key } }
    fun add(text: String) { if (text.isNotBlank()) picked.update { (it ?: state.value.have) + PantryVocab.keyFor(text) } }
    fun clear() = picked.update { emptySet() }
}

data class PantryState(val items: List<PantryItem> = emptyList(), val today: Long = 0)

@HiltViewModel
class PantryViewModel @Inject constructor(
    private val pantry: PantryRepository,
    private val haptics: HapticEngine,
    time: TimeProvider,
) : ViewModel() {
    private val today = time.today().toEpochDay()
    val state: StateFlow<PantryState> = pantry.items.map { PantryState(it, today) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PantryState(today = today))

    private var removed: PantryItem? = null

    fun add(name: String, qty: String?, inDays: Int?) = viewModelScope.launch {
        if (name.isBlank()) return@launch
        pantry.add(name, qty, inDays?.let { today + it })
        haptics.play(HapticEvent.TAP)
    }
    fun setExpiry(item: PantryItem, inDays: Int?) = viewModelScope.launch { pantry.update(item.copy(expiresEpochDay = inDays?.let { today + it })) }
    fun remove(item: PantryItem) = viewModelScope.launch { removed = item; pantry.remove(item.id); haptics.play(HapticEvent.WARNING) }
    fun undo() = viewModelScope.launch { removed?.let { pantry.add(it.name, it.quantity, it.expiresEpochDay) }; removed = null }
}

/** One running meal-prep session: preheat → cook round → next round... */
data class PrepSession(val round: Int, val preheating: Boolean, val leftSec: Int, val totalSec: Int, val running: Boolean, val flipped: Boolean, val done: Boolean = false)

data class PrepState(
    val recipes: List<Recipe> = emptyList(),
    val picks: Map<String, Int> = emptyMap(),
    val plan: PrepPlan? = null,
    val session: PrepSession? = null,
)

@HiltViewModel
class MealPrepViewModel @Inject constructor(
    private val repo: RecipeRepository,
    users: UserRepository,
    pantry: PantryRepository,
    private val haptics: HapticEngine,
) : ViewModel() {
    private val picks = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val session = MutableStateFlow<PrepSession?>(null)
    private val alert = Channel<String>(Channel.CONFLATED)
    /** Spoken/visible cue when a phase ends ("Flip now", "Round 2: preheat to 180 °C"). */
    val alerts: Flow<String> = alert.receiveAsFlow()
    private var tick: Job? = null
    private val all = flow { emit(repo.all().filter { "meal-prep" in it.tags || it.isHighProtein || it.category == com.blez.caloriestracker.core.model.RecipeCategory.MAIN }) }

    val state: StateFlow<PrepState> = combine(picks, all, users.profile, pantry.items, session) { p, recipes, profile, items, sess ->
        val diet = profile?.diet ?: DietPreference.NON_VEG
        val shown = recipes.filter { it.fits(diet) }
        val chosen = shown.filter { (p[it.id] ?: 0) > 0 }.map { it to p.getValue(it.id) }
        PrepState(shown, p, if (chosen.isEmpty()) null else MealPrepPlanner.plan(chosen, items.map { it.key }.toSet()), sess)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PrepState())

    fun change(id: String, delta: Int) { if (session.value == null) picks.update { m -> m + (id to ((m[id] ?: 0) + delta).coerceIn(0, 12)) } }

    fun startSession() {
        val plan = state.value.plan ?: return
        session.value = phase(plan, 0, preheat = true)
        run()
    }

    fun pauseSession() {
        val s = session.value ?: return
        if (s.running) { tick?.cancel(); session.value = s.copy(running = false) } else { session.value = s.copy(running = true); run() }
    }

    /** Skip the rest of this phase (e.g. the basket is already hot). */
    fun skipPhase() { val plan = state.value.plan ?: return; advance(plan) }
    fun stopSession() { tick?.cancel(); session.value = null }

    private fun phase(plan: PrepPlan, round: Int, preheat: Boolean): PrepSession {
        // Preheat only when the temperature changes from the previous round.
        val needsPreheat = preheat && (round == 0 || plan.rounds[round - 1].tempC != plan.rounds[round].tempC)
        val sec = if (needsPreheat) PREHEAT_SEC else plan.rounds[round].minutes * 60
        return PrepSession(round, needsPreheat, sec, sec, running = true, flipped = false)
    }

    private fun advance(plan: PrepPlan) {
        val s = session.value ?: return
        val next = when {
            s.preheating -> phase(plan, s.round, preheat = false)
            s.round < plan.rounds.lastIndex -> phase(plan, s.round + 1, preheat = true)
            else -> s.copy(leftSec = 0, running = false, done = true)
        }
        session.value = next
        val rd = plan.rounds[next.round]
        alert.trySend(when {
            next.done -> "All rounds done. Let it cool, then box it up."
            next.preheating -> "Round ${next.round + 1}: preheat to ${rd.tempC} °C"
            else -> "Round ${next.round + 1}: ${rd.recipe.name} in, ${rd.minutes} min"
        })
        haptics.play(if (next.done) HapticEvent.GOAL_HIT else HapticEvent.SUCCESS)
        if (!next.done) run()
    }

    private fun run() {
        tick?.cancel()
        tick = viewModelScope.launch {
            while (true) {
                delay(1_000)
                val s = session.value ?: return@launch
                if (!s.running || s.done) return@launch
                val plan = state.value.plan ?: return@launch
                val left = s.leftSec - 1
                val flipAt = plan.rounds[s.round].flipAtMin
                if (!s.preheating && !s.flipped && flipAt != null && s.totalSec - left >= flipAt * 60) {
                    session.value = s.copy(leftSec = left, flipped = true)
                    alert.trySend("Flip or shake the basket")
                    haptics.play(HapticEvent.WARNING)
                    continue
                }
                if (left <= 0) { advance(plan); return@launch }
                session.value = s.copy(leftSec = left)
            }
        }
    }

    private companion object { const val PREHEAT_SEC = 180 }
}
