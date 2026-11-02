package io.github.urrurr.appblocker

import io.github.urrurr.appblocker.backup.MindfulParser
import io.github.urrurr.appblocker.backup.Row
import io.github.urrurr.appblocker.backup.TableReader
import io.github.urrurr.appblocker.core.Time
import io.github.urrurr.appblocker.data.FocusType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.Types

/** Builds a database with Mindful's schema (v9, column names from its Drift schema) and parses it. */
class MindfulParserTest {
    private lateinit var file: File
    private lateinit var conn: Connection

    private val ddl = listOf(
        "CREATE TABLE app_restriction_table (app_package TEXT, timer_sec INTEGER, launch_limit INTEGER, active_period_start INTEGER, active_period_end INTEGER, period_duration_in_mins INTEGER, associated_group_id INTEGER, can_access_internet INTEGER, reminder_type TEXT)",
        "CREATE TABLE bedtime_schedule_table (id INTEGER, schedule_start_time INTEGER, schedule_end_time INTEGER, schedule_duration_in_mins INTEGER, schedule_days TEXT, is_schedule_on INTEGER, should_start_dnd INTEGER, distracting_apps TEXT)",
        "CREATE TABLE focus_profile_table (session_type INTEGER, session_duration INTEGER, enforce_session INTEGER, should_start_dnd INTEGER, distracting_apps TEXT)",
        "CREATE TABLE focus_sessions_table (id INTEGER, type INTEGER, state INTEGER, start_date_time INTEGER, duration_secs INTEGER, reflection TEXT)",
        "CREATE TABLE parental_controls_table (id INTEGER, protected_access INTEGER, uninstall_window_time INTEGER, is_invincible_mode_on INTEGER, invincible_window_time INTEGER, include_apps_timer INTEGER, include_apps_launch_limit INTEGER, include_apps_active_period INTEGER, include_groups_timer INTEGER, include_groups_active_period INTEGER, include_shorts_timer INTEGER, include_bedtime_schedule INTEGER)",
        "CREATE TABLE restriction_groups_table (id INTEGER, group_name TEXT, timer_sec INTEGER, active_period_start INTEGER, active_period_end INTEGER, period_duration_in_mins INTEGER, distracting_apps TEXT)",
        "CREATE TABLE wellbeing_table (id INTEGER, allowed_shorts_time_sec INTEGER, blocked_features TEXT, block_nsfw_sites INTEGER, blocked_websites TEXT, nsfw_websites TEXT)",
        "CREATE TABLE shared_unique_data_table (id INTEGER, excluded_apps TEXT)",
        "CREATE TABLE app_usage_table (package_name TEXT, date INTEGER, screen_time INTEGER, mobile_data INTEGER, wifi_data INTEGER)",
    )

    @Before
    fun setUp() {
        file = File.createTempFile("Mindful", ".sqlite")
        conn = DriverManager.getConnection("jdbc:sqlite:${file.path}")
        conn.createStatement().use { st -> ddl.forEach(st::execute) }
    }

    @After
    fun tearDown() {
        conn.close()
        file.delete()
    }

    private fun exec(sql: String) = conn.createStatement().use { it.execute(sql) }

    private fun reader() = TableReader { table ->
        val exists = conn.prepareStatement("SELECT name FROM sqlite_master WHERE type='table' AND name=?").use {
            it.setString(1, table)
            it.executeQuery().use { rs -> rs.next() }
        }
        if (!exists) null
        else conn.createStatement().use { st ->
            st.executeQuery("SELECT * FROM $table").use { rs ->
                val meta = rs.metaData
                buildList {
                    while (rs.next()) {
                        val row: Row = (1..meta.columnCount).associate { i ->
                            meta.getColumnName(i) to when (meta.getColumnType(i)) {
                                Types.INTEGER, Types.BIGINT -> rs.getLong(i).takeUnless { rs.wasNull() }
                                else -> rs.getObject(i)
                            }
                        }
                        add(row)
                    }
                }
            }
        }
    }

