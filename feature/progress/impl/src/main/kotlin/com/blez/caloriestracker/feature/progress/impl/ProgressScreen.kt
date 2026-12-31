package com.blez.caloriestracker.feature.progress.impl

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.domain.calc.Badge
import com.blez.caloriestracker.core.domain.calc.CardTier
import com.blez.caloriestracker.core.domain.calc.DayFacts
import com.blez.caloriestracker.core.domain.calc.ExerciseCard
import com.blez.caloriestracker.core.domain.calc.GameState
import com.blez.caloriestracker.core.domain.calc.Gamification
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.ProgressBar
import com.blez.caloriestracker.core.ui.ShareCardDialog
import java.time.LocalDate
import java.time.format.DateTimeFormatter

internal fun tierColor(t: CardTier) = when (t) {
    CardTier.BRONZE -> Color(0xFFCD8A57)
    CardTier.SILVER -> Color(0xFFC9D1D9)
    CardTier.GOLD -> Color(0xFFFFC94D)
    CardTier.PLATINUM -> Color(0xFF8FE3E0)
    CardTier.MYTHIC -> Color(0xFFE08CFF)
}

internal fun roman(n: Int) = listOf("", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X").getOrElse(n) { n.toString() }
private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM")

private sealed interface ShareKind { data object Level : ShareKind; data object Year : ShareKind; data class Card(val c: ExerciseCard) : ShareKind }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProgressScreen(vm: ProgressViewModel, onBack: () -> Unit, onReport: () -> Unit, onWeight: () -> Unit = {}, onRecap: () -> Unit = {}, onPrWall: () -> Unit = {}) {
    val state by vm.state.collectAsStateWithLifecycle()
    var day by remember { mutableStateOf<DayFacts?>(null) }
    var badge by remember { mutableStateOf<Badge?>(null) }
    var card by remember { mutableStateOf<ExerciseCard?>(null) }
    var share by remember { mutableStateOf<ShareKind?>(null) }
    var prestigeAsk by remember { mutableStateOf(false) }
    var stackEdit by remember { mutableStateOf(false) }
    if (stackEdit) {
        StackDialog(current = state?.stack?.steps?.map { it.id }.orEmpty(), onSave = { vm.setStack(it); stackEdit = false }, onReset = { vm.setStack(null); stackEdit = false }, onDismiss = { stackEdit = false })
    }

    LazyColumn(
        Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBox(GbIcons.Back, "Back", onBack)
                Text("Progress", style = Gb.type.headline, color = Gb.spec.text, modifier = Modifier.weight(1f).padding(start = 12.dp))
                IconBox(GbIcons.Share, "Share level") { share = ShareKind.Level }
            }
        }
        val s = state
        if (s == null) {
            item { Text("Adding up your history…", style = Gb.type.body, color = Gb.spec.textMuted) }
            return@LazyColumn
        }
        item { LevelHero(s, onPrestige = { prestigeAsk = true }) }
        item { StreakCard(s) }
        item { QuestsCard(s) }
        s.stack?.let { st -> item { StackCard(st, onEdit = { stackEdit = true }) } }
        s.boss?.let { b -> item { BossCard(b) } }
        s.risks.filter { it.atRisk }.takeIf { it.isNotEmpty() }?.let { risks ->
            item {
                GbCard {
                    Overline("Today's forecast", color = Gb.spec.warning)
                    risks.forEach { r -> Text(r.message(), style = Gb.type.body, color = Gb.spec.text) }
                    Text("Predicted on your phone from your own history.", style = Gb.type.label, color = Gb.spec.textMuted)
                }
            }
        }
        item {
            val month = java.time.LocalDate.now().let { if (it.dayOfMonth <= 3) it.minusMonths(1) else it }.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NavTile(GbIcons.Calendar, "$month recap", "Swipe through your month", Modifier.weight(1f), onRecap)
                NavTile(GbIcons.Trophy, "PR wall", "Every record, with dates", Modifier.weight(1f), onPrWall)
            }
        }
        item {
            GbCard(Modifier.clickable(role = Role.Button, onClick = onReport)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(GbIcons.Calendar, null, tint = Gb.spec.accent, modifier = Modifier.size(22.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("Weekly report card", style = Gb.type.bodyStrong, color = Gb.spec.text)
                        Text("Grade, volume, PRs and Buddy's tips for next week", style = Gb.type.label, color = Gb.spec.textMuted)
                    }
                    Text("›", style = Gb.type.title, color = Gb.spec.textMuted)
                }
            }
        }
        item {
            GbCard(Modifier.clickable(role = Role.Button, onClick = onWeight)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(GbIcons.Heart, null, tint = Gb.spec.water, modifier = Modifier.size(22.dp))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("Weight & real burn", style = Gb.type.bodyStrong, color = Gb.spec.text)
                        Text("Log weigh-ins; see your trend and measured maintenance calories", style = Gb.type.label, color = Gb.spec.textMuted)
                    }
                    Text("›", style = Gb.type.title, color = Gb.spec.textMuted)
                }
            }
        }
        item {
            GbCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Overline("Your year")
                    Spacer(Modifier.weight(1f))
                    Text("Share", style = Gb.type.label, color = Gb.spec.accent, modifier = Modifier.clickable { share = ShareKind.Year }.padding(4.dp))
                }
                HeatStrip(s, onDay = { d -> day = s.days[d] ?: DayFacts(d) })
                HeatLegend()
            }
        }
        item {
            GbCard {
                Overline("Exercise cards · ${s.cards.size}")
                if (s.cards.isEmpty()) Text("Finish a workout: every exercise you do becomes a card that levels up from Bronze to Mythic.", style = Gb.type.body, color = Gb.spec.textMuted)
                else LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(s.cards, key = { it.exerciseId }) { c -> ExerciseCardTile(c, Modifier.clickable { card = c }) }
                }
            }
        }
        item {
            GbCard {
                Overline("Badges · ${s.badges.count { it.earnedOn != null }}/${s.badges.size}")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    s.badges.forEach { b -> BadgeChip(b) { badge = b } }
                }
            }
        }
    }

    day?.let { d -> DayDialog(d) { day = null } }
    badge?.let { b ->
        AlertDialog(
            onDismissRequest = { badge = null },
            title = { Text(b.title) },
            text = { Text(b.description + "\n\n" + (b.earnedOn?.let { "Earned ${it.format(dayFmt)}" } ?: "Not earned yet")) },
            confirmButton = { TextButton({ badge = null }) { Text("OK") } },
        )
    }
    card?.let { c ->
        AlertDialog(
            onDismissRequest = { card = null },
            title = { Text(c.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExerciseCardTile(c, Modifier.align(Alignment.CenterHorizontally), big = true)
                    Text("${c.sessions} sessions · ${c.prs} PRs · ${"%,.0f".format(c.volumeKg)} kg moved", style = Gb.type.body)
                    c.bestKg?.let { Text("Heaviest set: ${"%.1f".format(it).removeSuffix(".0")} kg", style = Gb.type.body) }
                    Text(c.toNext?.let { "$it points to ${CardTier.entries[c.tier.ordinal + 1].label} (1 per session, 2 per PR)" } ?: "Mythic: the top tier.", style = Gb.type.label, color = Gb.spec.textMuted)
                }
            },
            confirmButton = { TextButton({ share = ShareKind.Card(c); card = null }) { Text("Share") } },
            dismissButton = { TextButton({ card = null }) { Text("Close") } },
        )
    }
    if (prestigeAsk) AlertDialog(
        onDismissRequest = { prestigeAsk = false },
        title = { Text("Prestige ${roman((state?.prestige ?: 0) + 1)}?") },
        text = { Text("Go back to level 1 and earn a Prestige star. Your badges, cards, streak and history all stay.") },
        confirmButton = { TextButton({ prestigeAsk = false; vm.prestige() }) { Text("Prestige") } },
        dismissButton = { TextButton({ prestigeAsk = false }) { Text("Not yet") } },
    )
    val sk = share
    val st = state
    if (sk != null && st != null) {
        ShareCardDialog(
            title = when (sk) { ShareKind.Level -> "Share level"; ShareKind.Year -> "Share your year"; is ShareKind.Card -> "Share card" },
            onDismiss = { share = null },
            onShared = vm::shared,
        ) {
            when (sk) {
                ShareKind.Level -> LevelShare(st)
                ShareKind.Year -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${st.heat.count { (d, l) -> d.year == LocalDate.now().year && l > 0 }} active days this year", style = Gb.type.title, color = Gb.spec.text)
                    HeatStrip(st, weeks = 26, onDay = {})
                    Text("Best streak ${st.bestStreak} days", style = Gb.type.body, color = Gb.spec.textMuted)
                }
                is ShareKind.Card -> ExerciseCardTile(sk.c, big = true)
            }
        }
    }
}

