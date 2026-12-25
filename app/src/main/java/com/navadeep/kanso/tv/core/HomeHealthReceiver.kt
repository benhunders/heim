package com.navadeep.kanso.tv.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Re-asserts Kanso as home after boot / package changes if we already have
 * WRITE_SECURE_SETTINGS. Helps survive reboots and the occasional stock-launcher reset.
 */
class HomeHealthReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        com.navadeep.kanso.tv.launcher.remote.RemoteSupportService.startIfConfigured(context)
        com.navadeep.kanso.tv.launcher.remote.RemoteSupportService.schedulePeriodicCheck(context)
        if (HomeSwitcher.isKansoHome(context)) {
            Log.i(TAG, "Already home; nothing to do")
            return
        }
        val ok = HomeSwitcher.useKanso(context)
        Log.i(TAG, "Home health re-assert after $action: $ok")
    }

    companion object {
        private const val TAG = "HomeHealth"
    }
}
