package com.blez.caloriestracker.feature.home.impl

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.blez.caloriestracker.core.model.DaySummary
import com.blez.caloriestracker.core.model.MealType
import com.blez.caloriestracker.core.ui.BuddyMascot
import com.blez.caloriestracker.core.ui.BuddyMood
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.MacroRow
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.core.ui.ProgressRing
import com.blez.caloriestracker.core.ui.litres
import androidx.compose.ui.text.style.TextOverflow
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun HomeRoute(
    viewModel: HomeViewModel,
    onAddFood: (MealType?) -> Unit,
    onOpenWater: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenInjuries: () -> Unit,
    onOpenLogger: () -> Unit,
    onOpenTrain: () -> Unit,
    onOpenRecipe: (String) -> Unit = {},
    onOpenRecipes: () -> Unit = {},
    onOpenPantry: () -> Unit = {},
    onOpenCoach: () -> Unit = {},
    onVoice: () -> Unit = {},
    onAlarms: () -> Unit = {},
    onProgress: () -> Unit = {},
    onOpen: (Any) -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val extras by viewModel.extras.collectAsStateWithLifecycle()
    val game by viewModel.game.collectAsStateWithLifecycle()
    val morning by viewModel.morning.collectAsStateWithLifecycle()
    val kitchen by viewModel.kitchen.collectAsStateWithLifecycle()
    val checkIns by viewModel.checkIns.collectAsStateWithLifecycle()
    val rest by viewModel.restDay.collectAsStateWithLifecycle()
    HomeScreen(
        state, onAddFood, onOpenWater, onOpenSettings, viewModel::addGlass, viewModel::removeGlass, checkIns, viewModel::checkIn, onOpenInjuries,
        restCard = {
            RestDayCard(rest, onToggle = viewModel::setRestDay, onStart = { viewModel.startMobility(onOpenLogger) }, onTrain = onOpenTrain, onMission = viewModel::toggleMission)
        },
        kitchenCard = { KitchenCard(kitchen, onOpenRecipe, onOpenRecipes, onOpenPantry) },
        morningCard = { MorningCard(morning.first, morning.second, onAlarms) },
        gameCard = { game?.let { GameStrip(it, onProgress) } },
        extrasCard = {
            val plateau by viewModel.plateauCard.collectAsStateWithLifecycle()
            androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                plateau?.let { c ->
                    com.blez.caloriestracker.core.ui.InsightCard(
                        overline = "Plateau check", headline = c.result.headline, body = c.explanation, byBuddy = c.smart,
                        actionLabel = c.result.action?.label, onAction = viewModel::plateauAction, onDismiss = viewModel::plateauDismiss,
                        onOpen = if (c.result.kind == com.blez.caloriestracker.core.domain.calc.PlateauCheck.Kind.WEIGHT) ({ onOpen(com.blez.caloriestracker.feature.progress.api.WeightRoute) }) else null,
                    )
                }
                TodayExtrasCard(extras, viewModel::toggleSupplement, viewModel::tickExtras, onOpen)
            }
        },
        onOpenCoach = onOpenCoach,
        onVoice = onVoice,
    )
}

@Composable
internal fun HomeScreen(
    state: HomeUiState,
    onAddFood: (MealType?) -> Unit,
    onOpenWater: () -> Unit,
    onOpenSettings: () -> Unit,
    onAddGlass: () -> Unit,
    onRemoveGlass: () -> Unit,
    checkIns: List<com.blez.caloriestracker.core.model.Injury> = emptyList(),
    onCheckIn: (Long, Int) -> Unit = { _, _ -> },
    onOpenInjuries: () -> Unit = {},
    restCard: @Composable () -> Unit = {},
    kitchenCard: @Composable () -> Unit = {},
    morningCard: @Composable () -> Unit = {},
    gameCard: @Composable () -> Unit = {},
    extrasCard: @Composable () -> Unit = {},
    onOpenCoach: () -> Unit = {},
    onVoice: () -> Unit = {},
) {
    val summary = state.summary
    LazyColumn(
        Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding(),
        contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Header(state.name, summary, onOpenSettings, onOpenCoach, onVoice) }
        item(key = "game") { gameCard() }
        item(key = "morning") { morningCard() }
        item(key = "extras") { extrasCard() }
        item(key = "rest-day") { restCard() }
        items(checkIns.size, key = { "injury-${checkIns[it].id}" }) { InjuryCheckInCard(checkIns[it], onCheckIn, onOpenInjuries) }
        if (summary != null) {
            item { TargetCard(summary, state.proteinFirst) }
            item { WaterCard(summary, state.glassMl, onAddGlass, onRemoveGlass, onOpenWater) }
            item { MealsCard(summary, onAddFood) }
            item(key = "kitchen") { kitchenCard() }
        }
    }
}

