package com.blez.caloriestracker.feature.food.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.model.MealType
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.MacroRow
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
internal fun FoodLogRoute(viewModel: FoodLogViewModel, onAdd: (MealType?) -> Unit, onRecipes: () -> Unit = {}, onCook: () -> Unit = {}, onVoice: () -> Unit = {}, onOpen: (Any) -> Unit = {}) {
    val day by viewModel.day.collectAsStateWithLifecycle()
    val yesterday by viewModel.yesterday.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize().background(Gb.spec.background)) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Text("Today's food", style = Gb.type.headline, color = Gb.spec.text) }
            item {
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("Build a thali", onClick = { onAdd(null) }, modifier = Modifier.weight(1f))
                    com.blez.caloriestracker.core.ui.VoiceShortcut(onVoice)
                }
            }
            item {
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    com.blez.caloriestracker.core.ui.SecondaryButton("Recipes", onRecipes, Modifier.weight(1f))
                    com.blez.caloriestracker.core.ui.SecondaryButton("What can I cook?", onCook, Modifier.weight(1f))
                }
            }
            item { MoreTools(onOpen) }
            val d = day
            if (d != null) {
                item {
                    GbCard {
                        val t = d.targets
                        MacroRow("Calories", "${d.eaten.kcal.roundToInt()} / ${t.kcal} kcal", (d.eaten.kcal / t.kcal).toFloat(), Gb.spec.accent)
                        MacroRow("Protein", "${d.eaten.proteinG.roundToInt()} / ${t.proteinG} g", (d.eaten.proteinG / t.proteinG).toFloat(), Gb.spec.accent)
                        MacroRow("Carbs", "${d.eaten.carbsG.roundToInt()} / ${t.carbsG} g", (d.eaten.carbsG / t.carbsG).toFloat(), Gb.spec.warning)
                        MacroRow("Fat", "${d.eaten.fatG.roundToInt()} / ${t.fatG} g", (d.eaten.fatG / t.fatG).toFloat(), Gb.spec.water)
                    }
                }
                val nowType = when (java.time.LocalTime.now().hour) { in 4..10 -> MealType.BREAKFAST; in 11..15 -> MealType.LUNCH; in 16..18 -> MealType.SNACK; else -> MealType.DINNER }
                MealType.entries.forEach { type ->
                    val entries = d.meals.filter { it.mealType == type }
                    val prev = yesterday[type].orEmpty()
                    item(key = type.name) {
                        GbCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Overline(if (type == nowType) "${type.label} · now" else type.label, color = if (type == nowType) Gb.spec.accent else Gb.spec.textMuted)
                                    Text("${entries.sumOf { it.kcal }.roundToInt()} kcal", style = Gb.type.number, color = Gb.spec.text)
                                }
                                Box(
                                    Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Gb.spec.surfaceHigh)
                                        .clickable(role = Role.Button) { onAdd(type) }
                                        .semantics { contentDescription = "Add to ${type.label}" },
                                    contentAlignment = Alignment.Center,
                                ) { Icon(GbIcons.Plus, null, tint = Gb.spec.accent) }
                            }
                            if (entries.isEmpty() && prev.isNotEmpty()) {
                                Text(
                                    "↻ Same as yesterday: " + prev.joinToString(", ") { it.foodName }.let { if (it.length > 40) it.take(40) + "…" else it } + " · ${prev.sumOf { it.kcal }.roundToInt()} kcal",
                                    style = Gb.type.label, color = Gb.spec.accent, maxLines = 2,
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) {
                                        viewModel.copyYesterday(type)
                                        scope.launch {
                                            val r = snackbar.showSnackbar("Logged yesterday's ${type.label.lowercase()}", actionLabel = "Undo", withDismissAction = true)
                                            if (r == SnackbarResult.ActionPerformed) viewModel.undoCopy()
                                        }
                                    }.padding(vertical = 8.dp),
                                )
                            }
                            entries.forEach { e ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${fmt(e.portions)} × ${e.foodName}", style = Gb.type.body, color = Gb.spec.text)
                                        Text("${e.kcal.roundToInt()} kcal · ${e.proteinG.roundToInt()} g protein", style = Gb.type.label, color = Gb.spec.textMuted)
                                    }
                                    Box(
                                        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                                            .clickable(role = Role.Button) {
                                                viewModel.remove(e)
                                                scope.launch {
                                                    val r = snackbar.showSnackbar("Removed ${e.foodName}", actionLabel = "Undo", withDismissAction = true)
                                                    if (r == SnackbarResult.ActionPerformed) viewModel.undo()
                                                }
                                            }
                                            .semantics { contentDescription = "Remove ${e.foodName}" },
                                        contentAlignment = Alignment.Center,
                                    ) { Icon(GbIcons.Trash, null, tint = Gb.spec.textMuted, modifier = Modifier.size(20.dp)) }
                                }
                            }
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }
}

/** Eating out, barcode-free extras and planning tools, two per row. */
@Composable
private fun MoreTools(onOpen: (Any) -> Unit) {
    val tools = listOf(
        Triple("Eating out", GbIcons.Food, com.blez.caloriestracker.feature.extras.api.RestaurantRoute()),
        Triple("Meal planner", GbIcons.Calendar, com.blez.caloriestracker.feature.extras.api.MealPlannerRoute),
        Triple("Fasting", GbIcons.Timer, com.blez.caloriestracker.feature.extras.api.FastingRoute),
        Triple("Caffeine", GbIcons.Flame, com.blez.caloriestracker.feature.extras.api.CaffeineRoute),
        Triple("Supplements", GbIcons.Check, com.blez.caloriestracker.feature.extras.api.SupplementsRoute),
        Triple("Plan ahead", GbIcons.Star, com.blez.caloriestracker.feature.extras.api.PlanAheadRoute),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tools.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (label, icon, route) ->
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Gb.spec.surface)
                            .clickable(role = Role.Button) { onOpen(route) }.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(icon, null, tint = Gb.spec.accent, modifier = Modifier.size(20.dp))
                        Text(label, style = Gb.type.bodyStrong, color = Gb.spec.text, modifier = Modifier.padding(start = 10.dp))
                    }
                }
            }
        }
    }
}
