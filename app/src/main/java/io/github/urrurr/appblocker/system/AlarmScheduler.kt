package io.github.urrurr.appblocker.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.urrurr.appblocker.data.BedtimeConfig

/** Exact alarms for bedtime start/end (DND) and the end of a focus session. */
class AlarmScheduler(private val context: Context) {
    private val am = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()

    private fun pending(action: String, requestCode: Int): PendingIntent = PendingIntent.getBroadcast(
        context, requestCode,
        Intent(context, AlarmReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun set(at: Long, pi: PendingIntent) {
        runCatching {
            if (canScheduleExact()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun scheduleBedtime(config: BedtimeConfig, now: Long = System.currentTimeMillis()) {
        val start = pending(AlarmReceiver.ACTION_BEDTIME_START, 10)
        val end = pending(AlarmReceiver.ACTION_BEDTIME_END, 11)
        am.cancel(start)
        am.cancel(end)
        if (!config.enabled) return
        config.nextStart(now)?.let { set(it, start) }
        config.nextEnd(now)?.let { set(it, end) }
    }

    fun scheduleFocusEnd(at: Long?) {
        val pi = pending(AlarmReceiver.ACTION_FOCUS_END, 20)
        am.cancel(pi)
        if (at != null) set(at, pi)
    }
}
