package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.DietPreference
import com.blez.caloriestracker.core.model.MealType
import com.blez.caloriestracker.core.model.PantryItem
import com.blez.caloriestracker.core.model.Recipe
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Ingredient words people type (English + Hindi/regional) mapped to recipe ingredient keys. */
object PantryVocab {
    /** Always assumed to be in the kitchen. */
    val staples = setOf("salt", "oil", "spices", "ginger_garlic", "water")

    private val entries: List<Pair<String, List<String>>> = listOf(
        "paneer" to listOf("paneer", "cottage cheese"),
        "curd" to listOf("curd", "dahi", "yogurt", "yoghurt", "hung curd"),
        "potato" to listOf("potato", "aloo", "alu", "baby potato"),
        "onion" to listOf("onion", "pyaz", "pyaaz", "kanda"),
        "tomato" to listOf("tomato", "tamatar"),
        "capsicum" to listOf("capsicum", "shimla mirch", "bell pepper"),
        "cauliflower" to listOf("cauliflower", "gobi", "phool gobi"),
        "spinach" to listOf("spinach", "palak"),
        "peas" to listOf("peas", "matar", "green peas"),
        "chickpeas" to listOf("chickpeas", "chole", "kabuli chana", "chana"),
        "okra" to listOf("okra", "bhindi", "ladyfinger"),
        "brinjal" to listOf("brinjal", "baingan", "eggplant", "aubergine"),
        "mushroom" to listOf("mushroom", "khumb"),
        "soya_chunks" to listOf("soya chunks", "soya", "nutrela", "meal maker"),
        "tofu" to listOf("tofu"),
        "plant_curd" to listOf("coconut yogurt", "soy curd", "vegan curd"),
        "rajma" to listOf("rajma", "kidney beans"),
        "chana_dal" to listOf("chana dal"),
        "moong_dal" to listOf("moong dal", "mung dal"),
        "besan" to listOf("besan", "gram flour", "chickpea flour"),
        "atta" to listOf("atta", "wheat flour", "maida", "flour"),
        "rava" to listOf("rava", "suji", "sooji", "semolina"),
        "rice_flour" to listOf("rice flour", "chawal ka atta"),
        "cornflour" to listOf("cornflour", "corn starch", "cornstarch"),
        "poha" to listOf("poha", "flattened rice"),
        "oats" to listOf("oats"),
        "sabudana" to listOf("sabudana", "sago", "tapioca pearls"),
        "makhana" to listOf("makhana", "fox nuts", "lotus seeds"),
        "peanut" to listOf("peanut", "moongfali", "groundnut"),
        "cashew" to listOf("cashew", "kaju"),
        "walnut" to listOf("walnut", "akhrot"),
        "coconut" to listOf("coconut", "nariyal", "desiccated coconut"),
        "sweet_potato" to listOf("sweet potato", "shakarkandi"),
        "raw_banana" to listOf("raw banana", "kacha kela", "plantain"),
        "banana" to listOf("banana", "kela"),
        "apple" to listOf("apple", "seb"),
        "corn" to listOf("corn", "sweet corn", "bhutta", "makka"),
        "carrot" to listOf("carrot", "gajar", "mixed veg", "beans"),
        "cabbage" to listOf("cabbage", "patta gobi"),
        "broccoli" to listOf("broccoli"),
        "methi" to listOf("methi", "kasuri methi", "fenugreek"),
        "coriander" to listOf("coriander", "dhania", "cilantro"),
        "mint" to listOf("mint", "pudina", "green chutney", "chutney"),
        "curry_leaves" to listOf("curry leaves", "kadi patta"),
        "green_chilli" to listOf("green chilli", "hari mirch", "chilli"),
        "spring_onion" to listOf("spring onion", "hara pyaz"),
        "lemon" to listOf("lemon", "nimbu", "lime"),
        "pomegranate" to listOf("pomegranate", "anar"),
        "egg" to listOf("egg", "eggs", "anda"),
        "chicken" to listOf("chicken", "murgh", "drumstick"),
        "chicken_mince" to listOf("chicken mince", "chicken keema"),
        "mutton_mince" to listOf("mutton mince", "keema", "mutton keema", "lamb mince"),
        "fish" to listOf("fish", "machli", "basa", "surmai", "pomfret"),
        "prawns" to listOf("prawns", "shrimp", "jhinga"),
        "roti" to listOf("roti", "chapati", "tortilla"),
        "bread" to listOf("bread", "pav"),
        "breadcrumbs" to listOf("breadcrumbs", "bread crumbs"),
        "cheese" to listOf("cheese"),
        "cream" to listOf("cream", "malai", "fresh cream"),
        "butter" to listOf("butter", "makhan"),
        "ghee" to listOf("ghee"),
        "jaggery" to listOf("jaggery", "gur", "gud"),
        "soy_sauce" to listOf("soy sauce"),
        "chilli_sauce" to listOf("chilli sauce", "schezwan"),
        "vinegar" to listOf("vinegar"),
        "baking_soda" to listOf("baking soda", "eno", "baking powder"),
    )

