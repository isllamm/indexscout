package io.github.isllamm.indexscout.analysis

import io.github.isllamm.indexscout.recording.RecordedQuery
import io.github.isllamm.indexscout.report.Finding
import io.github.isllamm.indexscout.report.IndexFix
import io.github.isllamm.indexscout.report.MissingIndex
import io.github.isllamm.indexscout.report.SuggestedIndex
import io.github.isllamm.indexscout.schema.SchemaCopy

/** Reports a query only when SQLite's own plan gets better with a new index. */
internal class MissingIndexCheck(ignoredTables: Set<String>) : Check {
    private val ignoredTables = ignoredTables.map { it.lowercase() }.toSet()

    override fun inspect(query: RecordedQuery, copy: SchemaCopy): List<Finding> {
        val trial = IndexTrial(query.sql, copy)
        if (!trial.isSlow) return emptyList()

        val columns = candidateColumns(query.sql, copy).filterNot { it.table.lowercase() in ignoredTables }
        val fixes = trial.fixesFor(columns)
        if (fixes.isEmpty()) return emptyList()

        return listOf(MissingIndex(query.sql, query.runs, trial.currentPlan, fixes.map { it.toIndexFix() }))
    }
}

private fun TrialResult.toIndexFix(): IndexFix =
    IndexFix(indexes = columns.map { SuggestedIndex(it.table, listOf(it.name)) }, newPlan = plan)
