package io.github.urrurr.appblocker.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import io.github.urrurr.appblocker.core.Day
import kotlinx.coroutines.flow.Flow

@Dao
interface LimitsDao {
    @Query("SELECT * FROM app_limits")
    fun observeAppLimits(): Flow<List<AppLimit>>

    @Query("SELECT * FROM app_limits")
    suspend fun appLimits(): List<AppLimit>

    @Upsert
    suspend fun upsertAppLimit(limit: AppLimit)

    @Query("DELETE FROM app_limits WHERE packageName = :pkg")
    suspend fun deleteAppLimit(pkg: String)

    @Query("SELECT * FROM limit_groups ORDER BY name COLLATE NOCASE")
    fun observeGroups(): Flow<List<LimitGroup>>

    @Query("SELECT * FROM limit_groups")
    suspend fun groups(): List<LimitGroup>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGroup(group: LimitGroup): Long

    @Delete
    suspend fun deleteGroup(group: LimitGroup)

    @Query("DELETE FROM app_limits")
    suspend fun clearAppLimits()

    @Query("DELETE FROM limit_groups")
    suspend fun clearGroups()
}

@Dao
interface UsageDao {
    @Query("SELECT * FROM daily_usage WHERE day BETWEEN :from AND :to")
    fun observeUsage(from: Day, to: Day): Flow<List<DailyUsage>>

    @Query("SELECT * FROM daily_usage WHERE day BETWEEN :from AND :to")
    suspend fun usage(from: Day, to: Day): List<DailyUsage>

    @Query("SELECT * FROM daily_usage WHERE packageName = :pkg AND day BETWEEN :from AND :to")
    fun observeAppUsage(pkg: String, from: Day, to: Day): Flow<List<DailyUsage>>

    @Query("SELECT MIN(day) FROM daily_usage")
    suspend fun firstDay(): Day?

    @Query("DELETE FROM daily_usage WHERE day = :day")
    suspend fun deleteDay(day: Day)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<DailyUsage>)

    @Transaction
    suspend fun replaceDay(day: Day, rows: List<DailyUsage>) {
        deleteDay(day)
        insertAll(rows)
    }

    @Query("SELECT * FROM daily_usage")
    suspend fun all(): List<DailyUsage>

    @Query("DELETE FROM daily_usage")
    suspend fun clear()

    // --- corrections ---

    @Query("SELECT * FROM usage_corrections WHERE day BETWEEN :from AND :to")
    fun observeCorrections(from: Day, to: Day): Flow<List<UsageCorrection>>

    @Query("SELECT * FROM usage_corrections WHERE day BETWEEN :from AND :to")
    suspend fun corrections(from: Day, to: Day): List<UsageCorrection>

    @Query("SELECT * FROM usage_corrections WHERE packageName = :pkg AND day BETWEEN :from AND :to")
    fun observeAppCorrections(pkg: String, from: Day, to: Day): Flow<List<UsageCorrection>>

    @Upsert
    suspend fun upsertCorrection(correction: UsageCorrection)

    @Query("DELETE FROM usage_corrections WHERE day = :day AND packageName = :pkg")
    suspend fun deleteCorrection(day: Day, pkg: String)

    @Query("SELECT * FROM usage_corrections")
    suspend fun allCorrections(): List<UsageCorrection>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCorrections(rows: List<UsageCorrection>)

    @Query("DELETE FROM usage_corrections")
    suspend fun clearCorrections()
}

@Dao
interface FocusDao {
    @Query("SELECT * FROM focus_sessions WHERE endedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    fun observeOpenSession(): Flow<FocusSession?>

    @Query("SELECT * FROM focus_sessions WHERE endedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    suspend fun openSession(): FocusSession?

    @Query("SELECT * FROM focus_sessions WHERE startedAt >= :from ORDER BY startedAt DESC")
    fun observeSessionsSince(from: Long): Flow<List<FocusSession>>

    @Query("SELECT * FROM focus_sessions ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<FocusSession>>

    @Query("SELECT * FROM focus_sessions")
    suspend fun all(): List<FocusSession>

    @Insert
    suspend fun insert(session: FocusSession): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sessions: List<FocusSession>)

    @Upsert
    suspend fun update(session: FocusSession)

    @Query("DELETE FROM focus_sessions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM focus_sessions")
    suspend fun clear()
}
