@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.blez.caloriestracker.feature.extras.impl.restaurant

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.blez.caloriestracker.core.designsystem.GbIcons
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
    /** Dishes Buddy estimated earlier and you logged; matched offline. */
    val learned: List<RestaurantEstimator.Dish> = emptyList(),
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
    private val learnedRepo: com.blez.caloriestracker.core.domain.repository.LearnedDishRepository,
) : ViewModel() {
    private val _ui = MutableStateFlow(RestaurantUi(mealType = handle.toRoute<RestaurantRoute>().mealType?.let { runCatching { MealType.valueOf(it) }.getOrNull() } ?: guess()))
    val ui: StateFlow<RestaurantUi> = _ui
    private val _logged = Channel<Unit>(Channel.BUFFERED)
    val logged = _logged.receiveAsFlow()

    /** Dishes the on-device model estimated this session. */
    private val aiDishes = mutableMapOf<String, RestaurantEstimator.Dish>()

    /** Queries the model couldn't estimate; not asked again automatically. */
    private val failed = mutableSetOf<String>()
    private var autoJob: kotlinx.coroutines.Job? = null

    init {
        viewModelScope.launch { _ui.update { it.copy(smartOn = users.settings.first().smartEnabled) } }
        viewModelScope.launch {
            learnedRepo.dishes.collect { l -> _ui.update { it.copy(learned = l, estimate = estimate(it.text, l)) } }
        }
    }

    fun onText(t: String) {
        _ui.update { it.copy(text = t, estimate = estimate(t), kcalOverride = null, note = null) }
        // Unknown dishes are estimated by Buddy once you stop typing (Smart on); no button needed.
        autoJob?.cancel()
        autoJob = viewModelScope.launch {
            kotlinx.coroutines.delay(1_200)
            val u = _ui.value
            if (u.smartOn && !u.asking && u.estimate.unknown.any { it !in failed }) askAi(auto = true)
        }
    }

    fun forget(d: RestaurantEstimator.Dish) = viewModelScope.launch { learnedRepo.delete(d.name); haptics.play(HapticEvent.TAP) }

    /** Saves a learned dish with a corrected kcal midpoint; the range and macros scale with it. */
    fun correct(d: RestaurantEstimator.Dish, kcal: Int) = viewModelScope.launch {
        if (kcal !in 50..1500 || d.kcalMid <= 0) return@launch
        val k = kcal.toDouble() / d.kcalMid
        learnedRepo.save(d.copy(
            kcalLow = (kcal * 0.85).roundToInt(), kcalHigh = (kcal * 1.15).roundToInt(),
            proteinG = (d.proteinG * k).roundToInt(), carbsG = (d.carbsG * k).roundToInt(), fatG = (d.fatG * k).roundToInt(),
        ))
        haptics.play(HapticEvent.SUCCESS)
    }
    fun onMeal(m: MealType) { _ui.update { it.copy(mealType = m) }; haptics.play(HapticEvent.SELECT) }
    fun onKcal(k: String) = _ui.update { it.copy(kcalOverride = k.filter(Char::isDigit).take(4)) }
    fun append(name: String) = onText(_ui.value.text.trim().let { if (it.isEmpty()) name else "$it + $name" })

    private fun estimate(t: String, learned: List<RestaurantEstimator.Dish> = _ui.value.learned): RestaurantEstimator.Estimate {
        val base = RestaurantEstimator.estimate(t, learned)
        return base.copy(items = base.items.map { i -> if (i.dish == null) i.copy(dish = aiDishes[i.query]) else i })
    }

    /** Asks the on-device model for dishes not in the table. */
    fun askAi(auto: Boolean = false) = viewModelScope.launch {
        val unknown = _ui.value.estimate.unknown.filter { !auto || it !in failed }
        if (unknown.isEmpty() || _ui.value.asking) return@launch
        _ui.update { it.copy(asking = true, note = null) }
        var missed = 0
        for (q in unknown) {
            val reply = smart.generate(
                "Estimate one typical Indian restaurant portion of \"$q\". Reply with one line only: kcal|protein g|carbs g|fat g",
                system = "You are a nutrition estimator. Answer with four numbers separated by |.", timeoutMs = 12_000,
            )
            val dish = reply?.lines()?.firstNotNullOfOrNull { RestaurantEstimator.parseModelLine(q, it) }
            if (dish != null) { aiDishes[q] = dish; failed -= q } else { missed++; failed += q }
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
        // Buddy's estimates you logged are kept, so the same dish works offline next time.
        known.mapNotNull { it.dish }.filter { it.ai }.forEach { runCatching { learnedRepo.save(it.copy(ai = false)) } }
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
                            Text(
                                when {
                                    d == null -> if (u.asking) "Buddy is estimating…" else "Not in the list"
                                    d.ai -> "${d.portion} · AI estimate"
                                    d.learned -> "${d.portion} · learned from Buddy"
                                    else -> d.portion
                                },
                                style = Gb.type.label, color = if (d?.ai == true || d?.learned == true) Gb.spec.accent else Gb.spec.textMuted,
                            )
                        }
                        Text(i.dish?.let { "${(it.kcalLow * i.count).roundToInt()}–${(it.kcalHigh * i.count).roundToInt()}" } ?: "?", style = Gb.type.bodyStrong, color = Gb.spec.text)
                    }
                }
                if (e.known.isNotEmpty()) {
                    Text("${e.kcalLow}–${e.kcalHigh} kcal", style = Gb.type.bigNumber, color = Gb.spec.text)
                    Text("${e.proteinG} g protein · ${e.carbsG} g carbs · ${e.fatG} g fat (midpoint)", style = Gb.type.label, color = Gb.spec.textMuted)
                }
                if (e.unknown.isNotEmpty()) {
                    if (u.smartOn) { if (!u.asking && u.note != null) SecondaryButton("Ask Buddy again", { vm.askAi() }, Modifier.fillMaxWidth()) }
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
        if (u.learned.isNotEmpty()) item(key = "learned") { LearnedDishes(u.learned, vm) }
    }
}

