package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.BodyArea
import com.blez.caloriestracker.core.model.Exercise
import com.blez.caloriestracker.core.model.Injury

/** Which exercises load an injured area. Muscles count as primary movers only; joints use MuscleMap.joints. */
object InjuryRules {
    fun loads(e: Exercise, area: BodyArea): Boolean = when (area) {
        is BodyArea.Muscle -> area.group in MuscleMap.primary(e)
        is BodyArea.JointArea -> area.joint in MuscleMap.joints(e)
    }

    /** Open injuries this exercise would load. */
    fun affecting(e: Exercise, injuries: List<Injury>): List<Injury> = injuries.filter { it.isOpen && loads(e, it.area) }
}
