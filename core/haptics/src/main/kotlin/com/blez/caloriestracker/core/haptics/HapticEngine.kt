package com.blez.caloriestracker.core.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.blez.caloriestracker.core.model.HapticIntensity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** The app's haptic "words". Screens say what happened; the engine decides how it feels. */
enum class HapticEvent { TAP, TICK, SELECT, SUCCESS, WATER, GOAL_HIT, WARNING, ERROR, LEVEL_UP }

@Singleton
class HapticEngine @Inject constructor(@ApplicationContext context: Context) {
    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    @Volatile var intensity: HapticIntensity = HapticIntensity.NORMAL
    /** Set from the active theme's haptic profile. */
    @Volatile var themeScale: Float = 1f

    private val scale: Float
        get() = (themeScale.coerceIn(0.5f, 1.3f) * when (intensity) {
            HapticIntensity.OFF -> 0f
            HapticIntensity.SUBTLE -> 0.45f
            HapticIntensity.NORMAL -> 0.8f
            HapticIntensity.STRONG -> 1f
        }).coerceAtMost(1f)

    fun play(event: HapticEvent) {
        if (intensity == HapticIntensity.OFF || !vibrator.hasVibrator()) return
        val effect = compose(event) ?: fallback(event)
        runCatching { vibrator.vibrate(effect) }
    }

    /** Rich primitives (Android 11+, supported well on OnePlus 13). Null when the device lacks them. */
    @android.annotation.SuppressLint("WrongConstant") // primitives come from the Composition constants above
    private fun compose(event: HapticEvent): VibrationEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val c = VibrationEffect.Composition.PRIMITIVE_CLICK
        val tick = VibrationEffect.Composition.PRIMITIVE_TICK
        val rise = VibrationEffect.Composition.PRIMITIVE_QUICK_RISE
        val thud = VibrationEffect.Composition.PRIMITIVE_THUD
        val spin = VibrationEffect.Composition.PRIMITIVE_SPIN
        val fall = VibrationEffect.Composition.PRIMITIVE_QUICK_FALL
        val needed = when (event) {
            HapticEvent.TAP, HapticEvent.SELECT -> intArrayOf(c)
            HapticEvent.TICK -> intArrayOf(tick)
            HapticEvent.SUCCESS, HapticEvent.WATER -> intArrayOf(c, tick)
            HapticEvent.GOAL_HIT -> intArrayOf(rise, c)
            HapticEvent.WARNING -> intArrayOf(thud)
            HapticEvent.ERROR -> intArrayOf(thud, fall)
            HapticEvent.LEVEL_UP -> intArrayOf(rise, spin, c)
        }
        if (!vibrator.areAllPrimitivesSupported(*needed)) return null
        val s = scale
        val comp = VibrationEffect.startComposition()
        when (event) {
            HapticEvent.TAP -> comp.addPrimitive(c, 0.5f * s)
            HapticEvent.SELECT -> comp.addPrimitive(c, 0.7f * s)
            HapticEvent.TICK -> comp.addPrimitive(tick, 0.6f * s)
            HapticEvent.SUCCESS -> comp.addPrimitive(c, 0.8f * s).addPrimitive(tick, 0.6f * s, 60)
            HapticEvent.WATER -> comp.addPrimitive(tick, 0.5f * s).addPrimitive(c, 0.7f * s, 40)
            HapticEvent.GOAL_HIT -> comp.addPrimitive(rise, 0.8f * s).addPrimitive(c, 1f * s, 50)
            HapticEvent.WARNING -> comp.addPrimitive(thud, 0.7f * s)
            HapticEvent.ERROR -> comp.addPrimitive(thud, 0.9f * s).addPrimitive(fall, 0.6f * s, 40)
            HapticEvent.LEVEL_UP -> comp.addPrimitive(rise, 0.7f * s).addPrimitive(spin, 0.8f * s, 40).addPrimitive(c, 1f * s, 80)
        }
        return comp.compose()
    }

    private fun fallback(event: HapticEvent): VibrationEffect {
        val amp = (255 * scale).toInt().coerceIn(1, 255)
        return when (event) {
            HapticEvent.TAP, HapticEvent.TICK, HapticEvent.SELECT -> VibrationEffect.createOneShot(15, amp)
            HapticEvent.SUCCESS, HapticEvent.WATER -> VibrationEffect.createWaveform(longArrayOf(0, 20, 60, 20), intArrayOf(0, amp, 0, amp / 2), -1)
            HapticEvent.GOAL_HIT, HapticEvent.LEVEL_UP -> VibrationEffect.createWaveform(longArrayOf(0, 30, 50, 60), intArrayOf(0, amp / 2, 0, amp), -1)
            HapticEvent.WARNING -> VibrationEffect.createOneShot(60, amp)
            HapticEvent.ERROR -> VibrationEffect.createWaveform(longArrayOf(0, 60, 60, 60), intArrayOf(0, amp, 0, amp), -1)
        }
    }
}
