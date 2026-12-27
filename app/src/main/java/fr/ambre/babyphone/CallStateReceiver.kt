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
                Diagnostics.log(
                    "CALL OFFHOOK nextspk=${Prefs.speakerForNextCall(context)} " +
                        Diagnostics.audioState(audioManager)
                )
                if (Prefs.speakerForNextCall(context)) {
                    scheduleSpeakerEnable(context)
                }
            }
            TelephonyManager.EXTRA_STATE_IDLE -> {
                Diagnostics.log("CALL IDLE " + Diagnostics.audioState(audioManager))
                scheduleSpeakerDisable(context)
            }
        }
    }

    private fun maybeAnswerCall(context: Context, intent: Intent, audioManager: AudioManager) {
        val incoming = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
        Diagnostics.log(
            "CALL RINGING from=${Diagnostics.maskNumber(incoming)} " +
                Diagnostics.audioState(audioManager)
        )

        if (!Prefs.autoAnswerEnabled(context)) {
            Diagnostics.log("answering skipped: auto-answer off")
            return
        }

        val callInProgress = audioManager.mode == AudioManager.MODE_IN_CALL ||
            audioManager.mode == AudioManager.MODE_IN_COMMUNICATION
        if (callInProgress && !Prefs.answerNewCallWhenBusy(context)) {
            Diagnostics.log("answering skipped: call already in progress")
            return
        }

        if (!numberMatches(context, incoming)) {
            Diagnostics.log("answering skipped: caller not allowed")
            return
        }

        if (Prefs.speakerForNextCall(context)) {
            audioManager.setSpeakerphoneOn(true)
            Diagnostics.log(
                "pre-answer speaker attempt: " + Diagnostics.audioState(audioManager)
            )
        }

        Diagnostics.log("answering: acceptRingingCall")
        val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        telecomManager.acceptRingingCall()
    }

    private fun numberMatches(context: Context, incoming: String?): Boolean {
        return when (Prefs.answerMode(context)) {
            Prefs.MODE_ALL -> {
                Diagnostics.log("filter mode=all -> allowed")
                true
            }
            Prefs.MODE_CONTACTS -> {
                val match = isInAnyContact(context, incoming)
                Diagnostics.log("filter mode=contacts -> $match")
                match
            }
            Prefs.MODE_STARRED -> {
                val match = isStarredContact(context, incoming)
                Diagnostics.log("filter mode=starred -> $match")
                match
            }
            else -> {
                if (incoming.isNullOrEmpty()) {
                    Diagnostics.log("filter mode=approved -> no caller number in broadcast")
                    return false
                }
                val approved = Prefs.approvedNumbers(context)
                val match = approved.firstOrNull {
                    PhoneNumberUtils.compare(context, it, incoming)
                }
                Diagnostics.log(
                    "filter mode=approved from=${Diagnostics.maskNumber(incoming)} " +
                        "-> ${if (match != null) "allowed ($match)" else "denied (${approved.size} stored)"}"
                )
                match != null
            }
        }
    }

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

    private fun scheduleSpeakerEnable(context: Context) {
        val handler = Handler(Looper.getMainLooper())
        SpeakerController.ENABLE_ATTEMPT_DELAYS_MS.forEach { delay ->
            handler.postDelayed({
                SpeakerController.setSpeaker(context, true, requireCall = true, source = "nextspk")
            }, delay)
        }
    }

    private fun scheduleSpeakerDisable(context: Context) {
        Handler(Looper.getMainLooper()).postDelayed({
            SpeakerController.setSpeaker(context, false, requireCall = false, source = "hangup")
        }, SPEAKER_OFF_DELAY_MS)
    }

    companion object {
        private const val SPEAKER_OFF_DELAY_MS = 800L
    }
}
