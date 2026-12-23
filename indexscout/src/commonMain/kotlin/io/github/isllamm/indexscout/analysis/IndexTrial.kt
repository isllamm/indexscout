package io.github.isllamm.indexscout.analysis

import io.github.isllamm.indexscout.schema.Column
import io.github.isllamm.indexscout.schema.SchemaCopy

/** The plan SQLite makes when each of [columns] has its own index. */
internal data class TrialResult(val columns: List<Column>, val plan: List<String>) {
    val slowSteps: Int = countSlowSteps(plan)
}

/** Tries new indexes for one query on an empty copy of the database. */
internal class IndexTrial(private val sql: String, private val copy: SchemaCopy) {
    private val today = tryIndexes(emptyList())

    /** The single indexes that leave the fewest slow steps, if that is fewer than today. */
    fun fixesFor(candidates: List<Column>): List<TrialResult> {
        val single = candidates.map { tryIndexes(listOf(it)) }
        val fewest = (single + today).minOf { it.slowSteps }
        return if (fewest < today.slowSteps) single.filter { it.slowSteps == fewest } else emptyList()
    }

    private fun tryIndexes(columns: List<Column>) = TrialResult(columns, copy.planOf(sql, indexed = columns))
}
