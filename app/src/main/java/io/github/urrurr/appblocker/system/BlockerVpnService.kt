package io.github.urrurr.appblocker.system

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import io.github.urrurr.appblocker.graph
import java.io.FileInputStream

/**
 * Local "black hole" VPN: traffic of the selected apps is routed into a tunnel that is never
 * forwarded anywhere. Other apps are not routed through the VPN at all. Nothing leaves the device.
 */
class BlockerVpnService : VpnService() {
    private var tunnel: ParcelFileDescriptor? = null
    private var drainThread: Thread? = null
    private var currentApps: Set<String> = emptySet()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            shutdown()
            stopSelf()
            return START_NOT_STICKY
        }
        val apps = graph.limits.appLimits.value.values.filter { it.blockInternet }.map { it.packageName }.toSet()
            .ifEmpty { blockedFromIntent(intent) }
        if (apps.isEmpty()) {
            shutdown()
            stopSelf()
            return START_NOT_STICKY
        }
        if (apps != currentApps || tunnel == null) establish(apps)
        return START_STICKY
    }

    private fun blockedFromIntent(intent: Intent?): Set<String> =
        intent?.getStringArrayExtra(EXTRA_APPS)?.toSet() ?: emptySet()

    private fun establish(apps: Set<String>) {
        shutdown()
        val builder = Builder()
            .setSession("AppBlocker Internet-Sperre")
            .addAddress("10.215.173.1", 32)
            .addAddress("fd00:ab:ab::1", 128)
            .addRoute("0.0.0.0", 0)
            .addRoute("::", 0)
            .setBlocking(true)
        var added = 0
        for (pkg in apps) {
            if (runCatching { builder.addAllowedApplication(pkg) }.isSuccess) added++
        }
        if (added == 0) return
        val fd = runCatching { builder.establish() }.getOrNull() ?: return
        tunnel = fd
        currentApps = apps
        drainThread = Thread({
            // Read and discard every packet so the tunnel never backs up.
            val buffer = ByteArray(32 * 1024)
            runCatching {
                FileInputStream(fd.fileDescriptor).use { input ->
                    while (!Thread.currentThread().isInterrupted) {
                        if (input.read(buffer) < 0) break
                    }
                }
            }
        }, "vpn-drain").apply { isDaemon = true; start() }
    }

    private fun shutdown() {
        drainThread?.interrupt()
        drainThread = null
        runCatching { tunnel?.close() }
        tunnel = null
        currentApps = emptySet()
    }

    override fun onRevoke() {
        shutdown()
        super.onRevoke()
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_STOP = "stop"
        private const val EXTRA_APPS = "apps"

        fun hasConsent(context: Context): Boolean = prepare(context) == null

        /** Starts, updates or stops the VPN to match the apps with internet blocking. */
        fun sync(context: Context, blockedApps: Set<String>) {
            val intent = Intent(context, BlockerVpnService::class.java)
            runCatching {
                if (blockedApps.isEmpty()) {
                    context.startService(intent.setAction(ACTION_STOP))
                } else if (hasConsent(context)) {
                    context.startService(intent.putExtra(EXTRA_APPS, blockedApps.toTypedArray()))
                }
            }
        }
    }
}
