package com.blez.caloriestracker.feature.grooming.impl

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.model.BeardDensity
import com.blez.caloriestracker.core.model.HairConcern
import com.blez.caloriestracker.core.model.HairThickness
import com.blez.caloriestracker.core.model.HairType
import com.blez.caloriestracker.core.model.Sex
import com.blez.caloriestracker.core.model.SkinConcern
import com.blez.caloriestracker.core.model.SkinType
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.PrimaryButton

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuizScreen(vm: GroomQuizViewModel, onBack: () -> Unit, onSaved: () -> Unit) {
    val p by vm.draft.collectAsStateWithLifecycle()
    val sex by vm.sex.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().background(Gb.spec.background)) {
        Row(Modifier.statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center,
            ) { Icon(GbIcons.Back, null, tint = Gb.spec.text) }
            Text("Skin & hair", style = Gb.type.headline, color = Gb.spec.text, modifier = Modifier.padding(start = 8.dp))
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Question("How does your face feel 2 hours after washing?") {
                    SkinType.entries.forEach { t -> ChoiceChip("${t.label} · ${t.hint.lowercase()}", p.skin == t, { vm.edit { it.copy(skin = t) } }) }
                }
            }
            item {
                Question("Anything you'd like to improve? Pick any") {
                    SkinConcern.entries.forEach { c -> ChoiceChip(c.label, c in p.concerns, { vm.edit { it.copy(concerns = it.concerns.toggle(c)) } }) }
                }
            }
            item {
                Question("Your hair type") {
                    HairType.entries.forEach { t -> ChoiceChip(t.label, p.hair == t, { vm.edit { it.copy(hair = t) } }) }
                }
            }
            item {
                Question("How thick is each strand?") {
                    HairThickness.entries.forEach { t -> ChoiceChip(t.label, p.thickness == t, { vm.edit { it.copy(thickness = t) } }) }
                }
            }
            item {
                Question("Hair worries? Pick any") {
                    HairConcern.entries.forEach { c -> ChoiceChip(c.label, c in p.hairConcerns, { vm.edit { it.copy(hairConcerns = it.hairConcerns.toggle(c)) } }) }
                }
            }
            if (sex == Sex.MALE) {
                item {
                    Question("How does your beard grow?") {
                        BeardDensity.entries.forEach { b -> ChoiceChip(b.label, p.beard == b, { vm.edit { it.copy(beard = b) } }) }
                    }
                }
                item {
                    Question("Do you want beard suggestions?") {
                        ChoiceChip("Yes", p.wantsBeard, { vm.edit { it.copy(wantsBeard = true) } })
                        ChoiceChip("No, clean-shaven", !p.wantsBeard, { vm.edit { it.copy(wantsBeard = false) } })
                    }
                }
            }
            item { Text("Self-report is more reliable than guessing from a photo. You can change these any time.", style = Gb.type.label, color = Gb.spec.textMuted) }
        }
        PrimaryButton(
            if (p.answered) "Save" else "Pick skin and hair type to save", { vm.save(onSaved) },
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), enabled = p.answered,
        )
    }
}

private fun <T> Set<T>.toggle(v: T): Set<T> = if (v in this) this - v else this + v

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Question(title: String, content: @Composable () -> Unit) {
    GbCard {
        Text(title, style = Gb.type.bodyStrong, color = Gb.spec.text)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}
