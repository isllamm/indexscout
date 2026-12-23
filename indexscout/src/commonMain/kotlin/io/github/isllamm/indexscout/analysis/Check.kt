package io.github.isllamm.indexscout.analysis

import io.github.isllamm.indexscout.recording.RecordedQuery
import io.github.isllamm.indexscout.report.Finding
import io.github.isllamm.indexscout.schema.SchemaCopy

/** Looks for one kind of problem in one query. A new kind of problem is a new [Check]. */
internal fun interface Check {
    fun inspect(query: RecordedQuery, copy: SchemaCopy): List<Finding>
}
