package fr.ambre.babyphone

import android.content.Context
import android.media.AudioManager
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

        applySpeaker(audioManager, on)

        if (on) {
            Handler(Looper.getMainLooper()).postDelayed({
                if (isInCall(audioManager) && !audioManager.isSpeakerphoneOn) {
                    forceSpeaker(audioManager, true)
                }
            }, VERIFY_DELAY_MS)
        }
        return true
    }

    @Suppress("DEPRECATION")
    private fun applySpeaker(audioManager: AudioManager, on: Boolean) {
        audioManager.setSpeakerphoneOn(on)
    }

    @Suppress("DEPRECATION")
    private fun forceSpeaker(audioManager: AudioManager, on: Boolean) {
        if (audioManager.mode != AudioManager.MODE_IN_CALL) {
            audioManager.mode = AudioManager.MODE_IN_CALL
        }
        audioManager.setSpeakerphoneOn(on)
    }

    private const val VERIFY_DELAY_MS = 500L
}
