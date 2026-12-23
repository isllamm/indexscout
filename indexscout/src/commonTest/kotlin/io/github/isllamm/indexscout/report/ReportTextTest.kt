package io.github.isllamm.indexscout.report

import kotlin.test.Test
import kotlin.test.assertEquals

class ReportTextTest {
    private fun fix(newPlan: String, vararg indexes: SuggestedIndex) = IndexFix(indexes.toList(), listOf(newPlan))

    private fun textOf(sql: String, vararg fixes: IndexFix): String {
        val finding = MissingIndex(sql, runs = 3, currentPlan = listOf("SCAN orders"), fixes = fixes.toList())
        return HealthReport(listOf(finding), skippedQueries = emptyList(), checkedQueries = 2).toString()
    }

    private val customerId = SuggestedIndex("orders", listOf("customerId"))
    private val status = SuggestedIndex("orders", listOf("status"))

    @Test
    fun oneMissingIndexIsExplainedInRoomsWords() {
        val expected = """
            IndexScout report
            Queries checked: 2. Missing an index: 1.

            SELECT * FROM orders WHERE customerId = ?
              runs: 3
              now:  SCAN orders
              fix:  Index("customerId") on the "orders" entity
              then: SEARCH orders USING INDEX a (customerId=?)
        """.trimIndent()
        val sql = "\n  SELECT * FROM orders\n  WHERE customerId = ?\n"
        assertEquals(expected, textOf(sql, fix("SEARCH orders USING INDEX a (customerId=?)", customerId)))
    }

    @Test
    fun choicesStartWithOr() {
        val expected = """
            IndexScout report
            Queries checked: 2. Missing an index: 1.

            SELECT 1
              runs: 3
              now:  SCAN orders
              fix:  Index("customerId") on the "orders" entity
              then: plan a
              or:   Index("status") on the "orders" entity
              then: plan b
        """.trimIndent()
        assertEquals(expected, textOf("SELECT 1", fix("plan a", customerId), fix("plan b", status)))
    }

    @Test
    fun indexesThatBelongTogetherAreJoinedWithAnd() {
        val expected = """
            IndexScout report
            Queries checked: 2. Missing an index: 1.

            SELECT 1
              runs: 3
              now:  SCAN orders
              fix:  Index("customerId") on the "orders" entity and Index("status") on the "orders" entity
              then: plan a
        """.trimIndent()
        assertEquals(expected, textOf("SELECT 1", fix("plan a", customerId, status)))
    }

    @Test
    fun skippedQueriesAreListedAtTheEnd() {
        val expected = """
            IndexScout report
            Queries checked: 0. Missing an index: 0.

            Not checked:
              SELECT * FROM old (no such table: old)
        """.trimIndent()
        val skipped = listOf(SkippedQuery("SELECT * FROM old", reason = "no such table: old"))
        assertEquals(expected, HealthReport(emptyList(), skipped, checkedQueries = 0).toString())
    }
}
