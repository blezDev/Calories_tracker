package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.domain.repository.SeenDish

/** Parses the vision model's "name | count | unit" lines (tolerates bullets, numbering and "2 x roti"). */
object DishParser {
    private val lead = Regex("""^\s*(?:[-*•]|\d+[.)])\s*""")
    private val countFirst = Regex("""^(\d+(?:\.\d+)?|half|one|two|three|four)\s*(?:x\s*)?(.+)$""", RegexOption.IGNORE_CASE)
    private val words = mapOf("half" to 0.5, "one" to 1.0, "two" to 2.0, "three" to 3.0, "four" to 4.0)
    private val units = listOf("katori", "bowl", "piece", "pieces", "cup", "glass", "plate", "slice", "slices", "spoon", "tbsp")

    fun parse(text: String): List<SeenDish> = text.lines().mapNotNull { raw ->
        val line = raw.replace(lead, "").trim().trimEnd('.')
        if (line.isBlank() || line.length > 80 || line.lowercase().startsWith("none")) return@mapNotNull null
        val parts = line.split('|', ';').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size >= 2) {
            val count = parts[1].toDoubleOrNull() ?: words[parts[1].lowercase()] ?: 1.0
            return@mapNotNull SeenDish(clean(parts[0]), count.coerceIn(0.25, 10.0), parts.getOrNull(2)?.lowercase())
        }
        val m = countFirst.find(line)
        if (m != null) {
            var rest = m.groupValues[2].trim()
            val unit = units.firstOrNull { rest.lowercase().startsWith("$it of ") || rest.lowercase().startsWith("$it ") }
            if (unit != null) rest = rest.substring(unit.length).trim().removePrefix("of").trim()
            val c = m.groupValues[1].toDoubleOrNull() ?: words[m.groupValues[1].lowercase()] ?: 1.0
            return@mapNotNull SeenDish(clean(rest), c.coerceIn(0.25, 10.0), unit)
        }
        SeenDish(clean(line))
    }.filter { it.name.length in 2..40 }.distinctBy { it.name.lowercase() }.take(8)

    private fun clean(s: String) = s.replace(Regex("""\(.*?\)"""), "").replace(Regex("""\s+"""), " ").trim().lowercase()
}
