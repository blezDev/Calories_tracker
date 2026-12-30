package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.MealType

/** "2 roti" → qty 2, unit null, name "roti". */
data class FoodMention(val name: String, val qty: Double, val unit: String?)

sealed interface VoiceIntent {
    data class LogFood(val items: List<FoodMention>, val meal: MealType?) : VoiceIntent
    data class LogWater(val ml: Int) : VoiceIntent
    /** Any part can be missing: "8 reps" fills the next set's planned weight. */
    data class LogSet(val exercise: String?, val weightKg: Double?, val reps: Int?, val sets: Int) : VoiceIntent
    data object CompleteSet : VoiceIntent
    data object NextExercise : VoiceIntent
    data object SkipRest : VoiceIntent
    data class AddRest(val seconds: Int) : VoiceIntent
    data class AddWeight(val kg: Double) : VoiceIntent
    data class Cook(val ingredients: List<String>) : VoiceIntent
    data class Ask(val text: String) : VoiceIntent
}

/** Where the mic was tapped; it breaks ties ("8" in the logger is reps, "paneer" in the cook screen is an ingredient). */
enum class VoiceContext { GENERAL, FOOD, WORKOUT, COOK }

/**
 * Rule-based understanding of short commands: numbers (digits and words, "half", "dedh"), units
 * (kg, lb, katori, glass…), meals, workout phrases. Fast, offline and predictable; anything else is a question.
 */
object VoiceIntentParser {
    private val numberWords = mapOf(
        "a" to 1.0, "an" to 1.0, "one" to 1.0, "ek" to 1.0, "two" to 2.0, "do" to 2.0, "three" to 3.0, "teen" to 3.0,
        "four" to 4.0, "char" to 4.0, "five" to 5.0, "paanch" to 5.0, "six" to 6.0, "seven" to 7.0, "eight" to 8.0,
        "nine" to 9.0, "ten" to 10.0, "eleven" to 11.0, "twelve" to 12.0, "fifteen" to 15.0, "twenty" to 20.0,
        "half" to 0.5, "aadha" to 0.5, "dedh" to 1.5, "dhai" to 2.5, "couple" to 2.0, "few" to 3.0,
    )
    private val foodUnits = mapOf(
        "katori" to "katori", "katoris" to "katori", "bowl" to "bowl", "bowls" to "bowl", "cup" to "cup", "cups" to "cup",
        "glass" to "glass", "glasses" to "glass", "plate" to "plate", "plates" to "plate", "piece" to "piece", "pieces" to "piece",
        "slice" to "slice", "slices" to "slice", "spoon" to "spoon", "spoons" to "spoon", "tablespoon" to "tbsp", "tbsp" to "tbsp",
        "teaspoon" to "tsp", "tsp" to "tsp", "scoop" to "scoop", "scoops" to "scoop", "gram" to "g", "grams" to "g", "g" to "g",
        "ml" to "ml", "serving" to "serving", "servings" to "serving", "handful" to "handful", "small" to "small", "large" to "large",
    )
    private val meals = listOf(
        "breakfast" to MealType.BREAKFAST, "nashta" to MealType.BREAKFAST, "lunch" to MealType.LUNCH,
        "dinner" to MealType.DINNER, "supper" to MealType.DINNER, "snack" to MealType.SNACK, "snacks" to MealType.SNACK,
    )
    private val questionStarts = listOf(
        "how", "what", "why", "when", "which", "should", "can", "could", "is", "am", "are", "do", "does", "will", "tell", "suggest", "give me", "explain",
    )

