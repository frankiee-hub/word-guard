package com.example.wordguard

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class GuardService : AccessibilityService() {

    private var last = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) return
        if (event.isPassword) return

        // Debounce so our own edit doesn't re-trigger us.
        val now = System.currentTimeMillis()
        if (now - last < 700) return

        val text = event.text.joinToString("") { it.toString() }
        if (text.isEmpty()) return

        val words = Prefs.words(this)
        if (!hit(text, words)) return

        last = now
        if (Prefs.scramble(this)) scramble(event.source, words)
        if (Prefs.goHome(this)) performGlobalAction(GLOBAL_ACTION_HOME)
    }

    private fun hit(raw: String, words: List<String>): Boolean {
        val clean = Prefs.normalize(raw)
        return words.any { clean.contains(it) }
    }

    private fun scramble(node: AccessibilityNodeInfo?, words: List<String>) {
        node ?: return
        val original = node.text?.toString() ?: return
        var result = "#".repeat(original.length)
        for (i in 1..10) {
            val s = original.toList().shuffled().joinToString("")
            if (!hit(s, words)) { result = s; break }
        }
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, result)
        }
        node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    override fun onInterrupt() {}
}
