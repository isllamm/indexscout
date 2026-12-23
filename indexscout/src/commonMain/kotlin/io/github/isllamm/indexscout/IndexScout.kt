package io.github.isllamm.indexscout

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import io.github.isllamm.indexscout.recording.QueryLog
import io.github.isllamm.indexscout.recording.RecordedQuery
import io.github.isllamm.indexscout.recording.RecordingConnection
import io.github.isllamm.indexscout.recording.SingleDatabaseGuard
import io.github.isllamm.indexscout.schema.DatabaseSchema
import io.github.isllamm.indexscout.schema.SchemaTracker

/**
 * A [SQLiteDriver] that remembers which queries the app ran, and how often.
 *
 * Use one [IndexScout] per database.
 */
public class IndexScout(private val driver: SQLiteDriver) : SQLiteDriver by driver {
    private val guard = SingleDatabaseGuard()
    private val log = QueryLog()
    private val schemas = SchemaTracker()

    /** For the tests, until `analyze()` exists. */
    internal val recordedQueries: List<RecordedQuery> get() = log.snapshot()

    /** For the tests, until `analyze()` exists. */
    internal val currentSchema: DatabaseSchema get() = schemas.current

    override fun open(fileName: String): SQLiteConnection {
        guard.requireSameDatabase(fileName)
        return RecordingConnection(driver.open(fileName), recorder = log, schemas = schemas)
    }
}
