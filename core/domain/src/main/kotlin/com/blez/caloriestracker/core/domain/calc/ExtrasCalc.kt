package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.CaffeineEntry
import com.blez.caloriestracker.core.model.FastPlan
import com.blez.caloriestracker.core.model.GroceryItem
import com.blez.caloriestracker.core.model.MealPlanSlot
import com.blez.caloriestracker.core.model.PantryItem
import com.blez.caloriestracker.core.model.Recipe
import com.blez.caloriestracker.core.model.Supplement
import java.time.LocalDate
import kotlin.math.pow

/** Caffeine leaves the body with a half-life of about 5 hours. */
object Caffeine {
    const val HALF_LIFE_H = 5.0
    /** Above this at bedtime, sleep tends to suffer. */
    const val BEDTIME_LIMIT_MG = 50
    /** Common daily ceiling for healthy adults. */
    const val DAILY_LIMIT_MG = 400

    data class Preset(val label: String, val mg: Int)

    val presets = listOf(
        Preset("Cutting chai", 30), Preset("Masala chai", 45), Preset("Green tea", 30),
        Preset("Filter coffee", 100), Preset("Instant coffee", 65), Preset("Espresso shot", 65),
        Preset("Cold coffee", 120), Preset("Pre-workout scoop", 200), Preset("Energy drink (250 ml)", 80),
        Preset("Cola (330 ml)", 35), Preset("Dark chocolate (25 g)", 20),
    )

    fun remainingAt(entries: List<CaffeineEntry>, atMs: Long): Double = entries.filter { it.atMs <= atMs }.sumOf {
        val h = (atMs - it.atMs) / 3_600_000.0
        it.mg * 0.5.pow(h / HALF_LIFE_H)
    }

    /** Hours from [nowMs] until caffeine drops to [limit] mg, or 0 if already below. */
    fun hoursUntilBelow(entries: List<CaffeineEntry>, nowMs: Long, limit: Int = BEDTIME_LIMIT_MG): Double {
        val now = remainingAt(entries, nowMs)
        if (now <= limit) return 0.0
        return HALF_LIFE_H * kotlin.math.ln(now / limit) / kotlin.math.ln(2.0)
    }
}

/** Fasting stages: rough, well-known milestones, shown as a guide, not a promise. */
object FastingStages {
    data class Stage(val fromHour: Int, val title: String, val text: String)

    val stages = listOf(
        Stage(0, "Digesting", "Your last meal is still being used for energy."),
        Stage(4, "Settling", "Blood sugar levels out and insulin drops."),
        Stage(12, "Fat burning", "Your body leans more on stored fat for fuel."),
        Stage(16, "Deep fast", "Fat burning is well under way. Keep sipping water."),
        Stage(20, "Long fast", "Go easy on hard training today and break the fast gently."),
    )

    fun stageAt(hours: Double): Stage = stages.last { hours >= it.fromHour }

    fun target(plan: FastPlan, customHours: Int): Int = if (plan == FastPlan.CUSTOM) customHours.coerceIn(10, 36) else plan.fastHours
}

object SupplementCatalog {
    /** Suggestions for the first setup; macros per dose. */
    val presets = listOf(
        Supplement("whey", "Whey protein", "1 scoop (30 g)", 8 * 60, kcal = 120.0, proteinG = 24.0, carbsG = 3.0, fatG = 1.5),
        Supplement("creatine", "Creatine", "5 g", 9 * 60),
        Supplement("multivitamin", "Multivitamin", "1 tablet", 9 * 60),
        Supplement("fish_oil", "Fish oil", "1 capsule", 13 * 60),
        Supplement("vitamin_d", "Vitamin D3", "1 tablet", 13 * 60),
    )

    /** Consecutive days up to [today] with [id] taken (today counts only once taken). */
    fun streak(id: String, taken: Map<LocalDate, Set<String>>, today: LocalDate): Int {
        var d = if (id in (taken[today] ?: emptySet())) today else today.minusDays(1)
        var n = 0
        while (id in (taken[d] ?: emptySet())) { n++; d = d.minusDays(1) }
        return n
    }
}

