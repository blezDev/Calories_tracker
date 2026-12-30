package com.blez.caloriestracker.feature.themes.impl

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.designsystem.GymBuddyTheme
import com.blez.caloriestracker.core.designsystem.HudStyle
import com.blez.caloriestracker.core.designsystem.Themes
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.ProgressRing
import com.blez.caloriestracker.core.ui.SecondaryButton

private enum class Role5(val label: String) { BACKGROUND("Background"), SURFACE("Cards"), ACCENT("Accent"), WARNING("Warning"), TEXT("Text") }

private fun ThemeJson.get(r: Role5) = when (r) {
    Role5.BACKGROUND -> background; Role5.SURFACE -> surface; Role5.ACCENT -> accent; Role5.WARNING -> warning; Role5.TEXT -> text
}

/** Setting a base colour clears the colours derived from it, so the palette stays coherent. */
private fun ThemeJson.set(r: Role5, hex: String) = when (r) {
    Role5.BACKGROUND -> copy(background = hex, navBar = null, textMuted = null)
    Role5.SURFACE -> copy(surface = hex, surfaceHigh = null, outline = null)
    Role5.ACCENT -> copy(accent = hex, onAccent = null)
    Role5.WARNING -> copy(warning = hex)
    Role5.TEXT -> copy(text = hex, textMuted = null, surfaceHigh = null, outline = null)
}

private val presets = listOf(
    "#121412", "#0E120D", "#0D0A0B", "#0B0B1A", "#07101C", "#1E170F", "#F5F5F0",
    "#C6F432", "#7FD46A", "#4DB8FF", "#FF2BD6", "#E0213B", "#FFC94D", "#FF8A3D",
    "#4DD9AC", "#B39DFF", "#FF7EB6", "#F2F4EF", "#E6F1FF", "#1C1F1C", "#262A26",
)

