package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.BeardDensity
import com.blez.caloriestracker.core.model.FaceShape
import com.blez.caloriestracker.core.model.GroomingProfile
import com.blez.caloriestracker.core.model.HairConcern
import com.blez.caloriestracker.core.model.HairThickness
import com.blez.caloriestracker.core.model.HairType
import com.blez.caloriestracker.core.model.Sex
import com.blez.caloriestracker.core.model.SkinConcern
import com.blez.caloriestracker.core.model.SkinType

enum class Difficulty(val label: String) { EASY("Easy"), MEDIUM("Medium"), ADVANCED("Advanced") }
enum class TipKind { HAIR, BEARD }

/** A product type, never a brand; [query] is what the Zepto search uses. */
data class ProductType(val name: String, val query: String = name)

data class GroomTip(
    val id: String,
    val kind: TipKind,
    val name: String,
    /** Plain-English description of what it looks like. */
    val plain: String,
    val why: String,
    val steps: List<String>,
    /** What to tell the barber, word for word. */
    val barber: String? = null,
    val difficulty: Difficulty,
    val minutesPerDay: Int,
    val products: List<ProductType>,
    val mistakes: List<String>,
    val terms: List<String>,
    /** For "See photos". */
    val imageQuery: String,
)

enum class RoutineSlot(val label: String) { AM("Morning"), PM("Night") }

data class RoutineStep(
    val id: String,
    val slot: RoutineSlot,
    val title: String,
    val how: String,
    /** 1 = week one; higher levels unlock as you keep the streak. */
    val level: Int,
    val product: ProductType? = null,
    val terms: List<String> = emptyList(),
)

/**
 * Rules choose every recommendation; nothing here rates looks. Hair and beard picks depend on face
 * shape plus your answers; the routine depends on skin type and concerns and starts with 2–3 steps.
 */
object GroomingCatalog {

    // ---------- Hair ----------

    private data class Hair(
        val id: String, val name: String, val plain: String, val reason: String, val barber: String,
        val steps: List<String>, val difficulty: Difficulty, val minutes: Int, val mistakes: List<String>,
        val terms: List<String>, val image: String,
    )

