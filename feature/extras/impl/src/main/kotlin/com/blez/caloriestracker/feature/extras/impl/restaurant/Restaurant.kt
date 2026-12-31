@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.blez.caloriestracker.feature.extras.impl.restaurant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.domain.calc.RestaurantEstimator
import com.blez.caloriestracker.core.domain.repository.MealRepository
import com.blez.caloriestracker.core.domain.repository.SmartAssistant
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.MealEntry
import com.blez.caloriestracker.core.model.MealType
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.feature.extras.api.RestaurantRoute
import com.blez.caloriestracker.feature.extras.impl.ExtrasScreen
import com.blez.caloriestracker.feature.extras.impl.GbField
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

data class RestaurantUi(
    val text: String = "",
    val mealType: MealType = MealType.LUNCH,
    val estimate: RestaurantEstimator.Estimate = RestaurantEstimator.Estimate(emptyList()),
    /** Edited kcal to log; null = the midpoint. */
    val kcalOverride: String? = null,
    val smartOn: Boolean = false,
    val asking: Boolean = false,
    val note: String? = null,
) {
    val kcalToLog: Int get() = kcalOverride?.toIntOrNull() ?: estimate.kcalMid
}

@HiltViewModel
class RestaurantViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val meals: MealRepository,
    private val users: UserRepository,
    private val smart: SmartAssistant,
    private val time: TimeProvider,
    private val haptics: HapticEngine,
) : ViewModel() {
    private val _ui = MutableStateFlow(RestaurantUi(mealType = handle.toRoute<RestaurantRoute>().mealType?.let { runCatching { MealType.valueOf(it) }.getOrNull() } ?: guess()))
    val ui: StateFlow<RestaurantUi> = _ui
    private val _logged = Channel<Unit>(Channel.BUFFERED)
    val logged = _logged.receiveAsFlow()

    /** Dishes the on-device model estimated this session. */
    private val aiDishes = mutableMapOf<String, RestaurantEstimator.Dish>()

    init { viewModelScope.launch { _ui.update { it.copy(smartOn = users.settings.first().smartEnabled) } } }

    fun onText(t: String) = _ui.update { it.copy(text = t, estimate = estimate(t), kcalOverride = null, note = null) }
    fun onMeal(m: MealType) { _ui.update { it.copy(mealType = m) }; haptics.play(HapticEvent.SELECT) }
    fun onKcal(k: String) = _ui.update { it.copy(kcalOverride = k.filter(Char::isDigit).take(4)) }
    fun append(name: String) = onText(_ui.value.text.trim().let { if (it.isEmpty()) name else "$it + $name" })

    private fun estimate(t: String): RestaurantEstimator.Estimate {
        val base = RestaurantEstimator.estimate(t)
        return base.copy(items = base.items.map { i -> if (i.dish == null) i.copy(dish = aiDishes[i.query]) else i })
    }

    /** Asks the on-device model for dishes not in the table. */
    fun askAi() = viewModelScope.launch {
        val unknown = _ui.value.estimate.unknown
        if (unknown.isEmpty()) return@launch
        _ui.update { it.copy(asking = true, note = null) }
        var missed = 0
        for (q in unknown) {
            val reply = smart.generate(
                "Estimate one typical Indian restaurant portion of \"$q\". Reply with one line only: kcal|protein g|carbs g|fat g",
                system = "You are a nutrition estimator. Answer with four numbers separated by |.", timeoutMs = 12_000,
            )
            val dish = reply?.lines()?.firstNotNullOfOrNull { RestaurantEstimator.parseModelLine(q, it) }
            if (dish != null) aiDishes[q] = dish else missed++
        }
        _ui.update { it.copy(asking = false, estimate = estimate(it.text), note = if (missed > 0) "Buddy couldn't estimate $missed dish${if (missed > 1) "es" else ""}. Pick the closest one from the list or log it from the thali." else null) }
    }

    fun log() = viewModelScope.launch {
        val u = _ui.value
        val known = u.estimate.known
        if (known.isEmpty()) return@launch
        // The edited total scales every dish the same way.
        val scale = if (u.estimate.kcalMid > 0) u.kcalToLog.toDouble() / u.estimate.kcalMid else 1.0
        val now = time.nowMs()
        meals.add(known.map { i ->
            val d = i.dish!!
            MealEntry(
                date = time.today(), mealType = u.mealType,
                foodId = -(("rest:" + d.name).hashCode().toLong() and 0x7fffffffL) - 1,
                foodName = "${d.name} (restaurant)", portions = i.count,
                kcal = d.kcalMid * i.count * scale, proteinG = d.proteinG * i.count * scale,
                carbsG = d.carbsG * i.count * scale, fatG = d.fatG * i.count * scale, loggedAtEpochMs = now,
            )
        })
        haptics.play(HapticEvent.SUCCESS)
        _logged.send(Unit)
    }

    private fun guess(): MealType = when (time.now().hour) {
        in 4..10 -> MealType.BREAKFAST
        in 11..15 -> MealType.LUNCH
        in 19..23 -> MealType.DINNER
        else -> MealType.SNACK
    }
}