    private val byWord: Map<String, String> = entries.flatMap { (k, words) -> words.map { it to k } + (k to k) }.toMap()

    /** Display name for a key. */
    fun label(key: String): String = entries.firstOrNull { it.first == key }?.second?.first()?.replaceFirstChar { it.uppercase() }
        ?: key.replace('_', ' ').replaceFirstChar { it.uppercase() }

    /** Best key for something typed ("aloo" -> potato); falls back to a slug of the text. */
    fun keyFor(text: String): String {
        val t = text.trim().lowercase()
        byWord[t]?.let { return it }
        // Longest alias contained in the text ("2 packs paneer" -> paneer).
        byWord.keys.filter { it.length >= 3 && it in t }.maxByOrNull { it.length }?.let { return byWord.getValue(it) }
        return t.replace(Regex("[^a-z0-9]+"), "_").trim('_')
    }

    /** Words for autocomplete. */
    val suggestions: List<String> get() = entries.map { it.second.first() }
}

data class RecipeMatch(
    val recipe: Recipe,
    /** Share of required ingredients you have, 0..1. */
    val coverage: Double,
    val have: List<String>,
    val missing: List<String>,
    val missingOptional: List<String>,
    /** Pantry items close to expiry that this uses. */
    val usesExpiring: List<String>,
)

/** "What can I cook?" and "fits your day" ranking, all rule-based. */
object RecipeEngine {
    fun match(r: Recipe, have: Set<String>, expiring: Set<String> = emptySet()): RecipeMatch {
        val req = r.ingredients.filter { !it.optional && it.key !in PantryVocab.staples }.map { it.key }.distinct()
        val opt = r.ingredients.filter { it.optional && it.key !in PantryVocab.staples }.map { it.key }.distinct()
        val got = req.filter { it in have }
        return RecipeMatch(
            recipe = r,
            coverage = if (req.isEmpty()) 1.0 else got.size.toDouble() / req.size,
            have = (got + opt.filter { it in have }).map(PantryVocab::label),
            missing = req.filter { it !in have }.map(PantryVocab::label),
            missingOptional = opt.filter { it !in have }.map(PantryVocab::label),
            usesExpiring = (req + opt).filter { it in expiring }.map(PantryVocab::label),
        )
    }

    /** Ranked by coverage, then expiring items used, then fit with today's remaining kcal/protein. */
    fun whatCanICook(
        recipes: List<Recipe>, have: Set<String>, diet: DietPreference,
        kcalLeft: Int?, proteinLeft: Int?, expiring: Set<String> = emptySet(), minCoverage: Double = 0.5,
    ): List<RecipeMatch> = recipes.filter { it.fits(diet) }
        .map { match(it, have, expiring) }
        .filter { it.coverage >= minCoverage && it.have.isNotEmpty() }
        .sortedWith(
            compareByDescending<RecipeMatch> { (it.coverage * 4).toInt() }
                .thenByDescending { it.usesExpiring.size }
                .thenByDescending { fit(it.recipe, kcalLeft, proteinLeft) },
        )

