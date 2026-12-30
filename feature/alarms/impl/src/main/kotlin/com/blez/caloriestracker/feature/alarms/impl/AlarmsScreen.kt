package com.blez.caloriestracker.feature.alarms.impl

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.domain.calc.AlarmTimes
import com.blez.caloriestracker.core.model.Alarm
import com.blez.caloriestracker.core.model.AlarmType
import com.blez.caloriestracker.core.model.SleepEntry
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.SecondaryButton
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.sqrt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AlarmsScreen(
    vm: AlarmsViewModel,
    onBack: () -> Unit,
    onEdit: (id: Long, type: AlarmType) -> Unit,
    onWater: () -> Unit,
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { vm.refreshPermissions() } }
    val notifAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refreshPermissions() }
    fun open(intent: Intent) = try { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    val pkg = Uri.parse("package:${context.packageName}")
    val use24 = s.settings.use24Hour

    Column(Modifier.fillMaxSize().background(Gb.spec.background)) {
        Row(Modifier.statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center,
            ) { Icon(GbIcons.Back, null, tint = Gb.spec.text) }
            Text("Alarms", style = Gb.type.headline, color = Gb.spec.text, modifier = Modifier.padding(start = 8.dp))
        }
        if (!s.loaded) return@Column
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val p = s.perms
            val fixes = buildList {
                if (!p.notifications) add(Triple("Allow notifications", "Needed to ring and to show reminders") {
                    if (Build.VERSION.SDK_INT >= 33) notifAsk.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                })
                if (!p.exact) add(Triple("Allow exact alarms", "So reminders fire on the minute") { open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg)) })
                if (!p.fullScreen && Build.VERSION.SDK_INT >= 34) add(Triple("Allow full-screen alarms", "Shows the alarm over the lock screen") { open(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg)) })
                if (!p.battery) add(Triple("Don't let the battery saver stop alarms", "Your phone may delay alarms otherwise") {
                    @Suppress("BatteryLife") open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg))
                })
            }
            if (fixes.isNotEmpty()) {
                item {
                    GbCard {
                        Overline("Make alarms reliable", Color(0xFFFFB74D))
                        fixes.forEach { (title, sub, action) ->
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = action),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(title, style = Gb.type.bodyStrong, color = Gb.spec.text)
                                    Text(sub, style = Gb.type.label, color = Gb.spec.textMuted)
                                }
                                Text("Fix", style = Gb.type.bodyStrong, color = Gb.spec.accent, modifier = Modifier.padding(horizontal = 8.dp))
                            }
                        }
                    }
                }
            }

            val wake = s.data.alarms.filter { it.type == AlarmType.WAKE }.sortedBy { it.hour * 60 + it.minute }
            val reminders = s.data.alarms.filter { it.type != AlarmType.WAKE }.sortedBy { it.hour * 60 + it.minute }
            if (s.data.alarms.isEmpty() && !s.data.offeredDefault) {
                item {
                    GbCard {
                        Overline("From your setup")
                        Text("Wake up at ${AlarmTimes.clock(s.settings.wakeMinute / 60, s.settings.wakeMinute % 60, use24)} on weekdays?", style = Gb.type.title, color = Gb.spec.text)
                        Text("Dismiss it and Buddy reads a 10-second morning briefing.", style = Gb.type.body, color = Gb.spec.textMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PrimaryButton("Add it", vm::addDefault, Modifier.weight(1f))
                            SecondaryButton("No thanks", vm::skipDefault, Modifier.weight(1f))
                        }
                    }
                }
            }
            item { Overline("Wake-up") }
            if (wake.isEmpty()) item { Text("No wake-up alarms yet.", style = Gb.type.body, color = Gb.spec.textMuted) }
            items(wake, key = { it.id }) { a -> AlarmRow(a, use24, onClick = { onEdit(a.id, a.type) }, onToggle = { vm.toggle(a, it) }) }
            item { SecondaryButton("+ Wake-up alarm", { onEdit(0, AlarmType.WAKE) }, Modifier.fillMaxWidth()) }

            item { Overline("Reminders") }
            items(reminders, key = { it.id }) { a -> AlarmRow(a, use24, onClick = { onEdit(a.id, a.type) }, onToggle = { vm.toggle(a, it) }) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("+ Workout", { onEdit(0, AlarmType.WORKOUT) }, Modifier.weight(1f))
                    SecondaryButton("+ Meal", { onEdit(0, AlarmType.MEAL) }, Modifier.weight(1f))
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Gb.spec.surface).clickable(role = Role.Button, onClick = onWater)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Water reminders", style = Gb.type.bodyStrong, color = Gb.spec.text)
                        Text(if (s.settings.waterReminder.enabled) "Every ${s.settings.waterReminder.intervalMinutes} min, smart skip on" else "Off", style = Gb.type.label, color = Gb.spec.textMuted)
                    }
                    Text("›", style = Gb.type.title, color = Gb.spec.textMuted)
                }
            }

            item { Sleep(s.data.sleep, s.data.bedMs, use24, vm::goingToBed) }
            item { Bag(s.data.bag, s.data.bagPacked[LocalDate.now().toString()].orEmpty(), vm::togglePacked, vm::addBagItem, vm::removeBagItem) }
        }
    }
}