@Composable
private fun IconBox(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Gb.spec.surface).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = Gb.spec.text, modifier = Modifier.size(22.dp)) }
}

@Composable
internal fun LevelBadge(level: Int, prestige: Int, size: Int = 72) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(Gb.spec.accent),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("LV", style = Gb.type.overline, color = Gb.spec.onAccent)
            Text("$level", style = Gb.type.bigNumber, color = Gb.spec.onAccent)
        }
    }
    if (prestige > 0) Text("★ ${roman(prestige)}", style = Gb.type.label, color = Color(0xFFFFC94D))
}

@Composable
private fun LevelHero(s: GameState, onPrestige: () -> Unit) {
    GbCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) { LevelBadge(s.level, s.prestige) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${"%,d".format(s.xp)} XP lifetime", style = Gb.type.title, color = Gb.spec.text)
                ProgressBar(s.xpInLevel / s.xpForNext.toFloat(), Gb.spec.accent, height = 10.dp)
                Text(
                    if (s.level >= Gamification.MAX_LEVEL) "Max level" else "${s.xpForNext - s.xpInLevel} XP to level ${s.level + 1}",
                    style = Gb.type.label, color = Gb.spec.textMuted,
                )
                Text("+${s.todayXp} XP today", style = Gb.type.bodyStrong, color = Gb.spec.accent)
            }
        }
        if (s.canPrestige) TextButton(onPrestige) { Text("Prestige for a star ★") }
    }
}

