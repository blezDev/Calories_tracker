package com.blez.caloriestracker.core.llm

import android.content.Context
import com.blez.caloriestracker.core.model.NanoState
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

internal fun Message.text(): String = contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }

/** One loaded LiteRT-LM engine, shared; GPU first, CPU if the GPU can't load it. One answer at a time. */
@Singleton
class LocalEngine @Inject constructor(@ApplicationContext private val context: Context) {
    private val lock = Mutex()
    /** The engine runs one conversation's decode at a time. */
    private val busy = Mutex()
    private var engine: Engine? = null
    private var path: String? = null
    private var chatConv: Conversation? = null
    private var chatSystem: String? = null
    @Volatile private var running: Conversation? = null
    var backend: String? = null
        private set

    val loadedPath: String? get() = path

    suspend fun ensure(file: File): Engine = lock.withLock {
        engine?.takeIf { path == file.path && it.isInitialized() }?.let { return it }
        closeLocked()
        withContext(Dispatchers.Default) {
            val gpu = runCatching {
                Engine(EngineConfig(modelPath = file.path, backend = Backend.GPU(), cacheDir = context.cacheDir.path)).also { it.initialize() }
            }
            val e = gpu.getOrNull() ?: Engine(EngineConfig(modelPath = file.path, backend = Backend.CPU(), cacheDir = context.cacheDir.path)).also { it.initialize() }
            backend = if (gpu.isSuccess) "GPU" else "CPU"
            engine = e
            path = file.path
            e
        }
    }

    private fun config(system: String?, thinking: Boolean, maxTokens: Int): ConversationConfig {
        val sampler = SamplerConfig(topK = 20, topP = 0.9, temperature = 0.5)
        val sys = system?.let { Contents.of(if (thinking) "$it /no_think" else it) }
        return if (thinking) {
            ConversationConfig(systemInstruction = sys, samplerConfig = sampler, maxOutputToken = maxTokens, thinkingConfig = ThinkingConfig(enableThinking = false))
        } else {
            ConversationConfig(systemInstruction = sys, samplerConfig = sampler, maxOutputToken = maxTokens)
        }
    }

    /**
     * One answer in a throwaway conversation. [timeoutMs] > 0 really stops the native decode (cancelProcess)
     * and returns null; a coroutine timeout alone can't interrupt it.
     */
    suspend fun ask(
        file: File, prompt: String, system: String?, thinking: Boolean, timeoutMs: Long = 0,
        onFirst: () -> Unit = {}, onChunk: (String) -> Unit = {},
    ): String? {
        val e = ensure(file)
        return busy.withLock {
            withContext(Dispatchers.Default) {
                e.createConversation(config(system, thinking, 256)).use { conv ->
                    running = conv
                    var timedOut = false
                    val watchdog = if (timeoutMs > 0) launch { delay(timeoutMs); timedOut = true; runCatching { conv.cancelProcess() } } else null
                    val out = StringBuilder()
                    try {
                        var first = true
                        conv.sendMessageStream(if (thinking) "$prompt /no_think" else prompt).collect { m ->
                            val t = m.text()
                            if (t.isNotEmpty()) {
                                if (first) { first = false; onFirst() }
                                out.append(t); onChunk(t)
                            }
                        }
                    } catch (c: kotlinx.coroutines.CancellationException) {
                        runCatching { conv.cancelProcess() }; throw c
                    } catch (t: Throwable) {
                        if (!timedOut) throw t
                    } finally {
                        watchdog?.cancel(); running = null
                    }
                    if (timedOut) null else clean(out)
                }
            }
        }
    }

    /**
     * The coach chat: one conversation kept across turns (the model remembers them) until [fresh], a new
     * [system], or the context fills up. Emits text chunks.
     */
    fun chat(file: File, system: String, message: String, fresh: Boolean, thinking: Boolean): Flow<String> = flow {
        val e = ensure(file)
        busy.withLock {
            val old = chatConv
            val full = old != null && runCatching { old.getTokenCount() > 2_500 }.getOrDefault(false)
            if (fresh || old == null || !old.isAlive || chatSystem != system || full) {
                runCatching { old?.close() }
                chatConv = e.createConversation(config(system, thinking, 384))
                chatSystem = system
            }
            val conv = chatConv!!
            running = conv
            try {
                conv.sendMessageStream(if (thinking) "$message /no_think" else message).collect { m ->
                    val t = m.text()
                    if (t.isNotEmpty()) emit(t)
                }
            } catch (c: kotlinx.coroutines.CancellationException) {
                runCatching { conv.cancelProcess() }; throw c
            } catch (t: Throwable) {
                // A broken conversation starts over next time.
                runCatching { conv.close() }; chatConv = null; throw t
            } finally {
                running = null
            }
        }
    }.flowOn(Dispatchers.Default)

    /** Stops whatever is being written right now. */
    fun stop() { runCatching { running?.cancelProcess() } }

    suspend fun close() = lock.withLock { closeLocked() }

    private fun closeLocked() {
        runCatching { chatConv?.close() }
        chatConv = null; chatSystem = null
        runCatching { engine?.close() }
        engine = null; path = null; backend = null
    }

    companion object {
        private val THINK = Regex("(?s)<think>.*?(</think>|$)")
        fun clean(s: CharSequence): String = THINK.replace(s, "").trim()
    }
}

/** Gemini Nano through ML Kit GenAI (AICore). Only on supported phones. */
@Singleton
class NanoEngine @Inject constructor() {
    private val model: GenerativeModel by lazy { Generation.getClient() }

    suspend fun state(): NanoState = runCatching {
        when (model.checkStatus()) {
            FeatureStatus.AVAILABLE -> NanoState.AVAILABLE
            FeatureStatus.DOWNLOADABLE -> NanoState.DOWNLOADABLE
            FeatureStatus.DOWNLOADING -> NanoState.DOWNLOADING
            else -> NanoState.UNAVAILABLE
        }
    }.getOrDefault(NanoState.UNAVAILABLE)

    suspend fun download(): Boolean = runCatching { model.download().collect { }; true }.getOrDefault(false)

    suspend fun warmUp() { runCatching { model.warmup() } }

    suspend fun ask(prompt: String, system: String?): String? = runCatching {
        val full = if (system != null) "$system\n\n$prompt" else prompt
        model.generateContent(full).candidates.firstOrNull()?.text
    }.getOrNull()
}
