package io.github.isllamm.indexscout.recording

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement

/** Passes every call to [connection] and calls [onRun] with the SQL text of every run. */
internal class RecordingConnection(
    private val connection: SQLiteConnection,
    private val onRun: (sql: String) -> Unit,
) : SQLiteConnection by connection {
    override fun prepare(sql: String): SQLiteStatement = RecordingStatement(connection.prepare(sql)) { onRun(sql) }
}
