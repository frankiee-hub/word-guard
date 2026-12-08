package com.example.wordguard

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

class GuardService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val type = event.eventType
        if (type != AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED &&
            type != AccessibilityEvent.TYPE_VIEW_FOCUSED) return

        val node = event.source ?: return
        if (node.isPassword) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return // never touch WordGuard's own screens

        // Learning mode: remember the chat box the parent taps/types in.
        if (Prefs.capturing(this)) {
            if (node.isEditable) {
                Prefs.addBox(
                    this,
                    Prefs.rule(
                        pkg,
                        node.viewIdResourceName ?: "",
                        node.className?.toString() ?: "",
                        node.hintText?.toString() ?: ""
                    )
                )
                Prefs.stopCapture(this)
                Toast.makeText(this, "WordGuard: chat box saved", Toast.LENGTH_LONG).show()
            }
            return
        }

        if (type != AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) return
        if (node.isShowingHintText) return
        val original = node.text?.toString() ?: return
        if (original.isEmpty()) return

        val box = findBox(node, pkg)

        // Fully disabled chat box: anything typed, pasted or dictated is removed at once.
        if (box != null && Prefs.boxLocked(box)) {
            setText(node, "", 0)
            return
        }

        if (Prefs.onlyBoxes(this) && box == null) return
        val words = Prefs.words(this)
        if (words.isEmpty()) return
        val fixed = distort(original, words) ?: return

        if (Prefs.scramble(this)) setText(node, fixed, node.textSelectionEnd)
        if (Prefs.goHome(this)) performGlobalAction(GLOBAL_ACTION_HOME)
    }

    private fun setText(node: AccessibilityNodeInfo, text: String, cursor: Int) {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        val p = if (cursor in 0..text.length) cursor else text.length
        val sel = Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, p)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, p)
        }
        node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, sel)
    }

    // The saved chat-box rule that matches this text box, or null.
    private fun findBox(node: AccessibilityNodeInfo, pkg: String): String? {
        val id = node.viewIdResourceName ?: ""
        val cls = node.className?.toString() ?: ""
        return Prefs.boxes(this).firstOrNull { r ->
            val p = r.split("|", limit = 5)
            p.size >= 4 && p[0] == pkg && p[2] == cls && (p[1].isEmpty() || p[1] == id)
        }
    }

    // Returns the text with every blocked word scrambled, or null if there is none.
    private fun distort(raw: String, words: List<String>): String? {
        val norm = StringBuilder()
        val idx = ArrayList<Int>() // normalized position -> position in raw
        raw.forEachIndexed { i, ch ->
            val n = Prefs.normChar(ch)
            if (n != null) { norm.append(n); idx.add(i) }
        }
        val clean = norm.toString()
        val chars = raw.toCharArray()
        var found = false
        for (w in words) {
            var from = 0
            while (true) {
                val p = clean.indexOf(w, from)
                if (p < 0) break
                found = true
                scrambleRange(chars, idx[p], idx[p + w.length - 1], w)
                from = p + 1
            }
        }
        return if (found) String(chars) else null
    }

    private fun scrambleRange(chars: CharArray, a: Int, b: Int, word: String) {
        val seg = chars.copyOfRange(a, b + 1)
        var ok = false
        for (t in 1..10) {
            seg.shuffle()
            if (!Prefs.normalize(String(seg)).contains(word)) { ok = true; break }
        }
        if (!ok) seg.fill('#')
        seg.copyInto(chars, a)
    }

    override fun onInterrupt() {}
}
