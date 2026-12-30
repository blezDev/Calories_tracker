package com.blez.caloriestracker.feature.workout.impl.heatmap

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.domain.calc.MuscleLoad
import com.blez.caloriestracker.core.domain.calc.MuscleLoadCalc
import com.blez.caloriestracker.core.domain.usecase.ObserveMuscleLoad
import com.blez.caloriestracker.core.model.BodyArea
import com.blez.caloriestracker.core.model.MuscleGroup
import com.blez.caloriestracker.core.ui.BodyDiagram
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.feature.workout.impl.TopBar
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class HeatmapViewModel @Inject constructor(load: ObserveMuscleLoad) : ViewModel() {
    val load: StateFlow<MuscleLoad?> = load().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** Colour for a muscle: grey when untouched, rising to the accent at a full week's dose. */
internal fun heatColor(load: MuscleLoad?, g: MuscleGroup, base: Color, accent: Color): Color {
    val v = load?.of(g) ?: 0.0
    if (v <= 0.0) return base
    val t = (v / MuscleLoadCalc.FULL_WEEK).coerceIn(0.0, 1.0).toFloat()
    return lerp(lerp(base, accent, 0.30f), accent, t)
}

/** Small diagram for the Train screen. */
@Composable
internal fun HeatmapPreview(load: MuscleLoad?, modifier: Modifier = Modifier) {
    val recovering = Gb.spec.warning
    val base = com.blez.caloriestracker.core.ui.bodyBaseColor()
    val accent = Gb.spec.accent
    BodyDiagram(
        modifier,
        fill = { heatColor(load, it, base, accent) },
        outline = { if (load != null && it in load.recovering) recovering else null },
        description = "Muscles trained this week",
    )
}

@Composable
internal fun HeatmapScreen(vm: HeatmapViewModel, onBack: () -> Unit) {
    val load by vm.load.collectAsStateWithLifecycle()
    var picked by remember { mutableStateOf<MuscleGroup?>(null) }
    val recovering = Gb.spec.warning
    val base = com.blez.caloriestracker.core.ui.bodyBaseColor()
    val accent = Gb.spec.accent
    val pickedColor = Gb.spec.text
    Column(Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding()) {
        TopBar("Muscle map", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Last 7 days. Tap a muscle for details.", style = Gb.type.label, color = Gb.spec.textMuted)
            BodyDiagram(
                Modifier.fillMaxWidth(),
                fill = { if (it == picked) pickedColor else heatColor(load, it, base, accent) },
                outline = { if (load?.recovering?.contains(it) == true) recovering else null },
                description = "Muscle map for the last 7 days",
                onTap = { area -> (area as? BodyArea.Muscle)?.let { picked = it.group } },
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Legend(com.blez.caloriestracker.core.ui.bodyBaseColor(), "Not trained")
                Legend(Gb.spec.accent.copy(alpha = 0.45f), "Some")
                Legend(Gb.spec.accent, "Full week")
                Legend(Color.Transparent, "Recovering", ring = recovering)
            }
            picked?.let { g ->
                val v = load?.of(g) ?: 0.0
                GbCard {
                    Overline(g.label)
                    Text(
                        if (v == 0.0) "Not trained in the last 7 days." else "${"%.1f".format(v).removeSuffix(".0")} hard sets this week (helpers count half).",
                        style = Gb.type.body, color = Gb.spec.text,
                    )
                    if (load?.recovering?.contains(g) == true) {
                        Text("Trained hard in the last 48 hours: give it a day before going heavy again.", style = Gb.type.label, color = recovering)
                    }
                }
            }
            val l = load
            if (l != null) {
                val untouched = MuscleGroup.entries.filter { l.of(it) == 0.0 && it != MuscleGroup.NECK }
                if (untouched.isNotEmpty()) {
                    GbCard {
                        Overline("Missing this week")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            untouched.forEach { Chip(it.label) }
                        }
                    }
                }
                val top = MuscleGroup.entries.filter { l.of(it) > 0 }.sortedByDescending { l.of(it) }
                if (top.isNotEmpty()) {
                    GbCard {
                        Overline("Sets per muscle")
                        top.forEach { g ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(g.label, style = Gb.type.body, color = Gb.spec.text)
                                Text("%.1f".format(l.of(g)).removeSuffix(".0"), style = Gb.type.bodyStrong, color = Gb.spec.text)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Legend(color: Color, label: String, ring: Color? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.size(14.dp).clip(CircleShape).background(color)
                .then(if (ring != null) Modifier.background(Color.Transparent).padding(0.dp) else Modifier),
        ) {
            if (ring != null) Box(Modifier.size(14.dp).clip(CircleShape).background(ring.copy(alpha = 0.9f)).padding(3.dp).clip(CircleShape).background(Gb.spec.surface))
        }
        Text(label, style = Gb.type.label, color = Gb.spec.textMuted)
    }
}

@Composable
private fun Chip(text: String) {
    Text(
        text, style = Gb.type.label, color = Gb.spec.text,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Gb.spec.surfaceHigh).padding(horizontal = 10.dp, vertical = 6.dp),
    )
}
