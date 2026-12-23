"""IndexScout detection rules: a runnable reference for the Kotlin tests.

1. Plan the query on an EMPTY copy of the schema and count the slow steps.
2. Try one new index per column that the query mentions. The first primary key column never needs one.
3. Try all of them together, and leave out what SQLite does not need.
4. Report what leaves the fewest slow steps. Several indexes win only if no single one is as good.

Only a better plan from SQLite itself counts as a fix. Run: python3 detection_rules.py
"""
import re
import sqlite3

SCHEMA = """
CREATE TABLE customer(id INTEGER PRIMARY KEY, name TEXT, city TEXT);
CREATE TABLE orders(id INTEGER PRIMARY KEY AUTOINCREMENT, customer_id INTEGER, status TEXT, total REAL, updated_at INTEGER);
CREATE TABLE item(id INTEGER PRIMARY KEY, order_id INTEGER, sku TEXT);
CREATE TABLE playlist_song(playlist_id INTEGER, song_id INTEGER, PRIMARY KEY(playlist_id, song_id));
CREATE TABLE BARCODE_SCAN(id INTEGER PRIMARY KEY, code TEXT);
CREATE TABLE note(id INTEGER PRIMARY KEY, body TEXT);
CREATE VIRTUAL TABLE note_fts USING fts4(body, content=note);
CREATE VIEW open_orders AS SELECT * FROM orders WHERE status = 'open';
CREATE VIEW open_big_orders AS SELECT * FROM open_orders WHERE total > 100;
CREATE INDEX item_sku ON item(sku);
"""

# name, query, expected fixes: "or" separates equally good choices, "and" joins indexes that are needed together
CASES = [
    ("list with LIMIT", "SELECT * FROM customer LIMIT 50", ""),
    ("count all", "SELECT COUNT(*) FROM orders", ""),
    ("by primary key", "SELECT * FROM orders WHERE id = ?", ""),
    ("foreign key", "SELECT * FROM orders WHERE customer_id = ?", "orders(customer_id)"),
    ("IN list", "SELECT * FROM orders WHERE customer_id IN (?)", "orders(customer_id)"),
    ("two filters", "SELECT * FROM orders WHERE customer_id = ? AND status = ?", "orders(customer_id) or orders(status)"),
    ("sort", "SELECT * FROM orders ORDER BY total DESC LIMIT 20", "orders(total)"),
    ("join, alias", "SELECT * FROM customer c JOIN orders o ON o.customer_id = c.id WHERE c.id = ?", "orders(customer_id)"),
    ("join, automatic index", "SELECT * FROM customer c LEFT JOIN orders o ON o.customer_id = c.id", "orders(customer_id)"),
    ("update", "UPDATE orders SET total = ? WHERE status = ?", "orders(status)"),
    ("delete", "DELETE FROM item WHERE order_id = ?", "item(order_id)"),
    ("contains search", "SELECT * FROM customer WHERE name LIKE '%x%'", ""),
    ("function on column", "SELECT * FROM customer WHERE lower(name) = ?", ""),
    ("OR on two columns", "SELECT * FROM orders WHERE customer_id = ? OR status = ?", "orders(customer_id) and orders(status)"),
    ("three tables", "SELECT * FROM customer c JOIN orders o ON o.customer_id = c.id JOIN item i ON i.order_id = o.id WHERE c.id = ?", "orders(customer_id) and item(order_id)"),
    ("junction table", "SELECT * FROM playlist_song WHERE song_id = ?", "playlist_song(song_id)"),
    ("newest value", "SELECT MAX(updated_at) FROM orders", "orders(updated_at)"),
    ("newest id", "SELECT MAX(id) FROM orders", ""),
    ("view", "SELECT * FROM open_orders WHERE customer_id = ?", "orders(customer_id) or orders(status)"),
    ("view on a view", "SELECT * FROM open_big_orders WHERE customer_id = ?", "orders(customer_id) or orders(status) or orders(total)"),
    ("paging", "SELECT * FROM ( SELECT * FROM orders WHERE customer_id = ? ) LIMIT 20 OFFSET 40", "orders(customer_id)"),
    ("EXISTS", "SELECT * FROM customer c WHERE EXISTS (SELECT 1 FROM orders o WHERE o.customer_id = c.id)", "orders(customer_id)"),
    ("group", "SELECT customer_id, COUNT(*) FROM orders GROUP BY customer_id", "orders(customer_id)"),
    ("filter and sort", "SELECT * FROM orders WHERE customer_id = ? ORDER BY updated_at DESC", "orders(customer_id) or orders(updated_at)"),
    ("two subqueries", "SELECT (SELECT COUNT(*) FROM orders WHERE customer_id = c.id), (SELECT COUNT(*) FROM item WHERE order_id = c.id) FROM customer c", "orders(customer_id) and item(order_id)"),
    ("UNION of two tables", "SELECT id FROM orders WHERE customer_id = ? UNION ALL SELECT id FROM item WHERE order_id = ?", "orders(customer_id) and item(order_id)"),
    ("not equal", "SELECT * FROM orders WHERE status != ?", ""),
    ("index already there", "SELECT * FROM item WHERE sku = ?", ""),
    ("table named SCAN", "SELECT id FROM BARCODE_SCAN WHERE id = ?", ""),
    ("full text", "SELECT * FROM note_fts WHERE note_fts MATCH ?", ""),
]

