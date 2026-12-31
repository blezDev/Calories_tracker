package com.blez.caloriestracker.core.domain.usecase

import com.blez.caloriestracker.core.domain.calc.MuscleMap
import com.blez.caloriestracker.core.domain.repository.ExerciseRepository
import com.blez.caloriestracker.core.domain.repository.MealRepository
import com.blez.caloriestracker.core.domain.repository.SmartAssistant
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WaterRepository
import com.blez.caloriestracker.core.domain.repository.WeightRepository
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import com.blez.caloriestracker.core.model.MuscleGroup
import com.blez.caloriestracker.core.model.PrType
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt

enum class DataMetric(val label: String, val unit: String) {
    KCAL("calories", "kcal"), PROTEIN("protein", "g"), CARBS("carbs", "g"), FAT("fat", "g"), WATER("water", "ml"),
}

data class DateRange(val from: LocalDate, val to: LocalDate, val label: String) {
    val days: Int get() = ChronoUnit.DAYS.between(from, to).toInt() + 1
}

/** The fixed set of questions Buddy can answer from your logs. The model may only pick one of these. */
sealed interface DataQuery {
    data class Amount(val metric: DataMetric, val range: DateRange) : DataQuery
    data class LastTrained(val target: String) : DataQuery
    data class Best(val exercise: String) : DataQuery
    data class WorkoutCount(val range: DateRange) : DataQuery
    data class WeightChange(val range: DateRange) : DataQuery
    data object Streak : DataQuery
}

/** The answer: one sentence with the real numbers, plus optional detail rows (label → value). */
data class DataAnswer(val text: String, val rows: List<Pair<String, String>> = emptyList()) {
    fun asChat(): String = if (rows.isEmpty()) text else text + "\n\n" + rows.joinToString("\n") { "${it.first}: ${it.second}" }
}

