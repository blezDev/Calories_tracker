package com.blez.caloriestracker.feature.grooming.impl

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.domain.calc.Difficulty
import com.blez.caloriestracker.core.domain.calc.GroomTip
import com.blez.caloriestracker.core.domain.calc.GroomingCatalog
import com.blez.caloriestracker.core.domain.calc.ProductType
import com.blez.caloriestracker.core.domain.calc.RoutineSlot
import com.blez.caloriestracker.core.domain.calc.RoutineStep
import com.blez.caloriestracker.core.model.FaceShape
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.SecondaryButton
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GroomingScreen(
    vm: GroomingViewModel,
    onBack: () -> Unit,
    onScan: () -> Unit,
    onQuiz: () -> Unit,
    onAsk: (String) -> Unit,
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var term by remember { mutableStateOf<String?>(null) }
    var confirmWipe by remember { mutableStateOf(false) }
    fun open(url: String) = try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {}

    Column(Modifier.fillMaxSize().background(Gb.spec.background)) {
        Row(Modifier.statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center,
            ) { Icon(GbIcons.Back, null, tint = Gb.spec.text) }
            Text("Face card", style = Gb.type.headline, color = Gb.spec.text, modifier = Modifier.padding(start = 8.dp))
        }
        if (s.loading) return@Column
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val scan = s.scan
            if (scan == null) {
                item { Intro(onScan) }
            } else {
                item { Hero(s, onScan, onQuiz, vm::setShape) }
            }
            if (!s.data.profile.answered) {
                item {
                    GbCard {
                        Overline("Skin & hair")
                        Text("Answer a few quick questions so the routine and products fit your skin and hair.", style = Gb.type.body, color = Gb.spec.text)
                        PrimaryButton("Answer questions", onQuiz, Modifier.fillMaxWidth())
                    }
                }
            }
            if (s.hair.isNotEmpty()) {
                item { Section("Hairstyles for you", "Picked by rules from your face shape and hair, not by looks") }
                items(s.hair, key = { it.id }) { TipCard(it, s.scan?.shape, onTerm = { t -> term = t }, onOpen = ::open, onAsk = onAsk) }
            }
            if (s.beard.isNotEmpty()) {
                item { Section("Beard styles", "Trimmer guard numbers included") }
                items(s.beard, key = { it.id }) { TipCard(it, s.scan?.shape, onTerm = { t -> term = t }, onOpen = ::open, onAsk = onAsk) }
            }
            if (s.data.profile.answered || s.scan != null) {
                item { Routine(s, vm::toggleStep, onTerm = { t -> term = t }, onOpen = ::open) }
            }
            item {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Photos and results stay in this app's private storage. Nothing is uploaded or sent to an AI service. Suggestions are grooming tips, not medical advice: see a dermatologist for skin problems that last.",
                        style = Gb.type.label, color = Gb.spec.textMuted,
                    )
                    if (s.scan != null || s.data.profile.answered) {
                        Text(
                            "Delete all face data", style = Gb.type.bodyStrong, color = Color(0xFFFF6B6B),
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { confirmWipe = true }.padding(vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }

    term?.let { t ->
        AlertDialog(
            onDismissRequest = { term = null },
            confirmButton = { TextButton({ term = null }) { Text("Got it") } },
            title = { Text(t) },
            text = { Text(GroomingCatalog.glossary[t] ?: "") },
        )
    }
    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            confirmButton = { TextButton({ vm.wipe(); confirmWipe = false }) { Text("Delete") } },
            dismissButton = { TextButton({ confirmWipe = false }) { Text("Cancel") } },
            title = { Text("Delete all face data?") },
            text = { Text("This removes every scan photo, your face shape, answers and routine ticks from this phone.") },
        )
    }
}

