package io.github.isllamm.indexscout.schema

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteException
import androidx.sqlite.execSQL

/** Builds empty in-memory copies of a schema. */
internal class SchemaCopyFactory(private val driver: SQLiteDriver) {
    fun create(schema: DatabaseSchema): SchemaCopy {
        val connection = driver.open(":memory:")
        if (!connection.canExplain()) {
            connection.close()
            error(
                "This SQLiteDriver cannot return query plans. Pass analysisDriver = BundledSQLiteDriver() to IndexScout.",
            )
        }
        schema.objects.sortedBy { it.type }.forEach { connection.createIfPossible(it) }
        return SchemaCopy(connection, schema)
    }

    private fun SQLiteConnection.canExplain(): Boolean = try {
        explain("SELECT 1").isNotEmpty()
    } catch (_: SQLiteException) {
        false
    }

    private fun SQLiteConnection.createIfPossible(item: SchemaObject) {
        if (item.name in objectNames()) return // A virtual table has already made it.
        try {
            execSQL(item.createSql)
        } catch (_: SQLiteException) {
            // Left out. Only the queries that need it cannot be planned.
        }
    }

    private fun SQLiteConnection.objectNames(): Set<String> =
        query("SELECT name FROM sqlite_master") { getText(0) }.toSet()
}
