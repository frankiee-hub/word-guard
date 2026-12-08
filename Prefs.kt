package com.example.wordguard

import android.content.Context

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("wg", Context.MODE_PRIVATE)

    private val LEET = mapOf(
        '0' to 'o', '1' to 'i', '3' to 'e', '4' to 'a',
        '5' to 's', '7' to 't', '@' to 'a', '$' to 's', '!' to 'i'
    )

    // One character -> its cleaned form, or null if it is ignored (space, dot, symbol).
    fun normChar(ch: Char): Char? {
        val lower = ch.lowercaseChar()
        val c = LEET[lower] ?: lower
        return if (c.isLetterOrDigit()) c else null
    }

    fun normalize(s: String): String = s.mapNotNull { normChar(it) }.joinToString("")

    // ---------- words ----------
    fun words(c: Context): List<String> =
        (sp(c).getStringSet("words", emptySet()) ?: emptySet()).toList().sorted()

    fun saveWords(c: Context, w: Collection<String>) =
        sp(c).edit().putStringSet("words", w.toSet()).apply()

    fun scramble(c: Context) = sp(c).getBoolean("scramble", true)
    fun goHome(c: Context) = sp(c).getBoolean("home", true)
    fun onlyBoxes(c: Context) = sp(c).getBoolean("only_boxes", false)
    fun setFlag(c: Context, key: String, v: Boolean) = sp(c).edit().putBoolean(key, v).apply()

    // ---------- presets (stored on the phone only) ----------
    val BUILTIN_PRESETS: Map<String, List<String>> = mapOf(
        "Discord invite links" to listOf("discordgg", "discordcominvite", "discordappcominvite"),
        "Other chat-app invite links" to listOf("chatwhatsappcom", "tmejoinchat", "signalgroup")
    )

    fun userPresetNames(c: Context): List<String> =
        (sp(c).getStringSet("preset_names", emptySet()) ?: emptySet()).toList().sorted()

    fun allPresetNames(c: Context): List<String> = BUILTIN_PRESETS.keys.toList() + userPresetNames(c)

    fun presetWords(c: Context, name: String): List<String> =
        BUILTIN_PRESETS[name]
            ?: (sp(c).getStringSet("p_$name", emptySet()) ?: emptySet()).toList().sorted()

    fun savePreset(c: Context, name: String, w: Collection<String>) {
        sp(c).edit()
            .putStringSet("preset_names", (userPresetNames(c) + name).toSet())
            .putStringSet("p_$name", w.toSet())
            .apply()
    }

    fun deletePreset(c: Context, name: String) {
        sp(c).edit()
            .putStringSet("preset_names", (userPresetNames(c) - name).toSet())
            .remove("p_$name")
            .apply()
    }

    // ---------- chat boxes ----------
    // A rule is "package|viewId|className|hint|lock"  (lock = 1 means: block ALL typing).
    fun boxes(c: Context): Set<String> =
        (sp(c).getStringSet("boxes", emptySet()) ?: emptySet()).toSet()

    fun rule(pkg: String, id: String, cls: String, hint: String): String =
        listOf(pkg, id, cls, hint).joinToString("|") { it.replace("|", " ") } + "|0"

    private fun keyOf(r: String): String = r.split("|", limit = 5).take(3).joinToString("|")

    fun boxLocked(r: String): Boolean = r.split("|", limit = 5).getOrNull(4) == "1"

    fun addBox(c: Context, r: String) {
        val key = keyOf(r)
        val existing = boxes(c)
        if (existing.any { keyOf(it) == key }) return // already saved: keep its settings
        sp(c).edit().putStringSet("boxes", existing + r).apply()
    }

    fun removeBox(c: Context, r: String) {
        val key = keyOf(r)
        sp(c).edit().putStringSet("boxes", boxes(c).filter { keyOf(it) != key }.toSet()).apply()
    }

    fun setBoxLock(c: Context, r: String, lock: Boolean) {
        val key = keyOf(r)
        val p = r.split("|", limit = 5)
        val updated = "${p[0]}|${p.getOrElse(1) { "" }}|${p.getOrElse(2) { "" }}|${p.getOrElse(3) { "" }}|${if (lock) "1" else "0"}"
        sp(c).edit().putStringSet("boxes", boxes(c).filter { keyOf(it) != key }.toSet() + updated).apply()
    }

    fun startCapture(c: Context) =
        sp(c).edit().putLong("capture_until", System.currentTimeMillis() + 60_000).apply()

    fun stopCapture(c: Context) = sp(c).edit().remove("capture_until").apply()

    fun capturing(c: Context) = sp(c).getLong("capture_until", 0) > System.currentTimeMillis()
}
