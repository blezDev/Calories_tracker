package com.blez.caloriestracker.feature.settings.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.model.HapticIntensity
import com.blez.caloriestracker.core.model.UnitSystem
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.litres

@Composable
internal fun SettingsRoute(
    vm: SettingsViewModel,
    onBack: () -> Unit,
    onWater: () -> Unit,
    onUpdates: () -> Unit,
    onRedoSetup: () -> Unit,
) {
    val s by vm.state.collectAsStateWithLifecycle()
    LazyColumn(
        Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onBack)
                        .semantics { contentDescription = "Back" },
                    contentAlignment = Alignment.Center,
                ) { Icon(GbIcons.Back, null, tint = Gb.spec.text) }
                Text("Settings", style = Gb.type.headline, color = Gb.spec.text)
            }
        }
        s.targets?.let { t ->
            item {
                GbCard {
                    Overline("Your daily targets")
                    Text("${t.kcal} kcal · ${t.proteinG} g protein · ${litres(t.waterMl)} L water", style = Gb.type.bodyStrong, color = Gb.spec.text)
                    s.goal?.let { g -> Text("${g.type.label} → ${g.targetWeightKg} kg at ${g.weeklyRateKg} kg/week · maintenance ≈ ${t.tdee} kcal", style = Gb.type.label, color = Gb.spec.textMuted) }
                    if (t.clamped) Text("Your chosen rate was eased to stay within safe limits.", style = Gb.type.label, color = Gb.spec.warning)
                }
            }
        }
        item {
            GbCard {
                Overline("Nutrition")
                ToggleRow("Protein-first mode", "Protein becomes the main ring; calories become a bar.", s.settings.proteinFirst) { on -> vm.update { it.copy(proteinFirst = on) } }
                Text("Units", style = Gb.type.body, color = Gb.spec.text)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip("kg / cm", s.settings.unitSystem == UnitSystem.METRIC, { vm.update { it.copy(unitSystem = UnitSystem.METRIC) } })
                    ChoiceChip("lb / ft", s.settings.unitSystem == UnitSystem.IMPERIAL, { vm.update { it.copy(unitSystem = UnitSystem.IMPERIAL) } })
                }
            }
        }
        item {
            GbCard {
                Overline("Feel")
                Text("Haptics", style = Gb.type.body, color = Gb.spec.text)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HapticIntensity.entries.forEach { h ->
                        ChoiceChip(h.name.lowercase().replaceFirstChar { it.uppercase() }, s.settings.hapticIntensity == h, { vm.update { it.copy(hapticIntensity = h) } })
                    }
                }
            }
        }
        item {
            GbCard {
                Overline("App")
                NavRow(GbIcons.Bell, "Drink-water reminder", if (s.settings.waterReminder.enabled) "Every ${s.settings.waterReminder.intervalMinutes} min" else "Off", onWater)
                NavRow(GbIcons.Update, "Check for updates", "v${vm.appInfo.versionName}", onUpdates)
                ToggleRow("Check for updates on start", "At most once a day, from GitHub Releases.", s.settings.autoCheckUpdates) { on -> vm.update { it.copy(autoCheckUpdates = on) } }
                NavRow(GbIcons.Undo, "Redo setup", "Change your details, goal and rate", { vm.redoSetup(onRedoSetup) })
            }
        }
        item {
            Text(
                "Gym Buddy gives general fitness guidance, not medical advice. Fonts: Inter and Space Grotesk (SIL Open Font License).",
                style = Gb.type.label, color = Gb.spec.textMuted,
            )
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Gb.type.bodyStrong, color = Gb.spec.text)
            Text(subtitle, style = Gb.type.label, color = Gb.spec.textMuted)
        }
        Switch(
            checked, onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Gb.spec.accent, checkedThumbColor = Gb.spec.onAccent),
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}

@Composable
private fun NavRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, tint = Gb.spec.accent)
        Column(Modifier.weight(1f)) {
            Text(title, style = Gb.type.bodyStrong, color = Gb.spec.text)
            Text(subtitle, style = Gb.type.label, color = Gb.spec.textMuted)
        }
    }
}
