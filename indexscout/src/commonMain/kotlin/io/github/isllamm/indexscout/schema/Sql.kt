package io.github.isllamm.indexscout.schema

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement

/** Runs [sql] and reads each row with [readRow]. */
internal fun <T> SQLiteConnection.query(sql: String, readRow: SQLiteStatement.() -> T): List<T> =
    prepare(sql).use { statement ->
        buildList { while (statement.step()) add(statement.readRow()) }
    }
