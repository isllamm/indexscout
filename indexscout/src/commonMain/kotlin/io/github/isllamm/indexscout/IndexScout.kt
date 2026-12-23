package io.github.isllamm.indexscout

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement

/** A [SQLiteDriver] that remembers the SQL text of every statement. */
public class IndexScout(private val driver: SQLiteDriver) : SQLiteDriver by driver {
    private val seen = mutableListOf<String>()

    /** Every SQL text that was prepared so far. */
    public val queries: List<String> get() = seen

    override fun open(fileName: String): SQLiteConnection = WatchedConnection(driver.open(fileName))

    private inner class WatchedConnection(private val connection: SQLiteConnection) : SQLiteConnection by connection {
        override fun prepare(sql: String): SQLiteStatement {
            seen += sql
            return connection.prepare(sql)
        }
    }
}
