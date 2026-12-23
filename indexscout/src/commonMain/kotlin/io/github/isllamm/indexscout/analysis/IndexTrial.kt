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

    val currentPlan: List<String> get() = today.plan
    val isSlow: Boolean get() = today.slowSteps > 0

    /** What leaves the fewest slow steps. Several indexes win only if no single one is as good. */
    fun fixesFor(candidates: List<Column>): List<TrialResult> {
        val single = candidates.map { tryIndexes(listOf(it)) }
        val together = withoutUnneeded(tryIndexes(candidates))
        val fewest = (single + today).minOf { it.slowSteps }
        return when {
            together.slowSteps < fewest -> listOf(together)
            fewest < today.slowSteps -> single.filter { it.slowSteps == fewest }
            else -> emptyList()
        }
    }

    /** Leaves out each index that does not make the plan better. */
    private fun withoutUnneeded(result: TrialResult): TrialResult = result.columns.fold(result) { best, column ->
        val without = tryIndexes(best.columns - column)
        if (without.slowSteps <= best.slowSteps) without else best
    }

    private fun tryIndexes(columns: List<Column>) = TrialResult(columns, copy.planOf(sql, indexed = columns))
}
