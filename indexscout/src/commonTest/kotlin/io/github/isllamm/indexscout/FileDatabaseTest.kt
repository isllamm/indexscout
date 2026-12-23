package io.github.isllamm.indexscout

import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals

/** Opens a shop database in a new file on [driver], and deletes the file after [block]. */
expect suspend fun withShopFile(driver: SQLiteDriver, block: suspend (ShopDao) -> Unit)

class FileDatabaseTest {
    /** With a file, Room reads on several connections. In memory it has only one. */
    @Test
    fun parallelReadsOnSeveralConnectionsAreAllCounted() = runTest {
        val scout = IndexScout(BundledSQLiteDriver())
        withShopFile(scout) { shop ->
            withContext(Dispatchers.Default) { repeat(400) { launch { shop.ordersOf(customerId = it + 1L) } } }
        }
        assertEquals(400, scout.analyze().findings.single().runs)
    }
}
