package com.lightdialer.phone

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

/** Resolves a phone number to a contact display name off the main thread. */
object ContactLookup {
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "contact-lookup").apply { isDaemon = true }
    }
    private val main = Handler(Looper.getMainLooper())

    fun lookup(context: Context, number: String, callback: (String?) -> Unit) {
        val app = context.applicationContext
        val granted = ContextCompat.checkSelfPermission(
            app, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (number.isBlank() || !granted) {
            callback(null)
            return
        }
        executor.execute {
            val name: String? = try {
                val uri = Uri.withAppendedPath(
                    ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                    Uri.encode(number)
                )
                app.contentResolver.query(
                    uri,
                    arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                    null, null, null
                )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            } catch (e: Exception) {
                null
            }
            main.post { callback(name) }
        }
    }
}
