package com.blez.caloriestracker.feature.progress.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.domain.repository.WorkoutRepository
import com.blez.caloriestracker.core.domain.usecase.BuildMonthlyRecap
import com.blez.caloriestracker.core.domain.usecase.MonthlyRecap
import com.blez.caloriestracker.core.model.PersonalRecord
import com.blez.caloriestracker.core.ui.Confetti
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.ShareCardDialog
import com.blez.caloriestracker.feature.progress.api.MonthlyRecapRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JTextStyle
import java.util.Locale
import javax.inject.Inject

private fun monthName(m: YearMonth) = m.month.getDisplayName(JTextStyle.FULL, Locale.ENGLISH) + " " + m.year
private fun kgText(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else "%.1f".format(Locale.ENGLISH, v)
private fun plural(n: Int, one: String, many: String = one + "s") = "$n " + if (n == 1) one else many
private fun volumeText(kg: Double) = if (kg >= 1000) "%.1f t".format(Locale.ENGLISH, kg / 1000) else "${kg.toInt()} kg"

internal fun prValue(r: PersonalRecord): String = when (r.type) {
    com.blez.caloriestracker.core.model.PrType.WEIGHT -> "${kgText(r.weightKg ?: r.value)} kg" + (r.reps?.let { " × $it" } ?: "")
    com.blez.caloriestracker.core.model.PrType.E1RM -> "${kgText(r.value)} kg est. 1RM"
    com.blez.caloriestracker.core.model.PrType.REPS_AT_WEIGHT -> "${r.reps ?: r.value.toInt()} reps at ${kgText(r.weightKg ?: 0.0)} kg"
    com.blez.caloriestracker.core.model.PrType.VOLUME -> "${r.value.toInt()} kg in one set"
}

// ---------- Monthly recap ----------

@HiltViewModel
internal class MonthlyRecapViewModel @Inject constructor(
    private val build: BuildMonthlyRecap,
    saved: SavedStateHandle,
) : ViewModel() {
    private val start: YearMonth = saved.toRoute<MonthlyRecapRoute>().month.let { runCatching { YearMonth.parse(it) }.getOrNull() } ?: build.defaultMonth()
    val month = MutableStateFlow(start)
    val recap = MutableStateFlow<MonthlyRecap?>(null)
    val months = MutableStateFlow(listOf(start))

    init {
        viewModelScope.launch { months.value = build.months() }
        load(start)
    }

    fun load(m: YearMonth) = viewModelScope.launch {
        month.value = m
        recap.value = null
        recap.value = build(m)
    }

    fun step(back: Boolean) {
        val all = months.value
        val i = all.indexOf(month.value)
        val next = if (back) all.getOrNull(i + 1) else all.getOrNull(i - 1)
        next?.let { load(it) }
    }
}

@Composable
internal fun MonthlyRecapScreen(vm: MonthlyRecapViewModel, onBack: () -> Unit) {
    val r by vm.recap.collectAsStateWithLifecycle()
    val month by vm.month.collectAsStateWithLifecycle()
    val months by vm.months.collectAsStateWithLifecycle()
    var sharing by remember { mutableStateOf(false) }
    val pages = 5
    val pager = rememberPagerState { pages }
    val scope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(pages) { i -> Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(if (i <= pager.currentPage) Gb.spec.accent else Gb.spec.surfaceHigh)) }
        }
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RoundIcon(GbIcons.Close, "Close", onBack)
            val i = months.indexOf(month)
            Text("‹", style = Gb.type.title, color = if (i < months.lastIndex) Gb.spec.text else Gb.spec.surfaceHigh,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = i < months.lastIndex) { vm.step(back = true); scope.launch { pager.scrollToPage(0) } }
                    .padding(horizontal = 10.dp, vertical = 4.dp).semantics { contentDescription = "Previous month" })
            Text(monthName(month), style = Gb.type.bodyStrong, color = Gb.spec.text, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Text("›", style = Gb.type.title, color = if (i > 0) Gb.spec.text else Gb.spec.surfaceHigh,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = i > 0) { vm.step(back = false); scope.launch { pager.scrollToPage(0) } }
                    .padding(horizontal = 10.dp, vertical = 4.dp).semantics { contentDescription = "Next month" })
            RoundIcon(GbIcons.Share, "Share") { sharing = true }
        }
        val rep = r
        if (rep == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Adding up your month…", color = Gb.spec.textMuted) }
            return@Column
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
            Column(
                Modifier.fillMaxSize().padding(24.dp)
                    .clickable(interactionSource = null, indication = null) { scope.launch { pager.animateScrollToPage((page + 1).coerceAtMost(pages - 1)) } },
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                when (page) {
                    0 -> CoverPage(rep)
                    1 -> RecapTrainingPage(rep)
                    2 -> RecapPrPage(rep)
                    3 -> RecapFoodPage(rep)
                    else -> RecapEndPage(rep)
                }
            }
        }
    }
    // A celebratory burst when a month with activity opens.
    val shown = r
    if (shown != null && !shown.empty) Confetti(key = shown.month, pieces = 60)
    }
    val rr = r
    if (sharing && rr != null) {
        ShareCardDialog("Share ${monthName(rr.month)}", onDismiss = { sharing = false }, hasBody = rr.weightChangeKg != null) { opts -> RecapShare(rr, opts.showBody) }
    }
}