@Composable
internal fun ThemeStudioScreen(vm: ThemeStudioViewModel, onBack: () -> Unit) {
    val d by vm.draft.collectAsStateWithLifecycle()
    val canUndo by vm.canUndo.collectAsStateWithLifecycle()
    val canRedo by vm.canRedo.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf<Role5?>(null) }
    val spec = remember(d) { d.toSpec() }
    val photo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(vm::fromImage) }

    LazyColumn(
        Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Gb.spec.surface).clickable(role = Role.Button, onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) { Icon(GbIcons.Back, "Back", tint = Gb.spec.text, modifier = Modifier.size(22.dp)) }
                Text("Theme studio", style = Gb.type.headline, color = Gb.spec.text, modifier = Modifier.weight(1f))
                TextButton(vm::undo, enabled = canUndo) { Text("Undo") }
                TextButton(vm::redo, enabled = canRedo) { Text("Redo") }
            }
        }
        // Live preview: Home card, workout ring and the alarm, all in the draft theme.
        item {
            GymBuddyTheme(spec) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(spec.background).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Good morning", style = Gb.type.title, color = spec.text)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        ProgressRing(0.64f, "1,240", "kcal left", "Preview ring", size = 96.dp, stroke = 10.dp)
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(spec.cornerRadius)).background(spec.surface).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Next set", style = Gb.type.overline, color = spec.accent)
                            Text("Bench press · 60 kg × 8", style = Gb.type.bodyStrong, color = spec.text)
                            Text("Rest 1:30", style = Gb.type.label, color = spec.textMuted)
                        }
                    }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(spec.cornerRadius)).background(spec.surfaceHigh).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("6:30", style = Gb.type.headline, color = spec.text, modifier = Modifier.weight(1f))
                        Box(Modifier.clip(RoundedCornerShape(spec.cornerRadius)).background(spec.warning).padding(horizontal = 10.dp, vertical = 4.dp)) { Text("Snooze", color = spec.background, style = Gb.type.label) }
                        Box(Modifier.padding(start = 8.dp).clip(RoundedCornerShape(spec.cornerRadius)).background(spec.accent).padding(horizontal = 10.dp, vertical = 4.dp)) { Text("Dismiss", color = spec.onAccent, style = Gb.type.label) }
                    }
                }
            }
        }
        item {
            val warnings = buildList {
                val c1 = contrast(spec.text, spec.background); if (c1 < 4.5) add("Text on background is hard to read (%.1f:1, aim for 4.5).".format(c1))
                val c2 = contrast(spec.text, spec.surface); if (c2 < 4.5) add("Text on cards is hard to read (%.1f:1).".format(c2))
                val c3 = contrast(spec.onAccent, spec.accent); if (c3 < 3) add("Button labels on the accent are low contrast (%.1f:1).".format(c3))
            }
            if (warnings.isNotEmpty()) GbCard {
                Overline("Contrast check", color = Gb.spec.warning)
                warnings.forEach { Text(it, style = Gb.type.label, color = Gb.spec.text) }
            }
        }
        item {
            GbCard {
                Overline("Name")
                OutlinedTextField(d.name, { v -> vm.edit { it.copy(name = v.take(40)) } }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        }
        item {
            GbCard {
                Overline("Colours")
                Role5.entries.forEach { r ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { picking = r }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.size(32.dp).clip(CircleShape).background(parseHex(d.get(r)) ?: Color.Gray).border(1.dp, Gb.spec.outline, CircleShape))
                        Text(r.label, style = Gb.type.body, color = Gb.spec.text, modifier = Modifier.weight(1f))
                        Text(d.get(r).uppercase(), style = Gb.type.label, color = Gb.spec.textMuted)
                    }
                }
                SecondaryButton("Pick colours from a photo", { photo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.fillMaxWidth())
            }
        }
        item {
            GbCard {
                Overline("Fonts")
                Text("Headings & numbers", style = Gb.type.label, color = Gb.spec.textMuted)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Themes.fonts.keys.forEach { k -> ChoiceChip(k.replaceFirstChar { it.uppercase() }, d.displayFont == k, { vm.edit { it.copy(displayFont = k) } }) }
                }
                Text("Body text", style = Gb.type.label, color = Gb.spec.textMuted)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Themes.fonts.keys.forEach { k -> ChoiceChip(k.replaceFirstChar { it.uppercase() }, d.bodyFont == k, { vm.edit { it.copy(bodyFont = k) } }) }
                }
            }
        }
        item {
            GbCard {
                Overline("Corners · ${d.radius} dp")
                var r by remember(d.radius) { mutableFloatStateOf(d.radius.toFloat()) }
                Slider(r, { r = it }, valueRange = 0f..28f, steps = 27, onValueChangeFinished = { vm.edit { it.copy(radius = r.toInt()) } })
                Overline("HUD style")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudStyle.entries.forEach { h -> ChoiceChip(h.name.lowercase().replaceFirstChar { it.uppercase() }, d.hud == h.name, { vm.edit { it.copy(hud = h.name) } }) }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton("Save & use", { vm.save(apply = true, done = onBack) }, Modifier.fillMaxWidth())
                SecondaryButton("Save without using", { vm.save(apply = false, done = onBack) }, Modifier.fillMaxWidth())
                TextButton(vm::reset, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Reset changes") }
            }
        }
    }

    picking?.let { r ->
        ColorDialog(r.label, parseHex(d.get(r)) ?: Color.Gray, onDismiss = { picking = null }) { c -> vm.edit { it.set(r, c.hex()) }; picking = null }
    }
}

/** Presets, hue/saturation/brightness sliders and a hex field. */
@Composable
private fun ColorDialog(title: String, initial: Color, onDismiss: () -> Unit, onPick: (Color) -> Unit) {
    val hsv0 = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toArgb(), it) } }
    var h by remember { mutableFloatStateOf(hsv0[0]) }
    var s by remember { mutableFloatStateOf(hsv0[1]) }
    var v by remember { mutableFloatStateOf(hsv0[2]) }
    val color = Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))
    var hex by remember(color) { mutableStateOf(color.hex()) }
    fun setColor(c: Color) { val a = FloatArray(3); android.graphics.Color.colorToHSV(c.toArgb(), a); h = a[0]; s = a[1]; v = a[2] }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth().size(48.dp).clip(RoundedCornerShape(12.dp)).background(color))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    presets.forEach { p ->
                        val c = parseHex(p)!!
                        Box(Modifier.size(30.dp).clip(CircleShape).background(c).border(1.dp, Gb.spec.outline, CircleShape).clickable { setColor(c) })
                    }
                }
                Text("Hue", style = Gb.type.label); Slider(h, { h = it }, valueRange = 0f..360f)
                Text("Saturation", style = Gb.type.label); Slider(s, { s = it })
                Text("Brightness", style = Gb.type.label); Slider(v, { v = it })
                OutlinedTextField(hex, { t -> hex = t.take(7); parseHex(t)?.let(::setColor) }, singleLine = true, label = { Text("Hex") })
            }
        },
        confirmButton = { TextButton({ onPick(color) }) { Text("Use") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
