package com.blez.caloriestracker.feature.food.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.model.Food
import com.blez.caloriestracker.core.model.MealType
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.Stepper
import kotlin.math.roundToInt

@Composable
internal fun ThaliRoute(viewModel: ThaliViewModel, onBack: () -> Unit, onScan: () -> Unit = {}, onSnap: () -> Unit = {}, onBarcode: () -> Unit = {}, results: androidx.lifecycle.SavedStateHandle? = null) {
    LaunchedEffect(results) { results?.let(viewModel::attach) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val fasting by viewModel.fastingConfirm.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.logged.collect { onBack() } }
    ThaliScreen(state, onBack, viewModel::onQuery, viewModel::onMealType, viewModel::change, viewModel::clear, viewModel::requestLog, onScan, onSnap, onBarcode)
    fasting?.let { hours ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = viewModel::cancelLog,
            containerColor = Gb.spec.surface,
            title = { Text("You're fasting", color = Gb.spec.text) },
            text = { Text("You're ${hours} into your fast. Logging this meal ends it.", color = Gb.spec.textMuted) },
            confirmButton = { androidx.compose.material3.TextButton({ viewModel.endFastAndLog() }) { Text("End fast and log", color = Gb.spec.accent) } },
            dismissButton = { androidx.compose.material3.TextButton(viewModel::cancelLog) { Text("Keep fasting", color = Gb.spec.textMuted) } },
        )
    }
}

@Composable
internal fun ThaliScreen(
    state: ThaliUiState,
    onBack: () -> Unit,
    onQuery: (String) -> Unit,
    onMealType: (MealType) -> Unit,
    onChange: (Food, Double) -> Unit,
    onClear: () -> Unit,
    onLog: () -> Unit,
    onScan: () -> Unit = {},
    onSnap: () -> Unit = {},
    onBarcode: () -> Unit = {},
) {
    Column(Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding()) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onBack)
                    .semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center,
            ) { Icon(GbIcons.Back, null, tint = Gb.spec.text) }
            Text("Build your thali", style = Gb.type.title, color = Gb.spec.text, modifier = Modifier.weight(1f))
            if (state.plate.isNotEmpty()) {
                Text(
                    "Clear", style = Gb.type.bodyStrong, color = Gb.spec.textMuted,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClear).padding(12.dp),
                )
            }
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(MealType.entries) { m -> ChoiceChip(m.label, m == state.mealType, { onMealType(m) }) }
                }
            }
            item {
                GbCard(padding = PaddingValues(12.dp)) {
                    ThaliPlate(state.plate)
                    PlateTotals(state)
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { SearchField(state.query, onQuery) }
                    var camMenu by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                    Box {
                        Box(
                            Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(Gb.spec.surface)
                                .clickable(role = Role.Button) { camMenu = true }.semantics { contentDescription = "Add from camera" },
                            contentAlignment = Alignment.Center,
                        ) { Icon(GbIcons.Camera, null, tint = Gb.spec.accent) }
                        androidx.compose.material3.DropdownMenu(camMenu, { camMenu = false }) {
                            androidx.compose.material3.DropdownMenuItem({ Text("Snap your meal") }, { camMenu = false; onSnap() })
                            androidx.compose.material3.DropdownMenuItem({ Text("Scan a nutrition label") }, { camMenu = false; onScan() })
                            androidx.compose.material3.DropdownMenuItem({ Text("Scan a barcode") }, { camMenu = false; onBarcode() })
                        }
                    }
                }
            }
            items(state.results, key = { it.id }) { food ->
                FoodRow(food, state.plate[food] ?: 0.0, onChange)
            }
            if (state.results.isEmpty()) {
                item {
                    Text(
                        "No match for \"${state.query}\". Try another name — aliases like chapati, dahi or chaas work too.",
                        style = Gb.type.body, color = Gb.spec.textMuted,
                    )
                }
            }
        }
        Box(Modifier.background(Gb.spec.background).padding(16.dp).navigationBarsPadding()) {
            PrimaryButton(
                text = if (state.itemCount == 0) "Add food to your plate" else "Log ${state.mealType.label.lowercase()} · ${state.total.kcal.roundToInt()} kcal",
                onClick = onLog,
                enabled = state.itemCount > 0,
            )
        }
    }
}

@Composable
private fun PlateTotals(state: ThaliUiState) {
    val t = state.total
    val left = state.day?.let { it.kcalLeft - t.kcal.roundToInt() }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Total("kcal", "${t.kcal.roundToInt()}")
        Total("protein", "${t.proteinG.roundToInt()} g")
        Total("carbs", "${t.carbsG.roundToInt()} g")
        Total("fat", "${t.fatG.roundToInt()} g")
    }
    if (left != null && state.itemCount > 0) {
        Text(
            if (left >= 0) "After this: $left kcal left today" else "After this: ${-left} kcal over today",
            style = Gb.type.label,
            color = if (left >= 0) Gb.spec.textMuted else Gb.spec.warning,
        )
    }
}

@Composable
private fun Total(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = Gb.type.number.copy(fontSize = Gb.type.bodyStrong.fontSize), color = Gb.spec.text)
        Text(label, style = Gb.type.label, color = Gb.spec.textMuted)
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(Gb.spec.surface).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(GbIcons.Search, null, tint = Gb.spec.textMuted, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text("Search roti, dal, paneer, chaas…", style = Gb.type.body, color = Gb.spec.textMuted)
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = Gb.type.body.copy(color = Gb.spec.text),
                cursorBrush = SolidColor(Gb.spec.accent),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Search foods" },
            )
        }
    }
}

@Composable
private fun FoodRow(food: Food, portions: Double, onChange: (Food, Double) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Gb.spec.surface)
            .clickable { onChange(food, 1.0) }.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(food.name, style = Gb.type.bodyStrong, color = Gb.spec.text)
            Text(
                "${food.portionLabel} · ${food.kcal.roundToInt()} kcal · ${food.proteinG.roundToInt()} g protein",
                style = Gb.type.label, color = Gb.spec.textMuted,
            )
        }
        if (portions > 0) {
            Stepper(fmt(portions), { onChange(food, -1.0) }, { onChange(food, 1.0) })
        } else {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Gb.spec.surfaceHigh)
                    .clickable(role = Role.Button) { onChange(food, 1.0) }
                    .semantics { contentDescription = "Add ${food.name}" },
                contentAlignment = Alignment.Center,
            ) { Icon(GbIcons.Plus, null, tint = Gb.spec.accent) }
        }
    }
}