COPY_ORDER = {"table": 1, "index": 2, "view": 3, "trigger": 4}


def is_virtual(sql):
    return sql.upper().startswith("CREATE VIRTUAL TABLE")


def read_schema(db):
    rows = db.execute("SELECT type, name, sql FROM sqlite_master WHERE sql IS NOT NULL")
    return [row for row in rows if not row[1].startswith("sqlite_")]


def empty_copy(schema):
    """Virtual tables first: they create some of their own tables."""
    copy = sqlite3.connect(":memory:")
    for kind, name, sql in sorted(schema, key=lambda row: 0 if is_virtual(row[2]) else COPY_ORDER[row[0]]):
        if not copy.execute("SELECT 1 FROM sqlite_master WHERE name = ?", (name,)).fetchone():
            copy.execute(sql)
    return copy


def is_slow(step):
    reads_everything = step.startswith("SCAN ") or (step.startswith("SEARCH ") and " USING " not in step)
    return reads_everything or "TEMP B-TREE" in step or " USING AUTOMATIC " in step


def words_in(sql):
    return set(re.findall(r"\w+", sql.lower()))


class IndexTrial:
    def __init__(self, schema):
        self.schema = schema
        self.views = {name.lower(): sql for kind, name, sql in schema if kind == "view"}
        tables = [name for kind, name, sql in schema if kind == "table" and not is_virtual(sql)]
        copy = empty_copy(schema)
        columns = [(table, row) for table in tables for row in copy.execute(f'PRAGMA table_info("{table}")')]
        self.columns = [(table, row[1]) for table, row in columns if row[5] != 1]  # row[5]: position in the primary key

    def slow_steps(self, sql, indexed=()):
        """A new copy every time: Python can reuse an old plan after DROP INDEX."""
        copy = empty_copy(self.schema)
        for number, (table, column) in enumerate(indexed):
            copy.execute(f'CREATE INDEX trial_{number} ON "{table}"("{column}")')
        plan = copy.execute("EXPLAIN QUERY PLAN " + sql, (None,) * sql.count("?")).fetchall()
        return sum(is_slow(row[3]) for row in plan)

    def candidates(self, sql):
        """Columns that the query mentions together with their table. A view adds the words of its own SQL."""
        words, size = words_in(sql), 0
        while len(words) != size:
            size = len(words)
            for view, view_sql in self.views.items():
                if view in words:
                    words |= words_in(view_sql)
        return [(table, column) for table, column in self.columns if table.lower() in words and column.lower() in words]

    def fixes(self, sql):
        """Each fix is a list of columns. All the fixes are equally good, so one of them is enough."""
        today, candidates = self.slow_steps(sql), self.candidates(sql)
        single = [(self.slow_steps(sql, [column]), [column]) for column in candidates]
        together = self.without_unneeded(sql, candidates)
        fewest = min([today] + [steps for steps, _ in single])
        if self.slow_steps(sql, together) < fewest:
            return [together]
        return [columns for steps, columns in single if steps == fewest and fewest < today]

    def without_unneeded(self, sql, columns):
        needed = list(columns)
        for column in columns:
            rest = [other for other in needed if other != column]
            if self.slow_steps(sql, rest) <= self.slow_steps(sql, needed):
                needed = rest
        return needed


def after_following(fix, schema):
    """The schema once the developer has added the indexes of one fix."""
    return schema + [("index", f"new_{table}_{column}", f"CREATE INDEX new_{table}_{column} ON {table}({column})") for table, column in fix]


def main():
    db = sqlite3.connect(":memory:")
    db.executescript(SCHEMA)
    schema = read_schema(db)
    passed = 0
    for name, sql, expected in CASES:
        fixes = IndexTrial(schema).fixes(sql)
        actual = " or ".join(" and ".join(f"{table}({column})" for table, column in fix) for fix in fixes)
        advice_works = all(not IndexTrial(after_following(fix, schema)).fixes(sql) for fix in fixes)
        ok = actual == expected and advice_works
        passed += ok
        print(f"{'ok ' if ok else 'BAD'} {name:<22} {actual or 'nothing to report'}{'' if advice_works else '  (still reported after the fix)'}")
    print(f"{passed}/{len(CASES)} as expected (SQLite {sqlite3.sqlite_version})")


if __name__ == "__main__":
    main()
