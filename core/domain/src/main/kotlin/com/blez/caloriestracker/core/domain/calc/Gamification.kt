package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.DailyTargets
import com.blez.caloriestracker.core.model.LoggedSet
import com.blez.caloriestracker.core.model.PersonalRecord
import com.blez.caloriestracker.core.model.WorkoutSession
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.random.Random

/** Everything that happened on one day. */
data class DayFacts(
    val date: LocalDate,
    val meals: Int = 0,
    val kcal: Double = 0.0,
    val proteinG: Double = 0.0,
    val firstMealMs: Long? = null,
    val waterMl: Int = 0,
    val workouts: Int = 0,
    val sets: Int = 0,
    val volumeKg: Double = 0.0,
    val prs: Int = 0,
    val earliestWorkoutHour: Int? = null,
    /** A fast that reached its target ended (or reached it) on this day. */
    val fasted: Boolean = false,
    /** A fast was running at some point this day. */
    val fasting: Boolean = false,
    /** Rest-day missions done (mobility, walk, stretch, water). */
    val missions: Int = 0,
) {
    fun kcalHit(t: DailyTargets) = meals >= 2 && kcal in t.kcal * 0.85..t.kcal * 1.05
    fun proteinHit(t: DailyTargets) = proteinG >= t.proteinG * 0.9
    fun waterHit(t: DailyTargets) = waterMl >= t.waterMl * 0.95
    fun active(t: DailyTargets) = meals > 0 || workouts > 0 || waterMl >= t.waterMl / 2 || missions >= 2
}

/** Today's odds for a habit, from its on-phone model; [weekdayRate] explains it. */
data class HabitRisk(val habit: String, val probability: Double, val weekdayRate: Double, val doneToday: Boolean) {
    val atRisk: Boolean get() = !doneToday && probability < 0.4
}

data class Quest(val id: String, val title: String, val done: Boolean, val xp: Int = Gamification.QUEST_XP)
/** A chain of quests done in order for bonus XP. */
data class HabitStack(val title: String, val steps: List<Quest>, val bonusXp: Int = Gamification.STACK_XP) {
    val done get() = steps.all { it.done }
    /** Index of the next step to do (steps after it are locked). */
    val next get() = steps.indexOfFirst { !it.done }.let { if (it < 0) steps.size else it }
}

/** This week's boss: workouts and good days deal damage; beat it by Sunday for bonus XP. */
data class WeeklyBoss(val name: String, val maxHp: Int, val damage: Int, val hits: List<String>) {
    val hp get() = (maxHp - damage).coerceAtLeast(0)
    val defeated get() = damage >= maxHp
}

/** A broken streak that can still be saved: finish all 3 quests on [deadline] or the day before. */
data class StreakRepair(val missedDay: LocalDate, val deadline: LocalDate, val streakBefore: Int)

data class WeeklyChallenge(val title: String, val progress: Int, val goal: Int) { val done get() = progress >= goal }
data class Badge(val id: String, val title: String, val description: String, val earnedOn: LocalDate?)

enum class CardTier(val label: String, val min: Int) { BRONZE("Bronze", 1), SILVER("Silver", 6), GOLD("Gold", 15), PLATINUM("Platinum", 35), MYTHIC("Mythic", 70) }

data class ExerciseCard(
    val exerciseId: String,
    val name: String,
    val sessions: Int,
    val volumeKg: Double,
    val prs: Int,
    val bestKg: Double?,
    val tier: CardTier,
    /** Points to the next tier, or null at Mythic. */
    val toNext: Int?,
) { val score get() = sessions + 2 * prs }

