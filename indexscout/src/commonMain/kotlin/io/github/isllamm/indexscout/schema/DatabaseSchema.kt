package io.github.isllamm.indexscout.schema

/** Everything needed to rebuild a database without its rows. */
internal data class DatabaseSchema(val version: Long, val objects: List<SchemaObject>) {
    companion object {
        val EMPTY = DatabaseSchema(version = -1, objects = emptyList())
    }
}

internal data class SchemaObject(val type: SchemaObjectType, val name: String, val createSql: String)

/** In the order they have to be created: a virtual table makes some of its own tables. */
internal enum class SchemaObjectType { VIRTUAL_TABLE, TABLE, INDEX, VIEW, TRIGGER }

internal data class Column(val table: String, val name: String)
