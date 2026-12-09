package com.example.wordguard

import android.app.AlertDialog
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

class StrictActivity : BaseActivity() {

    // This screen has to stay usable while locked (it holds the password box).
    override val lockOnStrict: Boolean get() = false

    private val admin by lazy { ComponentName(this, AdminReceiver::class.java) }
    private fun dpm() = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    private fun adminOn() = dpm().isAdminActive(admin)

    override fun onStart() {
        super.onStart()
        build()
    }

    private fun build() {
        if (Prefs.strictActive(this)) lockedScreen() else setupScreen()
    }

    private val passwordType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD

    // ---------------------------------------------------------------- while locked
    // Deliberately shows nothing but a password box.
    private fun lockedScreen() {
        val pw = EditText(this).apply { hint = "Password"; inputType = passwordType }
        screen(
            label("Locked", 24f, true),
            pw,
            button("Unlock") {
                val wait = Prefs.lockoutSeconds(this)
                when {
                    wait > 0 -> toast("Try again in ${wait}s")
                    Prefs.endStrict(this, pw.text.toString()) -> { toast("Unlocked"); build() }
                    else -> toast("Wrong password")
                }
            }
        )
    }

    // ---------------------------------------------------------------- setup
    private fun sw(title: String, key: String, state: Boolean) = Switch(this).apply {
        text = title; isChecked = state; setPadding(0, dp(8), 0, dp(8))
        setOnCheckedChangeListener { _, v -> Prefs.setFlag(this@StrictActivity, key, v) }
    }

    private fun kwRow(text: String, onRemove: () -> Unit): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(
            TextView(context).apply { this.text = text; textSize = 15f },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        addView(Button(context).apply { this.text = "Remove"; setOnClickListener { onRemove() } })
    }

    private fun pageRow(entry: String, onChange: () -> Unit): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(8), 0, dp(8))
        val p = entry.split("|", limit = 2)
        val title = p.getOrElse(0) { "" }
        val cls = p.getOrElse(1) { "" }
        addView(TextView(context).apply {
            this.text = "Title: ${title.ifEmpty { "(none)" }}\nScreen: ${cls.substringAfterLast('.')}"
            textSize = 14f
        })
        if (title.isNotBlank()) {
            addView(Button(context).apply {
                this.text = "Block this page"
                setOnClickListener {
                    Prefs.saveKeywords(context, Prefs.settingsKeywords(context) + title.lowercase())
                    onChange()
                }
            })
        }
    }

    private fun passwordDialog(onDone: () -> Unit) {
        val a = EditText(this).apply { hint = "New password (6+ characters)"; inputType = passwordType }
        val b = EditText(this).apply { hint = "Repeat password"; inputType = passwordType }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(a)
            addView(b)
        }
        AlertDialog.Builder(this)
            .setTitle("Password")
            .setView(col)
            .setPositiveButton("Save") { _, _ ->
                val x = a.text.toString()
                when {
                    x.length < 6 -> toast("Use 6 or more characters.")
                    x != b.text.toString() -> toast("The passwords do not match.")
                    else -> { Prefs.setPassword(this, x); toast("Password saved."); onDone() }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun siteStatus(): String {
        val host = Prefs.dnsHost(this)
        return when {
            host.isEmpty() -> "not chosen"
            Dns.isApplied(this, host) -> "on"
            else -> "chosen, not applied yet"
        }
    }

    // The one button: turns every protection on and locks all settings.
    private fun juice() {
        if (!Prefs.serviceOn(this)) {
            toast("Turn FocusGuard on in Accessibility settings first.")
            return
        }
        if (!Prefs.hasPassword(this)) {
            passwordDialog { juice() }
            return
        }
        val msg = "Accessibility: on\n" +
            "Uninstall protection: ${if (adminOn()) "on" else "OFF"}\n" +
            "Site filter: ${siteStatus()}\n\n" +
            "Everything locks until you enter your password."
        AlertDialog.Builder(this)
            .setTitle("Lock everything?")
            .setMessage(msg)
            .setPositiveButton("Lock") { _, _ -> if (Prefs.startStrict(this)) build() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun setupScreen() {
        val ctx = this
        val kwList = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val pageList = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val input = EditText(ctx).apply {
            hint = "Page title to close, e.g. hotspot"
            inputType = InputType.TYPE_CLASS_TEXT
        }

        fun refresh() {
            kwList.removeAllViews()
            Prefs.settingsKeywords(ctx).forEach { k ->
                kwList.addView(kwRow(k) {
                    Prefs.saveKeywords(ctx, Prefs.settingsKeywords(ctx) - k)
                    refresh()
                })
            }
            pageList.removeAllViews()
            Prefs.pages(ctx).reversed().forEach { e -> pageList.addView(pageRow(e) { refresh() }) }
        }

        screen(
            label("Strict Mode", 24f, true),
            label("Locks FocusGuard and its protections behind a password."),

            label("Checklist", 20f, true),
            label("Accessibility: ${if (Prefs.serviceOn(ctx)) "on" else "OFF"}"),
            label("Uninstall protection: ${if (adminOn()) "on" else "off"}"),
            label("Site filter: ${siteStatus()}"),
            button(if (adminOn()) "Remove uninstall protection" else "Enable uninstall protection") {
                if (adminOn()) {
                    dpm().removeActiveAdmin(admin)
                    build()
                } else {
                    startActivity(
                        Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
                            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Keeps FocusGuard installed.")
                    )
                }
            },

            label("Lock", 20f, true),
            button("JUICE OF MY EXPERIENCE") { juice() },
            button(if (Prefs.hasPassword(ctx)) "Change password" else "Set password") {
                passwordDialog { build() }
            },

            label("Advanced", 20f, true),
            sw("Close risky Settings pages", "guard_settings", Prefs.guardSettings(ctx)),
            sw("Close the safe-mode prompt", "guard_power", Prefs.guardPower(ctx)),
            sw("Also close the whole power menu", "guard_power_menu", Prefs.guardPowerMenu(ctx)),
            sw("Block the whole Settings app", "guard_settings_all", Prefs.guardSettingsAll(ctx)),

            label("Settings pages to close", 18f, true),
            label("A page is closed when its title contains one of these words (English by default)."),
            input,
            button("Add word") {
                val k = input.text.toString().trim().lowercase()
                if (k.length < 3) {
                    toast("Too short. Use 3 or more characters.")
                } else {
                    Prefs.saveKeywords(ctx, Prefs.settingsKeywords(ctx) + k)
                    input.setText("")
                    refresh()
                }
            },
            kwList,

            label("Learn Settings page names", 18f, true),
            label("Start the log, open Settings and visit pages. Their titles appear here."),
            button("Start page log (2 minutes)") {
                Prefs.startPageLog(ctx)
                toast("Open Settings now and visit the pages you want to see.")
            },
            button("Clear page log") { Prefs.clearPages(ctx); refresh() },
            pageList
        )
        refresh()
    }
}
