package com.blez.caloriestracker.feature.alarms.impl

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.model.AlarmType
import com.blez.caloriestracker.core.model.DismissChallenge
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AlarmEditScreen(vm: AlarmEditViewModel, onBack: () -> Unit) {
    val a by vm.draft.collectAsStateWithLifecycle()
    val use24 by vm.use24.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val ringtone = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = r.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            vm.edit { it.copy(sound = uri?.toString()) }
        }
    }
    val soundName = remember(a.sound) {
        runCatching {
            val uri = a.sound?.let(Uri::parse) ?: return@runCatching "Phone's default alarm"
            RingtoneManager.getRingtone(context, uri)?.getTitle(context)
        }.getOrNull() ?: "Phone's default alarm"
    }

    Column(Modifier.fillMaxSize().background(Gb.spec.background)) {
        Row(Modifier.statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center,
            ) { Icon(GbIcons.Back, null, tint = Gb.spec.text) }
            Text(if (vm.isNew) "New ${a.type.label.lowercase()}" else a.type.label, style = Gb.type.headline, color = Gb.spec.text, modifier = Modifier.padding(start = 8.dp).weight(1f))
            if (!vm.isNew) {
                Text(
                    "Delete", style = Gb.type.bodyStrong, color = Color(0xFFFF6B6B),
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { vm.delete(onBack) }.padding(12.dp),
                )
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GbCard {
                key(use24) {
                    val picker = rememberTimePickerState(a.hour, a.minute, is24Hour = use24)
                    LaunchedEffect(picker.hour, picker.minute) { vm.edit { it.copy(hour = picker.hour, minute = picker.minute) } }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TimeInput(picker)
                    }
                }
                OutlinedTextField(a.label, { v -> vm.edit { it.copy(label = v.take(40)) } }, label = { Text("Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            GbCard {
                Overline("Repeat")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { i, d ->
                        val day = i + 1
                        ChoiceChip(d, day in a.days, { vm.edit { it.copy(days = if (day in it.days) it.days - day else it.days + day) } },
                            Modifier.semantics { contentDescription = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")[i] })
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChoiceChip("Once", a.days.isEmpty(), { vm.edit { it.copy(days = emptySet()) } })
                    ChoiceChip("Weekdays", a.days == (1..5).toSet(), { vm.edit { it.copy(days = (1..5).toSet()) } })
                    ChoiceChip("Every day", a.days.size == 7, { vm.edit { it.copy(days = (1..7).toSet()) } })
                }
            }
            if (a.type == AlarmType.WAKE) {
                GbCard {
                    Overline("Ringing")
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) {
                            ringtone.launch(
                                Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, a.sound?.let(Uri::parse)),
                            )
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Sound", style = Gb.type.bodyStrong, color = Gb.spec.text)
                            Text(soundName, style = Gb.type.label, color = Gb.spec.textMuted)
                        }
                        Text("Change", style = Gb.type.bodyStrong, color = Gb.spec.accent)
                    }
                    Toggle("Gentle start", "Volume rises over 30 seconds", a.gentle) { v -> vm.edit { it.copy(gentle = v) } }
                    Toggle("Vibrate", null, a.vibrate) { v -> vm.edit { it.copy(vibrate = v) } }
                    Text("Snooze", style = Gb.type.bodyStrong, color = Gb.spec.text)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10, 15).forEach { m -> ChoiceChip("$m min", a.snoozeMinutes == m, { vm.edit { it.copy(snoozeMinutes = m) } }) }
                    }
                }
                GbCard {
                    Overline("To turn it off")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DismissChallenge.entries.forEach { c -> ChoiceChip(c.label, a.challenge == c, { vm.edit { it.copy(challenge = c) } }) }
                    }
                    Text("A challenge makes sure you're actually awake.", style = Gb.type.label, color = Gb.spec.textMuted)
                    Toggle("Morning briefing", "Buddy reads your day: sleep, targets, workout, pantry", a.briefing) { v -> vm.edit { it.copy(briefing = v) } }
                }
            } else {
                Text(
                    if (a.type == AlarmType.WORKOUT) "A notification with your gym bag list. Edit the list on the Alarms screen."
                    else "A notification with the calories you have left today.",
                    style = Gb.type.label, color = Gb.spec.textMuted,
                )
            }
        }
        PrimaryButton("Save", { vm.save(onBack) }, Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp))
    }
}

@Composable
private fun Toggle(title: String, sub: String?, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Gb.type.bodyStrong, color = Gb.spec.text)
            sub?.let { Text(it, style = Gb.type.label, color = Gb.spec.textMuted) }
        }
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedThumbColor = Gb.spec.background, checkedTrackColor = Gb.spec.accent),
            modifier = Modifier.semantics { contentDescription = title })
    }
}
