package io.github.urrurr.appblocker.enforce

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.content.res.Resources
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import io.github.urrurr.appblocker.graph
import io.github.urrurr.appblocker.system.Permissions
import java.util.Locale

/**
 * Tamper protection for the system settings.
 *
 * "Force stop" is the most effective way around AppBlocker: Android removes a force-stopped app
 * from the enabled accessibility services, and a stopped app does not run again (no alarms, no
 * boot broadcast) until it is opened by hand. Turning the accessibility service off directly,
 * revoking usage access (no more time limits) or clearing its storage (all settings gone) have
 * the same effect. While loosening is locked (invincible mode outside the unlock window, or a
 * strict focus session) the pages of AppBlocker that offer this are closed as soon as they show
 * up. The same applies to the page that deactivates the device admin (uninstall protection).
 */
class TamperGuard(private val service: AccessibilityService) {
    private val graph = service.graph
    private val main = Handler(Looper.getMainLooper())
    private val label = service.applicationInfo.loadLabel(service.packageManager).toString()
    private var markers: TamperPages.Markers? = null
    private var markersLocale: Locale? = null
    private var lastCheckAt = 0L
    private var lastToastAt = 0L
    private var checkPending = false
    private val delayedCheck = Runnable {
        checkPending = false
        check()
    }

    /** A window of [pkg] appeared. Returns true if it was closed. */
    fun onWindowStateChanged(pkg: String, cls: String?): Boolean {
        if (pkg !in SETTINGS_PACKAGES) return false
        if (cls != null && cls.endsWith("DeviceAdminAdd")) return guardAdminPage()
        if (activeMessage() == null) return false
        if (check()) return true
        // Compose pages (app info since Android 14) fill in their content a moment later.
        schedule(RECHECK_MS)
        return false
    }

    /** Content of [pkg] changed; checked at most every [THROTTLE_MS]. */
    fun onContentChanged(pkg: String) {
        if (pkg !in SETTINGS_PACKAGES || activeMessage() == null) return
        val wait = THROTTLE_MS - (SystemClock.uptimeMillis() - lastCheckAt)
        if (wait > 0) schedule(wait) else check()
    }

    fun stop() {
        main.removeCallbacks(delayedCheck)
        checkPending = false
    }

    private fun schedule(delayMs: Long) {
        if (checkPending) return
        checkPending = true
        main.postDelayed(delayedCheck, delayMs)
    }

    /** Message for the toast if settings are locked right now, null if they may be used freely. */
    private fun lockMessage(now: Long = System.currentTimeMillis()): String? {
        val s = graph.settings.value
        val strictFocus = graph.focus.openSession.value?.let { it.strict && it.isRunning(now) } == true
        if (!Guard.systemSettingsLocked(s, strictFocus, now)) return null
        return if (!Guard.canLoosen(s, now)) Guard.lockedMessage(s)
        else "Strikte Fokus-Sitzung: Diese Einstellung ist bis zum Ende der Sitzung gesperrt."
    }

    private fun activeMessage(): String? = if (graph.settings.value.tamperProtection) lockMessage() else null

    /** Inspects the active window and closes it if it is one of AppBlocker's sensitive pages. */
    private fun check(): Boolean {
        lastCheckAt = SystemClock.uptimeMillis()
        val message = activeMessage() ?: return false
        val root = runCatching { service.rootInActiveWindow }.getOrNull() ?: return false
        if (root.packageName?.toString() !in SETTINGS_PACKAGES) return false
        val page = TamperPages.classify(collectTexts(root), markers()) ?: return false
        // Without usage access the page is needed to grant it (tightening), so it stays usable.
        if (page == TamperPages.Page.USAGE_ACCESS && !Permissions.usageAccess(service)) return false
        close(message)
        return true
    }

    /**
     * With uninstall protection the "deactivate device admin" page for this app is closed
     * immediately (outside the unlock window).
     */
    private fun guardAdminPage(): Boolean {
        if (!graph.settings.value.uninstallProtection) return false
        val message = lockMessage() ?: return false
        val dpm = service.getSystemService(DevicePolicyManager::class.java)
        if (!dpm.isAdminActive(Permissions.adminComponent(service))) return false
        val root = runCatching { service.rootInActiveWindow }.getOrNull()
        val mentionsUs = root?.let { r -> collectTexts(r).any { it.contains(label, ignoreCase = true) } } ?: true
        if (!mentionsUs) return false
        close(message)
        return true
    }

    private fun close(message: String) {
        // Back leaves the page (it stays out of the recents), home closes the settings app.
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        val now = SystemClock.uptimeMillis()
        if (now - lastToastAt > TOAST_GAP_MS) {
            lastToastAt = now
            Toast.makeText(service, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun collectTexts(root: AccessibilityNodeInfo): List<String> {
        val texts = ArrayList<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val node = queue.removeFirst()
            visited++
            node.text?.takeIf { it.isNotBlank() }?.let { texts += it.toString() }
            node.contentDescription?.takeIf { it.isNotBlank() }?.let { texts += it.toString() }
            for (i in 0 until node.childCount) {
                runCatching { node.getChild(i) }.getOrNull()?.let(queue::addLast)
            }
        }
        return texts
    }

    /** Button texts in the language of the system, read from the settings app itself. */
    private fun markers(): TamperPages.Markers {
        val locale = Locale.getDefault()
        markers?.let { if (markersLocale == locale) return it }
        val res = runCatching { service.packageManager.getResourcesForApplication(SETTINGS_PACKAGE) }.getOrNull()
        val m = TamperPages.Markers(
            label = label,
            appInfo = listOfNotNull(res?.text("force_stop"), res?.text("clear_user_data_text")) + FALLBACK_APP_INFO,
            accessibility = listOfNotNull(
                res?.text("accessibility_service_primary_switch_title", label),
                res?.text("accessibility_service_master_switch_title", label),
            ) + FALLBACK_ACCESSIBILITY.map { it.format(label) },
            usageAccess = listOfNotNull(res?.text("permit_usage_access")) + FALLBACK_USAGE_ACCESS,
        )
        markers = m
        markersLocale = locale
        return m
    }

    @SuppressLint("DiscouragedApi")
    private fun Resources.text(name: String, vararg args: Any): String? {
        val id = getIdentifier(name, "string", SETTINGS_PACKAGE)
        if (id == 0) return null
        return runCatching { if (args.isEmpty()) getString(id) else getString(id, *args) }.getOrNull()
    }

    private companion object {
        const val SETTINGS_PACKAGE = "com.android.settings"
        val SETTINGS_PACKAGES = setOf(SETTINGS_PACKAGE)
        const val THROTTLE_MS = 400L
        const val RECHECK_MS = 350L
        const val TOAST_GAP_MS = 3_000L
        const val MAX_NODES = 600

        // Used in addition to the strings of the settings app, in case it renamed them.
        val FALLBACK_APP_INFO = listOf(
            "Force stop", "Clear storage", "Clear data",
            "Beenden erzwingen", "Stoppen erzwingen", "Speicherinhalt löschen", "Speicher löschen", "Daten löschen",
        )
        val FALLBACK_ACCESSIBILITY = listOf("Use %s", "%s verwenden", "%s nutzen")
        val FALLBACK_USAGE_ACCESS = listOf(
            "Permit usage access", "Allow usage access",
            "Zugriff auf Nutzungsdaten gewähren", "Zugriff auf Nutzungsdaten erlauben", "Nutzungsdatenzugriff erlauben",
        )
    }
}