    @Test
    fun parsesAllSettings() {
        // Instagram: 30 min, max 5 launches, allowed 08:00-22:00, internet blocked (not supported)
        exec("INSERT INTO app_restriction_table VALUES ('com.instagram.android', 1800, 5, 480, 1320, 840, NULL, 0, 'toast')")
        // Restriction with no effective limit is dropped
        exec("INSERT INTO app_restriction_table VALUES ('com.example.none', 0, 0, 0, 0, 0, NULL, 1, 'toast')")
        // 90 s rounds up to 2 min
        exec("INSERT INTO app_restriction_table VALUES ('com.example.short', 90, 0, 0, 0, 0, NULL, 1, 'toast')")
        exec("INSERT INTO restriction_groups_table VALUES (1, 'Social', 2700, 1080, 120, 480, '[\"com.instagram.android\",\"com.reddit.frontpage\"]')")
        exec("INSERT INTO shared_unique_data_table VALUES (0, '[\"com.android.launcher3\",\"org.mozilla.fennec\"]')")
        exec("INSERT INTO bedtime_schedule_table VALUES (0, 1350, 390, 480, '[true,true,true,true,true,false,false]', 1, 1, '[\"com.instagram.android\"]')")
        exec("INSERT INTO focus_profile_table VALUES (0, 1500, 0, 1, '[\"com.instagram.android\"]')")
        exec("INSERT INTO focus_profile_table VALUES (1, 3600, 1, 0, '[\"com.reddit.frontpage\"]')")
        exec("INSERT INTO focus_sessions_table VALUES (1, 6, 1, 1730000000, 1500, NULL)")
        exec("INSERT INTO focus_sessions_table VALUES (2, 0, 0, 1730100000, 0, NULL)")
        exec("INSERT INTO wellbeing_table VALUES (0, 600, '[\"youtubeShorts\",\"instagramReels\",\"facebookReels\"]', 1, '[\"www.YouTube.com\",\"https://example.org/path\"]', '[]')")
        exec("INSERT INTO parental_controls_table VALUES (0, 1, 0, 1, 1260, 1, 1, 1, 1, 1, 1, 1)")

        val d = MindfulParser.parse(reader())

        assertEquals(2, d.limits.size)
        val ig = d.limits.first { it.packageName == "com.instagram.android" }
        assertEquals(30, ig.dailyLimitMin)
        assertEquals(5, ig.launchLimit)
        assertEquals(480, ig.windowStartMin)
        assertEquals(1320, ig.windowEndMin)
        assertEquals(2, d.limits.first { it.packageName == "com.example.short" }.dailyLimitMin)
        assertTrue(d.notes.any { it.contains("Internet-Sperre für 1 App") })

        val g = d.groups.single()
        assertEquals("Social", g.name)
        assertEquals(45, g.dailyLimitMin)
        assertEquals(1080, g.windowStartMin)
        assertEquals(120, g.windowEndMin)
        assertEquals(listOf("com.instagram.android", "com.reddit.frontpage"), g.packages)

        assertEquals(setOf("com.android.launcher3", "org.mozilla.fennec"), d.excludedApps)

        val b = d.bedtime!!
        assertTrue(b.enabled)
        assertTrue(b.dnd)
        assertEquals(1350, b.startMin)
        assertEquals(390, b.endMin)
        assertEquals(0b0011111, b.days) // Monday to Friday
        assertEquals(setOf("com.instagram.android"), b.apps)

        assertEquals(setOf("com.instagram.android", "com.reddit.frontpage"), d.focusApps)
        assertTrue(d.focusDnd)

        // The session with duration 0 (still active in Mindful) is skipped
        val s = d.sessions.single()
        assertEquals(FocusType.WORK.name, s.type) // programming
        assertEquals(1_730_000_000_000L, s.startedAt)
        assertEquals(1_500_000L, s.plannedMs)
        assertTrue(s.completed)

        assertEquals(setOf("youtube.com", "example.org"), d.blockedWebsites)
        assertTrue(d.blockAdultSites)
        assertEquals(setOf("YOUTUBE_SHORTS", "INSTAGRAM_REELS"), d.blockedShorts)
        assertEquals(10, d.shortsAllowanceMin)
        assertTrue(d.notes.any { it.contains("facebookReels") })

        assertTrue(d.invincibleMode)
        assertEquals(1260, d.invincibleWindowStartMin)
        assertTrue(d.appLock)
    }

    @Test
    fun parsesUsageHistoryWithUnits() {
        val today = Time.today()
        val day = today - 3
        val midnightSec = Time.startOfDay(day) / 1000
        exec("INSERT INTO app_usage_table VALUES ('com.instagram.android', $midnightSec, 3600, 2048, 1024)")
        exec("INSERT INTO app_usage_table VALUES ('com.empty', $midnightSec, 0, 0, 0)")
        // Today is measured live by AppBlocker and not imported
        exec("INSERT INTO app_usage_table VALUES ('com.instagram.android', ${Time.startOfDay(today) / 1000}, 60, 0, 0)")

        val usage = MindfulParser.parse(reader()).usage
        val row = usage.single()
        assertEquals(day, row.day)
        assertEquals(3_600_000L, row.screenMs)
        assertEquals(2048L * 1024, row.mobileBytes)
        assertEquals(1024L * 1024, row.wifiBytes)
    }

    @Test
    fun emptyAndOldDatabases() {
        // An old Mindful version without most tables still parses
        exec("DROP TABLE wellbeing_table")
        exec("DROP TABLE parental_controls_table")
        exec("DROP TABLE bedtime_schedule_table")
        val d = MindfulParser.parse(reader())
        assertTrue(MindfulParser.isMindfulDatabase(reader()))
        assertTrue(d.limits.isEmpty())
        assertNull(d.bedtime)
        assertFalse(d.invincibleMode)
        assertNull(d.invincibleWindowStartMin)
    }

    @Test
    fun rejectsOtherDatabases() {
        exec("DROP TABLE app_restriction_table")
        exec("DROP TABLE app_usage_table")
        assertFalse(MindfulParser.isMindfulDatabase(reader()))
    }
}
