package com.lightdialer.phone

import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService

class MyInCallService : InCallService() {

    private val listener = object : CallManager.Listener {
        override fun onCallsChanged() {
            CallNotifier.update(applicationContext)
        }
    }

    override fun onCreate() {
        super.onCreate()
        CallManager.addListener(listener)
    }

    @Suppress("DEPRECATION")
    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallManager.attach(this)
        CallManager.onAudioState(callAudioState)
        CallManager.addCall(call)
        // Full-screen notification handles the lockscreen case; this covers the foreground case.
        try {
            startActivity(CallActivity.intent(this))
        } catch (e: Exception) {
            // Background start may be blocked; the notification's full-screen intent takes over.
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        CallManager.removeCall(call)
        if (!CallManager.hasCalls) CallNotifier.cancel(applicationContext)
    }

    @Suppress("DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        super.onCallAudioStateChanged(audioState)
        CallManager.onAudioState(audioState)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        CallManager.detach(this)
        CallManager.clear()
        CallNotifier.cancel(applicationContext)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        CallManager.removeListener(listener)
        super.onDestroy()
    }
}
