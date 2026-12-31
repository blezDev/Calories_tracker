package com.blez.caloriestracker.core.domain.usecase

import com.blez.caloriestracker.core.domain.calc.ReadinessCalc
import com.blez.caloriestracker.core.domain.calc.Volume
import com.blez.caloriestracker.core.domain.repository.DebriefRepository
import com.blez.caloriestracker.core.domain.repository.SmartAssistant
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import com.blez.caloriestracker.core.model.LoggedSet
import com.blez.caloriestracker.core.model.PrType
import com.blez.caloriestracker.core.model.ReadinessLevel
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Checks what the on-device model wrote before it's shown: short, plain, and with no number that wasn't
 * in the facts it was given (the app owns every number).
 */
object SmartGuard {
    private val num = Regex("""\d+(?:[.,]\d+)?""")

    fun numbersIn(text: String): Set<String> = num.findAll(text).map { it.value.replace(',', '.').trimEnd('0').trimEnd('.') }.toSet()

    /** Lines that pass, or null when the reply doesn't validate. */
    fun lines(raw: String?, facts: String, maxLines: Int = 3, maxWords: Int = 28): List<String>? {
        raw ?: return null
        val allowed = numbersIn(facts)
        val lines = raw.lines()
            .map { it.trim().removePrefix("-").removePrefix("•").removePrefix("*").trim().trim('"') }
            .filter { it.length >= 8 && !it.startsWith("{") && !it.startsWith("Here") }
            .take(maxLines)
        if (lines.isEmpty()) return null
        if (lines.any { l -> l.split(' ').size > maxWords || !allowed.containsAll(numbersIn(l)) }) return null
        return lines
    }

    fun sentence(raw: String?, facts: String, maxWords: Int = 40): String? = lines(raw, facts, 1, maxWords)?.first()
}

/** What the app found about a finished workout; the debrief is worded from these only. */
data class DebriefFacts(
    val name: String,
    val prs: List<String>,
    val volumeKg: Int,
    /** Working sets done. */
    val sets: Int = 0,
    /** Change against the last session with the same name, in percent; null when there's none. */
    val volumeChangePct: Int?,
    val improved: List<String>,
    val stalled: List<String>,
    val skippedSets: Int,
    val avgRpe: Double?,
    val lastAvgRpe: Double?,
    val readinessLow: Boolean,
    val cue: String,
) {
    fun asText(): String = buildList {
        add("Workout: $name.")
        if (prs.isNotEmpty()) add("New records: ${prs.joinToString("; ")}.")
        add("Working sets: $sets.")
        add("Total volume: $volumeKg kg" + (volumeChangePct?.let { ", ${if (it >= 0) "up" else "down"} ${abs(it)}% on last time" } ?: "") + ".")
        if (improved.isNotEmpty()) add("Went up: ${improved.joinToString(", ")}.")
        if (stalled.isNotEmpty()) add("Same as last time: ${stalled.joinToString(", ")}.")
        if (skippedSets > 0) add("Planned sets not done: $skippedSets.")
        avgRpe?.let { add("Average effort (RPE): ${"%.1f".format(it)}" + (lastAvgRpe?.let { l -> ", last time ${"%.1f".format(l)}" } ?: "") + ".") }
        if (readinessLow) add("Readiness was low today.")
        add("Cue for next time: $cue")
    }.joinToString("\n")

    /** The plain version, used without Smart or when the model's answer doesn't pass. */
    fun templateLines(): List<String> = buildList {
        when {
            prs.isNotEmpty() -> add("New record${if (prs.size > 1) "s" else ""}: ${prs.take(2).joinToString("; ")}.")
            volumeChangePct != null && volumeChangePct > 0 -> add("Volume up $volumeChangePct% on your last $name.")
            improved.isNotEmpty() -> add("Moved up on ${improved.take(3).joinToString(", ")}.")
            else -> add("$sets working set${if (sets == 1) "" else "s"} done.")
        }
        when {
            stalled.isNotEmpty() -> add("Same as last time on ${stalled.take(3).joinToString(", ")}.")
            skippedSets > 0 -> add("$skippedSets planned set${if (skippedSets > 1) "s" else ""} skipped.")
            volumeChangePct != null && volumeChangePct < -10 -> add("Volume down ${abs(volumeChangePct)}% on last time${if (readinessLow) ", fine on a low-readiness day" else ""}.")
        }
        add("Next time: $cue")
    }
}

/**
 * The post-workout debrief: the app works out the facts (records, volume, what moved and what stalled,
 * effort, readiness), the on-device model words them in 2–3 lines, and the templates cover the rest.
 */
