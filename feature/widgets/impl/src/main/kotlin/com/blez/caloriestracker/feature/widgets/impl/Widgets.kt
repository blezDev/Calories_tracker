package com.blez.caloriestracker.feature.widgets.impl

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.blez.caloriestracker.core.common.AppInitializer
import com.blez.caloriestracker.core.common.ApplicationScope
import com.blez.caloriestracker.core.designsystem.ThemeSource
import com.blez.caloriestracker.core.designsystem.ThemeSpec
import com.blez.caloriestracker.core.designsystem.Themes
import com.blez.caloriestracker.core.domain.calc.GameState
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.repository.WaterRepository
import com.blez.caloriestracker.core.domain.usecase.ObserveDaySummary
import com.blez.caloriestracker.core.domain.usecase.ObserveGame
import com.blez.caloriestracker.core.model.DaySummary
import dagger.Binds
import dagger.Module
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject

@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface WidgetDeps {
    fun summary(): ObserveDaySummary
    fun game(): ObserveGame
    fun water(): WaterRepository
    fun users(): UserRepository
    fun theme(): ThemeSource
    fun meals(): com.blez.caloriestracker.core.domain.repository.MealRepository
    fun workouts(): com.blez.caloriestracker.core.domain.repository.WorkoutRepository
    fun nextSession(): com.blez.caloriestracker.core.domain.usecase.NextSessionPreview
}

internal fun deps(context: Context) = EntryPointAccessors.fromApplication(context.applicationContext, WidgetDeps::class.java)

/*
 * Data is collected INSIDE the composition. Glance keeps a widget's session alive and only recomposes on
 * update(), so values read once in provideGlance would stay stale (the old "+1 glass does nothing" bug).
 */

@Composable
private fun <T> live(flow: () -> Flow<T>, initial: T): T {
    val f = remember { flow().catch { } }
    val v by f.collectAsState(initial)
    return v
}

@Composable private fun liveDay(): DaySummary? { val c = LocalContext.current; return live({ deps(c).summary()(LocalDate.now()).map<DaySummary, DaySummary?> { it } }, null) }
@Composable private fun liveGame(): GameState? { val c = LocalContext.current; return live({ deps(c).game()().map<GameState, GameState?> { it } }, null) }
@Composable private fun liveTheme(): ThemeSpec { val c = LocalContext.current; return live({ deps(c).theme().current }, Themes.Buddy) }
@Composable private fun liveProteinFirst(): Boolean { val c = LocalContext.current; return live({ deps(c).users().settings.map { it.proteinFirst } }, false) }

private class Palette(t: ThemeSpec) {
    val bg = ColorProvider(t.surface)
    val track = ColorProvider(t.surfaceHigh)
    val accent = ColorProvider(t.accent)
    val onAccent = ColorProvider(t.onAccent)
    val water = ColorProvider(t.water)
    val onWater = ColorProvider(Color(0xFF0B1A26))
    val warning = ColorProvider(t.warning)
    val text = ColorProvider(t.text)
    val muted = ColorProvider(t.textMuted)
}

private fun big(c: ColorProvider, size: Int = 26) = TextStyle(color = c, fontSize = size.sp, fontWeight = FontWeight.Bold)
private fun small(c: ColorProvider) = TextStyle(color = c, fontSize = 12.sp)
private fun strong(c: ColorProvider) = TextStyle(color = c, fontSize = 13.sp, fontWeight = FontWeight.Bold)

/** Rounded themed card; tapping the card body opens the app. */
@Composable
private fun Frame(p: Palette, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val open = remember { context.packageManager.getLaunchIntentForPackage(context.packageName) }
    Box(
        GlanceModifier.fillMaxSize().background(p.bg).cornerRadius(22.dp).padding(horizontal = 14.dp, vertical = 12.dp)
            .let { m -> open?.let { m.clickable(actionStartActivity(it)) } ?: m },
        contentAlignment = Alignment.TopStart,
    ) { content() }
}

