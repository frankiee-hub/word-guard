package com.example.wordguard

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

class GuardService : AccessibilityService() {

    companion object {
        val SETTINGS_PKGS = setOf("com.android.settings")
        val GUARDED_PKGS = setOf(
            "com.android.settings",
            "com.google.android.permissioncontroller", "com.android.permissioncontroller"
        )

        // The system install/uninstall screens: closed outright in strict mode.
        val INSTALLER_PKGS = setOf(
            "com.google.android.packageinstaller", "com.android.packageinstaller",
            "com.samsung.android.packageinstaller"
        )
        val POWER_PKGS = setOf("android", "com.android.systemui")

        // Known risky Settings screens (matched against the screen's class name).
        val DANGER_CLASSES = listOf(
            "AccessibilitySettings", "DeviceAdmin", "DevelopmentSettings", "VpnSettings",
            "PrivateDns", "DateTimeSettings", "MasterClear", "ResetDashboard", "FactoryReset",
            "UsageAccess", "AppDrawOverlay", "ManageExternalSources", "UserSettings"
        )

        // Buttons that appear on an app's info page.
        val ACTION_WORDS = setOf("uninstall", "force stop", "clear data", "clear storage", "deactivate", "disable")
    }

    private val handler = Handler(Looper.getMainLooper())
    private var lastToast = 0L
    private var lastClass = ""
    private var lastText = ""
    private var watching = false
    private var nulls = 0
    private var dnsObserver: ContentObserver? = null

    private val appLabel: String by lazy { applicationInfo.loadLabel(packageManager).toString().lowercase() }

