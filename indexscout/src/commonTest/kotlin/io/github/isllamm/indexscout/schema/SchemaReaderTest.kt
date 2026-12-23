package io.github.isllamm.indexscout.schema

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SchemaReaderTest {
    private val connection = BundledSQLiteDriver().open(":memory:")

    @AfterTest
    fun close() = connection.close()

    @Test
    fun everyKindOfObjectIsReadExceptSqlitesOwn() {
        listOf(
            "CREATE TABLE note(id INTEGER PRIMARY KEY AUTOINCREMENT, body TEXT UNIQUE)",
            "CREATE VIRTUAL TABLE note_fts USING fts4(body, content=note)",
            "CREATE INDEX note_body ON note(body)",
            "CREATE VIEW long_note AS SELECT * FROM note WHERE length(body) > 100",
            "CREATE TRIGGER note_added AFTER INSERT ON note BEGIN DELETE FROM note WHERE id = 0; END",
        ).forEach { connection.execSQL(it) }

        val types = connection.readSchema().objects.associate { it.name to it.type }

        val expected = mapOf(
            "note" to SchemaObjectType.TABLE,
            "note_fts" to SchemaObjectType.VIRTUAL_TABLE,
            "note_body" to SchemaObjectType.INDEX,
            "long_note" to SchemaObjectType.VIEW,
            "note_added" to SchemaObjectType.TRIGGER,
        )
        assertEquals(expected, types.filterKeys { !it.startsWith("note_fts_") })
    }
}