@Composable
private fun NavTile(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, modifier: Modifier, onClick: () -> Unit) {
    GbCard(modifier.clickable(role = Role.Button, onClick = onClick)) {
        Icon(icon, null, tint = Gb.spec.accent, modifier = Modifier.size(22.dp))
        Text(title, style = Gb.type.bodyStrong, color = Gb.spec.text, maxLines = 1)
        Text(subtitle, style = Gb.type.label, color = Gb.spec.textMuted, maxLines = 2)
    }
}

@Composable
private fun StreakCard(s: GameState) {
    GbCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // The flame grows with the streak (capped), so a long streak reads at a glance.
            val flame = (28 + minOf(s.streak, 30)).dp
            Icon(GbIcons.Flame, null, tint = if (s.streak > 0) Gb.spec.warning else Gb.spec.textMuted, modifier = Modifier.size(flame))
            Column(Modifier.weight(1f)) {
                Text("${s.streak}-day streak", style = Gb.type.title, color = Gb.spec.text)
                Text("Best ${s.bestStreak} · ${s.freezeTokens} freeze${if (s.freezeTokens == 1) "" else "s"} saved", style = Gb.type.label, color = Gb.spec.textMuted)
            }
        }
        s.repair?.let { r ->
            val f = java.time.format.DateTimeFormatter.ofPattern("EEE d MMM")
            Text("Streak repair open", style = Gb.type.bodyStrong, color = Gb.spec.warning)
            Text(
                "You missed ${r.missedDay.format(f)}. Finish all 3 of a day's quests by ${r.deadline.format(f)} to save your ${r.streakBefore}-day streak (once a month).",
                style = Gb.type.label, color = Gb.spec.text,
            )
        }
        if (s.repairedDays.isNotEmpty()) Text("Repaired ${s.repairedDays.size} day${if (s.repairedDays.size == 1) "" else "s"}", style = Gb.type.label, color = Gb.spec.textMuted)
        Text(
            "Log a meal, train or drink half your water to keep it. Every 7 days earns a freeze (max 2) that covers a missed day. No freeze? A streak of 3+ can be repaired once a month.",
            style = Gb.type.label, color = Gb.spec.textMuted,
        )
    }
}

