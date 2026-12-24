# IndexScout 0.1: project plan

IndexScout is a Kotlin Multiplatform library that finds missing SQLite indexes in apps that use Room. It watches the queries that really run, tries an index on an empty copy of the database, and reports a query only when SQLite's own plan gets better.

**How to use this plan:** do the 20 steps in order. Each step is one small change with its own tests. Run its checks on your computer, then push it to `main`. When its "Done when" line is true, tick it in the [progress list](#7-work-plan). The code blocks show signatures, not solutions. The bodies are yours to write.

**Contents**

1. [What 0.1 does](#1-what-01-does)
2. [Decisions](#2-decisions)
3. [What was tested and what was not](#3-what-was-tested-and-what-was-not)
4. [How it works](#4-how-it-works)
5. [Architecture](#5-architecture)
6. [Public API](#6-public-api)
7. [Work plan](#7-work-plan)
8. [Rule cases](#8-rule-cases)
9. [Tools and CI](#9-tools-and-ci)
10. [Publishing](#10-publishing)
11. [Risks](#11-risks)
12. [Release checklist](#12-release-checklist)
13. [After 0.1](#13-after-01)
14. [Sources](#14-sources)

---

## 1. What 0.1 does

**The one rule: no proven fix, no report.** IndexScout stays quiet about a slow query unless SQLite itself would use the new index.

| In 0.1 | Not in 0.1 |
|---|---|
| Android (API 23 and up), iOS (arm64 devices and simulators), JVM (11 and up) | Web, because opening a database works differently there |
| Room 3, with any `SQLiteDriver` | SQLDelight |
| Indexes on one column, and several of them together when a join or an `OR` needs that | Indexes on more than one column |
| How many times each query ran | A warning about queries that repeat too often |
| `assertHealthy { }` for tests and `analyze()` for debug builds | Any screen or UI |

How a developer uses it:

```kotlin
val scout = IndexScout(BundledSQLiteDriver())
val db = Room.inMemoryDatabaseBuilder<ShopDatabase>().setDriver(scout).build()

@Test
fun ordersScreenNeedsNoNewIndex() = runTest {
    scout.assertHealthy { repository.ordersOf(customerId = 1) }
}
```

What they see when an index is missing:

```text
IndexScout report
Queries checked: 1. Missing an index: 1.

SELECT * FROM orders WHERE customerId = ?
  runs: 3
  now:  SCAN orders
  fix:  Index("customerId") on the "orders" entity
  then: SEARCH orders USING INDEX indexscout_orders.customerId (customerId=?)
```

## 2. Decisions

Already decided: the name IndexScout, the package `io.github.isllamm`, the Apache 2.0 license, and about one month of work.

The rest are best-practice choices. Each one has its reason, so you can change it knowingly.

| Choice | Why |
|---|---|
| The library depends only on `androidx.sqlite`. Room is used in tests. | Users get no extra dependencies, and any driver works. |
| Trials run on an empty in-memory copy. | The app's data is never touched, and SQLite needs no rows to make a plan. |
| A run is counted at the first `step()` after `prepare` or `reset()`. | Room prepares a query once and reuses it. In the trial, 50 DAO calls gave 1 `prepare` and 50 runs. |
| The schema is read inside `prepare`, on Room's own connection. | At that moment the caller owns the connection, so no other thread can use it. An in-memory database has only this one connection. |
| One `IndexScout` per database. | A clear error is better than checking a query against the wrong schema. |
| `assertHealthy` fails when no query was checked. | A test that checks nothing must not pass. |
| Several indexes are suggested only when no single one is as good. | Every index takes space and makes writes slower. |
| Shared state uses `kotlin.concurrent.atomics`. | No extra dependency. The API is still experimental, so only three internal classes use it. |
| Formatting: Spotless with ktlint, `intellij_idea` style, 120 columns. | One tool and the normal Kotlin style. A second linter can wait. |
| Public API is guarded by Kotlin's built-in ABI check. | It stops accidental breaking changes without another plugin. |
| Compiler warnings are errors. | Small problems are fixed on the day they appear. |
| `gradle/actions` uses its open source cache in CI. | The default cache from v6 on has separate terms of use. The `basic` one has the MIT license. |
| Empty javadoc jar. | Maven Central accepts it, and the docs are in the sources jar. |
| Versions follow SemVer, starting at `0.1.0`. | Users know the API can still change before `1.0.0`. |

## 3. What was tested and what was not

The whole design in this plan was built once in a temporary copy, to make sure that it works. That code is not in this repository. It used Kotlin 2.5.0, Room 3.0.3, androidx.sqlite 2.7.1, AGP 9.5.3 and Gradle 9.8.2.

| Checked | Result |
|---|---|
| Tests on JVM | 30 of 30 passed |
| The common tests on an iOS simulator | 29 of 29 passed |
| The common tests on an Android 15 emulator, on Day 16 | 44 of 44 passed |
| `AndroidSQLiteDriver` on the same emulator, on Day 17 | 3 of 3 passed, one of them with 400 parallel reads |
| The rule cases on the bundled SQLite 3.50.1 | 29 of 29. Adding a suggested index always ended the report. Case 30 was added later, on Day 9. |
| A file database with several connections | 400 parallel reads, 400 runs counted |
| `./gradlew check`, with format, warnings and API check | Passed |
| The library code for Android and for a real iPhone | Compiles |
| A sample module that uses only the public API | Passes with the index. Without it, fails with a clear report. |
| CI on GitHub, on Day 17: Linux, an iOS simulator, Android 6 and Android 15 | Passed |
| The POM check, and a local snapshot of all five modules, on Day 19 | Passed |
| The README example in a new project, on Day 19: JVM, an iOS simulator and an Android emulator | Passes with the index. Without it, fails with the README's report, word for word. |
| A signed `0.1.0` with a throwaway key, on Day 19 | 28 of 28 files have a valid signature |
| `0.1.0` from Maven Central in a new project, on Day 20: JVM, an iOS simulator and an Android emulator | Passes with the index. Without it, fails with the README's report, word for word. |

| Not checked | When you will know |
|---|---|
| Someone who has never seen IndexScout uses it from the README alone | When a friend or a colleague tries it |
| A real phone. Every run so far used an emulator or a simulator. | When you run the tests on one |

## 4. How it works

```text
RECORD: while the app or the test runs

  DAO → Room → IndexScout.open() → RecordingConnection.prepare(sql)
                                     1. Room's own SQL? Pass it through.
                                     2. Schema changed? Read it again.
                                     3. Wrap the statement.
                                          ↓
                                   RecordingStatement.step()
                                     First step of a run → QueryLog
                                          ↓
                                   The real SQLite driver

ANALYSE: when you call analyze() or assertHealthy { }

  QueryLog + DatabaseSchema → Analyzer → SchemaCopy (empty, in memory)
                                 ↓  for each query
                              MissingIndexCheck
                                 1. Plan the query as it is today. No slow step? Done.
                                 2. Try one new index per column that the query mentions.
                                 3. Try all of them together, then leave out
                                    the ones SQLite does not need.
                                 4. Report what leaves the fewest slow steps.
                                    A set wins only if no single index is as good.
                                 ↓
                              HealthReport → text
```

**A slow step** is a line of SQLite's query plan that matches one of these:

| Plan text | What SQLite does |
|---|---|
| Starts with `SCAN ` | Reads the whole table or index |
| Starts with `SEARCH ` and has no ` USING ` | Reads everything to find a `MIN` or `MAX` |
| Contains `TEMP B-TREE` | Sorts or removes duplicates by hand |
| Contains ` USING AUTOMATIC ` | Builds a temporary index on every run |

A fix is a new index, or a set of them, that lowers the number of slow steps.

## 5. Architecture

### Files

```text
indexscout/src/commonMain/kotlin/io/github/isllamm/indexscout/
├── IndexScout.kt               Public. The driver that the app gives to Room.
├── AssertHealthy.kt            Public. The test helper.
├── recording/
│   ├── RecordingConnection.kt  Wraps statements of app queries.
│   ├── RecordingStatement.kt   Knows when a run starts.
│   ├── QueryLog.kt             Counts runs per query.
│   ├── AppQuery.kt             Tells app queries from Room's own SQL.
│   └── SingleDatabaseGuard.kt  Keeps one scout on one database.
├── schema/
│   ├── DatabaseSchema.kt       Data: tables, indexes, views, triggers, columns.
│   ├── SchemaReader.kt         Reads the schema from a connection.
│   ├── SchemaTracker.kt        Remembers the newest schema.
│   ├── SchemaCopyFactory.kt    Builds the empty copy.
│   ├── SchemaCopy.kt           Plans a query, with or without trial indexes.
│   └── Sql.kt                  Two small helpers: query() and explain().
├── analysis/
│   ├── Analyzer.kt             Runs every check on every query.
│   ├── Check.kt                The interface for a check.
│   ├── MissingIndexCheck.kt    Decides if a query needs an index.
│   ├── IndexTrial.kt           Finds the new indexes that help one query.
│   ├── CandidateColumns.kt     Picks the columns worth trying.
│   └── PlanCost.kt             Counts slow steps. The only file that reads plan text.
└── report/
    ├── HealthReport.kt         Public. The result, data only.
    └── ReportText.kt           Turns the result into text.
```

In the trial this was 21 files with about 560 lines in total. The longest file had 50 lines.

### Which package may use which

| Package | May use |
|---|---|
| `schema` | nothing else in the library |
| `report` | nothing else in the library |
| `recording` | `schema` |
| `analysis` | `schema`, `recording`, `report` |
| `IndexScout`, `assertHealthy` | everything |

There are no cycles. If an import breaks this table, the class is in the wrong package.

### SOLID, and how to check it

| Principle | In this project | How to check it |
|---|---|---|
| **S**ingle responsibility | Counting, storing, copying, judging, deciding and printing are separate files. | You can describe each class in one sentence without "and". |
| **O**pen/closed | A new kind of problem is a new `Check` class, plus one line in `IndexScout`. | Adding the second check in 0.2 does not change `Analyzer`. |
| **L**iskov substitution | `IndexScout` can replace any `SQLiteDriver`, and Room cannot tell. | The same DAO calls give the same results with and without it. |
| **I**nterface segregation | `RecordingConnection` gets a `RunRecorder` with one function. It cannot read or clear the log. | No class receives functions it never calls. |
| **D**ependency inversion | The code depends on the `SQLiteDriver` interface, never on Room or a real driver. | `commonMain` has one dependency. `IndexScout` is the only class that connects the parts. |

**Where there is no interface, on purpose:** `QueryLog`, `SchemaTracker` and `SchemaCopy` have one implementation, and the tests use a real SQLite database. An interface with a single implementation adds a file and no value. Add one when the second implementation arrives.

### Clean code rules

1. A name says what the thing is for: `isAppQuery`, `fixesFor`, `SchemaCopy`.
2. One job per file. If a function needs a comment to explain its parts, split it.
3. Everything is `internal` unless a user needs it.
4. Data classes never change after they are created. Only four classes keep changing state: `QueryLog`, `SchemaTracker`, `SingleDatabaseGuard` and `RecordingStatement`.
5. Parts come in through the constructor.
6. "Nothing found" is an empty list, never `null`.
7. No `Boolean` parameters. Two behaviours are two functions.
8. A wrong use gets an error that says how to fix it. A query that cannot be planned goes to `skippedQueries` with its reason. Never catch `Exception`.
9. Comments explain why, not what. Every public declaration has KDoc.
10. A test name is a sentence about behaviour, and a test checks one behaviour. Use real SQLite in memory, not mocks.

## 6. Public API

This is everything a user can see. Keep it this small.

```kotlin
package io.github.isllamm.indexscout

public class IndexScout(
    driver: SQLiteDriver,                       // talks to the real database
    analysisDriver: SQLiteDriver = driver,      // opens the empty copy
    ignoredTables: Set<String> = emptySet(),    // small tables that may be read in full
) : SQLiteDriver {
    public fun analyze(): HealthReport          // checks every query since the last clear()
    public fun clear()                          // forgets the recorded queries
}

public inline fun <T> IndexScout.assertHealthy(block: () -> T): T
```

```kotlin
package io.github.isllamm.indexscout.report

public class HealthReport {
    public val findings: List<Finding>          // the query that ran the most is first
    public val skippedQueries: List<SkippedQuery>
    public val checkedQueries: Int
    public val isHealthy: Boolean
}

public sealed interface Finding {
    public val sql: String
    public val runs: Int
}

public class MissingIndex : Finding {
    public val currentPlan: List<String>
    public val fixes: List<IndexFix>            // equally good, so one of them is enough
}

public class IndexFix {
    public val indexes: List<SuggestedIndex>    // these have to be added together
    public val newPlan: List<String>
}

public class SuggestedIndex {
    public val table: String
    public val columns: List<String>            // always one column in 0.1
}

public class SkippedQuery {
    public val sql: String
    public val reason: String
}
```

- **Constructors of the report classes are `internal`.** You can add a property later without breaking users.
- **`columns` is a list from day one.** Multi-column indexes in 0.2 will not change the API.
- **`assertHealthy` is `inline`.** Its block can call `suspend` functions, so the library needs no coroutines dependency. It calls `throwIfUnhealthy`, which is internal, and that is why the files in `indexscout/api/` list this function too.

---

## 7. Work plan

Four weeks, five steps a week. The schedule is made to fit one month, so it is not a promise. If a step takes longer, move the rest and use the [cut list](#if-you-run-short-of-time).

Every step also has to pass `./gradlew check`.

**Week 1: record the queries**
- [x] [Day 1: see the SQL](#day-1-see-the-sql)
- [x] [Day 2: count runs correctly](#day-2-count-runs-correctly)
- [x] [Day 3: a log that is safe across threads](#day-3-a-log-that-is-safe-across-threads)
- [x] [Day 4: only the app's queries](#day-4-only-the-apps-queries)
- [x] [Day 5: quality gate](#day-5-quality-gate)

**Week 2: find the missing index**
- [x] [Day 6: read the schema](#day-6-read-the-schema)
- [x] [Day 7: build the empty copy](#day-7-build-the-empty-copy)
- [x] [Day 8: try an index and judge the plan](#day-8-try-an-index-and-judge-the-plan)
- [x] [Day 9: one index is enough](#day-9-one-index-is-enough)
- [x] [Day 10: several indexes together](#day-10-several-indexes-together)

**Week 3: tell the developer**
- [x] [Day 11: from queries to a report](#day-11-from-queries-to-a-report)
- [x] [Day 12: a report that people can read](#day-12-a-report-that-people-can-read)
- [x] [Day 13: the test helper](#day-13-the-test-helper)
- [x] [Day 14: a small sample](#day-14-a-small-sample)
- [x] [Day 15: lock the API and clean up](#day-15-lock-the-api-and-clean-up)

**Week 4: ship it**
- [x] [Day 16: run the tests on Android](#day-16-run-the-tests-on-android)
- [x] [Day 17: Android's own driver, and Android in CI](#day-17-androids-own-driver-and-android-in-ci)
- [x] [Day 18: write for the user](#day-18-write-for-the-user)
- [x] [Day 19: rehearse the release](#day-19-rehearse-the-release)
- [x] [Day 20: release 0.1.0](#day-20-release-010)

### Week 1: record the queries

#### Day 1: see the SQL

**Goal:** a DAO query passes through your class, and you can see its text.

**Files:** `IndexScout.kt`, `IndexScoutTest.kt`

```kotlin
public class IndexScout(private val driver: SQLiteDriver) : SQLiteDriver by driver {
    private val seen = mutableListOf<String>()
    public val queries: List<String> get() = seen
    override fun open(fileName: String): SQLiteConnection
}
```

**Rules**
- `open` opens the real connection and returns it inside your own `SQLiteConnection` class.
- That class overrides only `prepare(sql)`: remember the text, then return the real statement.
- Use `by` for both. It also passes on the members with a default body. Without it, `hasConnectionPool` is always `false`, and `inTransaction()` throws.

**Tests**
- `seesTheDaoQuery`: call a DAO function, then find `FROM orders` in `queries`.
- `defaultMembersReachTheRealDriver`: a fake driver returns `true` for `hasConnectionPool` and `inTransaction()`, and the wrapper does too.

**Then:** create an empty public repository called `indexscout` on GitHub, and push. Commit emails stay public, so use the private address that GitHub gives you (GitHub → Settings → Emails).

```bash
git init -b main
```

```bash
git config user.email "<your GitHub noreply address>"
```

```bash
git add . && git commit -m "feat: see every query that Room prepares"
```

```bash
git remote add origin https://github.com/isllamm/indexscout.git
```

```bash
git push -u origin main
```

**Done when:** both tests pass on JVM and iOS, Android compiles, and CI is green.
**Commit:** `feat: see every query that Room prepares`

#### Day 2: count runs correctly

**Goal:** 50 DAO calls are counted as 50 runs, even though `prepare` is called once.

**Files:** `recording/RecordingStatement.kt`, and move your connection class to `recording/RecordingConnection.kt`

```kotlin
internal class RecordingStatement(
    private val statement: SQLiteStatement,
    private val onRun: () -> Unit,
) : SQLiteStatement by statement
```

**Rules**
- A run starts at the first `step()` after the statement is created or `reset()`.
- Later `step()` calls read more rows of the same run.
- `clearBindings()` does not start a run.

**Tests**
- `aRunStartsAtTheFirstStepAndAfterReset`
- `countsEveryRunOfTheDaoQuery`: 50 calls give 50 runs.

**Done when:** both pass on JVM and iOS.
**Commit:** `feat: count a run at the first step`

#### Day 3: a log that is safe across threads

**Goal:** no run is lost when Room uses several connections at once.

**Files:** `recording/QueryLog.kt`

```kotlin
internal fun interface RunRecorder {
    fun recordRun(sql: String)
}

internal data class RecordedQuery(val sql: String, val runs: Int)

internal class QueryLog : RunRecorder {
    fun snapshot(): List<RecordedQuery>
    fun clear()
}
```

**Rules**
- Keep an immutable `List<RecordedQuery>` inside an `AtomicReference`, and change it with `update { }`.
- Do not use a `Map` here. On iOS a map creates its entry set while it is read, so two threads that read the same map can crash the app.
- `RecordingConnection` receives `RunRecorder`, not `QueryLog`.
- Record when the statement runs, not when it is prepared. Room may keep a statement from before `clear()` and run it again.
- Remove the public `queries` property from Day 1. Until Day 11, tests can read `internal val recordedQueries` instead.

**Tests**
- `countsRunsFromManyThreads`: 8 coroutines × 1,000 runs = 8,000.
- `everyQueryHasItsOwnCount`
- `clearForgetsEverything`
- `aStatementPreparedBeforeClearIsStillCounted`

**Done when:** the four tests pass on JVM and iOS.
**Commit:** `feat: add a thread-safe query log`

#### Day 4: only the app's queries

**Goal:** the log holds what the developer wrote, and nothing that Room runs for itself.

**Files:** `recording/AppQuery.kt`, `recording/SingleDatabaseGuard.kt`

```kotlin
internal fun isAppQuery(sql: String): Boolean
internal fun withOnePlaceholderPerList(sql: String): String

internal class SingleDatabaseGuard {
    fun requireSameDatabase(fileName: String)
}
```

**Rules**
- Accept statements that start with `SELECT`, `WITH`, `UPDATE` or `DELETE`. Ignore letter case, and any spaces and comments before the first word. Room keeps the comments that a developer writes in `@Query`.
- Reject a statement that contains `room_master_table`, `room_table_modification_log`, `sqlite_master`, `last_insert_rowid()` or `changes()`.
- Match these full names. A check for `room_` would also hide a table called `room_booking`.
- Room writes `IN (?,?,?)` with one `?` per value. Store every list as `IN (?)`, so one query stays one entry.
- A second file name in `open` throws: "This IndexScout already watches … Create one IndexScout per database."

**Tests**
- `appQueriesAreRecorded`, including `room_booking` and a query that starts with a comment
- `roomAndSetupStatementsAreNot`
- `listsOfAnySizeHaveTheSameText`
- `aSecondDatabaseIsRefused`

**Done when:** `recordsTheDaoQueryAndNothingElse` passes. It opens a database, calls one DAO function, and finds exactly one query.
**Commit:** `feat: record app queries only`

#### Day 5: quality gate

**Goal:** the computer checks style, warnings and tests, so reviews are about design.

**Files:** `.editorconfig`, `gradle/libs.versions.toml`, both `build.gradle.kts` files, `.github/workflows/ci.yml`, `.github/dependabot.yml`

**Rules**
- Add the settings from [section 9](#9-tools-and-ci).
- Run `./gradlew spotlessApply` once and commit the result alone.
- Work on `main`, without branches. CI checks every push, but only after it is public, so run `./gradlew check` first.
- Sign in to [central.sonatype.com](https://central.sonatype.com) with GitHub, and check that `io.github.isllamm` is listed as verified. Do it now, so that a problem there cannot hold up the release.

**Done when:** `./gradlew check` fails on a badly formatted file and on a compiler warning, and CI runs the same command.
**Commit:** `build: check format and warnings in CI`

### Week 2: find the missing index

#### Day 6: read the schema

**Goal:** know the tables, indexes, views and triggers of the real database.

**Files:** `schema/DatabaseSchema.kt`, `schema/SchemaReader.kt`, `schema/SchemaTracker.kt`, `schema/Sql.kt`

```kotlin
internal data class DatabaseSchema(val version: Long, val objects: List<SchemaObject>)
internal data class SchemaObject(val type: SchemaObjectType, val name: String, val createSql: String)
internal enum class SchemaObjectType { VIRTUAL_TABLE, TABLE, INDEX, VIEW, TRIGGER }

internal fun SQLiteConnection.schemaVersion(): Long
internal fun SQLiteConnection.readSchema(): DatabaseSchema
internal fun <T> SQLiteConnection.query(sql: String, readRow: SQLiteStatement.() -> T): List<T>

internal class SchemaTracker {
    val current: DatabaseSchema
    fun refresh(connection: SQLiteConnection)
}
```

**Rules**
- Read `type`, `name` and `sql` from `sqlite_master` where `sql` is not null. Leave out names that start with `sqlite_`.
- `PRAGMA schema_version` changes with every schema change. Read the schema again only when it does. Read the version before the objects, so that a change in between is noticed the next time.
- `RecordingConnection.prepare` calls `refresh` before it prepares an app query. Never call it later: a connection must not be used by two threads.

**Tests**
- `everyKindOfObjectIsReadExceptSqlitesOwn`
- `theSchemaIsReadAgainOnlyWhenItChanges`: inserting a row does not trigger a read, and creating an index does.
- `remembersTheSchemaOfTheDatabase`: after one DAO call, the scout knows both tables of `ShopDatabase`.
- `severalConnectionsCanRecordAtTheSameTime`: 8 connections on different threads, 200 reads each, 1,600 runs.

**Done when:** the four tests pass on JVM and iOS.
**Commit:** `feat: read and track the schema`

#### Day 7: build the empty copy

**Goal:** a private in-memory database with the same schema and no rows.

**Files:** `schema/SchemaCopyFactory.kt`, `schema/SchemaCopy.kt`, `schema/Sql.kt`, `schema/DatabaseSchema.kt`

```kotlin
internal data class Column(val table: String, val name: String)

internal fun SQLiteConnection.explain(sql: String): List<String>

internal class SchemaCopyFactory(private val driver: SQLiteDriver) {
    fun create(schema: DatabaseSchema): SchemaCopy
}

internal class SchemaCopy(connection: SQLiteConnection, schema: DatabaseSchema) : AutoCloseable {
    val views: List<SchemaObject>
    val indexableColumns: List<Column>
    fun planOf(sql: String): List<String>
}
```

**Rules**
- Create objects in the order of `SchemaObjectType`. A virtual table comes first because it creates some of its own tables. Skip a name that already exists.
- An object that cannot be created is skipped. A query that needs it will show up in `skippedQueries`.
- `explain` runs `EXPLAIN QUERY PLAN` and returns column 3 of each row. The query itself never runs.
- `indexableColumns` leaves out the first primary key column of each table, because it already has an index. Without this rule, `SELECT MAX(id)` gets a useless suggestion: its plan looks like a full read, but it is fast.
- Before copying, explain `SELECT 1`. If that fails or returns no row, close the connection and throw: "This SQLiteDriver cannot return query plans. Pass analysisDriver = BundledSQLiteDriver() to IndexScout." `AndroidSQLiteDriver` is such a driver.

**Tests**
- `theCopyHasEveryObjectAndNoRows`: with `AUTOINCREMENT`, a full-text table, a view, an index and a trigger.
- `aQueryIsPlannedWithoutRunning`
- `theFirstPrimaryKeyColumnNeedsNoIndex`
- `anObjectThatCannotBeCreatedIsLeftOut`
- `aDriverWithoutQueryPlansIsRefused`: a fake driver returns no rows for `EXPLAIN`.

**Done when:** `SELECT * FROM orders WHERE customerId = ?` on the copy gives `SCAN orders`.
**Commit:** `feat: plan queries on an empty copy`

#### Day 8: try an index and judge the plan

**Goal:** answer "is this plan better with an index on this column?"

**Files:** `analysis/PlanCost.kt`, and trial indexes in `SchemaCopy.planOf`

```kotlin
internal fun countSlowSteps(plan: List<String>): Int

// in SchemaCopy
fun planOf(sql: String, indexed: List<Column> = emptyList()): List<String>
```

**Rules**
- Use the slow-step table in [section 4](#4-how-it-works). Check the start of the line, not only its content. A table can be called `BARCODE_SCAN`.
- Older SQLite versions write `SCAN TABLE orders`. The same rules cover it.
- Name a trial index `indexscout_<table>.<column>`. The dot matters: with `_`, table `order` with column `item_id` and table `order_item` with column `id` get the same name.
- Quote every name, and double any quote inside it.
- Drop trial indexes in `finally`, so one failed trial cannot affect the next query.
- Prepare a new `EXPLAIN` statement for every trial, and close it. A reused one can still show an index that is already dropped.

**Tests**
- `everyKindOfSlowStepIsCounted`
- `fastStepsAreNotCounted`
- `olderPlanTextIsUnderstood`
- `trialIndexesNeverStayBehind`, also after a trial that fails
- `trialIndexNamesNeverClash`

**Done when:** the plan goes from `SCAN` to `SEARCH` with a trial index, and back to `SCAN` without it.
**Commit:** `feat: compare plans with a trial index`

#### Day 9: one index is enough

**Goal:** find the column for the common cases.

**Files:** `analysis/CandidateColumns.kt`, `analysis/IndexTrial.kt`, `RuleCases.kt`, `RuleCasesTest.kt`

```kotlin
internal fun candidateColumns(sql: String, copy: SchemaCopy): List<Column>

internal data class TrialResult(val columns: List<Column>, val plan: List<String>) {
    val slowSteps: Int
}

internal class IndexTrial(sql: String, copy: SchemaCopy) {
    fun fixesFor(candidates: List<Column>): List<TrialResult>
}
```

**Rules**
- A column is a candidate when the query mentions both the column and its table, as whole words, in any letter case.
- This is a guess on purpose, so you need no SQL parser. A wrong guess costs one more trial and never a wrong report.
- Only the first primary key column is left out. The second column of a junction table's key often needs its own index.
- Keep the columns that leave the fewest slow steps, if that is fewer than today. They are equally good, so the developer picks one.

**Tests**
- `everyRuleCase`, with the cases in [section 8](#8-rule-cases) marked Day 9.
- `findsTheMissingIndexOfTheDaoQuery`: from a real DAO call to `orders(customerId)`.

**Done when:** those cases pass on JVM and iOS.
**Commit:** `feat: find the column that needs an index`

#### Day 10: several indexes together

**Goal:** cover `OR`, joins of three tables, subqueries and views.

**Files:** `analysis/IndexTrial.kt`, `analysis/CandidateColumns.kt`

**Rules**
- Also try an index on every candidate at once. Then remove the columns one at a time, and keep a removal when the plan stays as good. What is left is one fix with several indexes.
- This set wins only when it leaves fewer slow steps than the best single index. Otherwise report the single ones.
- A query on a view also mentions the words in the view's own SQL. Repeat this for a view that reads another view.

**Tests**
- `everyRuleCase`, now with all the cases in section 8.
- `followingTheAdviceEndsTheReport`: for every case, add the suggested index, analyse again, and expect no report. This is the most important test in the project, because it proves that the advice works.

**Done when:** 29 of 29 cases pass on JVM and iOS.
**Commit:** `feat: suggest several indexes when one is not enough`

### Week 3: tell the developer

#### Day 11: from queries to a report

**Goal:** `scout.analyze()` returns a full result.

**Files:** `report/HealthReport.kt`, `analysis/Check.kt`, `analysis/MissingIndexCheck.kt`, `analysis/Analyzer.kt`, `IndexScout.kt`

```kotlin
internal fun interface Check {
    fun inspect(query: RecordedQuery, copy: SchemaCopy): List<Finding>
}

internal class MissingIndexCheck(ignoredTables: Set<String>) : Check

internal class Analyzer(private val copies: SchemaCopyFactory, private val checks: List<Check>) {
    fun analyze(queries: List<RecordedQuery>, schema: DatabaseSchema): HealthReport
}
```

**Rules**
- Check the query that ran the most first.
- Catch `SQLiteException` around one query only. Put that query in `skippedQueries` with the reason, and go on.
- `ignoredTables` ignores letter case, and removes the candidates of those tables.
- Add `currentPlan` and `isSlow` to `IndexTrial`. A query that is fast today needs no trial.
- Add `analyze()`, `clear()`, `analysisDriver` and `ignoredTables` to `IndexScout`. Remove `recordedQueries` and `currentSchema`.

**Tests**
- `aQueryThatCannotBePlannedIsSkippedWithItsReason`
- `theQueryThatRanTheMostIsFirst`
- `ignoredTablesAreNotReported`, in any letter case
- `theMissingIndexOfTheDaoQueryIsFound`, `everyRunOfTheDaoQueryIsCounted` and `onlyTheDaoQueryIsChecked`: the tests of the first two weeks, now through `analyze()`.
- `listsFlowsAndUpdatesAreRecordedOnce`: two list sizes, one `Flow` and one update give three queries.
- `theAnalysisDriverOpensTheCopy`

**Done when:** `analyze()` on the test database reports `orders.customerId` and nothing else.
**Commit:** `feat: analyze recorded queries`

#### Day 12: a report that people can read

**Goal:** the text says what to do in Room's own words.

**Files:** `report/ReportText.kt`

**Rules**
- Print the text exactly like the example in [section 1](#1-what-01-does).
- Choices start with `or:`. Indexes that belong together are joined with `and`.
- Write `Queries checked: 1`, not `1 queries`. Then the text is right for every number.
- Show `Index("customerId") on the "orders" entity`, not `CREATE INDEX`. In Room the index has to be on the entity.
- Print each query on one line. List skipped queries at the end under `Not checked:`.
- `HealthReport` holds data only. `toString()` calls this file.

**Tests:** each one compares the whole text.
- `oneMissingIndexIsExplainedInRoomsWords`
- `choicesStartWithOr`
- `indexesThatBelongTogetherAreJoinedWithAnd`
- `skippedQueriesAreListedAtTheEnd`

**Done when:** `println(scout.analyze())` needs no explanation.
**Commit:** `feat: print the report`

#### Day 13: the test helper

**Goal:** one line in a test protects a screen or repository.

**Files:** `AssertHealthy.kt`

```kotlin
public inline fun <T> IndexScout.assertHealthy(block: () -> T): T
```

**Rules**
- Clear the log, run the block, analyse, then return the block's result.
- A finding throws `AssertionError` with the full report.
- A public inline function can only call public code. Put the part that throws in a function marked `@PublishedApi internal`.
- No checked query also throws: "IndexScout checked no query. Is this IndexScout passed to setDriver()?"
- A skipped query does not fail the test, because the developer may not be able to fix it. `analyze()` lists it.

**Tests**
- `failsWithAReadableReportWhenAnIndexIsMissing`
- `passesAndReturnsTheResultWhenTheIndexExists`: a second test database with `indices = [Index("customerId")]`
- `onlyQueriesInsideTheBlockAreChecked`
- `failsWhenNothingWasRecorded`

**Done when:** the four tests pass on JVM and iOS.
**Commit:** `feat: add assertHealthy`

#### Day 14: a small sample

**Goal:** prove that the library works from outside, and give the README a real example.

**Files:** a new `sample` module, JVM only: a Room database with songs and playlists, one repository, one test. Add `include(":sample")` to `settings.gradle.kts`.

`sample/build.gradle.kts`:

```kotlin
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.ksp)
}

kotlin {
    jvm()
    compilerOptions { freeCompilerArgs.add("-Xexpect-actual-classes") }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.androidx.room3.runtime)
        }
        commonTest.dependencies {
            implementation(project(":indexscout"))
            implementation(libs.androidx.sqlite.bundled)
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

dependencies {
    add("kspJvm", libs.androidx.room3.compiler)
}
```

**Rules**
- Use the public API only. If the sample needs something `internal`, the API is missing a piece.
- Use a junction table: `primaryKeys = ["playlistId", "songId"]` with `indices = [Index("songId")]`.
- The sample is never published.
- Move the Spotless settings to the root project, so that one format check covers both modules.

**Done when:** the test passes, fails when you remove `Index("songId")`, and passes again when you put it back.
**Commit:** `docs: add a sample with a junction table`

#### Day 15: lock the API and clean up

**Goal:** the public API is written down, and the code matches section 5.

**Files:** `indexscout/api/` (generated), `FileDatabaseTest.kt` with a small helper for each platform

**Rules**
- Turn on `abiValidation()`, run `./gradlew :indexscout:updateKotlinAbi`, and commit the files. Read them: everything listed there is a promise to users.
- Go through the package table, the SOLID table and the ten rules. Fix what does not match.
- Every public declaration has KDoc.

**Tests**
- `resultsAreTheSameWithAndWithoutTheScout`: insert, update, list and `Flow` calls give equal results.
- `parallelReadsOnSeveralConnectionsAreAllCounted`: a file database and 400 parallel reads give 400 runs. Run it on iOS too. Threads share memory there in a different way, and that is where the log crashed in the first week.

**Done when:** `./gradlew check` is green. The API files contain section 6, the two members from `SQLiteDriver` (`open` and `hasConnectionPool`), and the `@PublishedApi` function from Day 13. Nothing else.
**Commit:** `build: check the public API`

### Week 4: ship it

#### Day 16: run the tests on Android

**Goal:** the same common tests pass on a device or an emulator.

**Files:** `indexscout/build.gradle.kts`, `gradle/libs.versions.toml`, `TestDatabase.kt` in the common tests and one version of it per platform

```kotlin
android {
    withDeviceTestBuilder { sourceSetTreeName = "test" }.configure {
        instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
}

sourceSets {
    getByName("androidDeviceTest").dependencies {
        implementation(libs.androidx.test.runner)
    }
}

dependencies {
    add("kspAndroidDeviceTest", libs.androidx.room3.compiler)
}
```

**Rules**
- `sourceSetTreeName = "test"` is what brings the common tests into the Android run.
- Use device tests, not tests on your computer: the bundled SQLite for Android is built for Android devices.
- Room has its database builders on each platform, but not in common code. Gradle accepts them in the common tests, and the IDE does not. So the common tests call small `expect` functions.
- An emulator needs a lot of memory. On a computer with 8 GB, close other apps or use a real phone.

```bash
./gradlew :indexscout:connectedAndroidDeviceTest
```

**Done when:** every common test passes on Android.
**Commit:** `test: run common tests on Android`

#### Day 17: Android's own driver, and Android in CI

**Goal:** `AndroidSQLiteDriver` works, with a clear message when it is set up wrong.

**Files:** `src/androidDeviceTest/kotlin/…/AndroidDriverTest.kt`, `.github/workflows/ci.yml`

**Rules**
- `AndroidSQLiteDriver` returns rows only for statements that start with `SELECT`, `PRAGMA` or `WITH`, so it cannot return a query plan.
- Add `androidx-sqlite-framework = { module = "androidx.sqlite:sqlite-framework", version.ref = "sqlite" }` to the version catalog. Use it in the Android test source set only.
- Split CI into three jobs, as in section 9. GitHub sometimes has no free macOS machine and gives up after 15 minutes, so only the iOS tests should wait for one.
- Run the Android tests on API 23, the oldest that the library supports, and on a recent one. Keep the test report, because the log does not say how many tests ran.

**Tests**
- `androidDriverWorksWithTheBundledDriverForAnalysis`: `IndexScout(AndroidSQLiteDriver(), analysisDriver = BundledSQLiteDriver())` finds the missing index.
- `parallelReadsOnTheAndroidDriverAreAllCounted`: this driver has its own connection pool, so many threads share one connection.
- `androidDriverAloneExplainsWhatToDo`: `analyze()` throws the message from Day 7.

**Done when:** the three CI jobs are green.
**Commit:** `test: cover AndroidSQLiteDriver`

#### Day 18: write for the user

**Goal:** a stranger can use the library after reading one page.

**Files:** `README.md`, `CHANGELOG.md`, `CONTRIBUTING.md`

README, in this order:
1. One sentence: what it does, and for whom.
2. The test from section 1, and its output.
3. Install, for tests: once for a multiplatform module, and once for an app that is only for Android. Say where the test goes, because Room has no database builder in common code.
4. Use in a debug build: give the scout to `setDriver()`, then print `scout.analyze()`. Say clearly that it does not belong in a release build.
5. Setup for Android's own driver (`analysisDriver`).
6. What it finds and what it does not. Use the table in section 1 and the risks in section 11.
7. "Doesn't Room already warn me?" Room's compiler warns about foreign keys and junction tables. IndexScout checks the queries that really run, and shows SQLite's answer.
8. How it works, in five lines.
9. License.

The other two files:

- `CHANGELOG.md` follows [Keep a Changelog](https://keepachangelog.com).
- `CONTRIBUTING.md` says how to run the checks, and that a new rule starts with a new rule case.

**Done when:** the test from the README runs in a new project without a change.
**Commit:** `docs: write the README`

#### Day 19: rehearse the release

**Goal:** find publishing problems before they are public.

**Rules**
- Fill in the missing POM fields, as in [section 10](#10-publishing).
- Run `./gradlew :indexscout:checkPomFileForKotlinMultiplatformPublication`.
- Run `./gradlew :indexscout:publishToMavenLocal -Dmaven.repo.local=<a new folder>`. Then use `0.1.0-SNAPSHOT` from that folder in a new project with Android, iOS and JVM, and in an app that is only for Android.
- Copy the test from the README into those projects without changing it. The report has to match the README word for word.
- Set `version = "0.1.0"` in a temporary copy, sign it with a throwaway key, and check every signature.

**Done when:** the new project runs one `assertHealthy` test on all three platforms.
**Commit:** `build: complete the publishing setup`

#### Day 20: release 0.1.0

**Goal:** anyone can add the dependency.

Follow the [release checklist](#12-release-checklist).

**Done when:** a new project gets `io.github.isllamm:indexscout:0.1.0` from Maven Central.
**Commit:** `chore: release 0.1.0`

### If you run short of time

Cut in this order:
1. The `sample` module (Day 14). The README example stays.
2. The Android job in CI (Day 17). Keep running the Android tests on your own device.
3. Dependabot.

Never cut the rule cases, the iOS tests or the README. They are what people judge the library by.

---

## 8. Rule cases

These 30 cases are the specification. Put them in one table-driven test, `RuleCasesTest`. [detection_rules.py](detection_rules.py) runs the same cases in Python in less than a second, and it holds the schema that they use.

**or** separates equally good choices. **and** joins indexes that are needed together.

| Case | Query | Expected new index | From |
|---|---|---|---|
| list with LIMIT | `SELECT * FROM customer LIMIT 50` | None | Day 9 |
| count all | `SELECT COUNT(*) FROM orders` | None | Day 9 |
| by primary key | `SELECT * FROM orders WHERE id = ?` | None | Day 9 |
| foreign key | `SELECT * FROM orders WHERE customer_id = ?` | `orders(customer_id)` | Day 9 |
| IN list | `SELECT * FROM orders WHERE customer_id IN (?)` | `orders(customer_id)` | Day 9 |
| two filters | `SELECT * FROM orders WHERE customer_id = ? AND status = ?` | `orders(customer_id)` or `orders(status)` | Day 9 |
| sort | `SELECT * FROM orders ORDER BY total DESC LIMIT 20` | `orders(total)` | Day 9 |
| join, alias | `SELECT * FROM customer c JOIN orders o ON o.customer_id = c.id WHERE c.id = ?` | `orders(customer_id)` | Day 9 |
| join, automatic index | `SELECT * FROM customer c LEFT JOIN orders o ON o.customer_id = c.id` | `orders(customer_id)` | Day 9 |
| update | `UPDATE orders SET total = ? WHERE status = ?` | `orders(status)` | Day 9 |
| delete | `DELETE FROM item WHERE order_id = ?` | `item(order_id)` | Day 9 |
| contains search | `SELECT * FROM customer WHERE name LIKE '%x%'` | None | Day 9 |
| function on column | `SELECT * FROM customer WHERE lower(name) = ?` | None | Day 9 |
| OR on two columns | `SELECT * FROM orders WHERE customer_id = ? OR status = ?` | `orders(customer_id)` and `orders(status)` | Day 10 |
| three tables | `SELECT * FROM customer c JOIN orders o ON o.customer_id = c.id JOIN item i ON i.order_id = o.id WHERE c.id = ?` | `orders(customer_id)` and `item(order_id)` | Day 10 |
| junction table | `SELECT * FROM playlist_song WHERE song_id = ?` | `playlist_song(song_id)` | Day 9 |
| newest value | `SELECT MAX(updated_at) FROM orders` | `orders(updated_at)` | Day 9 |
| newest id | `SELECT MAX(id) FROM orders` | None | Day 9 |
| view | `SELECT * FROM open_orders WHERE customer_id = ?` | `orders(customer_id)` or `orders(status)` | Day 10 |
| view on a view | `SELECT * FROM open_big_orders WHERE customer_id = ?` | `orders(customer_id)` or `orders(status)` or `orders(total)` | Day 10 |
| paging | `SELECT * FROM ( SELECT * FROM orders WHERE customer_id = ? ) LIMIT 20 OFFSET 40` | `orders(customer_id)` | Day 9 |
| EXISTS | `SELECT * FROM customer c WHERE EXISTS (SELECT 1 FROM orders o WHERE o.customer_id = c.id)` | `orders(customer_id)` | Day 9 |
| group | `SELECT customer_id, COUNT(*) FROM orders GROUP BY customer_id` | `orders(customer_id)` | Day 9 |
| filter and sort | `SELECT * FROM orders WHERE customer_id = ? ORDER BY updated_at DESC` | `orders(customer_id)` or `orders(updated_at)` | Day 9 |
| two subqueries | `SELECT (SELECT COUNT(*) FROM orders WHERE customer_id = c.id), (SELECT COUNT(*) FROM item WHERE order_id = c.id) FROM customer c` | `orders(customer_id)` and `item(order_id)` | Day 10 |
| UNION of two tables | `SELECT id FROM orders WHERE customer_id = ? UNION ALL SELECT id FROM item WHERE order_id = ?` | `orders(customer_id)` and `item(order_id)` | Day 10 |
| not equal | `SELECT * FROM orders WHERE status != ?` | None | Day 9 |
| index already there | `SELECT * FROM item WHERE sku = ?` | None | Day 9 |
| table named SCAN | `SELECT id FROM BARCODE_SCAN WHERE id = ?` | None | Day 9 |
| full text | `SELECT * FROM note_fts WHERE note_fts MATCH ?` | None | Day 9 |

## 9. Tools and CI

### Gradle settings

`gradle/libs.versions.toml`, new lines:

```toml
[versions]
androidx-test-runner = "1.7.0"
ktlint = "1.8.0"
spotless = "8.9.0"

[libraries]
androidx-test-runner = { module = "androidx.test:runner", version.ref = "androidx-test-runner" }

[plugins]
spotless = { id = "com.diffplug.spotless", version.ref = "spotless" }
```

Root `build.gradle.kts`:

```kotlin
plugins {
    alias(libs.plugins.spotless)
}

spotless {
    kotlin {
        target("*/src/**/*.kt")
        ktlint(libs.versions.ktlint.get())
    }
}
```

`indexscout/build.gradle.kts`:

```kotlin
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation

kotlin {
    @OptIn(ExperimentalAbiValidation::class)
    abiValidation()                     // from Day 15

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")   // already there
        allWarningsAsErrors = true
    }
}
```

`.editorconfig`:

```ini
root = true

[*]
charset = utf-8
end_of_line = lf
insert_final_newline = true
indent_style = space
indent_size = 4

[*.{kt,kts}]
max_line_length = 120
ktlint_code_style = intellij_idea

[*.{yml,yaml}]
indent_size = 2
```

### Commands

| Command | What it does |
|---|---|
| `./gradlew check` | Tests on JVM and iOS, format check, API check, sample test |
| `./gradlew spotlessApply` | Fixes the format |
| `./gradlew :indexscout:updateKotlinAbi` | Accepts a change to the public API |
| `./gradlew :indexscout:connectedAndroidDeviceTest` | Tests on a connected Android device |
| `python3 docs/detection_rules.py` | Runs the rule cases without Gradle |

### `.github/workflows/ci.yml`

```yaml
name: CI

on:
  push:
    branches: [main]
  pull_request:

permissions:
  contents: read

concurrency:
  group: ci-${{ github.ref }}
  cancel-in-progress: true

jobs:
  # Needs no Mac, so it still gives an answer when GitHub has no free macOS machine.
  # It builds every target, because the Release workflow runs on Linux too.
  check:
    runs-on: ubuntu-latest
    timeout-minutes: 30
    steps:
      - uses: actions/checkout@v7
      - uses: actions/setup-java@v6
        with:
          distribution: temurin
          java-version: 21
      - uses: gradle/actions/setup-gradle@v6
        with:
          # The open source cache. The default one has separate terms of use.
          cache-provider: basic
      - run: ./gradlew check :indexscout:assemble

  ios:
    runs-on: macos-latest
    timeout-minutes: 30
    steps:
      - uses: actions/checkout@v7
      - uses: actions/setup-java@v6
        with:
          distribution: temurin
          java-version: 21
      - uses: gradle/actions/setup-gradle@v6
        with:
          cache-provider: basic
      - run: ./gradlew :indexscout:iosSimulatorArm64Test

  android:
    runs-on: ubuntu-latest
    timeout-minutes: 30
    strategy:
      fail-fast: false
      matrix:
        # The oldest Android that the library supports, and a recent one.
        api-level: [23, 35]
    steps:
      - uses: actions/checkout@v7
      - uses: actions/setup-java@v6
        with:
          distribution: temurin
          java-version: 21
      - uses: gradle/actions/setup-gradle@v6
        with:
          cache-provider: basic
      - name: Turn on hardware acceleration
        run: |
          echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm4all.rules
          sudo udevadm control --reload-rules
          sudo udevadm trigger --name-match=kvm
      - uses: reactivecircus/android-emulator-runner@v2
        with:
          api-level: ${{ matrix.api-level }}
          arch: x86_64
          script: ./gradlew :indexscout:connectedAndroidDeviceTest
      - uses: actions/upload-artifact@v7
        if: ${{ !cancelled() }}
        with:
          name: android-${{ matrix.api-level }}-test-report
          path: indexscout/build/reports/androidTests/connected
```

`gradle/actions` has `cache-provider: basic` on purpose. The default cache comes with [separate terms of use](https://blog.gradle.org/github-actions-for-gradle-v6), and the basic one has the MIT license. The basic cache starts empty after a change in a build file, so that run takes longer.

### `.github/dependabot.yml`

```yaml
version: 2
updates:
  - package-ecosystem: gradle
    directory: /
    schedule:
      interval: weekly
  - package-ecosystem: github-actions
    directory: /
    schedule:
      interval: monthly
```

## 10. Publishing

### 1. Complete the POM

This part of `mavenPublishing { pom { … } }` is about you. Kotlin checks it with `checkPomFileFor…Publication`:

```kotlin
developers {
    developer {
        id = "isllamm"
        name = "Islam Essam"
        email = "37776598+isllamm@users.noreply.github.com"
        url = "https://github.com/isllamm"
        organization = "isllamm"
        organizationUrl = "https://github.com/isllamm"
    }
}
scm {
    url = "https://github.com/isllamm/indexscout"
    connection = "scm:git:https://github.com/isllamm/indexscout.git"
    developerConnection = "scm:git:ssh://git@github.com/isllamm/indexscout.git"
}
```

Nothing on Maven Central can be changed or deleted after the release. The email is GitHub's private address, so your real one stays private.

### 2. Create the signing key

One key can sign all your libraries. If Maven Central already accepted your key for another library, use that one and go to step 3. `gpg --list-secret-keys` shows its fingerprint.

Do this yourself. Never paste the key or its password in a chat, an issue or a file in the repository.

```bash
gpg --full-generate-key
```

| Question | Answer |
|---|---|
| Kind of key | `1`, which is RSA and RSA. It signs with the primary key, as Maven Central wants. |
| Size | `4096` |
| Valid for | `2y`. You can make it longer later. |
| Name and email | The same two as in the POM. The next command makes them public. |
| Comment | Leave it empty. |
| Password | A new one from your password manager. Press Tab to reach the second field. |

Maven Central looks for your public key on a key server. Send it there by its fingerprint, not by its email, because two keys can have the same email:

```bash
gpg --keyserver hkps://keyserver.ubuntu.com --send-keys <fingerprint>
```

Keep a backup of the key and its password in your password manager.

### 3. Add the secrets

In Central Portal, generate a user token. It is not your login password. The secrets go to a GitHub environment called `maven-central`. This creates it:

```bash
gh api -X PUT repos/isllamm/indexscout/environments/maven-central
```

Each of these asks for one value and does not show it: the name of the user token, its password, and the password of the signing key.

```bash
gh secret set MAVEN_CENTRAL_USERNAME --env maven-central -R isllamm/indexscout
```

```bash
gh secret set MAVEN_CENTRAL_PASSWORD --env maven-central -R isllamm/indexscout
```

```bash
gh secret set SIGNING_KEY_PASSWORD --env maven-central -R isllamm/indexscout
```

The private key goes from gpg straight to GitHub, so it never shows on the screen. If the password is wrong, nothing is stored:

```bash
(key="$(gpg --export-secret-keys --armor <fingerprint>)" && printf '%s\n' "$key" | gh secret set SIGNING_KEY --env maven-central -R isllamm/indexscout)
```

### 4. `.github/workflows/release.yml`

```yaml
name: Release

on:
  push:
    tags: ["v*"]

permissions:
  contents: read

jobs:
  publish:
    # Linux can build the iOS libraries too. Only the iOS tests need a Mac, and CI has already run them.
    runs-on: ubuntu-latest
    environment: maven-central
    timeout-minutes: 45
    steps:
      - uses: actions/checkout@v7
      - uses: actions/setup-java@v6
        with:
          distribution: temurin
          java-version: 21
      - uses: gradle/actions/setup-gradle@v6
        with:
          # The open source cache. The default one has separate terms of use.
          cache-provider: basic
      - run: ./gradlew check :indexscout:publishToMavenCentral
        env:
          ORG_GRADLE_PROJECT_mavenCentralUsername: ${{ secrets.MAVEN_CENTRAL_USERNAME }}
          ORG_GRADLE_PROJECT_mavenCentralPassword: ${{ secrets.MAVEN_CENTRAL_PASSWORD }}
          ORG_GRADLE_PROJECT_signingInMemoryKey: ${{ secrets.SIGNING_KEY }}
          ORG_GRADLE_PROJECT_signingInMemoryKeyPassword: ${{ secrets.SIGNING_KEY_PASSWORD }}
```

`publishToMavenCentral` uploads and checks the files, then waits for you to press **Publish** in the portal. Until then you can still drop the upload. After that, the version can never be changed. When releases become routine, switch to `publishAndReleaseToMavenCentral`, which skips the button.

## 11. Risks

| Risk | What we do about it |
|---|---|
| A column with few different values, such as a yes/no flag. SQLite would use the index, but it saves little. | `ignoredTables`, and the README says that a report is a suggestion. |
| Small tables, where reading everything is fine. | `ignoredTables`. |
| Every index makes writes slower and the file bigger. | The README says to add only what your real queries need. |
| `INSERT … SELECT` is not checked. | Only `SELECT`, `WITH`, `UPDATE` and `DELETE` are recorded. The README says so. |
| Two in-memory databases look the same to the guard, because both are called `:memory:`. | Create a new `IndexScout` for each database, as in the examples. |
| With `AndroidSQLiteDriver`, the phone's own SQLite can be older than the one that analyses, and can plan a query differently. | Day 17 tests this driver, and the README says so. |
| SQLite plans with default guesses, not with your data. | The README says so. Measure on a real database when it matters. |
| Deleting a parent row can scan the child table, and SQLite's plan does not show it. | Room's compiler already warns about foreign keys without an index. |
| SQLite changes the text of its plans. | Only `PlanCost.kt` reads that text. The rule cases fail when an update changes it. |
| Room renames its internal tables. | Only `AppQuery.kt` knows them, and a test covers them. |
| `kotlin.concurrent.atomics` is experimental. | Three small internal classes use it. No public API does. |
| Gradle 9.9.4 and AGP 9.5.3 are newer than the versions that Kotlin 2.5.0 and the publishing plugin list as tested. | `0.1.0` was released with Gradle 9.8.2. With 9.9.4 all tests pass, and a local publish has the same files. If a later release breaks, go back to Gradle 9.8.1 and AGP 9.4.1. |
| In an app that is only for Android, the test does not find the native library of `sqlite-bundled` when only the test depends on it. | The README puts it in `debugImplementation`. Day 19 tested that. |
| Maven Central limits free accounts every month: files, size and number of releases, counted over all libraries of the account. | Look at the [Usage Center](https://central.sonatype.com/publishing/usage) before a release. IndexScout needs about 112 files. The first time over a limit starts 30 days of grace, not a block. |
| A month passes quickly. | Use the cut list in section 7. |

## 12. Release checklist

- [x] The POM has the name and the email that you want to show forever.
- [x] The four secrets from section 10 are in the GitHub environment `maven-central`.
- [x] The files in `indexscout/api/` match section 6.
- [x] The README example compiles when you copy it into a new project.
- [x] The README no longer says "Not released yet".
- [x] In `CHANGELOG.md`, `[Unreleased]` became `[0.1.0]` with today's date.
- [x] `version = "0.1.0"`, without `-SNAPSHOT`.
- [x] Push to `main`. All CI jobs are green on that commit. When GitHub has no free Mac, run the iOS tests on your own Mac, and start that job again later.
- [x] Push the tag `v0.1.0`. The Release workflow is green.
- [x] In Central Portal the upload shows as validated. Look at the file list, then press **Publish**.
- [x] A new, empty project gets `io.github.isllamm:indexscout:0.1.0` from `mavenCentral()`.
- [x] Create the GitHub release from the tag, with the changelog text.
- [x] Set `version = "0.2.0-SNAPSHOT"` and push.
- [x] Give the GitHub page a description and topics, such as `kotlin-multiplatform`, `room` and `sqlite`.
- [ ] Share it: Kotlin Slack `#multiplatform`, r/Kotlin, and a short post that shows one real query before and after.

## 13. After 0.1

| Idea | Where it fits |
|---|---|
| Indexes on two columns, for a filter plus a sort | A third step in `IndexTrial`. The API already has `columns`. |
| Warn when one screen runs the same query many times | A new `Check`. The run counts are already there. |
| Use real data to judge a column with few different values | A new class next to `PlanCost` |
| JSON output for CI | A new file next to `ReportText` |
| SQLDelight | A small adapter from its driver to the same `RunRecorder` |
| Room 2 | Test it first. The library itself does not depend on Room. |

Let users' issues decide the order.

## 14. Sources

Facts about Room, `androidx.sqlite` and `AndroidSQLiteDriver` come from the source code of the versions in `libs.versions.toml`. The rest comes from these pages:

- [SQLite: EXPLAIN QUERY PLAN](https://sqlite.org/eqp.html)
- [Room 3 releases](https://developer.android.com/jetpack/androidx/releases/room3)
- [Android plugin for Kotlin Multiplatform libraries](https://developer.android.com/kotlin/multiplatform/plugin)
- [Kotlin: binary compatibility validation](https://kotlinlang.org/docs/gradle-binary-compatibility-validation.html)
- [Maven Central: requirements](https://central.sonatype.org/publish/requirements/), [namespaces](https://central.sonatype.org/register/namespace/) and [publishing limits](https://central.sonatype.org/publish/maven-central-publishing-limits/)
- [Publishing plugin: Maven Central](https://vanniktech.github.io/gradle-maven-publish-plugin/central/)
- [Spotless for Gradle](https://github.com/diffplug/spotless/blob/main/plugin-gradle/README.md)
- [Android emulator in GitHub Actions](https://github.com/ReactiveCircus/android-emulator-runner)
