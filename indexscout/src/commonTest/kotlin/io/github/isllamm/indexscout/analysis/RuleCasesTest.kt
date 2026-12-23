package io.github.isllamm.indexscout.analysis

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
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
                fix.columns.joinToString(" and ") { "${it.table}(${it.name})" }
            }
            "${case.name}: expected <${case.expected}> but was <$actual>".takeIf { actual != case.expected }
        }
        assertEquals(emptyList(), wrong)
    }

    private fun fixesFor(sql: String): List<TrialResult> =
        SchemaCopyFactory(driver).create(app.readSchema()).use { copy ->
            IndexTrial(sql, copy).fixesFor(candidateColumns(sql, copy))
        }
}
