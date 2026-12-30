package com.blez.caloriestracker.feature.onboarding.impl.steps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.SelectableTile
import com.blez.caloriestracker.core.ui.Stepper
import kotlin.math.roundToInt

/** Big number with − / + for fine steps and a slider for big jumps. No keyboard needed. */
@Composable
internal fun NumberField(
    label: String,
    display: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    unitToggle: (@Composable () -> Unit)? = null,
    onValue: (Float) -> Unit,
) {
    GbCard {
        if (unitToggle != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.weight(1f))
                unitToggle()
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (unitToggle == null) Text(label, style = Gb.type.label, color = Gb.spec.textMuted)
                Text(display, style = Gb.type.bigNumber, color = Gb.spec.text)
            }
            Stepper("", { onValue((value - step).coerceIn(range)) }, { onValue((value + step).coerceIn(range)) })
        }
        Slider(
            value = value,
            onValueChange = { onValue(((it / step).roundToInt() * step).coerceIn(range)) },
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = Gb.spec.accent, activeTrackColor = Gb.spec.accent, inactiveTrackColor = Gb.spec.surfaceHigh),
            modifier = Modifier.semantics { contentDescription = "$label: $display" },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> Chips(options: List<T>, selected: (T) -> Boolean, label: (T) -> String, onClick: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> ChoiceChip(label(o), selected(o), { onClick(o) }) }
    }
}

@Composable
internal fun Tile(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit) {
    SelectableTile(selected, onClick) {
        Text(title, style = Gb.type.bodyStrong, color = Gb.spec.text)
        if (subtitle != null) Text(subtitle, style = Gb.type.label, color = Gb.spec.textMuted)
    }
}

@Composable
internal fun SectionLabel(text: String) {
    Text(text, style = Gb.type.bodyStrong, color = Gb.spec.text, modifier = Modifier.fillMaxWidth())
}

internal fun kgText(kg: Double, imperial: Boolean) =
    if (imperial) "${(kg * 2.20462).roundToInt()} lb" else "%.1f kg".format(kg).replace(".0 kg", " kg")

/** Weekly rates need two decimals (0.25 kg, not 0.3). */
internal fun rateText(kg: Double, imperial: Boolean) =
    if (imperial) "%.1f lb".format(kg * 2.20462) else "%.2f".format(kg).trimEnd('0').trimEnd('.') + " kg"

internal fun cmText(cm: Double, imperial: Boolean): String {
    if (!imperial) return "${cm.roundToInt()} cm"
    val inches = (cm / 2.54).roundToInt()
    return "${inches / 12}′ ${inches % 12}″"
}

internal fun hm(minute: Int, use24Hour: Boolean = true): String {
    val h = Math.floorMod(minute / 60, 24)
    val m = Math.floorMod(minute, 60)
    if (use24Hour) return "%02d:%02d".format(h, m)
    val h12 = if (h % 12 == 0) 12 else h % 12
    return "%d:%02d %s".format(h12, m, if (h < 12) "AM" else "PM")
}
