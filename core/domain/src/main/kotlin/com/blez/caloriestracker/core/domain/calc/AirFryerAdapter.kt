package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.AirFryerSpec
import com.blez.caloriestracker.core.model.RecipeCategory
import kotlin.math.roundToInt

/**
 * Turns an oven or stove method into an air-fryer one by standard rules:
 * oven → about 20 °C lower and 20% less time; stove/fry → 190 °C at 80% of the cook time.
 * Oil quantities are cut to a spray. Results are labelled "adapted".
 */
object AirFryerAdapter {
    private val ovenTemp = Regex("""(\d{3})\s*°?\s*(C|F)\b""", RegexOption.IGNORE_CASE)
    private val deepFry = Regex("""deep[- ]?fry|deep fried|fry until|shallow fry""", RegexOption.IGNORE_CASE)
    private val oilLine = Regex("""(\d+(\.\d+)?)\s*(cups?|tbsp|tablespoons?)\s+(of\s+)?(vegetable |sunflower |canola |mustard |olive )?oil""", RegexOption.IGNORE_CASE)

    /** True for dishes that can't be air-fried themselves (dal, soup, rice); shown only as sides. */
    fun notAirFryable(name: String, category: RecipeCategory?): Boolean =
        Regex("""\b(dal|daal|soup|rasam|sambar|biryani|pulao|rice|kheer|lassi|raita|chutney|curry)\b""", RegexOption.IGNORE_CASE).containsMatchIn(name) &&
            category != RecipeCategory.STARTER

    fun spec(steps: List<String>, cookMin: Int): AirFryerSpec {
        val text = steps.joinToString(" ")
        val m = ovenTemp.find(text)
        val (temp, minutes) = if (m != null) {
            val raw = m.groupValues[1].toInt()
            val c = if (m.groupValues[2].equals("F", true)) ((raw - 32) / 1.8).roundToInt() else raw
            ((c - 20).coerceIn(150, 200) / 5 * 5) to (cookMin * 0.8).roundToInt()
        } else {
            190 to (cookMin * 0.8).roundToInt()
        }
        val mins = minutes.coerceIn(6, 40)
        return AirFryerSpec(tempC = temp, minutes = mins, tray = deepFry.containsMatchIn(text).not() && text.contains("batter", true), preheat = true, flipAtMin = (mins / 2).takeIf { mins >= 8 })
    }

    /** Rewrites oil-heavy lines and frying steps for the air fryer. */
    fun step(text: String, spec: AirFryerSpec): String {
        var t = oilLine.replace(text) { "1 tsp oil (spray)" }
        if (deepFry.containsMatchIn(t)) t = "Spray lightly with oil and air fry at ${spec.tempC} °C for about ${spec.minutes} min, turning halfway (instead of frying)."
        t = ovenTemp.replace(t) { "${spec.tempC} °C (air fryer)" }
        return t
    }
}
