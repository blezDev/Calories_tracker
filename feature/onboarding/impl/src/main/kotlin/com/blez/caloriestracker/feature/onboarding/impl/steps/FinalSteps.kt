package com.blez.caloriestracker.feature.onboarding.impl.steps

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.domain.calc.TargetCalculator
import com.blez.caloriestracker.core.ui.BuddyMascot
import com.blez.caloriestracker.core.ui.BuddyMood
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.core.ui.litres
import com.blez.caloriestracker.feature.onboarding.impl.DraftUpdate
import com.blez.caloriestracker.feature.onboarding.impl.OnboardingDraft
import com.blez.caloriestracker.feature.onboarding.impl.OnboardingStep
import javax.inject.Inject

internal class PermissionsStep @Inject constructor() : OnboardingStep {
    override val id = "permissions"
    override val order = 90
    override val title = "Let me nudge you"
    override val why = "Each one is optional and can be changed later in Settings."
    override val buddyLine = "OnePlus phones are strict with background apps — this keeps reminders on time."
    override val skippable = true

    @SuppressLint("BatteryLife")
    @Composable
    override fun Content(draft: OnboardingDraft, update: DraftUpdate) {
        val context = LocalContext.current
        var refresh by remember { mutableIntStateOf(0) }
        LifecycleResumeEffect(Unit) { refresh++; onPauseOrDispose {} }
        val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
        val r = refresh
        val notifOk = remember(r) { notificationsGranted(context) }
        val exactOk = remember(r) { exactAlarmsAllowed(context) }
        val batteryOk = remember(r) { ignoringBattery(context) }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PermissionCard("Notifications", "Water reminders and, later, workout and alarm alerts.", notifOk) {
                if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            PermissionCard("Exact alarms", "So a reminder rings at 10:00, not 'sometime around 10'.", exactOk) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                }
            }
            PermissionCard("Run in background", "Stops the battery saver from killing reminders.", batteryOk) {
                context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")))
            }
            Note("On OxygenOS also open Settings › Apps › Gym Buddy › Battery and choose \"Allow background activity\", and turn on Auto-launch. Lock Gym Buddy in Recents (swipe down on its card) for best results.")
        }
    }

    private fun notificationsGranted(c: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun exactAlarmsAllowed(c: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun ignoringBattery(c: Context) = c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
}

@Composable
private fun PermissionCard(title: String, reason: String, granted: Boolean, onAllow: () -> Unit) {
    GbCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = Gb.type.bodyStrong, color = Gb.spec.text)
                Text(reason, style = Gb.type.label, color = Gb.spec.textMuted)
            }
            if (granted) Icon(GbIcons.Check, "Allowed", tint = Gb.spec.accent)
        }
        if (!granted) SecondaryButton("Allow", onAllow, Modifier.fillMaxWidth())
    }
}

internal class SummaryStep @Inject constructor() : OnboardingStep {
    override val id = "summary"
    override val order = 110
    override val title = "Your plan"
    override val why = "You can change any of this later in Settings."
    override val buddyLine = "Let's go!"

    @Composable
    override fun Content(draft: OnboardingDraft, update: DraftUpdate) {
        val t = TargetCalculator.targets(draft.profile(), draft.goal(), draft.proteinFirst)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BuddyMascot(BuddyMood.CHEER, size = 100.dp)
            GbCard {
                Overline("Every day")
                Line("Calories", "${t.kcal} kcal")
                Line("Protein", "${t.proteinG} g")
                Line("Carbs · Fat", "${t.carbsG} g · ${t.fatG} g")
                Line("Water", "${litres(t.waterMl)} L")
                Text("Maintenance is about ${t.tdee} kcal.", style = Gb.type.label, color = Gb.spec.textMuted)
                if (t.clamped) Text("I eased your pace to keep you above a safe minimum.", style = Gb.type.label, color = Gb.spec.warning)
            }
            Note("First quest: log your next meal with the thali builder and drink a glass of water. 💪")
        }
    }

    @Composable
    private fun Line(label: String, value: String) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, style = Gb.type.body, color = Gb.spec.textMuted, modifier = Modifier.weight(1f))
            Text(value, style = Gb.type.number, color = Gb.spec.text)
        }
    }
}

