package com.blez.caloriestracker.core.common

import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** One place for "now", so date logic stays consistent. */
interface TimeProvider {
    val clock: Clock
    fun today(): LocalDate = LocalDate.now(clock)
    fun now(): LocalDateTime = LocalDateTime.now(clock)
    fun nowMs(): Long = clock.millis()
    fun zone(): ZoneId = clock.zone
}

class SystemTimeProvider : TimeProvider {
    override val clock: Clock get() = Clock.systemDefaultZone()
}
