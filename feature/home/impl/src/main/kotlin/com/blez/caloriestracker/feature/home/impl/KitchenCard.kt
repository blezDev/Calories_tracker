package com.blez.caloriestracker.feature.home.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline

@Composable
internal fun KitchenCard(k: HomeViewModel.Kitchen, onOpen: (String) -> Unit, onAll: () -> Unit, onPantry: () -> Unit) {
    if (k.picks.isEmpty() && k.useSoon.isEmpty()) return
    GbCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.layout.Box(Modifier.weight(1f)) { Overline("${k.meal} ideas that fit your day") }
            Text("All recipes", style = Gb.type.label, color = Gb.spec.accent,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onAll).padding(8.dp, 4.dp))
        }
        if (k.useSoon.isNotEmpty() || k.nudge != null) {
            Text(
                k.nudge ?: "Use soon: ${k.useSoon.joinToString()}",
                style = Gb.type.bodyStrong, color = Gb.spec.warning,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Gb.spec.warning.copy(alpha = 0.12f))
                    .clickable(role = Role.Button) { k.nudgeRecipeId?.let(onOpen) ?: onPantry() }.padding(10.dp),
            )
        }
        k.tip?.let { tip ->
            Row(verticalAlignment = Alignment.Top) {
                androidx.compose.material3.Icon(com.blez.caloriestracker.core.designsystem.GbIcons.Sparkle, null, tint = Gb.spec.accent,
                    modifier = Modifier.padding(top = 2.dp).size(16.dp))
                Text("Buddy: $tip", style = Gb.type.body, color = Gb.spec.text, modifier = Modifier.padding(start = 6.dp))
            }
        }
        k.picks.forEach { (r, why) ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Gb.spec.surfaceHigh)
                    .clickable(role = Role.Button) { onOpen(r.id) }.padding(12.dp, 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(r.name, style = Gb.type.bodyStrong, color = Gb.spec.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(why, style = Gb.type.label, color = Gb.spec.textMuted)
            }
        }
    }
}
