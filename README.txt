BUILD
1. Android Studio > open this folder (WordGuard). Let Gradle sync.
2. Build > Build APK(s). Install on the child's phone.
3. Phone: Settings > Accessibility > Installed apps > WordGuard > On.
4. Edit blockedWords in GuardService.kt, rebuild after changes.
Tell your child it is installed and why. Test with a harmless word first.

NO ANDROID STUDIO? BUILD ON GITHUB (free)
1. Create a PRIVATE repo on github.com and upload this whole folder (keep the .github folder).
2. Open the Actions tab > "Build APK" > Run workflow.
3. When it finishes (~5 min), download the artifact "WordGuard-debug-apk" and unzip it.
4. Send app-debug.apk to the phone and install it.
