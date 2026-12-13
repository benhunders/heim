package com.navadeep.kanso.tv.launcher.remote

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Remote support over Tailscale: keeps wireless debugging on and serves a read-only status page on
 * the tailnet address, so an admin can find the current adb TLS port without anyone on site.
 *
 * Settings, all readable by Heim and writable from adb shell:
 * - Settings.Secure `heim_support_token`: bearer token. Missing or shorter than 16 chars = server off.
 * - Settings.Secure `heim_support_port`: status port, default 8765.
 */
object RemoteSupport {
    const val TAG = "HeimSupport"
    const val KEY_TOKEN = "heim_support_token"
    const val KEY_PORT = "heim_support_port"
    const val DEFAULT_PORT = 8765

    fun token(context: Context): String? =
        Settings.Secure.getString(context.contentResolver, KEY_TOKEN)?.trim()?.takeIf(TokenCheck::isConfigured)

    fun port(context: Context): Int {
        val configured = Settings.Secure.getString(context.contentResolver, KEY_PORT)?.trim()?.toIntOrNull()
        return configured?.takeIf { it in 1024..65535 } ?: DEFAULT_PORT
    }

    /** The device's Tailscale IPv4 address and interface name, or null when Tailscale is down. */
    fun tailnetAddress(): Pair<InetAddress, String>? {
        val interfaces = runCatching { NetworkInterface.getNetworkInterfaces()?.toList() }.getOrNull().orEmpty()
        for (nif in interfaces) {
            if (!runCatching { nif.isUp }.getOrDefault(false)) continue
            for (addr in nif.inetAddresses) {
                if (TailnetAddress.isTailnet(addr)) return addr to nif.name
            }
        }
        return null
    }

    fun wirelessDebuggingOn(context: Context): Boolean =
        Settings.Global.getInt(context.contentResolver, ADB_WIFI_ENABLED, 0) == 1

    /**
     * Turns wireless debugging on if it is off. Needs WRITE_SECURE_SETTINGS (granted over adb).
     * Returns whether it is on afterwards, as far as the setting says.
     */
    fun ensureWirelessDebugging(context: Context): Boolean {
        val cr = context.contentResolver
        try {
            if (Settings.Global.getInt(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) != 1) {
                Settings.Global.putInt(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 1)
            }
            if (!wirelessDebuggingOn(context)) {
                Settings.Global.putInt(cr, ADB_WIFI_ENABLED, 1)
                Log.i(TAG, "Requested wireless debugging on")
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Can't change wireless debugging: WRITE_SECURE_SETTINGS not granted")
        }
        return wirelessDebuggingOn(context)
    }

    /**
     * The current adb TLS connect port, or null.
     * Tries the system property first (usually blocked for apps by SELinux), then looks for adbd's
     * `_adb-tls-connect._tcp` advertisement on this device through NSD.
     */
    fun adbTlsPort(context: Context): Int? = propertyPort() ?: nsdPort(context)

    private fun propertyPort(): Int? = systemProperty("service.adb.tls.port")?.toIntOrNull()?.takeIf { it in 1..65535 }

    @Suppress("DEPRECATION")
    private fun nsdPort(context: Context): Int? {
        val nsd = context.getSystemService(NsdManager::class.java) ?: return null
        val local = localAddresses()
        val found = IntArray(1) { -1 }
        val done = CountDownLatch(1)
        val resolving = java.util.concurrent.atomic.AtomicBoolean(false)

        lateinit var discovery: NsdManager.DiscoveryListener
        val resolveListener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                resolving.set(false)
            }

            override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                val host = serviceInfo.host
                if (host != null && (host.isAnyLocalAddress || host.isLoopbackAddress || host in local)) {
                    found[0] = serviceInfo.port
                    done.countDown()
                }
                resolving.set(false)
            }
        }
        discovery = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = done.countDown()
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (resolving.compareAndSet(false, true)) {
                    runCatching { nsd.resolveService(serviceInfo, resolveListener) }.onFailure { resolving.set(false) }
                }
            }
        }
        try {
            nsd.discoverServices(ADB_TLS_CONNECT, NsdManager.PROTOCOL_DNS_SD, discovery)
            done.await(DISCOVERY_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        } catch (e: Exception) {
            Log.w(TAG, "adb port discovery failed: ${e.javaClass.simpleName}")
        } finally {
            runCatching { nsd.stopServiceDiscovery(discovery) }
        }
        return found[0].takeIf { it > 0 }
    }

    private fun localAddresses(): Set<InetAddress> =
        runCatching {
            NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }.toSet()
        }.getOrDefault(emptySet())

    /**
     * Whether adbd listens on the legacy TCP port 5555. Checks service.adb.tcp.port (readable by
     * apps) and tries a local TCP connect to 127.0.0.1:5555.
     */
    fun legacyAdbListening(): Boolean {
        if (systemProperty("service.adb.tcp.port")?.toIntOrNull() == LEGACY_ADB_PORT) return true
        return runCatching {
            java.net.Socket().use { s ->
                s.connect(java.net.InetSocketAddress(java.net.InetAddress.getLoopbackAddress(), LEGACY_ADB_PORT), 500)
                true
            }
        }.getOrDefault(false)
    }

    private fun systemProperty(name: String): String? = runCatching {
        val clazz = Class.forName("android.os.SystemProperties")
        val get = clazz.getMethod("get", String::class.java, String::class.java)
        (get.invoke(null, name, "") as? String)?.takeIf { it.isNotEmpty() }
    }.getOrNull()

    fun status(context: Context, adbPort: Int?): SupportStatus {
        val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
        val name = Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
            ?.takeIf { it.isNotBlank() } ?: Build.MODEL
        return SupportStatus(
            deviceName = name,
            adbTlsPort = adbPort,
            legacyAdb5555 = legacyAdbListening(),
            versionName = info?.versionName ?: "?",
            versionCode = info?.longVersionCode ?: 0L,
            uptimeSeconds = SystemClock.elapsedRealtime() / 1000,
            tailscaleIp = tailnetAddress()?.first?.hostAddress,
            wirelessDebugging = wirelessDebuggingOn(context),
        )
    }

    private const val ADB_WIFI_ENABLED = "adb_wifi_enabled"
    private const val LEGACY_ADB_PORT = 5555
    private const val ADB_TLS_CONNECT = "_adb-tls-connect._tcp."
    private const val DISCOVERY_TIMEOUT_MS = 4_000L
}