data class GameState(
    val xp: Int = 0,
    val level: Int = 1,
    val xpInLevel: Int = 0,
    val xpForNext: Int = Gamification.xpToNext(1),
    val prestige: Int = 0,
    val canPrestige: Boolean = false,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val freezeTokens: Int = 0,
    val frozenDays: Set<LocalDate> = emptySet(),
    val todayXp: Int = 0,
    val quests: List<Quest> = emptyList(),
    val challenge: WeeklyChallenge? = null,
    val badges: List<Badge> = emptyList(),
    val cards: List<ExerciseCard> = emptyList(),
    /** 0..4 per day for the 52-week heat-strip. */
    val heat: Map<LocalDate, Int> = emptyMap(),
    val days: Map<LocalDate, DayFacts> = emptyMap(),
    val risks: List<HabitRisk> = emptyList(),
    /** Shown while fasting or after a fast today. */
    val fastQuest: Quest? = null,
    val stack: HabitStack? = null,
    val boss: WeeklyBoss? = null,
    /** Pending streak repair, if one can still be done. */
    val repair: StreakRepair? = null,
    /** Days saved by a streak repair. */
    val repairedDays: Set<LocalDate> = emptySet(),
)

/** Stored extras that can't be derived from logs. */
data class GameExtras(
    val bonusXp: Map<LocalDate, Int> = emptyMap(),
    val prestigeOffsets: List<Int> = emptyList(),
    /** Adaptive quest picks per day; days without one use the date-seeded shuffle. */
    val questPicks: Map<LocalDate, List<String>> = emptyMap(),
    /** Planned festival days: they keep the streak whatever you log. */
    val festivalDays: Set<LocalDate> = emptySet(),
    /** Your own habit stack (quest ids); null uses the stack of the day. */
    val habitStack: List<String>? = null,
    /** Rest-day missions ticked per day. */
    val restMissions: Map<LocalDate, Set<String>> = emptyMap(),
)

/** Rest-day missions: light work that still counts. Two of them keep the streak; each is worth XP. */
object RestMissions {
    data class Mission(val id: String, val title: String, val detail: String, val auto: Boolean = false)
    const val XP = 10
    val all = listOf(
        Mission("mobility", "Mobility session", "10 minutes of easy holds for what's recovering"),
        Mission("walk", "Easy walk", "About 5,000 steps, no pace goal"),
        Mission("stretch", "Stretch before bed", "5 minutes: hips, hamstrings, chest"),
        Mission("water", "Hit your water", "Done automatically when you reach your target", auto = true),
    )
    /** Done count for a day: ticked ones plus water when the target is hit. */
    fun count(ticked: Set<String>, f: DayFacts?, t: DailyTargets): Int =
        ticked.count { id -> all.any { it.id == id && !it.auto } } + if (f?.waterHit(t) == true && ticked.isNotEmpty()) 1 else 0
}

/**
 * XP, levels, streaks, quests, badges and cards, all derived from what you logged, so editing or
 * deleting a log keeps everything consistent. Nothing here rewards anything but your own activity.
 */
object Gamification {
    const val QUEST_XP = 15
    const val STACK_XP = 30
    const val BOSS_XP = 150
    const val REPAIR_GAP_DAYS = 30
    const val MAX_LEVEL = 50
    const val MAX_PRESTIGE = 10

    /** XP to go from [level] to the next: 100, 125, 150… */
    fun xpToNext(level: Int) = 100 + 25 * (level - 1)
    fun xpForLevel(level: Int) = (1 until level).sumOf { xpToNext(it) }