@Composable
private fun AlarmRow(a: Alarm, use24: Boolean, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    val next = AlarmTimes.next(a, LocalDateTime.now())
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Gb.spec.surface).clickable(role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(AlarmTimes.clock(a.hour, a.minute, use24), style = Gb.type.headline, color = if (a.enabled) Gb.spec.text else Gb.spec.textMuted)
            Text(
                listOf(a.label.ifBlank { a.type.label }, AlarmTimes.daysText(a.days)).joinToString(" · ") +
                    if (a.enabled) " · " + AlarmTimes.untilText(LocalDateTime.now(), next) else "",
                style = Gb.type.label, color = Gb.spec.textMuted,
            )
        }
        Switch(
            a.enabled, onToggle,
            colors = SwitchDefaults.colors(checkedThumbColor = Gb.spec.background, checkedTrackColor = Gb.spec.accent),
            modifier = Modifier.semantics { contentDescription = "${a.label.ifBlank { a.type.label }} alarm" },
        )
    }
}

@Composable
private fun Sleep(sleep: List<SleepEntry>, bedMs: Long?, use24: Boolean, onBed: () -> Unit) {
    GbCard {
        Overline("Sleep")
        val week = sleep.takeLast(7)
        if (week.isEmpty()) {
            Text("Tap “Going to bed” at night. Your wake-up alarm logs the morning, so you get hours slept and how steady your schedule is.", style = Gb.type.body, color = Gb.spec.textMuted)
        } else {
            val avg = week.map { it.hours }.average()
            val wakeMins = week.map { Instant.ofEpochMilli(it.wakeMs).atZone(ZoneId.systemDefault()).toLocalTime().let { t -> t.hour * 60.0 + t.minute } }
            val mean = wakeMins.average()
            val sd = sqrt(wakeMins.sumOf { (it - mean) * (it - mean) } / wakeMins.size)
            Text("Average ${"%.1f".format(avg)} h over ${week.size} night" + if (week.size > 1) "s" else "", style = Gb.type.title, color = Gb.spec.text)
            Text(
                "Wake-up time varies by ±${sd.toInt()} min" + if (sd <= 30) " · nice and steady" else " · a steadier schedule helps energy",
                style = Gb.type.label, color = Gb.spec.textMuted,
            )
            Row(Modifier.fillMaxWidth().height(90.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                week.forEach { e ->
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                        val frac = (e.hours / 10.0).coerceIn(0.05, 1.0).toFloat()
                        Box(
                            Modifier.fillMaxWidth().weight(frac).clip(RoundedCornerShape(6.dp))
                                .background(if (e.hours >= 7) Gb.spec.accent else if (e.hours >= 6) Color(0xFFFFC94D) else Color(0xFFFF8A3D)),
                        )
                        if (frac < 1f) Spacer(Modifier.weight(1f - frac))
                        Text(LocalDate.parse(e.date).dayOfWeek.name.take(1), style = Gb.type.label, color = Gb.spec.textMuted)
                    }
                }
            }
            if (week.any { it.estimated }) Text("Nights without a “Going to bed” tap use your usual bedtime.", style = Gb.type.label, color = Gb.spec.textMuted)
        }
        val bedText = bedMs?.let {
            val t = Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalTime()
            "Bedtime logged at ${AlarmTimes.clock(t.hour, t.minute, use24)}"
        }
        if (bedText != null) Text(bedText, style = Gb.type.bodyStrong, color = Gb.spec.accent)
        PrimaryButton(if (bedMs == null) "Going to bed" else "Going to bed (update)", onBed, Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Bag(items: List<String>, packed: List<String>, onToggle: (String) -> Unit, onAdd: (String) -> Unit, onRemove: (String) -> Unit) {
    var adding by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    GbCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Overline("Gym bag")
                Text("${packed.count { it in items }} of ${items.size} packed today · shown with workout reminders", style = Gb.type.label, color = Gb.spec.textMuted)
            }
            Text(
                if (editing) "Done" else "Edit", style = Gb.type.bodyStrong, color = Gb.spec.accent,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { editing = !editing }.padding(12.dp),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEach { item ->
                if (editing) ChoiceChip("$item  ✕", false, { onRemove(item) })
                else ChoiceChip(if (item in packed) "✓ $item" else item, item in packed, { onToggle(item) })
            }
        }
        if (editing) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(adding, { adding = it.take(30) }, label = { Text("Add an item") }, singleLine = true, modifier = Modifier.weight(1f))
                SecondaryButton("Add", { onAdd(adding); adding = "" }, Modifier.width(96.dp))
            }
        }
    }
}
