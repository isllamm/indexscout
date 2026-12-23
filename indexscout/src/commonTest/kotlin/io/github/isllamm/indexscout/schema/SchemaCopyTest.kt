package io.github.isllamm.indexscout.schema

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteException
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class SchemaCopyTest {
    private val driver = WatchedDriver()
    private val app = driver.open(":memory:")

    @AfterTest
    fun close() = app.close()

    private fun schemaOf(vararg statements: String): DatabaseSchema {
        statements.forEach { app.execSQL(it) }
        return app.readSchema()
    }

    @Test
    fun theCopyHasEveryObjectAndNoRows() {
        val schema = schemaOf(
            "CREATE TABLE note(id INTEGER PRIMARY KEY AUTOINCREMENT, body TEXT)",
            "CREATE VIRTUAL TABLE note_fts USING fts4(body, content=note)",
            "CREATE INDEX note_body ON note(body)",
            "CREATE VIEW long_note AS SELECT * FROM note WHERE length(body) > 100",
            "CREATE TRIGGER note_added AFTER INSERT ON note BEGIN DELETE FROM note WHERE id = 0; END",
            "INSERT INTO note(body) VALUES ('hello')",
        )
        SchemaCopyFactory(driver).create(schema).use {
            val copy = driver.lastOpened
            assertEquals(schema.objects.toSet(), copy.readSchema().objects.toSet())
            assertEquals(0, copy.query("SELECT COUNT(*) FROM note") { getLong(0) }.single())
        }
    }

    @Test
    fun aQueryIsPlannedWithoutRunning() {
        val schema = schemaOf("CREATE TABLE orders(id INTEGER PRIMARY KEY, customerId INTEGER)")
        SchemaCopyFactory(driver).create(schema).use { copy ->
            assertEquals(listOf("SCAN orders"), copy.planOf("SELECT * FROM orders WHERE customerId = ?"))
        }
    }

    @Test
    fun trialIndexesNeverStayBehind() {
        val schema = schemaOf("CREATE TABLE orders(id INTEGER PRIMARY KEY, customerId INTEGER, status TEXT)")
        val sql = "SELECT * FROM orders WHERE customerId = ?"
        val customerId = Column("orders", "customerId")
        SchemaCopyFactory(driver).create(schema).use { copy ->
            assertEquals(
                listOf("SEARCH orders USING INDEX indexscout_orders.customerId (customerId=?)"),
                copy.planOf(sql, indexed = listOf(customerId)),
            )
            assertFailsWith<SQLiteException> { copy.planOf(sql, indexed = listOf(customerId, Column("missing", "id"))) }
            assertFailsWith<SQLiteException> { copy.planOf("SELECT * FROM missing", indexed = listOf(customerId)) }
            assertEquals(listOf("SCAN orders"), copy.planOf(sql))
        }
    }

    @Test
    fun trialIndexNamesNeverClash() {
        val schema = schemaOf(
            "CREATE TABLE \"order\"(id INTEGER PRIMARY KEY, item_id INTEGER)",
            "CREATE TABLE order_item(id INTEGER PRIMARY KEY, sku TEXT)",
        )
        SchemaCopyFactory(driver).create(schema).use { copy ->
            val columns = listOf(Column("order", "item_id"), Column("order_item", "id"))
            assertTrue(copy.planOf("SELECT 1", indexed = columns).isNotEmpty())
        }
    }

    @Test
    fun theFirstPrimaryKeyColumnNeedsNoIndex() {
        val schema = schemaOf(
            "CREATE TABLE song(id INTEGER PRIMARY KEY, title TEXT)",
            "CREATE TABLE playlist_song(playlistId INTEGER, songId INTEGER, PRIMARY KEY(playlistId, songId))",
        )
        SchemaCopyFactory(driver).create(schema).use { copy ->
            assertEquals(listOf(Column("song", "title"), Column("playlist_song", "songId")), copy.indexableColumns)
        }
    }

    @Test
    fun anObjectThatCannotBeCreatedIsLeftOut() {
        val broken = SchemaObject(SchemaObjectType.TABLE, name = "broken", createSql = "CREATE TABLE broken(")
        val schema = schemaOf("CREATE TABLE orders(id INTEGER PRIMARY KEY)")
        SchemaCopyFactory(driver).create(schema.copy(objects = schema.objects + broken)).use { copy ->
            assertEquals(listOf("SCAN orders"), copy.planOf("SELECT * FROM orders"))
            assertFailsWith<SQLiteException> { copy.planOf("SELECT * FROM broken") }
        }
    }

    @Test
    fun aDriverWithoutQueryPlansIsRefused() {
        val driver = NoExplainDriver()
        val error = assertFailsWith<IllegalStateException> { SchemaCopyFactory(driver).create(DatabaseSchema.EMPTY) }
        assertContains(error.message.orEmpty(), "analysisDriver")
        assertTrue(driver.isClosed)
    }
}

/** Keeps the last connection, so a test can look inside the copy. */
private class WatchedDriver(private val driver: SQLiteDriver = BundledSQLiteDriver()) : SQLiteDriver by driver {
    lateinit var lastOpened: SQLiteConnection
        private set

    override fun open(fileName: String): SQLiteConnection = driver.open(fileName).also { lastOpened = it }
}

/** Acts like `AndroidSQLiteDriver`: a statement that starts with EXPLAIN gives no rows. */
private class NoExplainDriver(private val driver: SQLiteDriver = BundledSQLiteDriver()) : SQLiteDriver by driver {
    var isClosed = false
        private set

    override fun open(fileName: String): SQLiteConnection {
        val connection = driver.open(fileName)
        return object : SQLiteConnection by connection {
            override fun prepare(sql: String): SQLiteStatement =
                connection.prepare(if (sql.startsWith("EXPLAIN")) "SELECT 1 WHERE 0" else sql)

            override fun close() {
                isClosed = true
                connection.close()
            }
        }
    }
}
