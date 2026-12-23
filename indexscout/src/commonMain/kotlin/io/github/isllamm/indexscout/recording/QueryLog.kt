package io.github.isllamm.indexscout.recording

import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.update

/** Is told every time a query starts to run. */
internal fun interface RunRecorder {
    fun recordRun(sql: String)
}

/** One query text and how many times it ran. */
internal data class RecordedQuery(val sql: String, val runs: Int)

/** Counts runs per query. Safe to use from several threads. */
@OptIn(ExperimentalAtomicApi::class)
internal class QueryLog : RunRecorder {
    private val runsBySql = AtomicReference(emptyMap<String, Int>())

    override fun recordRun(sql: String) {
        runsBySql.update { runs -> runs + (sql to runs.getOrElse(sql) { 0 } + 1) }
    }

    fun snapshot(): List<RecordedQuery> = runsBySql.load().map { (sql, runs) -> RecordedQuery(sql, runs) }

    fun clear() {
        runsBySql.store(emptyMap())
    }
}
