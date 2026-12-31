package com.blez.caloriestracker.feature.extras.impl.health

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.domain.repository.HealthSync
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.HealthSnapshot
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.feature.extras.impl.ExtrasScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

data class HealthUi(
    val available: Boolean = false,
    val enabled: Boolean = false,
    val granted: Int = 0,
    val total: Int = 0,
    val snapshot: HealthSnapshot = HealthSnapshot(),
    val syncing: Boolean = false,
    val message: String? = null,
)

@HiltViewModel
class HealthViewModel @Inject constructor(
    private val health: HealthSync,
    private val users: UserRepository,
    private val haptics: HapticEngine,
) : ViewModel() {
    private val granted = MutableStateFlow(emptySet<String>())
    private val status = MutableStateFlow(false to (null as String?))
    val permissions: Set<String> get() = health.permissions

    val ui: StateFlow<HealthUi> = combine(users.settings.map { it.healthConnect }, granted, health.snapshot, status) { on, g, snap, st ->
        HealthUi(health.available(), on, g.count { it in health.permissions }, health.permissions.size, snap, st.first, st.second)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HealthUi(available = health.available()))

    fun refresh() = viewModelScope.launch { granted.value = health.granted() }

    fun onPermissions(result: Set<String>) = viewModelScope.launch {
        granted.value = health.granted()
        if (result.isNotEmpty()) { users.updateSettings { it.copy(healthConnect = true) }; sync() }
    }

    fun setEnabled(on: Boolean) = viewModelScope.launch {
        users.updateSettings { it.copy(healthConnect = on) }
        haptics.play(HapticEvent.SELECT)
        if (on) sync()
    }

    fun sync() = viewModelScope.launch {
        status.value = true to null
        val err = health.sync()
        status.value = false to (err ?: "Synced.")
        if (err == null) haptics.play(HapticEvent.SUCCESS)
    }
}

@Composable
internal fun HealthScreen(vm: HealthViewModel, onBack: () -> Unit) {
    val u by vm.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { vm.onPermissions(it) }
    LaunchedEffect(Unit) { vm.refresh() }
    ExtrasScreen("Health Connect", onBack) {
        item {
            GbCard {
                Text("Share data with your watch and other health apps", style = Gb.type.title, color = Gb.spec.text)
                Text("Reads steps, active calories, sleep, weight, heart rate and workouts. Writes your meals, water and workouts. Everything stays on your phone.", style = Gb.type.body, color = Gb.spec.textMuted)
                if (!u.available) {
                    Text("Health Connect isn't installed or needs an update.", style = Gb.type.body, color = Gb.spec.warning)
                    PrimaryButton("Get Health Connect", {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.healthdata")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }.onFailure {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    })
                    SecondaryButton("I've installed it", { vm.refresh() }, Modifier.fillMaxWidth())
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Sync", style = Gb.type.bodyStrong, color = Gb.spec.text)
                            Text("${u.granted} of ${u.total} permissions allowed", style = Gb.type.label, color = Gb.spec.textMuted)
                        }
                        Switch(u.enabled, { on -> if (on && u.granted == 0) ask.launch(vm.permissions) else vm.setEnabled(on) },
                            colors = SwitchDefaults.colors(checkedTrackColor = Gb.spec.accent, checkedThumbColor = Gb.spec.onAccent))
                    }
                    if (u.granted < u.total) PrimaryButton(if (u.granted == 0) "Connect" else "Choose permissions", { ask.launch(vm.permissions) })
                    if (u.enabled && u.granted > 0) SecondaryButton(if (u.syncing) "Syncing…" else "Sync now", { if (!u.syncing) vm.sync() }, Modifier.fillMaxWidth())
                    u.message?.let { Text(it, style = Gb.type.label, color = Gb.spec.textMuted) }
                }
            }
        }
        if (u.enabled && u.snapshot.lastSyncMs != null) item {
            GbCard {
                Overline("Today from Health Connect")
                val s = u.snapshot
                Stat("Steps", s.steps?.let { "%,d".format(it) })
                Stat("Active calories", s.activeKcal?.let { "$it kcal" })
                Stat("Sleep last night", s.sleepHours?.let { "%.1f h".format(it) })
                Stat("Latest weight", s.weightKg?.let { "${(it * 10).roundToInt() / 10.0} kg" })
                Stat("Average heart rate", s.avgHeartRate?.let { "$it bpm" })
                Stat("Workouts from other apps", s.otherWorkouts?.toString())
                Text("Active calories count toward your ring when they're more than your logged workouts. Sleep fills in the readiness check, and weigh-ins from a smart scale fill missing days.", style = Gb.type.label, color = Gb.spec.textMuted)
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String?) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = Gb.type.body, color = Gb.spec.textMuted, modifier = Modifier.weight(1f))
        Text(value ?: "—", style = Gb.type.bodyStrong, color = Gb.spec.text)
    }
}
