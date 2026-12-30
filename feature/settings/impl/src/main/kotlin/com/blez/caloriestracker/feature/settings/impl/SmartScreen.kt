@file:OptIn(ExperimentalLayoutApi::class)

package com.blez.caloriestracker.feature.settings.impl

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.domain.calc.ModelAdvisor
import com.blez.caloriestracker.core.model.LlmModelSpec
import com.blez.caloriestracker.core.model.ModelDownload
import com.blez.caloriestracker.core.model.ModelFit
import com.blez.caloriestracker.core.model.NanoState
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.ProgressBar
import com.blez.caloriestracker.core.ui.SecondaryButton
import kotlin.math.roundToInt

@Composable
internal fun SmartScreen(vm: SmartViewModel, onBack: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.import(it.toString()) } }
    Column(Modifier.fillMaxSize().background(Gb.spec.background)) {
        Row(Modifier.statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center,
            ) { Icon(GbIcons.Back, null, tint = Gb.spec.text) }
            Text("Smart suggestions", style = Gb.type.headline, color = Gb.spec.text, modifier = Modifier.padding(start = 8.dp))
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                GbCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("On-device AI", style = Gb.type.bodyStrong, color = Gb.spec.text)
                            Text("Buddy reorders food picks and writes short tips. Everything stays on your phone.", style = Gb.type.label, color = Gb.spec.textMuted)
                        }
                        Switch(
                            s.settings.smartEnabled, vm::setEnabled,
                            colors = SwitchDefaults.colors(checkedTrackColor = Gb.spec.accent, checkedThumbColor = Gb.spec.onAccent),
                            modifier = Modifier.semantics { contentDescription = "On-device AI" },
                        )
                    }
                    s.status?.let { st ->
                        Text(
                            when {
                                st.engine != null && st.ready -> "Using ${st.engine}"
                                st.engine != null -> "${st.engine} · ${st.reason ?: ""}"
                                else -> st.reason ?: ""
                            },
                            style = Gb.type.label, color = if (st.ready) Gb.spec.accent else Gb.spec.textMuted,
                        )
                    }
                    Text("Calories and foods always come from the app's data, never from the model.", style = Gb.type.label, color = Gb.spec.textMuted)
                }
            }
            s.profile?.let { p ->
                item {
                    GbCard {
                        Overline("Your phone")
                        Text(ModelAdvisor.describe(p), style = Gb.type.bodyStrong, color = Gb.spec.text)
                        val rec = s.catalog?.let { ModelAdvisor.recommended(p, it) }
                        Text(
                            when {
                                ModelAdvisor.nanoUsable(p) -> "Recommended: Gemini Nano (built in, nothing to download)"
                                rec != null -> "${s.tier?.label} tier → Recommended: ${rec.name}"
                                else -> "This phone can't run a local model well. Suggestions use rules, which work fine."
                            },
                            style = Gb.type.body, color = Gb.spec.text,
                        )
                        Text(
                            "Free storage ${ModelAdvisor.gb(p.freeStorageBytes.toDouble())} · battery ${p.batteryPct}%" + if (p.thermal >= 3) " · phone is hot" else "",
                            style = Gb.type.label, color = Gb.spec.textMuted,
                        )
                    }
                }
                if (p.nano != NanoState.UNAVAILABLE && p.nano != NanoState.UNKNOWN) {
                    item { NanoCard(p.nano, s.settings.smartModelId == "nano", vm) }
                }
            }
            s.message?.let { m ->
                item {
                    Text(m, style = Gb.type.bodyStrong, color = Gb.spec.text,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Gb.spec.surfaceHigh).clickable { vm.dismissMessage() }.padding(12.dp))
                }
            }
            val c = s.catalog
            val p = s.profile
            if (c != null && p != null) {
                item { Overline("Models (download once, over Wi-Fi)") }
                items(c.models, key = { it.id }) { m ->
                    val (fit, why) = ModelAdvisor.fit(m, p, c)
                    ModelCard(m, fit, why, s, vm, slower = s.settings.llmBench[m.id]?.let { b -> if (ModelAdvisor.tooSlow(b, c)) ModelAdvisor.smallerThan(m, p, c) else null })
                }
            }
            val imported = s.installed.filter { it.startsWith("import:") }
            if (imported.isNotEmpty()) {
                item { Overline("Imported") }
                items(imported, key = { it }) { id ->
                    GbCard {
                        Text(id.removePrefix("import:imported_"), style = Gb.type.bodyStrong, color = Gb.spec.text)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (s.settings.smartModelId == id) Pill("In use") else SecondaryButton("Use", { vm.use(id) }, Modifier.weight(1f))
                            SecondaryButton("Delete", { vm.delete(id) }, Modifier.weight(1f))
                        }
                    }
                }
            }
            item {
                GbCard {
                    Overline("Advanced")
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Wi-Fi only", style = Gb.type.bodyStrong, color = Gb.spec.text)
                            Text("Models are large (0.3–3.5 GB).", style = Gb.type.label, color = Gb.spec.textMuted)
                        }
                        Switch(s.settings.smartWifiOnly, vm::wifiOnly, colors = SwitchDefaults.colors(checkedTrackColor = Gb.spec.accent, checkedThumbColor = Gb.spec.onAccent))
                    }
                    SecondaryButton("Import a .litertlm file", { picker.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth())
                    Text("Models from the LiteRT Community on Hugging Face (Apache 2.0).", style = Gb.type.label, color = Gb.spec.textMuted)
                }
            }
        }
    }
}

