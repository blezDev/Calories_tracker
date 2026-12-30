package com.blez.caloriestracker.feature.workout.impl.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.blez.caloriestracker.core.domain.repository.ExerciseRepository
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.model.EquipmentProfile
import com.blez.caloriestracker.core.model.Exercise
import com.blez.caloriestracker.core.model.OverloadTarget
import com.blez.caloriestracker.core.model.PersonalRecord
import com.blez.caloriestracker.feature.workout.api.ExerciseDetailRoute
import com.blez.caloriestracker.feature.workout.api.ExerciseLibraryRoute
import com.blez.caloriestracker.feature.workout.impl.WorkoutSessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Body-part filter chips; each maps to ExerciseDB body parts. */
enum class BodyFilter(val label: String, val parts: Set<String>) {
    ALL("All", emptySet()),
    CHEST("Chest", setOf("CHEST")),
    BACK("Back", setOf("BACK")),
    SHOULDERS("Shoulders", setOf("SHOULDERS", "NECK")),
    ARMS("Arms", setOf("UPPER ARMS", "BICEPS", "TRICEPS", "FOREARMS")),
    LEGS("Legs", setOf("THIGHS", "QUADRICEPS", "HAMSTRINGS", "CALVES", "HIPS")),
    CORE("Core", setOf("WAIST")),
    CARDIO("Cardio", setOf("FULL BODY")),
}

data class LibraryUiState(
    val profile: EquipmentProfile = EquipmentProfile.COMMERCIAL_GYM,
    val myEquipmentOnly: Boolean = false,
    val query: String = "",
    val filter: BodyFilter = BodyFilter.ALL,
    val equipmentOnly: String? = null,
    val results: List<Exercise> = emptyList(),
    val loading: Boolean = true,
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: ExerciseRepository,
    private val manager: WorkoutSessionManager,
    users: UserRepository,
) : ViewModel() {
    val pickForWorkout = savedState.toRoute<ExerciseLibraryRoute>().pickForWorkout
    /** null = follow the profile (on unless it's a full gym). */
    private val myOnly = MutableStateFlow<Boolean?>(null)
    private val profileFilter = combine(users.settings, myOnly) { s, o -> s.equipmentProfile to (o ?: (s.equipmentProfile != EquipmentProfile.COMMERCIAL_GYM)) }
    private val query = MutableStateFlow("")
    private val filter = MutableStateFlow(BodyFilter.ALL)
    private val equipment = MutableStateFlow<String?>(null)
    private val all = flow { emit(repo.all()) }

    val state: StateFlow<LibraryUiState> = combine(all, query, filter, equipment, profileFilter) { list, q, f, eq, (profile, mine) ->
        val needle = q.trim().lowercase()
        LibraryUiState(
            profile = profile, myEquipmentOnly = mine,
            query = q, filter = f, equipmentOnly = eq, loading = false,
            results = list.filter { e ->
                (!mine || profile.allows(e)) &&
                (f == BodyFilter.ALL || e.bodyParts.any { it in f.parts } || (f == BodyFilter.CARDIO && e.category.name == "CARDIO")) &&
                    (eq == null || eq in e.equipment) &&
                    (needle.isEmpty() || e.name.lowercase().contains(needle) || e.targetMuscles.any { it.lowercase().contains(needle) })
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    fun onQuery(q: String) { query.value = q }
    fun toggleMine() { myOnly.value = !state.value.myEquipmentOnly }
    fun onFilter(f: BodyFilter) { filter.value = f }
    fun onEquipment(e: String?) { equipment.value = if (equipment.value == e) null else e }

    fun add(exercise: Exercise, then: () -> Unit) = viewModelScope.launch {
        manager.addExercise(exercise)
        then()
    }
}

data class DetailUiState(
    val exercise: Exercise? = null,
    val target: OverloadTarget? = null,
    val records: List<PersonalRecord> = emptyList(),
    val workoutActive: Boolean = false,
)

@HiltViewModel
class ExerciseDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: ExerciseRepository,
    private val workouts: WorkoutRepository,
    private val manager: WorkoutSessionManager,
) : ViewModel() {
    private val id = savedState.toRoute<ExerciseDetailRoute>().exerciseId
    private val _state = MutableStateFlow(DetailUiState())
    val state: StateFlow<DetailUiState> = _state

    init {
        viewModelScope.launch {
            val e = repo.byId(id)
            _state.value = DetailUiState(
                exercise = e,
                target = e?.let { manager.target(it) },
                records = workouts.recordsFor(id),
                workoutActive = workouts.activeNow() != null,
            )
        }
    }

    fun addToWorkout(then: () -> Unit) = viewModelScope.launch {
        _state.value.exercise?.let { manager.addExercise(it) }
        then()
    }
}
