package com.blez.caloriestracker.core.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Speech to text with Android's recogniser: the on-device one when the phone has it (audio stays on the
 * phone), Indian English, live partial text. Main thread only; audio is never stored.
 */
class SpeechInput(private val context: Context) {
    var listening by mutableStateOf(false); private set
    var partial by mutableStateOf(""); private set
    /** 0..1 loudness, for the mic animation. */
    var level by mutableFloatStateOf(0f); private set
    val onDevice: Boolean = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    val available: Boolean = onDevice || SpeechRecognizer.isRecognitionAvailable(context)

    private var recognizer: SpeechRecognizer? = null

    fun start(onResult: (String) -> Unit, onFail: (String) -> Unit = {}) {
        if (!available) { onFail("Speech recognition isn't available on this phone"); return }
        val r = recognizer ?: (
            if (onDevice && Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            else SpeechRecognizer.createSpeechRecognizer(context)
            ).also { recognizer = it }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { listening = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { level = 0f }
            override fun onError(error: Int) {
                listening = false; partial = ""; level = 0f
                onFail(
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn't catch that"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission needed"
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice needs a connection on this phone"
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice is busy, try again"
                        else -> "Voice input stopped"
                    },
                )
            }
            override fun onResults(results: Bundle?) {
                listening = false; level = 0f
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                partial = ""
                if (text.isNotBlank()) onResult(text) else onFail("Didn't catch that")
            }
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let { partial = it }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        partial = ""
        listening = true
        r.startListening(intent)
    }

    fun stop() { recognizer?.stopListening(); listening = false; level = 0f }

    fun cancel() { recognizer?.cancel(); listening = false; level = 0f; partial = "" }

    fun release() { runCatching { recognizer?.destroy() }; recognizer = null }
}
