package io.github.isllamm.indexscout

import androidx.room3.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.github.isllamm.indexscout.analysis.IndexTrial
import io.github.isllamm.indexscout.analysis.candidateColumns
import io.github.isllamm.indexscout.recording.RecordedQuery
import io.github.isllamm.indexscout.schema.Column
import io.github.isllamm.indexscout.schema.SchemaCopyFactory
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class IndexScoutTest {
    private val scout = IndexScout(BundledSQLiteDriver())

    @Test
    fun recordsTheDaoQueryAndNothingElse() = runTest {
        withShop(scout) { shop -> shop.ordersOf(customerId = 1) }
        assertEquals(
            listOf(RecordedQuery("SELECT * FROM orders WHERE customerId = ?", runs = 1)),
            scout.recordedQueries,
        )
    }

    @Test
    fun countsEveryRunOfTheDaoQuery() = runTest {
        withShop(scout) { shop -> repeat(50) { shop.ordersOf(customerId = 1) } }
        assertEquals(50, scout.recordedQueries.single().runs)
    }

    @Test
    fun remembersTheSchemaOfTheDatabase() = runTest {
        withShop(scout) { shop -> shop.ordersOf(customerId = 1) }
        assertTrue(scout.currentSchema.objects.map { it.name }.containsAll(listOf("customer", "orders")))
    }

    @Test
    fun findsTheMissingIndexOfTheDaoQuery() = runTest {
        withShop(scout) { shop -> shop.ordersOf(customerId = 1) }
        val sql = scout.recordedQueries.single().sql
        val fixes = SchemaCopyFactory(BundledSQLiteDriver()).create(scout.currentSchema).use { copy ->
            IndexTrial(sql, copy).fixesFor(candidateColumns(sql, copy))
        }
        assertEquals(listOf(listOf(Column("orders", "customerId"))), fixes.map { it.columns })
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