@Composable
private fun QuestDot(done: Boolean, locked: Boolean = false) {
    Box(
        Modifier.size(22.dp).clip(CircleShape)
            .background(if (done) Gb.spec.accent else Color.Transparent)
            .border(2.dp, if (done) Gb.spec.accent else if (locked) Gb.spec.outline.copy(alpha = 0.4f) else Gb.spec.outline, CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (done) Icon(GbIcons.Check, null, tint = Gb.spec.onAccent, modifier = Modifier.size(14.dp)) }
}

@Composable
private fun StackCard(st: com.blez.caloriestracker.core.domain.calc.HabitStack, onEdit: () -> Unit) {
    GbCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Overline("Habit stack · ${st.title}", color = Gb.spec.water) }
            Text("Edit", style = Gb.type.label, color = Gb.spec.accent, modifier = Modifier.clickable(role = Role.Button, onClick = onEdit).padding(4.dp))
        }
        st.steps.forEachIndexed { i, q ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuestDot(q.done, locked = i > st.next)
                Text("${i + 1}. ${q.title}", style = Gb.type.body, color = if (q.done || i > st.next) Gb.spec.textMuted else Gb.spec.text, modifier = Modifier.weight(1f))
                if (i < st.steps.lastIndex) Text("then", style = Gb.type.label, color = Gb.spec.textMuted)
            }
        }
        Text(if (st.done) "Chain complete: +${st.bonusXp} XP" else "Do them in order: +${st.bonusXp} XP for the full chain", style = Gb.type.label, color = if (st.done) Gb.spec.accent else Gb.spec.textMuted)
    }
}

@Composable
private fun BossCard(b: com.blez.caloriestracker.core.domain.calc.WeeklyBoss) {
    GbCard {
        Overline("Weekly boss", color = Gb.spec.danger)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (b.defeated) "${b.name} defeated!" else b.name, style = Gb.type.title, color = Gb.spec.text, modifier = Modifier.weight(1f))
            Text("${b.hp}/${b.maxHp} HP", style = Gb.type.bodyStrong, color = if (b.defeated) Gb.spec.accent else Gb.spec.danger)
        }
        ProgressBar(b.hp / b.maxHp.toFloat(), Gb.spec.danger)
        if (b.hits.isNotEmpty()) Text(b.hits.joinToString(" · "), style = Gb.type.label, color = Gb.spec.textMuted)
        Text(
            if (b.defeated) "+${com.blez.caloriestracker.core.domain.calc.Gamification.BOSS_XP} XP earned" else "Workouts hit for 30, PRs 10, protein 8, water and calories 5, logging 3. Beat it by Sunday: +${com.blez.caloriestracker.core.domain.calc.Gamification.BOSS_XP} XP",
            style = Gb.type.label, color = Gb.spec.textMuted,
        )
    }
}

