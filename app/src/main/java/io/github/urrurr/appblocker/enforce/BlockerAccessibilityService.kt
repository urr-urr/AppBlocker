package io.github.urrurr.appblocker.enforce

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import io.github.urrurr.appblocker.graph
import java.util.concurrent.ConcurrentHashMap

/**
 * Detects which app is in the foreground and hands it to the [Enforcer]. Also forwards content
 * changes to the [ContentGuard] (websites, short videos) and lets the [TamperGuard] close the
 * system pages that could switch AppBlocker off (force stop, device admin, ...) while locked.
 */
class BlockerAccessibilityService : AccessibilityService() {
    private val activityCache = ConcurrentHashMap<String, Boolean>()
    private var imePackages: Set<String> = emptySet()
    private val tamperGuard by lazy { TamperGuard(this) }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> graph.enforcer.onScreenOff()
                Intent.ACTION_USER_PRESENT, Intent.ACTION_SCREEN_ON -> {
                    val pkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
                    if (pkg != null && pkg !in imePackages && pkg !in IGNORED_PACKAGES) graph.enforcer.onForegroundChanged(pkg, force = true)
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        graph.enforcer.attach(this)
        refreshImePackages()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screenReceiver, filter)
        rootInActiveWindow?.packageName?.toString()?.let { graph.enforcer.onForegroundChanged(it, force = true) }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenReceiver) }
        tamperGuard.stop()
        graph.enforcer.detach(this)
        super.onDestroy()
    }

    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString() ?: return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val cls = event.className?.toString()
                if (tamperGuard.onWindowStateChanged(pkg, cls)) return
                if (cls != null && isForegroundWindow(pkg, cls)) graph.enforcer.onForegroundChanged(pkg)
                graph.contentGuard.onContentChanged(this, pkg)
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                tamperGuard.onContentChanged(pkg)
                graph.contentGuard.onContentChanged(this, pkg)
            }
        }
    }

    /**
     * Dialogs, popups, toasts, the notification shade and the keyboard also fire window events.
     * A window counts as a foreground change if it is an activity, or (for activities the
     * package manager cannot resolve, e.g. from split APKs) if the focused window belongs to it.
     */
    private fun isForegroundWindow(pkg: String, cls: String): Boolean {
        if (pkg in imePackages || pkg in IGNORED_PACKAGES) return false
        if (isActivity(pkg, cls)) return true
        if (cls.startsWith("android.widget.") || cls.startsWith("android.app.")) return false
        return runCatching { rootInActiveWindow?.packageName?.toString() == pkg }.getOrDefault(false)
    }

    private fun isActivity(pkg: String, cls: String): Boolean {
        val key = "$pkg/$cls"
        return activityCache.getOrPut(key) {
            runCatching { packageManager.getActivityInfo(ComponentName(pkg, cls), PackageManager.MATCH_ALL); true }
                .getOrDefault(false)
        }
    }

    private fun refreshImePackages() {
        imePackages = runCatching {
            getSystemService(InputMethodManager::class.java).enabledInputMethodList.map { it.packageName }.toSet()
        }.getOrDefault(emptySet())
    }

    private companion object {
        /** Overlays that never replace the app underneath (notification shade, volume dialog …). */
        val IGNORED_PACKAGES = setOf("com.android.systemui")
    }
}
