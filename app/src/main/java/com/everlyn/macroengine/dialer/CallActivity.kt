package com.everlyn.macroengine.dialer

import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.util.Locale

/**
 * Handles the entire lifecycle of a call from this app's side, in three states:
 *
 * 1. RINGING_LOCKED  -- phone is locked, screen shows nothing but "Incoming
 *    call -- unlock to view". No caller info anywhere on screen yet.
 * 2. RINGING_REVEALED -- user authenticated via requestUnlock(). Caller name
 *    (resolved from Contacts) or raw number now shown, with Answer/Decline.
 * 3. ACTIVE -- call connected. Real in-call controls: mute, speaker, a visible
 *    duration timer, and a proper End Call button. This state didn't exist in
 *    the first version of this screen -- answering used to just close the
 *    activity with no way to hang up afterward, which defeated the point of
 *    a "privacy" feature if you're then stuck unable to end the call.
 */
class CallActivity : AppCompatActivity() {

    private enum class UiState { RINGING_LOCKED, RINGING_REVEALED, ACTIVE }

    private lateinit var root: FrameLayout
    private var state = UiState.RINGING_LOCKED
    private var resolvedName: String? = null

    private val durationHandler = Handler(Looper.getMainLooper())
    private var callStartMillis: Long = 0L
    private var durationTextView: TextView? = null
    private val durationTicker = object : Runnable {
        override fun run() {
            durationTextView?.text = formatDuration(System.currentTimeMillis() - callStartMillis)
            durationHandler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setupShowOverLockScreen()

        root = FrameLayout(this).apply { setBackgroundColor(BG_COLOR) }
        setContentView(root)

        LockingInCallService.listener = LockingInCallService.CallStateListener { call ->
            runOnUiThread { onCallStateChanged(call) }
        }
        LockingInCallService.audioStateListener = LockingInCallService.AudioStateListener {
            runOnUiThread { if (state == UiState.ACTIVE) render() }
        }

        onCallStateChanged(LockingInCallService.activeCall)
    }

    override fun onDestroy() {
        super.onDestroy()
        LockingInCallService.listener = null
        LockingInCallService.audioStateListener = null
        durationHandler.removeCallbacks(durationTicker)
    }

    // ---------- Call state plumbing ----------

    private fun onCallStateChanged(call: Call?) {
        if (call == null || call.state == Call.STATE_DISCONNECTED) {
            finish()
            return
        }
        val newState = when {
            call.state == Call.STATE_ACTIVE -> UiState.ACTIVE
            state == UiState.ACTIVE -> UiState.ACTIVE // don't regress out of active on transient states
            resolvedName != null || state == UiState.RINGING_REVEALED -> UiState.RINGING_REVEALED
            else -> UiState.RINGING_LOCKED
        }
        if (newState == UiState.ACTIVE && state != UiState.ACTIVE) {
            callStartMillis = call.details?.connectTimeMillis?.takeIf { it > 0 } ?: System.currentTimeMillis()
            durationHandler.post(durationTicker)
        }
        state = newState
        render()
    }

    // ---------- Unlock flow (same mechanism as before) ----------

    private fun setupShowOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
    }