@Composable
private fun Bar(label: String, value: String, fraction: Float, color: ColorProvider, p: Palette) {
    Column(GlanceModifier.fillMaxWidth()) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = small(p.muted), modifier = GlanceModifier.defaultWeight())
            Text(value, style = small(p.text))
        }
        Spacer(GlanceModifier.height(3.dp))
        LinearProgressIndicator(fraction.coerceIn(0f, 1f), GlanceModifier.fillMaxWidth().height(6.dp), color = color, backgroundColor = p.track)
    }
}

@Composable
private fun Loading(p: Palette, text: String = "Loading…") {
    Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(text, style = small(p.muted)) }
}

private val SMALL = DpSize(110.dp, 110.dp)
private val WIDE_SHORT = DpSize(250.dp, 110.dp)
private val WIDE_TALL = DpSize(250.dp, 180.dp)

/** Today: kcal (or protein) left, streak, macro bars. Short sizes show fewer bars instead of clipping. */
class TodayWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE_SHORT, WIDE_TALL))

    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent { TodayContent() }

    @Composable
    private fun TodayContent() {
        val p = Palette(liveTheme())
        val d = liveDay()
        val g = liveGame()
        val pf = liveProteinFirst()
        val size = LocalSize.current
        Frame(p) {
            if (d == null) { Loading(p, "Open Gym Buddy once to set up"); return@Frame }
            val t = d.targets
            Column(GlanceModifier.fillMaxSize()) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(GlanceModifier.defaultWeight()) {
                        if (pf) {
                            Text("${d.proteinLeft.coerceAtLeast(0)} g", style = big(p.accent))
                            Text("protein left", style = small(p.muted))
                        } else {
                            Text("${d.kcalLeft}", style = big(if (d.kcalLeft >= 0) p.accent else p.warning))
                            Text(if (d.kcalLeft >= 0) "kcal left" else "kcal over", style = small(p.muted))
                        }
                    }
                    if (g != null && size.width >= 200.dp) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${g.streak} day streak", style = strong(p.warning))
                            Text("Level ${g.level}", style = small(p.muted))
                        }
                    }
                }
                Spacer(GlanceModifier.defaultWeight())
                Bar("Protein", "${d.eaten.proteinG.toInt()} / ${t.proteinG} g", (d.eaten.proteinG / t.proteinG.coerceAtLeast(1)).toFloat(), p.accent, p)
                if (size.height >= 170.dp) {
                    Spacer(GlanceModifier.height(6.dp))
                    Bar("Carbs", "${d.eaten.carbsG.toInt()} / ${t.carbsG} g", (d.eaten.carbsG / t.carbsG.coerceAtLeast(1)).toFloat(), p.water, p)
                    Spacer(GlanceModifier.height(6.dp))
                    Bar("Fat", "${d.eaten.fatG.toInt()} / ${t.fatG} g", (d.eaten.fatG / t.fatG.coerceAtLeast(1)).toFloat(), p.warning, p)
                }
            }
        }
    }
}

/** Water: glasses, a bar and a full-width "+1 glass" button that logs without opening the app. */
class WaterWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE_SHORT))

    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent { WaterContent() }

    @Composable
    private fun WaterContent() {
        val p = Palette(liveTheme())
        val d = liveDay()
        val ml = d?.waterMl ?: 0
        val target = d?.targets?.waterMl ?: 2500
        Frame(p) {
            Column(GlanceModifier.fillMaxSize()) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text("${d?.glassesLogged ?: 0}", style = big(p.water))
                    Spacer(GlanceModifier.width(4.dp))
                    Text("glasses", style = small(p.muted), modifier = GlanceModifier.padding(bottom = 4.dp))
                }
                Text("%.1f of %.1f L".format(ml / 1000.0, target / 1000.0), style = small(p.muted))
                Spacer(GlanceModifier.height(6.dp))
                LinearProgressIndicator((ml / target.toFloat()).coerceIn(0f, 1f), GlanceModifier.fillMaxWidth().height(6.dp), color = p.water, backgroundColor = p.track)
                Spacer(GlanceModifier.defaultWeight())
                Box(
                    GlanceModifier.fillMaxWidth().height(36.dp).background(p.water).cornerRadius(18.dp).clickable(actionRunCallback<AddGlassAction>()),
                    contentAlignment = Alignment.Center,
                ) { Text("+1 glass", style = TextStyle(color = p.onWater, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)) }
            }
        }
    }
}

