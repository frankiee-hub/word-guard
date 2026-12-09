package com.example.wordguard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.View
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Switch
import android.widget.TextView

class SiteBlockActivity : BaseActivity() {

    override fun onStart() {
        super.onStart()
        build()
    }

    private fun build() {
        val ctx = this
        val chosen = Prefs.dnsHost(ctx)
        val mode = Dns.mode(ctx)
        val host = Dns.host(ctx)

        val group = RadioGroup(ctx)
        Dns.PROVIDERS.forEach { p ->
            group.addView(RadioButton(ctx).apply {
                id = View.generateViewId()
                text = "${p.name}\n${p.host}\n${p.note}"
                isChecked = p.host == chosen
                setPadding(0, dp(8), 0, dp(8))
                setOnClickListener { Prefs.setDnsHost(ctx, p.host); build() }
            })
        }

        val current = when {
            mode == "hostname" && host.isNotEmpty() -> "Phone's Private DNS: $host" +
                when {
                    chosen.isEmpty() -> ""
                    host.equals(chosen, ignoreCase = true) -> "  (matches your choice)"
                    else -> "  (differs from your choice)"
                }
            mode == "off" -> "Phone's Private DNS: off. No site filtering."
            else -> "Phone's Private DNS: automatic. No site filtering."
        }

        val hasPerm = Dns.hasPermission(ctx)
        val grant = TextView(ctx).apply {
            text = "adb shell pm grant $packageName android.permission.WRITE_SECURE_SETTINGS"
            textSize = 13f
            setTextIsSelectable(true)
        }

        val views = ArrayList<View>()
        views.add(label("Site Blocker", 24f, true))
        views.add(label("Blocks adult websites on every browser and app by using a filtering DNS service. The service keeps its blocklists up to date, so FocusGuard needs no internet access."))
        views.add(label("1. Choose a filter", 20f, true))
        views.add(group)
        views.add(label(current, 15f, true))
        views.add(label("2. Set it on the phone", 20f, true))
        views.add(button("Copy hostname", true) {
            if (chosen.isEmpty()) {
                toast("Choose a filter first.")
            } else {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("DNS hostname", chosen))
                toast("Copied: $chosen")
            }
        })
        views.add(button("Open network settings", true) {
            startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
        })
        views.add(label("Open Private DNS (usually Network & internet > Private DNS, sometimes under Advanced or Connection & sharing), choose \"Private DNS provider hostname\", paste, and save."))
        views.add(label("Automatic setup (optional)", 20f, true))
        if (hasPerm) {
            views.add(label("Ready. FocusGuard can set and keep the filter by itself."))
            views.add(button("Apply now") {
                if (chosen.isEmpty()) toast("Choose a filter first.")
                else toast(if (Dns.apply(ctx, chosen)) "Applied." else "Could not apply.")
                build()
            })
            views.add(Switch(ctx).apply {
                text = "Keep it enforced (put it back if changed)"
                isChecked = Prefs.dnsEnforce(ctx)
                setPadding(0, dp(8), 0, dp(8))
                setOnCheckedChangeListener { _, v ->
                    Prefs.setFlag(ctx, "dns_enforce", v)
                    if (v) Dns.enforce(ctx)
                }
            })
        } else if (!Prefs.strictActive(ctx)) {
            views.add(label("Not enabled. To let FocusGuard set and enforce it, connect the phone to a computer once (USB debugging on) and run this command, then reopen this screen:"))
            views.add(grant)
        }

        screen(*views.toTypedArray())
    }
}
