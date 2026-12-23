package io.github.isllamm.indexscout.recording

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.github.isllamm.indexscout.schema.SchemaTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals

class QueryLogTest {
    private val log = QueryLog()

    @Test
    fun countsRunsFromManyThreads() = runTest {
        withContext(Dispatchers.Default) {
            repeat(8) { launch { repeat(1_000) { log.recordRun("SELECT 1") } } }
        }
        assertEquals(listOf(RecordedQuery("SELECT 1", runs = 8_000)), log.snapshot())
    }

    @Test
    fun everyQueryHasItsOwnCount() {
        listOf("SELECT 1", "SELECT 2", "SELECT 1").forEach(log::recordRun)
        assertEquals(listOf(RecordedQuery("SELECT 1", runs = 2), RecordedQuery("SELECT 2", runs = 1)), log.snapshot())
    }

    @Test
    fun clearForgetsEverything() {
        log.recordRun("SELECT 1")
        log.clear()
        assertEquals(emptyList(), log.snapshot())
    }

    @Test
    fun aStatementPreparedBeforeClearIsStillCounted() {
        val database = BundledSQLiteDriver().open(":memory:")
        RecordingConnection(database, recorder = log, schemas = SchemaTracker()).use { connection ->
            connection.prepare("SELECT 1").use { statement ->
                statement.step()
                log.clear()
                statement.reset()
                statement.step()
            }
        }
        assertEquals(listOf(RecordedQuery("SELECT 1", runs = 1)), log.snapshot())
    }
}
