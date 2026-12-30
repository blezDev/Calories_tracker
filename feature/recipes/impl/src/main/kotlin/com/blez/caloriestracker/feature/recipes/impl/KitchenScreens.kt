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

import com.blez.caloriestracker.core.domain.calc.PantryVocab
import com.blez.caloriestracker.core.model.PantryItem

@Composable
internal fun WhatCanICookScreen(vm: WhatCanICookViewModel, onBack: () -> Unit, onOpen: (String) -> Unit, onPantry: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf("") }
    // Say "paneer, capsicum and onion": each one becomes a chip.
    val mic = com.blez.caloriestracker.core.voice.rememberVoiceInput(
        onResult = { said ->
            val intent = com.blez.caloriestracker.core.domain.calc.VoiceIntentParser.parse(said, com.blez.caloriestracker.core.domain.calc.VoiceContext.COOK)
            val items = (intent as? com.blez.caloriestracker.core.domain.calc.VoiceIntent.Cook)?.ingredients ?: listOf(said)
            items.forEach(vm::add)
        },
    )
    Column(Modifier.fillMaxSize().background(Gb.spec.background)) {
        TopBar("What can I cook?", onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text(
                    if (s.pantryKeys.isEmpty()) "Tap what you have. Salt, oil, spices and ginger-garlic are assumed." else "Starting from your pantry. Tap to add or remove.",
                    style = Gb.type.body, color = Gb.spec.textMuted,
                )
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = text, onValueChange = { text = it }, singleLine = true, modifier = Modifier.weight(1f),
                        placeholder = { Text(if (mic.listening) mic.partial.ifEmpty { "Listening…" } else "Type or say: aloo, paneer…") },
                    )
                    SecondaryButton("Add", { vm.add(text); text = "" })
                    if (mic.available) com.blez.caloriestracker.core.voice.MicButton(mic, size = 56.dp)
                }
            }
            item {
                val chips = (PantryVocab.suggestions.map(PantryVocab::keyFor) + s.have).distinct()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    chips.sortedByDescending { it in s.have }.take(if (s.have.size > 30) s.have.size else 30).forEach { k ->
                        ChoiceChip(PantryVocab.label(k), k in s.have, { vm.toggle(k) })
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (s.have.isNotEmpty()) ChoiceChip("Clear", false, vm::clear)
                    ChoiceChip("Edit pantry", false, onPantry)
                }
            }
            if (s.have.isNotEmpty()) {
                item { Overline(if (s.results.isEmpty()) "No close matches yet" else "${s.results.size} ideas") }
            }
            items(s.results, key = { it.recipe.id }) { m ->
                val pct = (m.coverage * 100).toInt()
                val note = buildString {
                    append(if (m.missing.isEmpty()) "You have everything" else "$pct% · need ${m.missing.joinToString().lowercase()}")
                    if (m.missingOptional.isNotEmpty()) append(" · can skip ${m.missingOptional.joinToString().lowercase()}")
                    if (m.usesExpiring.isNotEmpty()) append(" · uses ${m.usesExpiring.joinToString().lowercase()} before it expires")
                }
                RecipeRow(m.recipe, null, false, onClick = { onOpen(m.recipe.id) }, note = note)
            }
            if (s.have.isNotEmpty()) {
                item {
                    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Overline("Online (RecipeAPI)")
                        s.onlineMsg?.let { Text(it, style = Gb.type.label, color = Gb.spec.warning) }
                        if (s.online.isEmpty()) SecondaryButton(if (s.onlineLoading) "Searching..." else "Search online with these", vm::searchOnline, Modifier.fillMaxWidth())
                    }
                }
                items(s.online, key = { "o-" + it.recipe.id }) { m ->
                    RecipeRow(m.recipe, null, false, onClick = { onOpen(m.recipe.id) },
                        note = "Adapted · " + if (m.missing.isEmpty()) "you have everything" else "need ${m.missing.take(4).joinToString().lowercase()}")
                }
            }
        }
    }
}

private val expiryChoices = listOf(null to "No date", 1 to "1 day", 2 to "2 days", 3 to "3 days", 5 to "5 days", 7 to "1 week", 14 to "2 weeks", 30 to "1 month")