    private val maleHair = listOf(
        Hair(
            "quiff", "Textured quiff", "Short sides, longer messy-lifted hair at the front",
            "Lift at the front adds height, which makes the face look longer.",
            "Short back and sides with a #2 taper, about 6–8 cm on top, textured with scissors, front left longest so it can stand up.",
            listOf("Towel-dry hair until just damp", "Blow-dry the front upwards and back for 1 minute", "Rub a fingertip of product between palms until warm", "Push the front up and back, then pinch a few pieces for texture"),
            Difficulty.MEDIUM, 5, listOf("Too much product looks greasy: start with a fingertip", "Styling soaking-wet hair: it flops by lunch"),
            listOf("Taper", "Guard #2", "Texture"), "textured quiff men",
        ),
        Hair(
            "sidepart", "Side part with taper", "Neat parting on one side, sides cut short and blended",
            "A clean line and short sides keep the shape tidy and balanced.",
            "Side part on my natural side, #2 taper on the sides blending to scissor length on top, about 5–7 cm, keep it neat.",
            listOf("Comb damp hair to find your natural part", "Comb the top over to that side", "Use a pea-sized bit of product for hold", "Comb once more to set"),
            Difficulty.EASY, 3, listOf("Forcing a part on the wrong side: it fights back all day", "Too much shine looks dated: pick a matte product"),
            listOf("Taper", "Guard #2", "Matte finish"), "side part taper haircut men",
        ),
        Hair(
            "crew", "Crew cut", "Short all over, slightly longer at the front",
            "Short, even length shows off clean angles with zero effort.",
            "Crew cut: #3 on the sides, #4 to #5 on top, a little longer at the front, tapered neckline.",
            listOf("Wash and towel-dry", "Optional: rub a tiny bit of product and push the front up slightly"),
            Difficulty.EASY, 1, listOf("Going too short on top makes the head look flat", "Skipping trims: it loses shape in 3–4 weeks"),
            listOf("Guard #2", "Neckline"), "crew cut men",
        ),
        Hair(
            "pomp_fade", "Pompadour with high fade", "Very short faded sides with a tall swept-back top",
            "Very short sides plus height on top lengthen the face the most.",
            "High skin fade on the sides, keep 8–10 cm on top, layered so it sweeps back.",
            listOf("Blow-dry the top up and back with a round brush or fingers", "Warm a small amount of product in your palms", "Sweep back and up, shaping the front into a curve", "Light spray if it's humid"),
            Difficulty.ADVANCED, 8, listOf("Blow-drying flat: the height won't last", "Heavy wax in humidity: it collapses"),
            listOf("Fade", "Skin fade"), "pompadour high fade men",
        ),
        Hair(
            "crop", "Textured crop", "Short choppy top pushed forward into a short fringe, faded sides",
            "A forward texture softens a strong forehead and corners.",
            "Textured crop: mid fade on the sides, 4–5 cm on top cut choppy with scissors, short fringe pushed forward.",
            listOf("Towel-dry", "Rub a fingertip of matte product through the top", "Push everything forward and mess it up with your fingertips"),
            Difficulty.EASY, 2, listOf("Flattening it with a comb: it should look messy", "Fringe too long hides the eyes"),
            listOf("Fade", "Fringe", "Texture"), "textured crop men",
        ),
        Hair(
            "fringe", "Side-swept fringe", "Medium length on top falling to one side across the forehead",
            "A fringe across the forehead makes a long or wide forehead look shorter.",
            "Keep 6–8 cm on top, longer at the front for a side-swept fringe, scissor-cut sides, not too short, around a #4.",
            listOf("Blow-dry the front to the side you like", "Small amount of product, work it through", "Sweep the fringe across with fingers"),
            Difficulty.MEDIUM, 4, listOf("Cutting the sides very short: it exaggerates face length", "Fringe in the eyes: trim every 4 weeks"),
            listOf("Fringe", "Guard #2"), "side swept fringe men",
        ),
        Hair(
            "french", "French crop", "Short even top with a straight short fringe, tapered sides",
            "A straight fringe and no height visually shorten a long face.",
            "French crop: #3 tapered sides, 3–4 cm on top brushed forward, blunt short fringe.",
            listOf("Towel-dry", "Push hair forward with a tiny bit of matte product"),
            Difficulty.EASY, 1, listOf("High fades make a long face look longer: keep sides at #3 or more"),
            listOf("Taper", "Fringe"), "french crop men",
        ),
        Hair(
            "fullsides", "Classic cut with fuller sides", "Medium length all over, sides left fuller",
            "Keeping the sides fuller adds width where the face needs balance.",
            "Scissor cut all over, keep the sides fuller at about 3 cm, 6 cm on top, no fade.",
            listOf("Towel-dry", "Pea-sized product, comb or finger into place"),
            Difficulty.EASY, 3, listOf("Letting the barber fade the sides out of habit: say 'no fade'"),
            listOf("Texture"), "classic medium length haircut men",
        ),
    )

    private val femaleHair = listOf(
        Hair("layers", "Long soft layers", "Long hair with layers starting around the chin", "Layers around the chin add movement and balance the jaw.",
            "Long layers starting at chin length, face-framing pieces, keep the length.", listOf("Blow-dry with a round brush, ends turned under", "Light serum on the ends"),
            Difficulty.EASY, 5, listOf("Heavy serum at the roots looks flat"), listOf("Layers", "Face-framing"), "long soft layers haircut"),
        Hair("lob", "Lob (long bob)", "A bob that falls just above the shoulders", "A collarbone length adds width lower down and shortens a long face.",
            "Lob just above the shoulders, slightly longer at the front, soft ends.", listOf("Blow-dry straight or add loose waves", "Tuck one side behind the ear for shape"),
            Difficulty.EASY, 5, listOf("Cutting it blunt with no movement can look heavy"), listOf("Lob"), "lob haircut"),
        Hair("curtain", "Curtain bangs", "A soft fringe parted in the middle, sweeping to the sides", "A fringe that frames the cheekbones softens a wide forehead or long face.",
            "Curtain bangs parted in the middle, longest at the cheekbones.", listOf("Blow-dry the fringe forward, then split and brush to each side"),
            Difficulty.MEDIUM, 3, listOf("Cutting bangs at home with blunt scissors"), listOf("Fringe"), "curtain bangs"),
        Hair("sidepart_waves", "Deep side part with waves", "Hair parted well to one side with loose waves", "An off-centre part breaks up a round or square outline.",
            "Long layers, deep side part, I'll add waves myself.", listOf("Part deeply on one side", "Wave with a wand or braid damp hair overnight"),
            Difficulty.MEDIUM, 8, listOf("Too much heat without protectant"), listOf("Heat protectant"), "deep side part waves"),
        Hair("pixie", "Textured pixie", "Very short, textured on top", "Short and textured shows off cheekbones and eyes.",
            "Textured pixie, longer on top, soft around the ears.", listOf("Rub a little texture paste through the top"),
            Difficulty.EASY, 2, listOf("Skipping trims: book every 5–6 weeks"), listOf("Texture"), "textured pixie cut"),
    )