@Composable
private fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Gb.spec.surface).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Gb.spec.text, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun Huge(text: String, color: Color = Gb.spec.text, size: Int = 56) =
    Text(text, style = TextStyle(fontFamily = Gb.spec.displayFont, fontSize = size.sp, lineHeight = (size + 4).sp), color = color)

@Composable
private fun Stat(value: String, label: String, color: Color = Gb.spec.text) {
    Column {
        Huge(value, color, 40)
        Text(label, style = Gb.type.body, color = Gb.spec.textMuted)
    }
}

@Composable
private fun ColumnScope.CoverPage(r: MonthlyRecap) {
    Text("YOUR ${r.month.month.getDisplayName(JTextStyle.FULL, Locale.ENGLISH).uppercase()}", style = Gb.type.overline, color = Gb.spec.accent)
    Huge(r.headline, size = 40)
    Stat("${r.activeDays}", (if (r.activeDays == 1) "active day" else "active days") + " out of ${r.daysCounted}", Gb.spec.accent)
    Stat("${r.bestStreak}", "day best streak this month", Gb.spec.warning)
    Stat("+${r.xp}", "XP earned")
    Text("Tap to continue", style = Gb.type.label, color = Gb.spec.textMuted)
}

@Composable
private fun ColumnScope.RecapTrainingPage(r: MonthlyRecap) {
    Text("TRAINING", style = Gb.type.overline, color = Gb.spec.accent)
    if (r.workouts == 0) { Huge("No workouts logged.", size = 36); Text("One session next month starts the chain.", style = Gb.type.body, color = Gb.spec.textMuted); return }
    Stat("${r.workouts}", (if (r.workouts == 1) "workout" else "workouts") + " · ${r.minutes} min", Gb.spec.accent)
    Stat("${r.sets}", if (r.sets == 1) "working set" else "working sets")
    Stat(volumeText(r.volumeKg), "lifted in total")
    r.favouriteLift?.let { Text("Most-trained lift: $it", style = Gb.type.bodyStrong, color = Gb.spec.text) }
}

@Composable
private fun ColumnScope.RecapPrPage(r: MonthlyRecap) {
    Text("PERSONAL RECORDS", style = Gb.type.overline, color = Gb.spec.accent)
    if (r.prs.isEmpty()) { Huge("No PRs this time.", size = 36); Text("Your next one is waiting on the bar.", style = Gb.type.body, color = Gb.spec.textMuted); return }
    Huge("${r.prs.size}", Gb.spec.accent)
    r.prs.take(5).forEach { p ->
        Column {
            Text(p.exerciseName, style = Gb.type.bodyStrong, color = Gb.spec.text)
            Text(prValue(p), style = Gb.type.body, color = Gb.spec.textMuted)
        }
    }
    if (r.prs.size > 5) Text("+ ${r.prs.size - 5} more on your PR wall", style = Gb.type.label, color = Gb.spec.textMuted)
}

