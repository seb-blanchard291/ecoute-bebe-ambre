package fr.ambre.babyphone

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

class CallStateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> maybeAnswerCall(context, intent, audioManager)
            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                if (Prefs.speakerForNextCall(context)) {
                    enableSpeakerWithRetries(audioManager)
                }
            }
            TelephonyManager.EXTRA_STATE_IDLE -> disableSpeakerDelayed(audioManager)
        }
    }

    private fun maybeAnswerCall(context: Context, intent: Intent, audioManager: AudioManager) {
        if (!Prefs.autoAnswerEnabled(context)) return

        val callInProgress = audioManager.mode == AudioManager.MODE_IN_CALL ||
            audioManager.mode == AudioManager.MODE_IN_COMMUNICATION
        if (callInProgress && !Prefs.answerNewCallWhenBusy(context)) return

        if (!numberMatches(context, intent)) return

        val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        telecomManager.acceptRingingCall()
    }

    private fun numberMatches(context: Context, intent: Intent): Boolean {
        return when (Prefs.answerMode(context)) {
            Prefs.MODE_ALL -> true
            Prefs.MODE_CONTACTS -> isInAnyContact(context, incomingNumber(intent))
            Prefs.MODE_STARRED -> isStarredContact(context, incomingNumber(intent))
            else -> {
                val incoming = incomingNumber(intent)
                if (incoming.isNullOrEmpty()) return false
                Prefs.approvedNumbers(context).any {
                    PhoneNumberUtils.compare(context, it, incoming)
                }
            }
        }
    }

    private fun incomingNumber(intent: Intent): String? =
        intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)

    private fun isInAnyContact(context: Context, incoming: String?): Boolean {
        if (incoming.isNullOrEmpty() || !hasContactsPermission(context)) return false
        val uri = contactLookupUri(incoming)
        context.contentResolver.query(
            uri,
            arrayOf(ContactsContract.PhoneLookup._ID),
            null,
            null,
            null
        )?.use { cursor -> return cursor.count > 0 }
        return false
    }

    private fun isStarredContact(context: Context, incoming: String?): Boolean {
        if (incoming.isNullOrEmpty() || !hasContactsPermission(context)) return false
        val uri = contactLookupUri(incoming)
        context.contentResolver.query(
            uri,
            arrayOf(ContactsContract.PhoneLookup.STARRED),
            null,
            null,
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                if (cursor.getInt(0) != 0) return true
            }
        }
        return false
    }

    private fun contactLookupUri(number: String): Uri =
        Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(number)
        )

    private fun hasContactsPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

    private fun enableSpeakerWithRetries(audioManager: AudioManager) {
        val handler = Handler(Looper.getMainLooper())
        SPEAKER_RETRY_DELAYS_MS.forEach { delay ->
            handler.postDelayed({ tryEnableSpeaker(audioManager) }, delay)
        }
    }

    @Suppress("DEPRECATION")
    private fun tryEnableSpeaker(audioManager: AudioManager) {
        if (audioManager.mode != AudioManager.MODE_IN_CALL) return
        if (!audioManager.isSpeakerphoneOn) {
            audioManager.setSpeakerphoneOn(true)
        }
    }

    @Suppress("DEPRECATION")
    private fun disableSpeakerDelayed(audioManager: AudioManager) {
        Handler(Looper.getMainLooper()).postDelayed({
            audioManager.setSpeakerphoneOn(false)
        }, SPEAKER_OFF_DELAY_MS)
    }

    companion object {
        private val SPEAKER_RETRY_DELAYS_MS = longArrayOf(500, 1500, 3000)
        private const val SPEAKER_OFF_DELAY_MS = 800L
    }
}
