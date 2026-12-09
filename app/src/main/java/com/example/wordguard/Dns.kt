package com.example.wordguard

import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings

// Adult-site blocking through Android's "Private DNS". The filtering and the blocklists
// are run and kept up to date by the DNS provider, so this app needs no internet access.
object Dns {
    class Provider(val name: String, val host: String, val note: String)

    val PROVIDERS = listOf(
        Provider(
            "CleanBrowsing Family",
            "family-filter-dns.cleanbrowsing.org",
            "Blocks adult sites, mixed-content sites, proxy/VPN domains and malware. Forces safe search."
        ),
        Provider(
            "CleanBrowsing Adult",
            "adult-filter-dns.cleanbrowsing.org",
            "Blocks adult sites. Allows mixed-content sites such as Reddit. Does not block proxies/VPNs."
        ),
        Provider(
            "Cloudflare Family",
            "family.cloudflare-dns.com",
            "Blocks adult sites and malware."
        )
    )

    private const val MODE = "private_dns_mode"
    private const val HOST = "private_dns_specifier"

    fun mode(c: Context): String = Settings.Global.getString(c.contentResolver, MODE) ?: ""
    fun host(c: Context): String = Settings.Global.getString(c.contentResolver, HOST) ?: ""

    fun isApplied(c: Context, wanted: String): Boolean =
        mode(c) == "hostname" && host(c).equals(wanted, ignoreCase = true)

    // Needs a one-time grant from a computer (see the Site Blocker screen).
    fun hasPermission(c: Context): Boolean =
        c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED

    fun apply(c: Context, wanted: String): Boolean {
        if (wanted.isEmpty() || !hasPermission(c)) return false
        return try {
            Settings.Global.putString(c.contentResolver, HOST, wanted)
            Settings.Global.putString(c.contentResolver, MODE, "hostname")
            true
        } catch (e: SecurityException) {
            false
        }
    }

    // Puts the chosen filter back if someone changed it.
    fun enforce(c: Context) {
        val wanted = Prefs.dnsHost(c)
        if (wanted.isEmpty() || !Prefs.dnsEnforce(c)) return
        if (!isApplied(c, wanted)) apply(c, wanted)
    }

    val uris = listOf(Settings.Global.getUriFor(MODE), Settings.Global.getUriFor(HOST))
}
