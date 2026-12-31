@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.blez.caloriestracker.feature.extras.impl.mealplan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.domain.calc.DayPlanAdjust
import com.blez.caloriestracker.core.domain.calc.GroceryList
import com.blez.caloriestracker.core.domain.calc.MealPlanFill
import com.blez.caloriestracker.core.domain.repository.MealPlanRepository
import com.blez.caloriestracker.core.domain.repository.MealRepository
import com.blez.caloriestracker.core.domain.repository.PantryRepository
import com.blez.caloriestracker.core.domain.repository.RecipeRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.GroceryItem
import com.blez.caloriestracker.core.model.MealEntry
import com.blez.caloriestracker.core.model.MealPlanSlot
import com.blez.caloriestracker.core.model.MealType
import com.blez.caloriestracker.core.model.Recipe
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.feature.extras.impl.ExtrasScreen
import com.blez.caloriestracker.feature.extras.impl.GbField
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt

data class FillUi(
    val options: MealPlanFill.Options = MealPlanFill.Options(),
    val working: Boolean = false,
    val days: List<MealPlanFill.DayPlan>? = null,
    val smart: Boolean = false,
    val failed: Boolean = false,
)

data class MealPlanUi(
    val weekStart: LocalDate = DayPlanAdjust.weekStart(LocalDate.now()),
    val slots: List<MealPlanSlot> = emptyList(),
    val recipes: Map<String, Recipe> = emptyMap(),
    val today: LocalDate = LocalDate.now(),
    val groceries: List<GroceryItem> = emptyList(),
    val checked: Set<String> = emptySet(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MealPlanViewModel @Inject constructor(
    handle: androidx.lifecycle.SavedStateHandle,
    private val plan: MealPlanRepository,
    private val recipeRepo: RecipeRepository,
    pantry: PantryRepository,
    private val meals: MealRepository,
    private val users: UserRepository,
    private val time: TimeProvider,
    private val haptics: HapticEngine,
    private val autoFill: com.blez.caloriestracker.core.domain.usecase.AutoFillWeek,
) : ViewModel() {
    /** "Plan my week": options → working → preview. Null when closed. */
    val fill = MutableStateFlow<FillUi?>(null)

    fun openFill() { fill.value = FillUi() }
    fun closeFill() { fill.value = null }
    fun setFillOptions(o: MealPlanFill.Options) = fill.value?.let { fill.value = it.copy(options = o) }

    fun planWeek() = viewModelScope.launch {
        val f = fill.value ?: return@launch
        fill.value = f.copy(working = true)
        val p = runCatching { autoFill(week.value, f.options, time.today()) }.getOrNull()
        fill.value = fill.value?.copy(working = false, days = p?.days, smart = p?.smart == true, failed = p == null)
        haptics.play(HapticEvent.SUCCESS)
    }

    fun cycleServings(slot: MealPlanSlot) = viewModelScope.launch {
        val steps = listOf(0.5, 1.0, 1.5, 2.0, 3.0)
        val next = steps.firstOrNull { it > slot.servings + 0.01 } ?: steps.first()
        plan.remove(slot.id)
        plan.add(LocalDate.ofEpochDay(slot.epochDay), slot.mealType, slot.recipeId, next)
    }

    /** Next shortlisted recipe for that slot; servings keep the slot near the same kcal, then the day is refitted. */
    fun swap(day: Int, pick: Int) {
        val f = fill.value ?: return
        val days = f.days?.toMutableList() ?: return
        val d = days[day]
        val p = d.picks[pick]
        val alts = p.alternatives
        if (alts.size < 2) return
        val next = alts[(alts.indexOfFirst { it.id == p.recipe.id } + 1) % alts.size]
        val swapped = d.picks.toMutableList().also { it[pick] = p.copy(recipe = next, servings = MealPlanFill.servingsFor(next, p.kcal.coerceAtLeast(150.0))) }
        days[day] = d.copy(picks = MealPlanFill.fitDay(swapped, d.targetKcal, d.existingKcal))
        fill.value = f.copy(days = days)
        haptics.play(HapticEvent.TICK)
    }

    fun dropPick(day: Int, pick: Int) {
        val f = fill.value ?: return
        val days = f.days?.toMutableList() ?: return
        days[day] = days[day].copy(picks = days[day].picks.filterIndexed { i, _ -> i != pick })
        fill.value = f.copy(days = days)
    }

    /** Saves the preview into empty slots only (slots you planned yourself are never touched). */
    fun applyFill() = viewModelScope.launch {
        val days = fill.value?.days ?: return@launch
        val taken = plan.week(week.value).first().map { it.epochDay to it.mealType }.toSet()
        days.flatMap { it.picks }.filter { (it.date.toEpochDay() to it.mealType) !in taken }
            .forEach { plan.add(it.date, it.mealType, it.recipe.id, it.servings) }
        fill.value = null
        haptics.play(HapticEvent.SUCCESS)
    }

    private val week = MutableStateFlow(handle.get<Long>("weekStart")?.let { LocalDate.ofEpochDay(it) } ?: DayPlanAdjust.weekStart(time.today()))
    private val checked = MutableStateFlow(emptySet<String>())
    private val all = flow { emit(recipeRepo.all()) }

    val ui: StateFlow<MealPlanUi> = combine(week, week.flatMapLatest { plan.week(it) }, all, pantry.items, checked) { w, slots, recipes, items, c ->
        val byId = recipes.associateBy { it.id }
        MealPlanUi(w, slots, byId, time.today(), GroceryList.build(slots, byId, items), c)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MealPlanUi())

    /** Recipes that fit your diet, for the picker. */
    val choices: StateFlow<List<Recipe>> = combine(all, users.profile) { r, p ->
        val diet = p?.diet
        r.filter { diet == null || it.fits(diet) }.sortedBy { it.name }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun shiftWeek(by: Long) { week.value = week.value.plusWeeks(by); haptics.play(HapticEvent.TICK) }

    fun add(date: LocalDate, type: MealType, recipeId: String) = viewModelScope.launch { plan.add(date, type, recipeId); haptics.play(HapticEvent.SUCCESS) }
    fun remove(id: Long) = viewModelScope.launch { plan.remove(id); haptics.play(HapticEvent.TAP) }
    fun clearWeek() = viewModelScope.launch { plan.clearWeek(week.value); haptics.play(HapticEvent.WARNING) }

    /** Repeats this week's plan next week (meal prep friendly). */
    fun copyToNextWeek() = viewModelScope.launch {
        val w = week.value
        plan.week(w).first().forEach { s -> plan.add(LocalDate.ofEpochDay(s.epochDay).plusWeeks(1), s.mealType, s.recipeId, s.servings) }
        haptics.play(HapticEvent.SUCCESS)
        shiftWeek(1)
    }

    /** Logs a planned meal as eaten today. */
    fun logNow(slot: MealPlanSlot) = viewModelScope.launch {
        val r = ui.value.recipes[slot.recipeId] ?: return@launch
        meals.add(listOf(MealEntry(
            date = time.today(), mealType = slot.mealType, foodId = r.logId, foodName = r.name, portions = slot.servings,
            kcal = r.kcal * slot.servings, proteinG = r.proteinG * slot.servings, carbsG = r.carbsG * slot.servings, fatG = r.fatG * slot.servings,
            loggedAtEpochMs = time.nowMs(),
        )))
        haptics.play(HapticEvent.SUCCESS)
    }

    fun toggleChecked(key: String) { checked.value = if (key in checked.value) checked.value - key else checked.value + key }
}

@Composable
internal fun MealPlannerScreen(vm: MealPlanViewModel, onBack: () -> Unit, onRecipe: (String) -> Unit, onGrocery: (Long) -> Unit) {
    val u by vm.ui.collectAsStateWithLifecycle()
    val choices by vm.choices.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf<Pair<LocalDate, MealType>?>(null) }
    var logged by remember { mutableStateOf<Long?>(null) }
    ExtrasScreen("Meal planner", onBack) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArrowButton(left = true) { vm.shiftWeek(-1) }
                Text(weekLabel(u.weekStart), style = Gb.type.title, color = Gb.spec.text, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                ArrowButton(left = false) { vm.shiftWeek(1) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Plan my week", vm::openFill, Modifier.weight(1f))
                PrimaryButton("Grocery list (${u.groceries.count { !it.inPantry }})", { onGrocery(u.weekStart.toEpochDay()) }, Modifier.weight(1f), enabled = u.slots.isNotEmpty())
            }
        }
        (0..6L).forEach { i ->
            val date = u.weekStart.plusDays(i)
            val daySlots = u.slots.filter { it.epochDay == date.toEpochDay() }
            item(key = "day-$date") {
                GbCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Overline(date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " · ${date.dayOfMonth}" + if (date == u.today) " · today" else "",
                            color = if (date == u.today) Gb.spec.accent else Gb.spec.textMuted)
                        Box(Modifier.weight(1f))
                        val kcal = daySlots.sumOf { s -> (u.recipes[s.recipeId]?.kcal ?: 0) * s.servings }.roundToInt()
                        if (kcal > 0) Text("$kcal kcal", style = Gb.type.label, color = Gb.spec.textMuted)
                    }
                    MealType.entries.forEach { type ->
                        val here = daySlots.filter { it.mealType == type }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(type.label, style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.padding(end = 8.dp).size(width = 64.dp, height = 20.dp))
                            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                here.forEach { s ->
                                    val r = u.recipes[s.recipeId]
                                    SlotChip(r?.name ?: "Recipe", s.servings, onServings = { vm.cycleServings(s) }, onOpen = { onRecipe(s.recipeId) }, onRemove = { vm.remove(s.id) },
                                        onLog = if (date == u.today) ({ vm.logNow(s); logged = s.id }) else null, logged = logged == s.id)
                                }
                                Box(
                                    Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(Gb.spec.surfaceHigh)
                                        .clickable(role = Role.Button) { picking = date to type }
                                        .semantics { contentDescription = "Add ${type.label} on ${date.dayOfWeek}" },
                                    contentAlignment = Alignment.Center,
                                ) { Icon(GbIcons.Plus, null, tint = Gb.spec.accent, modifier = Modifier.size(18.dp)) }
                            }
                        }
                    }
                }
            }
        }
        if (u.slots.isNotEmpty()) item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Repeat next week", vm::copyToNextWeek, Modifier.weight(1f))
                SecondaryButton("Clear week", vm::clearWeek, Modifier.weight(1f))
            }
        }
    }
    val f by vm.fill.collectAsStateWithLifecycle()
    f?.let { PlanWeekDialog(it, vm) }
    picking?.let { (date, type) ->
        RecipePicker(choices, type, onPick = { vm.add(date, type, it.id); picking = null }, onDismiss = { picking = null })
    }
}

