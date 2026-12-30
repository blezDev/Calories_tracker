package com.blez.caloriestracker.core.model

import kotlinx.serialization.Serializable

/** Phone class for on-device AI. Thresholds come from models.json so they can change without an update. */
enum class DeviceTier(val label: String) { S("Flagship"), A("High"), B("Mid"), C("Entry"), NONE("Not supported") }

/** One downloadable model (LiteRT-LM .litertlm). */
@Serializable
data class LlmModelSpec(
    val id: String,
    val name: String,
    val url: String,
    val sizeBytes: Long,
    val sha256: String,
    val license: String,
    /** Minimum total RAM in GB to run at all. */
    val minRamGb: Int,
    /** Tier this model is the first pick for. */
    val tier: DeviceTier,
    val notes: String = "",
    /** Qwen3-style models that think out loud unless told not to. */
    val thinking: Boolean = false,
)

@Serializable
data class TierRules(val sRamGb: Int = 12, val aRamGb: Int = 8, val bRamGb: Int = 6, val cRamGb: Int = 4)

@Serializable
data class LlmCatalog(
    val version: Int,
    val models: List<LlmModelSpec>,
    val tiers: TierRules = TierRules(),
    /** Benchmark targets: below these, Buddy suggests a smaller model. */
    val minTokensPerSec: Double = 8.0,
    val maxFirstTokenSec: Double = 2.0,
)

enum class NanoState { AVAILABLE, DOWNLOADABLE, DOWNLOADING, UNAVAILABLE, UNKNOWN }

data class DeviceProfile(
    val device: String,
    val chipset: String,
    val ramGb: Double,
    val availRamGb: Double,
    val is64Bit: Boolean,
    val sdk: Int,
    val freeStorageBytes: Long,
    /** PowerManager thermal status (0 none ... 6 shutdown). */
    val thermal: Int,
    val batteryPct: Int,
    val charging: Boolean,
    val nano: NanoState,
)

enum class ModelFit(val label: String) { RECOMMENDED("Recommended"), WILL_WORK("Will work"), TOO_HEAVY("Too heavy") }

@Serializable
data class LlmBench(val firstTokenSec: Double, val tokensPerSec: Double, val atEpochMs: Long)

sealed interface ModelDownload {
    data class Running(val bytes: Long, val total: Long) : ModelDownload
    data object Verifying : ModelDownload
    data class Failed(val reason: String) : ModelDownload
}

/** Which engine answers right now, or why none does. */
data class AssistantStatus(
    val enabled: Boolean,
    val engine: String?,
    val ready: Boolean,
    val reason: String? = null,
)

/** One line in the coach chat. */
data class ChatTurn(val fromUser: Boolean, val text: String, val atMs: Long = 0)