    fun buildDays(
        from: LocalDate,
        to: LocalDate,
        meals: List<com.blez.caloriestracker.core.model.DayLog>,
        water: Map<LocalDate, Int>,
        sessions: List<WorkoutSession>,
        sets: List<LoggedSet>,
        records: List<PersonalRecord>,
        zone: ZoneId = ZoneId.systemDefault(),
        fasts: List<com.blez.caloriestracker.core.model.FastSession> = emptyList(),
        nowMs: Long = System.currentTimeMillis(),
    ): Map<LocalDate, DayFacts> {
        fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
        val done = sessions.filter { it.endedAtMs != null }
        val sessionDay = done.associate { it.id to day(it.startedAtMs) }
        val byDay = HashMap<LocalDate, DayFacts>()
        fun get(d: LocalDate) = byDay.getOrPut(d) { DayFacts(d) }
        meals.forEach { m -> byDay[m.date] = get(m.date).copy(meals = m.meals, kcal = m.kcal, proteinG = m.proteinG, firstMealMs = m.firstMealMs) }
        water.forEach { (d, ml) -> byDay[d] = get(d).copy(waterMl = ml) }
        done.forEach { s ->
            val d = day(s.startedAtMs)
            val hour = Instant.ofEpochMilli(s.startedAtMs).atZone(zone).hour
            val f = get(d)
            byDay[d] = f.copy(workouts = f.workouts + 1, earliestWorkoutHour = minOf(f.earliestWorkoutHour ?: 24, hour))
        }
        sets.filter { it.completed && !it.isWarmup }.forEach { st ->
            val d = sessionDay[st.sessionId] ?: return@forEach
            val f = get(d)
            byDay[d] = f.copy(sets = f.sets + 1, volumeKg = f.volumeKg + (st.weightKg ?: 0.0) * (st.reps ?: 0))
        }
        records.forEach { r ->
            val d = sessionDay[r.sessionId] ?: return@forEach
            val f = get(d)
            byDay[d] = f.copy(prs = f.prs + 1)
        }
        fasts.forEach { fs ->
            val goal = fs.startMs + fs.targetHours * 3_600_000L
            val end = fs.endMs ?: nowMs
            var d = day(fs.startMs)
            val last = day(end)
            while (!d.isAfter(last)) { byDay[d] = get(d).copy(fasting = true); d = d.plusDays(1) }
            if (end >= goal) { val gd = day(goal); byDay[gd] = get(gd).copy(fasted = true) }
        }
        return byDay.filterKeys { !it.isBefore(from) && !it.isAfter(to) }
    }

    private data class QuestDef(val id: String, val title: String, val check: (DayFacts, DailyTargets) -> Boolean)