/** Streak and level. */
class StreakWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE_SHORT))

    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent { StreakContent() }

    @Composable
    private fun StreakContent() {
        val p = Palette(liveTheme())
        val g = liveGame()
        Frame(p) {
            if (g == null) { Loading(p); return@Frame }
            Column(GlanceModifier.fillMaxSize()) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text("${g.streak}", style = big(p.warning))
                    Spacer(GlanceModifier.width(4.dp))
                    Text("day streak", style = small(p.muted), modifier = GlanceModifier.padding(bottom = 4.dp))
                }
                Spacer(GlanceModifier.defaultWeight())
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Level ${g.level}", style = strong(p.text), modifier = GlanceModifier.defaultWeight())
                    Text("${g.quests.count { it.done }}/3 quests", style = small(p.muted))
                }
                Spacer(GlanceModifier.height(4.dp))
                LinearProgressIndicator(g.xpInLevel / g.xpForNext.toFloat(), GlanceModifier.fillMaxWidth().height(6.dp), color = p.accent, backgroundColor = p.track)
                Spacer(GlanceModifier.height(3.dp))
                Text("${g.xpForNext - g.xpInLevel} XP to level ${g.level + 1}", style = small(p.muted))
            }
        }
    }
}

/** Next workout: the day, the session name and the top targets ("Bench Press: 62.5 kg × 8 (up 2.5 kg)"). */
class NextWorkoutWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE_SHORT, WIDE_TALL))

    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent { NextContent() }

    @Composable
    private fun NextContent() {
        val p = Palette(liveTheme())
        val c = LocalContext.current
        val next: Pair<LocalDate, com.blez.caloriestracker.core.domain.usecase.NextSessionPreview.Preview>? = live({
            kotlinx.coroutines.flow.flow<Pair<LocalDate, com.blez.caloriestracker.core.domain.usecase.NextSessionPreview.Preview>?> { emit(runCatching { deps(c).nextSession().upcoming(LocalDate.now()) }.getOrNull()) }
        }, null)
        val size = androidx.glance.LocalSize.current
        Frame(p) {
            Column(GlanceModifier.fillMaxSize()) {
                Text("NEXT WORKOUT", style = TextStyle(color = p.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold))
                if (next == null) {
                    Spacer(GlanceModifier.height(4.dp))
                    Text("Rest up. Open the app for a suggestion.", style = small(p.muted))
                    return@Column
                }
                val (date, preview) = next
                val today = LocalDate.now()
                val whenText = when (date) {
                    today -> "Today"
                    today.plusDays(1) -> "Tomorrow"
                    else -> date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())
                }
                Text("$whenText · ${preview.title}", style = strong(p.text), maxLines = 1)
                Spacer(GlanceModifier.height(4.dp))
                val rows = if (size.height < 150.dp) 2 else 4
                preview.lines.take(rows).forEach { l ->
                    Text(l.text, style = small(if (l.up) p.accent else p.muted), maxLines = 1)
                }
            }
        }
    }
}

/** Quick actions: +1 glass, re-log your last meal, start a 90 s rest (during a workout). */
class QuickActionsWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(WIDE_SHORT))

    override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent { QuickContent() }

    @Composable
    private fun QuickContent() {
        val p = Palette(liveTheme())
        val c = LocalContext.current
        val last: String? = live({ deps(c).meals().entriesFor(LocalDate.now()).combine(deps(c).meals().entriesFor(LocalDate.now().minusDays(1))) { a, b -> lastMeal(a + b)?.firstOrNull()?.foodName } }, null)
        val training = live({ deps(c).workouts().active.map { it != null } }, false)
        Frame(p) {
            Column(GlanceModifier.fillMaxSize()) {
                Text("QUICK ACTIONS", style = TextStyle(color = p.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold))
                Spacer(GlanceModifier.defaultWeight())
                Row(GlanceModifier.fillMaxWidth()) {
                    QuickButton("+1 glass", p.water, p.onWater, actionRunCallback<AddGlassAction>(), GlanceModifier.defaultWeight())
                    Spacer(GlanceModifier.width(6.dp))
                    QuickButton(last?.let { "Re-log ${it.take(10)}" } ?: "No meal yet", p.accent, p.onAccent, actionRunCallback<RelogMealAction>(), GlanceModifier.defaultWeight())
                    Spacer(GlanceModifier.width(6.dp))
                    QuickButton(if (training) "Rest 90s" else "No workout", if (training) p.warning else p.track, if (training) p.onAccent else p.muted, actionRunCallback<RestAction>(), GlanceModifier.defaultWeight())
                }
            }
        }
    }

    @Composable
    private fun QuickButton(label: String, bg: ColorProvider, fg: ColorProvider, action: androidx.glance.action.Action, modifier: GlanceModifier) {
        Box(
            modifier.height(44.dp).background(bg).cornerRadius(14.dp).clickable(action).padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center,
        ) { Text(label, style = TextStyle(color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center), maxLines = 2) }
    }
}

