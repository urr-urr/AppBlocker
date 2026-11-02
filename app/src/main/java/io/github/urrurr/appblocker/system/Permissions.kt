package io.github.urrurr.appblocker.system

import android.Manifest
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import io.github.urrurr.appblocker.enforce.BlockerAccessibilityService
import io.github.urrurr.appblocker.graph

object Permissions {

    fun usageAccess(context: Context) = context.graph.usage.hasPermission()

    fun accessibility(context: Context): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(context, BlockerAccessibilityService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    fun notifications(context: Context) = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun dnd(context: Context) = context.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted

    fun exactAlarms(context: Context) = context.graph.alarms.canScheduleExact()

    fun batteryUnrestricted(context: Context) =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    fun adminComponent(context: Context) = ComponentName(context, AdminReceiver::class.java)

    fun deviceAdmin(context: Context) =
        context.getSystemService(DevicePolicyManager::class.java).isAdminActive(adminComponent(context))

    fun vpn(context: Context) = BlockerVpnService.hasConsent(context)

    // ------------------------------------------------------------- intents

    fun usageAccessIntent(context: Context) = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        .setData(Uri.parse("package:${context.packageName}"))

    fun accessibilityIntent() = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)

    fun appInfoIntent(context: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        .setData(Uri.parse("package:${context.packageName}"))

    fun dndIntent() = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)

    fun exactAlarmIntent(context: Context) = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
        .setData(Uri.parse("package:${context.packageName}"))

    @Suppress("BatteryLife")
    fun batteryIntent(context: Context) = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
        .setData(Uri.parse("package:${context.packageName}"))

    fun deviceAdminIntent(context: Context) = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent(context))
        .putExtra(
            DevicePolicyManager.EXTRA_ADD_EXPLANATION,
            "Schützt AppBlocker vor einer spontanen Deinstallation. Vor dem Deinstallieren muss der Schutz deaktiviert werden.",
        )

    fun removeDeviceAdmin(context: Context) {
        runCatching { context.getSystemService(DevicePolicyManager::class.java).removeActiveAdmin(adminComponent(context)) }
    }

    /** Opens [intent] and falls back to the app info page if the system has no such screen. */
    fun open(context: Context, intent: Intent) {
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure {
                runCatching {
                    context.startActivity(
                        Intent(intent.action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }.onFailure { context.startActivity(appInfoIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
    }
}
