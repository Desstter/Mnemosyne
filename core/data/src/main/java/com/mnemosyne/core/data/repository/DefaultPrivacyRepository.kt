package com.mnemosyne.core.data.repository

import android.content.Context
import com.mnemosyne.core.common.TimeProvider
import com.mnemosyne.core.database.MnemosyneDatabase
import com.mnemosyne.core.domain.model.ExportResult
import com.mnemosyne.core.domain.repository.PrivacyRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local-first privacy operations. Export produces a single JSON document with
 * every table; wipe destroys the database content and all captured media.
 */
@Singleton
class DefaultPrivacyRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MnemosyneDatabase,
    private val timeProvider: TimeProvider,
) : PrivacyRepository {

    override suspend fun exportAll(): ExportResult = withContext(Dispatchers.IO) {
        val now = timeProvider.nowMillis()
        val root = JSONObject()
        root.put("format", "mnemosyne-export")
        root.put("version", 1)
        root.put("exportedAt", now)

        val tables = JSONObject()
        var entryCount = 0
        userTables().forEach { table ->
            val rows = dumpTable(table)
            tables.put(table, rows)
            if (table == "life_entries") entryCount = rows.length()
        }
        root.put("tables", tables)

        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val file = File(dir, "mnemosyne-export-$now.json")
        file.writeText(root.toString(2))

        ExportResult(
            path = file.absolutePath,
            sizeBytes = file.length(),
            entryCount = entryCount,
            exportedAt = now,
        )
    }

    override suspend fun wipeAll() = withContext(Dispatchers.IO) {
        database.clearAllTables()
        File(context.filesDir, "audio").deleteRecursively()
        File(context.filesDir, "exports").deleteRecursively()
        Unit
    }

    /** All user tables, discovered from sqlite_master so new entities are exported automatically. */
    private fun userTables(): List<String> {
        val db = database.openHelper.readableDatabase
        val tables = mutableListOf<String>()
        db.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { cursor ->
            while (cursor.moveToNext()) {
                tables.add(cursor.getString(0))
            }
        }
        return tables.filter { name ->
            name !in INTERNAL_TABLES && !name.contains("_fts")
        }
    }

    private fun dumpTable(table: String): JSONArray {
        val db = database.openHelper.readableDatabase
        val rows = JSONArray()
        db.query("SELECT * FROM `$table`").use { cursor ->
            while (cursor.moveToNext()) {
                val row = JSONObject()
                for (i in 0 until cursor.columnCount) {
                    val column = cursor.getColumnName(i)
                    when (cursor.getType(i)) {
                        android.database.Cursor.FIELD_TYPE_NULL -> row.put(column, JSONObject.NULL)
                        android.database.Cursor.FIELD_TYPE_INTEGER -> row.put(column, cursor.getLong(i))
                        android.database.Cursor.FIELD_TYPE_FLOAT -> row.put(column, cursor.getDouble(i))
                        else -> row.put(column, cursor.getString(i))
                    }
                }
                rows.put(row)
            }
        }
        return rows
    }

    private companion object {
        val INTERNAL_TABLES = setOf("android_metadata", "room_master_table", "sqlite_sequence")
    }
}
