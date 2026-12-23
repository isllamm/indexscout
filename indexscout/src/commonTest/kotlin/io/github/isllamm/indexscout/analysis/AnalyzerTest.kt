package io.github.isllamm.indexscout.analysis

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.github.isllamm.indexscout.recording.RecordedQuery
import io.github.isllamm.indexscout.report.HealthReport
import io.github.isllamm.indexscout.schema.DatabaseSchema
import io.github.isllamm.indexscout.schema.SchemaCopyFactory
import io.github.isllamm.indexscout.schema.SchemaObject
import io.github.isllamm.indexscout.schema.SchemaObjectType
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class AnalyzerTest {
    private val orders = SchemaObject(SchemaObjectType.TABLE, "orders", "CREATE TABLE orders(customerId, status)")
    private val schema = DatabaseSchema(version = 1, objects = listOf(orders))

    private fun analyze(vararg queries: RecordedQuery, ignoredTables: Set<String> = emptySet()): HealthReport =
        Analyzer(SchemaCopyFactory(BundledSQLiteDriver()), checks = listOf(MissingIndexCheck(ignoredTables)))
            .analyze(queries.toList(), schema)

    @Test
    fun theQueryThatRanTheMostIsFirst() {
        val report = analyze(
            RecordedQuery("SELECT * FROM orders WHERE status = ?", runs = 2),
            RecordedQuery("SELECT * FROM orders WHERE customerId = ?", runs = 9),
        )
        assertEquals(listOf(9, 2), report.findings.map { it.runs })
    }

    @Test
    fun aQueryThatCannotBePlannedIsSkippedWithItsReason() {
        val report = analyze(
            RecordedQuery("SELECT * FROM missing", runs = 5),
            RecordedQuery("SELECT * FROM orders WHERE status = ?", runs = 1),
        )
        assertEquals(1, report.checkedQueries)
        assertEquals(1, report.findings.size)
        assertEquals("SELECT * FROM missing", report.skippedQueries.single().sql)
        assertContains(report.skippedQueries.single().reason, "no such table: missing")
    }

    @Test
    fun ignoredTablesAreNotReported() {
        val report = analyze(
            RecordedQuery("SELECT * FROM orders WHERE status = ?", runs = 1),
            ignoredTables = setOf("Orders"),
        )
        assertEquals(1, report.checkedQueries)
        assertEquals(emptyList(), report.findings)
    }
}
