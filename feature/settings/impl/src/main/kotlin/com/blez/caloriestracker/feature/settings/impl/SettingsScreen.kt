package com.blez.caloriestracker.feature.settings.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.model.HapticIntensity
import com.blez.caloriestracker.core.model.UnitSystem
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.litres

@Composable
internal fun SettingsRoute(
    vm: SettingsViewModel,
    onBack: () -> Unit,
    onWater: () -> Unit,
    onUpdates: () -> Unit,
    onRedoSetup: () -> Unit,
    onSmart: () -> Unit = {},
    onAlarms: () -> Unit = {},
    onThemes: () -> Unit = {},
    onProgress: () -> Unit = {},
    onVoice: () -> Unit = {},
    onOpen: (Any) -> Unit = {},
) {
    val s by vm.state.collectAsStateWithLifecycle()
    var logoutOpen by remember { mutableStateOf(false) }
    val backupMsg by vm.backupMessage.collectAsStateWithLifecycle()
    val restoreReady by vm.restoreReady.collectAsStateWithLifecycle()
    val csvLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip")) { uri -> uri?.let(vm::exportCsv) }
    val pdfLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/pdf")) { uri -> uri?.let(vm::exportPdf) }
    var undoAsk by remember { mutableStateOf<String?>(null) }
    var clearAsk by remember { mutableStateOf(false) }
    var plateauPreview by remember { mutableStateOf<com.blez.caloriestracker.core.domain.usecase.PlateauCard?>(null) }
    var plateauNone by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    undoAsk?.let { what ->
        AlertDialog(
            onDismissRequest = { undoAsk = null },
            title = { Text("Undo last log?") },
            text = { Text(if (what.isEmpty()) "Nothing logged today." else "Removes $what.") },
            confirmButton = { if (what.isNotEmpty()) TextButton({ vm.undoLast(); undoAsk = null }) { Text("Undo") } else TextButton({ undoAsk = null }) { Text("OK") } },
            dismissButton = { if (what.isNotEmpty()) TextButton({ undoAsk = null }) { Text("Cancel") } },
        )
    }
    if (clearAsk) {
        AlertDialog(
            onDismissRequest = { clearAsk = false },
            title = { Text("Delete today's entries?") },
            text = { Text("Removes every meal and glass of water logged today. Workouts stay (delete them in History). This can't be undone.") },
            confirmButton = { TextButton({ vm.clearToday(); clearAsk = false }) { Text("Delete", color = Gb.spec.danger) } },
            dismissButton = { TextButton({ clearAsk = false }) { Text("Cancel") } },
        )
    }
    plateauPreview?.let { c ->
        AlertDialog(
            onDismissRequest = { plateauPreview = null },
            title = { Text("Plateau card preview") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Made-up history: flat weight for 3 weeks, big weekends, patchy logging. Nothing is saved.", style = Gb.type.label, color = Gb.spec.textMuted)
                    com.blez.caloriestracker.core.ui.InsightCard(
                        overline = "Plateau check", headline = c.result.headline, body = c.explanation, byBuddy = c.smart,
                        actionLabel = c.result.action?.label, onAction = {}, onDismiss = { plateauPreview = null },
                    )
                    c.result.causes.forEach { Text("• ${it.text}", style = Gb.type.label, color = Gb.spec.text) }
                }
            },
            confirmButton = { TextButton({ plateauPreview = null }) { Text("Close") } },
        )
    }
    if (plateauNone) {
        AlertDialog(onDismissRequest = { plateauNone = false }, title = { Text("No plateau found") }, text = { Text("The sample history didn't trigger the check.") }, confirmButton = { TextButton({ plateauNone = false }) { Text("OK") } })
    }
    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip")) { uri -> uri?.let(vm::exportBackup) }
    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::importBackup) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    backupMsg?.let { m ->
        AlertDialog(
            onDismissRequest = { if (!m.endsWith("…")) vm.backupMessage.value = null },
            title = { Text("Backup") },
            text = { Text(m) },
            confirmButton = { if (!m.endsWith("…")) TextButton({ vm.backupMessage.value = null }) { Text("OK") } },
        )
    }
    if (restoreReady) AlertDialog(
        onDismissRequest = {},
        title = { Text("Restore backup?") },
        text = { Text("Backup from ${vm.restoreDate} is checked and ready. Gym Buddy restarts and replaces everything on this phone with it.") },
        confirmButton = { TextButton({ restartApp(ctx) }) { Text("Restart & restore") } },
        dismissButton = { TextButton({ vm.restoreReady.value = false }) { Text("Later") } },
    )
    if (logoutOpen) {
        val context = androidx.compose.ui.platform.LocalContext.current
        AlertDialog(
            onDismissRequest = { logoutOpen = false },
            title = { Text("Log out?") },
            text = {
                Text(
                    "Gym Buddy has no online account: everything lives on this phone.\n\n" +
                        "Keep my history: go back to onboarding; your logs, workouts and photos stay.\n\n" +
                        "Erase everything: delete all data on this phone (logs, photos, face scans, settings and the downloaded AI model) and start fresh. Gym Buddy restarts at onboarding. This can't be undone.",
                )
            },
            confirmButton = {
                TextButton({
                    logoutOpen = false
                    // clearApplicationUserData() force-stops the app (looks like a crash), so erase by hand and relaunch.
                    eraseAndRestart(context)
                }) { Text("Erase everything", color = androidx.compose.ui.graphics.Color(0xFFFF6B6B)) }
            },
            dismissButton = {
                Row {
                    TextButton({ logoutOpen = false }) { Text("Cancel") }
                    TextButton({ logoutOpen = false; vm.redoSetup(onRedoSetup) }) { Text("Keep my history") }
                }
            },
        )
    }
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
                Text("Settings", style = Gb.type.headline, color = Gb.spec.text)
            }
        }
        s.targets?.let { t ->
            item {
                GbCard {
                    Overline("Your daily targets")
                    Text("${t.kcal} kcal · ${t.proteinG} g protein · ${litres(t.waterMl)} L water", style = Gb.type.bodyStrong, color = Gb.spec.text)
                    s.goal?.let { g -> Text("${g.type.label} → ${g.targetWeightKg} kg at ${g.weeklyRateKg} kg/week · maintenance ≈ ${t.tdee} kcal", style = Gb.type.label, color = Gb.spec.textMuted) }
                    if (t.clamped) Text("Your chosen rate was eased to stay within safe limits.", style = Gb.type.label, color = Gb.spec.warning)
                }
            }
        }
        item {
            GbCard {
                Overline("Nutrition")
                ToggleRow("Protein-first mode", "Protein becomes the main ring; calories become a bar.", s.settings.proteinFirst) { on -> vm.update { it.copy(proteinFirst = on) } }
                Text("Units", style = Gb.type.body, color = Gb.spec.text)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip("kg / cm", s.settings.unitSystem == UnitSystem.METRIC, { vm.update { it.copy(unitSystem = UnitSystem.METRIC) } })
                    ChoiceChip("lb / ft", s.settings.unitSystem == UnitSystem.IMPERIAL, { vm.update { it.copy(unitSystem = UnitSystem.IMPERIAL) } })
                }
                NavRow(GbIcons.Calendar, "Calorie cycling & festival days",
                    (if (s.settings.calorieCycling) "Cycling on" else "Cycling off") + " · ${s.settings.festivals.size} planned day${if (s.settings.festivals.size == 1) "" else "s"}",
                    { onOpen(com.blez.caloriestracker.feature.extras.api.PlanAheadRoute) })
                NavRow(GbIcons.Check, "Supplements", s.settings.supplements?.let { "${it.size} set up" } ?: "Not set up", { onOpen(com.blez.caloriestracker.feature.extras.api.SupplementsRoute) })
            }
        }
        item {
            GbCard {
                Overline("Feel")
                Text("Haptics", style = Gb.type.body, color = Gb.spec.text)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HapticIntensity.entries.forEach { h ->
                        ChoiceChip(h.name.lowercase().replaceFirstChar { it.uppercase() }, s.settings.hapticIntensity == h, { vm.update { it.copy(hapticIntensity = h) } })
                    }
                }
            }
        }
        item {
            GbCard {
                Overline("Voice")
                ToggleRow("Voice input", "Mic buttons to log food, water and sets, and ask Buddy. Audio is never stored.", s.settings.voiceEnabled) { on -> vm.update { it.copy(voiceEnabled = on) } }
                Text("Gym voice coach", style = Gb.type.body, color = Gb.spec.text)
                Text(
                    when (s.settings.coachVoice) {
                        com.blez.caloriestracker.core.model.CoachVoice.OFF -> "Silent workouts."
                        com.blez.caloriestracker.core.model.CoachVoice.MINIMAL -> "Rest countdown and what's next."
                        com.blez.caloriestracker.core.model.CoachVoice.FULL -> "Adds weights and reps, PRs, superset switches and a recap."
                    },
                    style = Gb.type.label, color = Gb.spec.textMuted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.blez.caloriestracker.core.model.CoachVoice.entries.forEach { m ->
                        ChoiceChip(m.label, s.settings.coachVoice == m, { vm.update { it.copy(coachVoice = m) } })
                    }
                }
                NavRow(GbIcons.Speaker, "Buddy's voice", "Choose a voice, speed and pitch · ${"%.1f".format(s.settings.speechRate)}×", onVoice)
            }
        }
        item {
            GbCard {
                Overline("Look & progress")
                NavRow(GbIcons.Palette, "Themes", "Theme: " + s.settings.themeId.removePrefix("user:").replaceFirstChar { it.uppercase() } + " · studio, import & export", onThemes)
                NavRow(GbIcons.Trophy, "Progress", "Level, streak, badges, cards and your year", onProgress)
                ToggleRow("Weekly report card", "Sunday 7 PM: your grade and tips for next week.", s.settings.weeklyReport) { on -> vm.update { it.copy(weeklyReport = on) } }
            }
        }
        item {
            GbCard {
                Overline("Backup")
                Text("Saves logs, workouts, photos, face scans, settings and themes to one file. AI models aren't included (re-download them).", style = Gb.type.label, color = Gb.spec.textMuted)
                NavRow(GbIcons.Upload, "Export backup", "Save a .gbbackup file", { exportLauncher.launch("gymbuddy-" + java.time.LocalDate.now() + ".gbbackup") })
                NavRow(GbIcons.Download, "Import backup", "Replaces what's on this phone", { importLauncher.launch(arrayOf("*/*")) })
            }
        }
        item {
            GbCard {
                Overline("Export")
                NavRow(GbIcons.Upload, "Export CSV", "Meals, workouts, weight and water for a spreadsheet", { csvLauncher.launch("gymbuddy-" + java.time.LocalDate.now() + "-csv.zip") })
                NavRow(GbIcons.Calendar, "Trainer summary (PDF)", "Last 30 days on one page", { pdfLauncher.launch("gymbuddy-summary-" + java.time.LocalDate.now() + ".pdf") })
            }
        }
        item {
            GbCard {
                Overline("Smart reminders")
                val ctx = androidx.compose.ui.platform.LocalContext.current
                val notifOn = remember(s.settings) { androidx.core.app.NotificationManagerCompat.from(ctx).areNotificationsEnabled() }
                if (!notifOn) {
                    Text(
                        "Notifications are off for Gym Buddy, so reminders can't show. Tap to turn them on.",
                        style = Gb.type.label, color = Gb.spec.warning,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                            ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                        }.padding(vertical = 6.dp),
                    )
                }
                ToggleRow("Tomorrow's workout", "At ${s.settings.overloadReminderHour}:00 the evening before a training day: your targets, like \"Bench 62.5 kg × 8 (up 2.5 kg)\".", s.settings.overloadReminder) { on -> vm.update { it.copy(overloadReminder = on) } }
                if (s.settings.overloadReminder) {
                    Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(18, 19, 20, 21, 22).forEach { h ->
                            com.blez.caloriestracker.core.ui.ChoiceChip("$h:00", s.settings.overloadReminderHour == h, { vm.update { it.copy(overloadReminderHour = h) } })
                        }
                    }
                }
                ToggleRow("Fasting window", "Tells you when a fast reaches its target. Meal reminders stay quiet while you fast.", s.settings.fastWindowAlerts) { on -> vm.update { it.copy(fastWindowAlerts = on) } }
            }
        }
        item {
            GbCard {
                Overline("Fix mistakes")
                NavRow(GbIcons.Undo, "Undo last log", "Removes today's most recent meal or glass", { scope.launch { undoAsk = vm.lastLog() ?: "" }; Unit })
                NavRow(GbIcons.Trash, "Delete today's entries", "Meals and water logged today", { clearAsk = true })
                if (vm.appInfo.isDebug) {
                    NavRow(GbIcons.Sparkle, "Preview plateau card", "Debug: runs the check on made-up history", { val c = vm.plateauSample(); if (c == null) plateauNone = true else plateauPreview = c })
                }
            }
        }
        item {
            GbCard {
                Overline("App")
                NavRow(GbIcons.Bell, "Drink-water reminder", if (s.settings.waterReminder.enabled) "Every ${s.settings.waterReminder.intervalMinutes} min" else "Off", onWater)
                NavRow(GbIcons.Clock, "Alarms & reminders", "Wake-up, workout, meals, sleep", onAlarms)
                NavRow(GbIcons.Heart, "Health Connect", if (s.settings.healthConnect) "Sync on" else "Steps, sleep, weight and workouts · off", { onOpen(com.blez.caloriestracker.feature.extras.api.HealthConnectRoute) })
                NavRow(GbIcons.Sparkle, "Smart suggestions", if (s.settings.smartEnabled) "On-device AI is on" else "On-device AI · off", onSmart)
                NavRow(GbIcons.Update, "Check for updates", "v${vm.appInfo.versionName}", onUpdates)
                ToggleRow("Check for updates on start", "At most once a day, from GitHub Releases.", s.settings.autoCheckUpdates) { on -> vm.update { it.copy(autoCheckUpdates = on) } }
                NavRow(GbIcons.Undo, "Redo setup", "Change your details, goal and rate", { vm.redoSetup(onRedoSetup) })
                NavRow(GbIcons.Trash, "Log out", "Start over from onboarding", { logoutOpen = true })
            }
        }
        item {
            Text(
                "Gym Buddy gives general fitness guidance, not medical advice. Fonts: Inter and Space Grotesk (SIL Open Font License).",
                style = Gb.type.label, color = Gb.spec.textMuted,
            )
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Gb.type.bodyStrong, color = Gb.spec.text)
            Text(subtitle, style = Gb.type.label, color = Gb.spec.textMuted)
        }
        Switch(
            checked, onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Gb.spec.accent, checkedThumbColor = Gb.spec.onAccent),
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}