@Composable
private fun StackDialog(current: List<String>, onSave: (List<String>) -> Unit, onReset: () -> Unit, onDismiss: () -> Unit) {
    val options = com.blez.caloriestracker.core.domain.calc.Gamification.stackOptions
    var picked by remember { mutableStateOf(current) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Gb.spec.surface,
        title = { Text("Your habit stack", color = Gb.spec.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Tap in the order you'll do them (2 to 4 steps).", style = Gb.type.label, color = Gb.spec.textMuted)
                options.forEach { (id, title) ->
                    val idx = picked.indexOf(id)
                    Row(
                        Modifier.fillMaxWidth().clickable(role = Role.Checkbox) {
                            picked = if (idx >= 0) picked - id else if (picked.size < 4) picked + id else picked
                        }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(Modifier.size(24.dp).clip(CircleShape).background(if (idx >= 0) Gb.spec.accent else Gb.spec.surfaceHigh), contentAlignment = Alignment.Center) {
                            if (idx >= 0) Text("${idx + 1}", style = Gb.type.label, color = Gb.spec.onAccent)
                        }
                        Text(title, style = Gb.type.body, color = Gb.spec.text)
                    }
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton({ onSave(picked) }, enabled = picked.size >= 2) { Text("Save", color = Gb.spec.accent) } },
        dismissButton = { androidx.compose.material3.TextButton(onReset) { Text("Use daily stack", color = Gb.spec.textMuted) } },
    )
}

@Composable
private fun QuestsCard(s: GameState) {
    GbCard {
        Overline("Today's quests · ${s.quests.count { it.done }}/3")
        s.quests.forEach { q ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.size(22.dp).clip(CircleShape)
                        .background(if (q.done) Gb.spec.accent else Color.Transparent)
                        .border(2.dp, if (q.done) Gb.spec.accent else Gb.spec.outline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (q.done) Icon(GbIcons.Check, null, tint = Gb.spec.onAccent, modifier = Modifier.size(14.dp)) }
                Text(q.title, style = Gb.type.body, color = if (q.done) Gb.spec.textMuted else Gb.spec.text, modifier = Modifier.weight(1f))
                Text("+${q.xp}", style = Gb.type.label, color = Gb.spec.accent)
            }
        }
        if (s.quests.all { it.done }) Text("All three done: +25 bonus XP", style = Gb.type.label, color = Gb.spec.accent)
        s.fastQuest?.let { q ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuestDot(q.done)
                Text("Bonus: ${q.title}", style = Gb.type.body, color = if (q.done) Gb.spec.textMuted else Gb.spec.text, modifier = Modifier.weight(1f))
                Text("+${q.xp}", style = Gb.type.label, color = Gb.spec.accent)
            }
        }
        s.challenge?.let { c ->
            Spacer(Modifier.height(4.dp))
            Overline("Weekly challenge", color = Gb.spec.water)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(c.title, style = Gb.type.body, color = Gb.spec.text, modifier = Modifier.weight(1f))
                Text("${c.progress}/${c.goal}", style = Gb.type.bodyStrong, color = if (c.done) Gb.spec.accent else Gb.spec.text)
            }
            ProgressBar(c.progress / c.goal.toFloat(), Gb.spec.water)
            Text(if (c.done) "Done: +100 XP" else "+100 XP when complete", style = Gb.type.label, color = Gb.spec.textMuted)
        }
    }
}

/** GitHub-style grid: columns are weeks (Mon at top), colour = how much got done that day. */
@Composable
internal fun HeatStrip(s: GameState, weeks: Int = 52, onDay: (LocalDate) -> Unit) {
    val today = LocalDate.now()
    val start = Gamification.weekStart(today).minusWeeks((weeks - 1).toLong())
    val empty = Gb.spec.surfaceHigh
    val full = Gb.spec.accent
    val frozen = Gb.spec.water
    val cell = 12.dp
    val gap = 3.dp
    val scroll = rememberScrollState()
    LaunchedEffect(Unit) { scroll.scrollTo(scroll.maxValue) }
    Box(Modifier.fillMaxWidth().horizontalScroll(scroll)) {
        Canvas(
            Modifier.width((cell + gap) * weeks).height((cell + gap) * 7)
                .pointerInput(weeks) {
                    detectTapGestures { o ->
                        val step = (cell + gap).toPx()
                        val d = start.plusWeeks((o.x / step).toLong()).plusDays((o.y / step).toLong().coerceIn(0, 6))
                        if (!d.isAfter(today)) onDay(d)
                    }
                },
        ) {
            val step = (cell + gap).toPx()
            val c = cell.toPx()
            for (w in 0 until weeks) for (dow in 0..6) {
                val d = start.plusWeeks(w.toLong()).plusDays(dow.toLong())
                if (d.isAfter(today)) continue
                val lvl = s.heat[d] ?: 0
                val color = when {
                    d in s.frozenDays -> frozen.copy(alpha = 0.6f)
                    lvl == 0 -> empty
                    else -> lerp(empty, full, 0.25f + 0.75f * lvl / 4f)
                }
                drawRoundRect(color, Offset(w * step, dow * step), Size(c, c), CornerRadius(3f, 3f))
                if (d == today) drawRoundRect(full, Offset(w * step, dow * step), Size(c, c), CornerRadius(3f, 3f), style = androidx.compose.ui.graphics.drawscope.Stroke(2f))
            }
        }
    }
}

