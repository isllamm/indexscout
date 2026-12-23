package io.github.isllamm.indexscout.recording

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.github.isllamm.indexscout.schema.SchemaTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals

class RecordingConnectionTest {
    private val log = QueryLog()
    private val schemas = SchemaTracker()

    /** Room does the same with a file database: every reader has its own connection. */
    @Test
    fun severalConnectionsCanRecordAtTheSameTime() = runTest {
        withContext(Dispatchers.Default) {
            repeat(8) { launch { readOnANewConnection(times = 200) } }
        }
        assertEquals(listOf(RecordedQuery("SELECT 1 WHERE 1 IN (?)", runs = 1_600)), log.snapshot())
    }

    private fun readOnANewConnection(times: Int) {
        val database = BundledSQLiteDriver().open(":memory:")
        RecordingConnection(database, recorder = log, schemas = schemas).use { connection ->
            repeat(times) { connection.prepare("SELECT 1 WHERE 1 IN (?,?)").use { it.step() } }
        }
    }
}
