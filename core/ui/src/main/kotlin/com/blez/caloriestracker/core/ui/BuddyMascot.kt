package com.blez.caloriestracker.core.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.blez.caloriestracker.core.designsystem.Gb

enum class BuddyMood { HAPPY, CHEER, SLEEPY, SAD }

/** Placeholder vector of "Buddy", the original kettlebell mascot (Lottie versions replace it later). */
@Composable
fun BuddyMascot(mood: BuddyMood, modifier: Modifier = Modifier, size: Dp = 60.dp) {
    val body = Gb.spec.accent
    val dark = Gb.spec.background
    val handle = Gb.spec.outline
    val light = Gb.spec.text
    Canvas(modifier.size(size).semantics { contentDescription = "Buddy the mascot, ${mood.name.lowercase()}" }) {
        val sx = this.size.width / 60f
        val sy = this.size.height / 64f
        fun o(x: Float, y: Float) = Offset(x * sx, y * sy)
        val handlePath = Path().apply {
            moveTo(22 * sx, 10 * sy)
            cubicTo(22 * sx, 3 * sy, 38 * sx, 3 * sy, 38 * sx, 10 * sy)
            lineTo(38 * sx, 15 * sy); lineTo(33 * sx, 15 * sy); lineTo(33 * sx, 11 * sy)
            cubicTo(33 * sx, 9 * sy, 27 * sx, 9 * sy, 27 * sx, 11 * sy)
            lineTo(27 * sx, 15 * sy); lineTo(22 * sx, 15 * sy); close()
        }
        drawPath(handlePath, handle)
        val bodyPath = Path().apply {
            moveTo(30 * sx, 14 * sy)
            cubicTo(47 * sx, 14 * sy, 55 * sx, 26 * sy, 55 * sx, 40 * sy)
            cubicTo(55 * sx, 54 * sy, 45 * sx, 62 * sy, 30 * sx, 62 * sy)
            cubicTo(15 * sx, 62 * sy, 5 * sx, 54 * sy, 5 * sx, 40 * sy)
            cubicTo(5 * sx, 26 * sy, 13 * sx, 14 * sy, 30 * sx, 14 * sy); close()
        }
        drawPath(bodyPath, body)
        if (mood == BuddyMood.SLEEPY) {
            drawLine(dark, o(18f, 36f), o(26f, 36f), 3 * sx, StrokeCap.Round)
            drawLine(dark, o(34f, 36f), o(42f, 36f), 3 * sx, StrokeCap.Round)
        } else {
            drawCircle(dark, 4 * sx, o(22f, 36f)); drawCircle(dark, 4 * sx, o(38f, 36f))
            drawCircle(light, 1.3f * sx, o(23.3f, 34.6f)); drawCircle(light, 1.3f * sx, o(39.3f, 34.6f))
        }
        val mouth = Path().apply {
            when (mood) {
                BuddyMood.SAD -> { moveTo(23 * sx, 50 * sy); cubicTo(26 * sx, 45 * sy, 34 * sx, 45 * sy, 37 * sx, 50 * sy) }
                BuddyMood.CHEER -> { moveTo(22 * sx, 45 * sy); cubicTo(25 * sx, 53 * sy, 35 * sx, 53 * sy, 38 * sx, 45 * sy) }
                else -> { moveTo(23 * sx, 46 * sy); cubicTo(26 * sx, 51 * sy, 34 * sx, 51 * sy, 37 * sx, 46 * sy) }
            }
        }
        drawPath(mouth, dark, style = Stroke(3 * sx, cap = StrokeCap.Round))
        if (mood == BuddyMood.CHEER) {
            drawCircle(Color(0x33FFFFFF), 3 * sx, o(14f, 44f)); drawCircle(Color(0x33FFFFFF), 3 * sx, o(46f, 44f))
        }
    }
}
