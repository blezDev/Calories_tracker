package com.blez.caloriestracker.core.domain.calc

import kotlin.math.roundToInt

/**
 * Eating out: restaurant portions run richer than home cooking (more oil, butter and cream), so each
 * dish carries a kcal range for one restaurant portion. Macros are for the midpoint.
 */
object RestaurantEstimator {
    data class Dish(
        val name: String,
        val aliases: List<String>,
        val portion: String,
        val kcalLow: Int,
        val kcalHigh: Int,
        val proteinG: Int,
        val carbsG: Int,
        val fatG: Int,
        val swap: String? = null,
        /** Estimated by the on-device model and saved after you logged it. */
        val learned: Boolean = false,
        /** Estimated by the on-device model just now (not saved yet). */
        val ai: Boolean = false,
    ) {
        val kcalMid get() = (kcalLow + kcalHigh) / 2
    }

    data class Item(val dish: Dish?, val query: String, val count: Double)

    data class Estimate(val items: List<Item>) {
        val known get() = items.filter { it.dish != null }
        val kcalLow get() = known.sumOf { it.dish!!.kcalLow * it.count }.roundToInt()
        val kcalHigh get() = known.sumOf { it.dish!!.kcalHigh * it.count }.roundToInt()
        val kcalMid get() = known.sumOf { it.dish!!.kcalMid * it.count }.roundToInt()
        val proteinG get() = known.sumOf { it.dish!!.proteinG * it.count }.roundToInt()
        val carbsG get() = known.sumOf { it.dish!!.carbsG * it.count }.roundToInt()
        val fatG get() = known.sumOf { it.dish!!.fatG * it.count }.roundToInt()
        val unknown get() = items.filter { it.dish == null }.map { it.query }
        val swaps get() = known.mapNotNull { it.dish!!.swap }.distinct()
    }

