package com.blez.caloriestracker.feature.body.impl.timelapse

import android.content.Intent
import android.os.Build
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.PlayerSurface
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.ProgressBar
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.feature.body.impl.TopBar
import java.io.File

@Composable
internal fun TimelapseScreen(vm: TimelapseViewModel, onBack: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().background(Gb.spec.background)) {
        TopBar("${s.series.label} timelapse", onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val video = s.video
            if (video != null) {
                VideoPlayer(video, Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(20.dp)))
            }
            GbCard {
                Overline("${s.count} photos")
                Text("Each photo shows for", style = Gb.type.body, color = Gb.spec.text)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.25f, 0.4f, 0.7f, 1f).forEach { sec ->
                        ChoiceChip("${sec}s".replace(".0s", "s"), s.secondsPerPhoto == sec, { vm.setSpeed(sec) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip("Date and weight", s.captions, vm::toggleCaptions)
                    ChoiceChip("Auto-align", s.align, vm::toggleAlign)
                }
                Text(
                    "Made on this phone. Nothing is uploaded; the video stays private until you share or save it.",
                    style = Gb.type.label, color = Gb.spec.textMuted,
                )
            }
            s.progress?.let { p ->
                Text("Building… ${(p * 100).toInt()}%", style = Gb.type.bodyStrong, color = Gb.spec.text)
                ProgressBar(p, Gb.spec.accent)
            }
            s.error?.let { Text(it, style = Gb.type.bodyStrong, color = Gb.spec.danger) }
            if (s.savedToMovies) Text("Saved to Movies › Gym Buddy", style = Gb.type.bodyStrong, color = Gb.spec.accent)
        }
        Column(Modifier.padding(16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val video = s.video
            if (video == null) {
                PrimaryButton(if (s.progress != null) "Building…" else "Make video", vm::build, enabled = s.progress == null && s.count >= 2)
            } else {
                PrimaryButton("Share", {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.body", video)
                    val send = Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(Intent.createChooser(send, "Share timelapse").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                })
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !s.savedToMovies) {
                    SecondaryButton("Save to gallery", vm::saveToMovies, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPlayer(file: File, modifier: Modifier) {
    val context = LocalContext.current
    val player = remember(file) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(file.toURI().toString()))
            repeatMode = Player.REPEAT_MODE_ALL
            prepare()
            play()
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    Box(modifier.background(Gb.spec.surfaceHigh)) { PlayerSurface(player, Modifier.fillMaxSize()) }
}