@Composable
private fun ColumnScope.RecapFoodPage(r: MonthlyRecap) {
    Text("FOOD & WATER", style = Gb.type.overline, color = Gb.spec.accent)
    if (r.mealsLogged == 0) { Huge("No meals logged.", size = 36); return }
    Stat("${r.mealsLogged}", if (r.mealsLogged == 1) "meal logged" else "meals logged", Gb.spec.accent)
    r.avgProteinG?.let { Stat("$it g", "average protein · target hit on ${plural(r.proteinDays, "day")}") }
    r.avgKcal?.let { Text("Average $it kcal a day", style = Gb.type.bodyStrong, color = Gb.spec.text) }
    r.topFood?.let { Text("Your go-to: $it", style = Gb.type.bodyStrong, color = Gb.spec.text) }
    Text("Water target hit on ${plural(r.waterDays, "day")}", style = Gb.type.body, color = Gb.spec.water)
}

@Composable
private fun ColumnScope.RecapEndPage(r: MonthlyRecap) {
    Text("THAT'S A WRAP", style = Gb.type.overline, color = Gb.spec.accent)
    Huge(if (r.empty) "Fresh start next month." else "See you next month.", size = 40)
    r.weightChangeKg?.let { Text("Weight %+.1f kg over the month".format(Locale.ENGLISH, it), style = Gb.type.body, color = Gb.spec.textMuted) }
    Text("Share it with the share button above. Body weight is only shown if you turn it on.", style = Gb.type.label, color = Gb.spec.textMuted)
}

@Composable
private fun RecapShare(r: MonthlyRecap, showBody: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("MY ${r.month.month.getDisplayName(JTextStyle.FULL, Locale.ENGLISH).uppercase()}", style = Gb.type.overline, color = Gb.spec.accent)
        Text("${r.activeDays}", style = TextStyle(fontFamily = Gb.spec.displayFont, fontSize = 72.sp), color = Gb.spec.accent)
        Text(if (r.activeDays == 1) "active day" else "active days", style = Gb.type.body, color = Gb.spec.textMuted)
        Text("${plural(r.workouts, "workout")} · ${volumeText(r.volumeKg)} · ${plural(r.prs.size, "PR")}", style = Gb.type.bodyStrong, color = Gb.spec.text, textAlign = TextAlign.Center)
        Text("${r.bestStreak}-day best streak · +${r.xp} XP", style = Gb.type.body, color = Gb.spec.textMuted)
        if (showBody) r.weightChangeKg?.let { Text("Weight %+.1f kg".format(Locale.ENGLISH, it), style = Gb.type.body, color = Gb.spec.textMuted) }
    }
}

// ---------- PR wall ----------

@Composable
private fun PrTabs(byLift: Boolean, onChange: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        com.blez.caloriestracker.core.ui.ChoiceChip("Timeline", !byLift, { onChange(false) })
        com.blez.caloriestracker.core.ui.ChoiceChip("Best per lift", byLift, { onChange(true) })
    }
}

