WordGuard v4

- No PIN: the app opens straight to settings.
- Each saved chat box has "Block ALL typing in this box": anything typed, pasted or
  dictated there is cleared immediately (works with or without the "only boxes" switch).
- Words, presets, chat-box capture as in v3.

UPDATE ON GITHUB (replace same-named files):
  app/src/main/java/com/example/wordguard/MainActivity.kt
  app/src/main/java/com/example/wordguard/Prefs.kt
  app/src/main/java/com/example/wordguard/GuardService.kt
Then Actions > Build APK. Uninstall the old app first, then install and re-enable accessibility.

v4.1: chat boxes are now matched by app + field type + hint text (e.g. "Message"), not just app.
A box with no hint and no ID cannot be set to "Block ALL typing" (it would hit every field).
Re-add your chat boxes after updating (old saved boxes are less precise).

v4.2: match is now "hint STARTS with" (tighter). Added Inspector (see what each field exposes,
tap "Use as chat box" on the exact one you want) and a version label at the top of the app.

v5.0: FocusGuard home screen with tools.
- App Blocker (new): pick apps; they close (home screen) whenever they open.
- Word Guard: the previous screen, unchanged, now one tool.
Files: MainActivity (home), AppBlockActivity, WordGuardActivity, BaseActivity (shared helpers),
Prefs, GuardService. Also replace AndroidManifest.xml, res/xml/accessibility_config.xml, res/values/strings.xml.

v6.0 - Strict Mode, Settings guard, safe-mode prompt guard, Site Blocker (Private DNS)
New files: Dns.kt, StrictActivity.kt, SiteBlockActivity.kt
Changed:   Prefs.kt, GuardService.kt, BaseActivity.kt, MainActivity.kt, AppBlockActivity.kt,
           WordGuardActivity.kt, AndroidManifest.xml, res/xml/accessibility_config.xml, res/values/strings.xml
All Kotlin was compile-checked against Android API 33 stubs. Not yet run on a real phone.
TEST STRICT MODE FOR 1 HOUR FIRST: nothing can be changed or turned off until it ends.
Optional automatic DNS (needs a computer once):
  adb shell pm grant com.example.wordguard android.permission.WRITE_SECURE_SETTINGS

v7.0
- Strict mode is now locked by a password (no timer). One button: "JUICE OF MY EXPERIENCE".
  It turns every protection on and locks all settings until the password is entered.
- While locked, the Lock screen shows only a password box.
- Wrong passwords: 5 in a row start a delay that keeps growing.
- System install/uninstall screens are closed in strict mode.
- Uninstall protection (device admin): enable it on the Lock screen before locking.
- Forgot the password? Remove the app by your own means.
New files: AdminReceiver.kt, res/xml/device_admin.xml. Changed: Prefs, BaseActivity, StrictActivity,
GuardService, MainActivity, SiteBlockActivity, AndroidManifest.xml.
