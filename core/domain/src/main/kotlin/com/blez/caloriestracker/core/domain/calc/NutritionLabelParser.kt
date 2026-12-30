package com.blez.caloriestracker.core.domain.calc

import kotlin.math.abs

/** One recognised text line with its box on the photo (pixels). */
data class OcrLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val cy: Int get() = (top + bottom) / 2
    val height: Int get() = bottom - top
}

enum class LabelField { KCAL, PROTEIN, CARBS, FAT, SUGAR, FIBRE, SODIUM, SERVING }

/** Values per 100 g (or ml). [unsure] fields were read with low confidence and should be checked. */
data class LabelReading(
    val kcal: Double? = null,
    val proteinG: Double? = null,
    val carbsG: Double? = null,
    val fatG: Double? = null,
    val sugarG: Double? = null,
    val fibreG: Double? = null,
    val servingG: Double? = null,
    val liquid: Boolean = false,
    /** True when only per-serving numbers were found and were scaled to 100 g. */
    val fromServing: Boolean = false,
    val unsure: Set<LabelField> = emptySet(),
    val nameGuess: String? = null,
) {
    val found: Int get() = listOfNotNull(kcal, proteinG, carbsG, fatG).size
}

/**
 * Reads an Indian/international nutrition table from OCR lines.
 * Handles "per 100 g" and "per serve" columns, kJ vs kcal, numbers split from their labels into
 * separate OCR blocks (matched by row height), Hindi keywords, and common OCR slips (O→0, l→1, comma decimals).
 */
object NutritionLabelParser {
    private val keys: Map<LabelField, List<String>> = mapOf(
        LabelField.KCAL to listOf("energy", "calories", "calorie", "kcal", "ऊर्जा", "कैलोरी"),
        LabelField.PROTEIN to listOf("protein", "प्रोटीन"),
        LabelField.CARBS to listOf("carbohydrate", "carbohydrates", "carbs", "total carb", "कार्बोहाइड्रेट"),
        LabelField.FAT to listOf("total fat", "fat", "वसा"),
        LabelField.SUGAR to listOf("sugar", "sugars", "शर्करा", "चीनी"),
        LabelField.FIBRE to listOf("fibre", "fiber", "dietary fib", "रेशा"),
        LabelField.SODIUM to listOf("sodium", "सोडियम"),
    )
    /** Lines that mention fat but aren't total fat. */
    private val fatExclude = listOf("saturated", "trans", "mufa", "pufa", "mono", "poly", "sat.")
    private val carbExclude = listOf("sugar")
    private val number = Regex("""(\d{1,4}(?:[.,]\d{1,2})?)\s*(kcal|kj|cal|g|gm|mg|ml)?""", RegexOption.IGNORE_CASE)

    fun parse(lines: List<OcrLine>): LabelReading {
        if (lines.isEmpty()) return LabelReading()
        val clean = lines.map { it.copy(text = fixOcr(it.text)) }
        val lower = clean.map { it.text.lowercase() }
        val all = lower.joinToString(" ")
        val liquid = Regex("""100\s*ml""").containsMatchIn(all)

        // Column order: which x-position holds "per 100 g" vs "per serve".
        val per100 = clean.indices.firstOrNull { Regex("""(per|/)?\s*100\s*(g|gm|ml)""").containsMatchIn(lower[it]) }?.let { clean[it] }
        val perServe = clean.indices.firstOrNull { Regex("""per\s*serv|serving|per\s*pack|per\s*portion""").containsMatchIn(lower[it]) && !lower[it].contains("servings per") }?.let { clean[it] }
        val servingG = serving(lower)
        // Index of the per-100 column among each row's numbers (0 = leftmost).
        val col100: Int? = when {
            per100 != null && perServe != null && abs(per100.cy - perServe.cy) < maxOf(per100.height, perServe.height) * 2 ->
                if (per100.left <= perServe.left) 0 else 1
            per100 != null -> 0
            else -> null
        }

        val values = HashMap<LabelField, Double>()
        val unsure = HashSet<LabelField>()
        for (field in listOf(LabelField.KCAL, LabelField.PROTEIN, LabelField.CARBS, LabelField.FAT, LabelField.SUGAR, LabelField.FIBRE)) {
            val idx = clean.indices.firstOrNull { i -> matches(field, lower[i]) } ?: continue
            val nums = rowNumbers(clean, idx, field)
            if (nums.isEmpty()) continue
            val pick = when {
                col100 != null && nums.size > col100 -> nums[col100]
                else -> { if (nums.size > 1 && col100 == null) unsure += field; nums[0] }
            }
            values[field] = pick
        }

        // Only a per-serving column: scale to 100 g when the serving size is known.
        var fromServing = false
        if (per100 == null && perServe != null && servingG != null && servingG > 0) {
            values.replaceAll { _, v -> v * 100.0 / servingG }
            fromServing = true
        }

        // Sanity: macros can't exceed 100 g per 100 g; energy should roughly match 4/4/9.
        listOf(LabelField.PROTEIN, LabelField.CARBS, LabelField.FAT).forEach { f -> values[f]?.let { if (it > 100) { values.remove(f); unsure += f } } }
        val p = values[LabelField.PROTEIN]; val c = values[LabelField.CARBS]; val f = values[LabelField.FAT]
        if (p != null && c != null && f != null) {
            val est = p * 4 + c * 4 + f * 9
            val k = values[LabelField.KCAL]
            when {
                k == null -> { values[LabelField.KCAL] = est; unsure += LabelField.KCAL }
                est > 20 && abs(k - est) / est > 0.25 -> unsure += LabelField.KCAL
            }
        }
        values[LabelField.KCAL]?.let { if (it > 950) { unsure += LabelField.KCAL } }

        return LabelReading(
            kcal = values[LabelField.KCAL]?.round1(), proteinG = values[LabelField.PROTEIN]?.round1(),
            carbsG = values[LabelField.CARBS]?.round1(), fatG = values[LabelField.FAT]?.round1(),
            sugarG = values[LabelField.SUGAR]?.round1(), fibreG = values[LabelField.FIBRE]?.round1(),
            servingG = servingG, liquid = liquid, fromServing = fromServing, unsure = unsure,
            nameGuess = nameGuess(clean, lower),
        )
    }

