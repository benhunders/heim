package com.navadeep.kanso.tv.remote

import android.content.Context
import android.util.Log

/**
 * Placeholder for later remote support (HTTPS heartbeat, MQTT, or Tailscale status).
 * Currently just logs. Safe to call from MainActivity onCreate / onResume.
 */
object RemoteAgentStub {
    private const val TAG = "RemoteAgent"

    fun heartbeat(context: Context) {
        // Future: POST device id + version + home-status to caregiver endpoint.
        Log.i(TAG, "heartbeat (stub) package=${context.packageName}")
    }
}
