package com.example.wordguard

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class GuardService : AccessibilityService() {

    // EDIT THIS LIST. Write words in plain lowercase letters/digits only,
    // no spaces or punctuation. Matching ignores case, spaces, dots and leetspeak.
    private val blockedWords = listOf(
        "discordgg",        // matches discord.gg/... invite links
        "discordcominvite", // matches discord.com/invite/...
        "examplebadword"
    )

    // What happens on a match.
    private val scrambleText = true
    private val goHome = true

    private var lastActionMs = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) return
        if (event.isPassword) return

        // Debounce so our own text change doesn't re-trigger us.
        val now = System.currentTimeMillis()
        if (now - lastActionMs < 700) return

        val text = event.text.joinToString("") { it ?: "" }
        if (text.isEmpty() || !containsBlocked(text)) return

        lastActionMs = now
        if (scrambleText) scramble(event.source)
        if (goHome) performGlobalAction(GLOBAL_ACTION_HOME)
    }

    private fun containsBlocked(raw: String): Boolean {
        val clean = raw.lowercase()
            .map { LEET[it] ?: it }
            .filter { it.isLetterOrDigit() }
            .joinToString("")
        return blockedWords.any { clean.contains(it) }
    }

    private fun scramble(node: AccessibilityNodeInfo?) {
        node ?: return
        val original = node.text?.toString() ?: return
        // Shuffle until the result no longer contains a blocked word.
        var result = original
        repeat(10) {
            result = original.toList().shuffled().joinToString("")
            if (!containsBlocked(result)) return@repeat
        }
        if (containsBlocked(result)) result = "#".repeat(original.length)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, result)
        }
        node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    override fun onInterrupt() {}

    companion object {
        private val LEET = mapOf(
            '0' to 'o', '1' to 'i', '3' to 'e', '4' to 'a',
            '5' to 's', '7' to 't', '@' to 'a', '$' to 's', '!' to 'i'
        )
    }
}
