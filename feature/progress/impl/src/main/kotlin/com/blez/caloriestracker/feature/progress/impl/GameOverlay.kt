package com.blez.caloriestracker.feature.progress.impl

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.domain.calc.Badge
import com.blez.caloriestracker.core.domain.calc.GameState
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.domain.usecase.ObserveGame
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.navigation.AppOverlay
import com.blez.caloriestracker.core.ui.ShareCardDialog
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

internal sealed interface Celebration {
    data class LevelUp(val level: Int, val game: GameState) : Celebration
    data class NewBadge(val badge: Badge) : Celebration
}

/** Watches the game and queues a celebration for each new level or badge (once, never on first launch). */
@HiltViewModel
internal class GameOverlayViewModel @Inject constructor(
    game: ObserveGame,
    private val users: UserRepository,
    private val haptics: HapticEngine,
) : ViewModel() {
    private val _current = MutableStateFlow<Celebration?>(null)
    val current: StateFlow<Celebration?> = _current

    init {
        viewModelScope.launch {
            combine(game(), users.settings) { g, s -> g to s }.collect { (g, s) ->
                val earned = g.badges.filter { it.earnedOn != null }
                val seen = s.seenLevel
                if (seen == null) {
                    users.updateSettings { it.copy(seenLevel = g.level, seenBadges = earned.map { b -> b.id }.toSet()) }
                    return@collect
                }
                if (_current.value != null) return@collect
                val next: Celebration? = when {
                    g.level > seen -> Celebration.LevelUp(g.level, g)
                    else -> earned.firstOrNull { it.id !in s.seenBadges }?.let { Celebration.NewBadge(it) }
                }
                if (next != null) { _current.value = next; haptics.play(HapticEvent.LEVEL_UP) }
            }
        }
    }

    fun dismiss() = viewModelScope.launch {
        when (val c = _current.value) {
            is Celebration.LevelUp -> users.updateSettings { it.copy(seenLevel = c.level) }
            is Celebration.NewBadge -> users.updateSettings { it.copy(seenBadges = it.seenBadges + c.badge.id) }
            null -> Unit
        }
        _current.value = null
    }

    fun shared() = viewModelScope.launch { users.awardShareXp() }
}

internal class GameOverlay @Inject constructor() : AppOverlay {
    @Composable
    override fun Content() {
        val vm: GameOverlayViewModel = hiltViewModel()
        val c by vm.current.collectAsStateWithLifecycle()
        var sharing by remember { mutableStateOf(false) }
        val cur = c ?: return
        // A short pop, not a loop: motion marks the moment, then stops.
        val pop = remember(cur) { Animatable(0.4f) }
        LaunchedEffect(cur) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 300f)) }
        if (sharing && cur is Celebration.LevelUp) {
            ShareCardDialog("Share level-up", onDismiss = { sharing = false; vm.dismiss() }, onShared = vm::shared) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LevelBadge(cur.level, cur.game.prestige, size = 110)
                    Text("Level ${cur.level}", style = Gb.type.headline, color = Gb.spec.text)
                    Text("${cur.game.streak}-day streak", style = Gb.type.body, color = Gb.spec.textMuted)
                }
            }
            return
        }
        AlertDialog(
            onDismissRequest = vm::dismiss,
            title = null,
            text = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (cur) {
                        is Celebration.LevelUp -> {
                            Column(Modifier.scale(pop.value), horizontalAlignment = Alignment.CenterHorizontally) { LevelBadge(cur.level, cur.game.prestige, size = 96) }
                            Text("Level up!", style = Gb.type.headline, color = Gb.spec.text)
                            Text("You reached level ${cur.level}. Next: ${cur.game.xpForNext} XP.", style = Gb.type.body, color = Gb.spec.textMuted)
                        }
                        is Celebration.NewBadge -> {
                            Icon(GbIcons.Trophy, null, tint = Color(0xFFFFC94D), modifier = Modifier.size(64.dp).scale(pop.value))
                            Text("Badge unlocked", style = Gb.type.overline, color = Gb.spec.accent)
                            Text(cur.badge.title, style = Gb.type.headline, color = Gb.spec.text)
                            Text(cur.badge.description, style = Gb.type.body, color = Gb.spec.textMuted)
                        }
                    }
                }
            },
            confirmButton = { TextButton(vm::dismiss) { Text("Nice") } },
            dismissButton = if (cur is Celebration.LevelUp) ({ TextButton({ sharing = true }) { Text("Share") } }) else null,
        )
    }
}
