package com.navadeep.kanso.tv.remote

import android.content.Context
import android.util.Log
import com.navadeep.kanso.tv.core.HomeSwitcher

/**
 * Minimal status reporter for later remote support.
 * Logs home-takeover state and app version. Safe to call often.
 */
object RemoteAgentStub {
    private const val TAG = "RemoteAgent"

    fun heartbeat(context: Context) {
        val home = HomeSwitcher.isKansoHome(context)
        val version = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "?"
        Log.i(TAG, "status home=$home version=$version package=${context.packageName}")
        context.getSharedPreferences("launcher", Context.MODE_PRIVATE)
            .edit()
            .putString("last_status", "home=$home v=$version")
            .apply()
    }
}
