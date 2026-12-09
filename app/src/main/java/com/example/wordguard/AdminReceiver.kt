package com.example.wordguard

import android.app.admin.DeviceAdminReceiver

// Having this registered makes Android refuse to uninstall FocusGuard until it is removed.
class AdminReceiver : DeviceAdminReceiver()
