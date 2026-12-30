package com.blez.caloriestracker.feature.body.impl.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.model.BodyPhoto
import com.blez.caloriestracker.core.model.PhotoSeries
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.feature.body.impl.AlignedPhoto
import com.blez.caloriestracker.feature.body.impl.TopBar
import com.blez.caloriestracker.feature.body.impl.kg
import com.blez.caloriestracker.feature.body.impl.short

@Composable
internal fun PhotosScreen(
    vm: PhotosViewModel,
    onBack: () -> Unit,
    onCamera: (PhotoSeries) -> Unit,
    onCompare: (PhotoSeries, Long, Long) -> Unit,
    onTimelapse: (PhotoSeries) -> Unit,
) {
    val s by vm.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().background(Gb.spec.background)) {
        TopBar("Progress photos", onBack)
        LazyVerticalGrid(
            GridCells.Fixed(3),
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhotoSeries.entries.forEach { p ->
                        val n = s.counts[p] ?: 0
                        ChoiceChip(if (n > 0) "${p.label} · $n" else p.label, p == s.series, { vm.select(p) })
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "${s.series.hint}. Photos stay private in the app, never in your gallery or online.",
                    style = Gb.type.label, color = Gb.spec.textMuted,
                )
            }
            val then = s.then
            val now = s.now
            if (then != null && now != null) {
                item(span = { GridItemSpan(maxLineSpan) }) { ThenNowCard(then, now) { onCompare(s.series, then.id, now.id) } }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton("Compare any two", { onCompare(s.series, 0, 0) }, Modifier.weight(1f))
                        if (s.photos.size >= 3) SecondaryButton("Timelapse", { onTimelapse(s.series) }, Modifier.weight(1f))
                    }
                }
            }
            if (s.photos.isEmpty() && !s.loading) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    GbCard {
                        Overline("No ${s.series.label.lowercase()} photos yet")
                        Text(
                            "Take one today and another in a week or two. Same place, same light, and the ghost of the last photo helps you match the pose.",
                            style = Gb.type.body, color = Gb.spec.text,
                        )
                    }
                }
            }
            items(s.photos, key = { it.id }) { p ->
                Tile(p) { onCompare(s.series, s.photos.last().id.takeIf { it != p.id } ?: 0, p.id) }
            }
        }
        Box(Modifier.padding(16.dp).navigationBarsPadding()) {
            PrimaryButton("Take ${s.series.label.lowercase()} photo", { onCamera(s.series) })
        }
    }
}

@Composable
private fun ThenNowCard(then: BodyPhoto, now: BodyPhoto, onClick: () -> Unit) {
    val days = now.date.toEpochDay() - then.date.toEpochDay()
    GbCard(Modifier.clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onClick)) {
        Overline(if (days in 25..35) "1 month ago vs today" else "$days days apart")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(then, now).forEach { p ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AlignedPhoto(p, Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(14.dp)).background(Gb.spec.surfaceHigh))
                    Text(caption(p), style = Gb.type.label, color = Gb.spec.textMuted)
                }
            }
        }
        val a = then.weightKg; val b = now.weightKg
        if (a != null && b != null) {
            val d = b - a
            Text(
                if (kotlin.math.abs(d) < 0.05) "Weight unchanged" else "${if (d < 0) "−" else "+"}${kg(kotlin.math.abs(d))} kg since then",
                style = Gb.type.bodyStrong, color = Gb.spec.text,
            )
        }
    }
}

@Composable
private fun Tile(p: BodyPhoto, onClick: () -> Unit) {
    Box(Modifier.aspectRatio(3f / 4f).clip(RoundedCornerShape(12.dp)).background(Gb.spec.surfaceHigh).clickable(role = Role.Button, onClick = onClick)) {
        AlignedPhoto(p, Modifier.fillMaxSize())
        Text(
            caption(p), style = Gb.type.label, color = Color.White,
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 6.dp, vertical = 3.dp),
        )
    }
}

private fun caption(p: BodyPhoto) = p.date.short() + (p.weightKg?.let { " · ${kg(it)} kg" } ?: "")
