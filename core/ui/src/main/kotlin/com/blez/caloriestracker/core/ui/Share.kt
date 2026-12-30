package com.blez.caloriestracker.core.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.blez.caloriestracker.core.designsystem.Gb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class ShareFileProvider : FileProvider()

/** What a share card may show. Body data is off unless turned on. */
data class ShareOptions(
    val story: Boolean = false,
    val showBody: Boolean = false,
    val showKcal: Boolean = false,
    val watermark: Boolean = true,
)

/**
 * Preview + privacy toggles, then renders [card] to a PNG and opens the share sheet.
 * Nothing is uploaded; the image sits in cache/share and is deleted after 24 h.
 */
@Composable
fun ShareCardDialog(
    title: String,
    onDismiss: () -> Unit,
    hasBody: Boolean = false,
    hasKcal: Boolean = false,
    onShared: () -> Unit = {},
    card: @Composable (ShareOptions) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    var opts by remember { mutableStateOf(ShareOptions()) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(if (opts.story) 9f / 16f else 1f).heightIn(max = 480.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) },
                ) {
                    ShareFrame(opts) { card(opts) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip("Post 1:1", !opts.story, { opts = opts.copy(story = false) })
                    ChoiceChip("Story 9:16", opts.story, { opts = opts.copy(story = true) })
                }
                if (hasBody) ToggleLine("Body weight", opts.showBody) { opts = opts.copy(showBody = it) }
                if (hasKcal) ToggleLine("Calories", opts.showKcal) { opts = opts.copy(showKcal = it) }
                ToggleLine("Gym Buddy watermark", opts.watermark) { opts = opts.copy(watermark = it) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    runCatching {
                        val bmp = layer.toImageBitmap().asAndroidBitmap()
                        shareBitmap(context, bmp, title)
                        onShared()
                    }
                    busy = false
                    onDismiss()
                }
            }) { Text("Share") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/** The themed frame every share card sits in. */
@Composable
private fun ShareFrame(opts: ShareOptions, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Gb.spec.background).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { content() }
        if (opts.watermark) Text("GYM BUDDY", style = Gb.type.overline, color = Gb.spec.accent)
    }
}

@Composable
private fun ToggleLine(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Gb.type.body, color = Gb.spec.text, modifier = Modifier.weight(1f))
        Switch(on, onChange)
    }
}

/** Writes [bitmap] to cache/share (pruning files older than a day) and opens the share sheet. */
suspend fun shareBitmap(context: Context, bitmap: Bitmap, title: String) {
    val file = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val cutoff = System.currentTimeMillis() - 24 * 3600_000L
        dir.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
        File(dir, "gymbuddy-${System.currentTimeMillis()}.png").also { f ->
            f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".share", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