@Composable
private fun NanoCard(state: NanoState, inUse: Boolean, vm: SmartViewModel) {
    GbCard {
        Overline("Built into your phone")
        Text("Gemini Nano", style = Gb.type.title, color = Gb.spec.text)
        Text(
            when (state) {
                NanoState.AVAILABLE -> "Ready. Nothing to download."
                NanoState.DOWNLOADABLE -> "Available: the system downloads it once."
                NanoState.DOWNLOADING -> "The system is downloading it."
                else -> ""
            },
            style = Gb.type.label, color = Gb.spec.textMuted,
        )
        when {
            inUse -> Pill("In use")
            state == NanoState.AVAILABLE -> PrimaryButton("Use Gemini Nano", { vm.use("nano") })
            state == NanoState.DOWNLOADABLE -> SecondaryButton("Download Gemini Nano", vm::downloadNano, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ModelCard(m: LlmModelSpec, fit: ModelFit, why: String?, s: SmartState, vm: SmartViewModel, slower: LlmModelSpec?) {
    val installed = m.id in s.installed
    val dl = s.downloads[m.id]
    val inUse = s.settings.smartModelId == m.id
    val heavy = fit == ModelFit.TOO_HEAVY
    GbCard(Modifier.background(Color.Transparent)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(m.name, style = Gb.type.bodyStrong, color = if (heavy) Gb.spec.textMuted else Gb.spec.text)
                Text("${ModelAdvisor.gb(m.sizeBytes.toDouble())} · ${m.license}", style = Gb.type.label, color = Gb.spec.textMuted)
            }
            Badge(fit)
        }
        Text(listOfNotNull(why, m.notes.takeIf { it.isNotBlank() }).joinToString(" · "), style = Gb.type.label, color = if (heavy) Gb.spec.warning else Gb.spec.textMuted)
        s.settings.llmBench[m.id]?.let { b ->
            Text("~${b.tokensPerSec.roundToInt()} tok/s on your phone · first word in ${"%.1f".format(b.firstTokenSec)} s", style = Gb.type.label, color = Gb.spec.accent)
        }
        slower?.let { Text("A bit slow here. ${it.name} would be quicker.", style = Gb.type.label, color = Gb.spec.warning) }
        when (dl) {
            is ModelDownload.Running -> {
                ProgressBar(dl.bytes.toFloat() / dl.total.coerceAtLeast(1), Gb.spec.accent)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${dl.bytes / 1_000_000} / ${dl.total / 1_000_000} MB", style = Gb.type.label, color = Gb.spec.textMuted, modifier = Modifier.weight(1f))
                    SecondaryButton("Cancel", { vm.cancel(m.id) })
                }
            }
            ModelDownload.Verifying -> Text("Checking the file...", style = Gb.type.label, color = Gb.spec.textMuted)
            is ModelDownload.Failed -> {
                Text(dl.reason, style = Gb.type.label, color = Gb.spec.danger)
                SecondaryButton("Try again", { vm.download(m.id) }, Modifier.fillMaxWidth())
            }
            null -> if (installed) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (inUse) Pill("In use") else ChipButton("Use") { vm.use(m.id) }
                    ChipButton(if (s.benchmarking == m.id) "Testing..." else "Test speed") { if (s.benchmarking == null) vm.benchmark(m.id) }
                    ChipButton("Delete") { vm.delete(m.id) }
                }
            } else {
                SecondaryButton(if (heavy) "Download anyway" else "Download", { vm.download(m.id) }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Badge(fit: ModelFit) {
    val color = when (fit) {
        ModelFit.RECOMMENDED -> Gb.spec.accent
        ModelFit.WILL_WORK -> Gb.spec.water
        ModelFit.TOO_HEAVY -> Gb.spec.textMuted
    }
    Text(fit.label, style = Gb.type.label, color = if (fit == ModelFit.RECOMMENDED) Gb.spec.onAccent else Gb.spec.text,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (fit == ModelFit.RECOMMENDED) color else color.copy(alpha = 0.2f)).padding(8.dp, 4.dp))
}

@Composable
private fun Pill(text: String) {
    Text(text, style = Gb.type.label, color = Gb.spec.onAccent, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Gb.spec.accent).padding(12.dp, 8.dp))
}

@Composable
private fun ChipButton(text: String, onClick: () -> Unit) {
    Text(text, style = Gb.type.bodyStrong, color = Gb.spec.text,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Gb.spec.surfaceHigh).clickable(role = Role.Button, onClick = onClick).padding(14.dp, 10.dp))
}
