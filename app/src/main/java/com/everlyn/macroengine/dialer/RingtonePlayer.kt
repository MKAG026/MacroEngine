package com.everlyn.macroengine.dialer

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * IMPORTANT: once this app is set as the default dialer, Android no longer
 * plays the ringtone for incoming calls on its own -- the previous system
 * dialer app was responsible for that, and now this app is. Skipping this
 * would mean incoming calls silently show on screen with no ring or vibration
 * at all, which is worse than doing nothing.
 */
class RingtonePlayer(private val context: Context) {
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null

    fun start() {
        stop() // guard against double-start

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        // Respect the phone's actual ring/vibrate/silent state rather than
        // forcing sound -- if the user has the phone on silent or vibrate-only,
        // an automation app overriding that would be a bug, not a feature.
        when (audioManager.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> {
                val uri = RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE)
                if (uri != null) {
                    ringtone = RingtoneManager.getRingtone(context, uri).apply {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                            audioAttributes = AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        }
                        isLooping = true
                        play()
                    }
                }
                maybeVibrate(audioManager)
            }
            AudioManager.RINGER_MODE_VIBRATE -> maybeVibrate(audioManager)
            AudioManager.RINGER_MODE_SILENT -> { /* respect silent mode: no sound, no vibration */ }
        }
    }

    private fun maybeVibrate(audioManager: AudioManager) {
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        val pattern = longArrayOf(0, 1000, 1000) // ring-like pulse, repeats
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 1))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(pattern, 1)
        }
    }

    fun stop() {
        ringtone?.stop()
        ringtone = null
        vibrator?.cancel()
        vibrator = null
    }
}
