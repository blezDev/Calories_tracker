package com.blez.caloriestracker.core.llm

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import com.blez.caloriestracker.core.model.DeviceProfile
import com.blez.caloriestracker.core.model.NanoState
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Reads RAM, chipset, ABI, storage, heat and battery to pick a model tier. */
@Singleton
class DeviceProfiler @Inject constructor(@ApplicationContext private val context: Context) {
    fun profile(nano: NanoState): DeviceProfile {
        val am = context.getSystemService(ActivityManager::class.java)
        val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val chip = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(Build.SOC_MANUFACTURER, Build.SOC_MODEL).filter { it.isNotBlank() && it != Build.UNKNOWN }.joinToString(" ")
        } else Build.HARDWARE
        val pm = context.getSystemService(PowerManager::class.java)
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.let { b ->
            val l = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val s = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (l >= 0) l * 100 / s else 100
        } ?: 100
        val plugged = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        return DeviceProfile(
            device = deviceName(),
            chipset = chip,
            ramGb = marketedRam(mem.totalMem / (1024.0 * 1024 * 1024)),
            availRamGb = mem.availMem / (1024.0 * 1024 * 1024),
            is64Bit = Build.SUPPORTED_64_BIT_ABIS.isNotEmpty(),
            sdk = Build.VERSION.SDK_INT,
            freeStorageBytes = StatFs(context.filesDir.path).availableBytes,
            thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) pm.currentThermalStatus else 0,
            batteryPct = level,
            charging = plugged,
            nano = nano,
        )
    }

    /** "Infinix X6815B", not "INFINIX MOBILITY LIMITED Infinix X6815B". */
    private fun deviceName(): String {
        val brand = Build.BRAND.lowercase().replaceFirstChar { it.uppercase() }
        return if (Build.MODEL.startsWith(Build.BRAND, ignoreCase = true)) Build.MODEL else "$brand ${Build.MODEL}"
    }

    /** The OS reports less than the box says (7.6 GB on an 8 GB phone): round up to the marketed size. */
    private fun marketedRam(reportedGb: Double): Double =
        listOf(2.0, 3.0, 4.0, 6.0, 8.0, 12.0, 16.0, 18.0, 24.0, 32.0).firstOrNull { it >= reportedGb } ?: reportedGb
}
