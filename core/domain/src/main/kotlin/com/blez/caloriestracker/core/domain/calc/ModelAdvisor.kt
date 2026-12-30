package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.DeviceProfile
import com.blez.caloriestracker.core.model.DeviceTier
import com.blez.caloriestracker.core.model.LlmBench
import com.blez.caloriestracker.core.model.LlmCatalog
import com.blez.caloriestracker.core.model.LlmModelSpec
import com.blez.caloriestracker.core.model.ModelFit
import com.blez.caloriestracker.core.model.NanoState
import kotlin.math.roundToInt

/** Sorts the phone into a tier and labels each model Recommended / Will work / Too heavy, with a reason. */
object ModelAdvisor {
    fun tier(p: DeviceProfile, c: LlmCatalog): DeviceTier {
        if (!p.is64Bit) return DeviceTier.NONE
        val ram = p.ramGb.roundToInt()
        return when {
            ram >= c.tiers.sRamGb -> DeviceTier.S
            ram >= c.tiers.aRamGb -> DeviceTier.A
            ram >= c.tiers.bRamGb -> DeviceTier.B
            ram >= c.tiers.cRamGb -> DeviceTier.C
            else -> DeviceTier.NONE
        }
    }

    fun recommended(p: DeviceProfile, c: LlmCatalog): LlmModelSpec? {
        val t = tier(p, c)
        if (t == DeviceTier.NONE) return null
        val order = DeviceTier.entries.dropWhile { it != t }
        return order.firstNotNullOfOrNull { tier -> c.models.firstOrNull { it.tier == tier && fitsRam(it, p) } }
    }

    fun fit(m: LlmModelSpec, p: DeviceProfile, c: LlmCatalog): Pair<ModelFit, String?> {
        val ram = p.ramGb.roundToInt()
        return when {
            !p.is64Bit -> ModelFit.TOO_HEAVY to "Needs a 64-bit phone"
            !fitsRam(m, p) -> ModelFit.TOO_HEAVY to "Needs ${m.minRamGb} GB RAM, you have $ram"
            p.freeStorageBytes in 1 until (m.sizeBytes * 1.2).toLong() -> ModelFit.TOO_HEAVY to "Needs ${gb(m.sizeBytes * 1.2)} free, you have ${gb(p.freeStorageBytes.toDouble())}"
            recommended(p, c)?.id == m.id -> ModelFit.RECOMMENDED to null
            else -> ModelFit.WILL_WORK to if (m.tier.ordinal < tier(p, c).ordinal) "May be slow on this phone" else "Smaller, less capable"
        }
    }

    /** "OnePlus 13 · SM8750 · 16 GB RAM" */
    fun describe(p: DeviceProfile) = listOf(p.device, p.chipset.takeIf { it.isNotBlank() }, "${p.ramGb.roundToInt()} GB RAM").filterNotNull().joinToString(" · ")

    fun nanoUsable(p: DeviceProfile) = p.nano == NanoState.AVAILABLE

    /** Below target speed → suggest the next smaller model. */
    fun tooSlow(b: LlmBench, c: LlmCatalog) = b.tokensPerSec < c.minTokensPerSec || b.firstTokenSec > c.maxFirstTokenSec

    fun smallerThan(m: LlmModelSpec, p: DeviceProfile, c: LlmCatalog): LlmModelSpec? =
        c.models.filter { it.sizeBytes < m.sizeBytes && fitsRam(it, p) }.maxByOrNull { it.sizeBytes }

    private fun fitsRam(m: LlmModelSpec, p: DeviceProfile) = p.ramGb.roundToInt() >= m.minRamGb

    fun gb(bytes: Double): String = if (bytes >= 1e9) "%.1f GB".format(bytes / 1e9) else "${(bytes / 1e6).roundToInt()} MB"
}
