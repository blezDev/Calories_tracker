package com.blez.caloriestracker.feature.workout.impl.music

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class MusicViewModel @Inject constructor(val controller: MusicController) : ViewModel() {
    private val recheck = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state = recheck.flatMapLatest { controller.observe() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** After coming back from Settings: if access changed, start over. */
    fun onResume() {
        val s = state.value
        if (s == null || (s is MusicState.NeedsAccess) == controller.hasAccess()) recheck.value++
    }
}

/** Compact now-playing bar for the logger and HIIT screens. Hidden until it knows the state. */
@Composable
fun MusicBar(modifier: Modifier = Modifier, vm: MusicViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) { vm.onResume(); onPauseOrDispose { } }
    val context = LocalContext.current
    val shape = RoundedCornerShape(16.dp)
    val base = modifier.fillMaxWidth().clip(shape).background(Gb.spec.surface)

    when (val s = state) {
        null -> Unit
        MusicState.NeedsAccess -> Row(
            base.clickable(role = Role.Button) {
                try {
                    context.startActivity(vm.controller.accessSettingsIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: ActivityNotFoundException) {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ArtBox { Icon(GbIcons.Music, null, tint = Gb.spec.accent, modifier = Modifier.size(22.dp)) }
            Column(Modifier.weight(1f)) {
                Text("Control YouTube Music here", style = Gb.type.bodyStrong, color = Gb.spec.text)
                Text(
                    "Tap, then turn on notification access for Gym Buddy. It's only used for music controls.",
                    style = Gb.type.label, color = Gb.spec.textMuted,
                )
            }
        }
        is MusicState.Idle -> Row(
            base.clickable(enabled = s.ytMusicInstalled, role = Role.Button) { vm.controller.openPlayer() }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ArtBox { Icon(GbIcons.Music, null, tint = Gb.spec.textMuted, modifier = Modifier.size(22.dp)) }
            Text(
                if (s.ytMusicInstalled) "Nothing playing · open YouTube Music" else "Nothing playing",
                style = Gb.type.body, color = Gb.spec.textMuted, modifier = Modifier.weight(1f),
            )
        }
        is MusicState.Playing -> Row(
            base.padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { vm.controller.openPlayer() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ArtBox {
                    if (s.art != null) {
                        Image(s.art.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.size(44.dp))
                    } else {
                        Icon(GbIcons.Music, null, tint = Gb.spec.accent, modifier = Modifier.size(22.dp))
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(s.title, style = Gb.type.bodyStrong, color = Gb.spec.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(s.artist, s.appLabel.takeIf { !s.isYtMusic }).joinToString(" · ").ifBlank { s.appLabel },
                        style = Gb.type.label, color = Gb.spec.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Control(GbIcons.SkipPrevious, "Previous track", vm.controller::previous)
            Control(if (s.isPlaying) GbIcons.Pause else GbIcons.Play, if (s.isPlaying) "Pause" else "Play", vm.controller::playPause, primary = true)
            Control(GbIcons.SkipNext, "Next track", vm.controller::next)
        }
    }
}

@Composable
private fun ArtBox(content: @Composable () -> Unit) {
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Gb.spec.surfaceHigh), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun Control(icon: ImageVector, label: String, onClick: () -> Unit, primary: Boolean = false) {
    Box(
        Modifier.size(44.dp).clip(CircleShape)
            .background(if (primary) Gb.spec.accent else Gb.spec.surface)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (primary) Gb.spec.onAccent else Gb.spec.text, modifier = Modifier.size(20.dp))
    }
}
