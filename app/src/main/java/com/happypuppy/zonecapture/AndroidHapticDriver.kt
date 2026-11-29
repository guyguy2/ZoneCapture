package com.happypuppy.zonecapture

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.happypuppy.zonecapture.audio.HapticDriver
import com.happypuppy.zonecapture.audio.HapticKind

class AndroidHapticDriver(
    context: Context,
) : HapticDriver {
    private val vibrator: Vibrator? = try {
        val manager = context.getSystemService(VibratorManager::class.java)
        manager?.defaultVibrator?.takeIf { it.hasVibrator() }
    } catch (_: Throwable) {
        null
    }

    override fun trigger(kind: HapticKind) {
        val vib = vibrator ?: return
        val (durationMs, amplitude) = when (kind) {
            HapticKind.UI_TAP -> 12L to 80
            HapticKind.TRAIL_START -> 14L to 90
            HapticKind.CAPTURE_SMALL -> 20L to 120
            HapticKind.CAPTURE_BIG -> 36L to 200
            HapticKind.DANGER -> 18L to 140
            HapticKind.LIFE_LOST -> 55L to 255
            HapticKind.LEVEL_CLEAR -> 42L to 210
        }
        try {
            vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
        } catch (_: Throwable) {
            // Ignore hardware/permission vibration failures.
        }
    }
}
