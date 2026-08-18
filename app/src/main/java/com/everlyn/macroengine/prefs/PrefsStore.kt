package com.everlyn.macroengine.prefs

import android.content.Context

/**
 * This app only has two features and a handful of settings, so a full
 * JSON-backed macro store (as earlier versions used) is overkill. Plain
 * SharedPreferences is simpler and just as reliable for this scope.
 */
class PrefsStore(context: Context) {
    private val prefs = context.getSharedPreferences("macro_engine_prefs", Context.MODE_PRIVATE)

    var smsLockEnabled: Boolean
        get() = prefs.getBoolean(KEY_SMS_LOCK_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_SMS_LOCK_ENABLED, value).apply()

    var smsKeyword: String
        get() = prefs.getString(KEY_SMS_KEYWORD, "Lock") ?: "Lock"
        set(value) = prefs.edit().putString(KEY_SMS_KEYWORD, value).apply()

    var callLockEnabled: Boolean
        get() = prefs.getBoolean(KEY_CALL_LOCK_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_CALL_LOCK_ENABLED, value).apply()

    companion object {
        private const val KEY_SMS_LOCK_ENABLED = "sms_lock_enabled"
        private const val KEY_SMS_KEYWORD = "sms_keyword"
        private const val KEY_CALL_LOCK_ENABLED = "call_lock_enabled"
    }
}