class WorkoutDebrief @Inject constructor(
    private val workouts: WorkoutRepository,
    private val users: UserRepository,
    private val assistant: SmartAssistant,
    private val repo: DebriefRepository,
) {
    data class Result(val lines: List<String>, val smart: Boolean)

    suspend fun facts(sessionId: Long): DebriefFacts? {
        val w = workouts.session(sessionId) ?: return null
        val last = workouts.lastFinishedNamed(w.session.name, sessionId)
        val records = workouts.records.first().filter { it.sessionId == sessionId }
        val prs = records.filter { it.type == PrType.WEIGHT || it.type == PrType.REPS_AT_WEIGHT }
            .groupBy { it.exerciseName }.map { (name, l) ->
                val r = l.maxBy { it.value }
                "$name ${kg(r.weightKg ?: r.value)} kg × ${r.reps ?: 1}"
            }
        val done = w.sets.filter { it.completed && !it.isWarmup }
        val volume = Volume.of(w.sets)
        val lastVolume = last?.let { Volume.of(it.sets) }?.takeIf { it > 0 }
        val change = lastVolume?.let { ((volume - it) / it * 100).roundToInt() }

        val improved = mutableListOf<String>()
        val stalled = mutableListOf<String>()
        val lastBy = last?.sets?.filter { it.completed && !it.isWarmup }?.groupBy { it.exerciseId }.orEmpty()
        done.groupBy { it.exerciseId }.forEach { (id, sets) ->
            val before = lastBy[id] ?: return@forEach
            val now = best(sets); val then = best(before)
            when {
                now > then + 0.01 -> improved += sets.first().exerciseName
                abs(now - then) <= 0.01 -> stalled += sets.first().exerciseName
            }
        }
        val rpe = done.mapNotNull { it.rpe }.takeIf { it.size >= 2 }?.average()
        val lastRpe = last?.sets?.mapNotNull { it.rpe }?.takeIf { it.size >= 2 }?.average()
        val skipped = w.sets.count { !it.completed && !it.isWarmup }
        val today = LocalDate.now().toEpochDay()
        val readiness = users.settings.first().readiness.lastOrNull { it.epochDay == today }
        val low = readiness?.let { ReadinessCalc.level(it) != ReadinessLevel.GREEN } == true

        val cue = when {
            stalled.isNotEmpty() -> "on ${stalled.first()}, add one rep per set before adding weight."
            rpe != null && rpe >= 9.0 -> "leave a rep or two in the tank on most sets; save all-out efforts for the last set."
            skipped >= 3 -> "plan only the sets you can finish, then add one back."
            improved.isNotEmpty() -> "keep the same plan and try a small jump on ${improved.first()}."
            prs.isNotEmpty() -> "repeat this session and aim to match today's numbers."
            else -> "beat one number from today, even by a single rep."
        }
        return DebriefFacts(w.session.name, prs, volume.roundToInt(), done.size, change, improved, stalled, skipped, rpe, lastRpe, low, cue)
    }

    /** Builds, saves and returns the debrief. [templateFirst] is called with the plain lines before the model answers. */
    suspend operator fun invoke(sessionId: Long, templateFirst: (List<String>) -> Unit = {}): Result? {
        repo.get(sessionId)?.let { return Result(it, false) }
        val f = facts(sessionId) ?: return null
        val plain = f.templateLines()
        templateFirst(plain)
        val facts = f.asText()
        val reply = if (users.settings.first().smartEnabled) {
            assistant.generate(
                prompt = "Facts about the workout I just finished:\n$facts\n\nWrite 2 or 3 short lines (under 25 words each) as my coach: what went well, what stalled, and the cue for next time. Use only these facts and numbers. No greeting, no lists, plain text.",
                system = "You are Gym Buddy, an upbeat, practical gym coach. You only state facts you were given.",
                timeoutMs = 12_000,
            )
        } else null
        val worded = SmartGuard.lines(reply, facts)?.takeIf { it.size >= 2 }
        val result = Result(worded ?: plain, worded != null)
        repo.save(sessionId, result.lines, result.smart)
        return result
    }

    private fun best(sets: List<LoggedSet>): Double = sets.maxOfOrNull { s ->
        val wkg = s.weightKg ?: 0.0
        val reps = s.reps ?: 0
        // Epley e1RM, or reps alone for bodyweight moves.
        if (wkg > 0) wkg * (1 + reps / 30.0) else reps.toDouble()
    } ?: 0.0

    private fun kg(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else "%.1f".format(v)
}

