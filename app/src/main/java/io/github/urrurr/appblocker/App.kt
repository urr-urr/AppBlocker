package io.github.urrurr.appblocker

import android.app.Application
import android.content.Context
import io.github.urrurr.appblocker.apps.AppCatalog
import io.github.urrurr.appblocker.data.AppDatabase
import io.github.urrurr.appblocker.data.FocusRepository
import io.github.urrurr.appblocker.data.LimitsRepository
import io.github.urrurr.appblocker.data.RuntimeStore
import io.github.urrurr.appblocker.data.SettingsStore
import io.github.urrurr.appblocker.enforce.ContentGuard
import io.github.urrurr.appblocker.enforce.EmergencyPause
import io.github.urrurr.appblocker.enforce.Enforcer
import io.github.urrurr.appblocker.system.AlarmScheduler
import io.github.urrurr.appblocker.system.BlockerVpnService
import io.github.urrurr.appblocker.system.DndController
import io.github.urrurr.appblocker.system.Notifications
import io.github.urrurr.appblocker.usage.UsageReader
import io.github.urrurr.appblocker.usage.UsageRepository
import io.github.urrurr.appblocker.usage.UsageSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class App : Application() {
    lateinit var graph: Graph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = Graph(this)
        Notifications.createChannels(this)
        UsageSyncWorker.schedule(this)
        graph.start()
    }
}

val Context.graph: Graph get() = (applicationContext as App).graph

/** Manual dependency container. */
class Graph(val context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db = AppDatabase.create(context)
    val settings = SettingsStore(context)
    val runtime = RuntimeStore(context)
    val apps = AppCatalog(context)
    val usage = UsageRepository(db, UsageReader(context), settings, runtime)
    val limits = LimitsRepository(db, scope)
    val dnd = DndController(context, runtime)
    val alarms = AlarmScheduler(context)
    val focus = FocusRepository(context, db, settings, dnd, alarms, scope)
    val emergency = EmergencyPause(runtime, settings)
    val enforcer = Enforcer(context, this)
    val contentGuard = ContentGuard(this)

    fun start() {
        scope.launch {
            apps.refresh()
            applyDefaultExclusions()
            restoreScheduledState()
            runCatching { usage.syncHistory() }
        }
        // Keep the internet-blocking VPN in sync with the configured apps.
        scope.launch {
            limits.appLimits
                .map { m -> m.values.filter { it.blockInternet }.map { it.packageName }.toSet() }
                .distinctUntilChanged()
                .drop(1) // initial empty value before the database emitted
                .collect { BlockerVpnService.sync(context, it) }
        }
        // Bedtime alarms and DND follow the configuration (e.g. disabling it while it is active).
        scope.launch {
            settings.state.map { it.bedtime }.distinctUntilChanged().collect { applyBedtime(it) }
        }
    }

    private fun applyBedtime(bedtime: io.github.urrurr.appblocker.data.BedtimeConfig) {
        alarms.scheduleBedtime(bedtime)
        if (bedtime.dnd && bedtime.isActive(System.currentTimeMillis())) dnd.request(DndController.Reason.BEDTIME)
        else dnd.release(DndController.Reason.BEDTIME)
    }

    /** Launchers are not "screen time": exclude them once by default (can be undone). */
    private fun applyDefaultExclusions() {
        if (settings.value.defaultExclusionsApplied) return
        val launchers = apps.launcherPackages() - context.packageName
        settings.update { it.copy(excludedApps = it.excludedApps + launchers, defaultExclusionsApplied = true) }
    }

    /** Re-arms everything that depends on alarms or running services (boot, update, app start). */
    suspend fun restoreScheduledState() {
        focus.finalizeIfExpired()
        applyBedtime(settings.value.bedtime)
        val blocked = db.limits().appLimits().filter { it.blockInternet }.map { it.packageName }.toSet()
        if (blocked.isNotEmpty()) BlockerVpnService.sync(context, blocked)
    }
}
