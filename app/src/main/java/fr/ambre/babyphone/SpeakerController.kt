package fr.ambre.babyphone

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper

object SpeakerController {

    fun isInCall(audioManager: AudioManager): Boolean =
        audioManager.mode == AudioManager.MODE_IN_CALL ||
            audioManager.mode == AudioManager.MODE_IN_COMMUNICATION

    fun setSpeaker(context: Context, on: Boolean, requireCall: Boolean): Boolean {
        val audioManager =
            context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (requireCall && !isInCall(audioManager)) return false

        scheduleAttempts(context, on)
        return true
    }

    private fun scheduleAttempts(context: Context, on: Boolean) {
        val handler = Handler(Looper.getMainLooper())
        val delays = if (on) ENABLE_ATTEMPT_DELAYS_MS else DISABLE_ATTEMPT_DELAYS_MS
        delays.forEachIndexed { index, delay ->
            handler.postDelayed({
                applyDesiredState(context, on, level(index, on))
            }, delay)
        }
    }

    private fun level(attempt: Int, on: Boolean): Int = when {
        on -> when (attempt) {
            0 -> 0
            1 -> 0
            2 -> 1
            else -> 2
        }
        else -> if (attempt == 0) 0 else 1
    }

    private fun applyDesiredState(context: Context, on: Boolean, level: Int) {
        val audioManager =
            context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        if (audioManager.isSpeakerphoneOn == on && level == 0) return

        when (level) {
            0 -> {
                stopBluetoothSco(audioManager)
                applyPlain(audioManager, on)
            }
            1 -> {
                if (on) {
                    if (audioManager.mode != AudioManager.MODE_IN_CALL) {
                        audioManager.mode = AudioManager.MODE_IN_CALL
                    }
                } else if (Build.VERSION.SDK_INT >= 31) {
                    audioManager.clearCommunicationDevice()
                }
                applyPlain(audioManager, on)
            }
            else -> {
                if (Build.VERSION.SDK_INT >= 31) {
                    applyCommunicationDevice(audioManager, on)
                } else {
                    if (audioManager.mode != AudioManager.MODE_IN_CALL) {
                        audioManager.mode = AudioManager.MODE_IN_CALL
                    }
                    applyPlain(audioManager, on)
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun applyPlain(audioManager: AudioManager, on: Boolean) {
        audioManager.setSpeakerphoneOn(on)
    }

    @Suppress("DEPRECATION")
    private fun stopBluetoothSco(audioManager: AudioManager) {
        try {
            audioManager.setBluetoothScoOn(false)
            audioManager.stopBluetoothSco()
        } catch (_: Exception) {
        }
    }

    private fun applyCommunicationDevice(audioManager: AudioManager, on: Boolean) {
        if (!on) {
            audioManager.clearCommunicationDevice()
            if (audioManager.mode == AudioManager.MODE_IN_COMMUNICATION) {
                audioManager.mode = AudioManager.MODE_IN_CALL
            }
            applyPlain(audioManager, false)
            return
        }

        val speaker = audioManager.availableCommunicationDevices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        } ?: return

        if (audioManager.mode != AudioManager.MODE_IN_COMMUNICATION) {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        }
        audioManager.setCommunicationDevice(speaker)
    }

    private val ENABLE_ATTEMPT_DELAYS_MS = longArrayOf(300, 1000, 2000, 4000)
    private val DISABLE_ATTEMPT_DELAYS_MS = longArrayOf(800, 2000)
}
