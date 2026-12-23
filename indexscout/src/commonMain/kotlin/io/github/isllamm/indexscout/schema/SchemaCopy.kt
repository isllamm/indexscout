package io.github.isllamm.indexscout.schema

import androidx.sqlite.SQLiteConnection

private const val COLUMN_NAME = 1
private const val PRIMARY_KEY_POSITION = 5

/** An empty copy of the app's database. A safe place to ask SQLite how it would run a query. */
internal class SchemaCopy(private val connection: SQLiteConnection, schema: DatabaseSchema) :
    AutoCloseable by connection {
    val views: List<SchemaObject> = schema.objects.filter { it.type == SchemaObjectType.VIEW }

    /** Leaves out the first primary key column of each table, because it already has an index. */
    val indexableColumns: List<Column> = schema.objects
        .filter { it.type == SchemaObjectType.TABLE }
        .flatMap { table -> connection.indexableColumnsOf(table.name) }

    fun planOf(sql: String): List<String> = connection.explain(sql)
}

private fun SQLiteConnection.indexableColumnsOf(table: String): List<Column> =
    query("PRAGMA table_info(${table.quoted()})") { getText(COLUMN_NAME) to getLong(PRIMARY_KEY_POSITION) }
        .filter { (_, keyPosition) -> keyPosition != 1L }
        .map { (name, _) -> Column(table, name) }

private fun String.quoted(): String = "\"${replace("\"", "\"\"")}\""
