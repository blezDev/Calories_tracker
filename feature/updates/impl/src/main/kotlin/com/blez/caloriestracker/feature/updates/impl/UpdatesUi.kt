package com.blez.caloriestracker.feature.updates.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.navigation.AppOverlay
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.ProgressBar
import javax.inject.Inject

/** Checks once on start and pops a dialog only when a newer release exists. */
internal class UpdateOverlay @Inject constructor() : AppOverlay {
    @Composable
    override fun Content() {
        val vm: UpdatesViewModel = hiltViewModel(key = "update-overlay")
        val state by vm.state.collectAsStateWithLifecycle()
        LaunchedEffect(Unit) { vm.checkOnStart() }
        when (val s = state) {
            is UpdateState.Available -> AlertDialog(
                onDismissRequest = vm::dismiss,
                title = { Text("Update ${s.release.tag} is ready") },
                text = { Text(s.release.notes.take(400).ifBlank { "A new version of Gym Buddy is available." }) },
                confirmButton = { TextButton(onClick = { vm.download(s.release) }) { Text("Update") } },
                dismissButton = { TextButton(onClick = vm::dismiss) { Text("Later") } },
            )
            is UpdateState.Downloading -> AlertDialog(
                onDismissRequest = {},
                title = { Text("Downloading ${s.release.tag}") },
                text = { ProgressBar(s.progress, Gb.spec.accent, height = 8.dp) },
                confirmButton = {},
            )
            else -> Unit
        }
    }
}

@Composable
internal fun UpdatesScreen(vm: UpdatesViewModel, onBack: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onBack)
                    .semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center,
            ) { Icon(GbIcons.Back, null, tint = Gb.spec.text) }
            Text("App updates", style = Gb.type.headline, color = Gb.spec.text)
        }
        GbCard {
            Text("Installed: v${vm.appInfo.versionName}", style = Gb.type.bodyStrong, color = Gb.spec.text)
            Text("Updates come from github.com/${vm.appInfo.githubRepo} releases and are checked against their SHA-256 before installing.", style = Gb.type.label, color = Gb.spec.textMuted)
            when (val s = state) {
                UpdateState.Idle -> PrimaryButton("Check for updates", vm::checkNow)
                UpdateState.Checking -> Text("Checking…", style = Gb.type.body, color = Gb.spec.textMuted)
                UpdateState.UpToDate -> {
                    Text("You're on the latest version.", style = Gb.type.body, color = Gb.spec.accent)
                    PrimaryButton("Check again", vm::checkNow)
                }
                is UpdateState.Available -> {
                    Text("${s.release.name} is available", style = Gb.type.bodyStrong, color = Gb.spec.text)
                    if (s.release.notes.isNotBlank()) Text(s.release.notes, style = Gb.type.label, color = Gb.spec.textMuted)
                    PrimaryButton("Download and install", { vm.download(s.release) })
                }
                is UpdateState.Downloading -> {
                    Text("Downloading… ${(s.progress * 100).toInt()}%", style = Gb.type.body, color = Gb.spec.text)
                    ProgressBar(s.progress, Gb.spec.accent, Modifier.fillMaxWidth(), 8.dp)
                }
                is UpdateState.ReadyToInstall -> PrimaryButton("Install ${s.release.tag}", { vm.install(s.file) })
                is UpdateState.Failed -> {
                    Text(s.message, style = Gb.type.body, color = Gb.spec.warning)
                    PrimaryButton("Try again", vm::checkNow)
                }
            }
        }
    }
}
