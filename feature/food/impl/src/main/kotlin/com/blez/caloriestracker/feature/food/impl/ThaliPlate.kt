package com.blez.caloriestracker.feature.food.impl

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.blez.caloriestracker.core.model.Food
import com.blez.caloriestracker.core.model.FoodCategory
import com.blez.caloriestracker.core.model.PlateSlot
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val Steel = Color(0xFF8E968E)
private val SteelLight = Color(0xFFB9C0B9)
private val RotiColor = Color(0xFFD9A55B)
private val RotiSpot = Color(0xFFB07A35)
private val RiceColor = Color(0xFFF1EEE4)
private val DalColor = Color(0xFFE7B53C)
private val SabziColor = Color(0xFF7FA24A)
private val CurdColor = Color(0xFFF5F3EC)
private val CurryColor = Color(0xFFC8622D)
private val SaladGreen = Color(0xFF6BBF59)
private val SaladRed = Color(0xFFE2573B)
private val SideColor = Color(0xFFCC8C3A)

/**
 * Steel thali that redraws as portions change: more rotis stack up, the rice mound grows,
 * katoris fill to their portion level, salad and sides scale. Everything springs to its new size.
 */
@Composable
fun ThaliPlate(plate: Map<Food, Double>, modifier: Modifier = Modifier) {
    val rotis = plate.filterKeys { it.plateSlot == PlateSlot.ROTI }.values.sum()
    val rice = plate.filterKeys { it.plateSlot == PlateSlot.RICE }.values.sum()
    val katoris = plate.filterKeys { it.plateSlot == PlateSlot.KATORI }.entries.take(3).map { it.key to it.value }
    val salad = plate.filterKeys { it.plateSlot == PlateSlot.SALAD }.values.sum()
    val side = plate.filterKeys { it.plateSlot == PlateSlot.SIDE }.values.sum()

    val riceA by animateFloatAsState(min(rice.toFloat(), 3f), spring(dampingRatio = 0.6f), label = "rice")
    val saladA by animateFloatAsState(min(salad.toFloat(), 3f), spring(dampingRatio = 0.6f), label = "salad")
    val sideA by animateFloatAsState(min(side.toFloat(), 4f), spring(dampingRatio = 0.6f), label = "side")
    val k1 by animateFloatAsState(katoris.getOrNull(0)?.second?.toFloat()?.coerceAtMost(3f) ?: 0f, spring(dampingRatio = 0.6f), label = "k1")
    val k2 by animateFloatAsState(katoris.getOrNull(1)?.second?.toFloat()?.coerceAtMost(3f) ?: 0f, spring(dampingRatio = 0.6f), label = "k2")
    val k3 by animateFloatAsState(katoris.getOrNull(2)?.second?.toFloat()?.coerceAtMost(3f) ?: 0f, spring(dampingRatio = 0.6f), label = "k3")
    val katoriFill = listOf(k1, k2, k3)
    val katoriColors = katoris.map { colorFor(it.first) }
    val rotiCount = rotis.toInt().coerceAtMost(6)

    val description = if (plate.isEmpty()) "Empty thali" else
        "Thali with " + plate.entries.joinToString { "${fmt(it.value)} ${it.key.name}" }

    Canvas(modifier.fillMaxWidth().aspectRatio(1.25f).semantics { contentDescription = description }) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = size.height * 0.47f
        // Plate rim + base
        drawCircle(SteelLight, r, c)
        drawCircle(Steel, r * 0.9f, c)
        drawCircle(SteelLight.copy(alpha = 0.35f), r * 0.86f, c, style = Stroke(r * 0.02f))

        // Katoris along the top arc (empty bowls are always shown)
        val bowlR = r * 0.22f
        for (i in 0 until 3) {
            val ang = Math.toRadians(-150.0 + i * 60.0)
            val pos = Offset(c.x + (r * 0.58f * cos(ang)).toFloat(), c.y + (r * 0.58f * sin(ang)).toFloat())
            drawKatori(pos, bowlR, katoriFill[i], katoriColors.getOrNull(i) ?: DalColor)
        }

        // Rice mound bottom-left
        if (riceA > 0.01f) {
            val rr = r * (0.14f + 0.07f * riceA)
            val rc = Offset(c.x - r * 0.33f, c.y + r * 0.35f)
            drawOval(RiceColor, Offset(rc.x - rr * 1.2f, rc.y - rr * 0.8f), Size(rr * 2.4f, rr * 1.6f))
            repeat((8 * riceA).toInt()) { i ->
                val a = i * 0.9f
                drawCircle(Color(0xFFDCD7C6), rr * 0.06f, Offset(rc.x + cos(a) * rr * 0.7f, rc.y + sin(a) * rr * 0.4f))
            }
        }

        // Roti stack bottom-right, one disc per roti
        val rotiR = r * 0.2f
        val rotiBase = Offset(c.x + r * 0.33f, c.y + r * 0.38f)
        for (i in 0 until rotiCount) {
            val o = Offset(rotiBase.x - i * r * 0.03f, rotiBase.y - i * r * 0.035f)
            drawOval(RotiSpot, Offset(o.x - rotiR, o.y - rotiR * 0.62f + r * 0.012f), Size(rotiR * 2, rotiR * 1.24f))
            drawOval(RotiColor, Offset(o.x - rotiR, o.y - rotiR * 0.62f), Size(rotiR * 2, rotiR * 1.24f))
            drawCircle(RotiSpot, rotiR * 0.08f, Offset(o.x - rotiR * 0.3f, o.y - rotiR * 0.1f))
            drawCircle(RotiSpot, rotiR * 0.06f, Offset(o.x + rotiR * 0.35f, o.y + rotiR * 0.15f))
        }

        // Salad wedge centre
        if (saladA > 0.01f) {
            val s = r * (0.06f + 0.035f * saladA)
            val sc = Offset(c.x, c.y + r * 0.05f)
            drawCircle(SaladGreen, s, Offset(sc.x - s * 0.8f, sc.y))
            drawCircle(SaladRed, s * 0.8f, Offset(sc.x + s * 0.7f, sc.y - s * 0.3f))
            drawCircle(Color(0xFFF2F0E6), s * 0.6f, Offset(sc.x + s * 0.2f, sc.y + s * 0.7f))
        }

        // Side items (snacks, protein) as small pieces at the plate's edge
        val pieces = (sideA * 2).toInt()
        for (i in 0 until pieces) {
            val ang = Math.toRadians(160.0 + i * 14.0)
            val p = Offset(c.x + (r * 0.75f * cos(ang)).toFloat(), c.y + (r * 0.75f * sin(ang)).toFloat())
            rotate(i * 25f, p) {
                drawRoundRect(SideColor, Offset(p.x - r * 0.05f, p.y - r * 0.035f), Size(r * 0.1f, r * 0.07f), androidx.compose.ui.geometry.CornerRadius(r * 0.02f))
            }
        }
    }
}

