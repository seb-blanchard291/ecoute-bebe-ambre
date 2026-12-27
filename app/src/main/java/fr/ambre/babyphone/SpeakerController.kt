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

    fun setSpeaker(
        context: Context,
        on: Boolean,
        requireCall: Boolean,
        source: String
    ): Boolean {
        val audioManager =
            context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val inCall = isInCall(audioManager)
        Diagnostics.log(
            "SPK<$source> request on=$on requireCall=$requireCall inCall=$inCall " +
                Diagnostics.audioState(audioManager)
        )
        if (requireCall && !inCall) {
            Diagnostics.log("SPK<$source> refused: no active call")
            return false
        }

        SpeakerAccessibilityService.requestSpeaker(on, source)

        CompanionCallService.instance?.let { companion ->
            Diagnostics.log("SPK<$source> routing via call companion")
            companion.setSpeakerRoute(on)
            return true
        }

        scheduleAttempts(context, on, source)
        return true
    }

    private fun scheduleAttempts(context: Context, on: Boolean, source: String) {
        val handler = Handler(Looper.getMainLooper())
        val delays = if (on) ENABLE_ATTEMPT_DELAYS_MS else DISABLE_ATTEMPT_DELAYS_MS
        delays.forEachIndexed { index, delay ->
            handler.postDelayed({
                applyDesiredState(context, on, level(index, on), source, delay)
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

    private fun applyDesiredState(
        context: Context,
        on: Boolean,
        level: Int,
        source: String,
        delay: Long
    ) {
        val audioManager =
            context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        if (audioManager.isSpeakerphoneOn == on && level == 0) {
            Diagnostics.log(
                "SPK<$source> t+${delay}ms L$level already ${stateLabel(audioManager)}"
            )
            return
        }

        val before = Diagnostics.audioState(audioManager)
        when (level) {
            0 -> {
                stopBluetoothSco(audioManager)
                applyPlain(audioManager, on)
            }
            1 -> {
                if (on) {
                    if (audioManager.mode != AudioManager.MODE_IN_CALL) {
                        audioManager.mode = AudioManager.MODE_IN_CALL
                        Diagnostics.log("SPK<$source> forced mode=IN_CALL")
                    }
                } else if (Build.VERSION.SDK_INT >= 31) {
                    audioManager.clearCommunicationDevice()
                    Diagnostics.log("SPK<$source> cleared communication device")
                }
                applyPlain(audioManager, on)
            }
            else -> {
                if (Build.VERSION.SDK_INT >= 31) {
                    applyCommunicationDevice(audioManager, on, source)
                } else {
                    if (audioManager.mode != AudioManager.MODE_IN_CALL) {
                        audioManager.mode = AudioManager.MODE_IN_CALL
                    }
                    applyPlain(audioManager, on)
                }
            }
        }
        Diagnostics.log(
            "SPK<$source> t+${delay}ms L$level on=$on before[$before] after[${Diagnostics.audioState(audioManager)}]"
        )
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

    private fun applyCommunicationDevice(
        audioManager: AudioManager,
        on: Boolean,
        source: String
    ) {
        if (!on) {
            audioManager.clearCommunicationDevice()
            if (audioManager.mode == AudioManager.MODE_IN_COMMUNICATION) {
                audioManager.mode = AudioManager.MODE_IN_CALL
            }
            applyPlain(audioManager, false)
            return
        }

        val devices = audioManager.availableCommunicationDevices
        val speaker = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        }
        if (speaker == null) {
            Diagnostics.log(
                "SPK<$source> no builtin speaker among comm devices " +
                    "[${devices.joinToString(",") { deviceTypeName(it.type) }}]"
            )
            return
        }

        if (audioManager.mode != AudioManager.MODE_IN_COMMUNICATION) {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            Diagnostics.log("SPK<$source> switched mode=IN_COMMUNICATION")
        }
        val applied = audioManager.setCommunicationDevice(speaker)
        Diagnostics.log(
            "SPK<$source> setCommunicationDevice(${deviceTypeName(speaker.type)}) -> $applied " +
                "active=${audioManager.communicationDevice?.let { deviceTypeName(it.type) }}"
        )
    }

    private fun stateLabel(audioManager: AudioManager): String =
        if (audioManager.isSpeakerphoneOn) "spk=ON" else "spk=OFF"

    private fun deviceTypeName(type: Int): String = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "SPEAKER"
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "EARPIECE"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "BT_SCO"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "BT_A2DP"
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "WIRED_HEADSET"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "WIRED_HEADPHONES"
        AudioDeviceInfo.TYPE_TELEPHONY -> "TELEPHONY"
        else -> "TYPE_$type"
    }

    val ENABLE_ATTEMPT_DELAYS_MS = longArrayOf(300, 1000, 2000, 4000)
    private val DISABLE_ATTEMPT_DELAYS_MS = longArrayOf(800, 2000)
}
