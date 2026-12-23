package io.github.isllamm.indexscout.analysis

import kotlin.test.Test
import kotlin.test.assertEquals

class PlanCostTest {
    @Test
    fun everyKindOfSlowStepIsCounted() {
        val slowSteps = listOf(
            "SCAN orders",
            "SCAN orders USING COVERING INDEX orders_status",
            "SEARCH orders",
            "USE TEMP B-TREE FOR ORDER BY",
            "SEARCH o USING AUTOMATIC COVERING INDEX (customerId=?)",
        )
        assertEquals(slowSteps.size, countSlowSteps(slowSteps))
    }

    @Test
    fun fastStepsAreNotCounted() {
        val fastSteps = listOf(
            "SEARCH orders USING INDEX orders_customerId (customerId=?)",
            "SEARCH BARCODE_SCAN USING INTEGER PRIMARY KEY (rowid=?)",
            "SCALAR SUBQUERY 1",
        )
        assertEquals(0, countSlowSteps(fastSteps))
    }

    @Test
    fun olderPlanTextIsUnderstood() {
        assertEquals(1, countSlowSteps(listOf("SCAN TABLE orders")))
        assertEquals(1, countSlowSteps(listOf("SEARCH TABLE orders")))
        assertEquals(0, countSlowSteps(listOf("SEARCH TABLE orders USING INDEX orders_customerId (customerId=?)")))
    }
}
