package io.github.isllamm.indexscout

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import io.github.isllamm.indexscout.analysis.Analyzer
import io.github.isllamm.indexscout.analysis.MissingIndexCheck
import io.github.isllamm.indexscout.recording.QueryLog
import io.github.isllamm.indexscout.recording.RecordingConnection
import io.github.isllamm.indexscout.recording.SingleDatabaseGuard
import io.github.isllamm.indexscout.report.HealthReport
import io.github.isllamm.indexscout.schema.SchemaCopyFactory
import io.github.isllamm.indexscout.schema.SchemaTracker

/**
 * A [SQLiteDriver] that remembers which queries ran and finds the ones that need an index.
 *
 * Use it in tests and debug builds only, with one [IndexScout] per database.
 *
 * @param driver the driver that talks to the real database.
 * @param analysisDriver opens the empty in-memory copy that [analyze] works on. Pass
 *   `BundledSQLiteDriver()` when [driver] is `AndroidSQLiteDriver`, which cannot return query plans.
 * @param ignoredTables tables that are small enough to read in full.
 */
public class IndexScout(
    private val driver: SQLiteDriver,
    analysisDriver: SQLiteDriver = driver,
    ignoredTables: Set<String> = emptySet(),
) : SQLiteDriver by driver {
    private val guard = SingleDatabaseGuard()
    private val log = QueryLog()
    private val schemas = SchemaTracker()
    private val analyzer = Analyzer(
        copies = SchemaCopyFactory(analysisDriver),
        checks = listOf(MissingIndexCheck(ignoredTables)),
    )

    override fun open(fileName: String): SQLiteConnection {
        guard.requireSameDatabase(fileName)
        return RecordingConnection(driver.open(fileName), recorder = log, schemas = schemas)
    }

    /** Checks every query that ran since the last [clear]. The app's database is not touched. */
    public fun analyze(): HealthReport = analyzer.analyze(log.snapshot(), schemas.current)

    /** Forgets every query that ran so far. */
    public fun clear() {
        log.clear()
    }
}
