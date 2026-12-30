package com.blez.caloriestracker.feature.alarms.impl.ring

import android.app.KeyguardManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GymBuddyTheme
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.Alarm
import com.blez.caloriestracker.core.model.AlarmType
import com.blez.caloriestracker.core.ui.BuddyMood
import com.blez.caloriestracker.core.model.CoachVoice
import com.blez.caloriestracker.core.model.DismissChallenge
import com.blez.caloriestracker.core.ui.BuddyMascot
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.core.voice.VoiceOutput
import com.blez.caloriestracker.feature.alarms.impl.MorningBriefing
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope
import java.time.LocalTime
import javax.inject.Inject
import kotlin.random.Random

/** Shown over the lock screen while an alarm rings. */
@AndroidEntryPoint
class RingActivity : ComponentActivity() {
    @Inject lateinit var briefing: MorningBriefing
    @Inject lateinit var voice: VoiceOutput
    @Inject lateinit var users: UserRepository
    @Inject lateinit var haptics: HapticEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) { setShowWhenLocked(true); setTurnScreenOn(true) }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val alarm = AlarmRingService.ringing.value
        if (alarm == null) { finish(); return }
        setContent {
            GymBuddyTheme {
                RingScreen(
                    alarm,
                    onSnooze = {
                        startService(AlarmRingService.command(this, AlarmRingService.ACTION_SNOOZE))
                        finish()
                    },
                    onDismiss = { dismissed(alarm) },
                    onOpen = {
                        getSystemService(KeyguardManager::class.java).requestDismissKeyguard(this, null)
                        packageManager.getLaunchIntentForPackage(packageName)?.let { startActivity(it) }
                        finish()
                    },
                    onDone = { voice.stop(); finish() },
                    haptic = { haptics.play(it) },
                )
            }
        }
    }

    private var briefingText by mutableStateOf<String?>(null)

    private fun dismissed(a: Alarm) {
        startService(AlarmRingService.command(this, AlarmRingService.ACTION_DISMISS))
        if (a.type != AlarmType.WAKE) { finish(); return }
        lifecycleScope.launch {
            val text = briefing.onWake()
            if (!a.briefing) { finish(); return@launch }
            briefingText = text
            voice.speak(text)
        }
    }

    @Composable
    private fun RingScreen(
        a: Alarm,
        onSnooze: () -> Unit,
        onDismiss: () -> Unit,
        onOpen: () -> Unit,
        onDone: () -> Unit,
        haptic: (HapticEvent) -> Unit,
    ) {
        var now by remember { mutableStateOf(LocalTime.now()) }
        LaunchedEffect(Unit) { while (true) { now = LocalTime.now(); delay(1_000) } }
        var dismissedState by remember { mutableStateOf(false) }
        val text = briefingText
        Column(
            Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding().navigationBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    BuddyMascot(if (dismissedState) BuddyMood.HAPPY else BuddyMood.SLEEPY, size = 120.dp)
                    Text("%d:%02d".format(if (now.hour % 12 == 0) 12 else now.hour % 12, now.minute), fontSize = 80.sp, color = Gb.spec.text, style = Gb.type.headline)
                    Text(a.label.ifBlank { a.type.label }, style = Gb.type.title, color = Gb.spec.textMuted)
                    if (text != null) {
                        GbCard {
                            Text("Morning briefing", style = Gb.type.bodyStrong, color = Gb.spec.accent)
                            Text(text, style = Gb.type.body, color = Gb.spec.text)
                        }
                    }
                }
            }
            when {
                text != null -> {
                    PrimaryButton("Open Gym Buddy", onOpen, Modifier.fillMaxWidth())
                    SecondaryButton("Done", onDone, Modifier.fillMaxWidth())
                }
                dismissedState -> Text("Good morning!", style = Gb.type.title, color = Gb.spec.text)
                else -> {
                    var cleared by remember { mutableStateOf(a.challenge == DismissChallenge.NONE) }
                    if (!cleared) Challenge(a.challenge, onCleared = { cleared = true; haptic(HapticEvent.SUCCESS) }, haptic = haptic)
                    PrimaryButton(if (cleared) "Dismiss" else "Finish the challenge to dismiss", { dismissedState = true; onDismiss() }, Modifier.fillMaxWidth(), enabled = cleared)
                    SecondaryButton("Snooze ${a.snoozeMinutes} min", onSnooze, Modifier.fillMaxWidth())
                }
            }
        }
    }

    @Composable
    private fun Challenge(c: DismissChallenge, onCleared: () -> Unit, haptic: (HapticEvent) -> Unit) {
        when (c) {
            DismissChallenge.SQUATS -> {
                var n by remember { mutableIntStateOf(0) }
                GbCard {
                    Text("Do 10 squats", style = Gb.type.title, color = Gb.spec.text)
                    Text("Tap after each one. $n of 10", style = Gb.type.body, color = Gb.spec.textMuted)
                    PrimaryButton("Squat done", { n++; haptic(HapticEvent.TICK); if (n >= 10) onCleared() }, Modifier.fillMaxWidth())
                }
            }
            DismissChallenge.MATH -> {
                val problems = remember { List(3) { Random.nextInt(11, 49) to Random.nextInt(6, 39) } }
                var i by remember { mutableIntStateOf(0) }
                var answer by remember { mutableStateOf("") }
                val (x, y) = problems[i.coerceAtMost(2)]
                GbCard {
                    Text("Sum ${i + 1} of 3", style = Gb.type.label, color = Gb.spec.textMuted)
                    Text("$x + $y = ?", style = Gb.type.headline, color = Gb.spec.text, textAlign = TextAlign.Center)
                    OutlinedTextField(
                        answer, { v ->
                            answer = v.filter(Char::isDigit).take(3)
                            if (answer.toIntOrNull() == x + y) {
                                haptic(HapticEvent.TICK); answer = ""
                                if (i == 2) onCleared() else i++
                            }
                        },
                        label = { Text("Answer") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            DismissChallenge.NONE -> Unit
        }
    }
}