    /** 0..1: how well one serving fits what's left today. */
    fun fit(r: Recipe, kcalLeft: Int?, proteinLeft: Int?): Double {
        if (kcalLeft == null) return 0.5
        val kcalScore = when {
            kcalLeft <= 0 -> if (r.kcal <= 200) 0.6 else 0.0
            r.kcal > kcalLeft -> max(0.0, 1.0 - (r.kcal - kcalLeft) / 300.0)
            else -> 1.0 - abs(min(kcalLeft, 600) - r.kcal) / 800.0
        }
        val proteinScore = if (proteinLeft != null && proteinLeft > 20) min(1.0, r.proteinG / 30.0) else 0.5
        return kcalScore * 0.6 + proteinScore * 0.4
    }

    fun mealFor(hour: Int): MealType = when (hour) {
        in 4..10 -> MealType.BREAKFAST
        in 11..15 -> MealType.LUNCH
        in 16..18 -> MealType.SNACK
        else -> MealType.DINNER
    }

    /** Top picks for right now, with a short reason each. */
    fun suggest(
        recipes: List<Recipe>, diet: DietPreference, hour: Int, kcalLeft: Int, proteinLeft: Int,
        expiring: Set<String> = emptySet(), limit: Int = 5,
    ): List<Pair<Recipe, String>> {
        val meal = mealFor(hour)
        return recipes.filter { it.fits(diet) && (meal in it.mealTypes || it.mealTypes.isEmpty()) }
            .map { r ->
                val usesExpiring = r.ingredients.any { it.key in expiring }
                r to (fit(r, kcalLeft, proteinLeft) + if (usesExpiring) 0.3 else 0.0)
            }
            .sortedByDescending { it.second }
            .take(limit)
            .map { (r, _) ->
                val reason = when {
                    r.ingredients.any { it.key in expiring } -> "uses ${r.ingredients.first { it.key in expiring }.key.let(PantryVocab::label).lowercase()} before it expires"
                    proteinLeft > 25 && r.proteinG >= 20 -> "${r.proteinG} g protein, ${r.kcal} kcal"
                    kcalLeft < 300 -> "light: ${r.kcal} kcal"
                    else -> "${r.kcal} kcal · ${r.totalMin} min"
                }
                r to reason
            }
    }

    fun expiringKeys(pantry: List<PantryItem>, today: Long, withinDays: Int = 2): Set<String> =
        pantry.filter { p -> p.expiresEpochDay?.let { it - today in 0..withinDays } == true }.map { it.key }.toSet()
}

/** One air-fryer round in a meal-prep session. */
data class PrepRound(val recipe: Recipe, val batch: Int, val batches: Int, val tempC: Int, val minutes: Int, val flipAtMin: Int?, val servings: Int)

data class PrepPlan(val rounds: List<PrepRound>, val totalMinutes: Int, val boxes: List<Pair<Recipe, Int>>, val shopping: List<String>)

/** Air-fryer meal prep: groups rounds by temperature (hottest first, fewest changeovers) and splits into boxes. */
object MealPrepPlanner {
    /** Servings one basket load handles; a typical 4-5 L basket. */
    const val BASKET_SERVINGS = 3

    fun plan(picks: List<Pair<Recipe, Int>>, pantryKeys: Set<String>): PrepPlan {
        val rounds = picks.filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<Recipe, Int>> { it.first.airFryer.tempC }.thenBy { it.first.airFryer.minutes })
            .flatMap { (r, servings) ->
                val batches = (servings + BASKET_SERVINGS - 1) / BASKET_SERVINGS
                (1..batches).map { b ->
                    val inBatch = if (b < batches) BASKET_SERVINGS else servings - BASKET_SERVINGS * (batches - 1)
                    PrepRound(r, b, batches, r.airFryer.tempC, r.airFryer.minutes, r.airFryer.flipAtMin, inBatch)
                }
            }
        // Preheat once per temperature change (~3 min), plus 1 min to swap baskets.
        var total = 0
        var lastTemp: Int? = null
        rounds.forEach { rd -> if (rd.tempC != lastTemp) total += 3; total += rd.minutes + 1; lastTemp = rd.tempC }
        val shopping = picks.flatMap { (r, _) -> r.ingredients.filter { !it.optional && it.key !in PantryVocab.staples && it.key !in pantryKeys }.map { it.key } }
            .distinct().map(PantryVocab::label)
        return PrepPlan(rounds, total, picks.filter { it.second > 0 }, shopping)
    }
}
