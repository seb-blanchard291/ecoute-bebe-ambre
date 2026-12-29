package fr.ambre.babyphone

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import java.util.Locale

class CommandProcessor(private val context: Context, private val senderNumber: String) {

    fun handle(smsBody: String): String? {
        val tokens = smsBody.trim().split(WHITESPACE)
        if (tokens.isEmpty() || tokens[0].isEmpty()) return null

        if (!Prefs.checkPin(context, tokens[0])) return null

        val action = tokens.getOrNull(1)?.uppercase(Locale.ROOT) ?: return help()
        val args = tokens.drop(2)

        return when (action) {
            "HELP" -> help()
            "ADD" -> add(args)
            "REMOVE" -> remove(args)
            "LIST" -> list()
            "MODE" -> mode(args)
            "STATUS" -> status()
            "AUTOANSWER" -> autoanswer(args)
            else -> context.getString(R.string.sms_unknown_command, action)
        }
    }

    private fun help(): String = context.getString(R.string.sms_help)

    private fun parseOnOff(args: List<String>): Boolean? {
        val value = args.firstOrNull()?.uppercase(Locale.ROOT) ?: return null
        return when (value) {
            "ON", "OUI", "1", "TRUE" -> true
            "OFF", "NON", "0", "FALSE" -> false
            else -> null
        }
    }

    private fun add(args: List<String>): String {
        val number = args.joinToString(separator = "").trim()
        if (number.none { it.isDigit() }) {
            return context.getString(R.string.sms_invalid_argument, "ADD <numéro>")
        }
        Prefs.addApprovedNumber(context, number)
        return context.getString(R.string.sms_added, number)
    }

    private fun remove(args: List<String>): String {
        val number = args.joinToString(separator = "").trim()
        if (number.none { it.isDigit() }) {
            return context.getString(R.string.sms_invalid_argument, "REMOVE <numéro>")
        }
        val match = Prefs.approvedNumbers(context).firstOrNull {
            PhoneNumberUtils.compare(context, it, number)
        }
        if (match == null || !Prefs.removeApprovedNumber(context, match)) {
            return context.getString(R.string.sms_remove_failed, number)
        }
        return context.getString(R.string.sms_removed, match)
    }

    private fun list(): String {
        val numbers = Prefs.approvedNumbers(context)
        if (numbers.isEmpty()) {
            return context.getString(R.string.sms_list_empty)
        }
        return context.getString(R.string.sms_list_header) + "\n" +
            numbers.sorted().joinToString(separator = "\n")
    }

    private fun mode(args: List<String>): String {
        val token = args.firstOrNull()?.uppercase(Locale.ROOT)
            ?: return context.getString(R.string.sms_invalid_argument, MODE_USAGE)
        val newMode = when (token) {
            "APPROVED", "APPROUVE", "APPROUVER" -> Prefs.MODE_APPROVED
            "ALL", "TOUS" -> Prefs.MODE_ALL
            "CONTACTS", "CONTACT" -> Prefs.MODE_CONTACTS
            "STARRED", "FAVORIS", "FAVORITES", "FAV" -> Prefs.MODE_STARRED
            else -> return context.getString(R.string.sms_invalid_argument, MODE_USAGE)
        }
        Prefs.setAnswerMode(context, newMode)
        val label = when (newMode) {
            Prefs.MODE_ALL -> context.getString(R.string.sms_status_mode_all)
            Prefs.MODE_CONTACTS -> context.getString(R.string.sms_status_mode_contacts)
            Prefs.MODE_STARRED -> context.getString(R.string.sms_status_mode_starred)
            else -> context.getString(R.string.sms_status_mode_approved)
        }
        val reply = context.getString(R.string.sms_mode_changed, label)
        if ((newMode == Prefs.MODE_CONTACTS || newMode == Prefs.MODE_STARRED) &&
            !hasContactsPermission()
        ) {
            return reply + "\n" + context.getString(R.string.sms_mode_needs_contacts)
        }
        return reply
    }

    private fun hasContactsPermission(): Boolean =
        context.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED


    private fun autoanswer(args: List<String>): String {
        val value = parseOnOff(args)
            ?: return context.getString(R.string.sms_invalid_argument, "AUTOANSWER ON/OFF")
        Prefs.setAutoAnswerEnabled(context, value)
        return context.getString(
            if (value) R.string.sms_autoanswer_on else R.string.sms_autoanswer_off
        )
    }

    private fun status(): String {
        val batteryManager =
            context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val level = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

        val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val chargeStatus = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = chargeStatus == BatteryManager.BATTERY_STATUS_CHARGING ||
            chargeStatus == BatteryManager.BATTERY_STATUS_FULL

        val telephonyManager =
            context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        val operator = telephonyManager.networkOperatorName ?: ""
        val dataState = when (telephonyManager.dataState) {
            TelephonyManager.DATA_CONNECTED -> context.getString(R.string.sms_status_data_connected)
            else -> context.getString(R.string.sms_status_data_disconnected)
        }

        val autoAnswer = if (Prefs.autoAnswerEnabled(context)) {
            context.getString(R.string.sms_status_on)
        } else {
            context.getString(R.string.sms_status_off)
        }
        val answerMode = when (Prefs.answerMode(context)) {
            Prefs.MODE_ALL -> context.getString(R.string.sms_status_mode_all)
            Prefs.MODE_CONTACTS -> context.getString(R.string.sms_status_mode_contacts)
            Prefs.MODE_STARRED -> context.getString(R.string.sms_status_mode_starred)
            else -> context.getString(R.string.sms_status_mode_approved)
        }
        val busyBehavior = if (Prefs.answerNewCallWhenBusy(context)) {
            context.getString(R.string.sms_status_busy_answer)
        } else {
            context.getString(R.string.sms_status_busy_ignore)
        }
        val approvedCount = Prefs.approvedNumbers(context).size

        return context.getString(
            R.string.sms_status,
            level,
            context.getString(if (charging) R.string.sms_status_charging else R.string.sms_status_on_battery),
            operator.ifEmpty { context.getString(R.string.sms_status_unknown_operator) },
            dataState,
            autoAnswer,
            answerMode,
            busyBehavior,
            approvedCount
        )
    }

    companion object {
        private val WHITESPACE = Regex("\\s+")
        private const val MODE_USAGE = "MODE APPROVED / ALL / CONTACTS / STARRED"
    }
}
