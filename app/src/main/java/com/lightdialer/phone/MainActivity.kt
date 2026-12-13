package com.lightdialer.phone

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var display: TextView
    private lateinit var banner: TextView
    private val number = StringBuilder()
    private var pendingCallNumber: String? = null

    private val startupPermissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            requestRoleIfNeeded()
        }

    private val callPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val n = pendingCallNumber
            pendingCallNumber = null
            if (!granted) {
                toast(R.string.toast_call_permission)
            } else if (n != null) {
                placeCall(n)
            }
        }

    private val roleLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            updateBanner()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        findViewById<View>(R.id.root).applySystemBarsPadding()
        display = findViewById(R.id.numberDisplay)
        banner = findViewById(R.id.defaultBanner)

        buildKeypad(findViewById(R.id.keypad))

        val backspace = findViewById<View>(R.id.backspaceButton)
        backspace.setOnClickListener {
            if (number.isNotEmpty()) {
                number.deleteCharAt(number.length - 1)
                refreshDisplay()
            }
        }
        backspace.setOnLongClickListener {
            number.clear()
            refreshDisplay()
            true
        }

        findViewById<View>(R.id.callButton).setOnClickListener {
            val n = number.toString()
            if (n.isEmpty()) toast(R.string.toast_enter_number) else placeCall(n)
        }

        banner.setOnClickListener { requestRoleIfNeeded() }

        handleIntent(intent)
        refreshDisplay()

        if (savedInstanceState == null) startupFlow()
    }

    override fun onResume() {
        super.onResume()
        updateBanner()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
        refreshDisplay()
    }

    // ---- Startup: permissions, then default-dialer role --------------------

    private fun startupFlow() {
        val wanted = mutableListOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wanted += Manifest.permission.POST_NOTIFICATIONS
        }
        val missing = wanted.filter { !isGranted(it) }
        if (missing.isEmpty()) requestRoleIfNeeded()
        else startupPermissions.launch(missing.toTypedArray())
    }

    private fun requestRoleIfNeeded() {
        val roleIntent = DialerRole.requestIntent(this)
        if (roleIntent == null) {
            updateBanner()
            return
        }
        try {
            roleLauncher.launch(roleIntent)
        } catch (e: ActivityNotFoundException) {
            updateBanner()
        }
    }

    private fun updateBanner() {
        banner.visibility = if (DialerRole.isHeld(this)) View.GONE else View.VISIBLE
    }

    // ---- Dialing -----------------------------------------------------------

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_DIAL || intent.action == Intent.ACTION_VIEW) {
            val data = intent.data
            if (data != null && data.scheme == "tel") {
                val raw = data.schemeSpecificPart.orEmpty()
                number.clear()
                number.append(raw.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }.take(MAX_DIGITS))
            }
        }
    }

    private fun placeCall(n: String) {
        if (!isGranted(Manifest.permission.CALL_PHONE)) {
            pendingCallNumber = n
            callPermission.launch(Manifest.permission.CALL_PHONE)
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", n, null)))
        } catch (e: SecurityException) {
            pendingCallNumber = n
            callPermission.launch(Manifest.permission.CALL_PHONE)
        } catch (e: ActivityNotFoundException) {
            toast(R.string.toast_no_call_app)
        }
    }

    // ---- Keypad ------------------------------------------------------------

    private fun buildKeypad(container: LinearLayout) {
        val rows = listOf(
            listOf("1" to "", "2" to "ABC", "3" to "DEF"),
            listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
            listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
            listOf("*" to "", "0" to "+", "#" to "")
        )
        val margin = dp(5)
        for (row in rows) {
            val rowView = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            }
            for ((digit, letters) in row) {
                val key = layoutInflater.inflate(R.layout.item_key, rowView, false)
                key.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                    .apply { setMargins(margin, margin, margin, margin) }
                key.findViewById<TextView>(R.id.keyDigit).text = digit
                key.findViewById<TextView>(R.id.keyLetters).text = letters
                key.setOnClickListener {
                    it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    append(digit)
                }
                if (digit == "0") {
                    key.setOnLongClickListener {
                        it.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        append("+")
                        true
                    }
                }
                rowView.addView(key)
            }
            container.addView(rowView)
        }
    }

    private fun append(s: String) {
        if (number.length >= MAX_DIGITS) return
        number.append(s)
        refreshDisplay()
    }

    private fun refreshDisplay() {
        display.text = PhoneFormat.format(number.toString())
    }

    // ---- Helpers -----------------------------------------------------------

    private fun isGranted(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_SHORT).show()

    private fun Context.dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val MAX_DIGITS = 32
    }
}
