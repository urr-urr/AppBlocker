package io.github.urrurr.appblocker.system

import android.app.NotificationManager
import android.content.Context
import io.github.urrurr.appblocker.data.RuntimeStore

/**
 * Turns "Do not disturb" on/off on behalf of focus sessions and bedtime. DND is only switched
 * back off if this app switched it on, and only when no feature needs it anymore.
 */
class DndController(private val context: Context, private val runtime: RuntimeStore) {
    private val nm = context.getSystemService(NotificationManager::class.java)

    enum class Reason { FOCUS, BEDTIME }

    fun hasAccess(): Boolean = nm.isNotificationPolicyAccessGranted

    @Synchronized
    fun request(reason: Reason) {
        if (!hasAccess()) return
        val reasons = runtime.dndReasons
        if (reasons.isEmpty()) {
            val current = nm.currentInterruptionFilter
            if (current == NotificationManager.INTERRUPTION_FILTER_ALL) {
                runtime.dndPreviousFilter = current
                runCatching { nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY) }
            } else {
                // DND was already on, leave it alone when we are done.
                runtime.dndPreviousFilter = -1
            }
        }
        runtime.dndReasons = reasons + reason.name
    }

    @Synchronized
    fun release(reason: Reason) {
        val reasons = runtime.dndReasons
        if (reason.name !in reasons) return
        val remaining = reasons - reason.name
        runtime.dndReasons = remaining
        if (remaining.isEmpty() && runtime.dndPreviousFilter == NotificationManager.INTERRUPTION_FILTER_ALL && hasAccess()) {
            runCatching { nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL) }
            runtime.dndPreviousFilter = -1
        }
    }
}
