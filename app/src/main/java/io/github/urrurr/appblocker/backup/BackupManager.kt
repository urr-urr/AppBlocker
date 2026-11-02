package io.github.urrurr.appblocker.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import io.github.urrurr.appblocker.Graph
import io.github.urrurr.appblocker.data.AppLimit
import io.github.urrurr.appblocker.data.AppSettings
import io.github.urrurr.appblocker.data.DailyUsage
import io.github.urrurr.appblocker.data.FocusSession
import io.github.urrurr.appblocker.data.LimitGroup
import io.github.urrurr.appblocker.data.UsageCorrection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Exports/imports configuration, usage history, corrections and focus sessions as JSON. */
class BackupManager(private val context: Context, private val graph: Graph) {

    suspend fun export(uri: Uri) = withContext(Dispatchers.IO) {
        val db = graph.db
        val root = JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("exportedAt", System.currentTimeMillis())
            .put("settings", graph.settings.value.toJson())
            .put("appLimits", JSONArray(db.limits().appLimits().map { it.toJson() }))
            .put("groups", JSONArray(db.limits().groups().map { it.toJson() }))
            .put("dailyUsage", JSONArray(db.usage().all().map { it.toJson() }))
            .put("corrections", JSONArray(db.usage().allCorrections().map { it.toJson() }))
            .put("focusSessions", JSONArray(db.focus().all().map { it.toJson() }))
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(root.toString(1).toByteArray()) }
            ?: error("Datei konnte nicht geschrieben werden")
    }

    data class Summary(val limits: Int, val groups: Int, val days: Int, val corrections: Int, val sessions: Int)

    suspend fun import(uri: Uri): Summary = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
            ?: error("Datei konnte nicht gelesen werden")
        val root = JSONObject(text)
        require(root.optString("format") == FORMAT) { "Keine AppBlocker-Sicherung" }
        val limits = root.optJSONArray("appLimits").objects().map(::appLimit)
        val groups = root.optJSONArray("groups").objects().map(::group)
        val usage = root.optJSONArray("dailyUsage").objects().map(::dailyUsage)
        val corrections = root.optJSONArray("corrections").objects().map(::correction)
        val sessions = root.optJSONArray("focusSessions").objects().map(::session)
        val settings = root.optJSONObject("settings")?.let(AppSettings::fromJson)

        val db = graph.db
        db.withTransaction {
            db.limits().clearAppLimits()
            limits.forEach { db.limits().upsertAppLimit(it) }
            db.limits().clearGroups()
            groups.forEach { db.limits().upsertGroup(it) }
            db.usage().insertAll(usage)
            db.usage().clearCorrections()
            db.usage().insertCorrections(corrections)
            db.focus().clear()
            db.focus().insertAll(sessions)
        }
        settings?.let { s -> graph.settings.replace(s.copy(onboardingDone = true)) }
        Summary(limits.size, groups.size, usage.map { it.day }.distinct().size, corrections.size, sessions.size)
    }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else List(length()) { getJSONObject(it) }

    private fun AppLimit.toJson() = JSONObject()
        .put("packageName", packageName).put("dailyLimitMin", dailyLimitMin).put("launchLimit", launchLimit)
        .put("windowStartMin", windowStartMin).put("windowEndMin", windowEndMin)
        .put("paused", paused).put("blockInternet", blockInternet)

    private fun appLimit(o: JSONObject) = AppLimit(
        packageName = o.getString("packageName"),
        dailyLimitMin = o.optInt("dailyLimitMin"),
        launchLimit = o.optInt("launchLimit"),
        windowStartMin = o.optInt("windowStartMin", -1),
        windowEndMin = o.optInt("windowEndMin", -1),
        paused = o.optBoolean("paused"),
        blockInternet = o.optBoolean("blockInternet"),
    )

    private fun LimitGroup.toJson() = JSONObject()
        .put("id", id).put("name", name).put("dailyLimitMin", dailyLimitMin)
        .put("windowStartMin", windowStartMin).put("windowEndMin", windowEndMin)
        .put("packages", JSONArray(packages)).put("enabled", enabled)

    private fun group(o: JSONObject) = LimitGroup(
        id = o.optLong("id"),
        name = o.optString("name", "Gruppe"),
        dailyLimitMin = o.optInt("dailyLimitMin"),
        windowStartMin = o.optInt("windowStartMin", -1),
        windowEndMin = o.optInt("windowEndMin", -1),
        packages = o.optJSONArray("packages")?.let { a -> List(a.length()) { a.getString(it) } } ?: emptyList(),
        enabled = o.optBoolean("enabled", true),
    )

    private fun DailyUsage.toJson() = JSONObject()
        .put("day", day).put("packageName", packageName).put("screenMs", screenMs).put("launches", launches)
        .put("wifiBytes", wifiBytes).put("mobileBytes", mobileBytes)

    private fun dailyUsage(o: JSONObject) = DailyUsage(
        day = o.getLong("day"),
        packageName = o.getString("packageName"),
        screenMs = o.optLong("screenMs"),
        launches = o.optInt("launches"),
        wifiBytes = o.optLong("wifiBytes"),
        mobileBytes = o.optLong("mobileBytes"),
    )

    private fun UsageCorrection.toJson() = JSONObject()
        .put("day", day).put("packageName", packageName).put("correctedMs", correctedMs)
        .put("rawAtCorrectionMs", rawAtCorrectionMs).put("updatedAt", updatedAt)

    private fun correction(o: JSONObject) = UsageCorrection(
        day = o.getLong("day"),
        packageName = o.getString("packageName"),
        correctedMs = o.optLong("correctedMs"),
        rawAtCorrectionMs = o.optLong("rawAtCorrectionMs"),
        updatedAt = o.optLong("updatedAt"),
    )

    private fun FocusSession.toJson() = JSONObject()
        .put("id", id).put("type", type).put("startedAt", startedAt).put("plannedMs", plannedMs)
        .put("strict", strict).put("endedAt", endedAt ?: JSONObject.NULL).put("completed", completed)

    private fun session(o: JSONObject) = FocusSession(
        id = o.optLong("id"),
        type = o.optString("type", "OTHER"),
        startedAt = o.getLong("startedAt"),
        plannedMs = o.optLong("plannedMs"),
        strict = o.optBoolean("strict"),
        // Never import a session as still running
        endedAt = if (o.isNull("endedAt")) o.getLong("startedAt") + o.optLong("plannedMs") else o.getLong("endedAt"),
        completed = o.optBoolean("completed"),
    )

    companion object {
        private const val FORMAT = "appblocker-backup"
        private const val VERSION = 1
    }
}
