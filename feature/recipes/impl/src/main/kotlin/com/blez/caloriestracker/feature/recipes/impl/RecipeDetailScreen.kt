@file:Suppress("UnusedImport")
@file:OptIn(ExperimentalLayoutApi::class)

package com.blez.caloriestracker.feature.recipes.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.model.ImageHit
import com.blez.caloriestracker.core.model.MealType
import com.blez.caloriestracker.core.model.Recipe
import com.blez.caloriestracker.core.model.RecipeCategory
import com.blez.caloriestracker.core.model.RecipeDiet
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.ProgressBar
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.core.ui.Stepper

import android.media.RingtoneManager
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import com.blez.caloriestracker.core.domain.calc.PantryVocab

@Composable
internal fun RecipeDetailScreen(vm: RecipeDetailViewModel, onBack: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        vm.timerDone.collect {
            runCatching { RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play() }
        }
    }
    val r = s.recipe
    if (r == null) {
        Column(Modifier.fillMaxSize().background(Gb.spec.background)) { TopBar("Recipe", onBack) }
        return
    }
    if (s.cookStep != null) {
        BackHandler { vm.stopCooking() }
        CookMode(r, s, vm)
        return
    }
    var logging by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Gb.spec.background)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Box {
                    RecipeArt(r, s.photo, Modifier.fillMaxWidth().aspectRatio(1.5f), big = true)
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent, Color.Transparent))))
                    Row(Modifier.statusBarsPadding().padding(8.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        RoundIcon(GbIcons.Back, "Back", onBack)
                        Spacer(Modifier.weight(1f))
                        RoundIcon(if (s.favourite) GbIcons.FavouriteFilled else GbIcons.Favourite, if (s.favourite) "Remove favourite" else "Add favourite", vm::favourite, tint = if (s.favourite) Color(0xFFFF6B6B) else Color.White)
                    }
                    s.photo?.credit?.let {
                        Text("Photo: $it · ${s.photo?.source}", color = Color.White, style = Gb.type.label,
                            modifier = Modifier.align(Alignment.BottomEnd).background(Color.Black.copy(alpha = 0.4f)).padding(6.dp, 2.dp))
                    }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DietDot(r.diet)
                        Text("${r.diet.label} · ${r.category.label} · serves ${r.servings}", style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.padding(start = 6.dp))
                    }
                    Text(r.name, style = Gb.type.headline, color = Gb.spec.text)
                    Text(r.description, style = Gb.type.body, color = Gb.spec.textMuted)
                    if (r.adapted || r.source != null) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (r.adapted) Pill("Adapted for the air fryer", Gb.spec.warning.copy(alpha = 0.18f))
                            r.source?.let { Pill("Recipe: $it") }
                        }
                    }
                }
            }
            item {
                GbCard(Modifier.padding(horizontal = 16.dp)) {
                    Overline("Per serving")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Stat("${r.kcal}", "kcal"); Stat("${r.proteinG} g", "protein")
                        Stat(if (r.partialMacros) "—" else "${r.carbsG} g", "carbs"); Stat(if (r.partialMacros) "—" else "${r.fatG} g", "fat")
                    }
                    Text(
                        if (r.partialMacros) "From RecipeAPI: only kcal and protein are given. Air-fryer timings are converted by rules, so check doneness."
                        else "Macros are estimates from standard Indian food tables.",
                        style = Gb.type.label, color = Gb.spec.textMuted,
                    )
                }
            }
            item {
                GbCard(Modifier.padding(horizontal = 16.dp)) {
                    Overline("Air fryer")
                    val a = r.airFryer
                    Text("${a.tempC} °C for ${a.minutes} min", style = Gb.type.title, color = Gb.spec.text)
                    val notes = buildList {
                        add(if (a.preheat) "Preheat 3 min" else "No preheat")
                        add(if (a.tray) "Use the tray or a liner" else "Straight in the basket")
                        a.flipAtMin?.let { add("Flip or shake at $it min") }
                        add("Prep ${mins(r.prepMin)}")
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        notes.forEach { Pill(it) }
                    }
                }
            }
            item {
                GbCard(Modifier.padding(horizontal = 16.dp)) {
                    Overline("Ingredients")
                    r.ingredients.forEach { ing ->
                        val have = ing.key in s.pantryKeys || ing.key in PantryVocab.staples
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(if (have) Gb.spec.accent else Gb.spec.outline))
                            Text(
                                ing.text + if (ing.optional) "  (optional)" else "",
                                style = Gb.type.body, color = if (ing.optional) Gb.spec.textMuted else Gb.spec.text,
                                modifier = Modifier.padding(start = 10.dp).weight(1f),
                            )
                            if (ing.key in s.pantryKeys) Text("in pantry", style = Gb.type.label, color = Gb.spec.accent)
                        }
                    }
                }
            }
            item {
                GbCard(Modifier.padding(horizontal = 16.dp)) {
                    Overline("Method")
                    r.steps.forEachIndexed { i, st ->
                        Row {
                            Text("${i + 1}", style = Gb.type.bodyStrong, color = Gb.spec.accent, modifier = Modifier.width(24.dp))
                            Column(Modifier.weight(1f)) {
                                Text(st.text, style = Gb.type.body, color = Gb.spec.text)
                                st.timerSec?.let { Text("Timer ${clock(it)}", style = Gb.type.label, color = Gb.spec.textMuted) }
                            }
                        }
                    }
                }
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Gb.spec.background).navigationBarsPadding().padding(16.dp, 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SecondaryButton("Log this meal", { logging = true }, Modifier.weight(1f))
            PrimaryButton("Cook mode", vm::startCooking, Modifier.weight(1f))
        }
    }
    if (logging) {
        LogDialog(r, vm.defaultMeal(), s.pantryKeys, onDismiss = { logging = false }, onLog = { n, m, use -> vm.log(n, m, use); logging = false })
    }
    s.servingsLogged?.let { n ->
        LaunchedEffect(n) { kotlinx.coroutines.delay(2_500); vm.clearLogged() }
        Box(Modifier.fillMaxSize().padding(bottom = 96.dp), contentAlignment = Alignment.BottomCenter) {
            Text(
                "Logged ${servingsLabel(n)} serving${if (n == 1.0) "" else "s"} · ${(r.kcal * n).toInt()} kcal",
                color = Gb.spec.onAccent, style = Gb.type.bodyStrong,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Gb.spec.accent).padding(16.dp, 10.dp),
            )
        }
    }
}

