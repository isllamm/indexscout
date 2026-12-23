package io.github.isllamm.indexscout.analysis

import androidx.sqlite.SQLiteException
import io.github.isllamm.indexscout.recording.RecordedQuery
import io.github.isllamm.indexscout.report.Finding
import io.github.isllamm.indexscout.report.HealthReport
import io.github.isllamm.indexscout.report.SkippedQuery
import io.github.isllamm.indexscout.schema.DatabaseSchema
import io.github.isllamm.indexscout.schema.SchemaCopyFactory

/** Runs every check on every query. */
internal class Analyzer(private val copies: SchemaCopyFactory, private val checks: List<Check>) {
    fun analyze(queries: List<RecordedQuery>, schema: DatabaseSchema): HealthReport =
        copies.create(schema).use { copy ->
            val findings = mutableListOf<Finding>()
            val skipped = mutableListOf<SkippedQuery>()
            queries.sortedByDescending { it.runs }.forEach { query ->
                try {
                    findings += checks.flatMap { it.inspect(query, copy) }
                } catch (error: SQLiteException) {
                    skipped += SkippedQuery(query.sql, reason = error.message.orEmpty())
                }
            }
            HealthReport(findings, skipped, checkedQueries = queries.size - skipped.size)
        }
}
