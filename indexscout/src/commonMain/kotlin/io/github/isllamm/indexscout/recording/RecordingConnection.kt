package io.github.isllamm.indexscout.recording

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import io.github.isllamm.indexscout.schema.SchemaTracker

/** Passes every call to [connection] and reports every run of an app query to [recorder]. */
internal class RecordingConnection(
    private val connection: SQLiteConnection,
    private val recorder: RunRecorder,
    private val schemas: SchemaTracker,
) : SQLiteConnection by connection {
    override fun prepare(sql: String): SQLiteStatement {
        if (!isAppQuery(sql)) return connection.prepare(sql)
        schemas.refresh(connection)
        val recordedSql = withOnePlaceholderPerList(sql)
        return RecordingStatement(connection.prepare(sql)) { recorder.recordRun(recordedSql) }
    }
}
