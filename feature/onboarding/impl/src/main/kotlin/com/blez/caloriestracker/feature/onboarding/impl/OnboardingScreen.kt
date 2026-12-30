package com.blez.caloriestracker.feature.onboarding.impl

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.ui.BuddyMascot
import com.blez.caloriestracker.core.ui.BuddyMood
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.ProgressBar

@Composable
internal fun OnboardingRoute(vm: OnboardingViewModel, onDone: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.done.collect { onDone() } }
    val focus = LocalFocusManager.current
    var lastNav by remember { mutableLongStateOf(0L) }
    // Close the keyboard and ignore repeat taps while the step slides in.
    fun guarded(action: () -> Unit) {
        val now = SystemClock.uptimeMillis()
        if (now - lastNav < 400) return
        lastNav = now
        focus.clearFocus()
        action()
    }
    if (!state.ready) {
        Box(Modifier.fillMaxSize().background(Gb.spec.background))
        return
    }
    BackHandler(enabled = state.index > 0) { guarded(vm::back) }
    val steps = vm.steps
    val step = steps[state.index]
    val isLast = state.index == steps.lastIndex

    Column(Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding().imePadding()) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = state.index > 0, role = Role.Button) { guarded(vm::back) }
                    .semantics { contentDescription = "Previous step" },
                contentAlignment = Alignment.Center,
            ) { if (state.index > 0) Icon(GbIcons.Back, null, tint = Gb.spec.text) }
            ProgressBar((state.index + 1f) / steps.size, Gb.spec.accent, Modifier.weight(1f), 8.dp)
            Text(
                "${state.index + 1}/${steps.size}", style = Gb.type.label, color = Gb.spec.textMuted,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
        AnimatedContent(
            targetState = state.index,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally { it / 4 * dir } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 * dir } + fadeOut())
            },
            label = "step",
            modifier = Modifier.weight(1f),
        ) { idx ->
            val s = steps[idx]
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (idx > 0 && idx < steps.lastIndex) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BuddyMascot(BuddyMood.HAPPY, size = 40.dp)
                        Text(s.buddyLine, style = Gb.type.label, color = Gb.spec.textMuted)
                    }
                }
                Text(s.title, style = Gb.type.headline, color = Gb.spec.text)
                Text(s.why, style = Gb.type.body, color = Gb.spec.textMuted)
                s.Content(state.draft, vm::update)
            }
        }
        Column(Modifier.padding(16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val valid = step.isValid(state.draft)
            PrimaryButton(if (isLast) "Let's go" else if (state.index == 0) "Get started" else "Next", { guarded { vm.next() } }, enabled = valid)
            if (step.skippable && !isLast) {
                Text(
                    "Skip for now", style = Gb.type.bodyStrong, color = Gb.spec.textMuted,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { guarded { vm.next() } }.padding(12.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}
