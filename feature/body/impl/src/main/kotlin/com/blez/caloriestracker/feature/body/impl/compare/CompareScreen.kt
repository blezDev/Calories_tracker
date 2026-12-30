package com.blez.caloriestracker.feature.body.impl.compare

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.model.BodyPhoto
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.feature.body.impl.AlignedPhoto
import com.blez.caloriestracker.feature.body.impl.TopBar
import com.blez.caloriestracker.feature.body.impl.drawAligned
import com.blez.caloriestracker.feature.body.impl.kg
import com.blez.caloriestracker.feature.body.impl.loadPhotoBitmap
import com.blez.caloriestracker.feature.body.impl.long
import com.blez.caloriestracker.feature.body.impl.short
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun CompareScreen(vm: CompareViewModel, onBack: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf<BodyPhoto?>(null) }

    Column(Modifier.fillMaxSize().background(Gb.spec.background)) {
        TopBar("Compare ${s.series.label.lowercase()}", onBack) {
            if (s.series.isFace || s.photos.any { it.eyes != null }) {
                Text(
                    if (s.align) "Aligned" else "Original", style = Gb.type.label, color = Gb.spec.text,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Gb.spec.surfaceHigh)
                        .clickable(role = Role.Button, onClick = vm::toggleAlign).padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        val before = s.before
        val after = s.after
        if (before == null || after == null) {
            Text(if (s.loading) "" else "No photos in this series.", style = Gb.type.body, color = Gb.spec.textMuted, modifier = Modifier.padding(16.dp))
            return@Column
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Slider(before, after, s.align, Modifier.padding(horizontal = 16.dp))
            val a = before.weightKg; val b = after.weightKg
            val days = after.date.toEpochDay() - before.date.toEpochDay()
            Text(
                buildString {
                    append(if (days == 0L) "Same day" else "${kotlin.math.abs(days)} days apart")
                    if (a != null && b != null) {
                        val d = b - a
                        append(" · ")
                        append(if (kotlin.math.abs(d) < 0.05) "same weight" else "${if (d < 0) "−" else "+"}${kg(kotlin.math.abs(d))} kg")
                    }
                },
                style = Gb.type.bodyStrong, color = Gb.spec.text, modifier = Modifier.padding(horizontal = 16.dp),
            )
            Picker("Before", s.photos, before, vm::pickBefore)
            Picker("After", s.photos, after, vm::pickAfter)
            Text(
                "Delete the after photo (${after.date.long()})",
                style = Gb.type.bodyStrong, color = Gb.spec.danger,
                modifier = Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(12.dp)).clickable { confirmDelete = after }.padding(vertical = 12.dp),
            )
            Box(Modifier.height(8.dp).navigationBarsPadding())
        }
    }

    confirmDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete this photo?") },
            text = { Text("The ${s.series.label.lowercase()} photo from ${p.date.long()} is removed from this phone for good.") },
            confirmButton = { TextButton({ vm.delete(p); confirmDelete = null }) { Text("Delete", color = Gb.spec.danger) } },
            dismissButton = { TextButton({ confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

/** After fills the frame; before shows to the left of the handle. Drag or tap to move it. */
@Composable
private fun Slider(before: BodyPhoto, after: BodyPhoto, align: Boolean, modifier: Modifier) {
    val bmpBefore by produceState<Bitmap?>(null, before.path) { value = withContext(Dispatchers.IO) { loadPhotoBitmap(before.path, 1400) } }
    val bmpAfter by produceState<Bitmap?>(null, after.path) { value = withContext(Dispatchers.IO) { loadPhotoBitmap(after.path, 1400) } }
    var split by remember { mutableFloatStateOf(0.5f) }
    Box(
        modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(20.dp)).background(Gb.spec.surfaceHigh)
            .pointerInput(Unit) { detectTapGestures { split = (it.x / size.width).coerceIn(0f, 1f) } }
            .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> split = (change.position.x / size.width).coerceIn(0f, 1f) } }
            .semantics { contentDescription = "Before and after slider: before ${before.date.long()}, after ${after.date.long()}" },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            bmpAfter?.let { drawAligned(after, it, align) }
            clipRect(right = size.width * split) { bmpBefore?.let { drawAligned(before, it, align) } }
            val x = size.width * split
            drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 3.dp.toPx())
            drawCircle(Color.White, 14.dp.toPx(), Offset(x, size.height / 2))
        }
        Label(before.date.short(), Modifier.align(Alignment.TopStart))
        Label(after.date.short(), Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun Label(text: String, modifier: Modifier) {
    Text(
        text, style = Gb.type.label, color = Color.White,
        modifier = modifier.padding(10.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun Picker(title: String, photos: List<BodyPhoto>, selected: BodyPhoto, onPick: (BodyPhoto) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.padding(horizontal = 16.dp)) { Overline(title) }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(photos, key = { it.id }) { p ->
                val on = p.id == selected.id
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AlignedPhoto(
                        p,
                        Modifier.width(64.dp).aspectRatio(3f / 4f).clip(RoundedCornerShape(10.dp))
                            .border(if (on) 3.dp else 0.dp, if (on) Gb.spec.accent else Color.Transparent, RoundedCornerShape(10.dp))
                            .background(Gb.spec.surfaceHigh)
                            .clickable(role = Role.Button) { onPick(p) },
                    )
                    Text(p.date.short(), style = Gb.type.label, color = if (on) Gb.spec.accent else Gb.spec.textMuted)
                }
            }
        }
    }
}
