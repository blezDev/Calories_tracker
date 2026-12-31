package com.blez.caloriestracker.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import com.blez.caloriestracker.core.designsystem.Gb
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * A short confetti burst from the top centre, in theme colours. Change [key] to fire it again;
 * [onDone] runs when the pieces have fallen.
 */
@Composable
fun Confetti(key: Any, modifier: Modifier = Modifier, pieces: Int = 90, durationMs: Int = 2400, onDone: () -> Unit = {}) {
    val colors = listOf(Gb.spec.accent, Gb.spec.water, Gb.spec.warning, Gb.spec.danger, Gb.spec.text)
    val parts = remember(key) {
        val r = Random(key.hashCode())
        List(pieces) {
            val angle = Math.toRadians(r.nextDouble(200.0, 340.0))
            val speed = r.nextDouble(0.55, 1.25)
            Piece(
                vx = (cos(angle) * speed).toFloat(), vy = (sin(angle) * speed).toFloat(),
                spin = r.nextFloat() * 720f - 360f, w = r.nextFloat() * 10f + 8f, h = r.nextFloat() * 6f + 5f,
                color = colors[r.nextInt(colors.size)],
            )
        }
    }
    val t = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        t.snapTo(0f)
        t.animateTo(1f, tween(durationMs, easing = LinearEasing))
        onDone()
    }
    Canvas(modifier.fillMaxSize()) {
        val p = t.value
        if (p >= 1f) return@Canvas
        val origin = Offset(size.width / 2f, size.height * 0.28f)
        val scale = size.minDimension * 0.9f
        parts.forEach { c ->
            // Burst outwards, then gravity pulls everything down.
            val x = origin.x + c.vx * scale * p
            val y = origin.y + c.vy * scale * p + 1.6f * scale * p * p
            val alpha = (1f - p * p).coerceIn(0f, 1f)
            rotate(c.spin * p, Offset(x, y)) {
                drawRect(c.color.copy(alpha = alpha), Offset(x - c.w / 2, y - c.h / 2), Size(c.w, c.h))
            }
        }
    }
}

private class Piece(val vx: Float, val vy: Float, val spin: Float, val w: Float, val h: Float, val color: Color)
