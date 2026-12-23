# IndexScout

Finds missing SQLite indexes in Kotlin Multiplatform apps that use [Room](https://developer.android.com/jetpack/androidx/releases/room3). It watches the queries that really run, and reports one only when SQLite itself would run it better with a new index.

> **Not released yet.** Version 0.1.0 is being prepared, so the dependency below does not work yet.

## Find a missing index in a test

Give an `IndexScout` to Room, and run your query inside `assertHealthy { }`:

```kotlin
class OrderDaoTest {
    private val scout = IndexScout(BundledSQLiteDriver())
    private val db = Room.inMemoryDatabaseBuilder<ShopDatabase>().setDriver(scout).build()

    @AfterTest
    fun close() = db.close()

    @Test
    fun theOrdersOfACustomerNeedNoNewIndex() = runTest {
        scout.assertHealthy { db.orders().ofCustomer(customerId = 1) }
    }
}
```

If the query needs an index, the test fails and tells you which one:

```text
IndexScout report
Queries checked: 1. Missing an index: 1.

SELECT * FROM orders WHERE customerId = ?
  runs: 1
  now:  SCAN orders
  fix:  Index("customerId") on the "orders" entity
  then: SEARCH orders USING INDEX indexscout_orders.customerId (customerId=?)
```

Add it to the entity, and the test passes:

```kotlin
@Entity(tableName = "orders", indices = [Index("customerId")])
```

The tables can be empty. If no query runs inside the block, the test fails too, so it cannot pass by accident.

## Install

In a Kotlin Multiplatform module:

```kotlin
commonTest.dependencies {
    implementation("io.github.isllamm:indexscout:0.1.0")
    implementation("androidx.sqlite:sqlite-bundled:2.7.1") // if you do not have it yet
}
```

In an app that is only for Android:

```kotlin
dependencies {
    androidTestImplementation("io.github.isllamm:indexscout:0.1.0")
    debugImplementation("androidx.sqlite:sqlite-bundled:2.7.1") // if you do not have it yet
}
```

There, `sqlite-bundled` has to be part of the app, not of the test. Otherwise Android may not find its native library.

The example above also uses `kotlin-test`, or `kotlin-test-junit` in an app that is only for Android. And it uses `kotlinx-coroutines-test`, in the same version as the coroutines in your app.

You need Room 3 and Kotlin 2.5 or newer. It works on Android (API 23 and up), iOS (arm64 devices and simulators) and the JVM (11 and up).

### Where to put the test

In `androidDeviceTest`, `iosTest` or `jvmTest`. Room has no database builder in common code, so a test in `commonTest` has to get the builder from an `expect` function.

On Android, run the test on a phone or an emulator, because that is what the bundled SQLite for Android is built for. In a multiplatform module, `androidDeviceTest` gets the dependencies of `commonTest` only with this setting:

```kotlin
kotlin {
    android {
        withDeviceTestBuilder { sourceSetTreeName = "test" }
    }
}
```

## Use it in a debug build

```kotlin
val scout = IndexScout(BundledSQLiteDriver())
val db = Room.databaseBuilder<ShopDatabase>(path).setDriver(scout).build()

// Use the app for a while. Then, on a background thread:
println(scout.analyze())
```

Keep it out of release builds. It remembers every query, and it makes each one a little slower.

Use one `IndexScout` for each database.

## With Android's own SQLite

If you never call `setDriver()`, Room uses `AndroidSQLiteDriver` on Android. That driver cannot return query plans, so let the bundled one do the analysis:

```kotlin
val scout = IndexScout(AndroidSQLiteDriver(), analysisDriver = BundledSQLiteDriver())
```

The SQLite inside a phone can be older than the bundled one, so its own plan can be different.

## What it finds

| Problem | Example |
|---|---|
| Reading a whole table to filter it | `WHERE customerId = ?` |
| Reading a whole table for each row of a join | `JOIN orders o ON o.customerId = c.id` |
| Sorting or grouping by hand | `ORDER BY total`, `GROUP BY customerId` |
| Reading everything to find the largest or the smallest value | `SELECT MAX(updatedAt)` |
| Several indexes that only help together | `WHERE customerId = ? OR status = ?` |

What it does not find:

- **Indexes on more than one column.** They are planned for a later version.
- **`INSERT … SELECT`.** Only `SELECT`, `WITH`, `UPDATE` and `DELETE` are checked.
- **Slow queries that no index can help,** such as `LIKE '%word%'`. No proven fix, no report.
- **Deleting a parent row slowly** because a foreign key has no index. SQLite does not show that in its plan, but Room's compiler warns about it.

A report is a suggestion. Every index takes space and makes writes slower, and SQLite plans with default guesses, not with your data. Leave out the tables that will always be small:

```kotlin
IndexScout(BundledSQLiteDriver(), ignoredTables = setOf("country"))
```

## Doesn't Room already warn me?

Only in part. Room's compiler warns about foreign keys and `@Relation` junctions that have no index. IndexScout checks the queries that run, with their filters, joins and sorting, and shows SQLite's answer before and after.

## How it works

1. `IndexScout` wraps your `SQLiteDriver`, so it sees every query that Room runs, and how often.
2. It builds a copy of your schema in memory, without any rows.
3. It asks SQLite how it would run each query there, with `EXPLAIN QUERY PLAN`.
4. If that plan is slow, it adds a new index for each column in the query and asks again.
5. It reports the indexes that make the plan better. Your own database is never changed.

[docs/PLAN.md](docs/PLAN.md) has the design and the reasons behind it, and [sample](sample) is a small module with one test.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md).

## License

Apache-2.0. See [LICENSE](LICENSE).
