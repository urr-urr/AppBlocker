package io.github.urrurr.appblocker.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.DeleteColumn
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import org.json.JSONArray

class Converters {
    @TypeConverter
    fun fromList(list: List<String>): String = JSONArray(list).toString()

    @TypeConverter
    fun toList(json: String): List<String> = runCatching {
        val arr = JSONArray(json)
        List(arr.length()) { arr.getString(it) }
    }.getOrDefault(emptyList())
}

@Database(
    entities = [AppLimit::class, LimitGroup::class, DailyUsage::class, UsageCorrection::class, FocusSession::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2, spec = AppDatabase.DropInternetBlocking::class)],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun limits(): LimitsDao
    abstract fun usage(): UsageDao
    abstract fun focus(): FocusDao

    /** 1.0.0 had per-app internet blocking via a local VPN; it was removed in favour of other VPNs. */
    @DeleteColumn(tableName = "app_limits", columnName = "blockInternet")
    class DropInternetBlocking : androidx.room.migration.AutoMigrationSpec

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "appblocker.db").build()
    }
}
