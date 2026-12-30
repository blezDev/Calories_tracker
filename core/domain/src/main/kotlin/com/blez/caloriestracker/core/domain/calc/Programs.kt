package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.CardioType
import com.blez.caloriestracker.core.model.EquipmentProfile
import com.blez.caloriestracker.core.model.Program
import com.blez.caloriestracker.core.model.ProgramDay
import com.blez.caloriestracker.core.model.TrainingExperience
import com.blez.caloriestracker.core.model.TrainingExperience.ADVANCED
import com.blez.caloriestracker.core.model.TrainingExperience.BEGINNER
import com.blez.caloriestracker.core.model.TrainingExperience.INTERMEDIATE
import kotlin.math.roundToInt

/** Ready-made programs. IDs: gb_* are our built-in lifts, exr_* come from the bundled ExerciseDB set. */
object Programs {
    private const val BENCH = "exr_41n2hxnFMotsXTj3"
    private const val RDL = "exr_41n2hn8rpbYihzEW"
    private const val PLANK = "exr_41n2hXQw5yAbbXL8"
    private const val CRUNCH = "exr_41n2hskeb9dXgBoC"
    private const val PULL_UP = "exr_41n2hsBtDXapcADg"
    private const val LATERAL = "exr_41n2hjuGpcex14w7"
    private const val BB_CALF = "exr_41n2hwoc6PkW1UJJ"
    private const val SEATED_CALF = "exr_41n2hhiWL8njJDZe"
    private const val BULGARIAN = "exr_41n2hpLLs1uU5atr"
    private const val CABLE_HAMMER = "exr_41n2hGioS8HumEF7"
    private const val GOBLET = "exr_41n2hQDiSwTZXM4F"
    private const val DB_ROW = "exr_41n2hY9EdwkdGz9a"
    private const val DB_ROW_2 = "exr_41n2hHdjQpnyNdie"
    private const val DB_SHOULDER = "exr_41n2hs6camM22yBG"
    private const val DB_INCLINE = "exr_41n2hsVHu7B1MTdr"
    private const val SKULL = "exr_41n2hdHtZrMPkcqY"
    private const val DB_HAMMER = "exr_41n2hgCHNgtVLHna"
    private const val DB_CALF = "exr_41n2hQtaWxPLNFwX"
    private const val SQUAT_BW = "exr_41n2hmGR8WuVfe1U"
    private const val PUSH_UP = "exr_41n2hNXJadYcfjnd"
    private const val PIKE = "exr_41n2hmvGdVRvvnNY"
    private const val TOWEL_ROW = "exr_41n2hWxnJoGwbJpa"
    private const val REV_LUNGE = "exr_41n2hGNrmUnF58Yy"
    private const val FLOOR_DIP = "exr_41n2hHH9bNfi98YU"
    private const val BRIDGE_CURL = "exr_41n2hnFD2bT6sruf"
    private const val CALF_BW = "exr_41n2hzfRXQDaLYJh"

    val all: List<Program> = listOf(
        Program(
            "full_body_3", "Full Body A/B", "Every lift 1–2× a week. Best place to start.", 3, BEGINNER, EquipmentProfile.COMMERCIAL_GYM,
            listOf(
                ProgramDay("Full Body A", listOf("gb_back_squat", BENCH, "gb_bb_row", "gb_leg_curl", "gb_cable_pushdown", PLANK)),
                ProgramDay("Full Body B", listOf("gb_deadlift", "gb_ohp", "gb_lat_pulldown", "gb_leg_press", "gb_bb_curl", CRUNCH)),
            ),
        ),
        Program(
            "upper_lower_4", "Upper / Lower", "4 days, each muscle twice a week. The classic next step.", 4, INTERMEDIATE, EquipmentProfile.COMMERCIAL_GYM,
            listOf(
                ProgramDay("Upper A", listOf(BENCH, "gb_bb_row", "gb_ohp", "gb_lat_pulldown", "gb_bb_curl", "gb_cable_pushdown")),
                ProgramDay("Lower A", listOf("gb_back_squat", RDL, "gb_leg_press", "gb_leg_curl", BB_CALF)),
                ProgramDay("Upper B", listOf("gb_incline_bench", "gb_seated_cable_row", "gb_db_shoulder_press", PULL_UP, LATERAL, "gb_face_pull")),
                ProgramDay("Lower B", listOf("gb_deadlift", "gb_hip_thrust", BULGARIAN, "gb_leg_extension", SEATED_CALF)),
            ),
        ),
        Program(
            "ppl_6", "Push / Pull / Legs", "6 days, high volume. For when recovery and time allow.", 6, ADVANCED, EquipmentProfile.COMMERCIAL_GYM,
            listOf(
                ProgramDay("Push", listOf(BENCH, "gb_incline_bench", "gb_ohp", LATERAL, "gb_cable_pushdown", "gb_chest_fly")),
                ProgramDay("Pull", listOf("gb_deadlift", PULL_UP, "gb_bb_row", "gb_face_pull", "gb_bb_curl", CABLE_HAMMER)),
                ProgramDay("Legs", listOf("gb_back_squat", RDL, "gb_leg_press", "gb_leg_curl", "gb_leg_extension", BB_CALF)),
            ),
        ),
        Program(
            "home_db_3", "Home Dumbbells", "Dumbbells and a bench, 3 days.", 3, BEGINNER, EquipmentProfile.HOME_DUMBBELLS,
            listOf(
                ProgramDay("Home A", listOf(GOBLET, "gb_db_bench", DB_ROW, DB_SHOULDER, RDL, PLANK)),
                ProgramDay("Home B", listOf(BULGARIAN, DB_INCLINE, DB_ROW_2, LATERAL, SKULL, DB_HAMMER, DB_CALF)),
            ),
        ),
        Program(
            "bodyweight_3", "Bodyweight Basics", "No equipment. Hotel room, terrace or park.", 3, BEGINNER, EquipmentProfile.BODYWEIGHT,
            listOf(
                ProgramDay("Bodyweight A", listOf(SQUAT_BW, PUSH_UP, TOWEL_ROW, REV_LUNGE, PLANK, CALF_BW)),
                ProgramDay("Bodyweight B", listOf(BULGARIAN, PIKE, PULL_UP, FLOOR_DIP, BRIDGE_CURL, CRUNCH)),
            ),
        ),
    )

    fun byId(id: String): Program? = all.firstOrNull { it.id == id }

    /** Best match for where and how often the user trains, and their experience. */
    fun recommend(equipment: EquipmentProfile, experience: TrainingExperience, daysPerWeek: Int): Program {
        val fits = all.filter { it.equipment == equipment }.ifEmpty { all.filter { it.equipment == EquipmentProfile.COMMERCIAL_GYM } }
        return fits.minBy { p ->
            val dayGap = kotlin.math.abs(p.daysPerWeek - daysPerWeek)
            val levelGap = kotlin.math.abs(p.level.ordinal - experience.ordinal)
            dayGap * 2 + levelGap
        }
    }
}

object CardioCalories {
    /** kcal = MET × kg × hours. */
    fun estimate(type: CardioType, minutes: Int, bodyKg: Double): Int = (type.met * bodyKg * minutes / 60.0).roundToInt()
}