@HiltViewModel
internal class PrWallViewModel @Inject constructor(workouts: WorkoutRepository) : ViewModel() {
    /** Newest first. */
    val records: StateFlow<List<PersonalRecord>?> = workouts.records.map { l -> l.sortedByDescending { it.achievedAtMs } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
internal fun PrWallScreen(vm: PrWallViewModel, onBack: () -> Unit) {
    val list by vm.records.collectAsStateWithLifecycle()
    var replay by remember { mutableStateOf<PersonalRecord?>(null) }
    var byLift by remember { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()
    val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM")
    Box(Modifier.fillMaxSize().background(Gb.spec.background)) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RoundIcon(GbIcons.Back, "Back", onBack)
                    Text("PR wall", style = Gb.type.headline, color = Gb.spec.text, modifier = Modifier.weight(1f).padding(start = 12.dp))
                    list?.let { Text("${it.size}", style = Gb.type.title, color = Gb.spec.accent) }
                }
            }
            val l = list
            when {
                l == null -> item { Text("Loading…", color = Gb.spec.textMuted) }
                l.isEmpty() -> item {
                    GbCard {
                        Text("No records yet", style = Gb.type.title, color = Gb.spec.text)
                        Text("Finish a workout with a weight or rep best and it lands here, with the date.", style = Gb.type.body, color = Gb.spec.textMuted)
                    }
                }
                byLift -> {
                    item { PrTabs(byLift) { byLift = it } }
                    // Best weight and est. 1RM per lift.
                    l.filter { it.type == com.blez.caloriestracker.core.model.PrType.WEIGHT || it.type == com.blez.caloriestracker.core.model.PrType.E1RM }
                        .groupBy { it.exerciseName }.toSortedMap().forEach { (name, recs) ->
                            item(key = "b-$name") {
                                GbCard {
                                    Text(name, style = Gb.type.bodyStrong, color = Gb.spec.text)
                                    listOfNotNull(
                                        recs.filter { it.type == com.blez.caloriestracker.core.model.PrType.WEIGHT }.maxByOrNull { it.value },
                                        recs.filter { it.type == com.blez.caloriestracker.core.model.PrType.E1RM }.maxByOrNull { it.value },
                                    ).forEach { r ->
                                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { replay = r }.padding(vertical = 2.dp)) {
                                            Text(r.type.label, style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.weight(1f))
                                            Text(prValue(r), style = Gb.type.bodyStrong, color = Gb.spec.accent)
                                        }
                                    }
                                }
                            }
                        }
                }
                else -> {
                    item { PrTabs(byLift) { byLift = it } }
                    item { Text("Tap a record to relive it.", style = Gb.type.label, color = Gb.spec.textMuted) }
                    l.groupBy { YearMonth.from(Instant.ofEpochMilli(it.achievedAtMs).atZone(zone)) }.forEach { (m, recs) ->
                        item(key = "m-$m") { Overline(monthName(m) + " · ${recs.size}", color = Gb.spec.textMuted) }
                        items(recs, key = { it.id }) { r ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Gb.spec.surface)
                                    .clickable(role = Role.Button) { replay = r }.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // Timeline dot.
                                Box(Modifier.size(12.dp).clip(CircleShape).background(Gb.spec.accent))
                                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                    Text(r.exerciseName, style = Gb.type.bodyStrong, color = Gb.spec.text)
                                    Text("${r.type.label}: ${prValue(r)}", style = Gb.type.label, color = Gb.spec.accent)
                                }
                                Text(Instant.ofEpochMilli(r.achievedAtMs).atZone(zone).toLocalDate().format(dayFmt), style = Gb.type.label, color = Gb.spec.textMuted)
                            }
                        }
                    }
                }
            }
        }
        replay?.let { r ->
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)).clickable(interactionSource = null, indication = null) { replay = null },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(32.dp)) {
                    Text("NEW PR", style = TextStyle(fontFamily = Gb.spec.displayFont, fontSize = 48.sp), color = Gb.spec.accent)
                    Text(r.exerciseName, style = Gb.type.title, color = Color.White, textAlign = TextAlign.Center)
                    Text(prValue(r), style = Gb.type.bodyStrong, color = Color.White)
                    Text(Instant.ofEpochMilli(r.achievedAtMs).atZone(zone).toLocalDate().format(DateTimeFormatter.ofPattern("d MMMM yyyy")), style = Gb.type.label, color = Color.White.copy(alpha = 0.7f))
                    Box(Modifier.width(1.dp).height(24.dp))
                    Text("Tap to close", style = Gb.type.label, color = Color.White.copy(alpha = 0.6f))
                }
                Confetti(key = r.id)
            }
        }
    }
}