    val dishes = listOf(
        // Curries
        Dish("Butter chicken", listOf("murgh makhani", "chicken makhani"), "1 bowl (250 g)", 450, 650, 30, 15, 38, "Tandoori or tikka chicken without the gravy saves ~300 kcal."),
        Dish("Chicken tikka masala", listOf("tikka masala"), "1 bowl (250 g)", 400, 580, 32, 14, 30, "Ask for the tikka dry, with gravy on the side."),
        Dish("Kadai chicken", listOf("karahi chicken", "chicken kadai"), "1 bowl (250 g)", 350, 500, 32, 12, 24),
        Dish("Chicken curry", listOf("chicken gravy", "home style chicken"), "1 bowl (250 g)", 320, 480, 30, 10, 22),
        Dish("Mutton rogan josh", listOf("rogan josh", "mutton curry", "mutton gravy"), "1 bowl (250 g)", 420, 600, 32, 10, 32, "Mutton is fatty: chicken curry is about 100 kcal lighter."),
        Dish("Fish curry", listOf("fish gravy", "goan fish curry", "meen curry"), "1 bowl (250 g)", 300, 450, 28, 10, 20),
        Dish("Prawn masala", listOf("prawn curry", "jhinga masala"), "1 bowl (250 g)", 300, 450, 26, 12, 20),
        Dish("Egg curry", listOf("anda curry"), "2 eggs + gravy", 300, 420, 15, 12, 24),
        Dish("Paneer butter masala", listOf("paneer makhani", "butter paneer"), "1 bowl (250 g)", 480, 680, 20, 18, 45, "Paneer tikka (dry) or palak paneer is lighter than the makhani gravy."),
        Dish("Kadai paneer", listOf("paneer kadai", "karahi paneer"), "1 bowl (250 g)", 400, 560, 20, 16, 34),
        Dish("Palak paneer", listOf("saag paneer"), "1 bowl (250 g)", 320, 460, 18, 14, 26),
        Dish("Shahi paneer", listOf("paneer korma"), "1 bowl (250 g)", 480, 650, 18, 18, 44, "Creamy korma gravies are the heaviest: try palak or kadai."),
        Dish("Malai kofta", listOf("kofta curry"), "1 bowl (4 kofta)", 500, 700, 14, 30, 45, "Malai kofta is fried and creamy: dal tadka saves ~350 kcal."),
        Dish("Chole", listOf("chana masala", "chhole", "pindi chole"), "1 bowl (250 g)", 280, 400, 12, 40, 14),
        Dish("Rajma", listOf("rajma masala"), "1 bowl (250 g)", 260, 380, 13, 38, 12),
        Dish("Dal makhani", listOf("maa ki dal", "dal makhni"), "1 bowl (250 g)", 350, 500, 14, 36, 22, "Dal tadka or yellow dal is ~150 kcal lighter than dal makhani."),
        Dish("Dal tadka", listOf("yellow dal", "dal fry", "tadka dal"), "1 bowl (250 g)", 200, 300, 11, 30, 8),
        Dish("Mix veg curry", listOf("mixed veg", "veg kolhapuri", "veg curry"), "1 bowl (250 g)", 250, 380, 6, 24, 18),
        Dish("Aloo gobi", listOf("gobi aloo"), "1 bowl (200 g)", 220, 320, 5, 26, 14),
        Dish("Bhindi masala", listOf("bhindi fry", "okra masala"), "1 bowl (200 g)", 200, 300, 4, 16, 18),
        Dish("Baingan bharta", listOf("bharta"), "1 bowl (200 g)", 200, 300, 4, 16, 18),
        // Breads
        Dish("Butter naan", listOf("naan", "plain naan", "garlic naan", "butter garlic naan"), "1 piece", 300, 380, 8, 48, 10, "Tandoori roti instead of naan saves ~200 kcal each."),
        Dish("Tandoori roti", listOf("roti", "tandoori roti", "butter roti"), "1 piece", 110, 160, 4, 24, 2),
        Dish("Laccha paratha", listOf("lachha paratha", "paratha"), "1 piece", 250, 330, 5, 35, 12),
        Dish("Aloo paratha", listOf("stuffed paratha", "paneer paratha", "gobi paratha"), "1 piece", 280, 380, 7, 40, 13),
        Dish("Kulcha", listOf("amritsari kulcha", "stuffed kulcha"), "1 piece", 280, 380, 8, 45, 10),
        Dish("Bhatura", listOf("chole bhature", "bhature"), "1 piece", 300, 400, 6, 40, 16, "One bhatura instead of two saves ~350 kcal."),
        // Rice
        Dish("Chicken biryani", listOf("biryani", "hyderabadi biryani", "dum biryani"), "1 plate (350 g)", 600, 850, 32, 80, 24, "Half a plate of biryani with raita fills you up for ~400 kcal less."),
        Dish("Mutton biryani", listOf(), "1 plate (350 g)", 700, 950, 32, 80, 32),
        Dish("Veg biryani", listOf("veg pulao biryani"), "1 plate (350 g)", 500, 700, 12, 85, 20),
        Dish("Jeera rice", listOf("steamed rice", "plain rice", "rice"), "1 bowl (200 g)", 250, 330, 5, 55, 5),
        Dish("Veg pulao", listOf("pulao", "peas pulao"), "1 bowl (250 g)", 320, 450, 7, 60, 12),
        Dish("Veg fried rice", listOf("fried rice", "egg fried rice", "chicken fried rice"), "1 plate (300 g)", 450, 650, 12, 75, 16),
        // South Indian
        Dish("Masala dosa", listOf("dosa", "plain dosa", "ghee roast dosa"), "1 dosa with sambar", 350, 500, 9, 55, 15, "Plain dosa without the potato filling saves ~120 kcal."),
        Dish("Idli", listOf("idli sambar"), "2 idli with sambar", 200, 280, 8, 40, 3),
        Dish("Medu vada", listOf("vada", "vada sambar"), "2 vada", 300, 420, 9, 30, 20, "Swap vada for idli: same breakfast, half the kcal."),
        Dish("Uttapam", listOf("onion uttapam"), "1 piece", 250, 350, 8, 45, 8),
        // Starters & street
        Dish("Chicken tikka", listOf("tandoori chicken tikka", "malai tikka"), "6 pieces", 250, 380, 38, 4, 12),
        Dish("Tandoori chicken", listOf("tandoori"), "half chicken", 350, 480, 50, 6, 16),
        Dish("Paneer tikka", listOf("tandoori paneer"), "6 pieces", 300, 420, 18, 8, 24),
        Dish("Chicken 65", listOf("chilli chicken", "chicken lollipop"), "1 plate", 400, 600, 30, 20, 28, "Pick tandoori starters over fried ones like Chicken 65."),
        Dish("Gobi manchurian", listOf("manchurian", "veg manchurian", "chilli paneer"), "1 plate", 400, 600, 10, 45, 26),
        Dish("Samosa", listOf("aloo samosa"), "1 piece", 230, 300, 4, 26, 14),
        Dish("Pav bhaji", listOf("pav bhaji plate"), "2 pav + bhaji", 450, 650, 12, 70, 20, "Ask for less butter on the pav."),
        Dish("Vada pav", listOf(), "1 piece", 280, 360, 6, 40, 13),
        Dish("Pani puri", listOf("golgappa", "puchka"), "6 pieces", 180, 260, 4, 34, 8),
        Dish("Hakka noodles", listOf("noodles", "chowmein", "chow mein"), "1 plate (300 g)", 450, 650, 12, 70, 18),
        Dish("Momos", listOf("steamed momos", "veg momos", "chicken momos"), "6 pieces", 250, 350, 12, 40, 6, "Steamed momos over fried saves ~150 kcal."),
        // Fast food
        Dish("Pizza slice", listOf("pizza", "margherita"), "1 slice (medium)", 200, 300, 9, 30, 9),
        Dish("Burger", listOf("veg burger", "chicken burger", "aloo tikki burger"), "1 burger", 400, 600, 18, 45, 22),
        Dish("French fries", listOf("fries"), "1 medium", 320, 420, 4, 45, 17),
        Dish("Shawarma", listOf("chicken shawarma", "shawarma roll"), "1 roll", 450, 600, 28, 45, 20),
        Dish("Kathi roll", listOf("egg roll", "chicken roll", "paneer roll"), "1 roll", 400, 550, 18, 45, 18),
        // Everyday & breakfast
        Dish("Khichdi", listOf("dal khichdi", "masala khichdi"), "1 bowl (300 g)", 300, 420, 12, 50, 8),
        Dish("Poha", listOf("kanda poha", "aloo poha"), "1 plate (200 g)", 250, 350, 5, 45, 10),
        Dish("Upma", listOf("rava upma", "sooji upma"), "1 plate (200 g)", 250, 350, 6, 40, 10),
        Dish("Paneer bhurji", listOf("bhurji"), "1 bowl (150 g)", 300, 420, 18, 8, 24),
        Dish("Egg bhurji", listOf("anda bhurji", "scrambled eggs"), "3 eggs", 250, 350, 18, 5, 20),
        Dish("Omelette", listOf("masala omelette", "omelet"), "2 eggs", 180, 260, 13, 3, 15),
        Dish("Veg thali", listOf("thali", "full thali", "north indian thali", "south indian thali"), "1 thali", 800, 1100, 25, 120, 30, "Skip the sweet and fried papad, and ask for roti over puri."),
        Dish("Chicken thali", listOf("non veg thali"), "1 thali", 900, 1200, 40, 110, 38),
        Dish("Puri bhaji", listOf("poori bhaji", "puri sabzi", "puri"), "3 puri + bhaji", 450, 600, 9, 60, 22, "Two rotis instead of three puris saves ~200 kcal."),
        Dish("Sambar rice", listOf("sambar sadam", "sambhar rice"), "1 plate (300 g)", 350, 480, 10, 70, 8),
        Dish("Curd rice", listOf("dahi chawal", "thayir sadam"), "1 bowl (250 g)", 280, 380, 9, 50, 7),
        Dish("Lemon rice", listOf("chitranna"), "1 plate (250 g)", 350, 450, 6, 60, 11),
        Dish("Pongal", listOf("ven pongal"), "1 bowl (250 g)", 300, 420, 9, 45, 12),
        Dish("Dhokla", listOf("khaman dhokla"), "4 pieces", 160, 240, 7, 28, 5),
        Dish("Sandwich", listOf("veg sandwich", "grilled sandwich", "club sandwich"), "1 sandwich", 280, 420, 10, 40, 12),
        Dish("Pasta", listOf("white sauce pasta", "red sauce pasta", "penne"), "1 plate (300 g)", 500, 750, 15, 75, 22, "Red sauce pasta is ~200 kcal lighter than white sauce."),
        Dish("Maggi", listOf("instant noodles"), "1 pack", 300, 400, 7, 45, 14),
        Dish("Tea", listOf("chai", "masala chai", "cutting chai"), "1 cup", 80, 120, 3, 12, 3),
        Dish("Coffee", listOf("filter coffee", "cappuccino", "latte"), "1 cup", 100, 180, 5, 14, 5),
        // Sides, sweets, drinks
        Dish("Raita", listOf("boondi raita", "cucumber raita"), "1 bowl", 80, 150, 4, 8, 5),
        Dish("Green salad", listOf("salad"), "1 plate", 40, 80, 2, 8, 1),
        Dish("Papad", listOf("roasted papad", "masala papad"), "1 piece", 40, 120, 2, 6, 3),
        Dish("Gulab jamun", listOf("gulab jamun"), "2 pieces", 280, 380, 4, 50, 12),
        Dish("Rasmalai", listOf("ras malai"), "2 pieces", 250, 350, 8, 35, 10),
        Dish("Kulfi", listOf("ice cream"), "1 stick", 200, 300, 5, 28, 12),
        Dish("Sweet lassi", listOf("lassi", "mango lassi"), "1 glass", 250, 350, 8, 45, 8, "Chaas (buttermilk) instead of sweet lassi saves ~250 kcal."),
        Dish("Chaas", listOf("buttermilk", "masala chaas"), "1 glass", 40, 80, 3, 5, 2),
        Dish("Soft drink", listOf("coke", "pepsi", "cola", "soda", "thums up"), "1 can (330 ml)", 130, 150, 0, 36, 0, "A diet soft drink or lime soda (no sugar) is near zero."),
        Dish("Fresh lime soda", listOf("nimbu soda", "lime soda"), "1 glass (sweet)", 80, 130, 0, 30, 0),
        Dish("Beer", listOf("pint of beer"), "1 pint (500 ml)", 200, 250, 2, 18, 0),
    )

