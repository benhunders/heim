package com.navadeep.kanso.tv.launcher.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/** Optional caregiver phone number stored in prefs. Empty = not set. */
class CaregiverContact(context: Context) {
    private val prefs = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    fun phone(): String = prefs.getString(KEY, "") ?: ""
    fun setPhone(number: String) {
        prefs.edit().putString(KEY, number.filter { it.isDigit() || it == '+' }).apply()
    }

    fun dial(context: Context) {
        val number = phone()
        if (number.isBlank()) {
            Toast.makeText(context, "No caregiver number set", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
            .onFailure { Toast.makeText(context, "Cannot open dialer", Toast.LENGTH_SHORT).show() }
    }

    companion object {
        private const val KEY = "caregiver_phone"
    }
}
