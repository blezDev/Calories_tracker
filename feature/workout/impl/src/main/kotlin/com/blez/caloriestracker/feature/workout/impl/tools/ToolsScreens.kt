package com.blez.caloriestracker.feature.workout.impl.tools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.model.EquipmentProfile
import com.blez.caloriestracker.core.model.Program
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.core.ui.Stepper
import com.blez.caloriestracker.feature.workout.impl.TopBar
import com.blez.caloriestracker.feature.workout.impl.kg

// ---------- Programs ----------

@Composable
internal fun ProgramsScreen(vm: ProgramsViewModel, onBack: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding()) {
        TopBar("Programs", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                GbCard {
                    Overline("Where do you train?")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        EquipmentProfile.entries.forEach { e ->
                            ChoiceChip(e.label.substringBefore(" ("), s.equipment == e, { vm.setEquipment(e) })
                        }
                    }
                    Text("Also filters the exercise library.", style = Gb.type.label, color = Gb.spec.textMuted)
                }
            }
            items(s.programs, key = { it.id }) { p ->
                ProgramCard(p, recommended = p.id == s.recommended?.id, following = s.following?.programId == p.id, nameOf = { s.names[it] ?: it }, onFollow = { vm.follow(p) }, onStop = vm::stop)
            }
        }
    }
}

@Composable
private fun ProgramCard(p: Program, recommended: Boolean, following: Boolean, nameOf: (String) -> String, onFollow: () -> Unit, onStop: () -> Unit) {
    GbCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (following) Overline("Following") else if (recommended) Overline("Recommended for you", Gb.spec.warning)
                Text(p.name, style = Gb.type.title, color = Gb.spec.text)
                Text("${p.daysPerWeek} days/week · ${p.level.label} · ${p.equipment.label}", style = Gb.type.label, color = Gb.spec.textMuted)
            }
        }
        Text(p.summary, style = Gb.type.body, color = Gb.spec.text)
        p.days.forEach { d ->
            Text(d.name, style = Gb.type.bodyStrong, color = Gb.spec.accent)
            Text(d.exerciseIds.joinToString(" · ") { nameOf(it) }, style = Gb.type.label, color = Gb.spec.textMuted)
        }
        if (following) SecondaryButton("Stop following", onStop, Modifier.fillMaxWidth()) else PrimaryButton("Follow this program", onFollow)
    }
}

// ---------- Plates ----------

/** Plate colours roughly match competition plates, so the picture reads like a real bar. */
private fun plateColor(kg: Double): Color = when (kg) {
    25.0 -> Color(0xFFE5484D); 20.0 -> Color(0xFF3E7BFA); 15.0 -> Color(0xFFF5C542); 10.0 -> Color(0xFF46A758)
    5.0 -> Color(0xFFF2F4EF); 2.5 -> Color(0xFF1C1F1C); else -> Color(0xFF9AA39A)
}

@Composable
internal fun PlatesScreen(vm: PlatesViewModel, onBack: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding()) {
        TopBar("Plates & warm-up", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                GbCard {
                    Overline("Target weight")
                    Stepper(value = "${kg(s.targetKg)} kg", onMinus = { vm.setTarget(s.targetKg - 2.5) }, onPlus = { vm.setTarget(s.targetKg + 2.5) })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Bar", style = Gb.type.label, color = Gb.spec.textMuted)
                        listOf(20.0, 15.0, 10.0).forEach { b -> ChoiceChip("${kg(b)} kg", s.barKg == b, { vm.setBar(b) }) }
                    }
                }
            }
            item {
                GbCard {
                    Overline("Each side")
                    BarPicture(s.perSide)
                    Text(
                        if (s.perSide.isEmpty()) "Just the bar" else s.perSide.joinToString(" + ") { kg(it) } + " kg",
                        style = Gb.type.number, color = Gb.spec.text,
                    )
                    if (s.leftover > 0.01) Text("Closest is ${kg(s.targetKg - s.leftover)} kg: standard plates can't make the last ${kg(s.leftover)} kg.", style = Gb.type.label, color = Gb.spec.warning)
                }
            }
            if (s.warmups.isNotEmpty()) {
                item {
                    GbCard {
                        Overline("Warm-up sets")
                        s.warmups.forEachIndexed { i, w ->
                            Row(Modifier.fillMaxWidth()) {
                                Text("${i + 1}", style = Gb.type.bodyStrong, color = Gb.spec.accent, modifier = Modifier.size(28.dp))
                                Text("${kg(w.weightKg)} kg", style = Gb.type.bodyStrong, color = Gb.spec.text, modifier = Modifier.weight(1f))
                                Text("× ${w.reps}", style = Gb.type.body, color = Gb.spec.textMuted)
                            }
                        }
                        Text("Then your working sets at ${kg(s.targetKg)} kg.", style = Gb.type.label, color = Gb.spec.textMuted)
                    }
                }
            }
        }
    }
}