    private val maleHairFor = mapOf(
        FaceShape.OVAL to listOf("quiff", "sidepart", "crew"),
        FaceShape.ROUND to listOf("quiff", "pomp_fade", "sidepart"),
        FaceShape.SQUARE to listOf("crew", "crop", "sidepart"),
        FaceShape.HEART to listOf("fringe", "crop", "fullsides"),
        FaceShape.OBLONG to listOf("french", "fringe", "fullsides"),
        FaceShape.DIAMOND to listOf("fringe", "crop", "fullsides"),
    )
    private val femaleHairFor = mapOf(
        FaceShape.OVAL to listOf("layers", "lob", "pixie"),
        FaceShape.ROUND to listOf("sidepart_waves", "layers", "lob"),
        FaceShape.SQUARE to listOf("layers", "sidepart_waves", "curtain"),
        FaceShape.HEART to listOf("lob", "curtain", "sidepart_waves"),
        FaceShape.OBLONG to listOf("curtain", "lob", "layers"),
        FaceShape.DIAMOND to listOf("curtain", "lob", "pixie"),
    )

    private fun hairProduct(p: GroomingProfile): ProductType = when {
        p.hair == HairType.CURLY -> ProductType("Curl cream", "curl cream for men")
        p.thickness == HairThickness.FINE -> ProductType("Matte styling powder", "hair styling powder")
        p.thickness == HairThickness.THICK -> ProductType("Matte hair paste", "matte hair paste")
        else -> ProductType("Matte hair clay", "matte hair clay")
    }

    fun hairstyles(shape: FaceShape, p: GroomingProfile, sex: Sex): List<GroomTip> {
        val female = sex == Sex.FEMALE
        val ids = (if (female) femaleHairFor else maleHairFor)[shape].orEmpty()
        val pool = if (female) femaleHair else maleHair
        val extra = buildList {
            if (p.hair == HairType.CURLY) add("Curly hair: ask the barber to cut the top dry and keep curl length. Scrunch curl cream in instead of combing.")
            if (p.hair == HairType.WAVY) add("Wavy hair: let it air-dry most of the way so the wave shows, then style.")
            if (p.thickness == HairThickness.FINE) add("Fine hair: a powder or light clay gives grip without weighing it down.")
            if (HairConcern.RECEDING in p.hairConcerns && !female) add("Receding hairline: keep the top shorter and textured rather than slicked back.")
        }
        return ids.mapNotNull { id -> pool.firstOrNull { it.id == id } }.map { h ->
            val products = buildList {
                if (!female) add(hairProduct(p))
                if (HairConcern.DANDRUFF in p.hairConcerns) add(ProductType("Anti-dandruff shampoo (ketoconazole or zinc pyrithione)", "anti dandruff shampoo ketoconazole"))
                if (HairConcern.FRIZZ in p.hairConcerns || female) add(ProductType("Leave-in conditioner", "leave in conditioner"))
            }
            GroomTip(
                id = "hair_" + h.id, kind = TipKind.HAIR, name = h.name, plain = h.plain,
                why = "${shape.goal} ${h.reason}",
                steps = h.steps + extra, barber = h.barber, difficulty = h.difficulty, minutesPerDay = h.minutes,
                products = products, mistakes = h.mistakes, terms = h.terms, imageQuery = h.image,
            )
        }
    }

    // ---------- Beard ----------

    private data class Beard(
        val id: String, val name: String, val plain: String, val reason: String, val steps: List<String>,
        val difficulty: Difficulty, val minutes: Int, val mistakes: List<String>, val terms: List<String>, val image: String,
        val forPatchy: Boolean = false,
    )

