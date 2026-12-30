package com.blez.caloriestracker.core.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.padding
import com.blez.caloriestracker.core.designsystem.Gb

/** Progress ring used for kcal (or protein in protein-first mode). */
@Composable
fun ProgressRing(
    fraction: Float,
    centerValue: String,
    centerLabel: String,
    description: String,
    modifier: Modifier = Modifier,
    size: Dp = 140.dp,
    stroke: Dp = 14.dp,
    color: Color = Gb.spec.accent,
) {
    val animated by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(700), label = "ring")
    val track = Gb.spec.surfaceHigh
    Box(modifier.size(size).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val s = Stroke(width = stroke.toPx(), cap = StrokeCap.Round)
            val inset = stroke.toPx() / 2
            val arcSize = androidx.compose.ui.geometry.Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
            drawArc(track, 0f, 360f, false, topLeft, arcSize, style = s)
            drawArc(color, -90f, 360f * animated, false, topLeft, arcSize, style = s)
        }
        Column(Modifier.padding(horizontal = stroke + 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Shrinks to fit wide display fonts (e.g. monospace themes) inside the ring.
            androidx.compose.foundation.text.BasicText(
                centerValue, style = Gb.type.bigNumber.copy(color = Gb.spec.text), maxLines = 1,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = Gb.type.bigNumber.fontSize),
            )
            Text(centerLabel, style = Gb.type.label, color = Gb.spec.textMuted)
        }
    }
}