@Composable
private fun Header(name: String?, summary: DaySummary?, onOpenSettings: () -> Unit, onOpenCoach: () -> Unit, onVoice: () -> Unit) {
    val hour = LocalTime.now().hour
    val greeting = when (hour) { in 4..11 -> "Good morning"; in 12..16 -> "Good afternoon"; in 17..23 -> "Good evening"; else -> "Up late" }
    val mood = when {
        summary == null -> BuddyMood.HAPPY
        summary.kcalLeft < -150 -> BuddyMood.SAD
        hour >= 22 || hour < 5 -> BuddyMood.SLEEPY
        summary.eaten.kcal > 0 -> BuddyMood.CHEER
        else -> BuddyMood.HAPPY
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BuddyMascot(mood, size = 44.dp)
        Column(Modifier.weight(1f)) {
            // First name only (skipping initials like "M."), so the header stays on one or two lines.
            val first = name?.split(' ', '.')?.firstOrNull { it.length > 1 } ?: name
            Text(
                if (first.isNullOrBlank()) greeting else "$greeting, $first", style = Gb.type.title, color = Gb.spec.text,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(buddyLine(summary), style = Gb.type.label, color = Gb.spec.textMuted)
        }
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(Gb.spec.surface)
                .clickable(role = Role.Button, onClick = onVoice)
                .semantics { contentDescription = "Talk to Buddy" },
            contentAlignment = Alignment.Center,
        ) { Icon(GbIcons.Mic, null, tint = Gb.spec.accent) }
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(Gb.spec.surface)
                .clickable(role = Role.Button, onClick = onOpenCoach)
                .semantics { contentDescription = "Ask your coach" },
            contentAlignment = Alignment.Center,
        ) { Icon(GbIcons.Chat, null, tint = Gb.spec.accent) }
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(Gb.spec.surface)
                .clickable(role = Role.Button, onClick = onOpenSettings)
                .semantics { contentDescription = "Settings" },
            contentAlignment = Alignment.Center,
        ) { Icon(GbIcons.Settings, null, tint = Gb.spec.text) }
    }
}

private fun buddyLine(s: DaySummary?): String = when {
    s == null -> "Loading your day…"
    s.eaten.kcal == 0.0 -> "Fresh day. Log your first meal and I'll do the maths."
    s.kcalLeft < 0 -> "${abs(s.kcalLeft)} kcal over. A walk evens it out — no stress."
    s.proteinLeft <= 0 -> "Protein done! You're a machine."
    else -> "${s.kcalLeft} kcal and ${s.proteinLeft} g protein to go."
}

@Composable
private fun TargetCard(s: DaySummary, proteinFirst: Boolean) {
    val t = s.targets
    GbCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (proteinFirst) {
                ProgressRing(
                    fraction = (s.eaten.proteinG / t.proteinG).toFloat(),
                    centerValue = "${s.proteinLeft.coerceAtLeast(0)}",
                    centerLabel = "g protein left",
                    description = "${s.eaten.proteinG.roundToInt()} of ${t.proteinG} grams protein eaten",
                )
            } else {
                val over = s.kcalLeft < 0
                ProgressRing(
                    fraction = (s.eaten.kcal / (t.kcal + s.burnedKcal)).toFloat(),
                    centerValue = "${abs(s.kcalLeft)}",
                    centerLabel = if (over) "kcal over" else "kcal left",
                    description = "${s.eaten.kcal.roundToInt()} of ${t.kcal} kilocalories eaten",
                    color = if (over) Gb.spec.warning else Gb.spec.accent,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("Eaten", "${s.eaten.kcal.roundToInt()}", "kcal")
                Stat("Target", "${t.kcal}", "kcal")
                Stat("Burned", "${s.burnedKcal}", "kcal")
            }
        }
        if (proteinFirst) {
            MacroRow("Calories", "${s.eaten.kcal.roundToInt()} / ${t.kcal}", (s.eaten.kcal / t.kcal).toFloat(), Gb.spec.accent)
        } else {
            MacroRow("Protein", "${s.eaten.proteinG.roundToInt()} / ${t.proteinG} g", (s.eaten.proteinG / t.proteinG).toFloat(), Gb.spec.accent)
        }
        MacroRow("Carbs", "${s.eaten.carbsG.roundToInt()} / ${t.carbsG} g", (s.eaten.carbsG / t.carbsG).toFloat(), Gb.spec.warning)
        MacroRow("Fat", "${s.eaten.fatG.roundToInt()} / ${t.fatG} g", (s.eaten.fatG / t.fatG).toFloat(), Gb.spec.water)
    }
}