    private val neckline = "Neckline: two fingers above your Adam's apple, curving up to just behind the ear. Shave everything below."
    private val beards = listOf(
        Beard("stubble", "Heavy stubble", "Even 3–5 mm growth all over", "Adds shadow and definition at the jaw without bulk.",
            listOf("Trim everything with guard #1 or #2 every 3–4 days", neckline, "Clean the cheek line only if it looks messy; keep it natural"),
            Difficulty.EASY, 2, listOf("Trimming without a guard on the cheeks: you'll get bald spots", "Shaving the neckline too high: it makes a double chin"),
            listOf("Guard #2", "Neckline", "Cheek line"), "heavy stubble beard", forPatchy = true),
        Beard("boxed", "Short boxed beard", "Short, neat beard with clean lines", "Clean edges sharpen the jaw and keep things tidy.",
            listOf("Cheeks with guard #2, chin and jaw with guard #4", "Blend between them with guard #3", neckline, "Cheek line: a straight line from the top of the sideburn to the corner of the moustache"),
            Difficulty.MEDIUM, 4, listOf("Cheek line too low makes the face look heavy", "Uneven sides: trim one side, then mirror the other"),
            listOf("Guard #2", "Neckline", "Cheek line", "Beard oil"), "short boxed beard", forPatchy = true),
        Beard("chinlong", "Boxed beard, longer at the chin", "Short on the cheeks, extra length at the chin", "Length at the chin draws the eye down and makes the face look longer.",
            listOf("Cheeks with guard #2", "Leave the chin 1–2 cm longer (guard #6 or scissors)", "Shape the chin into a soft point", neckline),
            Difficulty.MEDIUM, 4, listOf("Letting the cheeks grow out as long as the chin: it widens the face"),
            listOf("Guard #2", "Neckline", "Beard balm"), "beard longer chin short sides"),
        Beard("anchor", "Goatee with stubble", "Defined moustache and chin beard over light stubble", "A focus on the chin adds length and an angle to softer jawlines.",
            listOf("Whole face with guard #1", "Chin and moustache with guard #3", "Outline the chin area with a clean trimmer edge"),
            Difficulty.ADVANCED, 5, listOf("Making the goatee too wide: keep it to the width of your mouth"),
            listOf("Guard #2"), "goatee with stubble", forPatchy = true),
        Beard("rounded", "Short rounded beard", "Short beard with rounded edges at the jaw", "Rounded corners soften a very square jaw.",
            listOf("Whole beard with guard #3", "Round off the corners at the jaw with guard #2", neckline),
            Difficulty.MEDIUM, 3, listOf("Sharp boxy lines make a square jaw look even squarer"),
            listOf("Guard #2", "Neckline"), "short rounded beard"),
        Beard("full", "Full beard", "Fuller beard, 1.5–3 cm, shaped with scissors", "Fullness at the jaw and chin adds width where the face narrows.",
            listOf("Grow for 6–8 weeks before shaping", "Trim with guard #6–#8, then tidy with scissors", "Brush daily, oil after a shower", neckline),
            Difficulty.ADVANCED, 6, listOf("Trimming in the first 4 weeks: let it fill in first", "Skipping oil: the skin underneath gets itchy and flaky"),
            listOf("Beard oil", "Beard balm", "Neckline"), "full beard trimmed"),
        Beard("fullsides", "Short beard with fuller cheeks", "Even short beard, cheeks kept a bit fuller, chin short", "Fuller sides add width so a long face looks shorter.",
            listOf("Cheeks with guard #4", "Chin with guard #3 (shorter than the sides)", neckline),
            Difficulty.MEDIUM, 3, listOf("Long chin length makes a long face look longer"),
            listOf("Guard #2", "Neckline"), "short full beard"),
    )

    private val beardFor = mapOf(
        FaceShape.OVAL to listOf("boxed", "stubble", "full"),
        FaceShape.ROUND to listOf("chinlong", "anchor", "stubble"),
        FaceShape.SQUARE to listOf("rounded", "stubble", "full"),
        FaceShape.HEART to listOf("full", "boxed", "stubble"),
        FaceShape.OBLONG to listOf("fullsides", "stubble", "boxed"),
        FaceShape.DIAMOND to listOf("full", "chinlong", "boxed"),
    )

