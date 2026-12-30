package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.LoggedSet

/**
 * Superset order: exercises in a group alternate round by round (A1 set 1, A2 set 1, A1 set 2 …);
 * everything else runs exercise by exercise.
 */
object Supersets {
    private fun key(s: LoggedSet) =
        if (s.supersetGroup != null) Triple(s.supersetGroup, s.setIndex, s.exerciseOrder) else Triple(s.exerciseOrder, s.setIndex, s.exerciseOrder)

    fun ordered(sets: List<LoggedSet>): List<LoggedSet> =
        sets.sortedWith(compareBy<LoggedSet>({ key(it).first }, { key(it).second }, { key(it).third }))

    fun next(sets: List<LoggedSet>): LoggedSet? = ordered(sets).firstOrNull { !it.completed }

    /** After finishing [done]: true when the next set is the partner exercise in the same round (switch, no rest). */
    fun isSwitch(done: LoggedSet, sets: List<LoggedSet>): Boolean {
        val g = done.supersetGroup ?: return false
        val n = next(sets) ?: return false
        return n.supersetGroup == g && n.exerciseOrder != done.exerciseOrder && n.setIndex == done.setIndex
    }

    /** "A1", "A2", "B1" … for grouped exercises, keyed by exercise order. */
    fun labels(sets: List<LoggedSet>): Map<Int, String> {
        val groups = sets.filter { it.supersetGroup != null }.groupBy { it.supersetGroup!! }.toSortedMap()
        val out = mutableMapOf<Int, String>()
        groups.entries.forEachIndexed { gi, (_, gs) ->
            val letter = ('A' + gi % 26)
            gs.map { it.exerciseOrder }.distinct().sorted().forEachIndexed { i, order -> out[order] = "$letter${i + 1}" }
        }
        return out
    }

    /** Superset, tri-set or circuit, by size. */
    fun kind(size: Int) = when { size <= 2 -> "Superset"; size == 3 -> "Tri-set"; else -> "Circuit" }
}
