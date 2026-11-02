package io.github.urrurr.appblocker.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.DeleteColumn
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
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
    version = 4,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2, spec = AppDatabase.DropInternetBlocking::class),
        AutoMigration(from = 2, to = 3, spec = AppDatabase.DropDataUsage::class),
        AutoMigration(from = 3, to = 4, spec = AppDatabase.DropPause::class),
    ],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun limits(): LimitsDao
    abstract fun usage(): UsageDao
    abstract fun focus(): FocusDao

    /** 1.0.0 had per-app internet blocking via a local VPN; it was removed in favour of other VPNs. */
    @DeleteColumn(tableName = "app_limits", columnName = "blockInternet")
    class DropInternetBlocking : androidx.room.migration.AutoMigrationSpec

    /** 1.2.0 no longer records Wi-Fi/mobile data usage. */
    @DeleteColumn.Entries(
        DeleteColumn(tableName = "daily_usage", columnName = "wifiBytes"),
        DeleteColumn(tableName = "daily_usage", columnName = "mobileBytes"),
    )
    class DropDataUsage : androidx.room.migration.AutoMigrationSpec

    /**
     * 1.5.0 removed "pause app". Rows that only existed because an app was paused no longer
     * restrict anything and are deleted with it.
     */
    @DeleteColumn(tableName = "app_limits", columnName = "paused")
    class DropPause : androidx.room.migration.AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "DELETE FROM app_limits WHERE dailyLimitMin <= 0 AND launchLimit <= 0 " +
                    "AND (windowStartMin < 0 OR windowEndMin < 0)"
            )
        }
    }

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "appblocker.db").build()
    }
}