    fun beardStyles(shape: FaceShape, p: GroomingProfile, sex: Sex): List<GroomTip> {
        if (sex == Sex.FEMALE || !p.wantsBeard || p.beard == BeardDensity.NONE) return emptyList()
        var ids = beardFor[shape].orEmpty()
        if (p.beard == BeardDensity.PATCHY) {
            // Short styles hide gaps; patches often fill in with 4–6 weeks of growth.
            ids = (ids.filter { id -> beards.first { it.id == id }.forPatchy } + listOf("stubble", "boxed", "anchor")).distinct().take(3)
        }
        return ids.map { id -> beards.first { it.id == id } }.map { b ->
            GroomTip(
                id = "beard_" + b.id, kind = TipKind.BEARD, name = b.name, plain = b.plain,
                why = "${shape.goal} ${b.reason}" + if (p.beard == BeardDensity.PATCHY) " Short lengths hide patchy spots; give it 4–6 weeks before deciding." else "",
                steps = b.steps, barber = null, difficulty = b.difficulty, minutesPerDay = b.minutes,
                products = listOf(ProductType("Beard trimmer with guards", "beard trimmer")) +
                    if (b.terms.contains("Beard oil") || b.terms.contains("Beard balm")) listOf(ProductType("Beard oil", "beard oil")) else emptyList(),
                mistakes = b.mistakes, terms = b.terms, imageQuery = b.image,
            )
        }
    }

    // ---------- Routine ----------

    fun routine(p: GroomingProfile, sex: Sex): List<RoutineStep> {
        val skin = p.skin ?: SkinType.NORMAL
        val wash = when (skin) {
            SkinType.OILY -> ProductType("Gel face wash with salicylic acid", "salicylic acid face wash")
            SkinType.DRY -> ProductType("Gentle cream cleanser", "gentle cream face cleanser")
            SkinType.SENSITIVE -> ProductType("Fragrance-free gentle cleanser", "fragrance free gentle cleanser")
            SkinType.COMBINATION -> ProductType("Gentle foaming face wash", "gentle foaming face wash")
            SkinType.NORMAL -> ProductType("Gentle face wash", "gentle face wash")
        }
        val moist = when (skin) {
            SkinType.OILY, SkinType.COMBINATION -> ProductType("Oil-free gel moisturiser", "oil free gel moisturiser")
            SkinType.DRY -> ProductType("Ceramide moisturiser", "ceramide moisturiser")
            else -> ProductType("Light moisturiser, fragrance-free", "fragrance free moisturiser")
        }
        val spf = if (skin == SkinType.OILY || skin == SkinType.COMBINATION) ProductType("SPF 50 gel sunscreen, PA+++", "spf 50 gel sunscreen")
        else ProductType("SPF 50 sunscreen, PA+++", "spf 50 sunscreen")
        return buildList {
            add(RoutineStep("am_wash", RoutineSlot.AM, "Face wash", "Wet face, a pea-sized amount, massage 30 seconds, rinse with normal water, pat dry.", 1, wash))
            add(RoutineStep("am_spf", RoutineSlot.AM, "Sunscreen", "Two finger-lengths for face and neck, 15 minutes before going out. Reapply if you're outdoors for over 2 hours.", 1, spf, listOf("SPF", "PA+++")))
            add(RoutineStep("pm_wash", RoutineSlot.PM, "Face wash", "Wash off the day's sweat, sunscreen and dust. Pat dry, don't rub.", 1, wash))
            add(RoutineStep("am_moist", RoutineSlot.AM, "Moisturiser", "A pea-sized amount on slightly damp skin, before sunscreen.", 2, moist, if (skin == SkinType.OILY) listOf("Non-comedogenic") else emptyList()))
            add(RoutineStep("pm_moist", RoutineSlot.PM, "Moisturiser", "A pea-sized amount after washing; it repairs overnight.", 2, moist))
            if (sex == Sex.MALE && p.wantsBeard && p.beard != null && p.beard != BeardDensity.NONE) {
                add(RoutineStep("pm_beard", RoutineSlot.PM, "Beard oil", "3–4 drops, rub between palms, work into the skin under the beard, then brush.", 2, ProductType("Beard oil", "beard oil"), listOf("Beard oil")))
            }
            when {
                SkinConcern.ACNE in p.concerns -> add(RoutineStep("pm_treat", RoutineSlot.PM, "Spot treatment", "Thin layer on pimple-prone areas 2–3 nights a week to start. Patch-test first. See a dermatologist if acne is painful or lasts over 3 months.", 3, ProductType("Salicylic acid 2% serum", "salicylic acid serum"), listOf("Salicylic acid", "Patch test")))
                SkinConcern.OPEN_PORES in p.concerns || skin == SkinType.OILY -> add(RoutineStep("pm_treat", RoutineSlot.PM, "Niacinamide serum", "2–3 drops after washing, before moisturiser. Calms oil and pores. Patch-test first.", 3, ProductType("Niacinamide 5% serum", "niacinamide serum"), listOf("Niacinamide", "Patch test")))
            }
            if (SkinConcern.TANNING in p.concerns || SkinConcern.DULLNESS in p.concerns) {
                add(RoutineStep("am_vitc", RoutineSlot.AM, "Vitamin C serum", "2–3 drops after washing, before moisturiser and sunscreen. Evens tone over 6–8 weeks. Patch-test first.", 3, ProductType("Vitamin C serum", "vitamin c serum"), listOf("Vitamin C", "Patch test")))
            }
            if (SkinConcern.DARK_CIRCLES in p.concerns) {
                add(RoutineStep("pm_eye", RoutineSlot.PM, "Eye cream", "A rice-grain amount, tap gently under the eyes. Sleep matters more than any cream.", 4, ProductType("Caffeine eye cream", "caffeine under eye cream")))
            }
            if (HairConcern.DANDRUFF in p.hairConcerns) {
                add(RoutineStep("pm_dandruff", RoutineSlot.PM, "Anti-dandruff wash (2× a week)", "Lather into the scalp and leave 3–5 minutes before rinsing. See a dermatologist if it lasts over a month.", 3, ProductType("Ketoconazole shampoo", "ketoconazole shampoo"), listOf("Ketoconazole")))
            }
        }
    }

