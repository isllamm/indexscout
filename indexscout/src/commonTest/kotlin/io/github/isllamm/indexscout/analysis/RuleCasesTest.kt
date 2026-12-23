package io.github.isllamm.indexscout.analysis

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import io.github.isllamm.indexscout.recording.RecordedQuery
import io.github.isllamm.indexscout.report.IndexFix
import io.github.isllamm.indexscout.report.MissingIndex
import io.github.isllamm.indexscout.report.SuggestedIndex
import io.github.isllamm.indexscout.schema.SchemaCopyFactory
import io.github.isllamm.indexscout.schema.readSchema
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class RuleCasesTest {
    private val driver = BundledSQLiteDriver()
    private val app = driver.open(":memory:").also { database -> ruleCasesSchema.forEach { database.execSQL(it) } }

    @AfterTest
    fun close() = app.close()

    @Test
    fun everyRuleCase() {
        val wrong = ruleCases.mapNotNull { case ->
            val actual = fixesFor(case.sql).joinToString(" or ") { fix ->
                fix.indexes.joinToString(" and ") { "${it.table}(${it.columns.single()})" }
            }
            "${case.name}: expected <${case.expected}> but was <$actual>".takeIf { actual != case.expected }
        }
        assertEquals(emptyList(), wrong)
    }

    @Test
    fun followingTheAdviceEndsTheReport() {
        val stillReported = ruleCases.filter { case ->
            fixesFor(case.sql).any { fix -> fixesAfterAdding(fix.indexes, case.sql).isNotEmpty() }
        }
        assertEquals(emptyList(), stillReported.map { it.name })
    }

    private fun fixesAfterAdding(indexes: List<SuggestedIndex>, sql: String): List<IndexFix> {
        val names = indexes.map { "advice_${it.table}_${it.columns.single()}" }
        indexes.zip(names).forEach { (index, name) ->
            app.execSQL("CREATE INDEX $name ON ${index.table}(${index.columns.single()})")
        }
        return fixesFor(sql).also { names.forEach { app.execSQL("DROP INDEX $it") } }
    }

    private fun fixesFor(sql: String): List<IndexFix> = SchemaCopyFactory(driver).create(app.readSchema()).use { copy ->
        val findings = MissingIndexCheck(ignoredTables = emptySet()).inspect(RecordedQuery(sql, runs = 1), copy)
        findings.filterIsInstance<MissingIndex>().flatMap { it.fixes }
    }
}
