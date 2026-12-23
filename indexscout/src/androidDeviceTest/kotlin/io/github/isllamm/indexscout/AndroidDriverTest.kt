package io.github.isllamm.indexscout

import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Android's own driver has its own connection pool, and it cannot return query plans. */
class AndroidDriverTest {
    private val scout = IndexScout(AndroidSQLiteDriver(), analysisDriver = BundledSQLiteDriver())

    @Test
    fun androidDriverWorksWithTheBundledDriverForAnalysis() = runTest {
        withShop(scout) { shop -> shop.ordersOf(customerId = 1) }
        assertEquals("SELECT * FROM orders WHERE customerId = ?", scout.analyze().findings.single().sql)
    }

    @Test
    fun parallelReadsOnTheAndroidDriverAreAllCounted() = runTest {
        readOrdersInParallel(scout, times = 400)
        assertEquals(400, scout.analyze().findings.single().runs)
    }

    @Test
    fun androidDriverAloneExplainsWhatToDo() = runTest {
        val scout = IndexScout(AndroidSQLiteDriver())
        withShop(scout) { shop -> shop.ordersOf(customerId = 1) }
        val error = assertFailsWith<IllegalStateException> { scout.analyze() }
        assertContains(error.message.orEmpty(), "analysisDriver = BundledSQLiteDriver()")
    }
}
