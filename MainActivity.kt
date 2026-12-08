package com.example.wordguard

import android.app.Activity
import android.app.AlertDialog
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

    override fun onCreate(b: Bundle?) { super.onCreate(b) }

    override fun onStart() {
        super.onStart()
        main()
    }

    // ---------- helpers ----------
    private fun dp(i: Int) = (i * resources.displayMetrics.density).toInt()
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    private fun label(s: String, size: Float = 16f, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setPadding(0, dp(8), 0, dp(8))
        if (bold) setTypeface(null, Typeface.BOLD)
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

    private fun pickDialog(title: String, items: List<String>, onPick: (String) -> Unit) {
        if (items.isEmpty()) { toast("Nothing to show"); return }
        AlertDialog.Builder(this).setTitle(title)
            .setItems(items.toTypedArray()) { _, i -> onPick(items[i]) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun nameDialog(onName: (String) -> Unit) {
        val e = EditText(this)
        AlertDialog.Builder(this).setTitle("Preset name").setView(e)
            .setPositiveButton("Save") { _, _ -> onName(e.text.toString().trim()) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun describe(rule: String): String {
        val p = rule.split("|", limit = 5)
        if (p.size < 4) return rule
        val where = if (p[1].isNotEmpty()) p[1].substringAfter(":id/") else p[2].substringAfterLast('.')
        val hint = if (p[3].isNotEmpty()) "  \"${p[3].take(25)}\"" else ""
        return "${p[0]}\n$where$hint"
    }

    private fun row(text: String, onRemove: () -> Unit): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(
            TextView(context).apply { this.text = text; textSize = 15f },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        addView(Button(context).apply { this.text = "Remove"; setOnClickListener { onRemove() } })
    }

    private fun boxRow(rule: String, onChange: () -> Unit): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(10), 0, dp(10))
        addView(TextView(context).apply { this.text = describe(rule); textSize = 15f })
        addView(Switch(context).apply {
            this.text = "Block ALL typing in this box"
            isChecked = Prefs.boxLocked(rule)
            setOnCheckedChangeListener { _, v -> Prefs.setBoxLock(context, rule, v) }
        })
        addView(Button(context).apply {
            this.text = "Remove this box"
            setOnClickListener { Prefs.removeBox(context, rule); onChange() }
        })
    }

    // ---------- main screen ----------
    private fun main() {
        val ctx = this
        val on = Settings.Secure.getString(
            contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        )?.contains(packageName) == true

        val input = EditText(ctx).apply {
            hint = "Word or link, e.g. discord.gg"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        val wordList = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val boxList = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val saveBtn = Button(ctx).apply { text = "Save current list as preset" }
        val loadBtn = Button(ctx).apply { text = "Load a preset" }
        val delBtn = Button(ctx).apply { text = "Delete a saved preset" }

        fun refresh() {
            wordList.removeAllViews()
            val words = Prefs.words(ctx)
            words.forEach { w ->
                wordList.addView(row(w) { Prefs.saveWords(ctx, Prefs.words(ctx) - w); refresh() })
            }
            saveBtn.isEnabled = words.isNotEmpty()  // save needs at least one word
            loadBtn.isEnabled = words.isEmpty()     // load only when the list is empty
            boxList.removeAllViews()
            Prefs.boxes(ctx).sorted().forEach { r -> boxList.addView(boxRow(r) { refresh() }) }
        }

        saveBtn.setOnClickListener {
            nameDialog { name ->
                when {
                    name.isEmpty() || name.length > 30 -> toast("Name must be 1-30 characters")
                    Prefs.BUILTIN_PRESETS.containsKey(name) -> toast("That name belongs to a built-in preset")
                    else -> { Prefs.savePreset(ctx, name, Prefs.words(ctx)); toast("Saved preset: $name") }
                }
            }
        }
        loadBtn.setOnClickListener {
            pickDialog("Load which preset?", Prefs.allPresetNames(ctx)) { name ->
                Prefs.saveWords(ctx, Prefs.presetWords(ctx, name))
                refresh()
            }
        }
        delBtn.setOnClickListener {
            pickDialog("Delete which preset?", Prefs.userPresetNames(ctx)) { name ->
                Prefs.deletePreset(ctx, name); toast("Deleted: $name")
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
            wordList,

            label("Presets", 20f, true),
            label("Save needs at least one word in the list. Load works only when the list is empty."),
            saveBtn, loadBtn, delBtn,

            label("Chat boxes", 20f, true),
            sw("Only block words in the boxes listed below", "only_boxes", Prefs.onlyBoxes(ctx)),
            label("Off: words are checked in every text box. On with an empty list: no words are blocked. " +
                "A box set to \"Block ALL typing\" always clears everything typed in it, whatever this switch says."),
            button("Add a chat box") {
                Prefs.startCapture(ctx)
                toast("Open the app, tap the chat box and type one letter. You have 60 seconds.")
            },
            boxList,

            label("When a blocked word is typed", 20f, true),
            sw("Scramble the word", "scramble", Prefs.scramble(ctx)),
            sw("Go to the home screen", "home", Prefs.goHome(ctx))
        )
        refresh()
    }
}
