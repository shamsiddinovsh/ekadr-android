package uz.ekadr.employee.core.util

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Short tactile feedback (the iOS `UINotificationFeedbackGenerator` / `UIImpactFeedbackGenerator`). */
object Haptics {
    private var vibrator: Vibrator? = null

    fun init(context: Context) {
        vibrator = if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION") context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun predefined(effect: Int, fallbackMs: Long) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) v.vibrate(VibrationEffect.createPredefined(effect))
            else v.vibrate(VibrationEffect.createOneShot(fallbackMs, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    fun success() = predefined(VibrationEffect.EFFECT_DOUBLE_CLICK, 20)
    fun warning() = predefined(VibrationEffect.EFFECT_HEAVY_CLICK, 30)
    fun error() = predefined(VibrationEffect.EFFECT_HEAVY_CLICK, 40)
    fun tap() = predefined(VibrationEffect.EFFECT_TICK, 10)
    fun selection() = predefined(VibrationEffect.EFFECT_TICK, 8)
}
