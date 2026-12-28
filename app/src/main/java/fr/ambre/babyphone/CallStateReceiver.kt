package fr.ambre.babyphone

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

class CallStateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        if (state != TelephonyManager.EXTRA_STATE_RINGING) return

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        maybeAnswerCall(context, intent, audioManager)
    }

    private fun maybeAnswerCall(context: Context, intent: Intent, audioManager: AudioManager) {
        val incoming = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)

        if (!Prefs.autoAnswerEnabled(context)) return

        val callInProgress = audioManager.mode == AudioManager.MODE_IN_CALL ||
            audioManager.mode == AudioManager.MODE_IN_COMMUNICATION
        if (callInProgress && !Prefs.answerNewCallWhenBusy(context)) return

        if (!numberMatches(context, incoming)) return

        val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        telecomManager.acceptRingingCall()
    }

    private fun numberMatches(context: Context, incoming: String?): Boolean {
        return when (Prefs.answerMode(context)) {
            Prefs.MODE_ALL -> true
            Prefs.MODE_CONTACTS -> isInAnyContact(context, incoming)
            Prefs.MODE_STARRED -> isStarredContact(context, incoming)
            else -> {
                if (incoming.isNullOrEmpty()) return false
                Prefs.approvedNumbers(context).any {
                    PhoneNumberUtils.compare(context, it, incoming)
                }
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
}
