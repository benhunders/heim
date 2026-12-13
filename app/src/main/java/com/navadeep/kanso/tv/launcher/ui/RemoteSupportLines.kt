package com.navadeep.kanso.tv.launcher.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.tv.material3.Text
import com.navadeep.kanso.tv.launcher.remote.RemoteSupport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** About page lines: whether remote support is on, and the Tailscale IP and adb port when known. */
@Composable
fun RemoteSupportLines() {
    val context = LocalContext.current.applicationContext
    var lines by remember { mutableStateOf(listOf("Remote support: …")) }
    LaunchedEffect(Unit) {
        lines = withContext(Dispatchers.IO) {
            val on = RemoteSupport.token(context) != null && RemoteSupport.tailnetAddress() != null
            val ip = RemoteSupport.tailnetAddress()?.first?.hostAddress
            val port = if (RemoteSupport.wirelessDebuggingOn(context)) RemoteSupport.adbTlsPort(context) else null
            buildList {
                add(if (on) "Remote support: on (port ${RemoteSupport.port(context)})" else "Remote support: off")
                add("Tailscale IP: ${ip ?: "none"}")
                add("ADB port: ${port ?: "unknown"}")
                add("ADB 5555: ${if (RemoteSupport.legacyAdbListening()) "listening" else "not listening"}")
                if (!RemoteSupport.wirelessDebuggingOn(context)) add("Wireless debugging: off")
            }
        }
    }
    lines.forEach { Text(it) }
}
