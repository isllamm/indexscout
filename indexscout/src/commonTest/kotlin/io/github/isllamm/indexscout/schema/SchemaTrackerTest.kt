package io.github.isllamm.indexscout.schema

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class SchemaTrackerTest {
    private val connection = BundledSQLiteDriver().open(":memory:")
    private val tracker = SchemaTracker()

    @AfterTest
    fun close() = connection.close()

    @Test
    fun theSchemaIsReadAgainOnlyWhenItChanges() {
        connection.execSQL("CREATE TABLE orders(customerId INTEGER)")
        tracker.refresh(connection)
        val first = tracker.current

        connection.execSQL("INSERT INTO orders VALUES (1)")
        tracker.refresh(connection)
        assertSame(first, tracker.current)

        connection.execSQL("CREATE INDEX orders_customer ON orders(customerId)")
        tracker.refresh(connection)
        assertEquals(listOf("orders", "orders_customer"), tracker.current.objects.map { it.name })
    }
}