    fun parse(raw: String, context: VoiceContext = VoiceContext.GENERAL): VoiceIntent {
        val text = normalize(raw)
        if (text.isBlank()) return VoiceIntent.Ask(raw)

        // Workout commands.
        if (Regex("""^(set )?(done|finished|complete|completed)( set)?$|^(log|mark) (the |this )?set$""").matches(text)) return VoiceIntent.CompleteSet
        if (Regex("""^(next|next exercise|move on|skip (this )?exercise)$""").matches(text)) return VoiceIntent.NextExercise
        if (Regex("""^(skip|end|stop) (the )?rest$|^(i'?m )?ready$""").matches(text)) return VoiceIntent.SkipRest
        Regex("""^(add|plus) (\S+) (seconds?|secs?|minutes?|mins?)( (of )?rest)?$""").find(text)?.let { m ->
            val n = number(m.groupValues[2]) ?: return@let
            return VoiceIntent.AddRest((if (m.groupValues[3].startsWith("min")) n * 60 else n).toInt())
        }
        Regex("""^(add|increase( by)?|plus) (\S+) (kg|kilos?|kilograms?|lbs?|pounds?)$""").find(text)?.let { m ->
            val n = number(m.groupValues[3]) ?: return@let
            return VoiceIntent.AddWeight(if (m.groupValues[4].startsWith("l") || m.groupValues[4].startsWith("p")) n * 0.4536 else n)
        }

        // Cooking: "I have paneer, capsicum and onion", "what can I cook with eggs".
        if (context == VoiceContext.COOK || Regex("""what can i (cook|make)|i have .*(cook|make)|ideas with""").containsMatchIn(text)) {
            val list = text.replace(Regex("""^.*?(i have|i've got|with|using)\s+"""), "")
                .replace(Regex("""\b(what can i (cook|make)|what should i (cook|make)|ideas?|any|please|at home|in the fridge)\b"""), " ")
            val items = split(list).map { stripQty(it) }.filter { it.length >= 2 }
            if (items.isNotEmpty()) return VoiceIntent.Cook(items)
        }

        // Water: "two glasses of water", "500 ml water", "a litre of water".
        if (Regex("""\bwater\b|\bpaani\b""").containsMatchIn(text) && !isQuestion(text)) {
            val ml = Regex("""(\S+) (ml|millilitres?|milliliters?)""").find(text)?.let { number(it.groupValues[1]) }
                ?: Regex("""(\S+) (litres?|liters?|l)\b""").find(text)?.let { number(it.groupValues[1])?.times(1000) }
                ?: Regex("""(\S+) (glass|glasses)""").find(text)?.let { number(it.groupValues[1])?.times(250) }
                ?: Regex("""(\S+) (bottles?)""").find(text)?.let { number(it.groupValues[1])?.times(1000) }
                ?: if (Regex("""^(a )?glass of water$|^water$""").matches(text)) 250.0 else null
            if (ml != null && ml in 50.0..5000.0) return VoiceIntent.LogWater(ml.toInt())
        }

        // Sets: "bench press 60 kg 8 reps", "3 sets of 10 squats at 80", "8 reps", "60 kilos for 8".
        parseSet(text, context)?.let { return it }

        if (isQuestion(text)) return VoiceIntent.Ask(raw.trim())

        // Food: "2 roti, dal tadka and a bowl of curd for lunch".
        val meal = meals.firstOrNull { (w, _) -> Regex("""\b$w\b""").containsMatchIn(text) }?.second
        val foodText = text
            .replace(Regex("""\b(for|at|in|during|with my|as)\s+(my\s+)?(breakfast|nashta|lunch|dinner|supper|snacks?)\b"""), " ")
            .replace(Regex("""\b(breakfast|nashta|lunch|dinner|supper|snacks?)\b"""), " ")
            .replace(Regex("""^(i )?(had|ate|eaten|have had|log|add|logged|i just had|just had)\s+"""), "")
            .replace(Regex("""\b(i had|i ate|today|just now|please)\b"""), " ")
        val items = split(foodText).mapNotNull { mention(it) }
        if (items.isNotEmpty() && (context == VoiceContext.FOOD || meal != null || items.size >= 1)) return VoiceIntent.LogFood(items, meal)
        return VoiceIntent.Ask(raw.trim())
    }