@Composable
private fun ArrowButton(left: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Gb.spec.surface).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (left) "Previous week" else "Next week" },
        contentAlignment = Alignment.Center,
    ) { Icon(GbIcons.Back, null, tint = Gb.spec.text, modifier = if (left) Modifier else Modifier.rotate(180f)) }
}

@Composable
private fun SlotChip(name: String, servings: Double, onServings: () -> Unit, onOpen: () -> Unit, onRemove: () -> Unit, onLog: (() -> Unit)?, logged: Boolean) {
    Row(Modifier.clip(RoundedCornerShape(10.dp)).background(Gb.spec.surfaceHigh).heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = Gb.type.label, color = Gb.spec.text, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickable(role = Role.Button, onClick = onOpen).padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp))
        // Servings: tap to cycle ½ → 1 → 1½ → 2 → 3.
        Text("×" + fmtServ(servings), style = Gb.type.label, color = if (servings != 1.0) Gb.spec.accent else Gb.spec.textMuted,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button, onClick = onServings).padding(horizontal = 6.dp, vertical = 6.dp)
                .semantics { contentDescription = "$name servings ${fmtServ(servings)}, tap to change" })
        if (onLog != null) Icon(GbIcons.Check, null, tint = if (logged) Gb.spec.accent else Gb.spec.textMuted,
            modifier = Modifier.size(28.dp).clickable(enabled = !logged, role = Role.Button, onClick = onLog).padding(6.dp).semantics { contentDescription = "Log $name now" })
        Icon(GbIcons.Close, null, tint = Gb.spec.textMuted,
            modifier = Modifier.size(28.dp).clickable(role = Role.Button, onClick = onRemove).padding(7.dp).semantics { contentDescription = "Remove $name" })
    }
}

