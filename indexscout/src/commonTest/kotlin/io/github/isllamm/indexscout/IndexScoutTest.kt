package io.github.isllamm.indexscout

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.github.isllamm.indexscout.report.MissingIndex
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class IndexScoutTest {
    private val scout = IndexScout(BundledSQLiteDriver())

    @Test
    fun theMissingIndexOfTheDaoQueryIsFound() = runTest {
        withShop(scout) { shop -> shop.ordersOf(customerId = 1) }
        val finding = assertIs<MissingIndex>(scout.analyze().findings.single())
        val index = finding.fixes.single().indexes.single()
        assertEquals("SELECT * FROM orders WHERE customerId = ?", finding.sql)
        assertEquals("orders" to listOf("customerId"), index.table to index.columns)
    }

    @Test
    fun onlyTheDaoQueryIsChecked() = runTest {
        withShop(scout) { shop -> shop.ordersOf(customerId = 1) }
        assertEquals(1, scout.analyze().checkedQueries)
    }

    @Test
    fun everyRunOfTheDaoQueryIsCounted() = runTest {
        withShop(scout) { shop -> repeat(50) { shop.ordersOf(customerId = 1) } }
        assertEquals(50, scout.analyze().findings.single().runs)
    }

    @Test
    fun listsFlowsAndUpdatesAreRecordedOnce() = runTest {
        withShop(scout) { shop ->
            shop.insertOrders(listOf(Order(id = 1, customerId = 1, status = "open", total = 5.0)))
            shop.ordersOfAny(listOf(1))
            shop.ordersOfAny(listOf(1, 2, 3))
            shop.watchOrdersOf(customerId = 1).first()
            shop.setStatus(customerId = 1, status = "paid")
        }
        val runs = scout.analyze().findings.associate { it.sql to it.runs }
        val expected = mapOf(
            "SELECT * FROM orders WHERE customerId IN (?)" to 2,
            "SELECT * FROM orders WHERE customerId = ?" to 1,
            "UPDATE orders SET status = ? WHERE customerId = ?" to 1,
        )
        assertEquals(expected, runs)
    }

    @Test
    fun resultsAreTheSameWithAndWithoutTheScout() = runTest {
        suspend fun useOf(shop: ShopDao): List<Any> {
            shop.insertCustomers(listOf(Customer(id = 1, name = "A"), Customer(id = 2, name = "B")))
            shop.insertOrders(List(6) { Order(id = it + 1L, customerId = it % 2 + 1L, status = "open", total = 10.0) })
            return listOf(
                shop.setStatus(customerId = 2, status = "paid"),
                shop.ordersOf(customerId = 1),
                shop.ordersOfAny(listOf(1, 2)),
                shop.customers(limit = 1),
                shop.watchOrdersOf(customerId = 2).first(),
            )
        }
        assertEquals(withShop(BundledSQLiteDriver()) { useOf(it) }, withShop(scout) { useOf(it) })
    }

    @Test
    fun defaultMembersReachTheRealDriver() {
        val scout = IndexScout(PooledDriver)
        assertTrue(scout.hasConnectionPool)
        assertTrue(scout.open("app.db").inTransaction())
    }

    @Test
    fun aSecondDatabaseIsRefused() {
        val scout = IndexScout(PooledDriver)
        repeat(2) { scout.open("shop.db") }
        val error = assertFailsWith<IllegalArgumentException> { scout.open("music.db") }
        assertContains(error.message.orEmpty(), "one IndexScout per database")
    }

    @Test
    fun theAnalysisDriverOpensTheCopy() {
        val scout = IndexScout(PooledDriver, analysisDriver = BundledSQLiteDriver())
        assertEquals(0, scout.analyze().checkedQueries)
    }
}

/** Overrides the two members that have a default body in the SQLite interfaces. It cannot run SQL. */
private object PooledDriver : SQLiteDriver {
    override val hasConnectionPool: Boolean = true

    override fun open(fileName: String): SQLiteConnection = object : SQLiteConnection {
        override fun inTransaction(): Boolean = true
        override fun prepare(sql: String): SQLiteStatement = error("This driver cannot run SQL")
        override fun close() = Unit
    }
}