@Composable
private fun HeatLegend() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Less", style = Gb.type.label, color = Gb.spec.textMuted)
        (0..4).forEach { l ->
            Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(if (l == 0) Gb.spec.surfaceHigh else lerp(Gb.spec.surfaceHigh, Gb.spec.accent, 0.25f + 0.75f * l / 4f)))
        }
        Text("More", style = Gb.type.label, color = Gb.spec.textMuted)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(Gb.spec.water.copy(alpha = 0.6f)))
        Text("Freeze used", style = Gb.type.label, color = Gb.spec.textMuted)
    }
}

@Composable
private fun DayDialog(d: DayFacts, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(d.date.format(dayFmt)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${d.meals} meals · ${d.kcal.toInt()} kcal · ${d.proteinG.toInt()} g protein")
                Text("Water ${"%.1f".format(d.waterMl / 1000.0)} L")
                Text(if (d.workouts > 0) "${d.workouts} workout · ${d.sets} sets · ${"%,.0f".format(d.volumeKg)} kg" else "Rest day")
                if (d.prs > 0) Text("${d.prs} PR${if (d.prs > 1) "s" else ""}")
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("OK") } },
    )
}

@Composable
private fun BadgeChip(b: Badge, onClick: () -> Unit) {
    val earned = b.earnedOn != null
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).background(if (earned) Gb.spec.surfaceHigh else Gb.spec.background)
            .border(1.dp, if (earned) Color(0xFFFFC94D) else Gb.spec.outline.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(if (earned) GbIcons.Trophy else GbIcons.Lock, null, tint = if (earned) Color(0xFFFFC94D) else Gb.spec.textMuted, modifier = Modifier.size(14.dp))
        Text(b.title, style = Gb.type.label, color = if (earned) Gb.spec.text else Gb.spec.textMuted)
    }
}

/** A collectible card: tier colour frame, a drawn plate emblem, the lift's numbers. */
@Composable
internal fun ExerciseCardTile(c: ExerciseCard, modifier: Modifier = Modifier, big: Boolean = false) {
    val tc = tierColor(c.tier)
    val w = if (big) 170.dp else 120.dp
    Column(
        modifier.width(w).clip(RoundedCornerShape(14.dp))
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(tc.copy(alpha = 0.35f), Gb.spec.surfaceHigh)))
            .border(2.dp, tc, RoundedCornerShape(14.dp)).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(c.tier.label.uppercase(), style = Gb.type.overline, color = tc)
        Canvas(Modifier.size(if (big) 72.dp else 48.dp)) {
            // A weight plate: rim, inner ring, hub; pips around the rim per tier.
            val r = size.minDimension / 2
            drawCircle(tc, r)
            drawCircle(Color.Black.copy(alpha = 0.35f), r * 0.78f)
            drawCircle(tc, r * 0.55f, style = androidx.compose.ui.graphics.drawscope.Stroke(r * 0.1f))
            drawCircle(tc, r * 0.18f)
            repeat(c.tier.ordinal + 1) { i ->
                val a = Math.toRadians(-90.0 + i * 360.0 / 5)
                drawCircle(Color.White, r * 0.07f, Offset(center.x + (r * 0.9f * kotlin.math.cos(a)).toFloat(), center.y + (r * 0.9f * kotlin.math.sin(a)).toFloat()))
            }
        }
        Text(c.name, style = Gb.type.bodyStrong, color = Gb.spec.text, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Text("${c.sessions}× · ${c.prs} PR", style = Gb.type.label, color = Gb.spec.textMuted)
    }
}

@Composable
private fun LevelShare(s: GameState) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LevelBadge(s.level, s.prestige, size = 110)
        Text("Level ${s.level}", style = Gb.type.headline, color = Gb.spec.text)
        Text("${"%,d".format(s.xp)} XP · ${s.streak}-day streak", style = Gb.type.body, color = Gb.spec.textMuted)
        Text("${s.badges.count { it.earnedOn != null }} badges · ${s.cards.size} exercise cards", style = Gb.type.body, color = Gb.spec.textMuted)
    }
}