@Composable
private fun Stat(label: String, value: String, unit: String) {
    Column {
        Text(label, style = Gb.type.label, color = Gb.spec.textMuted)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = Gb.type.number, color = Gb.spec.text)
            Spacer(Modifier.width(4.dp))
            Text(unit, style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.padding(bottom = 3.dp))
        }
    }
}

@Composable
private fun WaterCard(s: DaySummary, glassMl: Int, onAdd: () -> Unit, onRemove: () -> Unit, onOpen: () -> Unit) {
    val target = s.targets.waterMl
    GbCard(Modifier.clickable(onClick = onOpen)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Overline("Water", Gb.spec.water)
                Text("${litres(s.waterMl)} / ${litres(target)} L", style = Gb.type.number, color = Gb.spec.text)
            }
            RoundIconButton(GbIcons.Minus, "Remove last glass", onRemove, filled = false)
            Spacer(Modifier.width(8.dp))
            RoundIconButton(GbIcons.Plus, "Add a $glassMl ml glass", onAdd, filled = true)
        }
        val glasses = (target / glassMl).coerceIn(1, 16)
        val filled = s.waterMl / glassMl
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(glasses) { i ->
                Box(
                    Modifier.weight(1f).height(18.dp).clip(RoundedCornerShape(4.dp))
                        .background(if (i < filled) Gb.spec.water else Gb.spec.surfaceHigh),
                )
            }
        }
    }
}

@Composable
private fun RoundIconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit, filled: Boolean) {
    Box(
        Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
            .background(if (filled) Gb.spec.water else Gb.spec.surfaceHigh)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (filled) Gb.spec.background else Gb.spec.text) }
}

@Composable
private fun MealsCard(s: DaySummary, onAddFood: (MealType?) -> Unit) {
    GbCard {
        Overline("Meals")
        MealType.entries.forEach { type ->
            val entries = s.meals.filter { it.mealType == type }
            val kcal = entries.sumOf { it.kcal }.roundToInt()
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onAddFood(type) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(type.label, style = Gb.type.bodyStrong, color = Gb.spec.text)
                    Text(
                        if (entries.isEmpty()) "Nothing yet" else entries.joinToString { it.foodName },
                        style = Gb.type.label, color = Gb.spec.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (kcal > 0) Text("$kcal kcal", style = Gb.type.bodyStrong, color = Gb.spec.text)
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Gb.spec.surfaceHigh)
                        .semantics { contentDescription = "Add to ${type.label}" },
                    contentAlignment = Alignment.Center,
                ) { Icon(GbIcons.Plus, null, tint = Gb.spec.accent, modifier = Modifier.size(20.dp)) }
            }
        }
    }
}


@Composable
private fun InjuryCheckInCard(i: com.blez.caloriestracker.core.model.Injury, onCheckIn: (Long, Int) -> Unit, onOpen: () -> Unit) {
    GbCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("How's your ${i.area.label.lowercase()} today?", style = Gb.type.bodyStrong, color = Gb.spec.text, modifier = Modifier.weight(1f))
            Text("Log", style = Gb.type.label, color = Gb.spec.accent, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpen).padding(6.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Gone", "1", "2", "3", "4", "5").forEachIndexed { n, label ->
                Box(
                    Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp)).background(Gb.spec.surfaceHigh)
                        .clickable { onCheckIn(i.id, n) }
                        .semantics { contentDescription = "Pain $n of 5" },
                    contentAlignment = Alignment.Center,
                ) { Text(label, style = Gb.type.label, color = Gb.spec.text) }
            }
        }
        Text("0 = gone (closes it), 5 = severe", style = Gb.type.label, color = Gb.spec.textMuted)
    }
}


