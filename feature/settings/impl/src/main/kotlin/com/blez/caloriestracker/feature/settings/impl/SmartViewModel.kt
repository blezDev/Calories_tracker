package com.blez.caloriestracker.feature.settings.impl

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.domain.calc.ModelAdvisor
import com.blez.caloriestracker.core.domain.repository.SmartAssistant
import com.blez.caloriestracker.core.domain.repository.UserRepository
import com.blez.caloriestracker.core.model.AppSettings
import com.blez.caloriestracker.core.model.AssistantStatus
import com.blez.caloriestracker.core.model.DeviceProfile
import com.blez.caloriestracker.core.model.DeviceTier
import com.blez.caloriestracker.core.model.LlmCatalog
import com.blez.caloriestracker.core.model.ModelDownload
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SmartState(
    val profile: DeviceProfile? = null,
    val catalog: LlmCatalog? = null,
    val tier: DeviceTier? = null,
    val settings: AppSettings = AppSettings(),
    val status: AssistantStatus? = null,
    val installed: Set<String> = emptySet(),
    val downloads: Map<String, ModelDownload> = emptyMap(),
    val benchmarking: String? = null,
    val message: String? = null,
)

@HiltViewModel
class SmartViewModel @Inject constructor(
    private val assistant: SmartAssistant,
    private val users: UserRepository,
) : ViewModel() {
    private val local = MutableStateFlow(SmartState())

    val state: StateFlow<SmartState> = combine(local, users.settings, assistant.status, assistant.installed, assistant.downloads) { l, s, st, inst, dl ->
        l.copy(settings = s, status = st, installed = inst, downloads = dl)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SmartState())

    init { refresh() }

    fun refresh() = viewModelScope.launch {
        val c = assistant.catalog()
        val p = assistant.profile()
        local.update { it.copy(profile = p, catalog = c, tier = ModelAdvisor.tier(p, c)) }
    }

    fun setEnabled(on: Boolean) = viewModelScope.launch {
        users.updateSettings { it.copy(smartEnabled = on) }
        if (on) assistant.warmUp()
    }

    fun wifiOnly(on: Boolean) = viewModelScope.launch { users.updateSettings { it.copy(smartWifiOnly = on) } }

    fun use(id: String) = viewModelScope.launch {
        users.updateSettings { it.copy(smartModelId = id, smartEnabled = true) }
        assistant.warmUp()
    }

    fun download(id: String) = assistant.download(id)
    fun cancel(id: String) = assistant.cancel(id)
    fun delete(id: String) = viewModelScope.launch { assistant.delete(id) }

    fun downloadNano() = viewModelScope.launch {
        local.update { it.copy(message = "Gemini Nano is downloading in the system (AICore)...") }
        val ok = assistant.downloadNano()
        local.update { it.copy(message = if (ok) "Gemini Nano is ready." else "Gemini Nano couldn't download on this phone.") }
        refresh()
    }

    fun import(uri: String) = viewModelScope.launch {
        val id = assistant.import(uri)
        local.update { it.copy(message = if (id == null) "That isn't a .litertlm model file." else "Imported. Tap Use to try it.") }
    }

    fun benchmark(id: String) = viewModelScope.launch {
        local.update { it.copy(benchmarking = id, message = null) }
        val b = assistant.benchmark(id)
        local.update { it.copy(benchmarking = null, message = if (b == null) "Benchmark failed: the model couldn't load." else null) }
    }

    fun dismissMessage() = local.update { it.copy(message = null) }
}
