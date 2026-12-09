package com.example.wordguard

import android.content.Intent
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Switch

class AppBlockActivity : BaseActivity() {

    private var apps: List<Pair<String, String>> = emptyList() // label to package

    override fun onStart() {
        super.onStart()
        build()
    }

    private fun loadApps() {
        val pm = packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val home = pm.resolveActivity(homeIntent, 0)?.activityInfo?.packageName
        apps = pm.queryIntentActivities(launcher, 0)
            .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
            .filter { it.second != packageName && it.second != home } // never list ourselves or the launcher
            .distinctBy { it.second }
            .sortedBy { it.first.lowercase() }
    }

    private fun build() {
        loadApps()
        val ctx = this
        val listBox = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val count = label("", 14f)

        fun updateCount() {
            count.text = "${Prefs.blockedApps(ctx).size} app(s) blocked"
        }

        fun fill(q: String) {
            listBox.removeAllViews()
            val blocked = Prefs.blockedApps(ctx)
            val shown = apps
                .filter { q.isBlank() || it.first.contains(q, ignoreCase = true) }
                .sortedWith(compareBy({ it.second !in blocked }, { it.first.lowercase() }))
            shown.forEach { (name, pkg) ->
                listBox.addView(Switch(ctx).apply {
                    text = name
                    isChecked = pkg in blocked
                    setPadding(0, dp(10), 0, dp(10))
                    setOnCheckedChangeListener { _, v ->
                        Prefs.setBlocked(ctx, pkg, v)
                        updateCount()
                    }
                })
            }
            if (shown.isEmpty()) listBox.addView(label("No apps found"))
            lockIfStrict(listBox)
        }

        val master = Switch(ctx).apply {
            text = "App blocker on"
            isChecked = Prefs.appBlockOn(ctx)
            setPadding(0, dp(8), 0, dp(8))
            setOnCheckedChangeListener { _, v -> Prefs.setFlag(ctx, "app_block", v) }
        }

        val search = EditText(ctx).apply {
            hint = "Search apps"
            tag = "nav" // searching changes nothing, so it stays usable in strict mode
            inputType = InputType.TYPE_CLASS_TEXT
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { fill(s?.toString() ?: "") }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }

        val warning = label(
            if (Prefs.serviceOn(ctx)) "" else "FocusGuard is not switched on in Accessibility settings, so nothing is blocked yet.",
            14f, true
        )

        screen(
            label("App Blocker", 24f, true),
            label("Switch an app on and it closes (sends you home) whenever it opens."),
            warning,
            button("Open Accessibility settings", true) {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            },
            master,
            count,
            search,
            listBox
        )
        fill("")
        updateCount()
    }
}
