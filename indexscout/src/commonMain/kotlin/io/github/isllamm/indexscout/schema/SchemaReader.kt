package io.github.isllamm.indexscout.schema

import androidx.sqlite.SQLiteConnection

/** SQLite changes this number every time a table, index, view or trigger changes. */
internal fun SQLiteConnection.schemaVersion(): Long = query("PRAGMA schema_version") { getLong(0) }.single()

/** Reads the version first, so a change that happens in between is noticed by the next check. */
internal fun SQLiteConnection.readSchema(): DatabaseSchema {
    val version = schemaVersion()
    val objects = query("SELECT type, name, sql FROM sqlite_master WHERE sql IS NOT NULL") {
        SchemaObject(
            type = schemaObjectType(getText(0), createSql = getText(2)),
            name = getText(1),
            createSql = getText(2),
        )
    }
    return DatabaseSchema(version, objects.filterNot { it.name.startsWith("sqlite_") })
}

private fun schemaObjectType(type: String, createSql: String): SchemaObjectType = when {
    createSql.startsWith("CREATE VIRTUAL TABLE", ignoreCase = true) -> SchemaObjectType.VIRTUAL_TABLE
    type == "index" -> SchemaObjectType.INDEX
    type == "view" -> SchemaObjectType.VIEW
    type == "trigger" -> SchemaObjectType.TRIGGER
    else -> SchemaObjectType.TABLE
}
