package com.blez.caloriestracker.core.model

/** The muscle groups drawn on the body diagram. [front]/[back] say which view shows them. */
enum class MuscleGroup(val label: String, val front: Boolean, val back: Boolean) {
    CHEST("Chest", true, false),
    FRONT_DELTS("Front delts", true, false),
    SIDE_DELTS("Side delts", true, true),
    REAR_DELTS("Rear delts", false, true),
    BICEPS("Biceps", true, false),
    TRICEPS("Triceps", false, true),
    FOREARMS("Forearms", true, true),
    ABS("Abs", true, false),
    OBLIQUES("Obliques", true, false),
    TRAPS("Traps", true, true),
    LATS("Lats", false, true),
    LOWER_BACK("Lower back", false, true),
    GLUTES("Glutes", false, true),
    QUADS("Quads", true, false),
    ADDUCTORS("Adductors", true, false),
    HAMSTRINGS("Hamstrings", false, true),
    CALVES("Calves", true, true),
    NECK("Neck", true, true),
}

/** Joints for the injury log; each exercise loads some of them. */
enum class Joint(val label: String) {
    NECK("Neck"), SHOULDER("Shoulder"), ELBOW("Elbow"), WRIST("Wrist"),
    LOWER_BACK("Lower back"), HIP("Hip"), KNEE("Knee"), ANKLE("Ankle"),
}

/** Something on the body diagram: a muscle or a joint. */
sealed interface BodyArea {
    val label: String
    /** Stable storage key: "M:QUADS" or "J:KNEE". */
    val key: String
    data class Muscle(val group: MuscleGroup) : BodyArea {
        override val label get() = group.label
        override val key get() = "M:${group.name}"
    }
    data class JointArea(val joint: Joint) : BodyArea {
        override val label get() = joint.label
        override val key get() = "J:${joint.name}"
    }

    companion object {
        fun fromKey(key: String): BodyArea? {
            val (kind, name) = key.split(':', limit = 2).takeIf { it.size == 2 } ?: return null
            return when (kind) {
                "M" -> MuscleGroup.entries.firstOrNull { it.name == name }?.let(::Muscle)
                "J" -> Joint.entries.firstOrNull { it.name == name }?.let(::JointArea)
                else -> null
            }
        }
    }
}
