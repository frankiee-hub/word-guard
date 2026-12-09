package com.example.wordguard

import android.content.Intent
import android.provider.Settings

class MainActivity : BaseActivity() {

    override val lockOnStrict: Boolean get() = false // home only opens other screens

    override fun onStart() {
        super.onStart()
        home()
    }

    private fun home() {
        val on = Prefs.serviceOn(this)
        screen(
            label("FocusGuard", 26f, true),
            label(
                if (on) "Protection: ON" else "Protection: OFF (turn FocusGuard on in Accessibility settings)",
                16f, true
            ),
            button("Open Accessibility settings", true) {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            },
            label("Tools", 20f, true),
            button("App Blocker", true) { startActivity(Intent(this, AppBlockActivity::class.java)) },
            button("Word Guard", true) { startActivity(Intent(this, WordGuardActivity::class.java)) },
            button("Site Blocker", true) { startActivity(Intent(this, SiteBlockActivity::class.java)) },
            button("Lock", true) { startActivity(Intent(this, StrictActivity::class.java)) },
            label("Coming next: daily time limits, schedules, usage stats.", 14f),
            label("v6.0", 12f)
        )
    }
}
