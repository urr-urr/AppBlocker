package io.github.urrurr.appblocker.data

import android.content.Context
import android.content.SharedPreferences
import io.github.urrurr.appblocker.core.DailyWindow
import io.github.urrurr.appblocker.core.Day
import io.github.urrurr.appblocker.core.Time
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class BedtimeConfig(
    val enabled: Boolean = false,
    val startMin: Int = 22 * 60 + 30,
    val endMin: Int = 6 * 60 + 30,
    /** Bit i set = schedule starts on weekday i (0 = Monday). */
    val days: Int = 0b1111111,
    val dnd: Boolean = false,
    val apps: Set<String> = emptySet(),
) {
    val window: DailyWindow get() = DailyWindow(startMin, endMin)

    fun dayEnabled(index: Int): Boolean = days and (1 shl index) != 0

    /** True if the bedtime schedule is active at [now]. The day of the *start* decides. */
    fun isActive(now: Long): Boolean {
        if (!enabled || startMin == endMin) return false
        val today = Time.dayOf(now)
        val m = Time.minuteOfDay(now)
        val todayIdx = Time.dayOfWeekIndex(today)
        val yesterdayIdx = (todayIdx + 6) % 7
        return if (startMin < endMin) {
            dayEnabled(todayIdx) && m in startMin until endMin
        } else {
            (dayEnabled(todayIdx) && m >= startMin) || (dayEnabled(yesterdayIdx) && m < endMin)
        }
    }

    /** Next start of the schedule strictly after [now], or null if no day is enabled. */
    fun nextStart(now: Long): Long? {
        if (!enabled || days == 0) return null
        val today = Time.dayOf(now)
        for (i in 0..7) {
            val d = today + i
            if (!dayEnabled(Time.dayOfWeekIndex(d))) continue
            val t = Time.atMinute(d, startMin)
            if (t > now) return t
        }
        return null
    }

    /** Next end of the schedule strictly after [now]. */
    fun nextEnd(now: Long): Long? {
        if (!enabled || days == 0) return null
        val today = Time.dayOf(now)
        for (i in -1..7) {
            val d = today + i
            if (!dayEnabled(Time.dayOfWeekIndex(d))) continue
            val endDay = if (startMin < endMin) d else d + 1
            val t = Time.atMinute(endDay, endMin)
            if (t > now) return t
        }
        return null
    }

    fun toJson(): JSONObject = JSONObject()
        .put("enabled", enabled).put("startMin", startMin).put("endMin", endMin)
        .put("days", days).put("dnd", dnd).put("apps", JSONArray(apps.toList()))

    companion object {
        fun fromJson(o: JSONObject?): BedtimeConfig {
            if (o == null) return BedtimeConfig()
            val d = BedtimeConfig()
            return BedtimeConfig(
                enabled = o.optBoolean("enabled", d.enabled),
                startMin = o.optInt("startMin", d.startMin),
                endMin = o.optInt("endMin", d.endMin),
                days = o.optInt("days", d.days),
                dnd = o.optBoolean("dnd", d.dnd),
                apps = o.optJSONArray("apps").toStringSet(),
            )
        }
    }
}

enum class ShortsPlatform(val label: String) {
    YOUTUBE_SHORTS("YouTube Shorts"),
    INSTAGRAM_REELS("Instagram Reels"),
    SNAPCHAT_SPOTLIGHT("Snapchat Spotlight"),
    REDDIT_VIDEOS("Reddit Video-Feed"),
}