    private val countWords = mapOf("half" to 0.5, "a" to 1.0, "an" to 1.0, "one" to 1.0, "two" to 2.0, "three" to 3.0, "four" to 4.0, "five" to 5.0)
    private val split = Regex("""\s*(?:\+|,|&|\band\b|\bwith\b)\s*""", RegexOption.IGNORE_CASE)
    private val lead = Regex("""^(?:(\d+(?:\.\d+)?)\s*(?:x\s+)?|(half|a|an|one|two|three|four|five)\s+)(?:(?:plates?|pieces?|bowls?|glass(?:es)?)\s+(?:of\s+)?)?(.+)$""", RegexOption.IGNORE_CASE)

    /** "butter chicken + 2 butter naan, raita" → items with counts. */
    fun parse(text: String): List<Pair<String, Double>> = text.split(split).map { it.trim().trimEnd('.') }.filter { it.isNotBlank() }.map { part ->
        val m = lead.find(part)
        if (m != null && m.groupValues[3].isNotBlank()) {
            val n = m.groupValues[1].toDoubleOrNull() ?: countWords[m.groupValues[2].lowercase()] ?: 1.0
            m.groupValues[3].trim().lowercase() to n.coerceIn(0.25, 10.0)
        } else part.lowercase() to 1.0
    }