@Composable
internal fun PantryScreen(vm: PantryViewModel, onBack: () -> Unit, onCook: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }
    var qty by remember { mutableStateOf("") }
    var days by remember { mutableStateOf<Int?>(null) }
    var editing by remember { mutableStateOf<PantryItem?>(null) }
    var undo by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Gb.spec.background)) {
        TopBar("Pantry", onBack)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                GbCard {
                    Overline("Add item")
                    OutlinedTextField(name, { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Paneer, palak, curd...") })
                    OutlinedTextField(qty, { qty = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Quantity (optional): 200 g, 1 pack") })
                    Text("Use within", style = Gb.type.label, color = Gb.spec.textMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        expiryChoices.forEach { (d, l) -> ChoiceChip(l, days == d, { days = d }) }
                    }
                    PrimaryButton("Add to pantry", { vm.add(name, qty, days); name = ""; qty = ""; days = null }, enabled = name.isNotBlank())
                }
            }
            val soon = s.items.filter { it.expiresEpochDay != null && it.expiresEpochDay!! - s.today <= 2 }
            if (soon.isNotEmpty()) {
                item {
                    GbCard {
                        Overline("Use soon", Gb.spec.warning)
                        Text(soon.joinToString { "${it.name} (${expiryText(it, s.today)})" }, style = Gb.type.body, color = Gb.spec.text)
                        SecondaryButton("Find recipes that use them", onCook, Modifier.fillMaxWidth())
                    }
                }
            }
            if (s.items.isEmpty()) {
                item { Text("Your pantry is empty. Add what's in the fridge and Gym Buddy suggests recipes and reminds you before things go off.", style = Gb.type.body, color = Gb.spec.textMuted) }
            }
            items(s.items, key = { it.id }) { item ->
                val left = item.expiresEpochDay?.minus(s.today)
                val color = when {
                    left == null -> Gb.spec.textMuted
                    left < 0 -> Gb.spec.danger
                    left <= 2 -> Gb.spec.warning
                    else -> Gb.spec.textMuted
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Gb.spec.surface)
                        .clickable(role = Role.Button) { editing = item }.padding(14.dp, 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(item.name + (item.quantity?.let { " · $it" } ?: ""), style = Gb.type.bodyStrong, color = Gb.spec.text)
                        Text(expiryText(item, s.today), style = Gb.type.label, color = color)
                    }
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button) { vm.remove(item); undo = true }
                            .semantics { contentDescription = "Remove ${item.name}" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(GbIcons.Trash, null, tint = Gb.spec.textMuted, modifier = Modifier.size(20.dp)) }
                }
            }
        }
        if (undo) {
            LaunchedEffect(s.items.size) { kotlinx.coroutines.delay(4_000); undo = false }
            Row(
                Modifier.fillMaxWidth().background(Gb.spec.surfaceHigh).navigationBarsPadding().padding(16.dp, 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Removed", style = Gb.type.body, color = Gb.spec.text, modifier = Modifier.weight(1f))
                ChoiceChip("Undo", false, { vm.undo(); undo = false })
            }
        }
    }
    editing?.let { item ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(item.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Use within", style = Gb.type.label)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        expiryChoices.forEach { (d, l) -> ChoiceChip(l, false, { vm.setExpiry(item, d); editing = null }) }
                    }
                }
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { editing = null }) { Text("Close") } },
        )
    }
}

@Composable
private fun SessionCard(p: com.blez.caloriestracker.core.domain.calc.PrepPlan, sess: PrepSession?, cue: String?, vm: MealPrepViewModel) {
    GbCard {
        if (sess == null) {
            Overline("Chained timer")
            Text("${p.rounds.size} rounds, about ${mins(p.totalMinutes)}. One timer runs the whole session with preheat, flip and next-round alerts.", style = Gb.type.body, color = Gb.spec.textMuted)
            PrimaryButton("Start session", vm::startSession)
            return@GbCard
        }
        val rd = p.rounds[sess.round]
        Overline(if (sess.done) "Session complete" else "Round ${sess.round + 1} of ${p.rounds.size}")
        Text(
            when {
                sess.done -> "All done. Box it up."
                sess.preheating -> "Preheating to ${rd.tempC} °C"
                else -> rd.recipe.name + if (rd.batches > 1) " (batch ${rd.batch}/${rd.batches})" else ""
            },
            style = Gb.type.title, color = Gb.spec.text,
        )
        if (!sess.done) {
            Text(clock(sess.leftSec), style = Gb.type.bigNumber, color = Gb.spec.text)
            ProgressBar(1f - sess.leftSec.toFloat() / sess.totalSec.coerceAtLeast(1), Gb.spec.accent)
            if (!sess.preheating && rd.flipAtMin != null) {
                Text(if (sess.flipped) "Flipped ✓" else "Flip at ${rd.flipAtMin} min", style = Gb.type.label, color = Gb.spec.textMuted)
            }
        }
        cue?.let { Text(it, style = Gb.type.bodyStrong, color = Gb.spec.accent) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!sess.done) {
                ChoiceChip(if (sess.running) "Pause" else "Resume", false, vm::pauseSession)
                ChoiceChip("Skip", false, vm::skipPhase)
            }
            ChoiceChip(if (sess.done) "Close" else "Stop", false, vm::stopSession)
        }
    }
}

