package io.github.urrurr.appblocker.backup

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.withTransaction
import io.github.urrurr.appblocker.Graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Imports a database exported from Mindful (Einstellungen → Datenbank → Exportieren, a
 * `Mindful.sqlite` file). Android does not allow installing AppBlocker as an update of
 * Mindful (different package and signing key), so this is the way to take all settings along.
 */
class MindfulImporter(private val context: Context, private val graph: Graph) {

    data class Result(
        val limits: Int,
        val groups: Int,
        val excludedApps: Int,
        val usageDays: Int,
        val focusSessions: Int,
        val notes: List<String>,
    )

    suspend fun import(uri: Uri): Result = withContext(Dispatchers.IO) {
        val tmp = File(context.cacheDir, "mindful-import.sqlite")
        context.contentResolver.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            ?: error("Datei konnte nicht gelesen werden")
        try {
            val db = runCatching {
                SQLiteDatabase.openDatabase(
                    tmp.path, null,
                    SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
                )
            }.getOrElse { error("Die Datei ist keine gültige Datenbank.") }
            val data = db.use { sqlite ->
                val reader = sqlite.tableReader()
                require(MindfulParser.isMindfulDatabase(reader)) {
                    "Das ist keine Mindful-Datenbank. In Mindful: Einstellungen → Datenbank → Exportieren."
                }
                MindfulParser.parse(reader)
            }
            write(data)
        } finally {
            tmp.delete()
            File(tmp.path + "-journal").delete()
        }
    }

    private suspend fun write(data: MindfulData): Result {
        val room = graph.db
        var importedDays = 0
        var importedSessions = 0
        room.withTransaction {
            data.limits.forEach { room.limits().upsertAppLimit(it) }
            val existingGroups = room.limits().groups()
            for (g in data.groups) {
                // Importing twice updates the group instead of duplicating it
                val same = existingGroups.firstOrNull { it.name.equals(g.name, ignoreCase = true) }
                room.limits().upsertGroup(g.copy(id = same?.id ?: 0))
            }
            // Days measured by AppBlocker itself are more accurate; only add older history.
            val knownDays = room.usage().usage(Long.MIN_VALUE, Long.MAX_VALUE).map { it.day }.toSet()
            val newRows = data.usage.filter { it.day !in knownDays }
            room.usage().insertAll(newRows)
            importedDays = newRows.map { it.day }.distinct().size
            val knownStarts = room.focus().all().map { it.startedAt }.toSet()
            val newSessions = data.sessions.filter { it.startedAt !in knownStarts }
            room.focus().insertAll(newSessions)
            importedSessions = newSessions.size
        }
        graph.settings.update { s ->
            s.copy(
                excludedApps = s.excludedApps + data.excludedApps,
                bedtime = data.bedtime ?: s.bedtime,
                focusApps = s.focusApps + data.focusApps,
                focusDnd = s.focusDnd || data.focusDnd,
                blockedWebsites = s.blockedWebsites + data.blockedWebsites,
                blockAdultSites = s.blockAdultSites || data.blockAdultSites,
                blockedShorts = s.blockedShorts + data.blockedShorts,
                shortsAllowanceMin = if (data.blockedShorts.isNotEmpty()) data.shortsAllowanceMin ?: s.shortsAllowanceMin
                else s.shortsAllowanceMin,
                invincibleMode = s.invincibleMode || data.invincibleMode,
                // Mindful's unlock window is always 10 minutes long
                unlockWindowStartMin = data.invincibleWindowStartMin ?: s.unlockWindowStartMin,
                unlockWindowLengthMin = if (data.invincibleWindowStartMin != null) 10 else s.unlockWindowLengthMin,
                appLock = s.appLock || data.appLock,
            )
        }
        return Result(data.limits.size, data.groups.size, data.excludedApps.size, importedDays, importedSessions, data.notes)
    }

    private fun SQLiteDatabase.tableReader(): TableReader {
        val tables = rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null)
            .use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
        return TableReader { table ->
            if (table !in tables) null
            else rawQuery("SELECT * FROM $table", null).use { c -> buildList { while (c.moveToNext()) add(c.toRow()) } }
        }
    }

    private fun Cursor.toRow(): Row = (0 until columnCount).associate { i ->
        columnNames[i] to when (getType(i)) {
            Cursor.FIELD_TYPE_INTEGER -> getLong(i)
            Cursor.FIELD_TYPE_FLOAT -> getDouble(i)
            Cursor.FIELD_TYPE_STRING -> getString(i)
            else -> null
        }
    }
}
