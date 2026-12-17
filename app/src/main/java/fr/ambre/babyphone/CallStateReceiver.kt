package fr.ambre.babyphone

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.telecom.TelecomManager
import android.telephony.TelephonyManager

class CallStateReceiver : BroadcastReceiver() {

    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> maybeAnswerCall(context, intent)
            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                if (Prefs.speakerForNextCall(context)) {
                    enableSpeakerDelayed(audioManager)
                }
            }
            TelephonyManager.EXTRA_STATE_IDLE -> disableSpeaker(audioManager)
        }
    }

    @SuppressLint("MissingPermission")
    private fun maybeAnswerCall(context: Context, intent: Intent) {
        if (!Prefs.autoAnswerEnabled(context)) return

        if (!Prefs.answerAllCallers(context)) {
            val incoming = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
            if (incoming.isNullOrEmpty()) return
            val normalized = normalizeNumber(incoming)
            if (normalized.isEmpty() || normalized !in Prefs.approvedNumbers(context)) return
        }

        val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        telecomManager.acceptRingingCall()
    }

    @Suppress("DEPRECATION")
    private fun enableSpeakerDelayed(audioManager: AudioManager) {
        Handler(Looper.getMainLooper()).postDelayed({
            audioManager.setSpeakerphoneOn(true)
        }, SPEAKER_DELAY_MS)
    }

    @Suppress("DEPRECATION")
    private fun disableSpeaker(audioManager: AudioManager) {
        Handler(Looper.getMainLooper()).postDelayed({
            audioManager.setSpeakerphoneOn(false)
        }, SPEAKER_DELAY_MS)
    }

    companion object {
        private const val SPEAKER_DELAY_MS = 800L
    }
}