/** User configuration. Everything in here is part of a backup. */
data class AppSettings(
    val onboardingDone: Boolean = false,
    /** Apps not counted in any total screen time (today, history, charts). */
    val excludedApps: Set<String> = emptySet(),
    val defaultExclusionsApplied: Boolean = false,

    // Invincible mode
    val invincibleMode: Boolean = false,
    val unlockWindowStartMin: Int = 20 * 60,
    val unlockWindowLengthMin: Int = 10,
    val uninstallProtection: Boolean = false,
    /**
     * While loosening is locked, the system pages that could switch AppBlocker off (app info
     * with "force stop", its accessibility and usage access pages) are closed right away.
     */
    val tamperProtection: Boolean = true,
    val appLock: Boolean = false,

    // Emergency pause
    val emergencyPausesPerDay: Int = 3,
    val emergencyPauseMinutes: Int = 5,

    val limitReminders: Boolean = true,
    /** Banner every N minutes of usage of an app with a time limit, 0 = off. */
    val usageBannerIntervalMin: Int = 10,

    // Focus
    val focusApps: Set<String> = emptySet(),
    val focusDnd: Boolean = false,
    val focusLastDurationMin: Int = 25,
    val focusLastType: String = FocusType.STUDY.name,

    val bedtime: BedtimeConfig = BedtimeConfig(),

    // Content blocking
    val blockedWebsites: Set<String> = emptySet(),
    val blockAdultSites: Boolean = false,
    val blockedShorts: Set<String> = emptySet(),
    /** Daily allowance for short-form videos in minutes, 0 = block immediately. */
    val shortsAllowanceMin: Int = 0,

    /** Pure black dark design (AMOLED) regardless of the system setting; false = follow the system. */
    val alwaysDark: Boolean = true,
) {
    val unlockWindow: DailyWindow
        get() = DailyWindow(unlockWindowStartMin, (unlockWindowStartMin + unlockWindowLengthMin) % Time.DAY_MINUTES)

    fun isShortsBlocked(p: ShortsPlatform) = p.name in blockedShorts

    fun toJson(): JSONObject = JSONObject()
        .put("onboardingDone", onboardingDone)
        .put("excludedApps", JSONArray(excludedApps.toList()))
        .put("defaultExclusionsApplied", defaultExclusionsApplied)
        .put("invincibleMode", invincibleMode)
        .put("unlockWindowStartMin", unlockWindowStartMin)
        .put("unlockWindowLengthMin", unlockWindowLengthMin)
        .put("uninstallProtection", uninstallProtection)
        .put("tamperProtection", tamperProtection)
        .put("appLock", appLock)
        .put("emergencyPausesPerDay", emergencyPausesPerDay)
        .put("emergencyPauseMinutes", emergencyPauseMinutes)
        .put("limitReminders", limitReminders)
        .put("usageBannerIntervalMin", usageBannerIntervalMin)
        .put("focusApps", JSONArray(focusApps.toList()))
        .put("focusDnd", focusDnd)
        .put("focusLastDurationMin", focusLastDurationMin)
        .put("focusLastType", focusLastType)
        .put("bedtime", bedtime.toJson())
        .put("blockedWebsites", JSONArray(blockedWebsites.toList()))
        .put("blockAdultSites", blockAdultSites)
        .put("blockedShorts", JSONArray(blockedShorts.toList()))
        .put("shortsAllowanceMin", shortsAllowanceMin)
        .put("alwaysDark", alwaysDark)

    companion object {
        fun fromJson(o: JSONObject): AppSettings {
            val d = AppSettings()
            return AppSettings(
                onboardingDone = o.optBoolean("onboardingDone", d.onboardingDone),
                excludedApps = o.optJSONArray("excludedApps").toStringSet(),
                defaultExclusionsApplied = o.optBoolean("defaultExclusionsApplied", d.defaultExclusionsApplied),
                invincibleMode = o.optBoolean("invincibleMode", d.invincibleMode),
                unlockWindowStartMin = o.optInt("unlockWindowStartMin", d.unlockWindowStartMin),
                unlockWindowLengthMin = o.optInt("unlockWindowLengthMin", d.unlockWindowLengthMin),
                uninstallProtection = o.optBoolean("uninstallProtection", d.uninstallProtection),
                tamperProtection = o.optBoolean("tamperProtection", d.tamperProtection),
                appLock = o.optBoolean("appLock", d.appLock),
                emergencyPausesPerDay = o.optInt("emergencyPausesPerDay", d.emergencyPausesPerDay),
                emergencyPauseMinutes = o.optInt("emergencyPauseMinutes", d.emergencyPauseMinutes),
                limitReminders = o.optBoolean("limitReminders", d.limitReminders),
                usageBannerIntervalMin = o.optInt("usageBannerIntervalMin", d.usageBannerIntervalMin),
                focusApps = o.optJSONArray("focusApps").toStringSet(),
                focusDnd = o.optBoolean("focusDnd", d.focusDnd),
                focusLastDurationMin = o.optInt("focusLastDurationMin", d.focusLastDurationMin),
                focusLastType = o.optString("focusLastType", d.focusLastType),
                bedtime = BedtimeConfig.fromJson(o.optJSONObject("bedtime")),
                blockedWebsites = o.optJSONArray("blockedWebsites").toStringSet(),
                blockAdultSites = o.optBoolean("blockAdultSites", d.blockAdultSites),
                blockedShorts = o.optJSONArray("blockedShorts").toStringSet(),
                shortsAllowanceMin = o.optInt("shortsAllowanceMin", d.shortsAllowanceMin),
                alwaysDark = o.optBoolean("alwaysDark", d.alwaysDark),
            )
        }
    }
}

