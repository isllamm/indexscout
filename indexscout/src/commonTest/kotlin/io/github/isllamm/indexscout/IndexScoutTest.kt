package io.github.isllamm.indexscout

import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IndexScoutTest {
    private val scout = IndexScout(BundledSQLiteDriver())

    @Test
    fun seesTheDaoQuery() = runTest {
        withShop(scout) { shop -> shop.ordersOf(customerId = 1) }
        assertTrue(scout.recordedQueries.any { "FROM orders" in it.sql })
    }

    @Test
    fun countsEveryRunOfTheDaoQuery() = runTest {
        withShop(scout) { shop -> repeat(50) { shop.ordersOf(customerId = 1) } }
        assertEquals(50, scout.recordedQueries.single { "FROM orders" in it.sql }.runs)
    }

    @Test
    fun defaultMembersReachTheRealDriver() {
        val scout = IndexScout(PooledDriver)
        assertTrue(scout.hasConnectionPool)
        assertTrue(scout.open("app.db").inTransaction())
    }
}

/** Opens a new in-memory shop database on [driver] and closes it after [block]. */
private suspend fun <T> withShop(driver: SQLiteDriver, block: suspend (ShopDao) -> T): T {
    val db = Room.inMemoryDatabaseBuilder<ShopDatabase>().setDriver(driver).build()
    return try {
        block(db.shop())
    } finally {
        db.close()
    }
}

/** Overrides the two members that have a default body in the SQLite interfaces. */
private object PooledDriver : SQLiteDriver {
    override val hasConnectionPool: Boolean = true

    override fun open(fileName: String): SQLiteConnection = object : SQLiteConnection {
        override fun inTransaction(): Boolean = true
        override fun prepare(sql: String): SQLiteStatement = error("Not used in this test")
        override fun close() = Unit
    }
}
