package com.everlyn.macroengine.dialer

import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/**
 * A bare-bones dialer screen. Android requires an app to handle ACTION_DIAL
 * to even be eligible for the default-dialer role -- this exists to satisfy
 * that requirement, not as a polished phone-app UI. Outgoing calls aren't
 * this project's focus; incoming-call privacy and SMS lock are.
 */
class DialerActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val numberInput = EditText(this).apply {
            hint = "Phone number"
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            intent?.data?.schemeSpecificPart?.let { setText(it) }
        }
        val callButton = Button(this).apply {
            text = "Call"
            setOnClickListener { placeCall(numberInput.text.toString()) }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
            addView(TextView(this@DialerActivity).apply {
                text = "MacroEngine Dialer"
                textSize = 20f
            })
            addView(numberInput)
            addView(callButton)
        }
        setContentView(root)
    }

    private fun placeCall(number: String) {
        if (number.isBlank()) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CALL_PHONE), 3001)
            return
        }
        val telecomManager = getSystemService(TELECOM_SERVICE) as TelecomManager
        try {
            telecomManager.placeCall(Uri.fromParts("tel", number, null), null)
        } catch (e: SecurityException) {
            Toast.makeText(this, "Couldn't place call: permission denied", Toast.LENGTH_SHORT).show()
        }
    }
}
