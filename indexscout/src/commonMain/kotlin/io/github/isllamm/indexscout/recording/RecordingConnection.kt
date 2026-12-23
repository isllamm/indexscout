package io.github.isllamm.indexscout.recording

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement

/** Passes every call to [connection] and reports every run to [recorder]. */
internal class RecordingConnection(private val connection: SQLiteConnection, private val recorder: RunRecorder) :
    SQLiteConnection by connection {
    override fun prepare(sql: String): SQLiteStatement =
        RecordingStatement(connection.prepare(sql)) { recorder.recordRun(sql) }
}
