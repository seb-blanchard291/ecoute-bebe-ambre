package fr.ambre.babyphone

import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest

object Prefs {

    private const val FILE = "ambre_prefs"
    private const val KEY_PIN_HASH = "pin_hash"
    private const val KEY_AUTOANSWER = "autoanswer_enabled"
    private const val KEY_ANSWER_ALL = "answer_all_callers"
    private const val KEY_NEXTSPK = "nextspk_enabled"
    private const val KEY_APPROVED = "approved_numbers"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun hashPin(pin: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(pin.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    fun isPinSet(context: Context): Boolean = prefs(context).contains(KEY_PIN_HASH)

    fun checkPin(context: Context, pin: String): Boolean =
        prefs(context).getString(KEY_PIN_HASH, null) == hashPin(pin)

    fun setPin(context: Context, pin: String) {
        prefs(context).edit().putString(KEY_PIN_HASH, hashPin(pin)).commit()
    }

    fun autoAnswerEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTOANSWER, false)

    fun setAutoAnswerEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTOANSWER, value).commit()
    }

    fun answerAllCallers(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ANSWER_ALL, false)

    fun setAnswerAllCallers(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_ANSWER_ALL, value).commit()
    }

    fun speakerForNextCall(context: Context): Boolean =
        prefs(context).getBoolean(KEY_NEXTSPK, false)

    fun setSpeakerForNextCall(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_NEXTSPK, value).commit()
    }

    fun approvedNumbers(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_APPROVED, emptySet()).orEmpty()

    fun addApprovedNumber(context: Context, number: String): Boolean {
        val numbers = approvedNumbers(context) + number
        return prefs(context).edit().putStringSet(KEY_APPROVED, numbers).commit()
    }

    fun removeApprovedNumber(context: Context, number: String): Boolean {
        val numbers = approvedNumbers(context) - number
        return prefs(context).edit().putStringSet(KEY_APPROVED, numbers).commit()
    }
}

fun normalizeNumber(raw: String): String = raw.filter { it.isDigit() }
