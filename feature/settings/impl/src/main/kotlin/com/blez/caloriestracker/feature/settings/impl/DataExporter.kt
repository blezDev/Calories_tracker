package com.blez.caloriestracker.feature.settings.impl

import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.blez.caloriestracker.core.domain.repository.MealRepository
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WaterRepository
import com.blez.caloriestracker.core.domain.repository.WeightRepository
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import com.blez.caloriestracker.core.domain.usecase.ObserveDailyTargets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import kotlin.math.roundToInt

/** CSV (meals, workouts, weight, water) in one zip, and a one-page PDF summary to share with a trainer. */
class DataExporter @Inject constructor(
    private val meals: MealRepository,
    private val workouts: WorkoutRepository,
    private val weight: WeightRepository,
    private val water: WaterRepository,
    private val users: UserRepository,
    private val targets: ObserveDailyTargets,
) {
    private val zone = ZoneId.systemDefault()
    private val ts = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    private fun csv(v: Any?): String {
        val s = v?.toString() ?: ""
        return if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }
    private fun row(vararg v: Any?) = v.joinToString(",") { csv(it) } + "\n"
    private fun n1(d: Double) = String.format(Locale.ENGLISH, "%.1f", d)
    private fun time(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).format(ts)

    /** Returns the number of rows written. */
    suspend fun exportCsv(out: OutputStream): Int = withContext(Dispatchers.IO) {
        var rows = 0
        val today = LocalDate.now()
        val from = LocalDate.of(2020, 1, 1)
        ZipOutputStream(out).use { zip ->
            fun file(name: String, body: String) { zip.putNextEntry(ZipEntry(name)); zip.write(body.toByteArray()); zip.closeEntry() }

            val m = StringBuilder(row("date", "meal", "food", "portions", "kcal", "protein_g", "carbs_g", "fat_g", "logged_at"))
            meals.dayLogs(from, today.plusDays(1)).first().map { it.date }.sorted().forEach { d ->
                meals.entriesFor(d).first().sortedBy { it.loggedAtEpochMs }.forEach { e ->
                    m.append(row(e.date, e.mealType.label, e.foodName, n1(e.portions), e.kcal.roundToInt(), n1(e.proteinG), n1(e.carbsG), n1(e.fatG), time(e.loggedAtEpochMs)))
                    rows++
                }
            }
            file("meals.csv", m.toString())

            val sessions = workouts.history.first().filter { it.endedAtMs != null }.associateBy { it.id }
            val w = StringBuilder(row("date", "workout", "exercise", "set", "weight_kg", "reps", "seconds", "rpe", "warmup"))
            workouts.completedSetsBetween(0, Long.MAX_VALUE).first()
                .filter { it.sessionId in sessions }
                .sortedWith(compareBy({ sessions[it.sessionId]!!.startedAtMs }, { it.exerciseOrder }, { it.setIndex }))
                .forEach { s ->
                    val ses = sessions.getValue(s.sessionId)
                    w.append(row(time(ses.startedAtMs), ses.name, s.exerciseName, s.setIndex + 1, s.weightKg?.let(::n1), s.reps, s.durationSec, s.rpe, s.isWarmup))
                    rows++
                }
            file("workouts.csv", w.toString())

            val wt = StringBuilder(row("date", "weight_kg"))
            weight.weighIns.first().sortedBy { it.date }.forEach { wt.append(row(it.date, n1(it.weightKg))); rows++ }
            file("weight.csv", wt.toString())

            val wa = StringBuilder(row("date", "water_ml"))
            water.dayTotals(from, today.plusDays(1)).first().toSortedMap().forEach { (d, ml) -> wa.append(row(d, ml)); rows++ }
            file("water.csv", wa.toString())
        }
        rows
    }

    /** A one-page A4 summary of the last [days] days. */
    suspend fun exportPdf(out: OutputStream, days: Int = 30) = withContext(Dispatchers.IO) {
        val today = LocalDate.now()
        val from = today.minusDays(days - 1L)
        val logs = meals.dayLogs(from, today.plusDays(1)).first().filter { !it.date.isBefore(from) && !it.date.isAfter(today) }
        val t = targets().first()
        val fromMs = from.atStartOfDay(zone).toInstant().toEpochMilli()
        val sessions = workouts.history.first().filter { it.endedAtMs != null && it.startedAtMs >= fromMs }
        val sets = workouts.completedSetsBetween(fromMs, Long.MAX_VALUE).first().filter { !it.isWarmup && sessions.any { s -> s.id == it.sessionId } }
        val weighIns = weight.weighIns.first().filter { !it.date.isBefore(from) }.sortedBy { it.date }
        val waterDays = water.dayTotals(from, today.plusDays(1)).first()
        val profile = users.profile.first()

        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val c = page.canvas
        val title = Paint().apply { textSize = 20f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true }
        val head = Paint().apply { textSize = 13f; typeface = Typeface.DEFAULT_BOLD; isAntiAlias = true; color = 0xFF3D5A00.toInt() }
        val body = Paint().apply { textSize = 11f; isAntiAlias = true }
        val muted = Paint().apply { textSize = 9f; isAntiAlias = true; color = 0xFF666666.toInt() }
        var y = 56f
        fun line(text: String, p: Paint = body, gap: Float = 16f) { c.drawText(text, 48f, y, p); y += gap }
        val df = DateTimeFormatter.ofPattern("d MMM yyyy")

        line("Gym Buddy summary", title, 24f)
        line("${from.format(df)} – ${today.format(df)}" + (profile?.name?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""), muted, 26f)

        line("Nutrition", head, 18f)
        val logged = logs.filter { it.meals > 0 }
        if (logged.isEmpty()) line("No meals logged.") else {
            val avgK = logged.map { it.kcal }.average().roundToInt()
            val avgP = logged.map { it.proteinG }.average().roundToInt()
            line("Days logged: ${logged.size} of $days")
            line("Average: $avgK kcal (target ${t.kcal}) · $avgP g protein (target ${t.proteinG} g)")
            line("Days within calories: ${logged.count { it.kcal in t.kcal * 0.85..t.kcal * 1.05 }} · protein hit: ${logged.count { it.proteinG >= t.proteinG * 0.9 }}")
        }
        y += 8f

        line("Training", head, 18f)
        if (sessions.isEmpty()) line("No workouts logged.") else {
            val vol = sets.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) }
            val mins = sessions.sumOf { ((it.endedAtMs!! - it.startedAtMs) / 60_000).toInt() }
            line("Workouts: ${sessions.size} · ${sets.size} working sets · ${(vol / 1000).let { n1(it) }} t volume · $mins min")
            val top = sets.groupBy { it.exerciseName }.mapValues { (_, l) -> l.mapNotNull { it.weightKg }.maxOrNull() }.filterValues { it != null }
                .entries.sortedByDescending { it.value }.take(8)
            if (top.isNotEmpty()) {
                line("Heaviest sets:", body, 15f)
                top.forEach { (name, kg) -> line("   $name: ${n1(kg!!)} kg", body, 14f) }
            }
        }
        y += 8f

        line("Body weight", head, 18f)
        if (weighIns.isEmpty()) line("No weigh-ins.") else {
            val first = weighIns.first(); val last = weighIns.last()
            val change = last.weightKg - first.weightKg
            line("${n1(first.weightKg)} kg → ${n1(last.weightKg)} kg (${if (change >= 0) "+" else ""}${n1(change)} kg) over ${weighIns.size} weigh-ins")
            // Small trend line.
            if (weighIns.size >= 2) {
                val left = 48f; val w = 300f; val h = 60f; val top = y
                val minW = weighIns.minOf { it.weightKg }; val maxW = weighIns.maxOf { it.weightKg }
                val span = (maxW - minW).coerceAtLeast(0.5)
                val total = (days - 1).coerceAtLeast(1).toFloat()
                val stroke = Paint().apply { strokeWidth = 2f; color = 0xFF6A9A00.toInt(); isAntiAlias = true }
                weighIns.zipWithNext().forEach { (a, b) ->
                    fun px(d: LocalDate) = left + w * (java.time.temporal.ChronoUnit.DAYS.between(from, d) / total)
                    fun py(v: Double) = top + h - (h * ((v - minW) / span)).toFloat()
                    c.drawLine(px(a.date), py(a.weightKg), px(b.date), py(b.weightKg), stroke)
                }
                y += h + 14f
            }
        }
        y += 8f

        line("Water", head, 18f)
        val wd = waterDays.filterKeys { !it.isBefore(from) }.values
        if (wd.isEmpty()) line("No water logged.") else line("Average ${n1(wd.average() / 1000)} L on ${wd.size} days (target ${n1(t.waterMl / 1000.0)} L)")

        c.drawText("Made with Gym Buddy on ${today.format(df)}. Calories are estimates.", 48f, 810f, muted)
        doc.finishPage(page)
        doc.writeTo(out)
        doc.close()
    }
}
