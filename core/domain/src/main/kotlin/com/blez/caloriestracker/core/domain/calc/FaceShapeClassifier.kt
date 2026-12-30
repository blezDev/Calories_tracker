package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.FaceMetrics
import com.blez.caloriestracker.core.model.FaceShape

/**
 * Face shape from the face-outline points (ML Kit's FACE contour), by fixed geometry, not a model's guess.
 * Widths are measured across the outline at set heights; the ratios are compared with a prototype for each
 * shape and the nearest wins. The outline starts at the upper forehead, not the hairline, so the
 * prototypes are tuned to that.
 */
object FaceShapeClassifier {
    data class Result(val shape: FaceShape, val runnerUp: FaceShape, val metrics: FaceMetrics, val confident: Boolean)

    private data class Proto(val lw: Float, val fc: Float, val jc: Float, val cj: Float)

    private val protos = mapOf(
        FaceShape.OVAL to Proto(1.30f, 0.90f, 0.78f, 0.55f),
        FaceShape.ROUND to Proto(1.12f, 0.88f, 0.82f, 0.50f),
        FaceShape.SQUARE to Proto(1.14f, 0.93f, 0.89f, 0.64f),
        FaceShape.HEART to Proto(1.26f, 0.98f, 0.72f, 0.45f),
        FaceShape.OBLONG to Proto(1.46f, 0.92f, 0.84f, 0.58f),
        FaceShape.DIAMOND to Proto(1.30f, 0.80f, 0.72f, 0.48f),
    )

    fun classify(points: List<Pair<Float, Float>>): Result? {
        if (points.size < 16) return null
        val minY = points.minOf { it.second }
        val maxY = points.maxOf { it.second }
        val length = maxY - minY
        if (length <= 0f) return null
        fun widthAt(f: Float): Float {
            val y = minY + f * length
            val xs = ArrayList<Float>(4)
            for (i in points.indices) {
                val (x1, y1) = points[i]
                val (x2, y2) = points[(i + 1) % points.size]
                if ((y1 <= y && y2 >= y) || (y2 <= y && y1 >= y)) {
                    xs += if (y1 == y2) x1 else x1 + (y - y1) / (y2 - y1) * (x2 - x1)
                }
            }
            return if (xs.size < 2) 0f else xs.max() - xs.min()
        }
        val cheek = (8..18).maxOf { widthAt(it * 0.03f) } // 24–54% down: the widest band
        if (cheek <= 0f) return null
        val forehead = widthAt(0.15f)
        val jaw = widthAt(0.78f)
        val chin = widthAt(0.92f)
        val m = FaceMetrics(
            lengthToWidth = length / cheek,
            foreheadToCheek = forehead / cheek,
            jawToCheek = jaw / cheek,
            chinToJaw = if (jaw > 0f) chin / jaw else 0f,
        )
        return classify(m)
    }

    fun classify(m: FaceMetrics): Result {
        fun d(p: Proto): Float {
            fun sq(x: Float) = x * x
            return 4f * sq((m.lengthToWidth - p.lw) / 0.10f) + 3f * sq((m.foreheadToCheek - p.fc) / 0.06f) +
                3f * sq((m.jawToCheek - p.jc) / 0.06f) + 2f * sq((m.chinToJaw - p.cj) / 0.08f)
        }
        val ranked = protos.entries.sortedBy { d(it.value) }
        val best = ranked[0]
        val second = ranked[1]
        return Result(best.key, second.key, m, confident = d(second.value) - d(best.value) > 3f)
    }
}
