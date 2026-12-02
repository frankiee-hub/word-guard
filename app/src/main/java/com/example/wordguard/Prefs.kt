package com.example.wordguard

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("wg", Context.MODE_PRIVATE)

    private val LEET = mapOf(
        '0' to 'o', '1' to 'i', '3' to 'e', '4' to 'a',
        '5' to 's', '7' to 't', '@' to 'a', '$' to 's', '!' to 'i'
    )

    // Same cleanup is used when adding a word and when checking text.
    fun normalize(s: String): String =
        s.lowercase().map { LEET[it] ?: it }.filter { it.isLetterOrDigit() }.joinToString("")

    fun words(c: Context): List<String> {
        val set = sp(c).getStringSet("words", null)
            ?: return listOf("discordgg", "discordcominvite")
        return set.toList().sorted()
    }

    fun saveWords(c: Context, w: Collection<String>) =
        sp(c).edit().putStringSet("words", w.toSet()).apply()

    fun scramble(c: Context) = sp(c).getBoolean("scramble", true)
    fun goHome(c: Context) = sp(c).getBoolean("home", true)
    fun setFlag(c: Context, key: String, v: Boolean) = sp(c).edit().putBoolean(key, v).apply()

    // ---- PIN ----
    fun hasPin(c: Context) = sp(c).contains("pin")

    private fun hash(salt: String, pin: String): String =
        MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray())
            .joinToString("") { "%02x".format(it) }

    fun setPin(c: Context, pin: String) {
        val salt = ByteArray(8).also { SecureRandom().nextBytes(it) }
            .joinToString("") { "%02x".format(it) }
        sp(c).edit().putString("salt", salt).putString("pin", hash(salt, pin)).apply()
    }

    fun checkPin(c: Context, pin: String): Boolean {
        val s = sp(c)
        val ok = hash(s.getString("salt", "") ?: "", pin) == s.getString("pin", null)
        val e = s.edit()
        if (ok) {
            e.putInt("fails", 0)
        } else {
            val f = s.getInt("fails", 0) + 1
            e.putInt("fails", f)
            if (f >= 5) e.putLong("lock", System.currentTimeMillis() + 60_000).putInt("fails", 0)
        }
        e.apply()
        return ok
    }

    fun lockedSeconds(c: Context): Long {
        val left = sp(c).getLong("lock", 0) - System.currentTimeMillis()
        return if (left > 0) left / 1000 + 1 else 0
    }
}
