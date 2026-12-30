package com.blez.caloriestracker.core.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.blez.caloriestracker.core.common.ApplicationScope
import com.blez.caloriestracker.core.domain.repository.UserRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** One installed voice, for the picker. */
data class VoiceChoice(val name: String, val label: String, val detail: String, val offline: Boolean, val quality: Int, val indian: Boolean)

/** An installed speech engine (Google, Samsung, eSpeak…). */
data class EngineChoice(val pkg: String, val label: String)

/**
 * Buddy's voice: Android TextToSpeech in Indian English (best installed voice), at the user's speed.
 * Music ducks while it speaks (transient audio focus) and comes back after.
 */
@Singleton
class VoiceOutput @Inject constructor(
    @ApplicationContext private val context: Context,
    users: UserRepository,
    @ApplicationScope scope: CoroutineScope,
) {
    private val main = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attrs).build()
    private var tts: TextToSpeech? = null
    private var ready = false
    private val queue = ArrayDeque<Pair<String, (() -> Unit)?>>()
    private val callbacks = HashMap<String, () -> Unit>()
    private var rate = 1.0f
    private var pitch = 1.0f
    private var engineName: String? = null
    private var voiceName: String? = null
    private var pendingCount = 0
    /** The engine's voice list, read once: each read is a slow call into the engine app. */
    private var cachedVoices: List<android.speech.tts.Voice>? = null

    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> = _speaking.asStateFlow()

    init {
        scope.launch {
            users.settings.map { it.speechRate to it.speechPitch }.distinctUntilChanged().collect { (r, p) ->
                rate = r; pitch = p
                main.post { tts?.let { t -> t.setSpeechRate(r); t.setPitch(p) } }
            }
        }
        scope.launch {
            users.settings.map { it.ttsVoice }.distinctUntilChanged().collect { v ->
                voiceName = v
                main.post { tts?.let { t -> if (ready) applyVoice(t) } }
            }
        }
        scope.launch {
            users.settings.map { it.ttsEngine }.distinctUntilChanged().collect { e ->
                if (e == engineName) return@collect
                engineName = e
                // A new engine needs a new TextToSpeech.
                main.post { runCatching { tts?.shutdown() }; tts = null; ready = false; cachedVoices = null }
            }
        }
    }

    /** Speaks [text]; [flush] interrupts what's being said. [then] runs on the main thread when it finishes. */
    fun speak(text: String, flush: Boolean = true, then: (() -> Unit)? = null) = main.post {
        val clean = text.replace(Regex("[*#_`]"), "").trim()
        if (clean.isEmpty()) { then?.invoke(); return@post }
        val t = tts
        if (t == null || !ready) {
            if (flush) queue.clear()
            queue.addLast(clean to then)
            if (t == null) init()
            return@post
        }
        say(t, clean, flush, then)
    }

    fun stop() = main.post {
        queue.clear(); callbacks.clear(); pendingCount = 0
        tts?.stop()
        release()
    }

    private fun init(after: (() -> Unit)? = null) {
        tts = TextToSpeech(context, { status ->
            main.post {
                val engine = tts ?: return@post
                ready = status == TextToSpeech.SUCCESS
                if (!ready) { queue.clear(); return@post }
                applyVoice(engine)
                engine.setSpeechRate(rate)
                engine.setPitch(pitch)
                engine.setAudioAttributes(attrs)
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) { main.post { _speaking.value = true } }
                    override fun onDone(utteranceId: String?) { main.post { finished(utteranceId) } }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { main.post { finished(utteranceId) } }
                    override fun onStop(utteranceId: String?, interrupted: Boolean) { main.post { finished(utteranceId, run = false) } }
                })
                while (queue.isNotEmpty()) { val (txt, cb) = queue.removeFirst(); say(engine, txt, false, cb) }
                after?.invoke()
            }
        }, engineName)
    }

    /** The chosen voice, else the best offline Indian English one, else English. */
    private fun applyVoice(engine: TextToSpeech) {
        val all = allVoices(engine)
        all.firstOrNull { it.name == voiceName }?.let { runCatching { engine.voice = it }; return }
        val india = Locale.forLanguageTag("en-IN")
        val lang = if (runCatching { engine.isLanguageAvailable(india) }.getOrDefault(-1) >= TextToSpeech.LANG_AVAILABLE) india else Locale.ENGLISH
        runCatching { engine.language = lang }
        val current = runCatching { engine.voice?.locale }.getOrNull() ?: lang
        all.filter { it.locale.language == current.language && it.locale.country == current.country && !it.isNetworkConnectionRequired }
            .maxByOrNull { it.quality }?.let { runCatching { engine.voice = it } }
    }

    private fun allVoices(engine: TextToSpeech): List<android.speech.tts.Voice> =
        cachedVoices ?: runCatching { engine.voices?.toList() }.getOrNull().orEmpty().also { if (it.isNotEmpty()) cachedVoices = it }

    /** Engines installed on the phone. */
    suspend fun engines(): List<EngineChoice> = withEngine { t -> t.engines.map { EngineChoice(it.name, it.label) } }.orEmpty()

    /** English voices of the current engine, Indian ones first, best quality first. */
    suspend fun voices(): List<VoiceChoice> {
        cachedVoices = null // re-read: new voices may have been installed
        val raw = withEngine { t -> allVoices(t) }.orEmpty()
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { describe(raw) }
    }

    private fun describe(raw: List<android.speech.tts.Voice>): List<VoiceChoice> {
        val voices = raw
            .filter { it.locale.language == "en" && !it.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
        // Number voices per accent so names stay friendly ("Voice 2").
        val counters = HashMap<String, Int>()
        return voices.sortedWith(compareByDescending<android.speech.tts.Voice> { it.locale.country == "IN" }.thenBy { it.locale.displayCountry }.thenBy { it.name })
            .map { v ->
                val accent = v.locale.displayCountry.ifBlank { "English" }
                val n = (counters[accent] ?: 0) + 1
                counters[accent] = n
                val code = v.name.substringAfter("-x-", "").substringBefore('-').takeIf { it.isNotBlank() }
                VoiceChoice(
                    name = v.name,
                    label = "$accent · Voice $n",
                    detail = listOfNotNull(
                        when { v.quality >= 400 -> "High quality"; v.quality >= 300 -> "Normal quality"; else -> "Basic" },
                        if (v.isNetworkConnectionRequired) "needs internet" else "offline",
                        code,
                    ).joinToString(" · "),
                    offline = !v.isNetworkConnectionRequired,
                    quality = v.quality,
                    indian = v.locale.country == "IN",
                )
            }
    }

    /** Says a sample in [voice] without saving it. */
    fun preview(voice: String?, text: String = "Hi, I'm Buddy. Set two of four, sixty kilos, eight reps. You've got this!"): Unit { main.post {
        val t = tts
        if (t == null) { init { preview(voice, text) }; return@post }
        if (!ready) return@post
        allVoices(t).firstOrNull { it.name == voice }?.let { runCatching { t.voice = it } } ?: applyVoice(t)
        say(t, text, true) { applyVoice(t) }
    } }

    /** Runs [block] once the engine is ready (starting it if needed). */
    private suspend fun <T> withEngine(block: (TextToSpeech) -> T): T? = withTimeoutOrNull(8_000) {
        suspendCancellableCoroutine { cont ->
            main.post {
                val t = tts
                if (t != null && ready) cont.resume(runCatching { block(t) }.getOrNull())
                else if (t == null) init { tts?.let { cont.resume(runCatching { block(it) }.getOrNull()) } ?: cont.resume(null) }
                else cont.resume(null)
            }
        }
    }

    private fun say(t: TextToSpeech, text: String, flush: Boolean, then: (() -> Unit)?) {
        if (flush) { callbacks.clear(); pendingCount = 0 }
        if (pendingCount == 0) audio.requestAudioFocus(focus)
        val id = "gb-${System.nanoTime()}"
        then?.let { callbacks[id] = it }
        pendingCount++
        t.speak(text, if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, id)
    }

    private fun finished(id: String?, run: Boolean = true) {
        pendingCount = (pendingCount - 1).coerceAtLeast(0)
        val cb = id?.let { callbacks.remove(it) }
        if (pendingCount == 0) release()
        if (run) cb?.invoke()
    }

    private fun release() {
        _speaking.value = false
        audio.abandonAudioFocusRequest(focus)
    }
}
