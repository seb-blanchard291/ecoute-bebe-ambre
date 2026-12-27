package fr.ambre.babyphone

import android.os.Build
import android.telecom.Call
import android.telecom.InCallService

class CompanionCallService : InCallService() {

    override fun onCallAdded(call: Call) {
        instance = this
        Diagnostics.log("COMPANION call added state=${call.state()}")
        if (Prefs.speakerForNextCall(this)) {
            setSpeakerRoute(true)
        }
    }

    override fun onCallRemoved(call: Call) {
        Diagnostics.log("COMPANION call removed")
        if (calls.isEmpty()) {
            instance = null
        }
    }

    fun setSpeakerRoute(on: Boolean) {
        val route = if (on) {
            InCallService.ROUTE_SPEAKER
        } else if (Build.VERSION.SDK_INT >= 31) {
            InCallService.ROUTE_WIRED_OR_EARPIECE
        } else {
            InCallService.ROUTE_EARPIECE
        }
        Diagnostics.log("COMPANION setAudioRoute(${routeName(route)})")
        try {
            setAudioRoute(route)
        } catch (e: Exception) {
            Diagnostics.log("COMPANION setAudioRoute failed: ${e.javaClass.simpleName} ${e.message}")
        }
    }

    private fun routeName(route: Int): String = when (route) {
        InCallService.ROUTE_SPEAKER -> "SPEAKER"
        InCallService.ROUTE_EARPIECE -> "EARPIECE"
        InCallService.ROUTE_BLUETOOTH -> "BLUETOOTH"
        InCallService.ROUTE_WIRED_OR_EARPIECE -> "WIRED_OR_EARPIECE"
        else -> "$route"
    }

    companion object {
        @Volatile
        var instance: CompanionCallService? = null
    }
}
