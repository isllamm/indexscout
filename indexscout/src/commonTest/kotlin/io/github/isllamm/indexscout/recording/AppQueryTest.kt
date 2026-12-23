package io.github.isllamm.indexscout.recording

import kotlin.test.Test
import kotlin.test.assertEquals

class AppQueryTest {
    @Test
    fun appQueriesAreRecorded() {
        val queries = listOf(
            "SELECT * FROM orders",
            "  \n select 1",
            "WITH mine AS (SELECT 1) SELECT * FROM mine",
            "UPDATE orders SET total = 1",
            "DELETE FROM orders",
            "SELECT * FROM room_booking",
            "-- newest first\nSELECT * FROM orders",
            "/* home */ /* screen */ SELECT * FROM orders",
        )
        assertEquals(emptyList(), queries.filterNot(::isAppQuery))
    }

    @Test
    fun roomAndSetupStatementsAreNot() {
        val statements = listOf(
            "PRAGMA user_version",
            "BEGIN IMMEDIATE TRANSACTION",
            "INSERT INTO orders VALUES (1)",
            "CREATE TABLE a(b)",
            "SELECT count(*) FROM sqlite_master WHERE name != 'android_metadata'",
            "SELECT identity_hash FROM room_master_table WHERE id = 42",
            "SELECT * FROM room_table_modification_log WHERE invalidated = 1",
            "SELECT changes()",
            "SELECT last_insert_rowid()",
            "-- SELECT\nPRAGMA user_version",
            "/* SELECT",
            "",
        )
        assertEquals(emptyList(), statements.filter(::isAppQuery))
    }

    @Test
    fun listsOfAnySizeHaveTheSameText() {
        val texts = listOf("IN (?)", "IN (?,?,?)", "in ( ?, ? )")
            .map { list -> withOnePlaceholderPerList("SELECT * FROM orders WHERE id $list AND status = ?") }
        assertEquals(setOf("SELECT * FROM orders WHERE id IN (?) AND status = ?"), texts.toSet())
    }
}
