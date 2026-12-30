package com.blez.caloriestracker.feature.progress.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.domain.calc.WeeklyReport
import com.blez.caloriestracker.core.ui.ProgressBar
import com.blez.caloriestracker.core.ui.ShareCardDialog
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private val rangeFmt = DateTimeFormatter.ofPattern("d MMM")

@Composable
internal fun gradeColor(g: String) = when (g) {
    "A" -> Gb.spec.accent
    "B" -> Color(0xFF4DD9AC)
    "C" -> Color(0xFFFFC94D)
    "D" -> Gb.spec.warning
    else -> Gb.spec.danger
}

@Composable
internal fun ReportScreen(vm: WeeklyReportViewModel, onBack: () -> Unit, onWeek: (LocalDate) -> Unit) {
    val r by vm.report.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    var sharing by remember { mutableStateOf(false) }
    val pages = 4
    val pager = rememberPagerState { pages }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding().navigationBarsPadding()) {
        // Story progress segments.
        Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(pages) { i ->
                Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(if (i <= pager.currentPage) Gb.spec.accent else Gb.spec.surfaceHigh))
            }
        }
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Gb.spec.surface).clickable(role = Role.Button, onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(GbIcons.Close, "Close", tint = Gb.spec.text, modifier = Modifier.size(22.dp))
            }
            Text(
                "Week of ${vm.weekStart.format(rangeFmt)} – ${vm.weekStart.plusDays(6).format(rangeFmt)}",
                style = Gb.type.bodyStrong, color = Gb.spec.text, modifier = Modifier.weight(1f).padding(start = 12.dp),
            )
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Gb.spec.surface).clickable(role = Role.Button) { sharing = true }, contentAlignment = Alignment.Center) {
                Icon(GbIcons.Share, "Share", tint = Gb.spec.text, modifier = Modifier.size(22.dp))
            }
        }
        val rep = r
        if (rep == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Building your report…", color = Gb.spec.textMuted) }
            return@Column
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
            Column(
                Modifier.fillMaxSize().padding(24.dp)
                    // Tap the right side to advance, like a story.
                    .clickable(interactionSource = null, indication = null) { scope.launch { pager.animateScrollToPage((page + 1).coerceAtMost(pages - 1)) } },
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                when (page) {
                    0 -> GradePage(rep)
                    1 -> TrainingPage(rep)
                    2 -> FoodPage(rep)
                    else -> TipsPage(rep, history.filter { it != vm.weekStart }, onWeek)
                }
            }
        }
    }
    val rr = r
    if (sharing && rr != null) {
        ShareCardDialog("Share report card", onDismiss = { sharing = false }, hasBody = rr.weightChangeKg != null, onShared = vm::shared) { opts ->
            ReportShare(rr, opts.showBody)
        }
    }
}

@Composable
private fun Big(text: String, color: Color = Gb.spec.text) =
    Text(text, style = TextStyle(fontFamily = Gb.spec.displayFont, fontSize = 44.sp, lineHeight = 48.sp), color = color)

@Composable
private fun StatLine(label: String, value: String, fraction: Float? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Text(label, style = Gb.type.body, color = Gb.spec.textMuted, modifier = Modifier.weight(1f))
            Text(value, style = Gb.type.bodyStrong, color = Gb.spec.text)
        }
        if (fraction != null) ProgressBar(fraction, Gb.spec.accent)
    }
}

@Composable
private fun ColumnScope.GradePage(r: WeeklyReport) {
    Text("YOUR GRADE", style = Gb.type.overline, color = Gb.spec.accent)
    Box(Modifier.size(160.dp).clip(CircleShape).background(gradeColor(r.grade).copy(alpha = 0.18f)).align(Alignment.CenterHorizontally), contentAlignment = Alignment.Center) {
        Text(r.grade, style = TextStyle(fontFamily = Gb.spec.displayFont, fontSize = 96.sp), color = gradeColor(r.grade))
    }
    Text("Consistency score ${r.score}/100", style = Gb.type.title, color = Gb.spec.text, modifier = Modifier.align(Alignment.CenterHorizontally))
    StatLine("Days logged", "${r.daysLogged}/7", r.daysLogged / 7f)
    StatLine("Workouts", "${r.workouts}/${r.plannedWorkouts}", (r.workouts / r.plannedWorkouts.toFloat()).coerceAtMost(1f))
    StatLine("Calories on target", "${r.kcalHitDays}/7", r.kcalHitDays / 7f)
    StatLine("Protein hit", "${r.proteinHitDays}/7", r.proteinHitDays / 7f)
    StatLine("Water hit", "${r.waterHitDays}/7", r.waterHitDays / 7f)
}

