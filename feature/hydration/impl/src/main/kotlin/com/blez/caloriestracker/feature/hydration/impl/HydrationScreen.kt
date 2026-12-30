package com.blez.caloriestracker.feature.hydration.impl

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.ProgressRing
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.core.ui.Stepper
import com.blez.caloriestracker.core.ui.litres

@Composable
internal fun HydrationRoute(viewModel: HydrationViewModel, onBack: () -> Unit) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LazyColumn(
        Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onBack)
                        .semantics { contentDescription = "Back" },
                    contentAlignment = Alignment.Center,
                ) { Icon(GbIcons.Back, null, tint = Gb.spec.text) }
                Text("Water", style = Gb.type.headline, color = Gb.spec.text)
            }
        }
        item {
            GbCard {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    ProgressRing(
                        fraction = s.consumedMl / s.targetMl.toFloat(),
                        centerValue = "${litres(s.consumedMl)} L",
                        centerLabel = "of ${litres(s.targetMl)} L",
                        description = "${s.consumedMl} of ${s.targetMl} millilitres",
                        size = 180.dp, stroke = 16.dp, color = Gb.spec.water,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(150, 250, 500).forEach { ml ->
                        Box(
                            Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(14.dp)).background(Gb.spec.water)
                                .clickable(role = Role.Button) { viewModel.add(ml) }
                                .semantics { contentDescription = "Add $ml millilitres" },
                            contentAlignment = Alignment.Center,
                        ) { Text("+$ml ml", style = Gb.type.bodyStrong, color = Gb.spec.background) }
                    }
                }
                if (s.glasses > 0) SecondaryButton("Undo last", onClick = viewModel::undo, modifier = Modifier.fillMaxWidth())
            }
        }
        item {
            GbCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Overline("Drink-water reminder", Gb.spec.water)
                        Text(
                            if (s.reminder.enabled) "Every ${s.reminder.intervalMinutes} min, ${hm(s.reminder.startMinute)}–${hm(s.reminder.endMinute)}" else "Off",
                            style = Gb.type.bodyStrong, color = Gb.spec.text,
                        )
                    }
                    Switch(
                        checked = s.reminder.enabled,
                        onCheckedChange = { on -> viewModel.updateReminder { it.copy(enabled = on) } },
                        colors = SwitchDefaults.colors(checkedTrackColor = Gb.spec.water, checkedThumbColor = Gb.spec.background),
                        modifier = Modifier.semantics { contentDescription = "Drink-water reminder" },
                    )
                }
                if (s.reminder.enabled) {
                    Text("Remind me every", style = Gb.type.label, color = Gb.spec.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(30, 60, 90, 120, 180).forEach { m ->
                            ChoiceChip(if (m < 60) "${m}m" else "${m / 60.0}h".replace(".0h", "h"), s.reminder.intervalMinutes == m, {
                                viewModel.updateReminder { it.copy(intervalMinutes = m) }
                            })
                        }
                    }
                    TimeRow("Start", s.reminder.startMinute) { d -> viewModel.updateReminder { it.copy(startMinute = (it.startMinute + d).coerceIn(0, it.endMinute - 60)) } }
                    TimeRow("End", s.reminder.endMinute) { d -> viewModel.updateReminder { it.copy(endMinute = (it.endMinute + d).coerceIn(it.startMinute + 60, 24 * 60 - 1)) } }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Glass size", style = Gb.type.body, color = Gb.spec.text, modifier = Modifier.weight(1f))
                        Stepper("${s.reminder.glassMl} ml", { viewModel.updateReminder { it.copy(glassMl = (it.glassMl - 50).coerceAtLeast(100)) } },
                            { viewModel.updateReminder { it.copy(glassMl = (it.glassMl + 50).coerceAtMost(1000)) } })
                    }
                    Text(
                        "Skips a reminder if you logged water in the last 30 min or you're on track. Comes sooner when you fall behind.",
                        style = Gb.type.label, color = Gb.spec.textMuted,
                    )
                    if (!s.exactAlarmsAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        SecondaryButton("Allow exact alarms for on-time reminders", onClick = {
                            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).setData(android.net.Uri.parse("package:${context.packageName}")))
                        }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeRow(label: String, minute: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Gb.type.body, color = Gb.spec.text, modifier = Modifier.weight(1f))
        Stepper(hm(minute), { onChange(-30) }, { onChange(30) })
    }
}

internal fun hm(minute: Int) = "%02d:%02d".format(minute / 60, minute % 60)
