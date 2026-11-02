package io.github.urrurr.appblocker.system

import android.app.admin.DeviceAdminReceiver
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.urrurr.appblocker.graph
import io.github.urrurr.appblocker.usage.UsageSyncWorker
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Bedtime start/end, focus session end and the "stop focus" notification action. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val g = context.graph
        val pending = goAsync()
        g.scope.launch {
            try {
                when (intent.action) {
                    ACTION_BEDTIME_START -> {
                        val cfg = g.settings.value.bedtime
                        if (cfg.isActive(System.currentTimeMillis() + 1000) && cfg.dnd) {
                            g.dnd.request(DndController.Reason.BEDTIME)
                        }
                        g.alarms.scheduleBedtime(cfg)
                        g.enforcer.reevaluate()
                    }
                    ACTION_BEDTIME_END -> {
                        g.dnd.release(DndController.Reason.BEDTIME)
                        g.alarms.scheduleBedtime(g.settings.value.bedtime)
                        g.enforcer.reevaluate()
                    }
                    ACTION_FOCUS_END -> {
                        g.focus.finalizeIfExpired()
                        g.enforcer.reevaluate()
                    }
                    ACTION_FOCUS_STOP -> {
                        if (!g.focus.stop()) {
                            launch(Dispatchers.Main) {
                                Toast.makeText(context, "Die Fokus-Sitzung kann gerade nicht beendet werden.", Toast.LENGTH_LONG).show()
                            }
                        }
                        g.enforcer.reevaluate()
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_BEDTIME_START = "io.github.urrurr.appblocker.BEDTIME_START"
        const val ACTION_BEDTIME_END = "io.github.urrurr.appblocker.BEDTIME_END"
        const val ACTION_FOCUS_END = "io.github.urrurr.appblocker.FOCUS_END"
        const val ACTION_FOCUS_STOP = "io.github.urrurr.appblocker.FOCUS_STOP"
    }
}

/** Re-arms alarms, the VPN and the history sync after a reboot or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val g = context.graph
        val pending = goAsync()
        g.scope.launch {
            try {
                g.restoreScheduledState()
                UsageSyncWorker.schedule(context)
            } finally {
                pending.finish()
            }
        }
    }
}

/** Device admin, only used to make uninstalling harder (uninstall protection). */
class AdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "Der Deinstallationsschutz von AppBlocker wird deaktiviert."
}