    private fun matches(field: LabelField, l: String): Boolean {
        val k = keys[field] ?: return false
        if (k.none { l.contains(it) }) return false
        if (field == LabelField.FAT && fatExclude.any { l.contains(it) }) return false
        if (field == LabelField.CARBS && carbExclude.any { l.contains(it) }) return false
        if (field == LabelField.KCAL && l.contains("from fat")) return false
        return true
    }

    /** Numbers on the keyword's own line (after the keyword) plus lines level with it to the right, left to right. */
    private fun rowNumbers(lines: List<OcrLine>, idx: Int, field: LabelField): List<Double> {
        val row = lines[idx]
        val tol = maxOf(row.height * 0.6, 8.0)
        val sameRow = lines.filter { it === row || (abs(it.cy - row.cy) <= tol && it.left >= row.left) }.sortedBy { it.left }
        val out = ArrayList<Double>()
        for (l in sameRow) {
            var text = l.text
            if (l === row) {
                // Drop the label itself so "Energy 100g" header numbers in the label don't count.
                val low = text.lowercase()
                val k = keys[field]!!.filter { low.contains(it) }.maxByOrNull { it.length }
                if (k != null) text = text.substring(low.indexOf(k) + k.length)
            }
            number.findAll(text).forEach { m ->
                val v = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return@forEach
                val unit = m.groupValues[2].lowercase()
                when {
                    field == LabelField.KCAL && unit == "kj" -> if (!text.lowercase().contains("kcal")) out += v / 4.184
                    field == LabelField.KCAL && unit == "g" -> Unit
                    field != LabelField.KCAL && (unit == "kcal" || unit == "kj") -> Unit
                    unit == "mg" && field != LabelField.SODIUM -> out += v / 1000.0
                    else -> out += v
                }
            }
        }
        return out
    }

    private fun serving(lower: List<String>): Double? {
        for (l in lower) {
            if (!Regex("""serv|portion|pack|per\s""").containsMatchIn(l) || Regex("""100\s*(g|ml)""").containsMatchIn(l) && !l.contains("serv")) continue
            Regex("""(\d{1,4}(?:[.,]\d)?)\s*(g|gm|ml)\b""").findAll(l).map { it.groupValues[1].replace(',', '.').toDouble() }
                .firstOrNull { it != 100.0 || l.contains("serv") }?.let { return it }
        }
        return null
    }

    /** The tallest line that isn't table text is usually the product name. */
    private fun nameGuess(lines: List<OcrLine>, lower: List<String>): String? {
        val tableWords = keys.values.flatten() + listOf("nutrition", "information", "per", "serv", "approx", "value", "ingredients", "%", "rda")
        return lines.indices
            .filter { i -> lines[i].text.count { it.isLetter() } >= 3 && tableWords.none { lower[i].contains(it) } && lower[i].none { it.isDigit() } }
            .maxByOrNull { lines[it].height }
            ?.let { lines[it].text.trim().lowercase().split(" ").joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercase() } }.take(40) }
    }

    /** Common OCR slips inside numbers: "1O.5g" → "10.5g", "l2g" → "12g", "O g" → "0 g". */
    internal fun fixOcr(s: String): String = s
        .replace(Regex("""(?<=\d)[oO](?=[\d.,]|\s*(g|mg|kcal))""")) { "0" }
        .replace(Regex("""(?<=[\s:])[oO](?=\s*(g|mg|kcal)\b)""")) { "0" }
        .replace(Regex("""(?<=[\s:])[lI](?=\d)""")) { "1" }
        .replace(Regex("""(?<=\d)[lI](?=\d)""")) { "1" }

    private fun Double.round1() = Math.round(this * 10) / 10.0
}
