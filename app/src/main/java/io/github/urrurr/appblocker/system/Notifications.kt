package io.github.urrurr.appblocker.system

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import io.github.urrurr.appblocker.R
import io.github.urrurr.appblocker.data.FocusSession
import io.github.urrurr.appblocker.data.FocusType
import io.github.urrurr.appblocker.ui.MainActivity

object Notifications {
    const val CHANNEL_FOCUS = "focus"
    const val CHANNEL_INFO = "info"
    private const val ID_FOCUS = 1
    private const val ID_FOCUS_DONE = 2

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_FOCUS, "Fokus-Sitzung", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Laufende Fokus-Sitzung mit Timer"
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_INFO, "Hinweise", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Ende einer Fokus-Sitzung und ähnliche Hinweise"
            }
        )
    }

    private fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun showFocus(context: Context, session: FocusSession) {
        if (!canPost(context)) return
        val type = FocusType.of(session.type)
        val builder = Notification.Builder(context, CHANNEL_FOCUS)
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setContentTitle("${type.emoji} Fokus: ${type.label}")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setContentIntent(openAppIntent(context))
            .setUsesChronometer(true)
        val end = session.plannedEnd
        if (end != null) {
            builder.setWhen(end).setChronometerCountDown(true).setContentText("Verbleibende Zeit")
        } else {
            builder.setWhen(session.startedAt).setContentText("Stoppuhr läuft")
        }
        if (!session.strict) {
            val stop = PendingIntent.getBroadcast(
                context, 1,
                Intent(context, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_FOCUS_STOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.addAction(Notification.Action.Builder(null, "Beenden", stop).build())
        }
        context.getSystemService(NotificationManager::class.java).notify(ID_FOCUS, builder.build())
    }

    fun cancelFocus(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(ID_FOCUS)
    }

    fun showFocusCompleted(context: Context, session: FocusSession) {
        if (!canPost(context)) return
        val type = FocusType.of(session.type)
        val n = Notification.Builder(context, CHANNEL_INFO)
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setContentTitle("Fokus-Sitzung geschafft ${type.emoji}")
            .setContentText("${type.label}: ${io.github.urrurr.appblocker.core.Format.duration(session.plannedMs)} konzentriert.")
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()
        context.getSystemService(NotificationManager::class.java).notify(ID_FOCUS_DONE, n)
    }
}
