package com.navadeep.kanso.tv.launcher.remote

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.navadeep.kanso.tv.R
import java.net.InetAddress
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Foreground service that keeps the status endpoint up while the box is on. Heim is the HOME app
 * and usually alive, but it can be killed under memory pressure or while another app is in front,
 * and a remote helper needs the endpoint exactly when nobody is at the TV. A foreground service
 * is far less likely to be killed, and is restarted by the periodic check if it is.
 */
class RemoteSupportService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val background = Executors.newSingleThreadExecutor { r -> Thread(r, "heim-support").apply { isDaemon = true } }
    private var server: StatusServer? = null
    @Volatile private var adbPort: Int? = null
    @Volatile private var adbPortCheckedAt = 0L

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = scheduleReconcile()
        override fun onLost(network: Network) = scheduleReconcile()
        override fun onLinkPropertiesChanged(network: Network, linkProperties: android.net.LinkProperties) = scheduleReconcile()
    }

    private val settingsObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) = scheduleReconcile()
    }

    override fun onCreate() {
        super.onCreate()
        startInForeground()
        val cm = getSystemService(ConnectivityManager::class.java)
        runCatching {
            cm.registerNetworkCallback(
                NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_VPN).build(),
                networkCallback,
            )
        }
        runCatching {
            cm.registerNetworkCallback(NetworkRequest.Builder().build(), networkCallback)
        }
        val cr = contentResolver
        cr.registerContentObserver(Settings.Secure.getUriFor(RemoteSupport.KEY_TOKEN), false, settingsObserver)
        cr.registerContentObserver(Settings.Secure.getUriFor(RemoteSupport.KEY_PORT), false, settingsObserver)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        background.execute {
            RemoteSupport.ensureWirelessDebugging(this)
            refreshAdbPort(force = true)
        }
        scheduleReconcile()
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(networkCallback) }
        runCatching { contentResolver.unregisterContentObserver(settingsObserver) }
        server?.stop()
        server = null
        background.shutdownNow()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun scheduleReconcile() {
        handler.removeCallbacks(reconcile)
        handler.postDelayed(reconcile, 1_000)
    }

    private val reconcile = Runnable {
        if (!background.isShutdown) background.execute { reconcileServer() }
    }

    /** Starts, moves or stops the server so it listens on the current tailnet address, if allowed. */
    @Synchronized
    private fun reconcileServer() {
        val token = RemoteSupport.token(this)
        val tailnet: InetAddress? = RemoteSupport.tailnetAddress()?.first
        val port = RemoteSupport.port(this)
        val current = server
        if (token == null || tailnet == null) {
            if (current != null) {
                current.stop()
                server = null
                Log.i(RemoteSupport.TAG, "Status endpoint stopped (" + (if (token == null) "no token" else "no tailnet address") + ")")
            }
            return
        }
        if (current != null && current.boundAddress == tailnet && current.boundPort == port) return
        current?.stop()
        server = null
        val next = StatusServer(
            address = tailnet,
            port = port,
            token = { RemoteSupport.token(this) },
            status = {
                refreshAdbPort(force = false)
                RemoteSupport.status(this, adbPort)
            },
        )
        try {
            next.start()
            server = next
        } catch (e: Exception) {
            Log.w(RemoteSupport.TAG, "Status endpoint couldn't bind: ${e.javaClass.simpleName}")
        }
    }

    private fun refreshAdbPort(force: Boolean) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (!force && now - adbPortCheckedAt < PORT_CACHE_MS) return
        adbPortCheckedAt = now
        adbPort = if (RemoteSupport.wirelessDebuggingOn(this)) RemoteSupport.adbTlsPort(this) else null
    }

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Remote support", NotificationManager.IMPORTANCE_MIN),
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Heim remote support")
            .setOngoing(true)
            .build()
        startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    }

    companion object {
        private const val CHANNEL = "remote_support"
        private const val NOTIFICATION_ID = 42
        private const val PORT_CACHE_MS = 10_000L

        /** Starts the service if a token is configured; otherwise does nothing. */
        fun startIfConfigured(context: Context) {
            if (RemoteSupport.token(context) == null) return
            runCatching { context.startForegroundService(Intent(context, RemoteSupportService::class.java)) }
                .onFailure { Log.w(RemoteSupport.TAG, "Couldn't start remote support: ${it.javaClass.simpleName}") }
        }

        fun schedulePeriodicCheck(context: Context) {
            val request = PeriodicWorkRequestBuilder<SupportCheckWorker>(15, TimeUnit.MINUTES).build()
            runCatching {
                WorkManager.getInstance(context)
                    .enqueueUniquePeriodicWork("heim-remote-support", ExistingPeriodicWorkPolicy.KEEP, request)
            }
        }
    }
}

/** Every ~15 min: make sure wireless debugging is on and the support service is running. */
class SupportCheckWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        if (RemoteSupport.token(applicationContext) == null) return Result.success()
        RemoteSupport.ensureWirelessDebugging(applicationContext)
        RemoteSupportService.startIfConfigured(applicationContext)
        return Result.success()
    }
}
