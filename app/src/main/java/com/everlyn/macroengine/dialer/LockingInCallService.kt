package com.everlyn.macroengine.dialer

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import com.everlyn.macroengine.admin.LockDeviceAdminReceiver
import com.everlyn.macroengine.prefs.PrefsStore

/**
 * Registered as the app's InCallService (see AndroidManifest). Once this app
 * is set as the default dialer, Android routes all call UI responsibility
 * here instead of the system dialer -- this class is now "the phone app" as
 * far as incoming/active calls are concerned, which includes the full active
 * call (mute, speaker, hang up), not just the incoming-ring moment.
 */
class LockingInCallService : InCallService() {

    override fun onCreate() {
        super.onCreate()
        serviceInstance = this
    }

    override fun onDestroy() {
        super.onDestroy()
        if (serviceInstance === this) {
            serviceInstance = null
        }
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState) {
        super.onCallAudioStateChanged(audioState)
        currentAudioState = audioState
        audioStateListener?.onAudioStateChanged(audioState)
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        activeCall = call
        listener?.onCallChanged(call)

        call.registerCallback(object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                listener?.onCallChanged(call)
                // Stop ringing the moment the call leaves the ringing state for
                // any reason (answered here, answered/rejected elsewhere, etc.),
                // not just on full disconnect.
                if (state != Call.STATE_RINGING) {
                    ringtonePlayer?.stop()
                }
            }
        })

        if (call.state == Call.STATE_RINGING) {
            handleIncomingRing()
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        ringtonePlayer?.stop()
        if (activeCall === call) {
            activeCall = null
        }
        listener?.onCallChanged(null)
    }

    private fun handleIncomingRing() {
        val prefs = PrefsStore(this)

        if (ringtonePlayer == null) {
            ringtonePlayer = RingtonePlayer(this)
        }
        ringtonePlayer?.start()

        if (prefs.callLockEnabled) {
            // If the phone happens to already be unlocked when the call comes
            // in, force it locked right away so the guard screen (not caller
            // ID) is what shows. If it was already locked, this is a no-op --
            // the guard screen still takes over the incoming-call display.
            val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            val adminComponent = ComponentName(this, LockDeviceAdminReceiver::class.java)
            if (dpm?.isAdminActive(adminComponent) == true) {
                dpm.lockNow()
            }
        }

        val intent = Intent(this, CallActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    companion object {
        /** The call currently being handled -- read by CallActivity to answer/reject/hang up. */
        var activeCall: Call? = null
            private set

        /** The running InCallService instance -- mute/speaker are instance methods on the
         *  service itself (not the Call), so CallActivity needs this to control them. A normal
         *  bindService() call won't work here: BIND_INCALL_SERVICE is a system-only permission
         *  our own app doesn't hold, even for its own service, so a plain companion reference
         *  (set in onCreate/onDestroy) is the standard way apps in this position reach their
         *  own running InCallService instance. */
        private var serviceInstance: LockingInCallService? = null

        private var ringtonePlayer: RingtonePlayer? = null
        private var currentAudioState: CallAudioState? = null

        /** Lets CallActivity react live to call state changes (answered elsewhere, disconnected, etc). */
        var listener: CallStateListener? = null

        /** Lets CallActivity reflect real mute/speaker state instead of guessing. */
        var audioStateListener: AudioStateListener? = null

        fun stopRinging() {
            ringtonePlayer?.stop()
        }

        fun toggleMute() {
            val muted = currentAudioState?.isMuted ?: false
            serviceInstance?.setMuted(!muted)
        }

        fun toggleSpeaker() {
            val onSpeaker = currentAudioState?.route == CallAudioState.ROUTE_SPEAKER
            val target = if (onSpeaker) CallAudioState.ROUTE_EARPIECE else CallAudioState.ROUTE_SPEAKER
            serviceInstance?.setAudioRoute(target)
        }

        fun isMuted(): Boolean = currentAudioState?.isMuted ?: false
        fun isOnSpeaker(): Boolean = currentAudioState?.route == CallAudioState.ROUTE_SPEAKER
    }

    fun interface CallStateListener {
        fun onCallChanged(call: Call?)
    }

    fun interface AudioStateListener {
        fun onAudioStateChanged(audioState: CallAudioState)
    }
}
