package com.lightdialer.phone

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.telecom.Call
import android.view.View
import android.view.WindowManager
import android.widget.Chronometer
import android.widget.ImageButton
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class CallActivity : AppCompatActivity() {

    private lateinit var avatar: TextView
    private lateinit var nameText: TextView
    private lateinit var numberText: TextView
    private lateinit var stateText: TextView
    private lateinit var chrono: Chronometer
    private lateinit var incomingRow: View
    private lateinit var activeRow: View
    private lateinit var muteBtn: ImageButton
    private lateinit var speakerBtn: ImageButton
    private lateinit var endBtn: ImageButton

    private val handler = Handler(Looper.getMainLooper())
    private val finishRunnable = Runnable { finishAndRemoveTask() }

    private var shownNumber: String? = null
    private var contactName: String? = null
    private var hadCall = false
    private var chronoRunning = false

    private val listener = object : CallManager.Listener {
        override fun onCallsChanged() = render()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockscreen()
        setContentView(R.layout.activity_call)

        findViewById<View>(R.id.callRoot).applySystemBarsPadding()
        avatar = findViewById(R.id.avatar)
        nameText = findViewById(R.id.callerName)
        numberText = findViewById(R.id.callerNumber)
        stateText = findViewById(R.id.callState)
        chrono = findViewById(R.id.chronometer)
        incomingRow = findViewById(R.id.incomingRow)
        activeRow = findViewById(R.id.activeRow)
        muteBtn = findViewById(R.id.muteButton)
        speakerBtn = findViewById(R.id.speakerButton)
        endBtn = findViewById(R.id.endButton)

        findViewById<View>(R.id.acceptButton).setOnClickListener { CallManager.answer() }
        findViewById<View>(R.id.declineButton).setOnClickListener { CallManager.decline() }
        muteBtn.setOnClickListener { CallManager.toggleMute() }
        speakerBtn.setOnClickListener { CallManager.toggleSpeaker() }
        endBtn.setOnClickListener { CallManager.hangup() }
    }

    override fun onStart() {
        super.onStart()
        CallManager.addListener(listener)
        render()
    }

    override fun onStop() {
        CallManager.removeListener(listener)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        render()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun configureLockscreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    // ---- Rendering ---------------------------------------------------------

    @Suppress("DEPRECATION")
    private fun render() {
        val call = CallManager.primary
        if (call == null) {
            showEnded()
            return
        }
        handler.removeCallbacks(finishRunnable)
        hadCall = true

        val number = call.details?.handle?.schemeSpecificPart.orEmpty()
        if (number != shownNumber) {
            shownNumber = number
            contactName = null
            bindIdentity()
            ContactLookup.lookup(this, number) { name ->
                if (!isDestroyed && number == shownNumber) {
                    contactName = name
                    bindIdentity()
                }
            }
        }
        applyState(call, call.state)
    }

    private fun bindIdentity() {
        val number = shownNumber.orEmpty()
        val name = contactName
        nameText.text = name ?: getString(R.string.unknown_caller)
        numberText.text = if (number.isEmpty()) getString(R.string.private_number)
        else PhoneFormat.format(number)
        avatar.text = name?.trim()?.firstOrNull { it.isLetterOrDigit() }
            ?.uppercaseChar()?.toString() ?: "#"
    }

    private fun applyState(call: Call, state: Int) {
        val ringing = state == Call.STATE_RINGING
        val disconnected = state == Call.STATE_DISCONNECTED || state == Call.STATE_DISCONNECTING

        incomingRow.visibility = if (ringing) View.VISIBLE else View.GONE
        activeRow.visibility = if (ringing) View.GONE else View.VISIBLE
        setControlsEnabled(!disconnected)

        stateText.setText(
            when (state) {
                Call.STATE_RINGING -> R.string.state_incoming
                Call.STATE_ACTIVE -> R.string.state_connected
                Call.STATE_HOLDING -> R.string.state_on_hold
                Call.STATE_DISCONNECTED, Call.STATE_DISCONNECTING -> R.string.state_disconnected
                else -> R.string.state_dialing
            }
        )

        when {
            state == Call.STATE_ACTIVE || state == Call.STATE_HOLDING -> startChrono(call)
            disconnected -> stopChrono()
            else -> {
                stopChrono()
                chrono.visibility = View.GONE
            }
        }

        setToggle(muteBtn, CallManager.muted)
        setToggle(speakerBtn, CallManager.speakerOn)

        if (disconnected) scheduleFinish()
    }

    private fun startChrono(call: Call) {
        if (chronoRunning) return
        val connect = call.details?.connectTimeMillis ?: 0L
        val elapsed = if (connect > 0) (System.currentTimeMillis() - connect).coerceAtLeast(0L) else 0L
        chrono.base = SystemClock.elapsedRealtime() - elapsed
        chrono.visibility = View.VISIBLE
        chrono.start()
        chronoRunning = true
    }

    private fun stopChrono() {
        chrono.stop()
        chronoRunning = false
    }

    private fun showEnded() {
        if (!hadCall) {
            finishAndRemoveTask()
            return
        }
        stateText.setText(R.string.state_disconnected)
        stopChrono()
        incomingRow.visibility = View.GONE
        activeRow.visibility = View.VISIBLE
        setControlsEnabled(false)
        scheduleFinish()
    }

    private fun scheduleFinish() {
        handler.removeCallbacks(finishRunnable)
        handler.postDelayed(finishRunnable, FINISH_DELAY_MS)
    }

    private fun setControlsEnabled(enabled: Boolean) {
        for (b in listOf(muteBtn, speakerBtn, endBtn)) {
            b.isEnabled = enabled
            b.alpha = if (enabled) 1f else 0.4f
        }
    }

    private fun setToggle(btn: ImageButton, on: Boolean) {
        btn.setBackgroundResource(if (on) R.drawable.bg_circle_active else R.drawable.bg_circle_grey)
        btn.imageTintList = ColorStateList.valueOf(getColor(if (on) R.color.bg else R.color.white))
    }

    companion object {
        private const val FINISH_DELAY_MS = 1500L

        fun intent(context: Context): Intent =
            Intent(context, CallActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }
}