private val popular = listOf("Butter chicken", "Dal makhani", "Butter naan", "Tandoori roti", "Chicken biryani", "Paneer tikka", "Masala dosa", "Chole", "Jeera rice", "Raita", "Sweet lassi", "Pizza slice")

@Composable
internal fun RestaurantScreen(vm: RestaurantViewModel, onBack: () -> Unit) {
    val u by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.logged.collect { onBack() } }
    ExtrasScreen("Eating out", onBack) {
        item {
            GbCard {
                Text("What did you order?", style = Gb.type.title, color = Gb.spec.text)
                GbField(u.text, vm::onText, "e.g. butter chicken + 2 butter naan", singleLine = false)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    popular.forEach { ChoiceChip(it, false, { vm.append(it.lowercase()) }) }
                }
            }
        }
        val e = u.estimate
        if (e.items.isNotEmpty()) item {
            GbCard {
                Overline("Estimate")
                e.items.forEach { i ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            val d = i.dish
                            Text(if (d != null) "${fmt(i.count)} × ${d.name}" else "${fmt(i.count)} × ${i.query}", style = Gb.type.body, color = if (d != null) Gb.spec.text else Gb.spec.textMuted)
                            Text(d?.portion ?: "Not in the list", style = Gb.type.label, color = Gb.spec.textMuted)
                        }
                        Text(i.dish?.let { "${(it.kcalLow * i.count).roundToInt()}–${(it.kcalHigh * i.count).roundToInt()}" } ?: "?", style = Gb.type.bodyStrong, color = Gb.spec.text)
                    }
                }
                if (e.known.isNotEmpty()) {
                    Text("${e.kcalLow}–${e.kcalHigh} kcal", style = Gb.type.bigNumber, color = Gb.spec.text)
                    Text("${e.proteinG} g protein · ${e.carbsG} g carbs · ${e.fatG} g fat (midpoint)", style = Gb.type.label, color = Gb.spec.textMuted)
                }
                if (e.unknown.isNotEmpty()) {
                    if (u.smartOn) SecondaryButton(if (u.asking) "Buddy is estimating…" else "Ask Buddy to estimate ${e.unknown.size} more", { if (!u.asking) vm.askAi() }, Modifier.fillMaxWidth())
                    else Text("Unknown dishes aren't counted. Turn on Smart suggestions in Settings to let Buddy estimate them, or pick the closest dish.", style = Gb.type.label, color = Gb.spec.textMuted)
                }
                u.note?.let { Text(it, style = Gb.type.label, color = Gb.spec.warning) }
            }
        }
        if (e.swaps.isNotEmpty()) item {
            GbCard {
                Overline("Lighter next time")
                e.swaps.forEach { Text("• $it", style = Gb.type.body, color = Gb.spec.text) }
            }
        }
        if (e.known.isNotEmpty()) item {
            GbCard {
                Overline("Log it")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MealType.entries.forEach { m -> ChoiceChip(m.label, u.mealType == m, { vm.onMeal(m) }) }
                }
                GbField(u.kcalOverride ?: e.kcalMid.toString(), vm::onKcal, "kcal to log (edit if you know better)", number = true)
                PrimaryButton("Log ${u.kcalToLog} kcal to ${u.mealType.label}", vm::log, enabled = u.kcalToLog > 0)
            }
        }
    }
}

private fun fmt(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else "%.1f".format(d)
