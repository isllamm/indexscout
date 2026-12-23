package io.github.isllamm.indexscout

import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals

class FileDatabaseTest {
    /** With a file, Room reads on several connections. In memory it has only one. */
    @Test
    fun parallelReadsOnSeveralConnectionsAreAllCounted() = runTest {
        val scout = IndexScout(BundledSQLiteDriver())
        readOrdersInParallel(scout, times = 400)
        assertEquals(400, scout.analyze().findings.single().runs)
    }
}

/** Runs the same query on several threads at once, on a database in a file. */
suspend fun readOrdersInParallel(driver: SQLiteDriver, times: Int) = withTempFolder { folder ->
    fileDatabase<ShopDatabase>("$folder/shop.db").use(driver) { db ->
        withContext(Dispatchers.Default) {
            repeat(times) { launch { db.shop().ordersOf(customerId = it + 1L) } }
        }
    }
}