@Composable
private fun BarPicture(plates: List<Double>) {
    val sleeve = Gb.spec.textMuted
    Canvas(Modifier.fillMaxWidth().height(110.dp).semantics { contentDescription = "Bar loaded with ${plates.joinToString { kg(it) }} kilogram plates each side" }) {
        val cy = size.height / 2
        // bar and collar
        drawLine(sleeve, Offset(0f, cy), Offset(size.width, cy), strokeWidth = 10f, cap = StrokeCap.Round)
        drawRoundRect(sleeve, Offset(24f, cy - 26f), Size(14f, 52f), CornerRadius(4f))
        var x = 46f
        plates.forEach { p ->
            val h = size.height * (0.45f + (p / 25.0).toFloat() * 0.55f)
            val w = if (p >= 10) 26f else 18f
            drawRoundRect(plateColor(p), Offset(x, cy - h / 2), Size(w, h), CornerRadius(6f))
            if (plateColor(p) == Color(0xFF1C1F1C)) drawRoundRect(sleeve, Offset(x, cy - h / 2), Size(w, h), CornerRadius(6f), style = Stroke(2f))
            x += w + 4f
        }
    }
}

// ---------- HIIT ----------

@Composable
internal fun HiitScreen(vm: HiitViewModel, onBack: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val view = LocalView.current
    DisposableEffect(s.running) {
        view.keepScreenOn = s.running
        onDispose { view.keepScreenOn = false }
    }
    Column(Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding()) {
        TopBar("HIIT timer", onBack = { if (s.running) vm.stop(); onBack() })
        if (!s.running) {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    GbCard {
                        Overline("Work"); Stepper("${s.workSec} s", { vm.setWork(s.workSec - 5) }, { vm.setWork(s.workSec + 5) })
                        Overline("Rest"); Stepper("${s.restSec} s", { vm.setRest(s.restSec - 5) }, { vm.setRest(s.restSec + 5) })
                        Overline("Rounds"); Stepper("${s.rounds}", { vm.setRounds(s.rounds - 1) }, { vm.setRounds(s.rounds + 1) })
                        val total = s.rounds * s.workSec + (s.rounds - 1) * s.restSec
                        Text("Total %d:%02d · saved to history as cardio".format(total / 60, total % 60), style = Gb.type.label, color = Gb.spec.textMuted)
                    }
                }
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Preset("Tabata 20/10 ×8") { vm.setWork(20); vm.setRest(10); vm.setRounds(8) }
                        Preset("40/20 ×10") { vm.setWork(40); vm.setRest(20); vm.setRounds(10) }
                        Preset("EMOM 45/15 ×12") { vm.setWork(45); vm.setRest(15); vm.setRounds(12) }
                    }
                }
                s.savedKcal?.let { k -> item { Text("Saved: about $k kcal burned 🔥", style = Gb.type.bodyStrong, color = Gb.spec.accent) } }
            }
            Box(Modifier.padding(16.dp).navigationBarsPadding()) { PrimaryButton("Start", vm::start) }
        } else {
            val color = when (s.phase) { HiitPhase.WORK -> Gb.spec.accent; HiitPhase.REST -> Gb.spec.water; else -> Gb.spec.warning }
            Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(s.phase.label.uppercase(), style = Gb.type.headline, color = color)
                if (s.round > 0) Text("Round ${s.round} of ${s.rounds}", style = Gb.type.body, color = Gb.spec.textMuted)
                Spacer(Modifier.height(16.dp))
                Box(Modifier.fillMaxWidth(0.75f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                    val track = Gb.spec.surfaceHigh
                    Canvas(Modifier.fillMaxSize()) {
                        val sw = 28f
                        drawArc(track, 0f, 360f, false, topLeft = Offset(sw / 2, sw / 2), size = Size(size.width - sw, size.height - sw), style = Stroke(sw))
                        drawArc(color, -90f, 360f * s.remainingSec / s.phaseTotalSec.coerceAtLeast(1), false, topLeft = Offset(sw / 2, sw / 2), size = Size(size.width - sw, size.height - sw), style = Stroke(sw, cap = StrokeCap.Round))
                    }
                    Text("${s.remainingSec}", style = Gb.type.headline.copy(fontSize = 96.sp), color = Gb.spec.text, textAlign = TextAlign.Center)
                }
            }
            com.blez.caloriestracker.feature.workout.impl.music.MusicBar(Modifier.padding(horizontal = 16.dp))
            Box(Modifier.padding(16.dp).navigationBarsPadding()) { SecondaryButton("Stop", vm::stop, Modifier.fillMaxWidth()) }
        }
    }
}

@Composable
private fun Preset(label: String, onClick: () -> Unit) {
    Text(
        label, style = Gb.type.label, color = Gb.spec.text,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, Gb.spec.outline, RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
    )
}
