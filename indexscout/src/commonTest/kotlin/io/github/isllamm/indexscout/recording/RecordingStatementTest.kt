package io.github.isllamm.indexscout.recording

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class RecordingStatementTest {
    private val connection = BundledSQLiteDriver().open(":memory:")

    @AfterTest
    fun close() = connection.close()

    @Test
    fun aRunStartsAtTheFirstStepAndAfterReset() {
        var runs = 0
        RecordingStatement(connection.prepare("SELECT 1 UNION ALL SELECT 2")) { runs++ }.use { statement ->
            assertEquals(0, runs)

            repeat(3) { statement.step() } // Two rows, then the end.
            assertEquals(1, runs)

            statement.clearBindings()
            statement.reset()
            assertEquals(1, runs)

            statement.step()
            assertEquals(2, runs)
        }
    }
}
