package com.blez.caloriestracker.core.ui

import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Region
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.model.BodyArea
import com.blez.caloriestracker.core.model.Joint
import com.blez.caloriestracker.core.model.MuscleGroup

/*
 * Our own stylised figures: each view is drawn in a 200 × 440 box, left half only, then mirrored.
 * Front view on the left, back view on the right, 20 units apart.
 */
private const val VIEW_W = 200f
private const val VIEW_H = 440f
private const val GAP = 20f
private const val TOTAL_W = VIEW_W * 2 + GAP

private class Shape(val area: BodyArea, val back: Boolean, val path: Path)

private fun m(g: MuscleGroup) = BodyArea.Muscle(g)

private val FRONT = listOf(
    m(MuscleGroup.NECK) to "M92 52 L100 52 L100 66 L90 64 Z",
    m(MuscleGroup.TRAPS) to "M90 62 L100 66 L100 70 L72 74 Z",
    m(MuscleGroup.FRONT_DELTS) to "M72 75 Q58 76 54 92 Q62 97 70 96 L76 80 Z",
    m(MuscleGroup.SIDE_DELTS) to "M54 93 Q49 100 50 110 L57 106 Q58 100 62 97 Z",
    m(MuscleGroup.CHEST) to "M99 76 L78 78 Q71 92 74 110 Q86 118 99 114 Z",
    m(MuscleGroup.BICEPS) to "M56 108 Q50 124 52 142 L63 143 Q68 126 67 104 Z",
    m(MuscleGroup.FOREARMS) to "M52 147 Q46 168 48 192 L58 192 Q64 168 64 147 Z",
    m(MuscleGroup.ABS) to "M99 119 L85 119 Q82 152 87 186 L99 192 Z",
    m(MuscleGroup.OBLIQUES) to "M82 117 L75 115 Q72 142 78 170 L85 182 Q80 150 82 117 Z",
    m(MuscleGroup.QUADS) to "M85 194 L73 200 Q66 240 74 296 L91 298 Q95 266 90 236 Q88 214 85 194 Z",
    m(MuscleGroup.ADDUCTORS) to "M88 204 Q92 232 96 262 L99 262 L99 202 Z",
    m(MuscleGroup.CALVES) to "M75 318 Q70 350 76 392 L88 392 Q92 350 90 318 Z",
)

private val BACK = listOf(
    m(MuscleGroup.NECK) to "M92 52 L100 52 L100 62 L90 62 Z",
    m(MuscleGroup.TRAPS) to "M100 62 L88 64 L70 74 L86 86 L100 122 Z",
    m(MuscleGroup.REAR_DELTS) to "M70 75 Q55 78 53 96 L66 98 L75 84 Z",
    m(MuscleGroup.SIDE_DELTS) to "M53 97 Q49 104 50 110 L58 106 L66 99 Z",
    m(MuscleGroup.LATS) to "M86 89 L74 96 Q76 130 92 160 L99 150 L99 126 Z",
    m(MuscleGroup.LOWER_BACK) to "M99 153 L92 163 Q90 176 92 188 L99 190 Z",
    m(MuscleGroup.TRICEPS) to "M51 110 Q48 126 52 142 L63 143 Q67 122 66 100 Z",
    m(MuscleGroup.FOREARMS) to "M52 147 Q46 168 48 192 L58 192 Q64 168 64 147 Z",
    m(MuscleGroup.GLUTES) to "M99 192 L84 194 Q72 206 76 226 Q88 236 99 232 Z",
    m(MuscleGroup.HAMSTRINGS) to "M76 232 Q70 264 76 298 L92 298 Q97 262 96 236 Z",
    m(MuscleGroup.CALVES) to "M74 316 Q66 344 74 374 Q82 382 90 374 Q94 344 90 316 Z",
)

/** Non-interactive parts that complete the silhouette (hands, knees, feet). */
private val FRONT_FILL = listOf(
    "M48 193 Q44 206 47 216 L57 216 Q60 204 58 193 Z",
    "M76 299 L91 299 Q93 308 90 317 L75 317 Q72 308 76 299 Z",
    "M76 393 L88 393 Q93 403 91 410 L71 410 Q72 401 76 393 Z",
    "M88 186 L99 193 L99 202 L86 196 Z",
)
private val BACK_FILL = listOf(
    "M48 193 Q44 206 47 216 L57 216 Q60 204 58 193 Z",
    "M77 299 L92 299 Q94 307 90 315 L75 315 Q73 307 77 299 Z",
    "M76 378 L89 378 Q93 398 91 410 L71 410 Q72 394 76 378 Z",
)

private val fillers: List<Pair<Boolean, Path>> by lazy {
    fun build(list: List<String>, back: Boolean) = list.map { d ->
        val left = PathParser().parsePathString(d).toPath().asAndroidPath()
        val right = Path(left).apply { transform(Matrix().apply { setScale(-1f, 1f, VIEW_W / 2, 0f) }) }
        back to Path(left).apply { addPath(right) }
    }
    build(FRONT_FILL, false) + build(BACK_FILL, true)
}

