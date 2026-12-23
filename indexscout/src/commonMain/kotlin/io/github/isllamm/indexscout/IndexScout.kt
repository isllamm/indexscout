package io.github.isllamm.indexscout

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import io.github.isllamm.indexscout.recording.RecordingConnection

/** A [SQLiteDriver] that remembers every statement that ran. */
public class IndexScout(private val driver: SQLiteDriver) : SQLiteDriver by driver {
    private val seen = mutableListOf<String>()

    /** The SQL text of every run so far. A query that ran twice is here twice. */
    public val queries: List<String> get() = seen

    override fun open(fileName: String): SQLiteConnection =
        RecordingConnection(driver.open(fileName), onRun = { sql -> seen += sql })
}
