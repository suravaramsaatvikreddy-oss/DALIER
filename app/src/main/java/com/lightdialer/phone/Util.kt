package com.lightdialer.phone

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telephony.PhoneNumberUtils
import android.telecom.TelecomManager
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.util.Locale

/** Number formatting helpers. */
object PhoneFormat {
    fun format(raw: String): String {
        if (raw.isEmpty() || raw.any { it == '*' || it == '#' }) return raw
        val country = Locale.getDefault().country.ifEmpty { "US" }
        return try {
            PhoneNumberUtils.formatNumber(raw, country) ?: raw
        } catch (e: Exception) {
            raw
        }
    }
}

/** Default Phone app (ROLE_DIALER) helpers. */
object DialerRole {
    fun isHeld(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ctx.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_DIALER) == true
        } else {
            ctx.getSystemService(TelecomManager::class.java)?.defaultDialerPackage == ctx.packageName
        }

    /** Returns the intent that asks the user to make this app the default dialer, or null if not needed. */
    fun requestIntent(ctx: Context): Intent? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = ctx.getSystemService(RoleManager::class.java) ?: return null
            return if (rm.isRoleAvailable(RoleManager.ROLE_DIALER) && !rm.isRoleHeld(RoleManager.ROLE_DIALER)) {
                rm.createRequestRoleIntent(RoleManager.ROLE_DIALER)
            } else null
        }
        return if (!isHeld(ctx)) {
            Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
                .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, ctx.packageName)
        } else null
    }
}

/** Keeps content clear of system bars (targetSdk 35 enforces edge-to-edge on Android 15). */
fun View.applySystemBarsPadding() {
    val l = paddingLeft
    val t = paddingTop
    val r = paddingRight
    val b = paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val bars = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        )
        v.setPadding(l + bars.left, t + bars.top, r + bars.right, b + bars.bottom)
        insets
    }
    ViewCompat.requestApplyInsets(this)
}