    // ---------------------------------------------------------------- lifecycle
    override fun onServiceConnected() {
        super.onServiceConnected()
        val obs = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) { Dns.enforce(this@GuardService) }
        }
        dnsObserver = obs
        Dns.uris.forEach { contentResolver.registerContentObserver(it, false, obs) }
        Dns.enforce(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        dnsObserver?.let { contentResolver.unregisterContentObserver(it) }
        dnsObserver = null
        handler.removeCallbacksAndMessages(null)
        return super.onUnbind(intent)
    }

    // ---------------------------------------------------------------- events
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val type = event.eventType

        // App blocker: window changes, and typing/focus inside a blocked app.
        val appPkg = event.packageName?.toString()
        if (appPkg != null && appPkg != packageName && blockIfNeeded(appPkg)) return

        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (appPkg != null && appPkg != packageName) onWindowChanged(event, appPkg)
            return
        }

        if (type != AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED &&
            type != AccessibilityEvent.TYPE_VIEW_FOCUSED) return

        val node = event.source ?: return
        if (node.isPassword) return
        val pkg = appPkg ?: return
        if (pkg == packageName) return // never touch FocusGuard's own screens

        // Inspector: only record what this field exposes, change nothing.
        if (Prefs.inspecting(this)) {
            if (node.isEditable) {
                Prefs.addSeen(
                    this,
                    Prefs.seenEntry(
                        pkg,
                        node.viewIdResourceName ?: "",
                        node.className?.toString() ?: "",
                        node.hintText?.toString() ?: "",
                        node.contentDescription?.toString() ?: ""
                    )
                )
            }
            return
        }

        // Learning mode: remember the chat box the parent taps/types in.
        if (Prefs.capturing(this)) {
            if (node.isEditable) {
                val hint = (node.hintText?.toString() ?: "")
                    .ifEmpty { node.contentDescription?.toString() ?: "" }
                val rule = Prefs.rule(
                    pkg,
                    node.viewIdResourceName ?: "",
                    node.className?.toString() ?: "",
                    Prefs.hintKey(hint)
                )
                Prefs.addBox(this, rule)
                Prefs.stopCapture(this)
                val msg = if (Prefs.isSpecific(rule)) "FocusGuard: chat box saved"
                else "FocusGuard: saved, but it can't be told apart from other fields in this app"
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
            return
        }

        if (type != AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) return
        if (node.isShowingHintText) return
        val original = node.text?.toString() ?: return
        if (original.isEmpty()) return

        val hits = matchingBoxes(node, pkg)

        // Fully disabled chat box: anything typed, pasted or dictated is removed at once.
        if (hits.any { Prefs.boxLocked(it) }) {
            setText(node, "", 0)
            return
        }

        if (Prefs.onlyBoxes(this) && hits.isEmpty()) return
        val words = Prefs.words(this)
        if (words.isEmpty()) return
        val fixed = distort(original, words) ?: return

        if (Prefs.scramble(this)) setText(node, fixed, node.textSelectionEnd)
        if (Prefs.goHome(this)) performGlobalAction(GLOBAL_ACTION_HOME)
    }

    // ---------------------------------------------------------------- app blocker
    private fun blockIfNeeded(pkg: String): Boolean {
        if (!Prefs.appBlockOn(this) || pkg !in Prefs.blockedApps(this)) return false
        performGlobalAction(GLOBAL_ACTION_HOME)
        val now = System.currentTimeMillis()
        if (now - lastToast > 3000) {
            lastToast = now
            Toast.makeText(this, "Blocked by FocusGuard", Toast.LENGTH_SHORT).show()
        }
        return true
    }

    // ---------------------------------------------------------------- strict-mode guards
    private fun onWindowChanged(event: AccessibilityEvent, pkg: String) {
        lastClass = event.className?.toString() ?: ""
        lastText = event.text.joinToString(" ") { it.toString() }.lowercase()

        if (pkg in SETTINGS_PKGS && Prefs.pageLogging(this)) logPage()

        if (!Prefs.strictActive(this)) return

        if (pkg in INSTALLER_PKGS) {
            performGlobalAction(GLOBAL_ACTION_HOME)
            return
        }
        if (pkg in SETTINGS_PKGS && Prefs.guardSettingsAll(this)) {
            performGlobalAction(GLOBAL_ACTION_HOME)
            return
        }
        if (pkg in GUARDED_PKGS && Prefs.guardSettings(this)) startWatch()
        if (pkg in POWER_PKGS && Prefs.guardPower(this)) checkPower()
    }

    private fun logPage() {
        handler.postDelayed({
            val title = rootInActiveWindow?.window?.title?.toString() ?: lastText
            Prefs.addPage(this, title.replace("|", " ") + "|" + lastClass)
        }, 350)
    }

    private fun startWatch() {
        handler.removeCallbacks(watcher)
        watching = true
        nulls = 0
        handler.post(watcher)
    }

    // Re-checks the visible page every 0.4 s while a sensitive app is on screen, so pages
    // that change without a new window are caught too.
    private val watcher = object : Runnable {
        override fun run() {
            if (!Prefs.strictActive(this@GuardService) || !Prefs.guardSettings(this@GuardService)) {
                watching = false
                return
            }
            val root = rootInActiveWindow
            val pkg = root?.packageName?.toString()
            if (root == null || pkg == null) {
                if (++nulls > 4) { watching = false; return }
                handler.postDelayed(this, 300)
                return
            }
            nulls = 0
            if (pkg !in GUARDED_PKGS) { watching = false; return }
            if (dangerous(root, pkg)) {
                performGlobalAction(GLOBAL_ACTION_HOME)
                watching = false
                return
            }
            handler.postDelayed(this, 400)
        }
    }

    private fun dangerous(root: AccessibilityNodeInfo, pkg: String): Boolean {
        val isSettings = pkg in SETTINGS_PKGS
        if (isSettings) {
            val title = (root.window?.title?.toString() ?: "").lowercase()
            val titles = listOf(title, lastText).filter { it.isNotEmpty() }
            val words = Prefs.settingsKeywords(this)
            if (titles.any { t -> words.any { k -> t.contains(k) } }) return true
            if (DANGER_CLASSES.any { lastClass.contains(it) }) return true
        }
        val texts = collectText(root, 300)
        if (texts.none { it.contains(appLabel) }) return false
        // The page mentions FocusGuard. In Settings only pages with uninstall-type buttons count;
        // in the permission and installer screens any mention counts.
        return if (isSettings) texts.any { it in ACTION_WORDS } else true
    }

    private fun checkPower() {
        val sb = StringBuilder(lastText).append(' ').append(lastClass.lowercase())
        val root = rootInActiveWindow
        if (root != null && root.packageName?.toString() in POWER_PKGS) {
            collectText(root, 150).forEach { sb.append(' ').append(it) }
        }
        val hay = sb.toString()
        val danger = hay.contains("safe mode") ||
            (Prefs.guardPowerMenu(this) &&
                (hay.contains("power off") || hay.contains("restart") || hay.contains("reboot")))
        if (danger) performGlobalAction(GLOBAL_ACTION_BACK)
    }

    private fun collectText(root: AccessibilityNodeInfo, limit: Int): List<String> {
        val out = ArrayList<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var seen = 0
        while (queue.isNotEmpty() && seen < limit) {
            val n = queue.removeFirst()
            seen++
            val t = n.text?.toString()?.trim()?.lowercase()
            if (!t.isNullOrEmpty()) out.add(t)
            val d = n.contentDescription?.toString()?.trim()?.lowercase()
            if (!d.isNullOrEmpty()) out.add(d)
            for (i in 0 until n.childCount) n.getChild(i)?.let { queue.add(it) }
        }
        return out
    }

    // ---------------------------------------------------------------- word guard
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

    private fun matchingBoxes(node: AccessibilityNodeInfo, pkg: String): List<String> {
        val boxes = Prefs.boxes(this)
        if (boxes.isEmpty()) return emptyList()
        val id = node.viewIdResourceName ?: ""
        val cls = node.className?.toString() ?: ""
        val hint = node.hintText?.toString() ?: ""
        val desc = node.contentDescription?.toString() ?: ""
        return boxes.filter { Prefs.matches(it, pkg, id, cls, hint, desc) }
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
