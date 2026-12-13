package com.lightdialer.phone

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.telecom.Call
import androidx.core.app.NotificationCompat

/**
 * Posts the incoming-call full-screen notification (needed to launch the UI over the
 * lockscreen on modern Android) and the ongoing-call notification.
 */
object CallNotifier {
    private const val ID = 1001
    private const val CH_INCOMING = "incoming_calls"
    private const val CH_ONGOING = "ongoing_calls"

    @Suppress("DEPRECATION")
    fun update(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        createChannels(ctx, nm)

        val call = CallManager.primary
        if (call == null) {
            nm.cancel(ID)
            return
        }
        val state = call.state
        if (state == Call.STATE_DISCONNECTED || state == Call.STATE_DISCONNECTING) {
            nm.cancel(ID)
            return
        }

        val ringing = state == Call.STATE_RINGING
        val number = call.details?.handle?.schemeSpecificPart.orEmpty()
        val text = if (number.isEmpty()) ctx.getString(R.string.private_number)
        else PhoneFormat.format(number)

        val pi = PendingIntent.getActivity(
            ctx, 0, CallActivity.intent(ctx),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val b = NotificationCompat.Builder(ctx, if (ringing) CH_INCOMING else CH_ONGOING)
            .setSmallIcon(R.drawable.ic_call)
            .setContentTitle(ctx.getString(if (ringing) R.string.notif_incoming else R.string.notif_ongoing))
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)

        if (ringing) {
            b.setPriority(NotificationCompat.PRIORITY_HIGH)
            b.setFullScreenIntent(pi, true)
        } else {
            b.setPriority(NotificationCompat.PRIORITY_LOW)
            val connect = call.details?.connectTimeMillis ?: 0L
            if (state == Call.STATE_ACTIVE && connect > 0) {
                b.setUsesChronometer(true).setShowWhen(true).setWhen(connect)
            }
        }
        nm.notify(ID, b.build())
    }

    fun cancel(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java)?.cancel(ID)
    }

    private fun createChannels(ctx: Context, nm: NotificationManager) {
        // The system plays the ringtone (IN_CALL_SERVICE_RINGING=false), so channels are silent.
        val incoming = NotificationChannel(
            CH_INCOMING, ctx.getString(R.string.channel_incoming), NotificationManager.IMPORTANCE_HIGH
        ).apply {
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        val ongoing = NotificationChannel(
            CH_ONGOING, ctx.getString(R.string.channel_ongoing), NotificationManager.IMPORTANCE_LOW
        ).apply {
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(incoming)
        nm.createNotificationChannel(ongoing)
    }
}
