package com.blez.caloriestracker.feature.workout.impl.library

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.model.Exercise
import com.blez.caloriestracker.core.model.ExerciseSource
import com.blez.caloriestracker.core.model.EquipmentProfile
import com.blez.caloriestracker.core.model.PrType
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.feature.workout.impl.ExerciseImage
import com.blez.caloriestracker.feature.workout.impl.ExerciseVideo
import com.blez.caloriestracker.feature.workout.impl.TopBar
import com.blez.caloriestracker.feature.workout.impl.googleImageSearch
import com.blez.caloriestracker.feature.workout.impl.kg
import com.blez.caloriestracker.feature.workout.impl.titleCase

private val equipmentChips = listOf("BODY WEIGHT", "DUMBBELL", "BARBELL", "CABLE", "LEVERAGE MACHINE")

@Composable
internal fun LibraryScreen(vm: LibraryViewModel, onBack: () -> Unit, onOpen: (Exercise) -> Unit, onAdded: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding()) {
        TopBar(if (vm.pickForWorkout) "Add exercise" else "Exercises", onBack)
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(Gb.spec.surface).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(GbIcons.Search, null, tint = Gb.spec.textMuted, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (s.query.isEmpty()) Text("Search 220 exercises or muscles", style = Gb.type.body, color = Gb.spec.textMuted)
                BasicTextField(
                    s.query, vm::onQuery, singleLine = true,
                    textStyle = Gb.type.body.copy(color = Gb.spec.text), cursorBrush = SolidColor(Gb.spec.accent),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Search exercises" },
                )
            }
        }
        LazyRow(contentPadding = PaddingValues(16.dp, 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(BodyFilter.entries) { f -> ChoiceChip(f.label, s.filter == f, { vm.onFilter(f) }) }
        }
        LazyRow(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (s.profile != EquipmentProfile.COMMERCIAL_GYM) {
                item { ChoiceChip("My equipment", s.myEquipmentOnly, vm::toggleMine) }
            }
            items(equipmentChips) { e -> ChoiceChip(titleCase(e), s.equipmentOnly == e, { vm.onEquipment(e) }) }
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { Text(if (s.results.size == 1) "1 exercise" else "${s.results.size} exercises", style = Gb.type.label, color = Gb.spec.textMuted) }
            items(s.results, key = { it.id }) { e ->
                ExerciseRow(e, onClick = { onOpen(e) }, trailing = if (vm.pickForWorkout) ({
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Gb.spec.accent)
                            .clickable(role = Role.Button) { vm.add(e, onAdded) }
                            .semantics { contentDescription = "Add ${e.name}" },
                        contentAlignment = Alignment.Center,
                    ) { Icon(GbIcons.Plus, null, tint = Gb.spec.onAccent) }
                }) else null)
            }
        }
    }
}

@Composable
internal fun ExerciseRow(e: Exercise, onClick: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Gb.spec.surface).clickable(onClick = onClick).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ExerciseImage(e, Modifier.size(64.dp), showGoogleLink = false)
        Column(Modifier.weight(1f)) {
            Text(e.name, style = Gb.type.bodyStrong, color = Gb.spec.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                (e.targetMuscles.take(2).map(::titleCase) + titleCase(e.equipment.firstOrNull() ?: "")).filter { it.isNotBlank() }.joinToString(" · "),
                style = Gb.type.label, color = Gb.spec.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke()
    }
}

@Composable
internal fun ExerciseDetailScreen(vm: ExerciseDetailViewModel, onBack: () -> Unit, onAdded: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val e = s.exercise
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding()) {
        TopBar(e?.name ?: "", onBack)
        if (e == null) return@Column
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { ExerciseVideo(e, Modifier.fillMaxWidth().aspectRatio(16 / 10f)) }
            item {
                GbCard {
                    Overline("Works")
                    Text(e.targetMuscles.joinToString(", ") { titleCase(it) }, style = Gb.type.bodyStrong, color = Gb.spec.text)
                    if (e.secondaryMuscles.isNotEmpty()) {
                        Text("Also: " + e.secondaryMuscles.take(5).joinToString(", ") { titleCase(it) }, style = Gb.type.label, color = Gb.spec.textMuted)
                    }
                    Text("${e.category.label} · ${e.equipment.joinToString { titleCase(it) }}", style = Gb.type.label, color = Gb.spec.textMuted)
                }
            }
            s.target?.let { t ->
                item {
                    GbCard {
                        Overline("Next time")
                        Text(
                            (t.weightKg?.let { "${kg(it)} kg × " } ?: "") + "${t.reps.first}–${t.reps.last} reps · ${t.sets} sets",
                            style = Gb.type.number, color = Gb.spec.text,
                        )
                        Text(t.reason, style = Gb.type.label, color = Gb.spec.textMuted)
                    }
                }
            }
            if (s.records.isNotEmpty()) {
                item {
                    GbCard {
                        Overline("Your records")
                        PrType.entries.forEach { type ->
                            s.records.filter { it.type == type && type != PrType.REPS_AT_WEIGHT }.maxByOrNull { it.value }?.let { r ->
                                Row(Modifier.fillMaxWidth()) {
                                    Text(type.label, style = Gb.type.body, color = Gb.spec.textMuted, modifier = Modifier.weight(1f))
                                    Text(
                                        when (type) {
                                            PrType.VOLUME -> "${kg(r.value)} kg"
                                            else -> "${kg(r.value)} kg" + (r.reps?.let { if (type == PrType.WEIGHT) " × $it" else "" } ?: "")
                                        },
                                        style = Gb.type.bodyStrong, color = Gb.spec.text,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (!e.overview.isNullOrBlank()) item { GbCard { Text(e.overview!!, style = Gb.type.body, color = Gb.spec.text) } }
            if (e.instructions.isNotEmpty()) {
                item {
                    GbCard {
                        Overline("How to do it")
                        e.instructions.forEachIndexed { i, step ->
                            Row { Text("${i + 1}.", style = Gb.type.bodyStrong, color = Gb.spec.accent, modifier = Modifier.width(26.dp)); Text(step, style = Gb.type.body, color = Gb.spec.text) }
                        }
                    }
                }
            }
            if (e.tips.isNotEmpty()) {
                item {
                    GbCard {
                        Overline("Tips", Gb.spec.warning)
                        e.tips.take(4).forEach { Text("• $it", style = Gb.type.body, color = Gb.spec.text) }
                    }
                }
            }
            item {
                SecondaryButton("Search images on Google", onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, googleImageSearch(e.name))) }, modifier = Modifier.fillMaxWidth())
                if (e.source == ExerciseSource.EXERCISEDB) {
                    Text("Media: ExerciseDB", style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        Box(Modifier.padding(16.dp).navigationBarsPadding()) {
            PrimaryButton(if (s.workoutActive) "Add to workout" else "Start workout with this", { vm.addToWorkout(onAdded) })
        }
    }
}
