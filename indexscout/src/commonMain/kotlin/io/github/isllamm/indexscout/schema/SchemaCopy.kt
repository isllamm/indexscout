package io.github.isllamm.indexscout.schema

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

private const val COLUMN_NAME = 1
private const val PRIMARY_KEY_POSITION = 5

/** An empty copy of the app's database. A safe place to try an index. */
internal class SchemaCopy(private val connection: SQLiteConnection, schema: DatabaseSchema) :
    AutoCloseable by connection {
    val views: List<SchemaObject> = schema.objects.filter { it.type == SchemaObjectType.VIEW }

    /** Leaves out the first primary key column of each table, because it already has an index. */
    val indexableColumns: List<Column> = schema.objects
        .filter { it.type == SchemaObjectType.TABLE }
        .flatMap { table -> connection.indexableColumnsOf(table.name) }

    /** How SQLite would run [sql] if each column in [indexed] had its own index. */
    fun planOf(sql: String, indexed: List<Column> = emptyList()): List<String> {
        val created = mutableListOf<String>()
        try {
            indexed.mapTo(created) { connection.createIndexOn(it) }
            return connection.explain(sql)
        } finally {
            created.forEach { connection.execSQL("DROP INDEX $it") }
        }
    }
}

/** With `_` instead of the dot, `order` with `item_id` and `order_item` with `id` would get the same name. */
private fun SQLiteConnection.createIndexOn(column: Column): String {
    val name = "indexscout_${column.table}.${column.name}".quoted()
    execSQL("CREATE INDEX $name ON ${column.table.quoted()}(${column.name.quoted()})")
    return name
}

private fun SQLiteConnection.indexableColumnsOf(table: String): List<Column> =
    query("PRAGMA table_info(${table.quoted()})") { getText(COLUMN_NAME) to getLong(PRIMARY_KEY_POSITION) }
        .filter { (_, keyPosition) -> keyPosition != 1L }
        .map { (name, _) -> Column(table, name) }

private fun String.quoted(): String = "\"${replace("\"", "\"\"")}\""
