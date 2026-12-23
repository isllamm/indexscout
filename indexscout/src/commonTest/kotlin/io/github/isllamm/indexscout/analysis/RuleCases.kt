package io.github.isllamm.indexscout.analysis

/**
 * One query and the new indexes that it needs. `docs/detection_rules.py` has the same cases.
 *
 * @param expected `or` separates equally good choices, `and` joins indexes that are needed together.
 *   Empty means that there is nothing to report.
 */
class RuleCase(val name: String, val sql: String, val expected: String = "")

val ruleCasesSchema = listOf(
    "CREATE TABLE customer(id INTEGER PRIMARY KEY, name TEXT, city TEXT)",
    "CREATE TABLE orders(id INTEGER PRIMARY KEY AUTOINCREMENT, customer_id INTEGER, status " +
        "TEXT, total REAL, updated_at INTEGER)",
    "CREATE TABLE item(id INTEGER PRIMARY KEY, order_id INTEGER, sku TEXT)",
    "CREATE TABLE playlist_song(playlist_id INTEGER, song_id INTEGER, PRIMARY KEY(playlist_id, song_id))",
    "CREATE TABLE BARCODE_SCAN(id INTEGER PRIMARY KEY, code TEXT)",
    "CREATE TABLE note(id INTEGER PRIMARY KEY, body TEXT)",
    "CREATE VIRTUAL TABLE note_fts USING fts4(body, content=note)",
    "CREATE VIEW open_orders AS SELECT * FROM orders WHERE status = 'open'",
    "CREATE VIEW open_big_orders AS SELECT * FROM open_orders WHERE total > 100",
    "CREATE INDEX item_sku ON item(sku)",
)

val ruleCases = listOf(
    RuleCase("list with LIMIT", "SELECT * FROM customer LIMIT 50"),
    RuleCase("count all", "SELECT COUNT(*) FROM orders"),
    RuleCase("by primary key", "SELECT * FROM orders WHERE id = ?"),
    RuleCase("foreign key", "SELECT * FROM orders WHERE customer_id = ?", "orders(customer_id)"),
    RuleCase("IN list", "SELECT * FROM orders WHERE customer_id IN (?)", "orders(customer_id)"),
    RuleCase(
        "two filters",
        "SELECT * FROM orders WHERE customer_id = ? AND status = ?",
        "orders(customer_id) or orders(status)",
    ),
    RuleCase("sort", "SELECT * FROM orders ORDER BY total DESC LIMIT 20", "orders(total)"),
    RuleCase(
        "join, alias",
        "SELECT * FROM customer c JOIN orders o ON o.customer_id = c.id WHERE c.id = ?",
        "orders(customer_id)",
    ),
    RuleCase(
        "join, automatic index",
        "SELECT * FROM customer c LEFT JOIN orders o ON o.customer_id = c.id",
        "orders(customer_id)",
    ),
    RuleCase("update", "UPDATE orders SET total = ? WHERE status = ?", "orders(status)"),
    RuleCase("delete", "DELETE FROM item WHERE order_id = ?", "item(order_id)"),
    RuleCase("contains search", "SELECT * FROM customer WHERE name LIKE '%x%'"),
    RuleCase("function on column", "SELECT * FROM customer WHERE lower(name) = ?"),
    RuleCase(
        "OR on two columns",
        "SELECT * FROM orders WHERE customer_id = ? OR status = ?",
        "orders(customer_id) and orders(status)",
    ),
    RuleCase(
        "three tables",
        "SELECT * FROM customer c JOIN orders o ON o.customer_id = c.id JOIN item i ON i.order_id " +
            "= o.id WHERE c.id = ?",
        "orders(customer_id) and item(order_id)",
    ),
    RuleCase("junction table", "SELECT * FROM playlist_song WHERE song_id = ?", "playlist_song(song_id)"),
    RuleCase("newest value", "SELECT MAX(updated_at) FROM orders", "orders(updated_at)"),
    RuleCase("newest id", "SELECT MAX(id) FROM orders"),
    RuleCase("view", "SELECT * FROM open_orders WHERE customer_id = ?", "orders(customer_id) or orders(status)"),
    RuleCase(
        "view on a view",
        "SELECT * FROM open_big_orders WHERE customer_id = ?",
        "orders(customer_id) or orders(status) or orders(total)",
    ),
    RuleCase(
        "paging",
        "SELECT * FROM ( SELECT * FROM orders WHERE customer_id = ? ) LIMIT 20 OFFSET 40",
        "orders(customer_id)",
    ),
    RuleCase(
        "EXISTS",
        "SELECT * FROM customer c WHERE EXISTS (SELECT 1 FROM orders o WHERE o.customer_id = c.id)",
        "orders(customer_id)",
    ),
    RuleCase("group", "SELECT customer_id, COUNT(*) FROM orders GROUP BY customer_id", "orders(customer_id)"),
    RuleCase(
        "filter and sort",
        "SELECT * FROM orders WHERE customer_id = ? ORDER BY updated_at DESC",
        "orders(customer_id) or orders(updated_at)",
    ),
    RuleCase(
        "two subqueries",
        "SELECT (SELECT COUNT(*) FROM orders WHERE customer_id = c.id), (SELECT COUNT(*) FROM item " +
            "WHERE order_id = c.id) FROM customer c",
        "orders(customer_id) and item(order_id)",
    ),
    RuleCase(
        "UNION of two tables",
        "SELECT id FROM orders WHERE customer_id = ? UNION ALL SELECT id FROM item WHERE order_id = ?",
        "orders(customer_id) and item(order_id)",
    ),
    RuleCase("not equal", "SELECT * FROM orders WHERE status != ?"),
    RuleCase("index already there", "SELECT * FROM item WHERE sku = ?"),
    RuleCase("table named SCAN", "SELECT id FROM BARCODE_SCAN WHERE id = ?"),
    RuleCase("full text", "SELECT * FROM note_fts WHERE note_fts MATCH ?"),
)
