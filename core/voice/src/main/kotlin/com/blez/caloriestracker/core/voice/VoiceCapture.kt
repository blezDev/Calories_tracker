package com.blez.caloriestracker.core.voice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons

/** A mic that asks for permission on first use, then listens. */
class VoiceInputState internal constructor(val speech: SpeechInput, private val begin: () -> Unit) {
    val listening get() = speech.listening
    val partial get() = speech.partial
    val level get() = speech.level
    val available get() = speech.available
    /** Starts listening (asking for the mic first if needed), or stops if already listening. */
    fun toggle() { if (speech.listening) speech.stop() else begin() }
    fun start() { if (!speech.listening) begin() }
    fun cancel() = speech.cancel()
}

@Composable
fun rememberVoiceInput(onResult: (String) -> Unit, onError: (String) -> Unit = {}): VoiceInputState {
    val context = LocalContext.current
    val speech = remember { SpeechInput(context.applicationContext) }
    DisposableEffect(Unit) { onDispose { speech.release() } }
    val result by rememberUpdatedState(onResult)
    val error by rememberUpdatedState(onError)
    val listen = { speech.start(onResult = { result(it) }, onFail = { error(it) }) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) listen() else error("Allow the microphone to use voice")
    }
    return remember {
        VoiceInputState(speech) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) listen()
            else permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}

/** Round mic button that pulses with your voice while listening. */
@Composable
fun MicButton(
    state: VoiceInputState,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    enabled: Boolean = true,
    filled: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val pulse by animateFloatAsState(if (state.listening) 1f + state.level * 0.25f else 1f, label = "mic")
    val active = state.listening || filled
    Box(
        modifier.size(size).scale(pulse).clip(CircleShape)
            .background(if (active) Gb.spec.accent else Gb.spec.surface)
            .clickable(enabled = enabled, role = Role.Button) { onClick?.invoke() ?: state.toggle() }
            .semantics { contentDescription = if (state.listening) "Stop listening" else "Speak" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(GbIcons.Mic, null, tint = if (active) Gb.spec.onAccent else if (enabled) Gb.spec.accent else Gb.spec.textMuted, modifier = Modifier.size(size * 0.46f))
    }
}
