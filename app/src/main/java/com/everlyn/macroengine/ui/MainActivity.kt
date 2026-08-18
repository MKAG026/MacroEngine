package com.everlyn.macroengine.ui

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.telecom.TelecomManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.everlyn.macroengine.admin.LockDeviceAdminReceiver
import com.everlyn.macroengine.prefs.PrefsStore

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: PrefsStore

    private lateinit var callLockCheckbox: CheckBox
    private lateinit var smsLockCheckbox: CheckBox
    private lateinit var keywordInput: EditText
    private lateinit var dialerStatusText: TextView
    private lateinit var phonePermissionStatusText: TextView
    private lateinit var contactsPermissionStatusText: TextView
    private lateinit var adminStatusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = PrefsStore(this)
        setupUi()
    }

    override fun onResume() {
        super.onResume()
        // Statuses can change while the user is off in Settings granting
        // the dialer role or device admin, so refresh every time we come back.
        refreshStatuses()
        // Catches the case where callLockEnabled was already true from a
        // previous session but a permission was never actually granted (e.g.
        // denied once, or revoked later) -- self-heals without requiring the
        // user to toggle the checkbox off and back on.
        if (prefs.callLockEnabled) {
            promptPhoneStatePermission()
            promptContactsPermission()
        }
    }

    private fun setupUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }

        val title = TextView(this).apply {
            text = "MacroEngine — Security"
            textSize = 22f
            setPadding(0, 0, 0, 32)
        }

        callLockCheckbox = CheckBox(this).apply {
            text = "Lock screen before incoming call is shown"
            isChecked = prefs.callLockEnabled
            setOnCheckedChangeListener { _, checked ->
                prefs.callLockEnabled = checked
                if (checked) {
                    promptDefaultDialerRole()
                    promptPhoneStatePermission()
                    promptContactsPermission()
                }
            }
        }
        dialerStatusText = TextView(this).apply { setPadding(0, 0, 0, 8) }
        phonePermissionStatusText = TextView(this).apply { setPadding(0, 0, 0, 8) }
        contactsPermissionStatusText = TextView(this).apply { setPadding(0, 0, 0, 24) }

        smsLockCheckbox = CheckBox(this).apply {
            text = "Enable SMS lock command"
            isChecked = prefs.smsLockEnabled
            setOnCheckedChangeListener { _, checked ->
                prefs.smsLockEnabled = checked
                if (checked) promptSmsPermission()
            }
        }
        keywordInput = EditText(this).apply {
            hint = "Keyword, e.g. Lock"
            setText(prefs.smsKeyword)
            setOnFocusChangeListener { _, hasFocus ->
                if (!hasFocus) prefs.smsKeyword = text.toString().trim().ifEmpty { "Lock" }
            }
        }

        val adminButton = Button(this).apply {
            text = "Grant device admin (required for both features)"
            setOnClickListener { promptDeviceAdmin() }
        }
        adminStatusText = TextView(this).apply { setPadding(0, 8, 0, 24) }

        root.addView(title)
        root.addView(callLockCheckbox)
        root.addView(dialerStatusText)
        root.addView(phonePermissionStatusText)
        root.addView(contactsPermissionStatusText)
        root.addView(smsLockCheckbox)
        root.addView(keywordInput)
        root.addView(adminButton)
        root.addView(adminStatusText)
        setContentView(root)
    }

    private fun refreshStatuses() {
        val telecomManager = getSystemService(TELECOM_SERVICE) as TelecomManager
        val isDefaultDialer = telecomManager.defaultDialerPackage == packageName
        dialerStatusText.text = if (isDefaultDialer) {
            "✓ MacroEngine is the default phone app"
        } else {
            "✗ Not the default phone app yet — required for this to work. Tap the checkbox to set it up."
        }

        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminComponent = ComponentName(this, LockDeviceAdminReceiver::class.java)
        adminStatusText.text = if (dpm.isAdminActive(adminComponent)) {
            "✓ Device admin active"
        } else {
            "✗ Device admin not active — locking won't work until granted."
        }

        val hasPhonePermission = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED
        phonePermissionStatusText.text = if (hasPhonePermission) {
            "✓ Phone permission granted"
        } else {
            "✗ Phone permission not granted — the incoming-call feature won't fire without this. Tap the checkbox to request it."
        }

        val hasContactsPermission = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED
        contactsPermissionStatusText.text = if (hasContactsPermission) {
            "✓ Contacts permission granted — callers will show by name"
        } else {
            "✗ Contacts permission not granted — callers will show as raw numbers only"
        }
    }

    private fun promptDefaultDialerRole() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(Context.ROLE_SERVICE) as RoleManager
            if (roleManager.isRoleAvailable(RoleManager.ROLE_DIALER) &&
                !roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
            ) {
                startActivity(roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER))
            }
        } else {
            @Suppress("DEPRECATION")
            val intent = Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, packageName)
            }
            startActivity(intent)
        }
    }

    private fun promptSmsPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECEIVE_SMS), 2001)
        }
    }

    /**
     * BUG FIX: the manifest declaring READ_PHONE_STATE / CALL_PHONE is not
     * enough on Android 6.0+ -- they're runtime ("dangerous") permissions and
     * need an explicit request-and-grant, same as the SMS one above. This was
     * previously only requested deep inside the outgoing-call button, which
     * most people testing the incoming-call feature never touch -- so the app
     * could be set as default dialer and still silently lack this permission,
     * with no visible error, just a call that does nothing.
     */
    private fun promptPhoneStatePermission() {
        val missing = listOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.CALL_PHONE)
            .filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 2002)
        }
    }

    /** Optional -- without this, the call screen just falls back to showing the raw number. */
    private fun promptContactsPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_CONTACTS), 2003)
        }
    }

    private fun promptDeviceAdmin() {
        val adminComponent = ComponentName(this, LockDeviceAdminReceiver::class.java)
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Needed so MacroEngine can lock your screen for the incoming-call and SMS-lock features."
            )
        }
        startActivity(intent)
    }
}
