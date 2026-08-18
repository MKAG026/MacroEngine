package com.everlyn.macroengine.triggers

import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.everlyn.macroengine.admin.LockDeviceAdminReceiver
import com.everlyn.macroengine.prefs.PrefsStore

/**
 * Manifest-declared (not dynamically registered) because SMS_RECEIVED is one
 * of the few implicit broadcasts still exempt from Android 8+'s background
 * broadcast restrictions -- this keeps working even if the app was killed.
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val prefs = PrefsStore(context)
        if (!prefs.smsLockEnabled) return

        val keyword = prefs.smsKeyword.trim()
        if (keyword.isEmpty()) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        // A single text can arrive split across multiple PDU parts; stitch it back together.
        val body = messages.joinToString(separator = "") { it.messageBody ?: "" }.trim()
        if (body.isEmpty()) return

        // Exact match (case-insensitive) rather than "contains", so an unrelated
        // text that happens to mention the keyword doesn't accidentally lock the phone.
        if (!body.equals(keyword, ignoreCase = true)) return

        lockDevice(context)
    }

    private fun lockDevice(context: Context) {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return
        val adminComponent = ComponentName(context, LockDeviceAdminReceiver::class.java)
        if (!dpm.isAdminActive(adminComponent)) return
        dpm.lockNow()
    }
}
