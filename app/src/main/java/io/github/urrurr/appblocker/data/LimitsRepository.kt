package io.github.urrurr.appblocker.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking

class LimitsRepository(db: AppDatabase, scope: CoroutineScope) {
    private val dao = db.limits()

    val appLimits: StateFlow<Map<String, AppLimit>> = dao.observeAppLimits()
        .map { list -> list.associateBy { it.packageName } }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    val groups: StateFlow<List<LimitGroup>> = dao.observeGroups()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Saves the limit or deletes the row if it no longer restricts anything. */
    suspend fun saveAppLimit(limit: AppLimit) {
        if (limit.isEmpty) dao.deleteAppLimit(limit.packageName) else dao.upsertAppLimit(limit)
    }

    suspend fun saveGroup(group: LimitGroup): Long = dao.upsertGroup(group)

    suspend fun deleteGroup(group: LimitGroup) = dao.deleteGroup(group)

    /** Fresh read from the database for background threads (enforcement). */
    fun snapshotBlocking(): Pair<Map<String, AppLimit>, List<LimitGroup>> = runBlocking {
        dao.appLimits().associateBy { it.packageName } to dao.groups()
    }
}