@Composable
private fun Intro(onScan: () -> Unit) {
    GbCard {
        Overline("Grooming")
        Text("Find what suits your face", style = Gb.type.title, color = Gb.spec.text)
        listOf(
            "3 quick photos, front and both sides. An outline guides you and it snaps by itself.",
            "Face shape is measured from the outline of your face, never a rating of your looks.",
            "You get 3 hairstyles, 3 beard styles and a small daily routine, each explained step by step.",
            "Everything stays on this phone.",
        ).forEach { Text("• $it", style = Gb.type.body, color = Gb.spec.textMuted) }
        Text("Tip: tie hair back off your forehead, take off glasses, face a window.", style = Gb.type.label, color = Gb.spec.textMuted)
        PrimaryButton("Start face scan", onScan, Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Hero(s: GroomingUiState, onScan: () -> Unit, onQuiz: () -> Unit, onShape: (FaceShape) -> Unit) {
    val scan = s.scan ?: return
    var changing by rememberSaveable { mutableStateOf(false) }
    GbCard(Modifier.animateContentSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val photo = scan.photos.firstOrNull()
            Box(Modifier.size(84.dp).clip(CircleShape).background(Gb.spec.surfaceHigh).border(2.dp, Gb.spec.accent, CircleShape)) {
                if (photo != null) AsyncImage(File(photo), "Your front scan photo", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f)) {
                Text("Face shape", style = Gb.type.label, color = Gb.spec.textMuted)
                Text(scan.shape.label, style = Gb.type.headline, color = Gb.spec.text)
                Text(
                    if (scan.shape != scan.measured) "You picked this (scan said ${scan.measured.label.lowercase()})"
                    else "Measured from your scan" + (scan.runnerUp?.let { " · close to ${it.label.lowercase()}" } ?: ""),
                    style = Gb.type.label, color = Gb.spec.textMuted,
                )
            }
        }
        Text(scan.shape.goal, style = Gb.type.body, color = Gb.spec.text)
        val m = scan.metrics
        Text(
            "Length ÷ width ${"%.2f".format(m.lengthToWidth)} · forehead ${pct(m.foreheadToCheek)} and jaw ${pct(m.jawToCheek)} of cheekbone width",
            style = Gb.type.label, color = Gb.spec.textMuted,
        )
        val p = s.data.profile
        val chips = listOfNotNull(p.skin?.let { "${it.label} skin" }, p.hair?.let { "${it.label} hair" }, p.thickness?.label, p.beard?.let { "Beard: ${it.label.lowercase()}" })
        if (chips.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                chips.forEach { Tag(it) }
            }
        }
        if (changing) {
            Text("Which shape fits best?", style = Gb.type.bodyStrong, color = Gb.spec.text)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FaceShape.entries.forEach { f -> ChoiceChip(f.label, scan.shape == f, { onShape(f); changing = false }) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(if (s.rescanInDays > 0) "Rescan" else "Monthly rescan", onScan, Modifier.weight(1f))
            SecondaryButton("Edit answers", onQuiz, Modifier.weight(1f))
        }
        Text(
            if (changing) "Cancel" else "Not right? Change the shape",
            style = Gb.type.bodyStrong, color = Gb.spec.accent,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { changing = !changing }.padding(vertical = 8.dp),
        )
    }
}

private fun pct(f: Float) = "${(f * 100).toInt()}%"

@Composable
private fun Section(title: String, subtitle: String) {
    Column(Modifier.padding(top = 8.dp)) {
        Overline(title)
        Text(subtitle, style = Gb.type.label, color = Gb.spec.textMuted)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TipCard(tip: GroomTip, shape: FaceShape?, onTerm: (String) -> Unit, onOpen: (String) -> Unit, onAsk: (String) -> Unit) {
    var open by rememberSaveable(tip.id) { mutableStateOf(false) }
    GbCard(Modifier.animateContentSize()) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { open = !open }
                .semantics { stateDescription = if (open) "Expanded" else "Collapsed" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tip.name, style = Gb.type.title, color = Gb.spec.text)
                Text(tip.plain, style = Gb.type.label, color = Gb.spec.textMuted)
            }
            Text(if (open) "–" else "+", style = Gb.type.title, color = Gb.spec.accent, modifier = Modifier.padding(start = 8.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tag(tip.difficulty.label, when (tip.difficulty) { Difficulty.EASY -> Gb.spec.accent; Difficulty.MEDIUM -> Color(0xFFFFC94D); Difficulty.ADVANCED -> Color(0xFFFF8A3D) })
            Tag("${tip.minutesPerDay} min a day")
            Tag(if (tip.products.isEmpty()) "No products" else "${tip.products.size} product" + if (tip.products.size > 1) "s" else "")
        }
        if (open) {
            Label("Why it suits you")
            Text(tip.why, style = Gb.type.body, color = Gb.spec.text)
            tip.barber?.let {
                Label("Tell your barber")
                Text(
                    "“$it”", style = Gb.type.body, color = Gb.spec.text,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Gb.spec.surfaceHigh).padding(12.dp),
                )
            }
            Label("How to do it")
            tip.steps.forEachIndexed { i, st ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${i + 1}", style = Gb.type.bodyStrong, color = Gb.spec.accent)
                    Text(st, style = Gb.type.body, color = Gb.spec.text)
                }
            }
            if (tip.products.isNotEmpty()) {
                Label("What you need")
                tip.products.forEach { Product(it, onOpen) }
            }
            Label("Common mistakes")
            tip.mistakes.forEach { Text("✕  $it", style = Gb.type.body, color = Gb.spec.textMuted) }
            if (tip.terms.isNotEmpty()) {
                Label("Words to know · tap one")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    tip.terms.forEach { t -> Term(t) { onTerm(t) } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("See photos", { onOpen(GroomingCatalog.imagesUrl(tip.imageQuery)) }, Modifier.weight(1f))
                SecondaryButton("Ask Buddy", {
                    onAsk("My face shape is ${shape?.label?.lowercase() ?: "unknown"}. Explain the ${tip.name} simply: why it suits me and how to keep it looking good.")
                }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Product(p: ProductType, onOpen: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Gb.spec.surfaceHigh).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(p.name, style = Gb.type.body, color = Gb.spec.text, modifier = Modifier.weight(1f).padding(vertical = 10.dp))
        Text(
            "Buy on Zepto", style = Gb.type.bodyStrong, color = Gb.spec.accent,
            modifier = Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { onOpen(GroomingCatalog.zeptoUrl(p)) }
                .padding(horizontal = 12.dp, vertical = 14.dp),
        )
    }
}

@Composable
private fun Routine(s: GroomingUiState, onToggle: (String) -> Unit, onTerm: (String) -> Unit, onOpen: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Section(
            "Your routine",
            buildString {
                append("Level ${s.level}")
                if (s.streak > 0) append(" · ${s.streak}-day streak")
                if (s.lockedCount > 0 && s.daysToNext > 0) append(" · next step after ${s.daysToNext} more full day" + if (s.daysToNext > 1) "s" else "")
            },
        )
        RoutineSlot.entries.forEach { slot ->
            val steps = s.routine.filter { it.slot == slot }
            if (steps.isEmpty()) return@forEach
            GbCard {
                Text(slot.label, style = Gb.type.bodyStrong, color = Gb.spec.textMuted)
                steps.forEach { RoutineRow(it, it.id in s.today, onToggle, onTerm, onOpen) }
            }
        }
        if (s.level == 1) Text("Week one is just the basics. Tick all three for 5 days and Buddy adds the next step.", style = Gb.type.label, color = Gb.spec.textMuted)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoutineRow(step: RoutineStep, done: Boolean, onToggle: (String) -> Unit, onTerm: (String) -> Unit, onOpen: (String) -> Unit) {
    var open by rememberSaveable(step.id) { mutableStateOf(false) }
    Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(44.dp).clip(CircleShape)
                    .background(if (done) Gb.spec.accent else Gb.spec.surfaceHigh)
                    .clickable(role = Role.Checkbox) { onToggle(step.id) }
                    .semantics { contentDescription = step.title; stateDescription = if (done) "Done" else "Not done" },
                contentAlignment = Alignment.Center,
            ) { if (done) Icon(GbIcons.Check, null, tint = Gb.spec.background) }
            Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { open = !open }.padding(vertical = 4.dp)) {
                Text(step.title, style = Gb.type.bodyStrong, color = Gb.spec.text)
                Text(if (open) "Hide how" else "How to", style = Gb.type.label, color = Gb.spec.accent)
            }
        }
        if (open) {
            Text(step.how, style = Gb.type.body, color = Gb.spec.text)
            step.product?.let { Product(it, onOpen) }
            if (step.terms.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { step.terms.forEach { t -> Term(t) { onTerm(t) } } }
            }
        }
    }
}

@Composable
private fun Label(text: String) = Text(text, style = Gb.type.bodyStrong, color = Gb.spec.accent, modifier = Modifier.padding(top = 4.dp))

@Composable
private fun Tag(text: String, color: Color = Gb.spec.textMuted) {
    Text(
        text, style = Gb.type.label, color = color,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Gb.spec.surfaceHigh).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun Term(text: String, onClick: () -> Unit) {
    Text(
        "$text ⓘ", style = Gb.type.label, color = Gb.spec.text,
        modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, Gb.spec.outline, RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
    )
}