@Composable
private fun RecipePicker(recipes: List<Recipe>, type: MealType, onPick: (Recipe) -> Unit, onDismiss: () -> Unit) {
    var q by remember { mutableStateOf("") }
    var fitsMeal by remember { mutableStateOf(true) }
    val shown = recipes.filter { r ->
        (q.isBlank() || r.name.contains(q, true) || r.ingredients.any { it.text.contains(q, true) }) &&
            (!fitsMeal || r.mealTypes.isEmpty() || type in r.mealTypes)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Gb.spec.surface,
        title = { Text("Add to ${type.label.lowercase()}", color = Gb.spec.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GbField(q, { q = it }, "Search recipes")
                ChoiceChip("Suits ${type.label.lowercase()}", fitsMeal, { fitsMeal = !fitsMeal })
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(shown.size) { i ->
                        val r = shown[i]
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onPick(r) }.padding(vertical = 8.dp, horizontal = 4.dp)) {
                            Text(r.name, style = Gb.type.body, color = Gb.spec.text)
                            Text("${r.kcal} kcal · ${r.proteinG} g protein · ${r.totalMin} min", style = Gb.type.label, color = Gb.spec.textMuted)
                        }
                    }
                    if (shown.isEmpty()) item { Text("No recipes match.", style = Gb.type.body, color = Gb.spec.textMuted) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onDismiss) { Text("Close", color = Gb.spec.textMuted) } },
    )
}

