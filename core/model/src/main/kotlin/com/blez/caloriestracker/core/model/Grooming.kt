package com.blez.caloriestracker.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class FaceShape(val label: String, val goal: String) {
    OVAL("Oval", "Your face is a little longer than it is wide, with a gently rounded jaw. Most styles suit it, so you can pick by taste."),
    ROUND("Round", "Your face is about as wide as it is long, with soft angles. Height on top and shorter sides make it look longer and more balanced."),
    SQUARE("Square", "Your jaw is strong and about as wide as your forehead. Clean, short styles show it off; a little texture softens the corners."),
    HEART("Heart", "Your forehead is wider than your jaw and the chin is narrower. Styles that add fullness lower down and keep the top calm balance it."),
    OBLONG("Oblong", "Your face is clearly longer than it is wide. Avoid extra height on top; a fringe and fuller sides shorten it visually."),
    DIAMOND("Diamond", "Your cheekbones are the widest part, with a narrower forehead and chin. Fullness at the forehead and chin balances the cheekbones."),
}

@Serializable enum class SkinType(val label: String, val hint: String) {
    OILY("Oily", "Shiny all over"),
    DRY("Dry", "Tight or flaky"),
    COMBINATION("Combination", "Shiny forehead and nose only"),
    NORMAL("Normal", "Comfortable"),
    SENSITIVE("Sensitive", "Stings or goes red easily"),
}

@Serializable enum class SkinConcern(val label: String) { ACNE("Pimples / acne"), TANNING("Tanning"), DARK_CIRCLES("Dark circles"), DULLNESS("Dull skin"), OPEN_PORES("Open pores") }
@Serializable enum class HairType(val label: String) { STRAIGHT("Straight"), WAVY("Wavy"), CURLY("Curly") }
@Serializable enum class HairThickness(val label: String) { FINE("Fine / thin"), MEDIUM("Medium"), THICK("Thick") }
@Serializable enum class HairConcern(val label: String) { DANDRUFF("Dandruff"), HAIR_FALL("Hair fall"), FRIZZ("Frizz"), RECEDING("Receding hairline") }
@Serializable enum class BeardDensity(val label: String) { NONE("Can't grow one"), PATCHY("Patchy"), MEDIUM("Medium"), FULL("Full") }

/** Self-reported answers: more reliable than guessing from a photo. */
@Serializable
data class GroomingProfile(
    val skin: SkinType? = null,
    val concerns: Set<SkinConcern> = emptySet(),
    val hair: HairType? = null,
    val thickness: HairThickness? = null,
    val hairConcerns: Set<HairConcern> = emptySet(),
    val beard: BeardDensity? = null,
    val wantsBeard: Boolean = true,
) {
    val answered: Boolean get() = skin != null && hair != null
}

/** Ratios measured from the face outline: length/cheek width and each width against the cheekbones. */
@Serializable
data class FaceMetrics(val lengthToWidth: Float, val foreheadToCheek: Float, val jawToCheek: Float, val chinToJaw: Float)

@Serializable
data class FaceScan(
    val atMs: Long,
    /** What the card uses: the measured shape, or the one you picked. */
    val shape: FaceShape,
    val measured: FaceShape,
    val runnerUp: FaceShape? = null,
    val metrics: FaceMetrics,
    /** Private file paths: front, profile, profile. */
    val photos: List<String> = emptyList(),
)

@Serializable
data class GroomingData(
    val profile: GroomingProfile = GroomingProfile(),
    val scans: List<FaceScan> = emptyList(),
    /** Day ("2026-12-31") → routine step ids ticked that day. */
    val done: Map<String, List<String>> = emptyMap(),
) {
    val latest: FaceScan? get() = scans.maxByOrNull { it.atMs }
}
