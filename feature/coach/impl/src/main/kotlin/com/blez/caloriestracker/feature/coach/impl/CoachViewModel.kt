package com.blez.caloriestracker.feature.coach.impl

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.blez.caloriestracker.core.domain.repository.SmartAssistant
import com.blez.caloriestracker.core.domain.usecase.CoachContext
import com.blez.caloriestracker.core.model.AssistantStatus
import com.blez.caloriestracker.core.model.ChatTurn
import com.blez.caloriestracker.feature.coach.api.CoachRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** The chat lives as long as the app process, so leaving the screen doesn't lose it. */
@Singleton
class CoachSession @Inject constructor() {
    val turns = MutableStateFlow<List<ChatTurn>>(emptyList())
    /** The facts the current chat started with; null means the next message starts a new chat. */
    var system: String? = null
    fun clear() { turns.value = emptyList(); system = null }
}

@HiltViewModel
class CoachViewModel @Inject constructor(
    private val assistant: SmartAssistant,
    private val context: CoachContext,
    private val session: CoachSession,
    private val askData: com.blez.caloriestracker.core.domain.usecase.AskData,
    val voice: com.blez.caloriestracker.core.voice.VoiceOutput,
    savedState: SavedStateHandle,
) : ViewModel() {
    private val route = runCatching { savedState.toRoute<CoachRoute>() }.getOrNull()
    val status: StateFlow<AssistantStatus?> = assistant.status.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val turns: StateFlow<List<ChatTurn>> = session.turns.asStateFlow()
    private val _replying = MutableStateFlow(false)
    val replying: StateFlow<Boolean> = _replying.asStateFlow()
    val draft = MutableStateFlow(route?.takeIf { !it.send }?.prompt.orEmpty())
    /** Asked by voice from elsewhere: answer out loud. */
    val askedByVoice = route?.send == true
    private val _finished = MutableSharedFlow<String>(extraBufferCapacity = 2)
    /** Each finished reply, for reading aloud. */
    val finished: SharedFlow<String> = _finished

    val starters = listOf(
        "What should I eat now?",
        "Plan today's workout",
        "Am I getting enough protein?",
        "High-protein veg snack ideas",
        "How do I squat without knee pain?",
        "What was my average protein last week?",
        "When did I last train legs?",
    )

    init {
        route?.takeIf { it.send }?.prompt?.let { send(it) }
    }

    fun send(text: String = draft.value) {
        val q = text.trim()
        if (q.isEmpty() || _replying.value) return
        draft.value = ""
        session.turns.update { it + ChatTurn(true, q, System.currentTimeMillis()) + ChatTurn(false, "", System.currentTimeMillis()) }
        _replying.value = true
        viewModelScope.launch {
            // Questions about your own numbers are answered from the logs, never guessed by the model.
            val data = runCatching { askData.answer(q) }.getOrNull()
            if (data != null) {
                setLast(data.asChat())
                _finished.tryEmit(data.text)
                _replying.value = false
                return@launch
            }
            val fresh = session.system == null
            val sys = session.system ?: runCatching { context() }.getOrDefault(FALLBACK_SYSTEM).also { session.system = it }
            var last = ""
            runCatching {
                assistant.chat(sys, q, fresh).collect { t -> last = t; setLast(t) }
            }
            if (last.isBlank()) {
                val s = status.value
                setLast(
                    when {
                        s == null || !s.enabled -> "I need the on-device AI for chat. Turn on Smart suggestions in Settings and pick a model."
                        s.engine == null -> "Pick a model in Settings → Smart suggestions, then ask me again."
                        s.reason != null -> "I can't think right now: ${s.reason.orEmpty().replaceFirstChar { it.lowercase() }}."
                        else -> "Sorry, I lost my train of thought. Try asking again."
                    },
                )
            } else {
                _finished.tryEmit(last)
            }
            _replying.value = false
        }
    }

    private fun setLast(text: String) = session.turns.update { l ->
        if (l.isEmpty() || l.last().fromUser) l + ChatTurn(false, text, System.currentTimeMillis()) else l.dropLast(1) + l.last().copy(text = text)
    }

    fun isDataQuestion(q: String) = com.blez.caloriestracker.core.domain.usecase.DataQueryParser.looksLikeData(q)

    fun stop() = assistant.stopChat()

    fun newChat() { if (!_replying.value) session.clear() }

    private companion object {
        const val FALLBACK_SYSTEM = "You are Gym Buddy, a friendly fitness and nutrition coach. Answer in 2–4 short sentences, plain text."
    }
}
