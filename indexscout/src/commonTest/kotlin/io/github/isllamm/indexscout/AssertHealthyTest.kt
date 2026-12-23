package io.github.isllamm.indexscout

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AssertHealthyTest {
    private val scout = IndexScout(BundledSQLiteDriver())

    @Test
    fun failsWithAReadableReportWhenAnIndexIsMissing() = runTest {
        withShop(scout) { shop ->
            val error = assertFailsWith<AssertionError> { scout.assertHealthy { shop.ordersOf(customerId = 1) } }
            assertContains(error.message.orEmpty(), "Index(\"customerId\") on the \"orders\" entity")
        }
    }

    @Test
    fun passesAndReturnsTheResultWhenTheIndexExists() = runTest {
        val db = Room.inMemoryDatabaseBuilder<IndexedShopDatabase>().setDriver(scout).build()
        try {
            assertEquals(emptyList(), scout.assertHealthy { db.shop().ordersOf(customerId = 1) })
        } finally {
            db.close()
        }
    }

    @Test
    fun onlyQueriesInsideTheBlockAreChecked() = runTest {
        withShop(scout) { shop ->
            shop.ordersOf(customerId = 1)
            scout.assertHealthy { shop.customers(limit = 10) }
        }
    }

    @Test
    fun failsWhenNothingWasRecorded() {
        val error = assertFailsWith<AssertionError> { scout.assertHealthy { } }
        assertContains(error.message.orEmpty(), "setDriver()")
    }
}