    /**
     * Uses ACTION_CONFIRM_DEVICE_CREDENTIALS rather than
     * KeyguardManager.requestDismissKeyguard(), since the latter only exists
     * on Android 8.0+ and this app needs to run on Android 7 too.
     */
    private fun requestUnlock() {
        val keyguardManager = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        if (!keyguardManager.isKeyguardLocked) {
            revealCallerInfo()
            return
        }
        val intent = keyguardManager.createConfirmDeviceCredentialIntent(
            "Unlock to view caller",
            "Confirm your PIN, pattern, password, or biometric to see who's calling."
        )
        if (intent == null) {
            revealCallerInfo() // no lock screen security set up at all -- nothing to gate behind
            return
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, REQUEST_CONFIRM_CREDENTIALS)
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CONFIRM_CREDENTIALS && resultCode == RESULT_OK) {
            revealCallerInfo()
        }
    }

    private fun revealCallerInfo() {
        val call = LockingInCallService.activeCall
        val number = call?.details?.handle?.schemeSpecificPart
        resolvedName = ContactLookup.resolveName(this, number)
        state = UiState.RINGING_REVEALED
        render()
    }

    // ---------- Call actions ----------

    private fun answerCall() {
        LockingInCallService.stopRinging()
        LockingInCallService.activeCall?.answer(0) // 0 = VideoProfile.STATE_AUDIO_ONLY
    }

    private fun declineCall() {
        LockingInCallService.stopRinging()
        LockingInCallService.activeCall?.reject(false, null)
        finish()
    }

    private fun endCall() {
        LockingInCallService.activeCall?.disconnect()
        finish()
    }

    // ---------- Rendering ----------

    private fun render() {
        root.removeAllViews()
        durationTextView = null

        when (state) {
            UiState.RINGING_LOCKED -> renderRingingLocked()
            UiState.RINGING_REVEALED -> renderRingingRevealed()
            UiState.ACTIVE -> renderActive()
        }
    }

    private fun renderRingingLocked() {
        val content = verticalContainer()
        content.addView(avatarCircle(null, isLocked = true))
        content.addView(spacer(32))
        content.addView(bigText("Incoming call"))
        content.addView(smallText("Unlock to view caller"))
        content.addView(spacer(48))
        content.addView(pillButton("Unlock to view", ACCENT_COLOR) { requestUnlock() })
        root.addView(content)
    }

    private fun renderRingingRevealed() {
        val call = LockingInCallService.activeCall
        val number = call?.details?.handle?.schemeSpecificPart ?: "Unknown number"
        val displayName = resolvedName

        val content = verticalContainer()
        content.addView(avatarCircle(displayName, isLocked = false))
        content.addView(spacer(24))
        content.addView(bigText(displayName ?: number))
        if (displayName != null) content.addView(smallText(number))
        content.addView(spacer(64))

        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        buttonRow.addView(iconColumn("✕", "Decline", DECLINE_COLOR) { declineCall() })
        buttonRow.addView(spacer(64, horizontal = true))
        buttonRow.addView(iconColumn("✓", "Answer", ANSWER_COLOR) { answerCall() })
        content.addView(buttonRow)

        root.addView(content)
    }

    private fun renderActive() {
        val call = LockingInCallService.activeCall
        val number = call?.details?.handle?.schemeSpecificPart ?: "Unknown number"
        val displayName = resolvedName

        val content = verticalContainer()
        content.addView(avatarCircle(displayName, isLocked = false))
        content.addView(spacer(24))
        content.addView(bigText(displayName ?: number))
        if (displayName != null) content.addView(smallText(number))
        content.addView(spacer(12))

        val duration = TextView(this).apply {
            text = "00:00"
            textSize = 16f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }
        durationTextView = duration
        content.addView(duration)
        content.addView(spacer(56))

        val controlRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        controlRow.addView(
            iconColumn(
                if (LockingInCallService.isMuted()) "🔇" else "🎤",
                if (LockingInCallService.isMuted()) "Unmute" else "Mute",
                if (LockingInCallService.isMuted()) ACCENT_COLOR else NEUTRAL_COLOR
            ) { LockingInCallService.toggleMute(); render() }
        )
        controlRow.addView(spacer(32, horizontal = true))
        controlRow.addView(
            iconColumn(
                "🔊",
                if (LockingInCallService.isOnSpeaker()) "Speaker on" else "Speaker",
                if (LockingInCallService.isOnSpeaker()) ACCENT_COLOR else NEUTRAL_COLOR
            ) { LockingInCallService.toggleSpeaker(); render() }
        )
        content.addView(controlRow)
        content.addView(spacer(48))
        content.addView(iconColumn("☎", "End Call", DECLINE_COLOR) { endCall() })

        root.addView(content)
        durationTextView?.text = formatDuration(System.currentTimeMillis() - callStartMillis)
    }

    // ---------- Small view-building helpers ----------

    private fun verticalContainer(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )
        setPadding(64, 0, 64, 0)
    }

    private fun avatarCircle(name: String?, isLocked: Boolean): View {
        val size = 220
        val label = TextView(this).apply {
            text = when {
                isLocked -> "🔒"
                !name.isNullOrBlank() -> name.trim().take(1).uppercase(Locale.getDefault())
                else -> "📞"
            }
            textSize = if (isLocked || name.isNullOrBlank()) 48f else 64f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        return FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(size, size)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (isLocked) NEUTRAL_COLOR else avatarColorFor(name))
            }
            addView(
                label,
                FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT).apply {
                    gravity = Gravity.CENTER
                }
            )
        }
    }

    private fun avatarColorFor(name: String?): Int {
        if (name.isNullOrBlank()) return NEUTRAL_COLOR
        // Deterministic-ish color per name so the same contact always gets the same avatar color.
        val palette = listOf(0xFF7C4DFF.toInt(), 0xFF00BFA5.toInt(), 0xFFFF6D00.toInt(), 0xFF2979FF.toInt(), 0xFFD500F9.toInt())
        return palette[Math.abs(name.hashCode()) % palette.size]
    }

    private fun bigText(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 24f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    private fun smallText(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 15f
        setTextColor(Color.LTGRAY)
        gravity = Gravity.CENTER
        setPadding(0, 8, 0, 0)
    }

    private fun spacer(heightPx: Int, horizontal: Boolean = false): View = View(this).apply {
        layoutParams = if (horizontal) {
            LinearLayout.LayoutParams(heightPx, 1)
        } else {
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, heightPx)
        }
    }

    private fun pillButton(label: String, color: Int, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        setTextColor(Color.WHITE)
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 100f
            setColor(color)
        }
        setPadding(64, 32, 64, 32)
        setOnClickListener { onClick() }
    }

    private fun iconColumn(symbol: String, label: String, color: Int, onClick: () -> Unit): LinearLayout {
        val button = TextView(this).apply {
            text = symbol
            textSize = 28f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(140, 140)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color)
            }
            isClickable = true
            setOnClickListener { onClick() }
        }
        val caption = TextView(this).apply {
            text = label
            textSize = 13f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 0)
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(button)
            addView(caption)
        }
    }

    private fun formatDuration(millis: Long): String {
        val totalSeconds = (millis / 1000).coerceAtLeast(0)
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }

    companion object {
        private const val REQUEST_CONFIRM_CREDENTIALS = 4001
        private val BG_COLOR = Color.parseColor("#121212")
        private val ACCENT_COLOR = 0xFF7C4DFF.toInt()
        private val ANSWER_COLOR = 0xFF2E7D32.toInt()
        private val DECLINE_COLOR = 0xFFD32F2F.toInt()
        private val NEUTRAL_COLOR = 0xFF424242.toInt()
    }
}