private fun fmt(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else "%.1f".format(d)

@Composable
private fun LearnedDishes(list: List<RestaurantEstimator.Dish>, vm: RestaurantViewModel) {
    var open by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<RestaurantEstimator.Dish?>(null) }
    GbCard {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { open = !open }, verticalAlignment = Alignment.CenterVertically) {
            Overline("Dishes Buddy learned (${list.size})", color = Gb.spec.textMuted)
            Box(Modifier.weight(1f))
            Text(if (open) "Hide" else "Show", style = Gb.type.label, color = Gb.spec.accent)
        }
        if (open) {
            Text("Saved when you log Buddy's estimate. Tap one to correct its calories.", style = Gb.type.label, color = Gb.spec.textMuted)
            list.forEach { d ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable(role = Role.Button) { editing = d }.padding(vertical = 6.dp)) {
                        Text(d.name, style = Gb.type.body, color = Gb.spec.text)
                        Text("${d.kcalLow}–${d.kcalHigh} kcal · ${d.portion}", style = Gb.type.label, color = Gb.spec.textMuted)
                    }
                    Icon(GbIcons.Close, null, tint = Gb.spec.textMuted,
                        modifier = Modifier.size(36.dp).clickable(role = Role.Button) { vm.forget(d) }.padding(9.dp).semantics { contentDescription = "Forget ${d.name}" })
                }
            }
        }
    }
    editing?.let { d ->
        var kcal by remember(d) { mutableStateOf(d.kcalMid.toString()) }
        AlertDialog(
            onDismissRequest = { editing = null },
            containerColor = Gb.spec.surface,
            title = { Text(d.name, color = Gb.spec.text) },
            text = { GbField(kcal, { kcal = it.filter(Char::isDigit).take(4) }, "kcal for ${d.portion}", number = true) },
            confirmButton = { TextButton({ kcal.toIntOrNull()?.let { vm.correct(d, it) }; editing = null }) { Text("Save", color = Gb.spec.accent) } },
            dismissButton = { TextButton({ editing = null }) { Text("Cancel", color = Gb.spec.textMuted) } },
        )
    }
}