internal fun JSONArray?.toStringSet(): Set<String> {
    if (this == null) return emptySet()
    return buildSet { for (i in 0 until length()) optString(i)?.takeIf { it.isNotBlank() }?.let(::add) }
}

/** Persists [AppSettings] as a JSON document and exposes it as a [StateFlow]. */
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppSettings> = _state.asStateFlow()
    val value: AppSettings get() = _state.value

    private fun load(): AppSettings = prefs.getString(KEY, null)?.let {
        runCatching { AppSettings.fromJson(JSONObject(it)) }.getOrNull()
    } ?: AppSettings()

    @Synchronized
    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_state.value)
        if (next == _state.value) return
        prefs.edit().putString(KEY, next.toJson().toString()).apply()
        _state.value = next
    }

    fun replace(settings: AppSettings) = update { settings }

    private companion object {
        const val KEY = "state"
    }
}

/** Runtime counters that are not part of the user configuration and never backed up. */
class RuntimeStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("runtime", Context.MODE_PRIVATE)

    data class EmergencyState(val until: Long, val day: Day, val used: Int)

    private val _emergency = MutableStateFlow(
        EmergencyState(prefs.getLong("em_until", 0), prefs.getLong("em_day", -1), prefs.getInt("em_used", 0))
    )
    val emergency: StateFlow<EmergencyState> = _emergency.asStateFlow()

    @Synchronized
    fun setEmergency(state: EmergencyState) {
        prefs.edit().putLong("em_until", state.until).putLong("em_day", state.day).putInt("em_used", state.used).apply()
        _emergency.value = state
    }

    var lastFinalizedDay: Day
        get() = prefs.getLong("last_finalized_day", Long.MIN_VALUE)
        set(v) = prefs.edit().putLong("last_finalized_day", v).apply()

    // Shorts allowance consumption of the current day
    var shortsDay: Day
        get() = prefs.getLong("shorts_day", -1)
        set(v) = prefs.edit().putLong("shorts_day", v).apply()
    var shortsUsedMs: Long
        get() = prefs.getLong("shorts_used", 0)
        set(v) = prefs.edit().putLong("shorts_used", v).apply()

    // DND bookkeeping: which features requested DND and what the filter was before.
    var dndReasons: Set<String>
        get() = prefs.getStringSet("dnd_reasons", emptySet()) ?: emptySet()
        set(v) = prefs.edit().putStringSet("dnd_reasons", v).apply()
    var dndPreviousFilter: Int
        get() = prefs.getInt("dnd_prev", -1)
        set(v) = prefs.edit().putInt("dnd_prev", v).apply()
}