    fun match(query: String): Dish? {
        val q = query.lowercase().trim().removeSuffix("s")
        fun keys(d: Dish) = listOf(d.name.lowercase()) + d.aliases
        dishes.firstOrNull { d -> keys(d).any { it == q || it.removeSuffix("s") == q } }?.let { return it }
        // Longest key contained in the query wins ("2 butter garlic naan" → Butter naan).
        return dishes.flatMap { d -> keys(d).map { it to d } }.filter { (k, _) -> k.length >= 3 && (q.contains(k) || k.contains(q) && q.length >= 4) }
            .maxByOrNull { it.first.length }?.second
    }

    /** Exact or contained match first, then a close spelling ("chiken" → chicken, "biriyani" → biryani). */
    fun matchFuzzy(query: String): Dish? = match(query) ?: run {
        val q = query.lowercase().trim()
        if (q.length < 4) return@run null
        dishes.flatMap { d -> (listOf(d.name.lowercase()) + d.aliases).map { it to d } }
            .map { (k, d) -> Triple(k, d, distance(q, k)) }
            .filter { (k, _, dist) -> dist <= if (k.length >= 9) 2 else 1 }
            .minByOrNull { it.third }?.second
    }

    private fun distance(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]; dp[0] = i
            for (j in 1..b.length) {
                val tmp = dp[j]
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = tmp
            }
        }
        return dp[b.length]
    }

    /** The same dish typed or tapped twice becomes one line with the counts added. */
    fun estimate(text: String, learned: List<Dish> = emptyList()): Estimate {
        val merged = LinkedHashMap<String, Item>()
        for ((q, n) in parse(text)) {
            val norm = q.lowercase().trim()
            val dish = learned.firstOrNull { it.name.lowercase() == norm || norm in it.aliases } ?: matchFuzzy(q)
            val key = dish?.name ?: q
            merged[key] = merged[key]?.let { it.copy(count = it.count + n) } ?: Item(dish, q, n)
        }
        return Estimate(merged.values.toList())
    }

    /** "kcal|protein|carbs|fat" from the on-device model for a dish not in the table. */
    fun parseModelLine(name: String, line: String): Dish? {
        val nums = Regex("""\d+(?:\.\d+)?""").findAll(line).map { it.value.toDouble() }.toList()
        if (nums.size < 4) return null
        val (k, p, c, f) = nums
        // Sane limits for one portion, and the macros must add up to the calories (within 15%).
        if (k !in 50.0..1500.0 || p > 120 || c > 250 || f > 120) return null
        val fromMacros = p * 4 + c * 4 + f * 9
        if (kotlin.math.abs(fromMacros - k) / k > 0.15) return null
        return Dish(
            name.trim().replaceFirstChar { it.uppercase() }, emptyList(), "1 portion", (k * 0.85).roundToInt(), (k * 1.15).roundToInt(),
            p.roundToInt(), c.roundToInt(), f.roundToInt(), ai = true,
        )
    }
}