/** The most recent meal: entries sharing the latest log time (one "add" of several foods). */
internal fun lastMeal(entries: List<com.blez.caloriestracker.core.model.MealEntry>): List<com.blez.caloriestracker.core.model.MealEntry>? {
    val latest = entries.maxByOrNull { it.loggedAtEpochMs } ?: return null
    return entries.filter { it.loggedAtEpochMs == latest.loggedAtEpochMs && it.mealType == latest.mealType }
}

class RelogMealAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val d = deps(context)
        val today = LocalDate.now()
        val all = d.meals().entriesFor(today).first() + d.meals().entriesFor(today.minusDays(1)).first()
        val meal = lastMeal(all) ?: return
        val now = System.currentTimeMillis()
        d.meals().add(meal.map { it.copy(id = 0, date = today, loggedAtEpochMs = now) })
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            android.widget.Toast.makeText(context, "Logged ${meal.first().foodName}${if (meal.size > 1) " + ${meal.size - 1} more" else ""}", android.widget.Toast.LENGTH_SHORT).show()
        }
        refreshWidgets(context)
    }
}

class RestAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val w = deps(context).workouts()
        val s = w.activeNow()?.session ?: return
        w.setRest(s.id, System.currentTimeMillis() + 90_000L)
    }
}

class AddGlassAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        addGlass(context)
    }
}

/** Logs one glass (the size set in water reminders). Live widgets pick the change up from the database flow. */
internal suspend fun addGlass(context: Context) {
    val d = deps(context)
    val ml = d.users().settings.first().waterReminder.glassMl
    d.water().add(ml, LocalDateTime.now())
    refreshWidgets(context)
}

/** Starts a session for widgets whose session has ended (e.g. after the process died). */
internal suspend fun refreshWidgets(context: Context) {
    runCatching { TodayWidget().updateAll(context) }
    runCatching { WaterWidget().updateAll(context) }
    runCatching { StreakWidget().updateAll(context) }
    runCatching { NextWorkoutWidget().updateAll(context) }
    runCatching { QuickActionsWidget().updateAll(context) }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = TodayWidget() }
class WaterWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WaterWidget() }
class StreakWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = StreakWidget() }
class NextWorkoutWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = NextWorkoutWidget() }
class QuickActionsWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = QuickActionsWidget() }

/** While the app runs, nudges widgets after data changes (sessions time out, so live flows alone aren't enough). */
internal class WidgetsInitializer @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: Context,
    private val summary: ObserveDaySummary,
    private val theme: ThemeSource,
    @ApplicationScope private val scope: CoroutineScope,
) : AppInitializer {
    @OptIn(FlowPreview::class)
    override fun onAppStart() {
        scope.launch {
            val mgr = android.appwidget.AppWidgetManager.getInstance(context)
            val placed = listOf(TodayWidgetReceiver::class.java, WaterWidgetReceiver::class.java, StreakWidgetReceiver::class.java, NextWorkoutWidgetReceiver::class.java, QuickActionsWidgetReceiver::class.java)
                .any { mgr.getAppWidgetIds(android.content.ComponentName(context, it)).isNotEmpty() }
            if (!placed) return@launch
            combine(summary(LocalDate.now()), theme.current) { a, b -> a to b }
                .debounce(2_000)
                .collect { refreshWidgets(context) }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class WidgetsModule {
    @Binds @IntoSet abstract fun init(i: WidgetsInitializer): AppInitializer
}