private fun DrawScope.drawKatori(center: Offset, radius: Float, portions: Float, fill: Color) {
    drawCircle(SteelLight, radius, center)
    drawCircle(Color(0xFF6F776F), radius * 0.86f, center)
    if (portions > 0.01f) {
        // Fill level: 1 portion ≈ 60% of the bowl, capped at full.
        val level = (0.35f + 0.25f * portions).coerceAtMost(1f)
        drawCircle(fill, radius * 0.86f * level, center)
        drawCircle(Color.White.copy(alpha = 0.18f), radius * 0.86f * level * 0.35f, Offset(center.x - radius * 0.2f, center.y - radius * 0.2f))
    }
}

private fun colorFor(food: Food): Color {
    val n = food.name.lowercase()
    return when {
        food.category == FoodCategory.CURD -> CurdColor
        food.category == FoodCategory.SABZI && ("palak" in n || "saag" in n) -> Color(0xFF4E7D33)
        food.category == FoodCategory.SABZI && ("paneer" in n || "butter" in n) -> CurryColor
        food.category == FoodCategory.SABZI -> SabziColor
        "rajma" in n || "chole" in n || "makhani" in n -> Color(0xFF9A4A26)
        food.category == FoodCategory.DAL -> DalColor
        else -> CurryColor
    }
}

internal fun fmt(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else "%.1f".format(v)
