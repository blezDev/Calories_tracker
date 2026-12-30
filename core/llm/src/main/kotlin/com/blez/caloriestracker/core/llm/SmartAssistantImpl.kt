package com.blez.caloriestracker.core.llm

import android.content.Context
import com.blez.caloriestracker.core.common.ApplicationScope
import com.blez.caloriestracker.core.domain.calc.ModelAdvisor
import com.blez.caloriestracker.core.domain.repository.SmartAssistant
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.model.AssistantStatus
import com.blez.caloriestracker.core.model.DeviceProfile
import com.blez.caloriestracker.core.model.LlmBench
import com.blez.caloriestracker.core.model.LlmCatalog
import com.blez.caloriestracker.core.model.ModelDownload
import com.blez.caloriestracker.core.model.NanoState
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SmartAssistantImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val users: UserRepository,
    private val store: ModelStore,
    private val downloader: ModelDownloader,
    private val profiler: DeviceProfiler,
    private val local: LocalEngine,
    private val nano: NanoEngine,
    @ApplicationScope private val scope: CoroutineScope,
) : SmartAssistant {
    private val loaded = MutableStateFlow<String?>(null)
    private val blocked = MutableStateFlow<String?>(null)
    private val names = MutableStateFlow<Map<String, String>>(emptyMap())
    private var idle: Job? = null

    private val thinkingIds = MutableStateFlow<Set<String>>(emptySet())

    init {
        scope.launch {
            runCatching {
                val c = catalog()
                names.value = c.models.associate { it.id to it.name }
                thinkingIds.value = c.models.filter { it.thinking }.map { it.id }.toSet()
            }
        }
    }

    override val downloads: Flow<Map<String, ModelDownload>> = downloader.state
    override val installed: StateFlow<Set<String>> = store.installed

    override val status: Flow<AssistantStatus> = combine(users.settings, store.installed, loaded, blocked, names) { s, inst, l, b, n ->
        val id = s.smartModelId
        fun label(id: String) = n[id] ?: label(id, null)
        when {
            !s.smartEnabled -> AssistantStatus(false, null, false, "Off: suggestions use rules only")
            id == null -> AssistantStatus(true, null, false, "Pick a model to turn this on")
            id != NANO && id !in inst -> AssistantStatus(true, null, false, "Model not downloaded yet")
            b != null -> AssistantStatus(true, label(id), false, b)
            else -> AssistantStatus(true, label(id), l == id || id == NANO, if (l == id || id == NANO) null else "Loads on first use")
        }
    }

    private fun label(id: String, c: LlmCatalog? = null): String = when {
        id == NANO -> "Gemini Nano"
        id.startsWith(ModelStore.IMPORT) -> id.removePrefix(ModelStore.IMPORT).removePrefix("imported_")
        else -> c?.models?.firstOrNull { it.id == id }?.name ?: id
    }

    override suspend fun catalog(): LlmCatalog = store.catalog()
    override suspend fun profile(): DeviceProfile = profiler.profile(nano.state())

    override fun download(id: String) {
        scope.launch {
            val spec = store.spec(catalog(), id) ?: return@launch
            val wifiOnly = users.settings.first().smartWifiOnly
            ModelDownloadService.start(context)
            downloader.start(spec, wifiOnly) {}
        }
    }

    override fun cancel(id: String) = downloader.cancel(id)

    override suspend fun delete(id: String) {
        if (local.loadedPath == store.fileFor(id).path) { local.close(); loaded.value = null }
        store.delete(id)
        users.updateSettings { s -> if (s.smartModelId == id) s.copy(smartModelId = null, smartEnabled = false) else s }
    }

    override suspend fun import(uri: String): String? = store.import(uri)
    override suspend fun downloadNano(): Boolean = nano.download()

    /** Too hot or low battery: use rules for now and say so. */
    private fun gate(): String? {
        val p = profiler.profile(NanoState.UNKNOWN)
        return when {
            p.thermal >= 3 -> "Phone is hot: using rules for now"
            p.batteryPct < 15 && !p.charging -> "Battery under 15%: using rules for now"
            else -> null
        }
    }

    override suspend fun warmUp() {
        val s = users.settings.first()
        val id = s.smartModelId ?: return
        if (!s.smartEnabled) return
        if (id == NANO) { nano.warmUp(); return }
        val file = store.fileFor(id)
        if (!file.exists()) return
        runCatching { local.ensure(file) }.onSuccess { loaded.value = id; blocked.value = null; scheduleRelease() }
            .onFailure { blocked.value = "Couldn't load the model: using rules" }
    }

    override suspend fun benchmark(id: String): LlmBench? {
        val file = store.fileFor(id)
        if (!file.exists()) return null
        val spec = store.spec(catalog(), id)
        return runCatching {
            local.ensure(file); loaded.value = id
            val start = System.nanoTime()
            var firstAt = 0L
            var chars = 0
            local.ask(file, "In two sentences, why is protein important after a workout?", null, spec?.thinking == true,
                onFirst = { firstAt = System.nanoTime() }, onChunk = { chars += it.length })
            val end = System.nanoTime()
            val first = (firstAt - start) / 1e9
            val decodeSec = ((end - firstAt) / 1e9).coerceAtLeast(0.05)
            // ~4 characters per token for English text.
            LlmBench(first, (chars / 4.0) / decodeSec, System.currentTimeMillis())
        }.getOrNull()?.also { b ->
            users.updateSettings { s -> s.copy(llmBench = s.llmBench + (id to b)) }
            scheduleRelease()
        }
    }

    override suspend fun generate(prompt: String, system: String?, timeoutMs: Long): String? {
        val s = users.settings.first()
        val id = s.smartModelId ?: return null.also { log("generate: no model") }
        if (!s.smartEnabled) return null.also { log("generate: off") }
        gate()?.let { blocked.value = it; log("generate: gated ($it)"); return null }
        blocked.value = null
        if (id == NANO) return withTimeoutOrNull(timeoutMs) { nano.ask(prompt, system) }
        val file = store.fileFor(id)
        if (!file.exists()) return null.also { log("generate: file missing") }
        // Not loaded yet: load in the background and let the caller use rules this time.
        if (loaded.value != id) { log("generate: not loaded, warming up"); scope.launch { warmUp() }; return null }
        val thinking = names.value.isNotEmpty() && thinkingIds.value.contains(id)
        idle?.cancel()
        val t0 = System.currentTimeMillis()
        val answer = runCatching { local.ask(file, prompt, system, thinking, timeoutMs) }
            .onFailure { android.util.Log.w(TAG, "generate failed", it) }.getOrNull()
        log("answer in ${System.currentTimeMillis() - t0} ms: ${answer ?: "<timeout>"}")
        scheduleRelease()
        return answer?.takeIf { it.isNotBlank() }
    }

    override fun chat(system: String, message: String, fresh: Boolean): Flow<String> = flow {
        val s = users.settings.first()
        val id = s.smartModelId
        if (!s.smartEnabled || id == null) return@flow
        gate()?.let { blocked.value = it; return@flow }
        blocked.value = null
        idle?.cancel()
        if (id == NANO) {
            nano.ask(message, system)?.let { emit(LocalEngine.clean(it)) }
            return@flow
        }
        val file = store.fileFor(id)
        if (!file.exists()) return@flow
        val thinking = thinkingIds.value.contains(id)
        val sb = StringBuilder()
        local.chat(file, system, message, fresh, thinking).collect { chunk ->
            if (loaded.value != id) loaded.value = id
            sb.append(chunk)
            emit(LocalEngine.clean(sb))
        }
    }.onCompletion { scheduleRelease() }

    override fun stopChat() = local.stop()

    private fun log(msg: String) { if (debug) android.util.Log.i(TAG, msg) }

    /** Frees the model's memory after 3 idle minutes. */
    private fun scheduleRelease() {
        idle?.cancel()
        idle = scope.launch { delay(180_000); local.close(); loaded.value = null }
    }

    private val debug = (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0

    companion object {
        const val NANO = "nano"
        private const val TAG = "GymBuddyLLM"
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class LlmModule {
    @Binds abstract fun assistant(impl: SmartAssistantImpl): SmartAssistant
    @Binds abstract fun mealVision(impl: MealVisionImpl): com.blez.caloriestracker.core.domain.repository.MealVision
}
