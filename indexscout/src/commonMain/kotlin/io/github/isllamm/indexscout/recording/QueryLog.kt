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
    /** Not a map: on iOS a map changes its own fields while it is read, so threads cannot share one. */
    private val queries = AtomicReference(emptyList<RecordedQuery>())

    override fun recordRun(sql: String) {
        queries.update { list ->
            if (list.none { it.sql == sql }) {
                list + RecordedQuery(sql, runs = 1)
            } else {
                list.map { if (it.sql == sql) it.copy(runs = it.runs + 1) else it }
            }
        }
    }

    fun snapshot(): List<RecordedQuery> = queries.load()

    fun clear() {
        queries.store(emptyList())
    }
}
