package io.github.isllamm.indexscout

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Proves that Room, its code generator and the bundled driver work on every tested platform. */
class SetupTest {
    @Test
    fun daoQueryRunsOnTheBundledDriver() = runTest {
        val db = Room.inMemoryDatabaseBuilder<ShopDatabase>()
            .setDriver(BundledSQLiteDriver())
            .build()
        try {
            val shop = db.shop()
            shop.insertCustomers(listOf(Customer(1, "A"), Customer(2, "B")))
            shop.insertOrders(List(6) { Order(id = it + 1L, customerId = it % 2 + 1L, status = "open", total = 10.0) })

            assertEquals(listOf(1L, 3L, 5L), shop.ordersOf(customerId = 1).map { it.id })
        } finally {
            db.close()
        }
    }
}
