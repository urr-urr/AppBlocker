package io.github.urrurr.appblocker.backup

import io.github.urrurr.appblocker.core.Day
import io.github.urrurr.appblocker.core.Time
import io.github.urrurr.appblocker.data.AppLimit
import io.github.urrurr.appblocker.data.BedtimeConfig
import io.github.urrurr.appblocker.data.DailyUsage
import io.github.urrurr.appblocker.data.FocusSession
import io.github.urrurr.appblocker.data.FocusType
import io.github.urrurr.appblocker.data.LimitGroup
import io.github.urrurr.appblocker.data.ShortsPlatform
import io.github.urrurr.appblocker.enforce.Browsers
import org.json.JSONArray

/** One database row, column name → value (String, Long, Double or null). */
typealias Row = Map<String, Any?>

/** Reads all rows of a table, or null if the table does not exist. */
fun interface TableReader {
    fun rows(table: String): List<Row>?
}

/** Everything AppBlocker can take over from a Mindful database. */
data class MindfulData(
    val limits: List<AppLimit>,
    val groups: List<LimitGroup>,
    val excludedApps: Set<String>,
    val bedtime: BedtimeConfig?,
    val focusApps: Set<String>,
    val focusDnd: Boolean,
    val sessions: List<FocusSession>,
    val blockedWebsites: Set<String>,
    val blockAdultSites: Boolean,
    val blockedShorts: Set<String>,
    val shortsAllowanceMin: Int?,
    val invincibleMode: Boolean,
    val invincibleWindowStartMin: Int?,
    val appLock: Boolean,
    val usage: List<DailyUsage>,
    val notes: List<String>,
)

/**
 * Maps Mindful's Drift database (schema up to v9) to AppBlocker's model.
 *
 * Mindful stores times of day as minutes since midnight, durations in seconds, data usage in
 * KB, dates as unix seconds, booleans as 0/1 and lists as JSON strings. Tables or columns that
 * older Mindful versions lack are skipped.
 */
object MindfulParser {

    fun isMindfulDatabase(reader: TableReader): Boolean =
        reader.rows("app_restriction_table") != null || reader.rows("app_usage_table") != null

    fun parse(reader: TableReader, today: Day = Time.today()): MindfulData {
        val notes = mutableListOf<String>()

        var internetBlocked = 0
        val limits = reader.rows("app_restriction_table").orEmpty().mapNotNull { r ->
            val pkg = r.str("app_package") ?: return@mapNotNull null
            if (r.long("can_access_internet") == 0L) internetBlocked++
            val (start, end) = window(r)
            AppLimit(
                packageName = pkg,
                dailyLimitMin = minutesFromSeconds(r.long("timer_sec")),
                launchLimit = (r.long("launch_limit") ?: 0L).toInt().coerceAtLeast(0),
                windowStartMin = start,
                windowEndMin = end,
            ).takeUnless { it.isEmpty }
        }
        if (internetBlocked > 0) {
            notes += "Internet-Sperre für $internetBlocked App(s) nicht übernommen (gibt es in AppBlocker nicht)."
        }

        val groups = reader.rows("restriction_groups_table").orEmpty().map { r ->
            val (start, end) = window(r)
            LimitGroup(
                name = r.str("group_name")?.takeIf { it.isNotBlank() } ?: "Gruppe",
                dailyLimitMin = minutesFromSeconds(r.long("timer_sec")),
                windowStartMin = start,
                windowEndMin = end,
                packages = r.json("distracting_apps").toList(),
            )
        }

        val excluded = reader.rows("shared_unique_data_table").orEmpty().flatMap { it.json("excluded_apps") }.toSet()

        val bedtime = reader.rows("bedtime_schedule_table").orEmpty().firstNotNullOfOrNull { r ->
            val start = r.long("schedule_start_time")?.toInt() ?: return@firstNotNullOfOrNull null
            val end = r.long("schedule_end_time")?.toInt()
                ?: r.long("schedule_duration_in_mins")?.let { ((start + it) % Time.DAY_MINUTES).toInt() }
                ?: return@firstNotNullOfOrNull null
            val days = runCatching {
                // Mindful: index 0 = Monday … 6 = Sunday, like AppBlocker
                val arr = JSONArray(r.str("schedule_days") ?: "[]")
                (0 until minOf(7, arr.length())).fold(0) { acc, i -> if (arr.getBoolean(i)) acc or (1 shl i) else acc }
            }.getOrDefault(0b0011111)
            BedtimeConfig(
                enabled = r.bool("is_schedule_on"),
                startMin = start,
                endMin = end,
                days = days,
                dnd = r.bool("should_start_dnd"),
                apps = r.json("distracting_apps"),
            )
        }

        val profiles = reader.rows("focus_profile_table").orEmpty()
        val focusApps = profiles.flatMap { it.json("distracting_apps") }.toSet()
        val focusDnd = profiles.any { it.bool("should_start_dnd") }

        val sessions = reader.rows("focus_sessions_table").orEmpty().mapNotNull { r ->
            val start = r.long("start_date_time")?.let(::toMillis) ?: return@mapNotNull null
            val durationMs = (r.long("duration_secs") ?: 0L) * 1000
            if (durationMs <= 0) return@mapNotNull null
            FocusSession(
                type = focusType((r.long("type") ?: 20L).toInt()).name,
                startedAt = start,
                plannedMs = durationMs,
                endedAt = start + durationMs,
                completed = r.long("state") == 1L,
            )
        }

        val wellbeing = reader.rows("wellbeing_table").orEmpty()
        val websites = wellbeing.flatMap { it.json("blocked_websites") }.mapNotNull { Browsers.normalizeDomain(it) }.toSet()
        val features = wellbeing.flatMap { it.json("blocked_features") }.toSet()
        val shorts = features.mapNotNull { SHORTS[it]?.name }.toSet()
        val unsupported = features.filter { it !in SHORTS }
        if (unsupported.isNotEmpty()) notes += "Nicht unterstützt und nicht übernommen: ${unsupported.joinToString()}."
        val allowance = wellbeing.firstOrNull()?.long("allowed_shorts_time_sec")?.let { (it / 60).toInt() }

        val parental = reader.rows("parental_controls_table").orEmpty().firstOrNull()

        val usage = reader.rows("app_usage_table").orEmpty().mapNotNull { r ->
            val pkg = r.str("package_name") ?: return@mapNotNull null
            val date = r.long("date")?.let(::toMillis) ?: return@mapNotNull null
            DailyUsage(
                day = Time.dayOf(date),
                packageName = pkg,
                screenMs = (r.long("screen_time") ?: 0L) * 1000,
                wifiBytes = (r.long("wifi_data") ?: 0L) * 1024,
                mobileBytes = (r.long("mobile_data") ?: 0L) * 1024,
            )
        }.filter { it.day < today && (it.screenMs > 0 || it.wifiBytes > 0 || it.mobileBytes > 0) }

        return MindfulData(
            limits = limits,
            groups = groups,
            excludedApps = excluded,
            bedtime = bedtime,
            focusApps = focusApps,
            focusDnd = focusDnd,
            sessions = sessions,
            blockedWebsites = websites,
            blockAdultSites = wellbeing.any { it.bool("block_nsfw_sites") },
            blockedShorts = shorts,
            shortsAllowanceMin = allowance,
            invincibleMode = parental?.bool("is_invincible_mode_on") ?: false,
            invincibleWindowStartMin = parental?.long("invincible_window_time")?.toInt(),
            appLock = parental?.bool("protected_access") ?: false,
            usage = usage,
            notes = notes,
        )
    }

