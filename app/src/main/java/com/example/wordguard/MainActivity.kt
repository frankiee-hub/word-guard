package com.example.wordguard

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    companion object { @Volatile var unlocked = false }

    override fun onCreate(b: Bundle?) { super.onCreate(b) }

    override fun onStart() {
        super.onStart()
        when {
            !Prefs.hasPin(this) -> setup()
            unlocked -> main()
            else -> login()
        }
    }

    // Lock again whenever the app leaves the screen.
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) unlocked = false
    }

    // ---------- helpers ----------
    private fun dp(i: Int) = (i * resources.displayMetrics.density).toInt()
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun label(s: String, size: Float = 16f, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setPadding(0, dp(8), 0, dp(8))
        if (bold) setTypeface(null, Typeface.BOLD)
    }

    private fun pinField(h: String) = EditText(this).apply {
        hint = h
        inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
    }

    private fun button(s: String, onClick: () -> Unit) = Button(this).apply {
        text = s; setOnClickListener { onClick() }
    }

    private fun screen(vararg views: View) {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
            views.forEach { addView(it) }
        }
        setContentView(ScrollView(this).apply { addView(col) })
    }

    // ---------- screens ----------
    private fun setup() {
        val a = pinField("Choose a PIN (4-8 digits)")
        val b = pinField("Repeat PIN")
        screen(
            label("WordGuard setup", 22f, true),
            label("Choose a PIN. Only you should know it. It protects the word list."),
            a, b,
            button("Save PIN") {
                val x = a.text.toString()
                when {
                    x.length !in 4..8 -> toast("PIN must be 4-8 digits")
                    x != b.text.toString() -> toast("PINs do not match")
                    else -> { Prefs.setPin(this, x); unlocked = true; main() }
                }
            }
        )
    }

    private fun login() {
        val a = pinField("PIN")
        screen(
            label("WordGuard", 22f, true),
            a,
            button("Unlock") {
                val wait = Prefs.lockedSeconds(this)
                when {
                    wait > 0 -> toast("Too many tries. Wait ${wait}s")
                    Prefs.checkPin(this, a.text.toString()) -> { unlocked = true; main() }
                    else -> toast("Wrong PIN")
                }
            }
        )
    }

    private fun row(word: String, onRemove: () -> Unit): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(
            TextView(context).apply { text = word; textSize = 16f },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        addView(Button(context).apply { text = "Remove"; setOnClickListener { onRemove() } })
    }

    private fun main() {
        val ctx = this
        val on = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        )?.contains(packageName) == true

        val input = EditText(ctx).apply {
            hint = "Word or link, e.g. discord.gg"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        val list = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

        fun refresh() {
            list.removeAllViews()
            Prefs.words(ctx).forEach { w ->
                list.addView(row(w) {
                    Prefs.saveWords(ctx, Prefs.words(ctx) - w)
                    refresh()
                })
            }
        }

        fun sw(title: String, key: String, state: Boolean) = Switch(ctx).apply {
            text = title; isChecked = state; setPadding(0, dp(8), 0, dp(8))
            setOnCheckedChangeListener { _, v -> Prefs.setFlag(ctx, key, v) }
        }

        screen(
            label(if (on) "Protection: ON" else "Protection: OFF (turn WordGuard on in Accessibility settings)", 16f, true),
            button("Open Accessibility settings") {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            },
            label("Blocked words", 20f, true),
            label("Spaces, dots and capitals are ignored: discord.gg is saved as discordgg."),
            input,
            button("Add word") {
                val n = Prefs.normalize(input.text.toString())
                if (n.length < 4) {
                    toast("Too short. Use 4+ letters/numbers, short words trigger by accident.")
                } else {
                    Prefs.saveWords(ctx, Prefs.words(ctx) + n)
                    input.setText("")
                    refresh()
                    toast("Added: $n")
                }
            },
            list,
            label("When a blocked word is typed", 20f, true),
            sw("Scramble the text", "scramble", Prefs.scramble(ctx)),
            sw("Go to the home screen", "home", Prefs.goHome(ctx)),
            button("Lock") { unlocked = false; login() }
        )
        refresh()
    }
}