private fun expiryText(item: PantryItem, today: Long): String {
    val left = item.expiresEpochDay?.minus(today) ?: return "No expiry set"
    return when {
        left < 0 -> "Expired ${-left} day${if (left == -1L) "" else "s"} ago"
        left == 0L -> "Use today"
        left == 1L -> "Use by tomorrow"
        else -> "Use within $left days"
    }
}

@Composable
internal fun MealPrepScreen(vm: MealPrepViewModel, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    var cue by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        vm.alerts.collect {
            cue = it
            runCatching { android.media.RingtoneManager.getRingtone(context, android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION))?.play() }
        }
    }
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(s.session != null) {
        view.keepScreenOn = s.session?.done == false
        onDispose { view.keepScreenOn = false }
    }
    Column(Modifier.fillMaxSize().background(Gb.spec.background)) {
        TopBar("Air-fryer meal prep", onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text("Pick servings for the week. Gym Buddy orders the rounds hottest first so you preheat as few times as possible.", style = Gb.type.body, color = Gb.spec.textMuted)
            }
            s.plan?.let { p ->
                item { SessionCard(p, s.session, cue, vm) }
                item {
                    GbCard {
                        Overline("Your session · about ${mins(p.totalMinutes)}")
                        var lastTemp: Int? = null
                        p.rounds.forEachIndexed { i, rd ->
                            if (rd.tempC != lastTemp) {
                                Text("Preheat to ${rd.tempC} °C", style = Gb.type.label, color = Gb.spec.warning)
                                lastTemp = rd.tempC
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${i + 1}", style = Gb.type.bodyStrong, color = Gb.spec.accent, modifier = Modifier.width(24.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(rd.recipe.name + if (rd.batches > 1) " (batch ${rd.batch}/${rd.batches})" else "", style = Gb.type.bodyStrong, color = Gb.spec.text)
                                    Text("${rd.servings} servings · ${rd.minutes} min" + (rd.flipAtMin?.let { " · flip at $it" } ?: ""), style = Gb.type.label, color = Gb.spec.textMuted)
                                }
                            }
                        }
                    }
                }
                item {
                    GbCard {
                        Overline("Boxes")
                        p.boxes.forEach { (r, n) ->
                            Text("$n × ${r.name} · ${r.kcal} kcal, ${r.proteinG} g protein each", style = Gb.type.body, color = Gb.spec.text)
                        }
                        val total = p.boxes.sumOf { it.second }
                        val protein = p.boxes.sumOf { it.first.proteinG * it.second }
                        Text("$total boxes · ${protein} g protein in total. Keeps 3 days in the fridge; freeze the rest.", style = Gb.type.label, color = Gb.spec.textMuted)
                    }
                }
                if (p.shopping.isNotEmpty()) {
                    item {
                        GbCard {
                            Overline("To buy (not in pantry)")
                            Text(p.shopping.joinToString(" · "), style = Gb.type.body, color = Gb.spec.text)
                        }
                    }
                }
            }
            item { Overline("Recipes") }
            items(s.recipes, key = { it.id }) { r ->
                val n = s.picks[r.id] ?: 0
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (n > 0) Gb.spec.accent.copy(alpha = 0.12f) else Gb.spec.surface)
                        .clickable(role = Role.Button) { onOpen(r.id) }.padding(12.dp, 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            DietDot(r.diet)
                            Text(r.name, style = Gb.type.bodyStrong, color = Gb.spec.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp))
                        }
                        Text("${r.proteinG} g protein · ${r.airFryer.tempC} °C", style = Gb.type.label, color = Gb.spec.textMuted)
                    }
                    Stepper("$n", { vm.change(r.id, -1) }, { vm.change(r.id, 1) })
                }
            }
        }
    }
}