    private fun parseSet(text: String, context: VoiceContext): VoiceIntent.LogSet? {
        val hasWeight = Regex("""\b(kg|kgs|kilos?|kilograms?|lbs?|pounds?)\b""").containsMatchIn(text)
        val hasReps = Regex("""\breps?\b|\brepetitions?\b|\btimes\b""").containsMatchIn(text)
        val setsM = Regex("""(\S+) sets? (of )?""").find(text)
        if (!hasWeight && !hasReps && setsM == null && context != VoiceContext.WORKOUT) return null
        var weight = Regex("""(\S+) (kg|kgs|kilos?|kilograms?)\b""").find(text)?.let { number(it.groupValues[1]) }
            ?: Regex("""(\S+) (lbs?|pounds?)\b""").find(text)?.let { number(it.groupValues[1])?.times(0.4536) }
        var reps = Regex("""(\S+) (reps?|repetitions?|times)\b""").find(text)?.let { number(it.groupValues[1])?.toInt() }
        val sets = setsM?.let { number(it.groupValues[1])?.toInt() } ?: 1
        // "3 sets of 10 squats at 80": the number after "of" is reps, after "at" is weight.
        if (reps == null) reps = Regex("""sets? of (\S+)""").find(text)?.let { number(it.groupValues[1])?.toInt() }
        if (weight == null) weight = Regex("""\bat (\S+)""").find(text)?.let { number(it.groupValues[1]) }
        if (reps == null) reps = Regex("""\bfor (\S+)""").find(text)?.let { number(it.groupValues[1])?.toInt() }
        // In the logger a bare "8" or "60 8" still means something.
        if (context == VoiceContext.WORKOUT && weight == null && reps == null) {
            val nums = Regex("""\d+(\.\d+)?""").findAll(text).map { it.value.toDouble() }.toList()
            when (nums.size) {
                1 -> reps = nums[0].toInt()
                2 -> { weight = nums[0]; reps = nums[1].toInt() }
            }
        }
        if (weight == null && reps == null) return null
        val name = text
            .replace(Regex("""\S+ sets? (of )?"""), " ")
            .replace(Regex("""\S+ (kg|kgs|kilos?|kilograms?|lbs?|pounds?|reps?|repetitions?|times)\b"""), " ")
            .replace(Regex("""\b(at|for|with|of|did|i did|log|done|and|on|the)\b"""), " ")
            .replace(Regex("""\b\d+(\.\d+)?\b"""), " ")
            .replace(Regex("""\s+"""), " ").trim()
            .takeIf { it.length >= 3 && it.split(' ').none { w -> number(w) != null } }
        return VoiceIntent.LogSet(name, weight?.let { (it * 4).toInt() / 4.0 }, reps, sets.coerceIn(1, 10))
    }

    private fun mention(chunk: String): FoodMention? {
        val words = chunk.trim().split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return null
        var i = 0
        var qty = 1.0
        number(words[0])?.let { qty = it; i = 1 }
        // "two and a half roti"
        if (i == 1 && words.getOrNull(1) == "and" && words.getOrNull(2) in setOf("a", "half") ) {
            qty += 0.5; i = if (words.getOrNull(2) == "a") 4 else 3
        }
        var unit: String? = null
        words.getOrNull(i)?.let { w -> foodUnits[w]?.let { unit = it; i++ } }
        if (words.getOrNull(i) == "of") i++
        val name = words.drop(i).joinToString(" ").trim()
        if (name.length < 2 || name in setOf("and", "with", "some")) return null
        return FoodMention(name, qty, unit)
    }

    private fun stripQty(s: String): String = mention(s)?.name ?: s.trim()

    private fun split(s: String): List<String> =
        s.split(Regex(""",|\band\b|\bwith\b|\bplus\b|\balong with\b|&""")).map { it.trim() }.filter { it.isNotBlank() }

    private fun isQuestion(text: String) = text.endsWith("?") || questionStarts.any { text == it || text.startsWith("$it ") }

    fun number(w: String): Double? = w.toDoubleOrNull() ?: numberWords[w] ?: when (w) {
        "thirty" -> 30.0; "forty" -> 40.0; "fifty" -> 50.0; "sixty" -> 60.0; "seventy" -> 70.0; "eighty" -> 80.0
        "ninety" -> 90.0; "hundred" -> 100.0; "thirteen" -> 13.0; "fourteen" -> 14.0; "sixteen" -> 16.0
        "seventeen" -> 17.0; "eighteen" -> 18.0; "nineteen" -> 19.0; "twentyfive" -> 25.0
        else -> null
    }

    private fun normalize(s: String) = s.lowercase()
        .replace(Regex("""(\d)\s*(kg|ml|g)\b"""), "$1 $2")
        .replace(Regex("""(\d)x(\d)"""), "$1 sets of $2")
        .replace(Regex("""[^a-z0-9.,?'& ]"""), " ")
        .replace(Regex("""\s+"""), " ").trim().trimEnd('.')
}
