package fr.ambre.babyphone

import android.media.AudioManager
import android.text.format.DateFormat

object Diagnostics {

    private const val MAX_ENTRIES = 60

    private val entries = ArrayDeque<String>()

    fun log(message: String) {
        val timestamp = DateFormat.format("HH:mm:ss", System.currentTimeMillis())
        synchronized(entries) {
            entries.addLast("$timestamp $message")
            while (entries.size > MAX_ENTRIES) {
                entries.removeFirst()
            }
        }
    }

    fun snapshot(): List<String> = synchronized(entries) { entries.toList() }

    fun tail(maxLines: Int): List<String> = synchronized(entries) {
        entries.takeLast(maxLines)
    }

    fun audioState(audioManager: AudioManager): String {
        val speaker = if (audioManager.isSpeakerphoneOn) "spk=ON" else "spk=OFF"
        val bluetooth = if (audioManager.isBluetoothScoOn) " sco=ON" else ""
        return "mode=${modeName(audioManager.mode)} $speaker$bluetooth"
    }

    private const val MODE_RINGING = 1

    fun modeName(mode: Int): String = when (mode) {
        AudioManager.MODE_NORMAL -> "NORMAL"
        MODE_RINGING -> "RINGING"
        AudioManager.MODE_IN_CALL -> "IN_CALL"
        AudioManager.MODE_IN_COMMUNICATION -> "IN_COMMUNICATION"
        else -> "UNKNOWN($mode)"
    }

    fun maskNumber(number: String?): String {
        if (number.isNullOrEmpty()) return "?"
        val digits = number.filter { it.isDigit() }
        return "…" + digits.takeLast(4)
    }
}