    /** Level from fully completed days: a new level every 5 complete days, up to 4. */
    fun level(completeDays: Int): Int = (1 + completeDays / 5).coerceAtMost(4)

    // ---------- Glossary ----------

    val glossary: Map<String, String> = mapOf(
        "Fade" to "The hair on the sides gets gradually shorter towards the bottom, down to skin or nearly skin.",
        "Skin fade" to "A fade that goes all the way down to bare skin near the ears and neck.",
        "Taper" to "Like a fade but gentler: shorter at the neckline and sideburns, without going to skin.",
        "Guard #2" to "Trimmer guards set the length: #1 = 3 mm, #2 = 6 mm, #3 = 10 mm, #4 = 13 mm. Bigger number, longer hair.",
        "Texture" to "Cutting the top unevenly on purpose so it looks natural and piecey instead of flat.",
        "Fringe" to "The front hair that falls onto the forehead (called 'bangs' in the US).",
        "Neckline" to "Where your beard stops on the neck: about two fingers above the Adam's apple.",
        "Cheek line" to "The top edge of your beard on the cheeks.",
        "Matte finish" to "No shine: looks like natural hair rather than wet or greasy.",
        "Beard oil" to "A light oil that softens the beard and stops the skin underneath getting itchy or flaky.",
        "Beard balm" to "A thicker, waxy version of beard oil that also gives a little hold.",
        "Layers" to "Hair cut at different lengths so it moves and doesn't look heavy.",
        "Face-framing" to "Shorter pieces at the front that fall around the face.",
        "Lob" to "A long bob: a bob that reaches between the chin and the shoulders.",
        "Heat protectant" to "A spray you use before a hair dryer or straightener to reduce heat damage.",
        "SPF" to "Sun Protection Factor: protection from the sun's burning rays. SPF 50 blocks about 98%.",
        "PA+++" to "Protection from the sun's tanning and ageing rays. More plus signs, more protection.",
        "Niacinamide" to "Vitamin B3. Calms oiliness, redness and the look of pores. Gentle for most skin.",
        "Salicylic acid" to "An ingredient that clears inside pores; good for oily and pimple-prone skin. Start slowly.",
        "Vitamin C" to "An antioxidant that brightens and evens skin tone. Use in the morning under sunscreen.",
        "Non-comedogenic" to "Made not to clog pores, so less likely to cause pimples.",
        "Patch test" to "Try a new product on a small spot behind the ear or inside the arm for 24 hours before using it on your face.",
        "Ketoconazole" to "An anti-fungal ingredient in some dandruff shampoos. Leave it on the scalp for a few minutes before rinsing.",
    )

    fun zeptoUrl(p: ProductType): String = "https://www.zeptonow.com/search?query=" + java.net.URLEncoder.encode(p.query, "UTF-8")
    fun imagesUrl(query: String): String = "https://www.google.com/search?tbm=isch&q=" + java.net.URLEncoder.encode(query, "UTF-8")
}
