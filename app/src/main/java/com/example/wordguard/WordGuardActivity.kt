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

class WordGuardActivity : BaseActivity() {

    override fun onCreate(b: Bundle?) { super.onCreate(b) }

    override fun onStart() {
        super.onStart()
        main()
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
        val p = Prefs.parts(rule)
        val field = if (p[1].isNotEmpty()) "id " + p[1].substringAfter(":id/") else p[2].substringAfterLast('.')
        val match = when {
            p[3].isNotEmpty() -> "Matches fields whose hint starts with \"${p[3]}\""
            p[1].isNotEmpty() -> "Matches this field ID only"
            else -> "WARNING: matches ALL $field fields in this app"
        }
        return "${p[0]}\n$field\n$match"
    }

    private fun editHintDialog(current: String, onDone: (String) -> Unit) {
        val e = EditText(this).apply { setText(current) }
        AlertDialog.Builder(this).setTitle("Match fields whose hint starts with").setView(e)
            .setPositiveButton("Save") { _, _ -> onDone(e.text.toString().trim()) }
            .setNegativeButton("Cancel", null).show()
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
            val ok = Prefs.isSpecific(rule)
            this.text = if (ok) "Block ALL typing in this box"
            else "Block ALL typing (needs a hint or ID: use Edit match text)"
            isEnabled = ok
            isChecked = Prefs.boxLocked(rule)
            setOnCheckedChangeListener { _, v -> Prefs.setBoxLock(context, rule, v) }
        })
        addView(Button(context).apply {
            this.text = "Edit match text"
            setOnClickListener {
                editHintDialog(Prefs.parts(rule)[3]) { v -> Prefs.setBoxHint(context, rule, v); onChange() }
            }
        })
        addView(Button(context).apply {
            this.text = "Remove this box"
            setOnClickListener { Prefs.removeBox(context, rule); onChange() }
        })
    }

    private fun seenRow(entry: String, onChange: () -> Unit): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(10), 0, dp(10))
        val p = Prefs.parts(entry)
        val shown = p[0] + "\n" + (if (p[1].isNotEmpty()) "id " + p[1].substringAfter(":id/") else p[2].substringAfterLast('.')) +
            "\nhint: " + (if (p[3].isNotEmpty()) "\"" + p[3] + "\"" else "none") +
            "\ndescription: " + (if (p[4].isNotEmpty()) "\"" + p[4] + "\"" else "none")
        addView(TextView(context).apply { this.text = shown; textSize = 14f })
        addView(Button(context).apply {
            this.text = "Use as chat box"
            setOnClickListener {
                Prefs.addBox(context, Prefs.rule(p[0], p[1], p[2], Prefs.hintKey(p[3].ifEmpty { p[4] })))
                toast("Saved")
                onChange()
            }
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
        val seenList = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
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
            seenList.removeAllViews()
            Prefs.seen(ctx).reversed().forEach { e -> seenList.addView(seenRow(e) { refresh() }) }
            lockIfStrict(wordList)
            lockIfStrict(boxList)
            lockIfStrict(seenList)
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
            label("Word Guard", 24f, true),
            label(if (on) "Protection: ON" else "Protection: OFF (turn WordGuard on in Accessibility settings)", 16f, true),
            button("Open Accessibility settings", true) {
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
            label("Each box is matched by app, field type and hint text (for example \"Message\"), so other fields stay free."),
            boxList,

            label("Inspector", 20f, true),
            label("Shows what each text box really exposes. Start it, open the app, tap each box and type a letter. " +
                "Nothing you type is saved, and WordGuard pauses blocking while it runs."),
            button("Start inspector (2 minutes)") {
                Prefs.startInspect(ctx)
                toast("Open the app now and tap each text box, typing one letter in each.")
            },
            button("Clear inspector list") { Prefs.clearSeen(ctx); refresh() },
            seenList,

            label("When a blocked word is typed", 20f, true),
            sw("Scramble the word", "scramble", Prefs.scramble(ctx)),
            sw("Go to the home screen", "home", Prefs.goHome(ctx))
        )
        refresh()
    }
}