/** Turns a question into a [DataQuery] with keyword rules. Pure, so it's easy to check by hand. */
object DataQueryParser {
    private val dataWords = Regex("""\b(how much|how many|average|avg|in total|total|when did i|last time i|when was the last|my (best|pr|record|heaviest|max|streak)|streak|what did i (eat|have|drink|log)|did i (lose|gain)|have i (lost|gained))\b""")
    private val numbers = mapOf("one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "ten" to 10, "fourteen" to 14, "thirty" to 30)

    /** Worth answering from the logs (rather than chatting) when it reads like a question about your numbers. */
    fun looksLikeData(q: String): Boolean {
        val s = q.lowercase()
        // Advice questions ("how much protein should I eat?") go to the coach, not the logs.
        if (Regex("""\b(should|could|would|how do|how to|is it|ideal|recommend|enough|need to|best way)\b""").containsMatchIn(s)) return false
        return dataWords.containsMatchIn(s)
    }

    fun range(q: String, today: LocalDate, default: String = "today"): DateRange {
        val s = q.lowercase()
        Regex("""(?:last|past|previous)\s+(\d+|\w+)\s+(day|week|month)s?""").find(s)?.let { m ->
            val n = (m.groupValues[1].toIntOrNull() ?: numbers[m.groupValues[1]] ?: return@let null).coerceIn(1, 92)
            val days = when (m.groupValues[2]) { "week" -> n * 7; "month" -> n * 30; else -> n }.coerceAtMost(92)
            return DateRange(today.minusDays(days - 1L), today, "the last $days days")
        }
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return when {
            "yesterday" in s -> DateRange(today.minusDays(1), today.minusDays(1), "yesterday")
            "today" in s || "so far" in s -> DateRange(today, today, "today")
            "last week" in s || "previous week" in s -> DateRange(monday.minusDays(7), monday.minusDays(1), "last week")
            "this week" in s || "week" in s -> DateRange(monday, today, "this week")
            "last month" in s -> today.minusMonths(1).let { m -> DateRange(m.withDayOfMonth(1), m.withDayOfMonth(m.lengthOfMonth()), "last month") }
            "this month" in s || "month" in s -> DateRange(today.withDayOfMonth(1), today, "this month")
            else -> when (default) {
                "week" -> DateRange(today.minusDays(6), today, "the last 7 days")
                "month" -> DateRange(today.minusDays(29), today, "the last 30 days")
                else -> DateRange(today, today, "today")
            }
        }
    }

    private fun metric(s: String): DataMetric? = when {
        "protein" in s -> DataMetric.PROTEIN
        Regex("""\bcarb""").containsMatchIn(s) -> DataMetric.CARBS
        Regex("""\bfats?\b""").containsMatchIn(s) && "fat loss" !in s -> DataMetric.FAT
        Regex("""\b(water|drink|drank|hydrat|glass)""").containsMatchIn(s) -> DataMetric.WATER
        Regex("""\b(calorie|kcal|eat|ate|food)""").containsMatchIn(s) -> DataMetric.KCAL
        else -> null
    }

    fun parse(q: String, today: LocalDate): DataQuery? {
        val s = q.lowercase().trim().trimEnd('?', '.', '!')
        if ("streak" in s) return DataQuery.Streak
        Regex("""(?:when did i last|last time i|when was the last time i|when did i)\s+(?:train|trained|do|did|hit|work(?:ed)? out|lift(?:ed)?)\s+(?:my\s+)?(.+?)(?:\s+last)?$""").find(s)?.let {
            return DataQuery.LastTrained(it.groupValues[1].trim())
        }
        Regex("""(?:my\s+(?:best|pr|record|heaviest|max)|(?:pr|record|heaviest lift)\s+(?:on|for|in))\s+(?:on|for|in|at)?\s*(?:my\s+)?(.+)""").find(s)?.let { m ->
            val target = m.groupValues[1].removeSuffix(" ever").trim()
            if (target.isNotBlank() && metric(target) == null && "streak" !in target) return DataQuery.Best(target)
        }
        if (Regex("""how many\s+(workouts|sessions|times|days)""").containsMatchIn(s) && Regex("""(workout|session|train|gym|lift|work out)""").containsMatchIn(s)) {
            return DataQuery.WorkoutCount(range(s, today, default = "week"))
        }
        if (Regex("""\b(weigh|weight)""").containsMatchIn(s) && (looksLikeData(s) || "my weight" in s)) return DataQuery.WeightChange(range(s, today, default = "month"))
        val m = metric(s) ?: return null
        // Only clear questions about your numbers ("how much…", "average…"); "what should I eat?" stays with the coach.
        if (!looksLikeData(s)) return null
        val multi = Regex("""\b(average|avg|per day|daily)""").containsMatchIn(s)
        return DataQuery.Amount(m, range(s, today, default = if (multi) "week" else "today"))
    }

    /** Reads the model's JSON pick; anything outside the allowed values is rejected. */
    fun fromModel(raw: String?, today: LocalDate): DataQuery? {
        raw ?: return null
        fun field(k: String) = Regex(""""$k"\s*:\s*"([^"]{1,40})"""").find(raw)?.groupValues?.get(1)?.lowercase()?.trim()
        val type = field("type") ?: return null
        val range = field("range")?.replace('_', ' ')?.let { range(it, today, default = "week") } ?: range("", today, default = "week")
        val target = field("target")
        return when (type) {
            "amount" -> field("metric")?.let { m -> DataMetric.entries.firstOrNull { it.name.equals(m, true) || it.label == m } }?.let { DataQuery.Amount(it, range) }
            "last_trained" -> target?.let { DataQuery.LastTrained(it) }
            "best" -> target?.let { DataQuery.Best(it) }
            "workout_count" -> DataQuery.WorkoutCount(range)
            "weight_change" -> DataQuery.WeightChange(range)
            "streak" -> DataQuery.Streak
            else -> null
        }
    }

    /** Muscle groups for everyday words ("legs", "back"), or null when it's probably an exercise name. */
    fun muscles(target: String): Set<MuscleGroup>? {
        val t = target.lowercase()
        return when {
            "leg" in t -> setOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.CALVES, MuscleGroup.ADDUCTORS)
            "back" in t && "lower" in t -> setOf(MuscleGroup.LOWER_BACK)
            "back" in t -> setOf(MuscleGroup.LATS, MuscleGroup.TRAPS, MuscleGroup.REAR_DELTS, MuscleGroup.LOWER_BACK)
            "arm" in t -> setOf(MuscleGroup.BICEPS, MuscleGroup.TRICEPS, MuscleGroup.FOREARMS)
            "shoulder" in t || "delt" in t -> setOf(MuscleGroup.FRONT_DELTS, MuscleGroup.SIDE_DELTS, MuscleGroup.REAR_DELTS)
            "core" in t || "abs" in t || "ab " in "$t " -> setOf(MuscleGroup.ABS, MuscleGroup.OBLIQUES)
            "glute" in t || "butt" in t -> setOf(MuscleGroup.GLUTES)
            "quad" in t -> setOf(MuscleGroup.QUADS)
            "hamstring" in t -> setOf(MuscleGroup.HAMSTRINGS)
            "calf" in t || "calves" in t -> setOf(MuscleGroup.CALVES)
            else -> MuscleGroup.entries.filter { t.contains(it.label.lowercase()) }.toSet().ifEmpty { null }
        }
    }

    val examples = listOf(
        "What was my average protein last week?",
        "When did I last train legs?",
        "How much water did I drink yesterday?",
        "What's my best bench press?",
        "How many workouts this month?",
    )
}

/**
 * "Ask your data": answers questions about your own logs. Rules map the question to a [DataQuery]
 * (the on-device model is only a fallback for that mapping), and the app computes every number.
 */
class AskData @Inject constructor(
    private val meals: MealRepository,
    private val water: WaterRepository,
    private val weights: WeightRepository,
    private val workouts: WorkoutRepository,
    private val exercises: ExerciseRepository,
    private val users: UserRepository,
    private val assistant: SmartAssistant,
    private val game: ObserveGame,
) {
    private val day = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

    /** An answer when the question is about your logs; null to let the normal chat handle it. */
    suspend fun answer(question: String, today: LocalDate = LocalDate.now()): DataAnswer? {
        val looks = DataQueryParser.looksLikeData(question)
        val q = DataQueryParser.parse(question, today)
            ?: (if (looks && users.settings.first().smartEnabled) DataQueryParser.fromModel(askModel(question), today) else null)
        if (q == null) {
            return if (looks) DataAnswer("I can't answer that one from your logs yet. Try one of these:", DataQueryParser.examples.map { "•" to it }) else null
        }
        return runCatching { run(q, today) }.getOrNull()
    }

    private suspend fun askModel(question: String): String? = assistant.generate(
        prompt = """
            Map this question to one query. Question: "$question"
            Reply with JSON only: {"type": one of amount|last_trained|best|workout_count|weight_change|streak,
            "metric": one of kcal|protein|carbs|fat|water (for amount),
            "range": one of today|yesterday|this_week|last_week|last_7_days|last_30_days|this_month|last_month,
            "target": muscle or exercise name (for last_trained and best)}
        """.trimIndent(),
        system = "You convert questions into JSON queries. You answer with compact JSON and nothing else.",
        timeoutMs = 8_000,
    )

    private suspend fun run(q: DataQuery, today: LocalDate): DataAnswer = when (q) {
        is DataQuery.Amount -> amount(q)
        is DataQuery.LastTrained -> lastTrained(q.target, today)
        is DataQuery.Best -> best(q.exercise)
        is DataQuery.WorkoutCount -> workoutCount(q.range)
        is DataQuery.WeightChange -> weightChange(q.range)
        DataQuery.Streak -> game().first().let { g ->
            DataAnswer("Your streak is ${g.streak} day${if (g.streak == 1) "" else "s"}. Your best is ${g.bestStreak}.")
        }
    }

    private suspend fun amount(q: DataQuery.Amount): DataAnswer {
        val r = q.range
        val perDay: Map<LocalDate, Double> = when (q.metric) {
            DataMetric.WATER -> water.dayTotals(r.from, r.to).first().mapValues { it.value.toDouble() }
            DataMetric.KCAL, DataMetric.PROTEIN -> meals.dayLogs(r.from, r.to).first().filter { it.meals > 0 }
                .associate { it.date to if (q.metric == DataMetric.KCAL) it.kcal else it.proteinG }
            DataMetric.CARBS, DataMetric.FAT -> buildMap {
                var d = r.from
                while (!d.isAfter(r.to)) {
                    val e = meals.entriesFor(d).first()
                    if (e.isNotEmpty()) put(d, e.sumOf { if (q.metric == DataMetric.CARBS) it.carbsG else it.fatG })
                    d = d.plusDays(1)
                }
            }
        }.filterValues { it > 0 }
        val unit = q.metric.unit
        fun v(x: Double) = if (q.metric == DataMetric.WATER && x >= 1000) "%.1f L".format(Locale.ENGLISH, x / 1000) else "${x.roundToInt()} $unit"
        if (perDay.isEmpty()) return DataAnswer("Nothing logged for ${q.metric.label} ${r.label}.")
        val total = perDay.values.sum()
        if (r.days == 1) return DataAnswer("You had ${v(total)} of ${q.metric.label} ${r.label}.".replace("of water", "of water logged"))
        val avg = total / perDay.size
        val rows = if (r.days <= 7) perDay.toSortedMap().map { (d, x) -> d.format(day) to v(x) } else emptyList()
        return DataAnswer(
            "Your average ${q.metric.label} ${r.label} was ${v(avg)} a day, over ${perDay.size} logged day${if (perDay.size == 1) "" else "s"}. Total: ${v(total)}.",
            rows,
        )
    }

    private suspend fun lastTrained(target: String, today: LocalDate): DataAnswer {
        val from = today.minusDays(180).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val sets = workouts.completedSetsBetween(from, System.currentTimeMillis()).first().filter { !it.isWarmup }
        val groups = DataQueryParser.muscles(target)
        val catalog = if (groups != null) exercises.all().associateBy { it.id } else emptyMap()
        val match = sets.filter { s ->
            if (groups != null) catalog[s.exerciseId]?.targetMuscles?.any { MuscleMap.groupOf(it) in groups } == true
            else s.exerciseName.lowercase().contains(target.lowercase().removeSuffix("s"))
        }
        val last = match.maxByOrNull { it.completedAtMs ?: 0L }
            ?: return DataAnswer("I couldn't find ${target.trim()} in your workouts from the last 6 months.")
        val at = Instant.ofEpochMilli(last.completedAtMs ?: 0L).atZone(ZoneId.systemDefault()).toLocalDate()
        val ago = ChronoUnit.DAYS.between(at, today)
        val agoText = when (ago) { 0L -> "today"; 1L -> "yesterday"; else -> "$ago days ago" }
        val names = match.filter { it.sessionId == last.sessionId }.map { it.exerciseName }.distinct()
        return DataAnswer("You last trained ${target.trim()} $agoText (${at.format(day)}).", names.map { "Exercise" to it })
    }

    private suspend fun best(exercise: String): DataAnswer {
        val t = exercise.lowercase().removeSuffix("s")
        val recs = workouts.records.first().filter { it.exerciseName.lowercase().contains(t) }
        if (recs.isEmpty()) return DataAnswer("No records for $exercise yet.")
        val heaviest = recs.filter { it.type == PrType.WEIGHT }.maxByOrNull { it.value }
        val e1rm = recs.filter { it.type == PrType.E1RM }.maxByOrNull { it.value }
        val name = (heaviest ?: e1rm ?: recs.first()).exerciseName
        val parts = buildList {
            heaviest?.let { add("heaviest ${kg(it.weightKg ?: it.value)} kg × ${it.reps ?: 1}") }
            e1rm?.let { add("estimated 1-rep max ${it.value.roundToInt()} kg") }
        }
        return DataAnswer("Your best $name: ${parts.joinToString(", ").ifEmpty { "no weighted sets yet" }}.")
    }

    private suspend fun workoutCount(r: DateRange): DataAnswer {
        val zone = ZoneId.systemDefault()
        val done = workouts.history.first().filter { s ->
            val end = s.endedAtMs ?: return@filter false
            Instant.ofEpochMilli(end).atZone(zone).toLocalDate().let { !it.isBefore(r.from) && !it.isAfter(r.to) }
        }
        return DataAnswer(
            "You did ${done.size} workout${if (done.size == 1) "" else "s"} ${r.label}.",
            done.take(7).map { Instant.ofEpochMilli(it.startedAtMs).atZone(zone).toLocalDate().format(day) to it.name },
        )
    }

    private suspend fun weightChange(r: DateRange): DataAnswer {
        val all = weights.weighIns.first().sortedBy { it.date }
        val inRange = all.filter { !it.date.isBefore(r.from) && !it.date.isAfter(r.to) }
        val latest = all.lastOrNull() ?: return DataAnswer("No weigh-ins logged yet.")
        if (inRange.size < 2) return DataAnswer("Your last weigh-in was ${kg(latest.weightKg)} kg on ${latest.date.format(day)}. Not enough weigh-ins ${r.label} to show a change.")
        val diff = inRange.last().weightKg - inRange.first().weightKg
        val dir = when { abs(diff) < 0.05 -> "no change"; diff < 0 -> "down ${kg(-diff)} kg"; else -> "up ${kg(diff)} kg" }
        return DataAnswer("Your weight ${r.label}: ${kg(inRange.first().weightKg)} kg → ${kg(inRange.last().weightKg)} kg ($dir). Daily numbers swing with water, so the Weight screen's trend is the better guide.")
    }

    private fun kg(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else "%.1f".format(Locale.ENGLISH, v)
}