@Composable
private fun ColumnScope.TrainingPage(r: WeeklyReport) {
    Text("TRAINING", style = Gb.type.overline, color = Gb.spec.accent)
    Big("${"%,.0f".format(r.volumeKg)} kg")
    Text(
        r.volumeChangePct?.let { if (it >= 0) "+$it% volume vs last week" else "$it% volume vs last week" } ?: "Total volume lifted",
        style = Gb.type.title, color = if ((r.volumeChangePct ?: 0) >= 0) Gb.spec.accent else Gb.spec.warning,
    )
    StatLine("Workouts", "${r.workouts}")
    StatLine("PRs set", "${r.prs}")
    StatLine("Streak", "${r.streak} days")
    r.bestDay?.let { StatLine("Best day", it.format(DateTimeFormatter.ofPattern("EEEE"))) }
}

@Composable
private fun ColumnScope.FoodPage(r: WeeklyReport) {
    Text("FOOD", style = Gb.type.overline, color = Gb.spec.accent)
    Big("${r.proteinAvg} g")
    Text("average protein on logged days", style = Gb.type.title, color = Gb.spec.text)
    r.weightChangeKg?.let { w ->
        StatLine("Weight trend", (if (w > 0) "+" else if (w < 0) "−" else "") + "%.1f kg".format(abs(w)))
    }
    if (r.topFoods.isNotEmpty()) {
        Text("Most eaten", style = Gb.type.bodyStrong, color = Gb.spec.text)
        r.topFoods.forEach { (n, c) -> StatLine(n, "$c×") }
    }
}

@Composable
private fun ColumnScope.TipsPage(r: WeeklyReport, history: List<LocalDate>, onWeek: (LocalDate) -> Unit) {
    Text("BUDDY'S TIPS FOR NEXT WEEK", style = Gb.type.overline, color = Gb.spec.accent)
    r.tips.forEachIndexed { i, t ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("${i + 1}", style = Gb.type.title, color = Gb.spec.accent)
            Text(t, style = Gb.type.body, color = Gb.spec.text)
        }
    }
    if (history.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Text("Past reports", style = Gb.type.bodyStrong, color = Gb.spec.text)
        history.take(6).forEach { w ->
            Text(
                "Week of ${w.format(rangeFmt)}  ›", style = Gb.type.body, color = Gb.spec.accent,
                modifier = Modifier.clickable { onWeek(w) }.padding(vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun ReportShare(r: WeeklyReport, showBody: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("WEEKLY REPORT", style = Gb.type.overline, color = Gb.spec.accent)
        Text("${r.weekStart.format(rangeFmt)} – ${r.weekEnd.format(rangeFmt)}", style = Gb.type.label, color = Gb.spec.textMuted)
        Text(r.grade, style = TextStyle(fontFamily = Gb.spec.displayFont, fontSize = 80.sp), color = gradeColor(r.grade))
        Text("${r.workouts} workouts · ${"%,.0f".format(r.volumeKg)} kg · ${r.prs} PRs", style = Gb.type.bodyStrong, color = Gb.spec.text)
        Text("${r.daysLogged}/7 days logged · ${r.streak}-day streak", style = Gb.type.body, color = Gb.spec.textMuted)
        if (showBody) r.weightChangeKg?.let { Text("Weight %+.1f kg".format(it), style = Gb.type.body, color = Gb.spec.textMuted) }
    }
}
