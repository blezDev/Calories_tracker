package com.blez.caloriestracker.feature.alarms.impl

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.blez.caloriestracker.core.common.AppInitializer
import com.blez.caloriestracker.core.common.ApplicationScope
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.Alarm
import com.blez.caloriestracker.core.model.AlarmData
import com.blez.caloriestracker.core.model.AlarmType
import com.blez.caloriestracker.core.model.AppSettings
import com.blez.caloriestracker.feature.alarms.api.AlarmEditRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** What the phone allows; each missing one gets a fix-it row. */
data class AlarmPermissions(
    val notifications: Boolean = true,
    val exact: Boolean = true,
    val fullScreen: Boolean = true,
    val battery: Boolean = true,
)

data class AlarmsUiState(
    val data: AlarmData = AlarmData(),
    val settings: AppSettings = AppSettings(),
    val perms: AlarmPermissions = AlarmPermissions(),
    val loaded: Boolean = false,
)

@HiltViewModel
class AlarmsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: AlarmStore,
    private val scheduler: AlarmScheduler,
    private val users: UserRepository,
    private val haptics: HapticEngine,
) : ViewModel() {
    private val perms = MutableStateFlow(AlarmPermissions())

    val state: StateFlow<AlarmsUiState> = combine(store.data, users.settings, perms) { d, s, p -> AlarmsUiState(d, s, p, loaded = true) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlarmsUiState())

    fun refreshPermissions() {
        val nm = context.getSystemService(NotificationManager::class.java)
        perms.value = AlarmPermissions(
            notifications = nm.areNotificationsEnabled(),
            exact = scheduler.canExact(),
            fullScreen = Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent(),
            battery = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName),
        )
    }

    fun toggle(a: Alarm, on: Boolean) = viewModelScope.launch {
        val next = a.copy(enabled = on)
        store.update { d -> d.copy(alarms = d.alarms.map { if (it.id == a.id) next else it }) }
        scheduler.schedule(next)
        haptics.play(HapticEvent.SELECT)
    }

    /** One tap: an alarm at the wake time from onboarding, weekdays. */
    fun addDefault() = viewModelScope.launch {
        val s = users.settings.first()
        val a = Alarm(id = System.currentTimeMillis(), hour = s.wakeMinute / 60, minute = s.wakeMinute % 60, days = (1..5).toSet(), label = "Wake up")
        store.update { it.copy(alarms = it.alarms + a, offeredDefault = true) }
        scheduler.schedule(a)
    }

    fun skipDefault() = viewModelScope.launch { store.update { it.copy(offeredDefault = true) } }

    fun goingToBed() = viewModelScope.launch {
        store.update { it.copy(bedMs = System.currentTimeMillis()) }
        haptics.play(HapticEvent.SUCCESS)
    }

    fun togglePacked(item: String) = viewModelScope.launch {
        val key = LocalDate.now().toString()
        store.update { d ->
            val cur = d.bagPacked[key].orEmpty()
            d.copy(bagPacked = mapOf(key to if (item in cur) cur - item else cur + item))
        }
    }

    fun addBagItem(item: String) = viewModelScope.launch {
        val t = item.trim()
        if (t.isNotEmpty()) store.update { d -> if (t in d.bag) d else d.copy(bag = d.bag + t) }
    }

    fun removeBagItem(item: String) = viewModelScope.launch { store.update { d -> d.copy(bag = d.bag - item) } }
}

@HiltViewModel
class AlarmEditViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val store: AlarmStore,
    private val scheduler: AlarmScheduler,
    users: UserRepository,
) : ViewModel() {
    private val route = savedState.toRoute<AlarmEditRoute>()
    val isNew = route.id == 0L
    val draft = MutableStateFlow(
        store.data.value.alarms.firstOrNull { it.id == route.id }
            ?: Alarm(
                id = System.currentTimeMillis(),
                type = runCatching { AlarmType.valueOf(route.type) }.getOrDefault(AlarmType.WAKE),
            ).let { a ->
                when (a.type) {
                    AlarmType.WORKOUT -> a.copy(hour = 18, minute = 0, days = setOf(1, 3, 5), label = "Gym time")
                    AlarmType.MEAL -> a.copy(hour = 13, minute = 0, days = (1..7).toSet(), label = "Lunch")
                    AlarmType.WAKE -> a.copy(days = (1..5).toSet(), label = "Wake up")
                }
            },
    )
    val use24: StateFlow<Boolean> = combine(users.settings, MutableStateFlow(Unit)) { s, _ -> s.use24Hour }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun edit(transform: (Alarm) -> Alarm) = draft.update(transform)

    fun save(then: () -> Unit) = viewModelScope.launch {
        val a = draft.value.copy(enabled = true)
        store.update { d -> d.copy(alarms = d.alarms.filter { it.id != a.id } + a) }
        scheduler.schedule(a)
        then()
    }

    fun delete(then: () -> Unit) = viewModelScope.launch {
        val id = draft.value.id
        scheduler.cancel(id)
        store.update { d -> d.copy(alarms = d.alarms.filter { it.id != id }) }
        then()
    }
}

/** Re-plans every alarm when the app starts (covers updates and missed boots). */
@Singleton
class AlarmsInitializer @Inject constructor(
    private val scheduler: AlarmScheduler,
    @ApplicationScope private val scope: CoroutineScope,
) : AppInitializer {
    override fun onAppStart() { scope.launch { scheduler.rescheduleAll() } }
}
