package com.blez.caloriestracker.core.model

data class InjuryCheckIn(val epochDay: Long, val pain: Int)

/** A logged niggle or injury. Pain 0 (gone) to 5 (severe). Never a diagnosis. */
data class Injury(
    val id: Long,
    val area: BodyArea,
    val startPain: Int,
    val startEpochDay: Long,
    val expectedDays: Int,
    val notes: String,
    val closedEpochDay: Long?,
    val checkIns: List<InjuryCheckIn>,
) {
    val isOpen get() = closedEpochDay == null
    val pain get() = checkIns.maxByOrNull { it.epochDay }?.pain ?: startPain
    val expectedEnd get() = startEpochDay + expectedDays
    fun day(today: Long) = (today - startEpochDay + 1).coerceAtLeast(1)
    fun checkedIn(today: Long) = checkIns.any { it.epochDay == today } || startEpochDay == today
    /** Pain 4-5 or more than two weeks: suggest seeing a physio or doctor. */
    fun seePro(today: Long) = isOpen && (pain >= 4 || today - startEpochDay > 14)
}