@Composable
internal fun GroceryScreen(vm: MealPlanViewModel, onBack: () -> Unit) {
    val u by vm.ui.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    ExtrasScreen("Grocery list", onBack) {
        item { Text(weekLabel(u.weekStart) + " · ${u.slots.size} planned meals", style = Gb.type.body, color = Gb.spec.textMuted) }
        if (u.groceries.any { !it.inPantry }) item {
            val text = GroceryList.shareText("Groceries · " + weekLabel(u.weekStart), u.groceries, u.checked)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("WhatsApp", {
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text)
                    val wa = android.content.Intent(send).setPackage("com.whatsapp")
                    runCatching { context.startActivity(wa) }.onFailure { context.startActivity(android.content.Intent.createChooser(send, "Share grocery list")) }
                }, Modifier.weight(1f))
                SecondaryButton("Share…", {
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text)
                    context.startActivity(android.content.Intent.createChooser(send, "Share grocery list"))
                }, Modifier.weight(1f))
            }
        }
        if (u.groceries.any { !it.inPantry }) item { Text("Sorted in store order. Ticked items are left out of the message.", style = Gb.type.label, color = Gb.spec.textMuted) }
        if (u.groceries.isEmpty()) item { GbCard { Text("Plan some meals first and their ingredients show up here.", style = Gb.type.body, color = Gb.spec.textMuted) } }
        u.groceries.filter { !it.inPantry }.groupBy { it.aisle }.entries.sortedBy { GroceryList.aisleRank(it.key) }.forEach { (aisle, list) ->
            item(key = "aisle-$aisle") {
                GbCard {
                    Overline(aisle)
                    list.forEach { g ->
                        val done = g.key in u.checked
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Checkbox) { vm.toggleChecked(g.key) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(if (done) Gb.spec.accent else Gb.spec.surfaceHigh), contentAlignment = Alignment.Center) {
                                if (done) Icon(GbIcons.Check, null, tint = Gb.spec.onAccent, modifier = Modifier.size(16.dp))
                            }
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(g.name, style = Gb.type.body, color = if (done) Gb.spec.textMuted else Gb.spec.text, textDecoration = if (done) TextDecoration.LineThrough else null)
                                Text(g.recipes.joinToString(", "), style = Gb.type.label, color = Gb.spec.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
        val have = u.groceries.filter { it.inPantry }
        if (have.isNotEmpty()) item {
            GbCard {
                Overline("Already in your pantry", color = Gb.spec.textMuted)
                Text(have.joinToString(", ") { it.name }, style = Gb.type.body, color = Gb.spec.textMuted)
            }
        }
    }
}

private fun weekLabel(start: LocalDate): String {
    val end = start.plusDays(6)
    val m = { d: LocalDate -> d.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) }
    return if (start.month == end.month) "${start.dayOfMonth}–${end.dayOfMonth} ${m(end)}" else "${start.dayOfMonth} ${m(start)} – ${end.dayOfMonth} ${m(end)}"
}

@Composable
private fun PlanWeekDialog(f: FillUi, vm: MealPlanViewModel) {
    val days = f.days
    AlertDialog(
        onDismissRequest = vm::closeFill,
        containerColor = Gb.spec.surface,
        title = { Text(if (days == null) "Plan my week" else "Your week" + if (f.smart) " · picked by Buddy" else "", color = Gb.spec.text) },
        text = {
            if (days == null) FillOptions(f, vm)
            else LazyColumn(Modifier.heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (days.all { it.picks.isEmpty() }) item {
                    Text("No recipes fit these options. Try allowing more time or more meals.", style = Gb.type.body, color = Gb.spec.textMuted)
                }
                items(days.size) { di ->
                    val d = days[di]
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val off = d.totalKcal - d.targetKcal
                        Text(
                            d.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " · ${d.totalKcal} / ${d.targetKcal} kcal" + if (d.training) " · training" else "",
                            style = Gb.type.label, color = if (kotlin.math.abs(off) <= d.targetKcal * 0.1) Gb.spec.accent else Gb.spec.textMuted,
                        )
                        d.picks.forEachIndexed { pi, p ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(p.recipe.name + if (p.servings != 1.0) " × ${fmtServ(p.servings)}" else "", style = Gb.type.body, color = Gb.spec.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${p.mealType.label} · ${p.kcal.roundToInt()} kcal · ${p.proteinG.roundToInt()} g protein", style = Gb.type.label, color = Gb.spec.textMuted)
                                }
                                if (p.alternatives.size > 1) TextButton({ vm.swap(di, pi) }) { Text("Swap", color = Gb.spec.accent) }
                                Icon(GbIcons.Close, null, tint = Gb.spec.textMuted,
                                    modifier = Modifier.size(32.dp).clickable(role = Role.Button) { vm.dropPick(di, pi) }.padding(8.dp).semantics { contentDescription = "Remove ${p.recipe.name}" })
                            }
                        }
                        if (d.picks.isEmpty()) Text("Nothing fits; left empty.", style = Gb.type.label, color = Gb.spec.textMuted)
                    }
                }
            }
        },
        confirmButton = {
            when {
                days != null -> TextButton(vm::applyFill, enabled = days.any { it.picks.isNotEmpty() }) { Text("Fill", color = Gb.spec.accent) }
                f.working -> Text("Buddy is planning…", style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.padding(12.dp))
                else -> TextButton(vm::planWeek, enabled = f.options.days.isNotEmpty() && f.options.meals.isNotEmpty()) { Text("Plan", color = Gb.spec.accent) }
            }
        },
        dismissButton = { TextButton(vm::closeFill) { Text("Cancel", color = Gb.spec.textMuted) } },
    )
}

