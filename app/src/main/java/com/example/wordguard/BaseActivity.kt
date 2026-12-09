package com.example.wordguard

import android.app.Activity
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

// Shared helpers so every screen is built the same way (no layout files, no libraries).
open class BaseActivity : Activity() {

    // Screens that edit settings are greyed out while strict mode is on.
    protected open val lockOnStrict: Boolean get() = true

    protected fun dp(i: Int) = (i * resources.displayMetrics.density).toInt()
    protected fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    protected fun label(s: String, size: Float = 16f, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setPadding(0, dp(8), 0, dp(8))
        if (bold) setTypeface(null, Typeface.BOLD)
    }

    // nav = true marks buttons that only open other screens, so they stay usable when locked.
    protected fun button(s: String, nav: Boolean = false, onClick: () -> Unit) = Button(this).apply {
        text = s
        if (nav) tag = "nav"
        setOnClickListener { onClick() }
    }

    protected fun lockUi(v: View) {
        if (v is ViewGroup) for (i in 0 until v.childCount) lockUi(v.getChildAt(i))
        if ((v is Button || v is EditText) && v.tag != "nav") v.isEnabled = false
    }

    protected fun lockIfStrict(v: View) {
        if (lockOnStrict && Prefs.strictActive(this)) lockUi(v)
    }

    protected fun screen(vararg views: View) {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
            views.forEach { addView(it) }
        }
        if (lockOnStrict && Prefs.strictActive(this)) {
            col.addView(label("Locked. These settings can't be changed right now.", 14f, true), 0)
            lockUi(col)
        }
        setContentView(ScrollView(this).apply { addView(col) })
    }
}