/** Joint markers: (joint, back view?, x, y) in view units; each is mirrored except the midline ones. */
private val JOINTS = listOf(
    Triple(Joint.SHOULDER, false, Offset(64f, 82f)),
    Triple(Joint.ELBOW, false, Offset(58f, 145f)),
    Triple(Joint.WRIST, false, Offset(53f, 196f)),
    Triple(Joint.HIP, false, Offset(80f, 196f)),
    Triple(Joint.KNEE, false, Offset(83f, 308f)),
    Triple(Joint.ANKLE, false, Offset(82f, 400f)),
)
private val MIDLINE_JOINTS = listOf(
    Triple(Joint.NECK, true, Offset(100f, 58f)),
    Triple(Joint.LOWER_BACK, true, Offset(100f, 178f)),
)
private const val JOINT_R = 7f

private val shapes: List<Shape> by lazy {
    fun build(list: List<Pair<BodyArea, String>>, back: Boolean) = list.flatMap { (area, d) ->
        val left = PathParser().parsePathString(d).toPath().asAndroidPath()
        val right = Path(left).apply { transform(Matrix().apply { setScale(-1f, 1f, VIEW_W / 2, 0f) }) }
        val both = Path(left).apply { addPath(right) }
        listOf(Shape(area, back, both))
    }
    build(FRONT, false) + build(BACK, true)
}

private fun jointPoints(): List<Triple<Joint, Boolean, Offset>> =
    JOINTS.flatMap { (j, back, p) -> listOf(Triple(j, back, p), Triple(j, back, Offset(VIEW_W - p.x, p.y))) } + MIDLINE_JOINTS

/**
 * Front and back body diagram. [fill] colours each muscle; joints are drawn when [showJoints].
 * [onTap] gets the muscle or joint under the finger.
 */
/** Colour for an untrained / unmarked muscle, so callers can fall back to it. */
@Composable
fun bodyBaseColor(): Color = androidx.compose.ui.graphics.lerp(Gb.spec.surfaceHigh, Gb.spec.outline, 0.55f)

@Composable
fun BodyDiagram(
    modifier: Modifier = Modifier,
    fill: (MuscleGroup) -> Color,
    outline: (MuscleGroup) -> Color? = { null },
    showJoints: Boolean = false,
    jointFill: (Joint) -> Color = { Color.Transparent },
    description: String = "Body diagram",
    onTap: ((BodyArea) -> Unit)? = null,
) {
    // Untrained muscles must still stand out from the card behind them.
    val base = androidx.compose.ui.graphics.lerp(Gb.spec.surfaceHigh, Gb.spec.outline, 0.55f)
    val headColor = Gb.spec.surfaceHigh
    val jointRing = Gb.spec.textMuted
    Canvas(
        modifier.aspectRatio(TOTAL_W / VIEW_H)
            .semantics { contentDescription = description }
            .then(
                if (onTap == null) Modifier else Modifier.pointerInput(showJoints) {
                    detectTapGestures { pos ->
                        val scale = size.width / TOTAL_W
                        val ux = pos.x / scale
                        val uy = pos.y / scale
                        val back = ux > VIEW_W + GAP / 2
                        val vx = if (back) ux - VIEW_W - GAP else ux
                        // Joints first: they sit on top and are small targets.
                        if (showJoints) {
                            val hit = jointPoints().filter { it.second == back }
                                .minByOrNull { (_, _, p) -> (p.x - vx) * (p.x - vx) + (p.y - uy) * (p.y - uy) }
                            if (hit != null) {
                                val d = (hit.third.x - vx) * (hit.third.x - vx) + (hit.third.y - uy) * (hit.third.y - uy)
                                if (d <= (JOINT_R * 2.2f) * (JOINT_R * 2.2f)) { onTap(BodyArea.JointArea(hit.first)); return@detectTapGestures }
                            }
                        }
                        val shape = shapes.firstOrNull { s -> s.back == back && s.contains(vx, uy) }
                        if (shape != null) onTap(shape.area)
                    }
                },
            ),
    ) {
        val scale = size.width / TOTAL_W
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            listOf(false, true).forEach { back ->
                translate(left = if (back) VIEW_W + GAP else 0f) {
                    drawOval(headColor, Offset(80f, 6f), androidx.compose.ui.geometry.Size(40f, 46f))
                    fillers.filter { it.first == back }.forEach { drawPath(it.second.asComposePath(), headColor) }
                    shapes.filter { it.back == back }.forEach { s ->
                        val g = (s.area as BodyArea.Muscle).group
                        val p = s.path.asComposePath()
                        drawPath(p, fill(g).takeIf { it != Color.Unspecified } ?: base)
                        drawPath(p, Color.Black.copy(alpha = 0.35f), style = Stroke(width = 1.2f))
                        outline(g)?.let { drawPath(p, it, style = Stroke(width = 2.5f)) }
                    }
                    if (showJoints) {
                        jointPoints().filter { it.second == back }
                            .forEach { (j, _, p) ->
                                drawCircle(jointFill(j), JOINT_R, p)
                                drawCircle(jointRing, JOINT_R, p, style = Stroke(1.5f))
                            }
                    }
                }
            }
        }
    }
}

private fun Shape.contains(x: Float, y: Float): Boolean {
    val bounds = RectF()
    path.computeBounds(bounds, true)
    if (!bounds.contains(x, y)) return false
    val r = Region()
    r.setPath(path, Region(bounds.left.toInt() - 1, bounds.top.toInt() - 1, bounds.right.toInt() + 1, bounds.bottom.toInt() + 1))
    return r.contains(x.toInt(), y.toInt())
}