@Composable
private fun RestDayCard(r: HomeViewModel.RestDay, onToggle: (Boolean) -> Unit, onStart: () -> Unit, onTrain: () -> Unit, onMission: (String) -> Unit = {}) {
    if (!r.isRestDay) {
        val days = r.daysSinceWorkout
        if (days != null && days >= 3 && !r.hasActiveWorkout) {
            GbCard {
                Text("It's been $days days since your last workout", style = Gb.type.bodyStrong, color = Gb.spec.text)
                Text("Rested and ready to go back? Even a short session keeps the habit alive.", style = Gb.type.label, color = Gb.spec.textMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("Go train", onTrain, Modifier.weight(1f))
                    SecondaryButton("Rest day", { onToggle(true) }, Modifier.weight(1f))
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Gb.spec.surface).clickable { onToggle(true) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Taking a rest day?", style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.weight(1f))
                Text("Switch to recovery", style = Gb.type.label, color = Gb.spec.accent)
            }
        }
        return
    }
    val restHue = androidx.compose.ui.graphics.Color(0xFF4DD9AC)
    GbCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Overline(if (r.scheduledRest) "Rest day · not a training day" else "Rest day", color = restHue)
                Text("Recover and come back stronger", style = Gb.type.title, color = Gb.spec.text)
            }
            if (r.scheduledRest) Text("Train", style = Gb.type.label, color = Gb.spec.accent, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onTrain).padding(8.dp))
            else Text("End", style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onToggle(false) }.padding(8.dp))
        }
        if (r.recovering.isNotEmpty()) {
            Text("Still recovering: ${r.recovering.joinToString().lowercase()}", style = Gb.type.label, color = Gb.spec.textMuted)
        }
        if (r.mobility.isNotEmpty()) {
            val minutes = (r.mobility.size * (com.blez.caloriestracker.core.domain.calc.RestDayPlan.HOLD_SEC + 30)) / 60
            Text("Mobility · about $minutes min", style = Gb.type.bodyStrong, color = Gb.spec.text)
            Text(r.mobility.joinToString(" · ") { it.name }, style = Gb.type.label, color = Gb.spec.textMuted, maxLines = 3)
            PrimaryButton(if (r.hasActiveWorkout) "Open current session" else "Start mobility session", onStart)
        }
        // Rest-day missions: two keep your streak, each is +10 XP and hits the weekly boss.
        val done = com.blez.caloriestracker.core.domain.calc.RestMissions.all.count { m -> if (m.auto) r.waterHit && r.missions.isNotEmpty() else m.id in r.missions }
        Overline("Rest-day missions · $done/4", color = restHue)
        com.blez.caloriestracker.core.domain.calc.RestMissions.all.forEach { m ->
            val on = if (m.auto) r.waterHit else m.id in r.missions
            val detail = when {
                m.id == "walk" && r.steps != null -> "${m.detail} · ${"%,d".format(r.steps)} steps today"
                m.auto && r.waterHit && r.missions.isEmpty() -> "Water's done: tick one more to count it"
                else -> m.detail
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(enabled = !m.auto, role = Role.Checkbox) { onMission(m.id) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(if (on) restHue else Gb.spec.surfaceHigh),
                    contentAlignment = Alignment.Center,
                ) { if (on) Icon(GbIcons.Check, null, tint = Gb.spec.background, modifier = Modifier.size(16.dp)) }
                Column(Modifier.weight(1f)) {
                    Text(m.title, style = Gb.type.bodyStrong, color = if (on) Gb.spec.textMuted else Gb.spec.text)
                    Text(detail, style = Gb.type.label, color = Gb.spec.textMuted)
                }
                Text("+${com.blez.caloriestracker.core.domain.calc.RestMissions.XP}", style = Gb.type.label, color = restHue)
            }
        }
        Text(
            if (done >= 2) "Streak safe for today. Nice recovery." else "Do 2 to keep your streak going on a rest day.",
            style = Gb.type.label, color = if (done >= 2) restHue else Gb.spec.textMuted,
        )
        RecoveryLine("Sleep", "Bed by ${r.sleepBy} for a ${r.wake} wake-up. Most muscle repair happens asleep.")
    }
}

@Composable
private fun RecoveryLine(title: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = Gb.type.bodyStrong, color = Gb.spec.text, modifier = Modifier.width(84.dp))
        Text(text, style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.weight(1f))
    }
}

