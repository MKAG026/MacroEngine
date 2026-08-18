package com.everlyn.macroengine.admin

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

/**
 * Android requires every device-admin app to declare a DeviceAdminReceiver,
 * even if (like here) you only ever call the API from elsewhere (SmsReceiver,
 * LockingInCallService) and never need to react to admin lifecycle events
 * yourself. The onEnabled/onDisabled overrides just give the user quick
 * visible confirmation that the toggle in Settings actually took effect.
 */
class LockDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Toast.makeText(context, "MacroEngine can now lock the device", Toast.LENGTH_SHORT).show()
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        Toast.makeText(context, "MacroEngine device admin turned off", Toast.LENGTH_SHORT).show()
    }
}