    // ---------------------------------------------------------------- helpers

    /** Mindful's active period: start == end means "no period". */
    private fun window(r: Row): Pair<Int, Int> {
        val start = r.long("active_period_start")?.toInt() ?: 0
        val end = r.long("active_period_end")?.toInt() ?: 0
        return if (start != end) start to end else -1 to -1
    }

    private fun minutesFromSeconds(sec: Long?): Int = if (sec != null && sec > 0) ((sec + 59) / 60).toInt() else 0

    private fun Row.str(col: String): String? = this[col]?.toString()
    private fun Row.long(col: String): Long? = when (val v = this[col]) {
        is Number -> v.toLong()
        is String -> v.toLongOrNull()
        else -> null
    }
    private fun Row.bool(col: String): Boolean = (long(col) ?: 0L) != 0L
    private fun Row.json(col: String): Set<String> = runCatching {
        val arr = JSONArray(str(col) ?: "[]")
        buildSet { for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let(::add) }
    }.getOrDefault(emptySet())

    /** Drift stores DateTime as unix seconds by default; tolerate milliseconds too. */
    private fun toMillis(v: Long): Long = if (v > 100_000_000_000L) v else v * 1000

    private fun focusType(index: Int): FocusType = when (index) {
        0, 10, 14, 15 -> FocusType.STUDY // study, languageLearning, skillDevelopment, research
        1, 6, 8, 16 -> FocusType.WORK // work, programming, projectPlanning, networking
        2, 18 -> FocusType.SPORT // exercise, sportsTraining
        3, 12, 19 -> FocusType.MEDITATION // meditation, selfCare, restAndRelaxation
        4, 9, 11, 13 -> FocusType.CREATIVE // creativeWriting, artAndDesign, musicPractice, brainstorming
        5 -> FocusType.READING
        else -> FocusType.OTHER
    }

    private val SHORTS = mapOf(
        "youtubeShorts" to ShortsPlatform.YOUTUBE_SHORTS,
        "instagramReels" to ShortsPlatform.INSTAGRAM_REELS,
        "snapchatSpotlight" to ShortsPlatform.SNAPCHAT_SPOTLIGHT,
        "redditShorts" to ShortsPlatform.REDDIT_VIDEOS,
    )
}
