package com.blez.caloriestracker.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blez.caloriestracker.core.designsystem.Gb

@Composable
fun GbCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Gb.spec.cornerRadius))
            .background(Gb.spec.surface)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Gb.spec.accent,
            contentColor = Gb.spec.onAccent,
            disabledContainerColor = Gb.spec.surfaceHigh,
            disabledContentColor = Gb.spec.textMuted,
        ),
    ) { ButtonLabel(text) }
}

/** Shared label so primary and secondary buttons line up when placed side by side. */
@Composable
private fun ButtonLabel(text: String, color: Color = Color.Unspecified) {
    Text(
        text, color = color, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        style = Gb.type.number.copy(fontSize = 16.sp, lineHeight = 20.sp),
    )
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        border = BorderStroke(1.5.dp, Gb.spec.outline),
    ) { ButtonLabel(text, Gb.spec.text) }
}

@Composable
fun SelectableTile(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Gb.spec.surface)
            .border(2.dp, if (selected) Gb.spec.accent else Gb.spec.surfaceHigh, RoundedCornerShape(16.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        content = content,
    )
}

@Composable
fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Gb.spec.accent else Gb.spec.surface)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = Gb.type.bodyStrong, color = if (selected) Gb.spec.onAccent else Gb.spec.text)
    }
}

@Composable
fun Stepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(10.dp)).background(Gb.spec.surfaceHigh),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepButton("−", "Less", Gb.spec.text, onMinus)
        Text(value, style = Gb.type.number.copy(fontSize = Gb.type.body.fontSize), color = Gb.spec.text, modifier = Modifier.widthIn(min = 22.dp), textAlign = TextAlign.Center)
        StepButton("+", "More", Gb.spec.accent, onPlus)
    }
}

@Composable
private fun StepButton(symbol: String, description: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Text(symbol, style = Gb.type.number, color = color) }
}

@Composable
fun ProgressBar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height)).background(Gb.spec.surfaceHigh)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(height).clip(RoundedCornerShape(height)).background(color))
    }
}

@Composable
fun MacroRow(label: String, value: String, fraction: Float, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = Gb.type.label, color = Gb.spec.text)
            Text(value, style = Gb.type.label, color = Gb.spec.textMuted)
        }
        ProgressBar(fraction, color)
    }
}

@Composable
fun Overline(text: String, color: Color = Gb.spec.accent) {
    Text(text.uppercase(), style = Gb.type.overline, color = color)
}


/** Opens "Talk to Buddy". Accent-filled so it reads as the quick way in. */
@Composable
fun VoiceShortcut(onClick: () -> Unit, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 56.dp) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(16.dp)).background(Gb.spec.surface)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .semantics { contentDescription = "Speak to log or ask" },
        contentAlignment = Alignment.Center,
    ) { Icon(com.blez.caloriestracker.core.designsystem.GbIcons.Mic, null, tint = Gb.spec.accent) }
}