    private val questPool = listOf(
        QuestDef("meals3", "Log 3 meals") { f, _ -> f.meals >= 3 },
        QuestDef("protein", "Hit your protein target") { f, t -> f.proteinHit(t) },
        QuestDef("water", "Drink your water target") { f, t -> f.waterHit(t) },
        QuestDef("breakfast", "Log breakfast before 10 AM") { f, _ ->
            f.firstMealMs?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).hour < 10 } == true
        },
        QuestDef("workout", "Finish a workout") { f, _ -> f.workouts > 0 },
        QuestDef("calories", "Stay within your calories") { f, t -> f.kcalHit(t) },
        QuestDef("sets15", "Log 15 working sets") { f, _ -> f.sets >= 15 },
    )

    /** Picks made for days (set by [compute]); read by [questsFor]. */
    @Volatile private var picks: Map<LocalDate, List<String>> = emptyMap()

    val questIds: List<String> get() = questPool.map { it.id }
    fun questDone(id: String, f: DayFacts, t: DailyTargets): Boolean = questPool.firstOrNull { it.id == id }?.check?.invoke(f, t) == true

    /** Three quests a day, the same all day: the adaptive pick if one was made, else seeded by the date. */
    fun questsFor(date: LocalDate, f: DayFacts, t: DailyTargets): List<Quest> {
        val chosen = picks[date]?.mapNotNull { id -> questPool.firstOrNull { it.id == id } }?.takeIf { it.size == 3 }
            ?: questPool.shuffled(Random(date.toEpochDay())).take(3)
        return chosen.map { Quest(it.id, it.title, it.check(f, t)) }
    }

    /**
     * Adaptive quests: per-quest habit models predict today's completion odds; pick the 3 closest to
     * ~67% (achievable but a stretch). Null until there are [HabitModel.MIN_DAYS] days of history.
     */
    fun adaptivePicks(days: Map<LocalDate, DayFacts>, t: DailyTargets, today: LocalDate): List<String>? {
        val start = days.keys.minOrNull() ?: return null
        if (java.time.temporal.ChronoUnit.DAYS.between(start, today) < HabitModel.MIN_DAYS) return null
        val odds = questPool.mapNotNull { q ->
            HabitModel.probability(start, today) { d -> days[d]?.let { q.check(it, t) } == true }?.let { q.id to it }
        }
        if (odds.size < 3) return null
        val seed = Random(today.toEpochDay())
        return odds.sortedBy { (_, p) -> kotlin.math.abs(p - 0.67) + seed.nextDouble() * 0.05 }.take(3).map { it.first }
    }

    private val quickTitle = mapOf(
        "breakfast" to "Breakfast before 10 AM", "water" to "Hit your water", "protein" to "Hit protein",
        "meals3" to "Log 3 meals", "workout" to "Train", "calories" to "Stay in calories", "sets15" to "15 working sets",
    )
    private val stackTemplates = listOf(
        "Morning starter" to listOf("breakfast", "water", "meals3"),
        "Gym day chain" to listOf("workout", "protein", "water"),
        "Clean eating" to listOf("meals3", "protein", "calories"),
        "Volume builder" to listOf("workout", "sets15", "protein"),
    )
    /** Selectable stack steps. */
    val stackOptions: Map<String, String> get() = quickTitle

    /** The day's habit stack: yours, or a template rotated by date. Steps only count in order. */
    fun stackFor(date: LocalDate, f: DayFacts, t: DailyTargets, custom: List<String>?): HabitStack {
        val (title, ids) = custom?.filter { it in quickTitle }?.distinct()?.takeIf { it.size >= 2 }?.let { "Your stack" to it }
            ?: stackTemplates[date.toEpochDay().mod(stackTemplates.size)]
        var chain = true
        val steps = ids.map { id ->
            val ok = chain && questDone(id, f, t)
            if (!ok) chain = false
            Quest(id, quickTitle[id] ?: id, ok, 0)
        }
        return HabitStack(title, steps)
    }

    private val bosses = listOf("The Couch Golem", "Sugar Serpent", "Sir Skips-a-Lot", "The Snooze Dragon", "Lord Lethargy", "Midnight Muncher")

    /** Damage: workout 30, each PR 10, protein hit 8, water hit 5, calories hit 5, meals logged 3. */
    fun bossFor(weekStart: LocalDate, days: Map<LocalDate, DayFacts>, t: DailyTargets): WeeklyBoss {
        val name = bosses[(weekStart.toEpochDay() / 7).mod(bosses.size)]
        val hits = ArrayList<String>()
        var dmg = 0
        for (i in 0..6) {
            val f = days[weekStart.plusDays(i.toLong())] ?: continue
            val day = f.date.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
            var d = 0
            if (f.workouts > 0) d += 30
            d += f.prs * 10
            if (f.proteinHit(t)) d += 8
            if (f.waterHit(t)) d += 5
            if (f.kcalHit(t)) d += 5
            if (f.meals > 0) d += 3
            d += f.missions * 4
            if (d > 0) { dmg += d; hits += "$day −$d" }
        }
        return WeeklyBoss(name, 200, dmg, hits)
    }

    private fun allQuests(f: DayFacts?, t: DailyTargets, d: LocalDate) = f != null && questsFor(d, f, t).all { it.done }

    private data class ChallengeDef(val title: String, val goal: Int, val count: (List<DayFacts>, DailyTargets) -> Int)

    private val challenges = listOf(
        ChallengeDef("Train 3 times this week", 3) { d, _ -> d.count { it.workouts > 0 } },
        ChallengeDef("Hit protein on 5 days", 5) { d, t -> d.count { it.proteinHit(t) } },
        ChallengeDef("Log meals every day", 7) { d, _ -> d.count { it.meals > 0 } },
        ChallengeDef("Hit your water target on 5 days", 5) { d, t -> d.count { it.waterHit(t) } },
    )

    fun weekStart(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun challengeFor(weekStart: LocalDate, days: Map<LocalDate, DayFacts>, t: DailyTargets): WeeklyChallenge {
        val def = challenges[(weekStart.toEpochDay() / 7).mod(challenges.size)]
        val week = (0..6).mapNotNull { days[weekStart.plusDays(it.toLong())] }
        return WeeklyChallenge(def.title, def.count(week, t).coerceAtMost(def.goal), def.goal)
    }

    fun dayXp(f: DayFacts, t: DailyTargets): Int {
        var xp = minOf(f.meals, 4) * 5
        if (f.kcalHit(t)) xp += 25
        if (f.proteinHit(t)) xp += 25
        if (f.waterHit(t)) xp += 20
        if (f.workouts > 0) xp += 60 + minOf(40, f.sets * 2)
        xp += f.prs * 30
        val q = questsFor(f.date, f, t).count { it.done }
        xp += q * QUEST_XP + if (q == 3) 25 else 0
        if (f.fasted) xp += QUEST_XP
        xp += f.missions * RestMissions.XP
        if (stackFor(f.date, f, t, stack).done) xp += STACK_XP
        return xp
    }

    /** Custom stack (set by [compute]), read by [dayXp]. */
    @Volatile private var stack: List<String>? = null

    fun compute(rawDays: Map<LocalDate, DayFacts>, sets: List<LoggedSet>, records: List<PersonalRecord>, sessions: List<WorkoutSession>, t: DailyTargets, extras: GameExtras, today: LocalDate): GameState {
        picks = extras.questPicks
        stack = extras.habitStack
        // Rest-day missions join the day's facts (a ticked-only day still exists).
        val days = HashMap(rawDays).apply {
            extras.restMissions.forEach { (d, ids) ->
                val f = this[d] ?: DayFacts(d)
                this[d] = f.copy(missions = RestMissions.count(ids, f, t))
            }
        }
        val first = days.keys.minOrNull() ?: today
        // Streak walk with freeze tokens: one earned per 7 active days (max 2), spent to cover a missed day.
        // Without a token, a streak of 3+ can be repaired once a month: all 3 quests on one of the next 2 days.
        var streak = 0; var best = 0; var tokens = 0
        val frozen = HashSet<LocalDate>()
        val repaired = HashSet<LocalDate>()
        var lastRepair: LocalDate? = null
        var repair: StreakRepair? = null
        var d = first
        while (!d.isAfter(today)) {
            val f = days[d]
            if ((f != null && f.active(t)) || (d in extras.festivalDays && d != today)) {
                streak++; best = maxOf(best, streak)
                if (streak % 7 == 0) tokens = minOf(2, tokens + 1)
            } else if (d != today) {
                val canRepair = streak >= 3 && (lastRepair == null || java.time.temporal.ChronoUnit.DAYS.between(lastRepair, d) >= REPAIR_GAP_DAYS)
                val d1 = d.plusDays(1); val d2 = d.plusDays(2)
                when {
                    tokens > 0 && streak > 0 -> { tokens--; frozen += d }
                    canRepair && (allQuests(days[d1], t, d1) || (!d2.isAfter(today) && allQuests(days[d2], t, d2))) -> { repaired += d; lastRepair = d }
                    canRepair && !d2.isBefore(today) -> repair = StreakRepair(d, d2, streak) // still open: keep the streak for now
                    else -> streak = 0
                }
            }
            d = d.plusDays(1)
        }

        var xp = days.values.sumOf { dayXp(it, t) } + extras.bonusXp.values.sum()
        var wk = weekStart(first)
        while (!wk.isAfter(today)) {
            if (challengeFor(wk, days, t).done) xp += 100
            if (bossFor(wk, days, t).defeated) xp += BOSS_XP
            wk = wk.plusDays(7)
        }

        val offset = extras.prestigeOffsets.sum()
        val levelXp = (xp - offset).coerceAtLeast(0)
        var level = 1
        while (level < MAX_LEVEL && levelXp >= xpForLevel(level + 1)) level++
        val inLevel = levelXp - xpForLevel(level)

        val todayFacts = days[today] ?: DayFacts(today)
        val cards = cards(sets, records, sessions)
        return GameState(
            xp = xp, level = level, xpInLevel = inLevel, xpForNext = xpToNext(level),
            prestige = extras.prestigeOffsets.size,
            canPrestige = level >= MAX_LEVEL && extras.prestigeOffsets.size < MAX_PRESTIGE,
            streak = streak, bestStreak = best, freezeTokens = tokens, frozenDays = frozen,
            todayXp = dayXp(todayFacts, t) + (extras.bonusXp[today] ?: 0),
            quests = questsFor(today, todayFacts, t),
            challenge = challengeFor(weekStart(today), days, t),
            badges = badges(days, t, best, cards, level, records) +
                Badge("festival", "Festival feast", "Enjoy a planned festival day", extras.festivalDays.filter { !it.isAfter(today) }.minOrNull()),
            cards = cards,
            heat = days.mapValues { (_, f) -> heat(f, t) },
            days = days,
            risks = risks(days, t, today),
            fastQuest = if (todayFacts.fasting || todayFacts.fasted) Quest("fast", "Finish your fast", todayFacts.fasted) else null,
            stack = stackFor(today, todayFacts, t, extras.habitStack),
            boss = bossFor(weekStart(today), days, t),
            repair = repair,
            repairedDays = repaired,
        )
    }

    /** Workout, meal logging and water: today's predicted odds (needs ~3 weeks of history). */
    fun risks(days: Map<LocalDate, DayFacts>, t: DailyTargets, today: LocalDate): List<HabitRisk> {
        val start = days.keys.minOrNull() ?: return emptyList()
        val habits = listOf<Pair<String, (DayFacts) -> Boolean>>(
            "workout" to { f -> f.workouts > 0 },
            "meals" to { f -> f.meals >= 2 },
            "water" to { f -> f.waterHit(t) },
        )
        return habits.mapNotNull { (name, check) ->
            val done: (LocalDate) -> Boolean = { d -> days[d]?.let(check) == true }
            val p = HabitModel.probability(start, today, done) ?: return@mapNotNull null
            HabitRisk(name, p, HabitModel.weekdayRate(start, today, done), done(today))
        }
    }

    private fun heat(f: DayFacts, t: DailyTargets): Int {
        var s = 0
        if (f.meals > 0) s++
        if (f.workouts > 0) s++
        if (f.waterHit(t)) s++
        if (questsFor(f.date, f, t).all { it.done }) s++
        return s
    }

    fun cards(sets: List<LoggedSet>, records: List<PersonalRecord>, sessions: List<WorkoutSession>): List<ExerciseCard> {
        val finished = sessions.filter { it.endedAtMs != null }.map { it.id }.toSet()
        val done = sets.filter { it.completed && !it.isWarmup && it.sessionId in finished }
        val prsBy = records.groupBy { it.exerciseId }
        return done.groupBy { it.exerciseId }.map { (id, list) ->
            val sessionsN = list.map { it.sessionId }.distinct().size
            val prs = prsBy[id]?.size ?: 0
            val score = sessionsN + 2 * prs
            val tier = CardTier.entries.last { score >= it.min }
            val next = CardTier.entries.getOrNull(tier.ordinal + 1)
            ExerciseCard(
                exerciseId = id, name = list.first().exerciseName, sessions = sessionsN,
                volumeKg = list.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) }, prs = prs,
                bestKg = list.mapNotNull { it.weightKg }.maxOrNull(), tier = tier, toNext = next?.let { it.min - score },
            )
        }.sortedWith(compareByDescending<ExerciseCard> { it.tier.ordinal }.thenByDescending { it.score })
    }

    private fun badges(days: Map<LocalDate, DayFacts>, t: DailyTargets, bestStreak: Int, cards: List<ExerciseCard>, level: Int, records: List<PersonalRecord>): List<Badge> {
        val sorted = days.values.sortedBy { it.date }
        fun firstWhere(p: (DayFacts) -> Boolean) = sorted.firstOrNull(p)?.date
        /** Date the running count of [p] days first reached [n]. */
        fun nth(n: Int, p: (DayFacts) -> Boolean): LocalDate? { var c = 0; for (f in sorted) { if (p(f)) c += if (n > 0) 1 else 0; if (c >= n) return f.date }; return null }
        fun runOf(n: Int, p: (DayFacts) -> Boolean): LocalDate? {
            var run = 0; var prev: LocalDate? = null
            for (f in sorted) {
                run = if (p(f) && (prev == null || f.date == prev.plusDays(1))) run + 1 else if (p(f)) 1 else 0
                prev = f.date
                if (run >= n) return f.date
            }
            return null
        }
        var cumVol = 0.0
        val volDates = HashMap<Int, LocalDate>()
        for (f in sorted) { cumVol += f.volumeKg; listOf(1_000, 10_000, 100_000).forEach { th -> if (cumVol >= th && th !in volDates) volDates[th] = f.date } }
        val heavyLift = records.filter { (it.weightKg ?: 0.0) >= 100.0 }.minByOrNull { it.id }
        val heavyDate = heavyLift?.let { r -> sorted.firstOrNull { it.prs > 0 } }?.date
        val streakDate = { n: Int -> if (bestStreak >= n) runOf(n) { it.active(t) } ?: sorted.lastOrNull()?.date else null }
        val today = LocalDate.now()
        return listOf(
            Badge("first_meal", "First bite", "Log your first meal", firstWhere { it.meals > 0 }),
            Badge("first_workout", "Day one", "Finish your first workout", firstWhere { it.workouts > 0 }),
            Badge("streak7", "One week strong", "7-day streak", streakDate(7)),
            Badge("streak30", "Habit formed", "30-day streak", streakDate(30)),
            Badge("streak100", "Unbreakable", "100-day streak", streakDate(100)),
            Badge("workouts10", "Regular", "10 workouts", nth(10) { it.workouts > 0 }),
            Badge("workouts50", "Gym rat", "50 workouts", nth(50) { it.workouts > 0 }),
            Badge("workouts100", "Centurion", "100 workouts", nth(100) { it.workouts > 0 }),
            Badge("vol1k", "First tonne", "Lift 1,000 kg in total", volDates[1_000]),
            Badge("vol10k", "Ten tonnes", "Lift 10,000 kg in total", volDates[10_000]),
            Badge("vol100k", "Heavy hauler", "Lift 100,000 kg in total", volDates[100_000]),
            Badge("first_pr", "Personal best", "Set your first PR", firstWhere { it.prs > 0 }),
            Badge("lift100", "Triple digits", "Lift 100 kg in one set", if (heavyLift != null) heavyDate ?: today else null),
            Badge("protein7", "Protein pro", "Hit protein 7 days in a row", runOf(7) { it.proteinHit(t) }),
            Badge("water7", "Hydrated", "Hit water 7 days in a row", runOf(7) { it.waterHit(t) }),
            Badge("early", "Early bird", "Start a workout before 7 AM", firstWhere { (it.earliestWorkoutHour ?: 24) < 7 }),
            Badge("quests30", "Quest master", "Finish 30 daily quests", run { var c = 0; sorted.firstOrNull { f -> c += questsFor(f.date, f, t).count { it.done }; c >= 30 }?.date }),
            Badge("gold_card", "Golden lift", "Get a Gold exercise card", if (cards.any { it.tier >= CardTier.GOLD }) today else null),
            Badge("level10", "Level 10", "Reach level 10", if (level >= 10) today else null),
            Badge("level25", "Level 25", "Reach level 25", if (level >= 25) today else null),
        )
    }
}
