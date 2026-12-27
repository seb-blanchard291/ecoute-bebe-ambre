package fr.ambre.babyphone

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class SpeakerAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        instance = this
        Diagnostics.log("A11Y service connected")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) {
            instance = null
        }
        Diagnostics.log("A11Y service unbound")
        return super.onUnbind(intent)
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || pendingSpeaker == null) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) {
            return
        }

        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (!SpeakerController.isInCall(audioManager)) return

        val root = rootInActiveWindow ?: return
        val on = pendingSpeaker == true

        val node = findSpeakerNode(root, on)
        if (node != null) {
            val label = describeNode(node)
            val clicked = node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            Diagnostics.log("A11Y speaker node $label click=$clicked wanted=$on")
            if (clicked) {
                pendingSpeaker = null
            }
            return
        }

        if (!dumpedForCall) {
            dumpedForCall = true
            Diagnostics.log("A11Y no speaker node found; window=${event.packageName}")
            logClickableNodes(root)
        }
    }

    private fun findSpeakerNode(root: AccessibilityNodeInfo, on: Boolean): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0

        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val node = queue.removeFirst()
            visited++

            val matches = matchesSpeaker(node)
            val selected = node.isSelected
            if (matches && node.isClickable && selected != on) {
                return node
            }

            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private fun matchesSpeaker(node: AccessibilityNodeInfo): Boolean {
        val haystack = listOfNotNull(
            node.viewIdResourceName,
            node.contentDescription?.toString(),
            node.text?.toString()
        ).joinToString(" ").lowercase()

        return KEYWORDS.any { haystack.contains(it) }
    }

    private fun logClickableNodes(root: AccessibilityNodeInfo) {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        var logged = 0

        while (queue.isNotEmpty() && visited < MAX_NODES && logged < MAX_LOGGED) {
            val node = queue.removeFirst()
            visited++
            if (node.isClickable || node.isCheckable || node.isSelected) {
                Diagnostics.log("A11Y node ${describeNode(node)}")
                logged++
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        if (logged == 0) {
            Diagnostics.log("A11Y no clickable nodes in window")
        }
    }

    private fun describeNode(node: AccessibilityNodeInfo): String {
        val id = node.viewIdResourceName?.substringAfter('/') ?: "no-id"
        val desc = node.contentDescription?.toString()
        val text = node.text?.toString()
        return "$id sel=${node.isSelected}" +
            (desc?.let { " desc=\"$it\"" } ?: "") +
            (text?.let { " text=\"$it\"" } ?: "")
    }

    companion object {
        @Volatile
        var instance: SpeakerAccessibilityService? = null

        @Volatile
        var pendingSpeaker: Boolean? = null

        private var dumpedForCall = false
        private val KEYWORDS = listOf("speaker", "haut-parleur", "haut parleur")
        private const val MAX_NODES = 300
        private const val MAX_LOGGED = 40

        fun requestSpeaker(on: Boolean, source: String) {
            pendingSpeaker = on
            dumpedForCall = false
            Diagnostics.log("A11Y pending speaker=$on from $source bound=${instance != null}")
        }
    }
}
