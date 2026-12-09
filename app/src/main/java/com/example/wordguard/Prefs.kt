package com.example.wordguard

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("wg", Context.MODE_PRIVATE)

    // ================= strict mode (locked until the password is entered) =================
    fun strictActive(c: Context): Boolean = sp(c).getBoolean("strict", false)

    // Every setting below refuses to change while strict mode is on.
    private fun locked(c: Context) = strictActive(c)

    fun hasPassword(c: Context) = sp(c).contains("pw_hash")

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun unhex(s: String) = ByteArray(s.length / 2) { s.substring(2 * it, 2 * it + 2).toInt(16).toByte() }

    private fun hashPw(salt: ByteArray, pw: String): String {
        val spec = PBEKeySpec(pw.toCharArray(), salt, 60_000, 256)
        return hex(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded)
    }

    fun setPassword(c: Context, pw: String) {
        if (locked(c)) return
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        sp(c).edit().putString("pw_salt", hex(salt)).putString("pw_hash", hashPw(salt, pw)).apply()
    }

    // Seconds left before another password try is allowed (0 = allowed now).
    fun lockoutSeconds(c: Context): Long {
        val s = sp(c)
        val boot = Settings.Global.getInt(c.contentResolver, Settings.Global.BOOT_COUNT, -1)
        val leftWall = s.getLong("pw_lock_wall", 0L) - System.currentTimeMillis()
        val leftEl = if (boot == s.getInt("pw_lock_boot", -2)) {
            s.getLong("pw_lock_el", 0L) - SystemClock.elapsedRealtime()
        } else 0L
        val left = maxOf(leftWall, leftEl)
        return if (left > 0) left / 1000 + 1 else 0L
    }

    // Checks a password. Five wrong tries in a row start a delay that keeps growing.
    fun checkPassword(c: Context, pw: String): Boolean {
        if (lockoutSeconds(c) > 0) return false
        val s = sp(c)
        val salt = unhex(s.getString("pw_salt", "") ?: "")
        val expected = s.getString("pw_hash", "") ?: ""
        val ok = expected.isNotEmpty() &&
            MessageDigest.isEqual(hashPw(salt, pw).toByteArray(), expected.toByteArray())
        val e = s.edit()
        if (ok) {
            e.putInt("pw_fails", 0)
        } else {
            val fails = s.getInt("pw_fails", 0) + 1
            e.putInt("pw_fails", fails)
            if (fails % 5 == 0) {
                val step = (fails / 5 - 1).coerceAtMost(6)
                val delay = minOf(60_000L shl step, 3_600_000L)
                e.putLong("pw_lock_wall", System.currentTimeMillis() + delay)
                e.putLong("pw_lock_el", SystemClock.elapsedRealtime() + delay)
                e.putInt("pw_lock_boot", Settings.Global.getInt(c.contentResolver, Settings.Global.BOOT_COUNT, -1))
            }
        }
        e.apply()
        return ok
    }

    // One switch for everything: turns every protection on and locks all settings.
    fun startStrict(c: Context): Boolean {
        if (strictActive(c) || !hasPassword(c)) return false
        sp(c).edit()
            .putBoolean("guard_settings", true)
            .putBoolean("guard_power", true)
            .putBoolean("app_block", true)
            .putBoolean("strict", true)
            .commit()
        return true
    }

    fun endStrict(c: Context, pw: String): Boolean {
        if (!strictActive(c)) return true
        if (!checkPassword(c, pw)) return false
        sp(c).edit().putBoolean("strict", false).commit()
        return true
    }

    // ================= normalising text =================
    private val LEET = mapOf(
        '0' to 'o', '1' to 'i', '3' to 'e', '4' to 'a',
        '5' to 's', '7' to 't', '@' to 'a', '$' to 's', '!' to 'i'
    )

    fun normChar(ch: Char): Char? {
        val lower = ch.lowercaseChar()
        val c = LEET[lower] ?: lower
        return if (c.isLetterOrDigit()) c else null
    }

    fun normalize(s: String): String = s.mapNotNull { normChar(it) }.joinToString("")

    // ================= flags =================
    fun scramble(c: Context) = sp(c).getBoolean("scramble", true)
    fun goHome(c: Context) = sp(c).getBoolean("home", true)
    fun onlyBoxes(c: Context) = sp(c).getBoolean("only_boxes", false)
    fun appBlockOn(c: Context) = sp(c).getBoolean("app_block", true)
    fun guardSettings(c: Context) = sp(c).getBoolean("guard_settings", true)
    fun guardSettingsAll(c: Context) = sp(c).getBoolean("guard_settings_all", false)
    fun guardPower(c: Context) = sp(c).getBoolean("guard_power", true)
    fun guardPowerMenu(c: Context) = sp(c).getBoolean("guard_power_menu", false)
    fun dnsEnforce(c: Context) = sp(c).getBoolean("dns_enforce", false)

    fun setFlag(c: Context, key: String, v: Boolean) {
        if (locked(c)) return
        sp(c).edit().putBoolean(key, v).apply()
    }

    // ================= words =================
    fun words(c: Context): List<String> =
        (sp(c).getStringSet("words", emptySet()) ?: emptySet()).toList().sorted()

    fun saveWords(c: Context, w: Collection<String>) {
        if (locked(c)) return
        sp(c).edit().putStringSet("words", w.toSet()).apply()
    }

    // ================= presets (stored on the phone only) =================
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
        if (locked(c)) return
        sp(c).edit()
            .putStringSet("preset_names", (userPresetNames(c) + name).toSet())
            .putStringSet("p_$name", w.toSet())
            .apply()
    }

    fun deletePreset(c: Context, name: String) {
        if (locked(c)) return
        sp(c).edit()
            .putStringSet("preset_names", (userPresetNames(c) - name).toSet())
            .remove("p_$name")
            .apply()
    }

    // ================= chat boxes =================
    // A rule is "package|viewId|className|hintKey|lock". lock = 1 means: block ALL typing.
    fun boxes(c: Context): Set<String> =
        (sp(c).getStringSet("boxes", emptySet()) ?: emptySet()).toSet()

    fun parts(r: String): List<String> {
        val p = r.split("|", limit = 5)
        return List(5) { p.getOrElse(it) { "" } }
    }

    // "Message #general" -> "Message": drop the channel/person part that changes.
    fun hintKey(raw: String): String {
        val cut = raw.substringBefore('#').substringBefore('@').trim()
        return (if (cut.isNotEmpty()) cut else raw.trim()).take(30)
    }

    fun rule(pkg: String, id: String, cls: String, hintKey: String): String =
        listOf(pkg, id, cls, hintKey).joinToString("|") { it.replace("|", " ") } + "|0"

    private fun keyOf(r: String): String = parts(r).take(4).joinToString("|")

    fun isSpecific(r: String): Boolean = parts(r)[1].isNotEmpty() || parts(r)[3].isNotEmpty()

    fun boxLocked(r: String): Boolean = parts(r)[4] == "1" && isSpecific(r)

    // The field's hint (or description) must START with the saved text.
    fun matches(r: String, pkg: String, id: String, cls: String, hint: String, desc: String): Boolean {
        val p = parts(r)
        if (p[0] != pkg || p[2] != cls) return false
        if (p[1].isNotEmpty() && p[1] != id) return false
        if (p[3].isEmpty()) return true
        return hint.startsWith(p[3], ignoreCase = true) || desc.startsWith(p[3], ignoreCase = true)
    }

    fun addBox(c: Context, r: String) {
        if (locked(c)) return
        val existing = boxes(c)
        if (existing.any { keyOf(it) == keyOf(r) }) return
        sp(c).edit().putStringSet("boxes", existing + r).apply()
    }

    fun removeBox(c: Context, r: String) {
        if (locked(c)) return
        sp(c).edit().putStringSet("boxes", boxes(c).filter { keyOf(it) != keyOf(r) }.toSet()).apply()
    }

    private fun replaceBox(c: Context, old: String, updated: String) {
        val rest = boxes(c).filter { keyOf(it) != keyOf(old) && keyOf(it) != keyOf(updated) }
        sp(c).edit().putStringSet("boxes", (rest + updated).toSet()).apply()
    }

    fun setBoxLock(c: Context, r: String, lock: Boolean) {
        if (locked(c)) return
        val p = parts(r)
        if (lock && !isSpecific(r)) return // never lock every field of an app
        replaceBox(c, r, "${p[0]}|${p[1]}|${p[2]}|${p[3]}|${if (lock) "1" else "0"}")
    }

    fun setBoxHint(c: Context, r: String, newKey: String) {
        if (locked(c)) return
        val p = parts(r)
        val key = newKey.replace("|", " ").trim()
        val updated = "${p[0]}|${p[1]}|${p[2]}|$key|${p[4]}"
        replaceBox(c, r, if (isSpecific(updated)) updated else "${p[0]}|${p[1]}|${p[2]}|$key|0")
    }

    fun startCapture(c: Context) {
        if (locked(c)) return
        sp(c).edit().putLong("capture_until", System.currentTimeMillis() + 60_000).apply()
    }

    fun stopCapture(c: Context) = sp(c).edit().remove("capture_until").apply()

    fun capturing(c: Context) = sp(c).getLong("capture_until", 0) > System.currentTimeMillis()

    // ================= inspector (no typed text is stored) =================
    fun seenEntry(pkg: String, id: String, cls: String, hint: String, desc: String): String =
        listOf(pkg, id, cls, hint, desc).joinToString("|") { it.replace("|", " ").replace("\n", " ") }

    fun seen(c: Context): List<String> =
        (sp(c).getString("seen", "") ?: "").split("\n").filter { it.isNotEmpty() }

    fun addSeen(c: Context, e: String) {
        val l = seen(c).filter { it != e }.takeLast(11) + e
        sp(c).edit().putString("seen", l.joinToString("\n")).apply()
    }

    fun clearSeen(c: Context) {
        if (locked(c)) return
        sp(c).edit().remove("seen").apply()
    }

    fun startInspect(c: Context) {
        if (locked(c)) return
        sp(c).edit().putLong("inspect_until", System.currentTimeMillis() + 120_000).apply()
    }

    fun inspecting(c: Context) = sp(c).getLong("inspect_until", 0) > System.currentTimeMillis()

    // ================= app blocker =================
    fun blockedApps(c: Context): Set<String> =
        (sp(c).getStringSet("blocked_apps", emptySet()) ?: emptySet()).toSet()

    fun setBlocked(c: Context, pkg: String, on: Boolean) {
        if (locked(c)) return
        val s = blockedApps(c)
        sp(c).edit().putStringSet("blocked_apps", if (on) s + pkg else s - pkg).apply()
    }

    // ================= settings guard (strict mode) =================
    // Settings pages whose TITLE contains one of these words are closed in strict mode.
    // Pages like Wi-Fi, Bluetooth, display and sound stay usable.
    val DEFAULT_KEYWORDS = listOf(
        "accessibility", "device admin", "developer options", "vpn", "private dns",
        "date & time", "date and time", "reset options", "factory reset", "erase all data",
        "usage access", "special app access", "display over other apps", "appear on top",
        "install unknown apps", "multiple users", "parental controls", "focusguard"
    )

    fun settingsKeywords(c: Context): List<String> =
        sp(c).getStringSet("kw", null)?.toList()?.sorted() ?: DEFAULT_KEYWORDS.sorted()

    fun saveKeywords(c: Context, l: Collection<String>) {
        if (locked(c)) return
        sp(c).edit()
            .putStringSet("kw", l.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet())
            .apply()
    }

    // Page log: shows the titles of Settings pages so you can add ones in your language.
    fun startPageLog(c: Context) {
        if (locked(c)) return
        sp(c).edit().putLong("pagelog_until", System.currentTimeMillis() + 120_000).apply()
    }

    fun pageLogging(c: Context) = sp(c).getLong("pagelog_until", 0) > System.currentTimeMillis()

    fun pages(c: Context): List<String> =
        (sp(c).getString("pages", "") ?: "").split("\n").filter { it.isNotEmpty() }

    fun addPage(c: Context, e: String) {
        val l = pages(c).filter { it != e }.takeLast(14) + e.replace("\n", " ")
        sp(c).edit().putString("pages", l.joinToString("\n")).apply()
    }

    fun clearPages(c: Context) {
        if (locked(c)) return
        sp(c).edit().remove("pages").apply()
    }

    // ================= site blocker (DNS) =================
    fun dnsHost(c: Context): String = sp(c).getString("dns_host", "") ?: ""

    fun setDnsHost(c: Context, host: String) {
        if (locked(c)) return
        sp(c).edit().putString("dns_host", host).apply()
    }

    // ================= misc =================
    fun serviceOn(c: Context): Boolean =
        Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.contains(c.packageName) == true
}
