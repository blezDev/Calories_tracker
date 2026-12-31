package com.blez.caloriestracker.feature.workout.impl

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.PlayerSurface
import coil3.compose.AsyncImage
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.model.Exercise
import java.net.URLEncoder

fun googleImageSearch(name: String): Uri =
    Uri.parse("https://www.google.com/search?tbm=isch&q=" + URLEncoder.encode("$name gym exercise", "UTF-8"))

/** Exercise picture, or a muscle-group placeholder with a "Search on Google" link when there's none or it fails. */
@Composable
fun ExerciseImage(exercise: Exercise, modifier: Modifier = Modifier, hd: Boolean = false, showGoogleLink: Boolean = true) {
    var failed by remember(exercise.id) { mutableStateOf(false) }
    val url = (if (hd) exercise.imageUrlHd ?: exercise.imageUrl else exercise.imageUrl)
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(Gb.spec.surfaceHigh), contentAlignment = Alignment.Center) {
        if (url != null && !failed) {
            AsyncImage(
                model = url,
                contentDescription = exercise.name,
                contentScale = ContentScale.Crop,
                onError = { failed = true },
                modifier = Modifier.fillMaxSize(),
            )
            // Search photos (Unsplash/Pixabay) must credit the photographer, linked back to them.
            val credit = exercise.imageCredit
            if (credit != null && showGoogleLink) {
                val context = LocalContext.current
                Text(
                    "Photo: $credit",
                    style = Gb.type.label.copy(fontSize = 11.sp),
                    color = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                        .clickable(enabled = exercise.imageCreditUrl != null) {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(exercise.imageCreditUrl)))
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        } else {
            ImageFallback(exercise, showGoogleLink)
        }
    }
}

@Composable
private fun ImageFallback(exercise: Exercise, showGoogleLink: Boolean) {
    val context = LocalContext.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(8.dp)) {
        val label = (exercise.bodyParts.firstOrNull() ?: exercise.category.label).lowercase().replaceFirstChar { it.uppercase() }
        Text(
            label,
            // Small list tiles get a smaller, non-spaced label so words don't break mid-word.
            style = if (showGoogleLink) Gb.type.overline else Gb.type.label.copy(fontSize = 11.sp, lineHeight = 13.sp),
            color = Gb.spec.accent,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
        if (showGoogleLink) {
            Text(
                "Search on Google",
                style = Gb.type.bodyStrong, color = Gb.spec.text,
                modifier = Modifier.clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button) { context.startActivity(Intent(Intent.ACTION_VIEW, googleImageSearch(exercise.name))) }
                    .background(Gb.spec.surface).padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

/** Muted, looping demo video (ExerciseDB). Falls back to the image if playback fails. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun ExerciseVideo(exercise: Exercise, modifier: Modifier = Modifier) {
    val url = exercise.videoUrl
    val context = LocalContext.current
    var failed by remember(exercise.id) { mutableStateOf(false) }
    if (url == null || failed) {
        ExerciseImage(exercise, modifier, hd = true)
        return
    }
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            repeatMode = Player.REPEAT_MODE_ALL
            volume = 0f
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) { failed = true }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); player.release() }
    }
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(Gb.spec.surfaceHigh).semantics { contentDescription = "${exercise.name} demo video" }) {
        PlayerSurface(player = player, modifier = Modifier.fillMaxSize())
    }
}