@Composable
private fun NavRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, tint = Gb.spec.accent)
        Column(Modifier.weight(1f)) {
            Text(title, style = Gb.type.bodyStrong, color = Gb.spec.text)
            Text(subtitle, style = Gb.type.label, color = Gb.spec.textMuted)
        }
    }
}

/** Deletes every local file (databases, DataStore, photos, models, caches) and restarts at onboarding. */
private fun eraseAndRestart(context: android.content.Context) {
    val app = context.applicationContext
    // Stop pending alarms/reminders pointing at data that's about to vanish.
    runCatching { androidx.core.app.NotificationManagerCompat.from(app).cancelAll() }
    app.databaseList().forEach { runCatching { app.deleteDatabase(it) } }
    listOfNotNull(app.filesDir, app.cacheDir, app.noBackupFilesDir, java.io.File(app.applicationInfo.dataDir, "shared_prefs"))
        .forEach { dir -> dir.listFiles()?.forEach { runCatching { it.deleteRecursively() } } }
    app.externalCacheDir?.deleteRecursively()
    app.getExternalFilesDir(null)?.deleteRecursively()
    val launch = app.packageManager.getLaunchIntentForPackage(app.packageName)
        ?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
    if (launch != null) app.startActivity(launch)
    // A fresh process so no in-memory Room/DataStore copy survives the wipe.
    Runtime.getRuntime().exit(0)
}

/** Relaunches in a fresh process (a staged restore is applied on start). If "Later", it applies on the next launch. */
private fun restartApp(context: android.content.Context) {
    val app = context.applicationContext
    app.packageManager.getLaunchIntentForPackage(app.packageName)
        ?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        ?.let(app::startActivity)
    Runtime.getRuntime().exit(0)
}
