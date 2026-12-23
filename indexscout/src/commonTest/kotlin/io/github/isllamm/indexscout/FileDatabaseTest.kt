package io.github.isllamm.indexscout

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
        withTempFolder { folder ->
            fileDatabase<ShopDatabase>("$folder/shop.db").use(scout) { db ->
                withContext(Dispatchers.Default) {
                    repeat(400) { launch { db.shop().ordersOf(customerId = it + 1L) } }
                }
            }
        }
        assertEquals(400, scout.analyze().findings.single().runs)
    }
}