@Composable
private fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, tint: Color = Color.White) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint) }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = Gb.type.number, color = Gb.spec.text)
        Text(label, style = Gb.type.label, color = Gb.spec.textMuted)
    }
}

@Composable
internal fun Pill(text: String, color: Color = Gb.spec.surfaceHigh) {
    Text(text, style = Gb.type.label, color = Gb.spec.text, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(color).padding(10.dp, 6.dp))
}

@Composable
private fun LogDialog(r: Recipe, defaultMeal: MealType, pantryKeys: Set<String>, onDismiss: () -> Unit, onLog: (Double, MealType, Boolean) -> Unit) {
    var servings by remember { mutableDoubleStateOf(1.0) }
    var meal by remember { mutableStateOf(defaultMeal) }
    val used = r.ingredients.map { it.key }.filter { it in pantryKeys }.distinct()
    var useUp by remember { mutableStateOf(false) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log ${r.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Servings", style = Gb.type.body, modifier = Modifier.weight(1f))
                    Stepper(servingsLabel(servings), { servings = (servings - 0.5).coerceAtLeast(0.5) }, { servings = (servings + 0.5).coerceAtMost(6.0) })
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MealType.entries.forEach { m -> ChoiceChip(m.label, meal == m, { meal = m }) }
                }
                Text("${(r.kcal * servings).toInt()} kcal · ${(r.proteinG * servings).toInt()} g protein", style = Gb.type.bodyStrong)
                if (used.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Checkbox) { useUp = !useUp }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Checkbox(checked = useUp, onCheckedChange = { useUp = it })
                        Text("Remove used items from pantry (${used.joinToString { PantryVocab.label(it).lowercase() }})", style = Gb.type.label)
                    }
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { onLog(servings, meal, useUp) }) { Text("Log") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Step-by-step, big text, screen kept on, one timer at a time. */
@Composable
private fun CookMode(r: Recipe, s: DetailState, vm: RecipeDetailViewModel) {
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    val i = s.cookStep ?: 0
    val step = r.steps[i]
    Column(Modifier.fillMaxSize().background(Gb.spec.background)) {
        TopBar("Cook mode", vm::stopCooking) {
            Text("${i + 1} / ${r.steps.size}", style = Gb.type.bodyStrong, color = Gb.spec.textMuted, modifier = Modifier.padding(end = 12.dp))
        }
        ProgressBar((i + 1f) / r.steps.size, Gb.spec.accent, Modifier.padding(horizontal = 16.dp))
        Column(Modifier.weight(1f).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Overline("Step ${i + 1}")
            Text(step.text, style = Gb.type.headline, color = Gb.spec.text)
            if (i == r.steps.lastIndex || step.timerSec != null && step.text.contains("air fry", ignoreCase = true)) {
                val a = r.airFryer
                Pill("${a.tempC} °C" + (a.flipAtMin?.let { " · flip at $it min" } ?: ""), Gb.spec.accent.copy(alpha = 0.18f))
            }
            val t = s.timer
            when {
                t != null -> TimerCard(t, step = i, vm)
                step.timerSec != null -> PrimaryButton("Start ${clock(step.timerSec!!)} timer", { vm.startTimer(i, step.timerSec!!) })
            }
        }
        Row(Modifier.navigationBarsPadding().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Back", { vm.step(-1) }, Modifier.weight(1f))
            if (i < r.steps.lastIndex) PrimaryButton("Next step", { vm.step(1) }, Modifier.weight(1f))
            else PrimaryButton("Done", vm::stopCooking, Modifier.weight(1f))
        }
    }
}

@Composable
private fun TimerCard(t: CookTimer, step: Int, vm: RecipeDetailViewModel) {
    GbCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (t.leftSec == 0) "Time's up!" else if (t.step != step) "Timer (step ${t.step + 1})" else "Timer", style = Gb.type.label, color = Gb.spec.textMuted)
                Text(clock(t.leftSec), style = Gb.type.bigNumber, color = if (t.leftSec == 0) Gb.spec.accent else Gb.spec.text)
            }
            if (t.leftSec > 0) {
                SecondaryButton(if (t.running) "Pause" else "Resume", vm::pauseTimer, Modifier.width(110.dp))
            }
        }
        ProgressBar(1f - t.leftSec.toFloat() / t.totalSec.coerceAtLeast(1), Gb.spec.accent)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceChip("+1 min", false, vm::addMinute)
            ChoiceChip(if (t.leftSec == 0) "Dismiss" else "Cancel", false, vm::clearTimer)
        }
    }
}