@Composable
private fun FillOptions(f: FillUi, vm: MealPlanViewModel) {
    val o = f.options
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Fills only the empty slots. You see the week before anything is saved.", style = Gb.type.label, color = Gb.spec.textMuted)
        Overline("Days")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { i, l ->
                ChoiceChip(l, i in o.days, { vm.setFillOptions(o.copy(days = if (i in o.days) o.days - i else o.days + i)) })
            }
        }
        Overline("Meals")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            MealType.entries.forEach { m ->
                ChoiceChip(m.label, m in o.meals, { vm.setFillOptions(o.copy(meals = if (m in o.meals) o.meals - m else o.meals + m)) })
            }
        }
        Overline("Cooking time")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf<Int?>(null, 20, 30, 45).forEach { t ->
                ChoiceChip(t?.let { "≤ $it min" } ?: "Any", o.maxMinutes == t, { vm.setFillOptions(o.copy(maxMinutes = t)) })
            }
        }
        Overline("Diet")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ChoiceChip("My diet", o.diet == null, { vm.setFillOptions(o.copy(diet = null)) })
            listOf(com.blez.caloriestracker.core.model.DietPreference.VEG, com.blez.caloriestracker.core.model.DietPreference.EGGETARIAN, com.blez.caloriestracker.core.model.DietPreference.NON_VEG).forEach { d ->
                ChoiceChip(d.label, o.diet == d, { vm.setFillOptions(o.copy(diet = d)) })
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ChoiceChip("Use up my pantry", o.usePantry, { vm.setFillOptions(o.copy(usePantry = !o.usePantry)) })
            ChoiceChip("High protein", o.highProtein, { vm.setFillOptions(o.copy(highProtein = !o.highProtein)) })
        }
        if (f.failed) Text("Couldn't plan the week. Try again.", style = Gb.type.label, color = Gb.spec.danger)
    }
}

private fun fmtServ(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else v.toString()
