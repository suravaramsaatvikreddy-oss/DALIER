package com.lightdialer.phone

import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Singleton holding live calls handed over by [MyInCallService] and exposing
 * simple call controls. All callbacks arrive on the main thread.
 */
@Suppress("DEPRECATION")
object CallManager {

    interface Listener {
        fun onCallsChanged()
    }

    private val calls = CopyOnWriteArrayList<Call>()
    private val listeners = CopyOnWriteArrayList<Listener>()
    private var service: InCallService? = null

    @Volatile var muted = false
        private set
    @Volatile var speakerOn = false
        private set

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) = notifyChanged()
        override fun onDetailsChanged(call: Call, details: Call.Details) = notifyChanged()
    }

    /** The call the UI should currently present. */
    val primary: Call?
        get() = calls.firstOrNull { it.state == Call.STATE_RINGING }
            ?: calls.firstOrNull { it.state == Call.STATE_ACTIVE }
            ?: calls.firstOrNull { it.state != Call.STATE_HOLDING }
            ?: calls.firstOrNull()

    val hasCalls: Boolean get() = calls.isNotEmpty()

    fun addListener(l: Listener) {
        listeners.addIfAbsent(l)
    }

    fun removeListener(l: Listener) {
        listeners.remove(l)
    }

    fun attach(s: InCallService) {
        service = s
    }

    fun detach(s: InCallService) {
        if (service === s) service = null
    }

    fun addCall(call: Call) {
        if (calls.contains(call)) return
        call.registerCallback(callback)
        calls.add(call)
        notifyChanged()
    }

    fun removeCall(call: Call) {
        call.unregisterCallback(callback)
        calls.remove(call)
        notifyChanged()
    }

    fun clear() {
        calls.forEach { it.unregisterCallback(callback) }
        calls.clear()
        muted = false
        speakerOn = false
        notifyChanged()
    }

    fun onAudioState(state: CallAudioState?) {
        muted = state?.isMuted == true
        speakerOn = state?.route == CallAudioState.ROUTE_SPEAKER
        notifyChanged()
    }

    // ---- Controls ---------------------------------------------------------

    fun answer() {
        primary?.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun decline() {
        primary?.reject(false, null)
    }

    fun hangup() {
        primary?.disconnect()
    }

    fun toggleMute() {
        service?.setMuted(!muted)
    }

    fun toggleSpeaker() {
        service?.setAudioRoute(
            if (speakerOn) CallAudioState.ROUTE_WIRED_OR_EARPIECE
            else CallAudioState.ROUTE_SPEAKER
        )
    }

    private fun notifyChanged() {
        listeners.forEach { it.onCallsChanged() }
    }
}
