package fr.ambre.babyphone

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.telephony.SmsManager

class SmsCommandReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val sender = messages.firstOrNull()?.originatingAddress ?: return
        if (sender.isNullOrEmpty()) return

        val body = messages.joinToString(separator = "") { it.messageBody ?: "" }
        val reply = CommandProcessor(context, sender).handle(body)

        if (!reply.isNullOrEmpty()) {
            sendSms(context, sender, reply)
        }
    }

    private fun sendSms(context: Context, destination: String, message: String) {
        val smsManager = getSmsManager(context) ?: return

        if (message.length <= SMS_SINGLE_PART_LIMIT) {
            smsManager.sendTextMessage(destination, null, message, null, null)
        } else {
            val parts = smsManager.divideMessage(message)
            smsManager.sendMultipartTextMessage(destination, null, parts, null, null)
        }
    }

    @Suppress("DEPRECATION")
    private fun getSmsManager(context: Context): SmsManager? {
        return if (android.os.Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(SmsManager::class.java)
        } else {
            SmsManager.getDefault()
        }
    }

    companion object {
        private const val SMS_SINGLE_PART_LIMIT = 160
    }
}
