package io.github.isllamm.indexscout.schema

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement

/** Runs [sql] and reads each row with [readRow]. */
internal fun <T> SQLiteConnection.query(sql: String, readRow: SQLiteStatement.() -> T): List<T> =
    prepare(sql).use { statement ->
        buildList { while (statement.step()) add(statement.readRow()) }
    }

private const val PLAN_TEXT = 3

/** The steps SQLite would take to run [sql]. The query itself does not run. */
internal fun SQLiteConnection.explain(sql: String): List<String> =
    query("EXPLAIN QUERY PLAN $sql") { getText(PLAN_TEXT) }