/** Combines a week's planned recipes into one shopping list, minus what's in the pantry, by aisle. */
object GroceryList {
    private val aisles = linkedMapOf(
        "Vegetables & fruit" to listOf("onion", "tomato", "potato", "garlic", "ginger", "chilli", "capsicum", "carrot", "peas", "spinach", "palak", "cauliflower", "gobi", "cabbage", "beans", "lemon", "coriander", "mint", "cucumber", "mushroom", "corn", "broccoli", "banana", "apple", "okra", "bhindi", "brinjal", "baingan", "sweet_potato", "beetroot", "zucchini", "methi", "curry_leaves", "lettuce", "spring_onion", "pomegranate"),
        "Dairy & eggs" to listOf("paneer", "curd", "yogurt", "milk", "butter", "ghee", "cheese", "cream", "egg", "tofu"),
        "Meat & fish" to listOf("chicken", "mutton", "fish", "prawn", "shrimp", "egg_white", "keema"),
        "Grains & pulses" to listOf("rice", "atta", "flour", "besan", "rava", "suji", "oats", "poha", "bread", "dal", "chana", "rajma", "moong", "masoor", "urad", "quinoa", "pasta", "noodles", "corn_flour", "maida", "sabudana", "millet", "ragi", "makhana", "cornflour", "rice_flour", "soya", "roti", "breadcrumbs", "chickpeas"),
        "Spices & oils" to listOf("salt", "oil", "turmeric", "haldi", "cumin", "jeera", "masala", "garam_masala", "chaat_masala", "chilli_powder", "coriander_powder", "pepper", "mustard", "hing", "ajwain", "kasuri_methi", "cardamom", "cinnamon", "clove", "bay_leaf", "baking", "vinegar", "soy_sauce", "ketchup", "honey", "sugar", "jaggery", "spices", "chilli_sauce"),
        "Nuts & seeds" to listOf("peanut", "almond", "cashew", "walnut", "sesame", "chia", "flax", "seeds", "raisin", "coconut"),
    )

    fun aisleFor(key: String): String = aisles.entries.firstOrNull { (_, keys) -> key in keys }?.key
        ?: aisles.entries.firstOrNull { (_, keys) -> keys.any { key.contains(it) } }?.key ?: "Other"

    /** Store walk order: fresh first, then dairy, meat, dry goods, spices, nuts, the rest. */
    fun aisleRank(aisle: String): Int = aisles.keys.indexOf(aisle).let { if (it < 0) aisles.size else it }

    /** WhatsApp-friendly text: *bold* aisle headers, one item per line, ticked and pantry items left out. */
    fun shareText(title: String, items: List<GroceryItem>, checked: Set<String>): String = buildString {
        append("🛒 *").append(title).append("*\n")
        items.filter { !it.inPantry && it.key !in checked }
            .groupBy { it.aisle }.entries.sortedBy { aisleRank(it.key) }
            .forEach { (aisle, list) ->
                append("\n*").append(aisle).append("*\n")
                list.sortedBy { it.name.lowercase() }.forEach { append("• ").append(it.name.replaceFirstChar { c -> c.uppercase() }).append("\n") }
            }
        append("\n_Made with Gym Buddy_")
    }

    fun build(slots: List<MealPlanSlot>, recipes: Map<String, Recipe>, pantry: List<PantryItem>): List<GroceryItem> {
        val pantryKeys = pantry.map { it.key }.toSet()
        val byKey = LinkedHashMap<String, Pair<String, MutableSet<String>>>()
        for (slot in slots) {
            val r = recipes[slot.recipeId] ?: continue
            for (ing in r.ingredients) {
                if (ing.optional) continue
                val key = ing.key.ifBlank { ing.text.lowercase() }
                val entry = byKey.getOrPut(key) { ing.text to mutableSetOf() }
                entry.second += r.name
            }
        }
        val order = aisles.keys.toList() + "Other"
        return byKey.map { (key, v) -> GroceryItem(v.first, key, aisleFor(key), v.second.sorted(), key in pantryKeys) }
            .sortedWith(compareBy({ order.indexOf(it.aisle) }, { it.name.lowercase() }))
    }
}
