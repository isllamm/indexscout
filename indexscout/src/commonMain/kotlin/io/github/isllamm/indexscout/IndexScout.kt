package io.github.isllamm.indexscout

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import io.github.isllamm.indexscout.recording.QueryLog
import io.github.isllamm.indexscout.recording.RecordedQuery
import io.github.isllamm.indexscout.recording.RecordingConnection

/** A [SQLiteDriver] that remembers which statements ran, and how often. */
public class IndexScout(private val driver: SQLiteDriver) : SQLiteDriver by driver {
    private val log = QueryLog()

    /** For the tests, until `analyze()` exists. */
    internal val recordedQueries: List<RecordedQuery> get() = log.snapshot()

    override fun open(fileName: String): SQLiteConnection = RecordingConnection(driver.open(fileName), recorder = log)
}
