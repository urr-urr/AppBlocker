package io.github.urrurr.appblocker.usage

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.urrurr.appblocker.graph
import java.util.concurrent.TimeUnit

/** Periodically stores finished days into the history database. */
class UsageSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val g = applicationContext.graph
        runCatching { g.usage.syncHistory() }
        runCatching { g.focus.finalizeIfExpired() }
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<UsageSyncWorker>(3, TimeUnit.HOURS).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork("usage-sync", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
