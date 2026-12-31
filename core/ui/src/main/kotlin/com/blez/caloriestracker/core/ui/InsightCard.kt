package com.blez.caloriestracker.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.blez.caloriestracker.core.designsystem.Gb

/**
 * A coach insight with an optional one-tap fix (the plateau explainer uses it on Home and the Weight screen).
 * [byBuddy] marks text worded by the on-device model.
 */
@Composable
fun InsightCard(
    overline: String,
    headline: String,
    body: String,
    byBuddy: Boolean,
    actionLabel: String?,
    onAction: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onOpen: (() -> Unit)? = null,
) {
    GbCard(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Overline(if (byBuddy) "$overline · Buddy" else overline)
            Text(headline, style = Gb.type.bodyStrong, color = Gb.spec.text)
            Text(body, style = Gb.type.body, color = Gb.spec.textMuted)
            if (actionLabel != null) PrimaryButton(actionLabel, onAction, Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (onOpen != null) TextButton(onOpen) { Text("Details", color = Gb.spec.accent) }
                TextButton(onDismiss) { Text("Not now", color = Gb.spec.textMuted) }
            }
        }
    }
}