/** Morning briefing after the wake-up alarm; otherwise a slim "next alarm" row. */
@Composable
private fun MorningCard(briefing: String?, next: String?, onAlarms: () -> Unit) {
    if (briefing != null) {
        com.blez.caloriestracker.core.ui.GbCard(Modifier.clickable(onClick = onAlarms)) {
            com.blez.caloriestracker.core.ui.Overline("Morning briefing")
            Text(briefing, style = Gb.type.body, color = Gb.spec.text)
        }
        return
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Gb.spec.surface)
            .clickable(role = Role.Button, onClick = onAlarms).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(GbIcons.Clock, null, tint = Gb.spec.accent, modifier = Modifier.size(22.dp))
        Text(next?.let { "Next alarm $it" } ?: "Set a wake-up alarm for a morning briefing", style = Gb.type.body, color = Gb.spec.text, modifier = Modifier.weight(1f))
        Text("›", style = Gb.type.title, color = Gb.spec.textMuted)
    }
}

/** Level, XP, streak and today's quests in one tap-through row. */
@Composable
private fun GameStrip(g: com.blez.caloriestracker.core.domain.calc.GameState, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Gb.spec.surface)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(36.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Gb.spec.accent), contentAlignment = Alignment.Center) {
            Text("${g.level}", style = Gb.type.number, color = Gb.spec.onAccent)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Level ${g.level} · ${g.quests.count { it.done }}/3 quests", style = Gb.type.bodyStrong, color = Gb.spec.text)
            com.blez.caloriestracker.core.ui.ProgressBar(g.xpInLevel / g.xpForNext.toFloat(), Gb.spec.accent)
        }
        Icon(GbIcons.Flame, null, tint = if (g.streak > 0) Gb.spec.warning else Gb.spec.textMuted, modifier = Modifier.size(20.dp))
        Text("${g.streak}", style = Gb.type.number, color = Gb.spec.text)
    }
}

/** Fasting timer, today's supplements and a late-caffeine warning; hidden when there's nothing to show. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TodayExtrasCard(
    e: HomeViewModel.Extras,
    onToggle: (String) -> Unit,
    onTick: () -> Unit,
    onOpen: (Any) -> Unit,
) {
    androidx.compose.runtime.LaunchedEffect(e.fastStartMs) { while (e.fastStartMs != null) { onTick(); kotlinx.coroutines.delay(60_000) } }
    if (e.isEmpty) return
    com.blez.caloriestracker.core.ui.GbCard {
        e.fastStartMs?.let { start ->
            val min = ((e.nowMs - start) / 60_000).coerceAtLeast(0)
            val target = e.fastTargetHours * 60L
            Row(
                Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) { onOpen(com.blez.caloriestracker.feature.extras.api.FastingRoute) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.blez.caloriestracker.core.ui.BuddyMascot(com.blez.caloriestracker.core.ui.BuddyMood.SLEEPY, size = 40.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    com.blez.caloriestracker.core.ui.Overline("Fasting · zen mode")
                    Text("%d:%02d of %d h".format(min / 60, min % 60, e.fastTargetHours), style = Gb.type.number, color = Gb.spec.text)
                }
                Text(if (min >= target) "Done!" else "%d:%02d left".format((target - min) / 60, (target - min) % 60), style = Gb.type.label, color = Gb.spec.textMuted)
            }
            com.blez.caloriestracker.core.ui.ProgressBar((min.toFloat() / target.coerceAtLeast(1)).coerceIn(0f, 1f), Gb.spec.accent)
        }
        if (e.supplements.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                com.blez.caloriestracker.core.ui.Overline("Supplements · ${e.supplements.count { it.second }} of ${e.supplements.size}")
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                Text("Edit", style = Gb.type.label, color = Gb.spec.textMuted,
                    modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).clickable { onOpen(com.blez.caloriestracker.feature.extras.api.SupplementsRoute) }.padding(6.dp))
            }
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                e.supplements.forEach { (s, done) -> com.blez.caloriestracker.core.ui.ChoiceChip(if (done) "✓ ${s.name}" else s.name, done, { onToggle(s.id) }) }
            }
        }
        if (e.bedtimeCaffeineMg > com.blez.caloriestracker.core.domain.calc.Caffeine.BEDTIME_LIMIT_MG) {
            Text(
                "About ${e.bedtimeCaffeineMg} mg of caffeine will still be in you at bedtime. Skip the next chai or coffee to sleep better.",
                style = Gb.type.body, color = Gb.spec.warning,
                modifier = Modifier.clickable { onOpen(com.blez.caloriestracker.feature.extras.api.CaffeineRoute) },
            )
        }
    }
}
